-- ============================================================================
-- Include exact app title & matching notification in record_early_uninstall_penalty
-- so the Karma Ledger and Notification Inbox always match 1-to-1.
-- ============================================================================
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

    -- Zero penalty if app already graduated, enrollment isn't ACTIVE, or 0 verified days
    if v_app.graduated_at is not null or v_enr.status <> 'ACTIVE' or v_enr.verified_days_count <= 0 then
        return jsonb_build_object('penalty_applied', false);
    end if;

    v_target_days := coalesce(v_app.target_days, 14);
    v_app_label := left(coalesce(nullif(trim(v_app.title), ''), 'closed-test app'), 45);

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

revoke execute on function public.record_early_uninstall_penalty(bigint) from public, anon;
grant execute on function public.record_early_uninstall_penalty(bigint) to authenticated;
