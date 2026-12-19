-- ============================================================================
-- BG-034: Timezone-Aware Daily Digests
--   1. Daily New Apps Looking for Testers Digest (11:00 AM user local time)
--   2. Daily Live on Google Play Digest          (6:00 PM user local time)
-- ============================================================================

-- 1. Add user timezone offset, new-apps digest preference & per-day dedupe dates
alter table public.profiles
    add column if not exists timezone_offset_minutes integer not null default 0,
    add column if not exists notify_new_apps_digest boolean not null default true,
    add column if not exists last_new_apps_digest_date date,
    add column if not exists last_live_digest_date date;

-- 2. Upgrade update_notification_preferences to support both digest toggles + timezone sync
--    Drop old 1-arg signature so PostgREST resolves cleanly with optional params
drop function if exists public.update_notification_preferences(boolean);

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

    update public.profiles
    set notify_community_launches = coalesce(p_notify_community_launches, notify_community_launches),
        notify_new_apps_digest = coalesce(p_notify_new_apps_digest, notify_new_apps_digest),
        timezone_offset_minutes = coalesce(v_clamped_tz, timezone_offset_minutes),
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

revoke all on function public.update_notification_preferences(boolean, boolean, integer) from public, anon;
grant execute on function public.update_notification_preferences(boolean, boolean, integer) to authenticated;

-- 3. Update mark_app_graduated_verified: keep immediate personalized tester notifications
--    + pro-rated bonuses, while rolling community-wide launch announcements into the
--    once-a-day 6:00 PM local Live on Play Digest (no multi-ping spam).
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

    return jsonb_build_object(
        'app_id', p_app_id,
        'graduated_at', coalesce(v_app.graduated_at, v_now),
        'play_verified_at', v_now,
        'verified_play_title', p_verified_play_title,
        'production_play_url', v_play_url,
        'notified_testers', v_notified_testers,
        'notified_community', 0,
        'bonuses_awarded_count', v_bonuses_awarded,
        'total_bonus_karma', v_total_bonus_karma
    );
end;
$$;

revoke all on function public.mark_app_graduated_verified(bigint, uuid, text, text, text) from public, anon, authenticated;
grant execute on function public.mark_app_graduated_verified(bigint, uuid, text, text, text) to service_role;

-- 4. Hourly Digest Dispatcher RPC (called every hour by Cloudflare Worker Cron -> Edge Function)
--    - 11:00 AM user local time: New Apps Looking for Testers (last 24h, open slots)
--    - 6:00 PM (18:00) user local time: New Apps Live on Google Play (last 24h, Play-verified)
create or replace function public.dispatch_hourly_daily_digests()
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_now timestamptz := now();
    v_since timestamptz := now() - interval '24 hours';
    v_new_apps_candidates integer := 0;
    v_live_apps_candidates integer := 0;
    v_new_apps_notified integer := 0;
    v_live_apps_notified integer := 0;
    v_user record;
    v_titles text[];
    v_first_app_id bigint;
    v_cnt integer;
    v_title text;
    v_body text;
begin
    -- Check candidate counts first so empty hours exit instantly
    select count(*) into v_new_apps_candidates
    from public.app_listings a
    where a.is_active = true
      and a.graduated_at is null
      and a.created_at >= v_since;

    select count(*) into v_live_apps_candidates
    from public.app_listings a
    where a.is_active = true
      and a.graduated_at is not null
      and coalesce(a.play_verified_at, a.graduated_at) >= v_since;

    -- Digest 1: 🧪 11:00 AM Local — New Apps Looking for Testers
    if v_new_apps_candidates > 0 then
        for v_user in
            select
                p.id,
                (v_now + make_interval(mins => coalesce(p.timezone_offset_minutes, 0)))::date as local_date
            from public.profiles p
            where coalesce(p.notify_new_apps_digest, true) = true
              and extract(hour from (v_now + make_interval(mins => coalesce(p.timezone_offset_minutes, 0)))) = 11
              and (
                  p.last_new_apps_digest_date is null
                  or p.last_new_apps_digest_date < (v_now + make_interval(mins => coalesce(p.timezone_offset_minutes, 0)))::date
              )
        loop
            select
                array_agg(sub.title order by sub.created_at desc),
                (array_agg(sub.id order by sub.created_at desc))[1]
            into v_titles, v_first_app_id
            from (
                select a.id, a.title, a.created_at
                from public.app_listings a
                left join public.enrollments e
                    on e.app_id = a.id
                   and e.status in ('ACTIVE', 'COMPLETED')
                where a.is_active = true
                  and a.graduated_at is null
                  and a.created_at >= v_since
                  and a.owner_id is distinct from v_user.id
                  and not exists (
                      select 1 from public.enrollments my_e
                      where my_e.app_id = a.id
                        and my_e.tester_id = v_user.id
                  )
                group by a.id
                having count(e.id) < a.target_testers
            ) sub;

            v_cnt := coalesce(array_length(v_titles, 1), 0);
            if v_cnt > 0 then
                if v_cnt = 1 then
                    v_title := '🧪 New App Needs Testers: ' || left(v_titles[1], 45);
                    v_body := v_titles[1] || ' just joined BuildGate looking for closed testers. Enroll in Discover to earn +10⚡/day!';
                elsif v_cnt = 2 then
                    v_title := '🧪 2 New Apps Need Testers Today';
                    v_body := v_titles[1] || ' & ' || v_titles[2] || ' are looking for closed testers on BuildGate. Check Discover to earn +10⚡/day!';
                else
                    v_title := format('🧪 %s New Indie Apps Need Testers Today', v_cnt);
                    v_body := format('%s, %s & %s more just joined BuildGate looking for testers. Open Discover to claim a slot!',
                        v_titles[1], v_titles[2], v_cnt - 2);
                end if;

                insert into public.notifications (user_id, type, title, body, target_app_id)
                values (v_user.id, 'SYSTEM', v_title, v_body, v_first_app_id);

                update public.profiles
                set last_new_apps_digest_date = v_user.local_date
                where id = v_user.id;

                v_new_apps_notified := v_new_apps_notified + 1;
            end if;
        end loop;
    end if;

    -- Digest 2: 🚀 6:00 PM (18:00) Local — New Community Apps Live on Google Play
    if v_live_apps_candidates > 0 then
        for v_user in
            select
                p.id,
                (v_now + make_interval(mins => coalesce(p.timezone_offset_minutes, 0)))::date as local_date
            from public.profiles p
            where coalesce(p.notify_community_launches, true) = true
              and extract(hour from (v_now + make_interval(mins => coalesce(p.timezone_offset_minutes, 0)))) = 18
              and (
                  p.last_live_digest_date is null
                  or p.last_live_digest_date < (v_now + make_interval(mins => coalesce(p.timezone_offset_minutes, 0)))::date
              )
        loop
            select
                array_agg(a.title order by coalesce(a.play_verified_at, a.graduated_at) desc),
                (array_agg(a.id order by coalesce(a.play_verified_at, a.graduated_at) desc))[1]
            into v_titles, v_first_app_id
            from public.app_listings a
            where a.is_active = true
              and a.graduated_at is not null
              and coalesce(a.play_verified_at, a.graduated_at) >= v_since
              and a.owner_id is distinct from v_user.id;

            v_cnt := coalesce(array_length(v_titles, 1), 0);
            if v_cnt > 0 then
                if v_cnt = 1 then
                    v_title := '🚀 Live on Google Play: ' || left(v_titles[1], 45);
                    v_body := v_titles[1] || ' just passed Google Play review with help from BuildGate testers! Check it out in Discover → 🏆 Live on Play.';
                elsif v_cnt = 2 then
                    v_title := '🚀 2 BuildGate Apps Launched on Google Play!';
                    v_body := v_titles[1] || ' & ' || v_titles[2] || ' passed Google Play review today! Check them out in Discover → 🏆 Live on Play.';
                else
                    v_title := format('🚀 %s BuildGate Apps Launched on Google Play!', v_cnt);
                    v_body := format('%s, %s & %s more passed Google Play review today! Check them out in Discover → 🏆 Live on Play.',
                        v_titles[1], v_titles[2], v_cnt - 2);
                end if;

                insert into public.notifications (user_id, type, title, body, target_app_id)
                values (v_user.id, 'SYSTEM', v_title, v_body, v_first_app_id);

                update public.profiles
                set last_live_digest_date = v_user.local_date
                where id = v_user.id;

                v_live_apps_notified := v_live_apps_notified + 1;
            end if;
        end loop;
    end if;

    return jsonb_build_object(
        'ran_at', v_now,
        'new_apps_candidates', v_new_apps_candidates,
        'live_apps_candidates', v_live_apps_candidates,
        'new_apps_notified', v_new_apps_notified,
        'live_apps_notified', v_live_apps_notified
    );
end;
$$;

revoke all on function public.dispatch_hourly_daily_digests() from public, anon, authenticated;
grant execute on function public.dispatch_hourly_daily_digests() to service_role;
