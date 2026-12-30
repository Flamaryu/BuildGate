-- ============================================================================
-- Founding Members: the first 100 people to list an app or reach day 14 of a test.
-- The number is given once, in the order people qualified, and is never taken back.
-- ============================================================================

-- 1. The number. Everyone can see it; only the function below can set it, because
--    20261228230000 limits which profile columns people can write.
alter table public.profiles
    add column if not exists founder_number smallint unique check (founder_number between 1 and 100);

-- 2. Give someone the next number, if they have none and any are left
create or replace function private.award_founder_number(p_user_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_next integer;
begin
    if exists (select 1 from public.profiles p where p.id = p_user_id and p.founder_number is not null) then
        return;
    end if;

    -- One at a time, so two people qualifying together cannot get the same number
    perform pg_advisory_xact_lock(hashtext('founder_number'));
    select coalesce(max(p.founder_number), 0) + 1 into v_next from public.profiles p;
    if v_next > 100 then
        return;
    end if;

    update public.profiles
    set founder_number = v_next
    where id = p_user_id and founder_number is null;
end;
$$;

revoke all on function private.award_founder_number(uuid) from public, anon, authenticated;

-- 3. The people who already qualify, earliest first
do $$
declare
    v_row record;
begin
    for v_row in
        select q.user_id
        from (
            select a.owner_id as user_id, a.created_at as qualified_at
            from public.app_listings a
            union all
            select e.tester_id, d.verified_at
            from public.daily_verifications d
            join public.enrollments e on e.id = d.enrollment_id
            where d.day_number >= 14
        ) q
        group by q.user_id
        order by min(q.qualified_at), q.user_id
    loop
        perform private.award_founder_number(v_row.user_id);
    end loop;
end;
$$;

-- 4. Everyone after that, at the moment they qualify
create or replace function private.founder_on_app_listed()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
    perform private.award_founder_number(new.owner_id);
    return new;
end;
$$;

create or replace function private.founder_on_day_14()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
    perform private.award_founder_number(e.tester_id)
    from public.enrollments e
    where e.id = new.enrollment_id;
    return new;
end;
$$;

revoke all on function private.founder_on_app_listed() from public, anon, authenticated;
revoke all on function private.founder_on_day_14() from public, anon, authenticated;

drop trigger if exists trg_founder_on_app_listed on public.app_listings;
create trigger trg_founder_on_app_listed
    after insert on public.app_listings
    for each row execute function private.founder_on_app_listed();

drop trigger if exists trg_founder_on_day_14 on public.daily_verifications;
create trigger trg_founder_on_day_14
    after insert on public.daily_verifications
    for each row when (new.day_number >= 14)
    execute function private.founder_on_day_14();

-- 5. Return it with the profile (unchanged from 20261228231000 except for founder_number)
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
            'bluesky_url', v_prof.bluesky_url,
            'mastodon_url', v_prof.mastodon_url,
            'reddit_url', v_prof.reddit_url,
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
            'testers_helped_count', greatest(v_testers_helped, coalesce(v_prof.completed_campaigns_count, 0)),
            'featured_app_ref', v_prof.featured_app_ref,
            'founder_number', v_prof.founder_number
        ),
        'showcase_items', v_showcase
    );
end;
$$;

revoke all on function public.get_public_developer_profile(text) from public;
grant execute on function public.get_public_developer_profile(text) to anon, authenticated;
