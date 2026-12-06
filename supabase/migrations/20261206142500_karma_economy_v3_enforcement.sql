-- ============================================================================
-- Karma Economy v3 Enforcement:
--  1. BUILD_RETEST_PING (-30⚡) notifies all active testers (triggers FCM!)
--     and pays +5⚡ EARLY_UPGRADER_BONUS when verifying on latest build within 24h
--  2. VETERAN_WAVE (-75⚡) boosts discovery_score (+250) and notifies 4.5★+ veterans
--  3. EXTRA_GRACE_SHIELD honored in apply_session_verification
--  4. Trust Score recovery (+0.15★ up to 5.00★) on closed-test completion
--  5. sweep_inactive_enrollments(p_app_id) removes ghost testers (DROPPED_INACTIVE),
--     frees roster slots, deducts -10⚡ & -0.25★ Trust Score, and notifies them
-- ============================================================================

-- 1. Expand karma_ledger reason constraint
alter table public.karma_ledger
    drop constraint if exists karma_ledger_reason_check;

alter table public.karma_ledger
    add constraint karma_ledger_reason_check check (reason in (
        'SIGNUP_WELCOME',
        'DAILY_VERIFICATION',
        'DEEPLINK_VERIFIED_BONUS',
        'TRIAGED_BUG_BOUNTY',
        'DAY_14_COMPLETION_BONUS',
        'EARLY_UPGRADER_BONUS',
        'FEATURED_SPOTLIGHT_SPEND',
        'PRIORITY_BOUNTY_POOL_SPEND',
        'BUILD_RETEST_PING_SPEND',
        'VETERAN_WAVE_SPEND',
        'EXTRA_GRACE_SHIELD_SPEND',
        'EARLY_UNINSTALL_PENALTY',
        'SPAM_REPORT_PENALTY',
        'GHOST_ENROLLMENT_TIMEOUT',
        'EARLY_UNENROLL_PENALTY',
        'INACTIVE_DROPOUT_PENALTY'
    ));

-- 2. Update public.app_discovery_feed to honor VETERAN_WAVE (+250 discovery_score for 72h)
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
        + (case when a.veteran_wave_until is not null and a.veteran_wave_until > now() then 250 else 0 end)
    ) as discovery_score,
    a.featured_until,
    a.priority_bounty_remaining,
    a.retest_ping_until,
    a.veteran_wave_until,
    a.cohort_started_at,
    a.cohort_ends_at,
    a.external_testers_count,
    a.graduated_at,
    a.production_play_url,
    a.graduation_note
from public.app_listings a
left join public.profiles p on p.id = a.owner_id
left join public.enrollments e on e.app_id = a.id
where a.is_active = true
group by a.id, p.karma_points;

-- 3. Upgrade spend_karma_for_app_boost so BUILD_RETEST_PING & VETERAN_WAVE actually fire notifications (FCM!)
create or replace function public.spend_karma_for_app_boost(
    p_app_id bigint,
    p_boost_type text
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_app public.app_listings%rowtype;
    v_karma integer;
    v_cost integer;
    v_reason text;
    v_note text;
    v_notified integer := 0;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    select * into v_app
    from public.app_listings
    where id = p_app_id
    for update;

    if not found then
        raise exception 'App listing not found';
    end if;

    if v_app.owner_id is distinct from v_uid then
        raise exception 'Only the app owner can purchase boosts for this app';
    end if;

    case p_boost_type
        when 'FEATURED_SPOTLIGHT' then
            v_cost := 100;
            v_reason := 'FEATURED_SPOTLIGHT_SPEND';
            v_note := '48h Featured Spotlight for ' || left(v_app.title, 40);
        when 'PRIORITY_BOUNTY_POOL' then
            v_cost := 50;
            v_reason := 'PRIORITY_BOUNTY_POOL_SPEND';
            v_note := '2x Priority Bug Bounty Pool (+2 bugs) for ' || left(v_app.title, 40);
        when 'BUILD_RETEST_PING' then
            v_cost := 30;
            v_reason := 'BUILD_RETEST_PING_SPEND';
            v_note := 'New Build Re-Test Ping (' || v_app.current_build_version || ') for ' || left(v_app.title, 40);
        when 'VETERAN_WAVE' then
            v_cost := 75;
            v_reason := 'VETERAN_WAVE_SPEND';
            v_note := '72h Veteran 4.5+ Tester Priority Wave for ' || left(v_app.title, 40);
        else
            raise exception 'Unknown boost type: %', p_boost_type;
    end case;

    select karma_points into v_karma
    from public.profiles
    where id = v_uid
    for update;

    if coalesce(v_karma, 0) < v_cost then
        raise exception 'Not enough Karma: need %⚡, you have %⚡', v_cost, coalesce(v_karma, 0);
    end if;

    update public.profiles
    set karma_points = karma_points - v_cost,
        updated_at = now()
    where id = v_uid;

    insert into public.karma_ledger (user_id, delta, reason, app_id, note)
    values (v_uid, -v_cost, v_reason, p_app_id, v_note);

    case p_boost_type
        when 'FEATURED_SPOTLIGHT' then
            update public.app_listings
            set featured_until = greatest(coalesce(featured_until, now()), now()) + interval '48 hours'
            where id = p_app_id;

        when 'PRIORITY_BOUNTY_POOL' then
            update public.app_listings
            set priority_bounty_remaining = priority_bounty_remaining + 2
            where id = p_app_id;

        when 'BUILD_RETEST_PING' then
            update public.app_listings
            set retest_ping_until = now() + interval '24 hours'
            where id = p_app_id;

            insert into public.notifications (user_id, type, title, body, target_app_id)
            select
                e.tester_id,
                'SYSTEM',
                '📲 New Build Ready: ' || left(v_app.title, 36) || ' (' || v_app.current_build_version || ')',
                'The developer pushed ' || v_app.current_build_version || '. Update on Google Play and check in within 24h to earn a +5⚡ Early Upgrader bonus!',
                v_app.id
            from public.enrollments e
            where e.app_id = p_app_id
              and e.status = 'ACTIVE'
              and e.tester_id is distinct from v_uid;

            get diagnostics v_notified = row_count;

        when 'VETERAN_WAVE' then
            update public.app_listings
            set veteran_wave_until = greatest(coalesce(veteran_wave_until, now()), now()) + interval '72 hours'
            where id = p_app_id;

            insert into public.notifications (user_id, type, title, body, target_app_id)
            select
                p.id,
                'SYSTEM',
                '⭐ Veteran Tester Wave: ' || left(v_app.title, 40),
                'High-trust 4.5★+ testers are invited to join ' || left(v_app.title, 40) || ' (' || v_app.target_days || 'd closed test) and earn Karma!',
                v_app.id
            from public.profiles p
            where p.trusted_score >= 4.50
              and p.id is distinct from v_uid
              and not exists (
                  select 1 from public.enrollments e
                  where e.app_id = p_app_id
                    and e.tester_id = p.id
              )
            order by p.trusted_score desc, p.completed_campaigns_count desc
            limit 25;

            get diagnostics v_notified = row_count;
    end case;

    return jsonb_build_object(
        'app_id', p_app_id,
        'boost_type', p_boost_type,
        'karma_spent', v_cost,
        'remaining_karma', v_karma - v_cost,
        'notified_count', v_notified
    );
end;
$$;

-- 4. Upgrade private.apply_session_verification:
--    - Honor extra_grace_days (1 + extra_grace_days)
--    - Award +5⚡ EARLY_UPGRADER_BONUS during active BUILD_RETEST_PING on latest build
--    - Restore +0.15★ trusted_score (capped at 5.00★) when completing a closed test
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
        v_days_diff := v_today - v_enrollment.last_verified_utc_date;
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

revoke execute on function private.apply_session_verification(text, integer, text, bigint) from public, anon, authenticated;

-- 5. Automatic & On-Demand Inactive Tester Sweeper RPC
--    Removes ghost testers who exceed grace days (3+ UTC days silent or >3d at Day 0),
--    frees up roster slots, applies -10⚡ & -0.25★ Trust Score penalty, and notifies them.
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
          and a.graduated_at is null
          and (p_app_id is null or e.app_id = p_app_id)
          and (
              (e.last_verified_utc_date is not null and (v_today - e.last_verified_utc_date) > (2 + coalesce(e.extra_grace_days, 0)))
              or (e.last_verified_utc_date is null and e.enrolled_at < now() - interval '3 days')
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

revoke execute on function public.sweep_inactive_enrollments(bigint) from public, anon;
grant execute on function public.sweep_inactive_enrollments(bigint) to authenticated;
