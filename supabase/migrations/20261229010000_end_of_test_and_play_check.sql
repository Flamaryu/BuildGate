-- ============================================================================
-- How a test ends, and who is paid. Builds on 20261228231000.
--
-- A test ends when the developer marks the app live, when the daily check finds it on
-- Google Play, or when the developer closes testing. Testers get prorated Karma if they
-- joined before that, are still in the test, and checked in on at least one day.
-- ============================================================================

-- 1. New columns
alter table public.app_listings
    add column if not exists live_on_play_at timestamptz,          -- found by the daily check
    add column if not exists testing_closed_at timestamptz,        -- closed by the developer
    add column if not exists last_play_check_at timestamptz,
    add column if not exists skip_play_check boolean not null default false;

-- Owners may edit their listing directly, but these are only set by the functions below.
create or replace function private.guard_test_end_columns()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
    if current_user in ('anon', 'authenticated') then
        if tg_op = 'INSERT' then
            new.live_on_play_at := null;
            new.testing_closed_at := null;
            new.last_play_check_at := null;
            new.skip_play_check := false;
        else
            new.live_on_play_at := old.live_on_play_at;
            new.testing_closed_at := old.testing_closed_at;
            new.last_play_check_at := old.last_play_check_at;
            new.skip_play_check := old.skip_play_check;
        end if;
    end if;
    return new;
end;
$$;

drop trigger if exists trg_guard_test_end_columns on public.app_listings;
create trigger trg_guard_test_end_columns
    before insert or update on public.app_listings
    for each row execute function private.guard_test_end_columns();

-- 2. The feed, with the two dates the app needs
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
    a.play_verified_at,
    coalesce(p.username, 'Developer') as owner_username,
    p.avatar_url as owner_avatar_url,
    a.live_on_play_at,
    a.testing_closed_at
from public.app_listings a
left join public.profiles p on p.id = a.owner_id
left join public.enrollments e on e.app_id = a.id
where a.is_active = true
group by a.id, p.karma_points, p.username, p.avatar_url;

-- 3. End a test: pay, finish and tell its testers. Pays each tester at most once per app.
create or replace function private.end_app_test(p_app_id bigint, p_how text)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_app public.app_listings%rowtype;
    v_enr record;
    v_days integer;
    v_bonus integer;
    v_what text;
    v_paid integer := 0;
    v_karma integer := 0;
    v_others integer := 0;
    v_paid_ids uuid[] := array[]::uuid[];
begin
    select * into v_app from public.app_listings where id = p_app_id for update;
    v_days := greatest(coalesce(v_app.target_days, 14), 1);
    v_what := case when p_how = 'CLOSED' then ' has closed testing' else ' is live on Google Play' end;

    for v_enr in
        select e.id, e.tester_id, e.verified_days_count
        from public.enrollments e
        where e.app_id = p_app_id
          and e.status = 'ACTIVE'
          and e.verified_days_count >= 1
          and e.tester_id is distinct from v_app.owner_id
          and not exists (
              select 1 from public.karma_ledger k
              where k.user_id = e.tester_id
                and k.app_id = p_app_id
                and k.reason in ('GRADUATION_COMPLETION_BONUS', 'DAY_14_COMPLETION_BONUS')
          )
        for update of e
    loop
        v_bonus := least(100, greatest(15, round((v_enr.verified_days_count::numeric / v_days) * 100)::integer));

        update public.profiles
        set karma_points = karma_points + v_bonus,
            completed_campaigns_count = completed_campaigns_count + 1,
            trusted_score = case
                when v_enr.verified_days_count >= 3 then least(5.00, round((trusted_score + 0.10)::numeric, 2))
                else trusted_score
            end,
            updated_at = now()
        where id = v_enr.tester_id;

        insert into public.karma_ledger (user_id, delta, reason, app_id, note)
        values (
            v_enr.tester_id, v_bonus, 'GRADUATION_COMPLETION_BONUS', p_app_id,
            format('Finished testing %s, %s of %s days', left(v_app.title, 40), v_enr.verified_days_count, v_days)
        );

        insert into public.notifications (user_id, type, title, body, target_app_id)
        values (
            v_enr.tester_id, 'SYSTEM', v_app.title || v_what,
            format('Thanks for testing! You earned %s Karma for %s day(s) of check-ins. You can uninstall the test version now.',
                v_bonus, v_enr.verified_days_count),
            p_app_id
        );

        v_paid := v_paid + 1;
        v_karma := v_karma + v_bonus;
        v_paid_ids := array_append(v_paid_ids, v_enr.tester_id);
    end loop;

    -- No one is left with a check-in due.
    update public.enrollments
    set status = 'COMPLETED'
    where app_id = p_app_id and status in ('ACTIVE', 'PENDING_INSTALL');

    insert into public.notifications (user_id, type, title, body, target_app_id)
    select e.tester_id, 'SYSTEM', v_app.title || v_what,
           'Thanks for testing! There are no more check-ins for this app.', p_app_id
    from public.enrollments e
    where e.app_id = p_app_id
      and e.status = 'COMPLETED'
      and e.tester_id is distinct from v_app.owner_id
      and not (e.tester_id = any(v_paid_ids));
    get diagnostics v_others = row_count;

    return jsonb_build_object('paid', v_paid, 'karma', v_karma, 'notified', v_paid + v_others);
end;
$$;

revoke all on function private.end_app_test(bigint, text) from public, anon, authenticated;

-- 4. Marked live by the developer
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
    v_now timestamptz := now();
    v_play_url text;
    v_note text;
    v_was_already_graduated boolean;
    v_ended jsonb := '{}'::jsonb;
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

    -- When the daily check already ended the test, its testers have been paid and told.
    if not v_was_already_graduated and v_app.live_on_play_at is null then
        v_ended := private.end_app_test(p_app_id, 'MARKED_LIVE');
    end if;

    return jsonb_build_object(
        'app_id', p_app_id,
        'graduated_at', coalesce(v_app.graduated_at, v_now),
        'play_verified_at', v_now,
        'verified_play_title', p_verified_play_title,
        'production_play_url', v_play_url,
        'notified_testers', coalesce((v_ended->>'notified')::integer, 0),
        'notified_community', 0,
        'bonuses_awarded_count', coalesce((v_ended->>'paid')::integer, 0),
        'total_bonus_karma', coalesce((v_ended->>'karma')::integer, 0)
    );
end;
$$;

revoke all on function public.mark_app_graduated_verified(bigint, uuid, text, text, text) from public, anon, authenticated;
grant execute on function public.mark_app_graduated_verified(bigint, uuid, text, text, text) to service_role;

-- 5. Closed by the developer
create or replace function public.close_app_testing(p_app_id bigint)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_app public.app_listings%rowtype;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;
    select * into v_app from public.app_listings where id = p_app_id for update;
    if v_app.id is null or v_app.owner_id is distinct from v_uid then
        raise exception 'Only the app owner can close testing';
    end if;
    if v_app.graduated_at is not null or v_app.live_on_play_at is not null or v_app.testing_closed_at is not null then
        raise exception 'Testing for this app has already ended';
    end if;

    update public.app_listings set testing_closed_at = now() where id = p_app_id;
    return private.end_app_test(p_app_id, 'CLOSED');
end;
$$;

revoke all on function public.close_app_testing(bigint) from public, anon;
grant execute on function public.close_app_testing(bigint) to authenticated;

-- 6. Found by the daily check. Leaves out apps that were on Google Play before their test
--    here, such as one reopened to test an update.
create or replace function public.apps_for_play_check()
returns table (id bigint, package_name text)
language sql
stable
security definer
set search_path = ''
as $$
    select a.id, a.package_name
    from public.app_listings a
    where a.is_active = true
      and a.graduated_at is null
      and a.live_on_play_at is null
      and a.play_verified_at is null
      and a.production_play_url is null
      and not a.skip_play_check
    order by a.last_play_check_at asc nulls first, a.id
    limit 200;
$$;

create or replace function public.record_play_check(p_app_id bigint, p_is_live boolean)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_app public.app_listings%rowtype;
    v_ended jsonb;
begin
    select * into v_app from public.app_listings where id = p_app_id for update;
    -- Anything may have changed while Google Play was being asked.
    if v_app.id is null or v_app.graduated_at is not null or v_app.live_on_play_at is not null
       or v_app.play_verified_at is not null or v_app.production_play_url is not null or v_app.skip_play_check then
        return jsonb_build_object('result', 'skipped');
    end if;

    -- Already public when it was listed here: this is a test of an update, not a launch.
    if p_is_live and v_app.last_play_check_at is null and v_app.created_at > now() - interval '48 hours' then
        update public.app_listings set last_play_check_at = now(), skip_play_check = true where id = p_app_id;
        return jsonb_build_object('result', 'already_public');
    end if;

    update public.app_listings
    set last_play_check_at = now(),
        live_on_play_at = case when p_is_live then now() end
    where id = p_app_id;
    if not p_is_live then
        return jsonb_build_object('result', 'not_live');
    end if;

    v_ended := private.end_app_test(p_app_id, 'FOUND_LIVE');
    insert into public.notifications (user_id, type, title, body, target_app_id)
    values (
        v_app.owner_id, 'SYSTEM', v_app.title || ' is live on Google Play',
        'We found it on Google Play and ended its test. Mark it live in Dev Hub to confirm, or reopen testing if you are testing an update.',
        p_app_id
    );
    return v_ended || jsonb_build_object('result', 'live');
end;
$$;

revoke all on function public.apps_for_play_check() from public, anon, authenticated;
revoke all on function public.record_play_check(bigint, boolean) from public, anon, authenticated;
grant execute on function public.apps_for_play_check() to service_role;
grant execute on function public.record_play_check(bigint, boolean) to service_role;

-- 7. Reopening clears both ways a test can have ended
create or replace function public.reopen_app_for_beta_testing(
    p_app_id bigint,
    p_new_build_version text default null,
    p_target_days integer default null
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_app public.app_listings%rowtype;
    v_build text;
    v_days integer;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    select * into v_app
    from public.app_listings
    where id = p_app_id
    for update;

    if v_app.id is null or v_app.owner_id is distinct from v_uid then
        raise exception 'Only the app owner can reopen this app for beta testing';
    end if;

    v_build := coalesce(nullif(trim(coalesce(p_new_build_version, '')), ''), v_app.current_build_version);
    v_days := case
        when p_target_days is not null then greatest(14, least(30, p_target_days))
        else v_app.target_days
    end;

    update public.app_listings
    set graduated_at = null,
        graduation_note = null,
        testing_closed_at = null,
        live_on_play_at = null,
        -- It is already on Google Play, so the daily check must not end this new test.
        skip_play_check = skip_play_check or live_on_play_at is not null or graduated_at is not null,
        cohort_started_at = null,
        cohort_ends_at = null,
        current_build_version = v_build,
        target_days = v_days,
        is_active = true
    where id = p_app_id;

    return jsonb_build_object(
        'app_id', p_app_id,
        'current_build_version', v_build,
        'target_days', v_days,
        'reopened_at', now()
    );
end;
$$;

revoke execute on function public.reopen_app_for_beta_testing(bigint, text, integer) from public, anon;
grant execute on function public.reopen_app_for_beta_testing(bigint, text, integer) to authenticated;

-- 8. No joining after the end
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

revoke all on function public.start_test_session(bigint) from public, anon;
grant execute on function public.start_test_session(bigint) to authenticated;

-- 9. The tester record. A test is finished when the app is live, the tester completed it, or
--    they checked in on as many days as it asked for, even if they uninstalled afterwards.
--    Keep in step with isFinishedIn() in TestStanding.kt.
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

revoke all on function public.get_public_tester_record(text) from public;
grant execute on function public.get_public_tester_record(text) to anon, authenticated;
