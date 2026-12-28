-- ============================================================================
-- Reddit profile link and the public tester record. Builds on 20261228150000.
-- ============================================================================

-- 1. Link column
alter table public.profiles
    add column if not exists reddit_url text;

-- 2. Save them. Replaces the old version of the function: two versions would make calls
--    from the app ambiguous. For the three new links, null means "keep what is there" and
--    '' means "remove", so an older app that does not send them cannot wipe them.
drop function if exists public.update_developer_profile(text, text, text, text, text, text, boolean);
drop function if exists public.update_developer_profile(text, text, text, text, text, text, text, text, boolean);

create or replace function public.update_developer_profile(
    p_bio text default '',
    p_avatar_url text default null,
    p_website_url text default null,
    p_github_url text default null,
    p_x_url text default null,
    p_play_developer_url text default null,
    p_is_profile_public boolean default true,
    p_bluesky_url text default null,
    p_mastodon_url text default null,
    p_reddit_url text default null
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
    v_bsky text := nullif(left(trim(p_bluesky_url), 250), '');
    v_masto text := nullif(left(trim(p_mastodon_url), 250), '');
    v_reddit text := nullif(left(trim(p_reddit_url), 250), '');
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
    -- App 1.1.5 sends handles as typed, so turn them into links here
    if v_bsky is not null and v_bsky !~ '^https?://' then
        v_bsky := 'https://bsky.app/profile/' || ltrim(v_bsky, '@');
    end if;
    if v_masto ~ '^@?[A-Za-z0-9_.-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$' then
        v_masto := 'https://' || split_part(ltrim(v_masto, '@'), '@', 2) || '/@' || split_part(ltrim(v_masto, '@'), '@', 1);
    end if;

    if v_bsky is not null and v_bsky !~ '^https://(www\.)?bsky\.app/profile/[A-Za-z0-9.:_-]+/?$' then
        raise exception 'Bluesky link must look like https://bsky.app/profile/name.bsky.social';
    end if;
    if v_masto is not null and v_masto !~ '^https://([A-Za-z0-9-]+\.)+[A-Za-z]{2,}/(@|users/|web/@)[A-Za-z0-9_.-]+/?$' then
        raise exception 'Mastodon link must look like https://mastodon.social/@name';
    end if;
    if v_reddit is not null and v_reddit !~ '^https://www\.reddit\.com/user/[A-Za-z0-9_-]+$' then
        raise exception 'Reddit link must look like https://www.reddit.com/user/name';
    end if;

    update public.profiles
    set bio = v_bio,
        avatar_url = v_avatar,
        website_url = v_web,
        github_url = v_gh,
        x_url = v_x,
        play_developer_url = v_play,
        bluesky_url = case when p_bluesky_url is null then bluesky_url else v_bsky end,
        mastodon_url = case when p_mastodon_url is null then mastodon_url else v_masto end,
        reddit_url = case when p_reddit_url is null then reddit_url else v_reddit end,
        is_profile_public = coalesce(p_is_profile_public, true),
        updated_at = now()
    where id = v_uid;

    return public.get_public_developer_profile(v_uid::text);
end;
$$;

revoke all on function public.update_developer_profile(text, text, text, text, text, text, boolean, text, text, text) from public, anon;
grant execute on function public.update_developer_profile(text, text, text, text, text, text, boolean, text, text, text) to authenticated;

-- 3. Return them (unchanged from 20261228150000 except for Reddit)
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
            'featured_app_ref', v_prof.featured_app_ref
        ),
        'showcase_items', v_showcase
    );
end;
$$;

revoke all on function public.get_public_developer_profile(text) from public;
grant execute on function public.get_public_developer_profile(text) to anon, authenticated;

-- 4. What someone has done for other people's apps. Counts and app names only: never the
--    text of a report or a device. Work on your own apps does not count.
create or replace function public.get_public_tester_record(p_handle_or_id text)
returns jsonb
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
    v_caller uuid := (select auth.uid());
    v_query text := trim(leading '@' from trim(coalesce(p_handle_or_id, '')));
    v_prof public.profiles%rowtype;
    v_result jsonb;
begin
    select * into v_prof
    from public.profiles p
    where v_query <> '' and (lower(p.username) = lower(v_query) or p.id::text = v_query)
    limit 1;

    if v_prof.id is null
       or (not coalesce(v_prof.is_profile_public, true) and v_caller is distinct from v_prof.id) then
        return jsonb_build_object('found', false);
    end if;

    with bugs as (
        select f.app_id,
               count(*) filter (where f.status in ('IN_PROGRESS', 'FIXED'))::integer as confirmed,
               count(*) filter (where f.status = 'FIXED')::integer as fixed
        from public.feedback_items f
        join public.app_listings a on a.id = f.app_id
        where f.author_id = v_prof.id
          and a.owner_id is distinct from v_prof.id
          and f.category = 'BUG'
        group by f.app_id
    ),
    tests as (
        select e.app_id, e.verified_days_count as days, (e.status = 'COMPLETED') as is_finished
        from public.enrollments e
        join public.app_listings a on a.id = e.app_id
        where e.tester_id = v_prof.id
          and a.owner_id is distinct from v_prof.id
          and e.verified_days_count >= 1
    ),
    apps as (
        select a.id, a.title, a.category, a.icon_url, a.package_name, a.target_days,
               (a.graduated_at is not null) as is_live,
               t.days, t.is_finished,
               coalesce(b.confirmed, 0) as confirmed
        from tests t
        join public.app_listings a on a.id = t.app_id and a.is_active = true
        left join bugs b on b.app_id = t.app_id
        order by coalesce(b.confirmed, 0) desc, t.is_finished desc, t.days desc, a.id desc
        limit 30
    )
    select jsonb_build_object(
        'found', true,
        'bugs_confirmed', (select coalesce(sum(confirmed), 0) from bugs),
        'bugs_fixed', (select coalesce(sum(fixed), 0) from bugs),
        'tests_finished', (select count(*) from tests where is_finished),
        'test_days', (select coalesce(sum(days), 0) from tests),
        'apps_tested', (select count(*) from tests),
        'apps', coalesce((
            select jsonb_agg(jsonb_build_object(
                'app_id', x.id::text,
                'title', x.title,
                'category', x.category,
                'icon_url', x.icon_url,
                'package_name', x.package_name,
                'is_live', x.is_live,
                'days', x.days,
                'target_days', x.target_days,
                'is_finished', x.is_finished,
                'bugs_confirmed', x.confirmed
            ) order by x.confirmed desc, x.is_finished desc, x.days desc, x.id desc)
            from apps x
        ), '[]'::jsonb)
    ) into v_result;

    return v_result;
end;
$$;

revoke all on function public.get_public_tester_record(text) from public;
grant execute on function public.get_public_tester_record(text) to anon, authenticated;
