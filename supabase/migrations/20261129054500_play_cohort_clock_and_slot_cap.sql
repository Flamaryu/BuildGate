-- ============================================================================
-- Google Play Cohort Clock (Warm-Up + Synced Safe-to-Uninstall Date),
-- Manual Owner Start + External Testers Count, and Roster Slot Cap (16/16)
-- ============================================================================

-- 1. Add Cohort Clock & External Testers columns to public.app_listings
alter table public.app_listings
    add column if not exists cohort_started_at timestamptz,
    add column if not exists cohort_ends_at timestamptz,
    add column if not exists external_testers_count integer not null default 0 check (external_testers_count between 0 and 50);

-- 2. Update public.app_discovery_feed view (append new columns at the end for 42P16 safety)
create or replace view public.app_discovery_feed
with (security_invoker = true)
as
select
    a.id,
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
    count(e.id) filter (where e.status in ('ACTIVE', 'COMPLETED'))::integer as active_testers_count,
    count(e.id) filter (where e.status = 'COMPLETED')::integer as completed_testers_count,
    (
        (
            (
                (coalesce(p.karma_points, 50) * 2)
                + (count(e.id) filter (where e.status in ('ACTIVE', 'COMPLETED'))::integer * 5)
            ) * (
                case when exists (
                    select 1 from public.feedback_items f
                    where f.app_id = a.id
                      and f.status = 'OPEN'
                      and f.created_at < now() - interval '7 days'
                ) then 0.75 else 1.0 end
            )
        )::integer
        + (case when a.featured_until is not null and a.featured_until > now() then 500 else 0 end)
    ) as discovery_score,
    a.featured_until,
    a.priority_bounty_remaining,
    a.retest_ping_until,
    a.veteran_wave_until,
    a.cohort_started_at,
    a.cohort_ends_at,
    a.external_testers_count
from public.app_listings a
left join public.profiles p on p.id = a.owner_id
left join public.enrollments e on e.app_id = a.id
where a.is_active = true
group by a.id, p.karma_points;

-- 3. Owner RPC: Manually start Play Cohort Clock (with optional external testers count)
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
                'Keep ' || v_app.title || ' installed through ' || to_char(v_ends at time zone 'utc', 'YYYY-MM-DD') || ' (' || v_app.target_days || ' days).',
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

revoke all on function public.start_play_cohort_clock(bigint, integer) from public;
grant execute on function public.start_play_cohort_clock(bigint, integer) to authenticated;

-- 4. Update start_test_session: enforce target_testers slot cap & auto-start clock at 12 testers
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
            'Play cohort clock started! Keep installed through ' || to_char(v_ends at time zone 'utc', 'YYYY-MM-DD') || '.',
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

-- 5. Update unenroll_from_app: free exit after cohort_ends_at OR if Warm-Up stalled > 7 days
create or replace function public.unenroll_from_app(
    p_app_id bigint,
    p_reason text default 'STEPPING_AWAY'
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_enr public.enrollments%rowtype;
    v_app public.app_listings%rowtype;
    v_clean_reason text := upper(coalesce(nullif(trim(p_reason), ''), 'STEPPING_AWAY'));
    v_has_feedback boolean := false;
    v_is_grace boolean := false;
    v_penalty_applied boolean := false;
    v_karma_delta integer := 0;
    v_trust_delta numeric(3,2) := 0.00;
    v_reason_label text;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    if v_clean_reason not in ('CANT_INSTALL', 'CRASHES_ON_LAUNCH', 'STEPPING_AWAY') then
        v_clean_reason := 'STEPPING_AWAY';
    end if;

    select * into v_enr
    from public.enrollments
    where app_id = p_app_id
      and tester_id = v_uid
    for update;

    if v_enr.id is null then
        return jsonb_build_object(
            'unenrolled', false,
            'penalty_applied', false,
            'karma_delta', 0,
            'trust_delta', 0
        );
    end if;

    select * into v_app
    from public.app_listings
    where id = p_app_id;

    select exists (
        select 1 from public.feedback_items
        where app_id = p_app_id
          and author_id = v_uid
    ) into v_has_feedback;

    -- Free exit if:
    -- 1) Cohort finished (now() >= cohort_ends_at) OR enrollment completed without active cohort
    -- 2) 0 verified days OR within 24h of enrolling
    -- 3) Warm-Up stalled: cohort never started after 7+ days since enrollment (anti-trap!)
    -- 4) Leaving due to CRASHES_ON_LAUNCH AND actually filed a bug/feedback report
    v_is_grace := (
        (v_app.cohort_ends_at is not null and now() >= v_app.cohort_ends_at)
        or (v_app.cohort_ends_at is null and v_enr.status = 'COMPLETED')
        or v_enr.verified_days_count = 0
        or v_enr.enrolled_at > (now() - interval '24 hours')
        or (v_app.cohort_started_at is null and v_enr.enrolled_at < (now() - interval '7 days'))
        or (v_clean_reason = 'CRASHES_ON_LAUNCH' and v_has_feedback)
    );

    if not v_is_grace then
        v_penalty_applied := true;
        v_karma_delta := -15;
        v_trust_delta := -0.25;

        update public.profiles
        set karma_points = greatest(0, karma_points - 15),
            trusted_score = greatest(1.00, trusted_score - 0.25),
            updated_at = now()
        where id = v_uid;

        insert into public.karma_ledger (user_id, app_id, delta, reason, note)
        values (
            v_uid,
            p_app_id,
            -15,
            'EARLY_UNINSTALL_PENALTY',
            'Left ' || coalesce(v_app.title, 'campaign') || ' early on Day ' || v_enr.verified_days_count
        );
    end if;

    delete from public.enrollments
    where id = v_enr.id;

    if v_app.owner_id is not null and v_app.owner_id is distinct from v_uid
       and v_clean_reason in ('CANT_INSTALL', 'CRASHES_ON_LAUNCH') then
        v_reason_label := case v_clean_reason
            when 'CANT_INSTALL' then 'Could not install / device incompatible — double-check your Google Group & Play Opt-In link.'
            else 'App crashed on launch during testing.'
        end;

        insert into public.notifications (user_id, type, title, body, target_app_id)
        values (
            v_app.owner_id,
            'TESTER_LEFT',
            'Tester left ' || coalesce(v_app.title, 'your app'),
            v_reason_label,
            p_app_id
        );
    end if;

    return jsonb_build_object(
        'unenrolled', true,
        'app_id', p_app_id,
        'reason', v_clean_reason,
        'penalty_applied', v_penalty_applied,
        'karma_delta', v_karma_delta,
        'trust_delta', v_trust_delta
    );
end;
$$;
