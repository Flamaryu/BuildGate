-- ============================================================================
-- Rate-Limited 1-Tap "Nudge Pending Testers" RPC (Max 1 Nudge / 24h / App)
-- ============================================================================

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
    v_today_utc date := (now() at time zone 'utc')::date;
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
          and (e.last_verified_utc_date is null or e.last_verified_utc_date <> v_today_utc)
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

revoke all on function public.nudge_pending_testers(bigint) from public;
grant execute on function public.nudge_pending_testers(bigint) to authenticated;
