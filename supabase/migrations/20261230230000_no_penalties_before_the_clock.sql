-- Testers lose nothing for quiet days while a test waits for its 14 days to start.
--
-- Google only counts once 12 testers are opted in, so the clock (cohort_started_at) starts at 12 testers
-- or when the developer starts it. Before that, missed days used to cost Karma, trust, streaks and the spot,
-- and uninstalling cost 20 Karma even when leaving the same test in BuildGate was free.

-- 1. The test is over for its testers: live, closed, or past its last day.
create or replace function private.is_test_over(p_app public.app_listings)
returns boolean
language sql
stable
set search_path = ''
as $$
    select p_app.graduated_at is not null
        or p_app.live_on_play_at is not null
        or p_app.testing_closed_at is not null
        or coalesce(now() >= p_app.cohort_ends_at, false);
$$;

-- 2. One rule for leaving in BuildGate and for uninstalling. Free when the test is over, for a tester who has
--    finished or never checked in, in the first 24 hours, or when the clock has not started after 7 days.
create or replace function private.is_leaving_free(p_app public.app_listings, p_enr public.enrollments)
returns boolean
language sql
stable
set search_path = ''
as $$
    select private.is_test_over(p_app)
        or (p_app.cohort_ends_at is null and p_enr.status = 'COMPLETED')
        or p_enr.verified_days_count = 0
        or p_enr.enrolled_at > now() - interval '24 hours'
        or (p_app.cohort_started_at is null and p_enr.enrolled_at < now() - interval '7 days');
$$;

-- 3. The day to count missed days from: the last check-in, or the day the clock started if that is later.
--    With no clock it is always yesterday, so nothing is missed. Keep in step with lastCountedDay() in the app.
create or replace function private.last_counted_day(p_last date, p_clock_started timestamptz, p_today date)
returns date
language sql
immutable
set search_path = ''
as $$
    select case
        when p_last >= p_today then p_last
        else least(p_today - 1, greatest(p_last, coalesce((p_clock_started at time zone 'UTC')::date, p_today)))
    end;
$$;

revoke execute on function private.is_test_over(public.app_listings) from public, anon, authenticated;
revoke execute on function private.is_leaving_free(public.app_listings, public.enrollments) from public, anon, authenticated;
revoke execute on function private.last_counted_day(date, timestamptz, date) from public, anon, authenticated;

-- 4. Streaks.
create or replace function private.apply_session_verification(
    p_session_nonce text,
    p_active_seconds integer,
    p_method text,
    p_version_code bigint default null
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_session public.verification_sessions%rowtype;
    v_enrollment public.enrollments%rowtype;
    v_app public.app_listings%rowtype;
    v_today date := (now() at time zone 'UTC')::date;
    v_days_diff integer;
    v_new_streak integer;
    v_new_missed integer;
    v_max_grace integer;
    v_karma integer := 10;
    v_just_completed boolean := false;
    v_early_upgrader boolean := false;
    v_effective_vcode bigint;
begin
    select * into v_session
    from public.verification_sessions
    where session_nonce = p_session_nonce
    for update;

    if not found then
        raise exception 'Verification session not found';
    end if;

    if v_session.completed_at is not null then
        select * into v_enrollment from public.enrollments where id = v_session.enrollment_id;
        return jsonb_build_object(
            'already_verified_today', true,
            'day_number', coalesce(v_enrollment.current_streak, 1),
            'karma_earned', 0
        );
    end if;

    if v_session.expires_at < now() then
        raise exception 'Verification session expired';
    end if;

    select * into v_enrollment
    from public.enrollments
    where id = v_session.enrollment_id
    for update;

    select * into v_app
    from public.app_listings
    where id = v_enrollment.app_id;

    if v_enrollment.last_verified_utc_date = v_today then
        return jsonb_build_object(
            'already_verified_today', true,
            'day_number', v_enrollment.current_streak,
            'karma_earned', 0
        );
    end if;

    v_max_grace := 1 + coalesce(v_enrollment.extra_grace_days, 0);
    v_new_missed := v_enrollment.missed_days_used;
    if v_enrollment.last_verified_utc_date is null then
        v_new_streak := 1;
    else
        v_days_diff := v_today - private.last_counted_day(v_enrollment.last_verified_utc_date, v_app.cohort_started_at, v_today);
        if v_days_diff = 1 then
            v_new_streak := v_enrollment.current_streak + 1;
        elsif v_days_diff = 2 and v_enrollment.missed_days_used < v_max_grace then
            v_new_streak := v_enrollment.current_streak + 1;
            v_new_missed := v_new_missed + 1;
        else
            v_new_streak := 1;
            v_new_missed := 0;
        end if;
    end if;

    v_new_streak := least(v_new_streak, v_app.target_days);
    v_just_completed := (v_enrollment.status <> 'COMPLETED') and (v_new_streak >= v_app.target_days);
    v_effective_vcode := coalesce(p_version_code, v_enrollment.last_seen_version_code, 0);
    v_early_upgrader := (v_app.retest_ping_until is not null and v_app.retest_ping_until > now() and v_effective_vcode >= v_app.min_version_code);

    if p_method = 'VERIFIED_DEEPLINK_HANDSHAKE' then
        v_karma := v_karma + 5;
    end if;
    if v_early_upgrader then
        v_karma := v_karma + 5;
    end if;
    if v_just_completed then
        v_karma := v_karma + 100;
    end if;

    insert into public.daily_verifications (
        enrollment_id, day_number, session_token, verified_utc_date,
        active_duration_seconds, karma_awarded, method
    ) values (
        v_enrollment.id, v_new_streak, p_session_nonce, v_today,
        greatest(p_active_seconds, 0), v_karma, p_method
    );

    update public.enrollments
    set verified_days_count = verified_days_count + 1,
        current_streak = v_new_streak,
        missed_days_used = v_new_missed,
        last_verified_utc_date = v_today,
        last_seen_version_code = coalesce(p_version_code, last_seen_version_code),
        status = case when v_new_streak >= v_app.target_days then 'COMPLETED' else 'ACTIVE' end
    where id = v_enrollment.id;

    update public.verification_sessions
    set completed_at = now(),
        deeplink_verified_at = case when p_method = 'VERIFIED_DEEPLINK_HANDSHAKE' then now() else deeplink_verified_at end
    where id = v_session.id;

    insert into public.karma_ledger (user_id, delta, reason, app_id, note)
    values (
        v_enrollment.tester_id,
        10,
        'DAILY_VERIFICATION',
        v_app.id,
        format('Day %s/%s verified for %s', v_new_streak, v_app.target_days, v_app.title)
    );

    if p_method = 'VERIFIED_DEEPLINK_HANDSHAKE' then
        insert into public.karma_ledger (user_id, delta, reason, app_id, note)
        values (v_enrollment.tester_id, 5, 'DEEPLINK_VERIFIED_BONUS', v_app.id, 'Verified Deep-Link Handshake');
    end if;

    if v_early_upgrader then
        insert into public.karma_ledger (user_id, delta, reason, app_id, note)
        values (v_enrollment.tester_id, 5, 'EARLY_UPGRADER_BONUS', v_app.id, 'Early Upgrader bonus on ' || v_app.current_build_version);
    end if;

    if v_just_completed then
        insert into public.karma_ledger (user_id, delta, reason, app_id, note)
        values (v_enrollment.tester_id, 100, 'DAY_14_COMPLETION_BONUS', v_app.id, format('Completed %s-day closed test!', v_app.target_days));
    end if;

    update public.profiles
    set karma_points = karma_points + v_karma,
        completed_campaigns_count = completed_campaigns_count + (case when v_just_completed then 1 else 0 end),
        trusted_score = case
            when v_just_completed then least(5.00, round((trusted_score + 0.15)::numeric, 2))
            else trusted_score
        end,
        updated_at = now()
    where id = v_enrollment.tester_id;

    return jsonb_build_object(
        'already_verified_today', false,
        'day_number', v_new_streak,
        'karma_earned', v_karma,
        'early_upgrader_bonus', v_early_upgrader,
        'campaign_completed', v_just_completed
    );
end;
$$;

-- 5. Quiet testers.
create or replace function public.sweep_inactive_enrollments(
    p_app_id bigint default null
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_today date := (now() at time zone 'UTC')::date;
    v_row record;
    v_dropped integer := 0;
    v_karma integer;
    v_deduct integer;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    for v_row in
        select
            e.id as enrollment_id,
            e.app_id,
            e.tester_id,
            e.verified_days_count,
            e.last_verified_utc_date,
            e.extra_grace_days,
            a.title as app_title
        from public.enrollments e
        join public.app_listings a on a.id = e.app_id
        where e.status = 'ACTIVE'
          and not private.is_test_over(a)
          -- Nobody is late until the 14 days have started.
          and a.cohort_started_at is not null
          and (p_app_id is null or e.app_id = p_app_id)
          and (
              (e.last_verified_utc_date is not null and (v_today - private.last_counted_day(e.last_verified_utc_date, a.cohort_started_at, v_today)) > (2 + coalesce(e.extra_grace_days, 0)))
              or (e.last_verified_utc_date is null and greatest(e.enrolled_at, a.cohort_started_at) < now() - interval '3 days')
          )
        for update of e skip locked
    loop
        update public.enrollments
        set status = 'DROPPED_INACTIVE',
            current_streak = 0
        where id = v_row.enrollment_id;

        select karma_points into v_karma
        from public.profiles
        where id = v_row.tester_id
        for update;

        v_deduct := least(coalesce(v_karma, 0), 10);

        update public.profiles
        set karma_points = greatest(0, karma_points - 10),
            trusted_score = greatest(1.00, round((trusted_score - 0.25)::numeric, 2)),
            updated_at = now()
        where id = v_row.tester_id;

        if v_deduct > 0 then
            insert into public.karma_ledger (user_id, delta, reason, app_id, note)
            values (
                v_row.tester_id,
                -v_deduct,
                'INACTIVE_DROPOUT_PENALTY',
                v_row.app_id,
                'Removed for 3+ days inactivity on ' || left(v_row.app_title, 40)
            );
        end if;

        insert into public.notifications (user_id, type, title, body, target_app_id)
        values (
            v_row.tester_id,
            'SYSTEM',
            '⏳ Removed from ' || left(v_row.app_title, 36) || ' for Inactivity',
            'You missed 3+ daily check-ins, so your slot was freed for another tester (-10⚡, -0.25★ Trust Score).',
            v_row.app_id
        );

        v_dropped := v_dropped + 1;
    end loop;

    return jsonb_build_object(
        'dropped_count', v_dropped,
        'app_id', p_app_id
    );
end;
$$;

-- 6. Leaving in BuildGate.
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

    v_is_grace := private.is_leaving_free(v_app, v_enr)
        or (v_clean_reason = 'CRASHES_ON_LAUNCH' and v_has_feedback);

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

-- 7. Uninstalling.
create or replace function public.record_early_uninstall_penalty(
    p_enrollment_id bigint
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
    v_karma integer;
    v_deduct integer;
    v_target_days integer;
    v_app_label text;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    select * into v_enr
    from public.enrollments
    where id = p_enrollment_id
    for update;

    if not found or v_enr.tester_id is distinct from v_uid then
        raise exception 'Enrollment not found for caller';
    end if;

    select * into v_app
    from public.app_listings
    where id = v_enr.app_id;

    -- Nothing to do once the test is over, or for someone who never checked in
    if private.is_test_over(v_app) or v_enr.status <> 'ACTIVE' or v_enr.verified_days_count <= 0 then
        return jsonb_build_object('penalty_applied', false);
    end if;

    v_target_days := coalesce(v_app.target_days, 14);
    v_app_label := left(coalesce(nullif(trim(v_app.title), ''), 'closed-test app'), 45);

    -- Same rule as leaving in BuildGate: the spot opens up, and nothing is taken.
    if private.is_leaving_free(v_app, v_enr) then
        update public.enrollments
        set status = 'DROPPED_UNINSTALLED',
            current_streak = 0
        where id = p_enrollment_id;

        insert into public.notifications (user_id, type, title, body, target_app_id)
        values (
            v_uid,
            'SYSTEM',
            'You left ' || v_app_label,
            'You uninstalled it, so your spot is open for another tester. This did not cost you any Karma or trust.',
            v_enr.app_id
        );

        return jsonb_build_object('penalty_applied', false);
    end if;

    select karma_points into v_karma
    from public.profiles
    where id = v_uid
    for update;

    v_deduct := least(coalesce(v_karma, 0), 20);

    update public.enrollments
    set status = 'DROPPED_UNINSTALLED',
        current_streak = 0
    where id = p_enrollment_id;

    update public.profiles
    set karma_points = greatest(0, karma_points - 20),
        trusted_score = greatest(1.0, round((trusted_score - 0.3)::numeric, 1)),
        updated_at = now()
    where id = v_uid;

    if v_deduct > 0 then
        insert into public.karma_ledger (user_id, delta, reason, app_id, note)
        values (
            v_uid,
            -v_deduct,
            'EARLY_UNINSTALL_PENALTY',
            v_enr.app_id,
            format('Uninstalled %s before Day %s', v_app_label, v_target_days)
        );
    end if;

    insert into public.notifications (user_id, type, title, body, target_app_id)
    values (
        v_uid,
        'SYSTEM',
        '⚠️ Removed from ' || v_app_label || ' (Uninstalled Early)',
        format('%s was detected as uninstalled before Day %s, so your slot was freed (-%s⚡, -0.3★ Trust Score).',
            v_app_label,
            v_target_days,
            v_deduct
        ),
        v_enr.app_id
    );

    return jsonb_build_object(
        'penalty_applied', true,
        'karma_deducted', v_deduct,
        'app_title', v_app_label
    );
end;
$$;
