-- ============================================================================
-- BG-035: Public Developer Profiles & External App Portfolio Showcase
--   1. Profile bio, avatar, social/Play links, public/private toggle & UGC report count
--   2. developer_showcase_items table (RLS + max 6 apps + max 4 screenshots/app)
--   3. Expose owner_username & owner_avatar_url on app_discovery_feed
--   4. Safe PII-free get_public_developer_profile(p_handle_or_id) RPC (anon + auth)
--   5. Owner RPCs: update_developer_profile, upsert/delete showcase items, report profile
-- ============================================================================

-- 1. Extend public.profiles with public portfolio metadata (never exposing google_email)
alter table public.profiles
    add column if not exists bio text not null default '' check (char_length(bio) <= 280),
    add column if not exists avatar_url text,
    add column if not exists website_url text,
    add column if not exists github_url text,
    add column if not exists x_url text,
    add column if not exists play_developer_url text,
    add column if not exists is_profile_public boolean not null default true,
    add column if not exists profile_reports_count integer not null default 0;

-- 2. External portfolio apps table (apps not listed as BuildGate testing campaigns)
create table if not exists public.developer_showcase_items (
    id bigint generated always as identity primary key,
    owner_id uuid not null references public.profiles(id) on delete cascade,
    title text not null check (char_length(trim(title)) between 2 and 80),
    package_name text,
    play_store_url text not null check (play_store_url ~ '^https://'),
    short_description text not null default '' check (char_length(short_description) <= 240),
    icon_url text,
    screenshot_urls text[] not null default '{}'::text[]
        check (coalesce(array_length(screenshot_urls, 1), 0) <= 4),
    sort_order integer not null default 0,
    created_at timestamptz not null default now()
);

create index if not exists idx_dev_showcase_owner_sort
    on public.developer_showcase_items (owner_id, sort_order asc, created_at desc);

alter table public.developer_showcase_items enable row level security;

grant select on public.developer_showcase_items to anon, authenticated;
grant insert, update, delete on public.developer_showcase_items to authenticated;

drop policy if exists "dev_showcase_select_public_or_own" on public.developer_showcase_items;
create policy "dev_showcase_select_public_or_own" on public.developer_showcase_items
    for select to anon, authenticated
    using (
        owner_id = (select auth.uid())
        or exists (
            select 1 from public.profiles p
            where p.id = owner_id
              and p.is_profile_public = true
        )
    );

drop policy if exists "dev_showcase_insert_own" on public.developer_showcase_items;
create policy "dev_showcase_insert_own" on public.developer_showcase_items
    for insert to authenticated
    with check (owner_id = (select auth.uid()));

drop policy if exists "dev_showcase_update_own" on public.developer_showcase_items;
create policy "dev_showcase_update_own" on public.developer_showcase_items
    for update to authenticated
    using (owner_id = (select auth.uid()))
    with check (owner_id = (select auth.uid()));

drop policy if exists "dev_showcase_delete_own" on public.developer_showcase_items;
create policy "dev_showcase_delete_own" on public.developer_showcase_items
    for delete to authenticated
    using (owner_id = (select auth.uid()));

-- Cap external showcase items at 6 per developer
create or replace function private.enforce_showcase_item_cap()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_cnt integer;
begin
    select count(*) into v_cnt
    from public.developer_showcase_items
    where owner_id = new.owner_id;

    if v_cnt >= 6 then
        raise exception 'You can feature up to 6 external showcase apps on your profile.';
    end if;
    return new;
end;
$$;

drop trigger if exists trg_enforce_showcase_item_cap on public.developer_showcase_items;
create trigger trg_enforce_showcase_item_cap
    before insert on public.developer_showcase_items
    for each row execute function private.enforce_showcase_item_cap();

-- 3. Expose owner_username & owner_avatar_url at the end of app_discovery_feed
create or replace view public.app_discovery_feed as
select a.id,
    a.owner_id,
    a.package_name,
    a.title,
    a.short_summary,
    a.play_store_opt_in_url,
    a.google_group_url,
    a.deep_link_scheme,
    a.current_build_version,
    a.min_version_code,
    a.target_days,
    a.target_testers,
    a.category,
    a.icon_url,
    a.created_at,
    coalesce(p.karma_points, 50) as owner_karma_balance,
    count(e.id) filter (where e.status = any (array['ACTIVE'::text, 'COMPLETED'::text]))::integer as active_testers_count,
    count(e.id) filter (where e.status = 'COMPLETED'::text)::integer as completed_testers_count,
    ((coalesce(p.karma_points, 50) * 2 + count(e.id) filter (where e.status = any (array['ACTIVE'::text, 'COMPLETED'::text]))::integer * 5)::numeric *
        case
            when (exists (select 1
               from public.feedback_items f
              where f.app_id = a.id and f.status = 'OPEN'::text and f.created_at < (now() - '7 days'::interval))) then 0.75
            else 1.0
        end)::integer +
        case
            when a.featured_until is not null and a.featured_until > now() then 500
            else 0
        end +
        case
            when a.veteran_wave_until is not null and a.veteran_wave_until > now() then 250
            else 0
        end as discovery_score,
    a.featured_until,
    a.priority_bounty_remaining,
    a.retest_ping_until,
    a.veteran_wave_until,
    a.cohort_started_at,
    a.cohort_ends_at,
    a.external_testers_count,
    a.graduated_at,
    a.production_play_url,
    a.graduation_note,
    a.collect_device_specs,
    a.play_verified_at,
    coalesce(p.username, 'Developer') as owner_username,
    p.avatar_url as owner_avatar_url
from public.app_listings a
left join public.profiles p on p.id = a.owner_id
left join public.enrollments e on e.app_id = a.id
where a.is_active = true
group by a.id, p.karma_points, p.username, p.avatar_url;

-- 4. Safe public developer profile lookup RPC (never exposes google_email or registered_devices)
create or replace function public.get_public_developer_profile(
    p_handle_or_id text
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_caller uuid := (select auth.uid());
    v_query text := trim(leading '@' from trim(coalesce(p_handle_or_id, '')));
    v_prof public.profiles%rowtype;
    v_apps_published integer := 0;
    v_apps_graduated integer := 0;
    v_play_verified integer := 0;
    v_bugs_triaged integer := 0;
    v_reports_filed integer := 0;
    v_testers_helped integer := 0;
    v_showcase jsonb := '[]'::jsonb;
begin
    if v_query = '' then
        return jsonb_build_object('found', false);
    end if;

    select * into v_prof
    from public.profiles p
    where lower(p.username) = lower(v_query)
       or p.id::text = v_query
    limit 1;

    if v_prof.id is null then
        return jsonb_build_object('found', false);
    end if;

    if not coalesce(v_prof.is_profile_public, true) and v_caller is distinct from v_prof.id then
        return jsonb_build_object('found', false, 'is_private', true);
    end if;

    select
        count(*) filter (where a.is_active = true)::integer,
        count(*) filter (where a.is_active = true and a.graduated_at is not null)::integer,
        count(*) filter (where a.is_active = true and a.play_verified_at is not null)::integer
    into v_apps_published, v_apps_graduated, v_play_verified
    from public.app_listings a
    where a.owner_id = v_prof.id;

    select count(*)::integer into v_bugs_triaged
    from public.feedback_items f
    join public.app_listings a on a.id = f.app_id
    where a.owner_id = v_prof.id
      and f.status in ('IN_PROGRESS', 'FIXED', 'WONT_FIX');

    select count(*)::integer into v_reports_filed
    from public.feedback_items f
    where f.author_id = v_prof.id
      and f.status <> 'SPAM';

    -- Testers helped = distinct other developers' apps this user actively tested (>= 1 verified day)
    select count(distinct e.app_id)::integer into v_testers_helped
    from public.enrollments e
    join public.app_listings a on a.id = e.app_id
    where e.tester_id = v_prof.id
      and a.owner_id is distinct from v_prof.id
      and e.verified_days_count >= 1;

    select coalesce(
        jsonb_agg(
            jsonb_build_object(
                'id', s.id::text,
                'owner_id', s.owner_id::text,
                'title', s.title,
                'package_name', s.package_name,
                'play_store_url', s.play_store_url,
                'short_description', s.short_description,
                'icon_url', s.icon_url,
                'screenshot_urls', to_jsonb(coalesce(s.screenshot_urls, '{}'::text[])),
                'sort_order', s.sort_order,
                'created_at', s.created_at
            )
            order by s.sort_order asc, s.created_at desc
        ),
        '[]'::jsonb
    ) into v_showcase
    from public.developer_showcase_items s
    where s.owner_id = v_prof.id;

    return jsonb_build_object(
        'found', true,
        'is_owner', (v_caller is not null and v_caller = v_prof.id),
        'profile', jsonb_build_object(
            'id', v_prof.id::text,
            'username', v_prof.username,
            'bio', coalesce(v_prof.bio, ''),
            'avatar_url', v_prof.avatar_url,
            'website_url', v_prof.website_url,
            'github_url', v_prof.github_url,
            'x_url', v_prof.x_url,
            'play_developer_url', v_prof.play_developer_url,
            'is_profile_public', coalesce(v_prof.is_profile_public, true),
            'karma_points', coalesce(v_prof.karma_points, 50),
            'trusted_score', coalesce(v_prof.trusted_score, 5.00),
            'completed_campaigns_count', coalesce(v_prof.completed_campaigns_count, 0),
            'member_since', v_prof.created_at,
            'apps_published_count', v_apps_published,
            'apps_graduated_count', v_apps_graduated,
            'play_verified_count', v_play_verified,
            'bugs_triaged_count', v_bugs_triaged,
            'reports_filed_count', v_reports_filed,
            'testers_helped_count', greatest(v_testers_helped, coalesce(v_prof.completed_campaigns_count, 0))
        ),
        'showcase_items', v_showcase
    );
end;
$$;

revoke all on function public.get_public_developer_profile(text) from public;
grant execute on function public.get_public_developer_profile(text) to anon, authenticated;

-- 5. Owner RPC: Update developer profile bio, avatar, links & visibility
create or replace function public.update_developer_profile(
    p_bio text default '',
    p_avatar_url text default null,
    p_website_url text default null,
    p_github_url text default null,
    p_x_url text default null,
    p_play_developer_url text default null,
    p_is_profile_public boolean default true
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_bio text := left(trim(coalesce(p_bio, '')), 280);
    v_avatar text := nullif(left(trim(coalesce(p_avatar_url, '')), 400), '');
    v_web text := nullif(left(trim(coalesce(p_website_url, '')), 250), '');
    v_gh text := nullif(left(trim(coalesce(p_github_url, '')), 250), '');
    v_x text := nullif(left(trim(coalesce(p_x_url, '')), 250), '');
    v_play text := nullif(left(trim(coalesce(p_play_developer_url, '')), 250), '');
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    if v_avatar is not null and v_avatar !~ '^https://' then
        raise exception 'Avatar URL must use https://';
    end if;
    if v_web is not null and v_web !~ '^https://' then
        raise exception 'Website URL must start with https://';
    end if;
    if v_gh is not null and v_gh !~ '^https://(www\.)?github\.com/' then
        raise exception 'GitHub URL must start with https://github.com/';
    end if;
    if v_x is not null and v_x !~ '^https://(www\.)?(x|twitter)\.com/' then
        raise exception 'X / Twitter URL must start with https://x.com/ or https://twitter.com/';
    end if;
    if v_play is not null and v_play !~ '^https://play\.google\.com/store/apps/(dev|developer)' then
        raise exception 'Play Developer URL must start with https://play.google.com/store/apps/dev or /developer';
    end if;

    update public.profiles
    set bio = v_bio,
        avatar_url = v_avatar,
        website_url = v_web,
        github_url = v_gh,
        x_url = v_x,
        play_developer_url = v_play,
        is_profile_public = coalesce(p_is_profile_public, true),
        updated_at = now()
    where id = v_uid;

    return public.get_public_developer_profile(v_uid::text);
end;
$$;

revoke all on function public.update_developer_profile(text, text, text, text, text, text, boolean) from public, anon;
grant execute on function public.update_developer_profile(text, text, text, text, text, text, boolean) to authenticated;

-- 6. Owner RPCs: Upsert & delete external showcase items
create or replace function public.upsert_developer_showcase_item(
    p_item_id bigint default null,
    p_title text default '',
    p_package_name text default null,
    p_play_store_url text default '',
    p_short_description text default '',
    p_icon_url text default null,
    p_screenshot_urls text[] default '{}'::text[]
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_title text := left(trim(coalesce(p_title, '')), 80);
    v_pkg text := nullif(left(trim(coalesce(p_package_name, '')), 120), '');
    v_play text := left(trim(coalesce(p_play_store_url, '')), 300);
    v_desc text := left(trim(coalesce(p_short_description, '')), 240);
    v_icon text := nullif(left(trim(coalesce(p_icon_url, '')), 400), '');
    v_shots text[] := coalesce(p_screenshot_urls, '{}'::text[]);
    v_shot text;
    v_saved_id bigint;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;
    if char_length(v_title) < 2 then
        raise exception 'App title must be at least 2 characters.';
    end if;
    if v_play !~ '^https://' then
        raise exception 'Store / project link must start with https://';
    end if;
    if v_icon is not null and v_icon !~ '^https://' then
        raise exception 'Icon URL must use https://';
    end if;
    if coalesce(array_length(v_shots, 1), 0) > 4 then
        raise exception 'Maximum 4 screenshots allowed per showcase app.';
    end if;
    foreach v_shot in array v_shots loop
        if v_shot !~ '^https://' then
            raise exception 'All screenshot URLs must use https://';
        end if;
    end loop;

    if p_item_id is not null and p_item_id > 0 then
        update public.developer_showcase_items
        set title = v_title,
            package_name = v_pkg,
            play_store_url = v_play,
            short_description = v_desc,
            icon_url = v_icon,
            screenshot_urls = v_shots
        where id = p_item_id
          and owner_id = v_uid
        returning id into v_saved_id;

        if v_saved_id is null then
            raise exception 'Showcase item not found or not owned by you.';
        end if;
    else
        insert into public.developer_showcase_items (
            owner_id, title, package_name, play_store_url, short_description, icon_url, screenshot_urls
        ) values (
            v_uid, v_title, v_pkg, v_play, v_desc, v_icon, v_shots
        )
        returning id into v_saved_id;
    end if;

    return jsonb_build_object('ok', true, 'id', v_saved_id::text);
end;
$$;

revoke all on function public.upsert_developer_showcase_item(bigint, text, text, text, text, text, text[]) from public, anon;
grant execute on function public.upsert_developer_showcase_item(bigint, text, text, text, text, text, text[]) to authenticated;

create or replace function public.delete_developer_showcase_item(
    p_item_id bigint
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;
    delete from public.developer_showcase_items
    where id = p_item_id
      and owner_id = v_uid;

    return jsonb_build_object('ok', true);
end;
$$;

revoke all on function public.delete_developer_showcase_item(bigint) from public, anon;
grant execute on function public.delete_developer_showcase_item(bigint) to authenticated;

-- 7. UGC Moderation RPC: Report a developer profile (notifies BuildGate admin)
create or replace function public.report_developer_profile(
    p_target_handle text,
    p_reason text default 'Inappropriate profile content'
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_target public.profiles%rowtype;
    v_admin_id uuid;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    select * into v_target
    from public.profiles p
    where lower(p.username) = lower(trim(leading '@' from trim(coalesce(p_target_handle, ''))))
    limit 1;

    if v_target.id is null or v_target.id = v_uid then
        return jsonb_build_object('reported', false);
    end if;

    update public.profiles
    set profile_reports_count = coalesce(profile_reports_count, 0) + 1
    where id = v_target.id;

    select owner_id into v_admin_id
    from public.app_listings
    where package_name = 'com.buildgatehub.app'
    limit 1;

    if v_admin_id is not null and v_admin_id <> v_uid then
        insert into public.notifications (user_id, type, title, body, target_app_id)
        values (
            v_admin_id,
            'SYSTEM',
            '🚩 Profile Reported: @' || v_target.username,
            'Reason: ' || left(trim(coalesce(p_reason, 'Flagged by community member')), 180),
            null
        );
    end if;

    return jsonb_build_object('reported', true);
end;
$$;

revoke all on function public.report_developer_profile(text, text) from public, anon;
grant execute on function public.report_developer_profile(text, text) to authenticated;
