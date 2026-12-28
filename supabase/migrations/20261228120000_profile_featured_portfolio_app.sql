-- ============================================================================
-- Developer Portfolio v2: Featured App
--   1. profiles.featured_app_ref ('bg:<app_listing_id>' | 'ext:<showcase_item_id>')
--   2. set_featured_portfolio_app(p_ref) owner RPC with ownership validation
--   3. get_public_developer_profile now returns featured_app_ref
--   4. delete_developer_showcase_item clears the featured ref if it pointed at it
-- ============================================================================

-- 1. Featured app reference on the profile
alter table public.profiles
    add column if not exists featured_app_ref text
        check (featured_app_ref is null or featured_app_ref ~ '^(bg|ext):[0-9]+$');

-- 2. Owner RPC: pin (or clear with null/'') the featured portfolio app
create or replace function public.set_featured_portfolio_app(
    p_ref text default null
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_ref text := nullif(trim(coalesce(p_ref, '')), '');
    v_kind text;
    v_id bigint;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    if v_ref is not null then
        if v_ref !~ '^(bg|ext):[0-9]+$' then
            raise exception 'Invalid featured app reference';
        end if;
        v_kind := split_part(v_ref, ':', 1);
        v_id := split_part(v_ref, ':', 2)::bigint;

        if v_kind = 'bg' and not exists (
            select 1 from public.app_listings a
            where a.id = v_id and a.owner_id = v_uid and a.is_active = true
        ) then
            raise exception 'You can only feature your own BuildGate apps.';
        end if;

        if v_kind = 'ext' and not exists (
            select 1 from public.developer_showcase_items s
            where s.id = v_id and s.owner_id = v_uid
        ) then
            raise exception 'You can only feature your own portfolio apps.';
        end if;
    end if;

    update public.profiles
    set featured_app_ref = v_ref,
        updated_at = now()
    where id = v_uid;

    return jsonb_build_object('ok', true, 'featured_app_ref', v_ref);
end;
$$;

revoke all on function public.set_featured_portfolio_app(text) from public, anon;
grant execute on function public.set_featured_portfolio_app(text) to authenticated;

-- 3. Re-create public lookup RPC to include featured_app_ref
-- (unchanged from 20261228060000 except for featured_app_ref)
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
            'testers_helped_count', greatest(v_testers_helped, coalesce(v_prof.completed_campaigns_count, 0)),
            'featured_app_ref', v_prof.featured_app_ref
        ),
        'showcase_items', v_showcase
    );
end;
$$;

revoke all on function public.get_public_developer_profile(text) from public;
grant execute on function public.get_public_developer_profile(text) to anon, authenticated;

-- 4. Clear featured ref when its showcase item is deleted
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

    update public.profiles
    set featured_app_ref = null
    where id = v_uid
      and featured_app_ref = 'ext:' || p_item_id::text;

    return jsonb_build_object('ok', true);
end;
$$;

revoke all on function public.delete_developer_showcase_item(bigint) from public, anon;
grant execute on function public.delete_developer_showcase_item(bigint) to authenticated;
