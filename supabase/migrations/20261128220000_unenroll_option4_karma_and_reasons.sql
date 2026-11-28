-- ============================================================================
-- Option 4 Unenroll: 24h/Day-0 Grace + Verified Crash-Report Escape Hatch
-- + Mid-Campaign Penalty (-15 Karma, -0.25 Trust Score) + Owner Signal
-- ============================================================================

drop function if exists public.unenroll_from_app(bigint);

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
    v_owner_id uuid;
    v_app_title text;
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

    select owner_id, title into v_owner_id, v_app_title
    from public.app_listings
    where id = p_app_id;

    -- Check if tester submitted a bug/feedback report for this app
    select exists (
        select 1 from public.feedback_items
        where app_id = p_app_id
          and author_id = v_uid
    ) into v_has_feedback;

    -- Free exit if:
    -- 1) Completed 14-day test
    -- 2) 0 verified days OR within 24h of enrolling
    -- 3) Leaving due to CRASHES_ON_LAUNCH AND actually filed a feedback/crash report
    v_is_grace := (
        v_enr.status = 'COMPLETED'
        or v_enr.verified_days_count = 0
        or v_enr.enrolled_at > (now() - interval '24 hours')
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
            'Left ' || coalesce(v_app_title, 'campaign') || ' early on Day ' || v_enr.verified_days_count
        );
    end if;

    -- Delete the enrollment row
    delete from public.enrollments
    where id = v_enr.id;

    -- Give the app developer a helpful signal if tester left due to install/crash issues
    if v_owner_id is not null and v_owner_id is distinct from v_uid
       and v_clean_reason in ('CANT_INSTALL', 'CRASHES_ON_LAUNCH') then
        v_reason_label := case v_clean_reason
            when 'CANT_INSTALL' then 'Could not install / device incompatible — double-check your Google Group & Play Opt-In link.'
            else 'App crashed on launch during testing.'
        end;

        insert into public.notifications (user_id, type, title, body, target_app_id)
        values (
            v_owner_id,
            'TESTER_LEFT',
            'Tester left ' || coalesce(v_app_title, 'your app'),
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
        'trust_delta', v_trust_delta,
        'had_feedback_escape', (v_clean_reason = 'CRASHES_ON_LAUNCH' and v_has_feedback)
    );
end;
$$;

revoke all on function public.unenroll_from_app(bigint, text) from public;
grant execute on function public.unenroll_from_app(bigint, text) to authenticated;
