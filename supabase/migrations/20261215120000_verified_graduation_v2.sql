-- ============================================================================
-- BG-033: Verified Production Graduation v2
--   1. Server-side Google Play live verification (play_verified_at)
--   2. Zero-penalty guards on graduated apps (early uninstall & unenroll)
--   3. Fair Pro-Rated Graduation Bonus (15..100⚡) + Trust Recovery (+0.10★)
--      for mid-clock active testers when an app passes Play review early
--   4. Tester + Opt-Out Community Launch Notifications (with 30d dedupe)
-- ============================================================================

-- 1. Expand karma_ledger reason constraint to include GRADUATION_COMPLETION_BONUS
alter table public.karma_ledger
    drop constraint if exists karma_ledger_reason_check;

alter table public.karma_ledger
    add constraint karma_ledger_reason_check check (reason in (
        'SIGNUP_WELCOME',
        'DAILY_VERIFICATION',
        'DEEPLINK_VERIFIED_BONUS',
        'TRIAGED_BUG_BOUNTY',
        'DAY_14_COMPLETION_BONUS',
        'GRADUATION_COMPLETION_BONUS',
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

-- 2. Add Play verification & community blast timestamps to app_listings,
--    and community launch notification preference to profiles
alter table public.app_listings
    add column if not exists play_verified_at timestamptz,
    add column if not exists community_launch_notified_at timestamptz;

alter table public.profiles
    add column if not exists notify_community_launches boolean not null default true;

-- 3. Expose play_verified_at at the end of public.app_discovery_feed (preserving column order)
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
    a.play_verified_at
from public.app_listings a
left join public.profiles p on p.id = a.owner_id
left join public.enrollments e on e.app_id = a.id
where a.is_active = true
group by a.id, p.karma_points;

-- 4. Guard record_early_uninstall_penalty: NEVER penalize testers on a graduated app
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
    v_graduated_at timestamptz;
    v_karma integer;
    v_deduct integer;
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

    select graduated_at into v_graduated_at
    from public.app_listings
    where id = v_enr.app_id;

    -- Zero penalty if app already graduated, enrollment isn't ACTIVE, or 0 verified days
    if v_graduated_at is not null or v_enr.status <> 'ACTIVE' or v_enr.verified_days_count <= 0 then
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
        values (v_uid, -v_deduct, 'EARLY_UNINSTALL_PENALTY', v_enr.app_id, 'Uninstalled closed-test app before Day 14');
    end if;

    return jsonb_build_object(
        'penalty_applied', true,
        'karma_deducted', v_deduct
    );
end;
$$;

revoke execute on function public.record_early_uninstall_penalty(bigint) from public, anon;
grant execute on function public.record_early_uninstall_penalty(bigint) to authenticated;

-- 5. Guard unenroll_from_app: NEVER penalize testers leaving a graduated app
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
    -- 0) App has graduated to Production (NEVER penalize!)
    -- 1) Cohort finished (now() >= cohort_ends_at) OR enrollment completed without active cohort
    -- 2) 0 verified days OR within 24h of enrolling
    -- 3) Warm-Up stalled: cohort never started after 7+ days since enrollment (anti-trap!)
    -- 4) Leaving due to CRASHES_ON_LAUNCH AND actually filed a bug/feedback report
    v_is_grace := (
        v_app.graduated_at is not null
        or (v_app.cohort_ends_at is not null and now() >= v_app.cohort_ends_at)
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

revoke all on function public.unenroll_from_app(bigint, text) from public, anon;
grant execute on function public.unenroll_from_app(bigint, text) to authenticated;

-- 6. User preference RPC: toggle community launch announcements
create or replace function public.update_notification_preferences(
    p_notify_community_launches boolean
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

    update public.profiles
    set notify_community_launches = coalesce(p_notify_community_launches, true),
        updated_at = now()
    where id = v_uid;

    return jsonb_build_object(
        'notify_community_launches', coalesce(p_notify_community_launches, true)
    );
end;
$$;

revoke all on function public.update_notification_preferences(boolean) from public, anon;
grant execute on function public.update_notification_preferences(boolean) to authenticated;

-- 7. Owner RPC: edit launch note on an already-graduated app (no re-notification / no bonus replay)
create or replace function public.update_graduated_app_note(
    p_app_id bigint,
    p_graduation_note text default null
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_app public.app_listings%rowtype;
    v_note text;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    select * into v_app
    from public.app_listings
    where id = p_app_id
    for update;

    if v_app.id is null or v_app.owner_id is distinct from v_uid then
        raise exception 'Only the app owner can update this launch note';
    end if;

    if v_app.graduated_at is null then
        raise exception 'App must be verified and graduated before updating its launch note';
    end if;

    v_note := nullif(left(trim(coalesce(p_graduation_note, '')), 200), '');

    update public.app_listings
    set graduation_note = v_note
    where id = p_app_id;

    return jsonb_build_object(
        'app_id', p_app_id,
        'graduation_note', v_note
    );
end;
$$;

revoke all on function public.update_graduated_app_note(bigint, text) from public, anon;
grant execute on function public.update_graduated_app_note(bigint, text) to authenticated;

-- 8. Lock down direct client graduation: clients MUST go through verify-and-graduate-app Edge Function
revoke execute on function public.mark_app_graduated(bigint, text, text) from public, anon, authenticated;

-- 9. Service-role verified graduation RPC (called ONLY by verify-and-graduate-app Edge Function)
create or replace function public.mark_app_graduated_verified(
    p_app_id bigint,
    p_owner_id uuid,
    p_production_play_url text default null,
    p_graduation_note text default null,
    p_verified_play_title text default null
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_app public.app_listings%rowtype;
    v_was_already_graduated boolean;
    v_play_url text;
    v_note text;
    v_now timestamptz := now();
    v_enr record;
    v_bonus integer;
    v_bonuses_awarded integer := 0;
    v_total_bonus_karma integer := 0;
    v_notified_testers integer := 0;
    v_extra_testers integer := 0;
    v_notified_community integer := 0;
    v_community_body text;
    v_notified_user_ids uuid[] := array[]::uuid[];
begin
    select * into v_app
    from public.app_listings
    where id = p_app_id
    for update;

    if v_app.id is null or v_app.owner_id is distinct from p_owner_id then
        raise exception 'Only the app owner can mark this app as approved for production';
    end if;

    v_was_already_graduated := (v_app.graduated_at is not null);

    v_play_url := nullif(trim(coalesce(p_production_play_url, '')), '');
    if v_play_url is null then
        v_play_url := 'https://play.google.com/store/apps/details?id=' || v_app.package_name;
    end if;
    v_note := nullif(left(trim(coalesce(p_graduation_note, '')), 200), '');

    update public.app_listings
    set graduated_at = coalesce(graduated_at, v_now),
        play_verified_at = v_now,
        production_play_url = v_play_url,
        graduation_note = v_note
    where id = p_app_id;

    -- First-time graduation: graduate mid-clock testers fairly with pro-rated Karma & zero penalty
    if not v_was_already_graduated then
        -- A) Active testers with >= 1 verified day earn pro-rated Graduation Bonus (15..100⚡)
        for v_enr in
            select id, tester_id, verified_days_count
            from public.enrollments
            where app_id = p_app_id
              and status = 'ACTIVE'
              and verified_days_count >= 1
            for update
        loop
            update public.enrollments
            set status = 'COMPLETED'
            where id = v_enr.id;

            if v_enr.tester_id is distinct from p_owner_id then
                v_bonus := least(
                    100,
                    greatest(
                        15,
                        round((v_enr.verified_days_count::numeric / greatest(coalesce(v_app.target_days, 14), 1)) * 100)::integer
                    )
                );

                update public.profiles
                set karma_points = karma_points + v_bonus,
                    completed_campaigns_count = completed_campaigns_count + 1,
                    trusted_score = case
                        when v_enr.verified_days_count >= 3
                            then least(5.00, round((trusted_score + 0.10)::numeric, 2))
                        else trusted_score
                    end,
                    updated_at = v_now
                where id = v_enr.tester_id;

                insert into public.karma_ledger (user_id, delta, reason, app_id, note)
                values (
                    v_enr.tester_id,
                    v_bonus,
                    'GRADUATION_COMPLETION_BONUS',
                    p_app_id,
                    format('Pro-rated graduation bonus (%s/%sd) — %s shipped to Play!',
                        v_enr.verified_days_count,
                        coalesce(v_app.target_days, 14),
                        left(v_app.title, 40)
                    )
                );

                insert into public.notifications (user_id, type, title, body, target_app_id)
                values (
                    v_enr.tester_id,
                    'SYSTEM',
                    '🏆 ' || v_app.title || ' Passed Play Review & Is Live!',
                    format('Thanks for testing! %s is now live on Google Play and removed from your daily queue. You earned a +%s⚡ Graduation Bonus for your %s verified day(s) — zero penalty!',
                        v_app.title,
                        v_bonus,
                        v_enr.verified_days_count
                    ),
                    p_app_id
                );

                v_bonuses_awarded := v_bonuses_awarded + 1;
                v_total_bonus_karma := v_total_bonus_karma + v_bonus;
                v_notified_testers := v_notified_testers + 1;
                v_notified_user_ids := array_append(v_notified_user_ids, v_enr.tester_id);
            end if;
        end loop;

        -- B) Cleanly remove remaining 0-day ACTIVE & PENDING_INSTALL enrollments with zero penalty
        update public.enrollments
        set status = 'COMPLETED'
        where app_id = p_app_id
          and status in ('ACTIVE', 'PENDING_INSTALL');

        -- C) Notify already-completed & 0-day testers who weren't already notified above
        insert into public.notifications (user_id, type, title, body, target_app_id)
        select
            e.tester_id,
            'SYSTEM',
            '🏆 ' || v_app.title || ' Is Officially Live on Google Play!',
            'Thanks for testing! ' || v_app.title || ' passed Google Play review and is now live in Discover → Live on Play.',
            p_app_id
        from public.enrollments e
        where e.app_id = p_app_id
          and e.status = 'COMPLETED'
          and e.tester_id is distinct from p_owner_id
          and not (e.tester_id = any(v_notified_user_ids));

        get diagnostics v_extra_testers = row_count;
        v_notified_testers := v_notified_testers + v_extra_testers;
    end if;

    -- D) Community Launch Announcement (one-time per app, or max once per 30 days if reopened & re-graduated)
    if v_app.community_launch_notified_at is null
       or v_app.community_launch_notified_at < (v_now - interval '30 days') then
        update public.app_listings
        set community_launch_notified_at = v_now
        where id = p_app_id;

        v_community_body := v_app.title || ' just passed Google Play review with help from BuildGate testers! Check it out in Discover → 🏆 Live on Play.';
        if v_note is not null then
            v_community_body := v_community_body || ' "' || v_note || '"';
        end if;

        insert into public.notifications (user_id, type, title, body, target_app_id)
        select
            p.id,
            'SYSTEM',
            '🚀 New Community Launch: ' || v_app.title || ' is Live on Play!',
            v_community_body,
            p_app_id
        from public.profiles p
        where coalesce(p.notify_community_launches, true) = true
          and p.id is distinct from p_owner_id
          and not exists (
              select 1
              from public.enrollments e
              where e.app_id = p_app_id
                and e.tester_id = p.id
          );

        get diagnostics v_notified_community = row_count;
    end if;

    return jsonb_build_object(
        'app_id', p_app_id,
        'graduated_at', coalesce(v_app.graduated_at, v_now),
        'play_verified_at', v_now,
        'verified_play_title', p_verified_play_title,
        'production_play_url', v_play_url,
        'notified_testers', v_notified_testers,
        'notified_community', v_notified_community,
        'bonuses_awarded_count', v_bonuses_awarded,
        'total_bonus_karma', v_total_bonus_karma
    );
end;
$$;

revoke all on function public.mark_app_graduated_verified(bigint, uuid, text, text, text) from public, anon, authenticated;
grant execute on function public.mark_app_graduated_verified(bigint, uuid, text, text, text) to service_role;
