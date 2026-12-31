-- A check-in day ends at the tester's own midnight, not at midnight UTC.
--
-- Google only asks for 14 days in a row opted in; daily check-ins are BuildGate's own rule.
-- last_verified_utc_date stays, because app versions up to 1.1.7 read it to know whether today is done.
-- Someone whose app has never sent a time zone counts as UTC, exactly as before.

alter table public.enrollments add column last_verified_local_date date;
alter table public.profiles add column timezone_set_at timestamptz;

update public.enrollments set last_verified_local_date = last_verified_utc_date;

-- Two local days can fall inside one UTC day. The row lock in apply_session_verification stops double check-ins.
alter table public.daily_verifications drop constraint daily_verifications_enrollment_id_verified_utc_date_key;

-- 1. The calendar day of a moment, where this person is.
create or replace function private.local_day(p_at timestamptz, p_user_id uuid)
returns date
language sql
stable
set search_path = ''
as $$
    select (
        (p_at at time zone 'UTC')
        + make_interval(mins => coalesce(
            (select p.timezone_offset_minutes from public.profiles p where p.id = p_user_id), 0
        ))
    )::date;
$$;

-- 2. The day to count missed days from: the last check-in, or the day the clock started if that is later.
--    With no clock it is always yesterday, so nothing is missed. Keep in step with lastCountedDay() in the app.
drop function private.last_counted_day(date, timestamptz, date);
create function private.last_counted_day(p_last date, p_clock_started date, p_today date)
returns date
language sql
immutable
set search_path = ''
as $$
    select case
        when p_last >= p_today then p_last
        else least(p_today - 1, greatest(p_last, coalesce(p_clock_started, p_today)))
    end;
$$;

-- 3. Used once per person, when their time zone is first known.
create or replace function private.move_check_ins_to_local_day(p_user_id uuid, p_offset_minutes integer)
returns void
language sql
security definer
set search_path = ''
as $$
    update public.enrollments e
    set last_verified_local_date = (
        select ((max(d.verified_at) at time zone 'UTC') + make_interval(mins => p_offset_minutes))::date
        from public.daily_verifications d
        where d.enrollment_id = e.id
    )
    where e.tester_id = p_user_id
      and exists (select 1 from public.daily_verifications d where d.enrollment_id = e.id);
$$;

revoke execute on function private.local_day(timestamptz, uuid) from public, anon, authenticated;
revoke execute on function private.last_counted_day(date, date, date) from public, anon, authenticated;
revoke execute on function private.move_check_ins_to_local_day(uuid, integer) from public, anon, authenticated;

-- The few people whose time zone is already known.
select private.move_check_ins_to_local_day(p.id, p.timezone_offset_minutes)
from public.profiles p where p.timezone_offset_minutes <> 0;
update public.profiles set timezone_set_at = now() where timezone_offset_minutes <> 0;

-- 4. Check-ins and streaks.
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
    v_today date; -- where the tester is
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

    v_today := private.local_day(now(), v_enrollment.tester_id);

    -- Later than today means they flew west after checking in.
    if v_enrollment.last_verified_local_date >= v_today then
        return jsonb_build_object(
            'already_verified_today', true,
            'day_number', v_enrollment.current_streak,
            'karma_earned', 0
        );
    end if;

    v_max_grace := 1 + coalesce(v_enrollment.extra_grace_days, 0);
    v_new_missed := v_enrollment.missed_days_used;
    if v_enrollment.last_verified_local_date is null then
        v_new_streak := 1;
    else
        v_days_diff := v_today - private.last_counted_day(
            v_enrollment.last_verified_local_date,
            private.local_day(v_app.cohort_started_at, v_enrollment.tester_id),
            v_today
        );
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
        v_enrollment.id, v_new_streak, p_session_nonce, (now() at time zone 'UTC')::date,
        greatest(p_active_seconds, 0), v_karma, p_method
    );

    update public.enrollments
    set verified_days_count = verified_days_count + 1,
        current_streak = v_new_streak,
        missed_days_used = v_new_missed,
        last_verified_local_date = v_today,
        last_verified_utc_date = (now() at time zone 'UTC')::date, -- read by app versions up to 1.1.7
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
              (e.last_verified_local_date is not null
                  and private.local_day(now(), e.tester_id) - private.last_counted_day(
                      e.last_verified_local_date,
                      private.local_day(a.cohort_started_at, e.tester_id),
                      private.local_day(now(), e.tester_id)
                  ) > (2 + coalesce(e.extra_grace_days, 0)))
              or (e.last_verified_local_date is null and greatest(e.enrolled_at, a.cohort_started_at) < now() - interval '3 days')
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

-- 6. Reminders from the developer.
create or replace function public.nudge_pending_testers(
    p_app_id bigint
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_owner_id uuid;
    v_app_title text;
    v_recent_nudge boolean := false;
    v_nudged_count integer := 0;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    select owner_id, title into v_owner_id, v_app_title
    from public.app_listings
    where id = p_app_id;

    if v_owner_id is null or v_owner_id is distinct from v_uid then
        raise exception 'Only the app owner can nudge enrolled testers';
    end if;

    -- Rate limit: 1 nudge per app per 24 hours
    select exists (
        select 1
        from public.notifications
        where target_app_id = p_app_id
          and type = 'DAILY_NUDGE'
          and created_at > (now() - interval '24 hours')
    ) into v_recent_nudge;

    if v_recent_nudge then
        raise exception 'You already nudged testers for this app in the last 24 hours.';
    end if;

    with pending_testers as (
        select distinct e.tester_id
        from public.enrollments e
        where e.app_id = p_app_id
          and e.status = 'ACTIVE'
          and e.tester_id is distinct from v_uid
          and (e.last_verified_local_date is null or e.last_verified_local_date < private.local_day(now(), e.tester_id))
    ),
    inserted as (
        insert into public.notifications (user_id, type, title, body, target_app_id)
        select
            pt.tester_id,
            'DAILY_NUDGE',
            '⏰ Daily Check-In Reminder: ' || coalesce(v_app_title, 'Closed Test'),
            'Complete your 60s check-in today to protect your 14-day streak and earn +10⚡ Karma!',
            p_app_id
        from pending_testers pt
        returning id
    )
    select count(*) into v_nudged_count from inserted;

    return jsonb_build_object(
        'nudged_count', v_nudged_count,
        'app_id', p_app_id,
        'app_title', coalesce(v_app_title, '')
    );
end;
$$;

-- 7. Check-ins from the built-in link.
create or replace function public.record_deeplink_heartbeat_service(
    p_package_name text,
    p_tester_token text default null,
    p_anon_install_hash text default null,
    p_active_seconds integer default 0,
    p_version_code bigint default null,
    p_os_version text default null,
    p_device_model text default null,
    p_device_type text default null,
    p_screen_resolution text default null,
    p_screen_dpi integer default null,
    p_app_version_name text default null
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_app public.app_listings%rowtype;
    v_enr public.enrollments%rowtype;
    v_today date := (now() at time zone 'UTC')::date;
    v_clean_token text := nullif(trim(coalesce(p_tester_token, '')), '');
    v_clean_hash text := nullif(trim(coalesce(p_anon_install_hash, '')), '');
    v_secs integer := greatest(0, least(86400, coalesce(p_active_seconds, 0)));
    v_os text := null;
    v_model text := null;
    v_dtype text := null;
    v_res text := null;
    v_dpi integer := null;
    v_vname text := null;
    v_nonce text;
    v_outcome jsonb;
    v_already boolean := false;
    v_day_num integer;
    v_karma integer;
begin
    select * into v_app
    from public.app_listings
    where package_name = trim(coalesce(p_package_name, ''))
      and is_active = true
    limit 1;

    if v_app.id is null then
        raise exception 'App listing not found for package %', p_package_name;
    end if;

    -- Server-side gate: only accept & sanitize non-PII device specs when developer enabled collect_device_specs
    if coalesce(v_app.collect_device_specs, false) then
        v_os := left(nullif(trim(coalesce(p_os_version, '')), ''), 64);
        v_model := left(nullif(trim(coalesce(p_device_model, '')), ''), 80);
        v_dtype := case lower(trim(coalesce(p_device_type, '')))
            when 'phone' then 'Phone'
            when 'tablet' then 'Tablet'
            when 'foldable' then 'Foldable'
            when 'desktop/tv' then 'Desktop/TV'
            when 'desktop' then 'Desktop/TV'
            when 'tv' then 'Desktop/TV'
            else null
        end;
        v_res := left(nullif(trim(coalesce(p_screen_resolution, '')), ''), 32);
        v_dpi := case
            when p_screen_dpi is not null and p_screen_dpi between 72 and 1200 then p_screen_dpi
            else null
        end;
        v_vname := left(nullif(trim(coalesce(p_app_version_name, '')), ''), 40);
    end if;

    -- Branch A: BuildGate Tester (opaque deeplink_tester_token present)
    if v_clean_token is not null then
        select * into v_enr
        from public.enrollments
        where deeplink_tester_token = v_clean_token
          and app_id = v_app.id
        for update;

        if v_enr.id is null then
            raise exception 'Invalid tester token for package %', p_package_name;
        end if;

        -- Prevent double-counting: prune any prior anonymous pings for this install
        if v_clean_hash is not null then
            delete from public.external_tester_daily_pings
            where app_id = v_app.id
              and anon_install_hash = v_clean_hash;
        end if;

        update public.enrollments
        set last_seen_version_code = coalesce(p_version_code, last_seen_version_code),
            os_version = coalesce(v_os, os_version),
            device_model = coalesce(v_model, device_model),
            device_type = coalesce(v_dtype, device_type),
            screen_resolution = coalesce(v_res, screen_resolution),
            screen_dpi = coalesce(v_dpi, screen_dpi),
            app_version_name = coalesce(v_vname, app_version_name)
        where id = v_enr.id;

        if v_secs < 60 then
            return jsonb_build_object(
                'tester_type', 'buildgate',
                'verified', false,
                'recorded_seconds', v_secs,
                'device_specs_stored', coalesce(v_app.collect_device_specs, false) and (v_os is not null or v_model is not null),
                'already_verified_today', (coalesce(v_enr.last_verified_local_date >= private.local_day(now(), v_enr.tester_id), false))
            );
        end if;

        if coalesce(v_enr.last_verified_local_date >= private.local_day(now(), v_enr.tester_id), false) then
            return jsonb_build_object(
                'tester_type', 'buildgate',
                'verified', true,
                'already_verified_today', true,
                'day_number', v_enr.current_streak,
                'karma_earned', 0
            );
        end if;

        v_nonce := 'bg_auto_' || encode(extensions.gen_random_bytes(12), 'hex');
        insert into public.verification_sessions (
            enrollment_id, tester_id, session_nonce, expires_at
        ) values (
            v_enr.id, v_enr.tester_id, v_nonce, now() + interval '10 minutes'
        );

        v_outcome := private.apply_session_verification(
            v_nonce,
            v_secs,
            'VERIFIED_DEEPLINK_HANDSHAKE',
            p_version_code
        );

        v_already := coalesce((v_outcome->>'already_verified_today')::boolean, false);
        v_day_num := coalesce((v_outcome->>'day_number')::integer, v_enr.current_streak);
        v_karma := coalesce((v_outcome->>'karma_earned')::integer, 15);

        if not v_already then
            insert into public.notifications (user_id, type, title, body, target_app_id)
            values (
                v_enr.tester_id,
                'SYSTEM',
                '✅ Day ' || v_day_num || '/' || v_app.target_days || ' Auto-Verified!',
                'Your 60s session in ' || left(v_app.title, 40) || ' was verified automatically (+' || v_karma || '⚡ Karma).',
                v_app.id
            );
        end if;

        return jsonb_build_object(
            'tester_type', 'buildgate',
            'verified', true,
            'already_verified_today', v_already,
            'day_number', v_day_num,
            'karma_earned', v_karma,
            'device_specs_stored', coalesce(v_app.collect_device_specs, false) and (v_os is not null or v_model is not null)
        );
    end if;

    -- Branch B: External Tester (no BuildGate token; anonymous per-install hash)
    if v_clean_hash is null then
        raise exception 'Either bg_tester_token or install_id is required';
    end if;

    insert into public.external_tester_daily_pings (
        app_id, ping_utc_date, anon_install_hash, max_active_seconds, app_version_code,
        os_version, device_model, device_type, screen_resolution, screen_dpi, app_version_name,
        updated_at
    ) values (
        v_app.id, v_today, v_clean_hash, v_secs, p_version_code,
        v_os, v_model, v_dtype, v_res, v_dpi, v_vname,
        now()
    )
    on conflict (app_id, ping_utc_date, anon_install_hash) do update
        set max_active_seconds = greatest(public.external_tester_daily_pings.max_active_seconds, excluded.max_active_seconds),
            app_version_code = coalesce(excluded.app_version_code, public.external_tester_daily_pings.app_version_code),
            os_version = coalesce(excluded.os_version, public.external_tester_daily_pings.os_version),
            device_model = coalesce(excluded.device_model, public.external_tester_daily_pings.device_model),
            device_type = coalesce(excluded.device_type, public.external_tester_daily_pings.device_type),
            screen_resolution = coalesce(excluded.screen_resolution, public.external_tester_daily_pings.screen_resolution),
            screen_dpi = coalesce(excluded.screen_dpi, public.external_tester_daily_pings.screen_dpi),
            app_version_name = coalesce(excluded.app_version_name, public.external_tester_daily_pings.app_version_name),
            updated_at = now();

    return jsonb_build_object(
        'tester_type', 'external',
        'recorded_seconds', v_secs,
        'ping_utc_date', v_today,
        'device_specs_stored', coalesce(v_app.collect_device_specs, false) and (v_os is not null or v_model is not null)
    );
end;
$$;

-- 8. Saving a time zone.
create or replace function public.update_notification_preferences(
    p_notify_community_launches boolean default null,
    p_notify_new_apps_digest boolean default null,
    p_timezone_offset_minutes integer default null
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_clamped_tz integer;
    v_row public.profiles%rowtype;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    v_clamped_tz := case
        when p_timezone_offset_minutes is not null
            then greatest(-720, least(840, p_timezone_offset_minutes))
        else null
    end;

    -- First time we learn where someone is: their last check-in was stored by UTC day, so move it to their own day.
    -- Only once. Doing it on every change would let a changed clock open a new day.
    if v_clamped_tz is not null and exists (
        select 1 from public.profiles where id = v_uid and timezone_set_at is null
    ) then
        perform private.move_check_ins_to_local_day(v_uid, v_clamped_tz);
    end if;

    update public.profiles
    set notify_community_launches = coalesce(p_notify_community_launches, notify_community_launches),
        notify_new_apps_digest = coalesce(p_notify_new_apps_digest, notify_new_apps_digest),
        timezone_offset_minutes = coalesce(v_clamped_tz, timezone_offset_minutes),
        timezone_set_at = case when v_clamped_tz is null then timezone_set_at else coalesce(timezone_set_at, now()) end,
        updated_at = now()
    where id = v_uid
    returning * into v_row;

    return jsonb_build_object(
        'notify_community_launches', coalesce(v_row.notify_community_launches, true),
        'notify_new_apps_digest', coalesce(v_row.notify_new_apps_digest, true),
        'timezone_offset_minutes', coalesce(v_row.timezone_offset_minutes, 0)
    );
end;
$$;
