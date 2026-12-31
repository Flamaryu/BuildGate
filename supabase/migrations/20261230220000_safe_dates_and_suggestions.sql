-- ============================================================================
--   1. "Keep it installed until" is the first full day after the test ends, in each tester's
--      own time zone. It was the UTC date of the end, which could be hours too early.
--   2. The tester record also counts accepted ideas and UX reports, apart from bugs.
-- ============================================================================

-- 1. Keep in step with safeUninstallDay() in the app and formatSafeDay() on the website
create or replace function private.safe_uninstall_day(p_ends_at timestamptz, p_user_id uuid)
returns text
language sql
stable
security definer
set search_path = ''
as $$
    select to_char(
        (p_ends_at at time zone 'utc')
            + make_interval(mins => coalesce((
                select p.timezone_offset_minutes from public.profiles p where p.id = p_user_id
            ), 0))
            + interval '1 day',
        'YYYY-MM-DD'
    );
$$;

revoke all on function private.safe_uninstall_day(timestamptz, uuid) from public, anon, authenticated;

-- Unchanged from 20261129054500 except for the date
create or replace function public.start_play_cohort_clock(
    p_app_id bigint,
    p_external_testers integer default 0
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_app public.app_listings%rowtype;
    v_ext integer := greatest(0, least(50, coalesce(p_external_testers, 0)));
    v_started timestamptz;
    v_ends timestamptz;
    v_notified integer := 0;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    select * into v_app
    from public.app_listings
    where id = p_app_id
    for update;

    if v_app.id is null or v_app.owner_id is distinct from v_uid then
        raise exception 'Only the app owner can start the Play cohort clock';
    end if;

    v_started := coalesce(v_app.cohort_started_at, now());
    v_ends := v_started + make_interval(days => greatest(14, v_app.target_days));

    update public.app_listings
    set external_testers_count = v_ext,
        cohort_started_at = v_started,
        cohort_ends_at = v_ends
    where id = p_app_id;

    -- Notify enrolled testers once when the cohort clock officially starts
    if v_app.cohort_started_at is null then
        with inserted as (
            insert into public.notifications (user_id, type, title, body, target_app_id)
            select distinct e.tester_id,
                'COHORT_STARTED',
                '🚀 Play Cohort Clock Started: ' || v_app.title,
                'Keep ' || v_app.title || ' installed until ' || private.safe_uninstall_day(v_ends, e.tester_id) || ' (' || v_app.target_days || ' days).',
                p_app_id
            from public.enrollments e
            where e.app_id = p_app_id
              and e.status in ('ACTIVE', 'COMPLETED')
              and e.tester_id is distinct from v_uid
            returning id
        )
        select count(*) into v_notified from inserted;
    end if;

    return jsonb_build_object(
        'app_id', p_app_id,
        'cohort_started_at', v_started,
        'cohort_ends_at', v_ends,
        'external_testers_count', v_ext,
        'notified_testers', v_notified
    );
end;
$$;

-- Unchanged from 20261229010000 except for the date
create or replace function public.start_test_session(p_app_id bigint)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_app public.app_listings%rowtype;
    v_enrollment public.enrollments%rowtype;
    v_existing_id bigint;
    v_active_count integer := 0;
    v_nonce text;
    v_session_id bigint;
    v_ends timestamptz;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    select * into v_app
    from public.app_listings
    where id = p_app_id
    for update;

    if v_app.id is null then
        raise exception 'App campaign not found';
    end if;

    -- Nobody can join, or rejoin on an old enrollment, once the test is over.
    if v_app.graduated_at is not null or v_app.live_on_play_at is not null or v_app.testing_closed_at is not null then
        raise exception 'Testing for this app has ended';
    end if;

    select id into v_existing_id
    from public.enrollments
    where app_id = p_app_id
      and tester_id = v_uid;

    select count(*)::integer into v_active_count
    from public.enrollments
    where app_id = p_app_id
      and status in ('ACTIVE', 'COMPLETED');

    -- Enforce roster slot cap for brand-new enrollments (existing testers can always continue)
    if v_existing_id is null and v_active_count >= v_app.target_testers then
        raise exception 'Roster is full (% / % testers). Check back if a slot opens up.', v_active_count, v_app.target_testers;
    end if;

    insert into public.enrollments (app_id, tester_id, status)
    values (p_app_id, v_uid, 'ACTIVE')
    on conflict (app_id, tester_id) do update
        set status = case
            when public.enrollments.status = 'COMPLETED' then 'COMPLETED'
            else 'ACTIVE'
        end
    returning * into v_enrollment;

    -- Re-check active count and auto-start Play Cohort Clock once combined testers reach 12
    if v_existing_id is null then
        v_active_count := v_active_count + 1;
    end if;

    if v_app.cohort_started_at is null and (v_active_count + coalesce(v_app.external_testers_count, 0)) >= 12 then
        v_ends := now() + make_interval(days => greatest(14, v_app.target_days));
        update public.app_listings
        set cohort_started_at = now(),
            cohort_ends_at = v_ends
        where id = p_app_id;

        insert into public.notifications (user_id, type, title, body, target_app_id)
        select distinct e.tester_id,
            'COHORT_STARTED',
            '🚀 12 Testers Reached: ' || v_app.title,
            'Play cohort clock started! Keep installed until ' || private.safe_uninstall_day(v_ends, e.tester_id) || '.',
            p_app_id
        from public.enrollments e
        where e.app_id = p_app_id
          and e.status in ('ACTIVE', 'COMPLETED')
          and e.tester_id is distinct from v_app.owner_id;
    end if;

    v_nonce := 'bg_' || replace(gen_random_uuid()::text, '-', '');

    insert into public.verification_sessions (enrollment_id, tester_id, session_nonce)
    values (v_enrollment.id, v_uid, v_nonce)
    returning id into v_session_id;

    return jsonb_build_object(
        'session_id', v_session_id,
        'enrollment_id', v_enrollment.id,
        'session_nonce', v_nonce
    );
end;
$$;

-- 2. Unchanged from 20261229010000 except for suggestions_accepted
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
        select e.app_id, e.verified_days_count as days, (
                   coalesce(a.graduated_at, a.live_on_play_at) is not null
                   or e.status = 'COMPLETED'
                   or e.verified_days_count >= a.target_days
               ) as is_finished
        from public.enrollments e
        join public.app_listings a on a.id = e.app_id
        where e.tester_id = v_prof.id
          and a.owner_id is distinct from v_prof.id
          and e.verified_days_count >= 1
    ),
    apps as (
        select a.id, a.title, a.category, a.icon_url, a.package_name, a.target_days,
               (coalesce(a.graduated_at, a.live_on_play_at) is not null) as is_live,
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
        'suggestions_accepted', (
            select count(*)
            from public.feedback_items f
            join public.app_listings a on a.id = f.app_id
            where f.author_id = v_prof.id
              and a.owner_id is distinct from v_prof.id
              and f.category in ('IDEA', 'UX_FRICTION')
              and f.status in ('IN_PROGRESS', 'FIXED')
        ),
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
