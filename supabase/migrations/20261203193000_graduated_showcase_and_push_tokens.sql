-- ============================================================================
-- BG-026: Graduated to Production Showcase + Organic Play Review Links
-- BG-014: Device Push Tokens Table & Registration RPC (FCM Ready)
-- ============================================================================

-- 1. Add Graduation columns to public.app_listings
alter table public.app_listings
    add column if not exists graduated_at timestamptz,
    add column if not exists production_play_url text,
    add column if not exists graduation_note text;

-- 2. Append Graduation columns at the end of public.app_discovery_feed (42P16-safe)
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
    a.external_testers_count,
    a.graduated_at,
    a.production_play_url,
    a.graduation_note
from public.app_listings a
left join public.profiles p on p.id = a.owner_id
left join public.enrollments e on e.app_id = a.id
where a.is_active = true
group by a.id, p.karma_points;

-- 3. Owner RPC: Mark app approved for Google Play Production
--    - Sets graduated_at = now(), stores optional Play Store URL & launch note
--    - Marks active enrollments COMPLETED so the app is removed from testers' Daily Queue
--    - Sends celebratory in-app notification to all enrolled testers
create or replace function public.mark_app_graduated(
    p_app_id bigint,
    p_production_play_url text default null,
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
    v_play_url text;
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

    if v_app.id is null or v_app.owner_id is distinct from v_uid then
        raise exception 'Only the app owner can mark this app as approved for production';
    end if;

    v_play_url := nullif(trim(coalesce(p_production_play_url, '')), '');
    if v_play_url is null then
        v_play_url := 'https://play.google.com/store/apps/details?id=' || v_app.package_name;
    end if;
    v_note := nullif(left(trim(coalesce(p_graduation_note, '')), 200), '');

    update public.app_listings
    set graduated_at = coalesce(graduated_at, now()),
        production_play_url = v_play_url,
        graduation_note = v_note
    where id = p_app_id;

    -- Remove from testers' active daily queues cleanly without any penalty
    update public.enrollments
    set status = 'COMPLETED'
    where app_id = p_app_id
      and status = 'ACTIVE';

    -- Notify all testers who helped test the app
    insert into public.notifications (user_id, type, title, body, target_app_id)
    select
        e.tester_id,
        'SYSTEM',
        '🏆 ' || v_app.title || ' Shipped to Production!',
        'Thanks for testing! ' || v_app.title || ' passed Google Play review and has been removed from your daily queue. Check out the live release in Discover → Live on Play.',
        v_app.id
    from public.enrollments e
    where e.app_id = p_app_id
      and e.status = 'COMPLETED'
      and e.tester_id is distinct from v_uid;

    get diagnostics v_notified = row_count;

    return jsonb_build_object(
        'app_id', p_app_id,
        'graduated_at', coalesce(v_app.graduated_at, now()),
        'production_play_url', v_play_url,
        'notified_testers', v_notified
    );
end;
$$;

revoke execute on function public.mark_app_graduated(bigint, text, text) from public, anon;
grant execute on function public.mark_app_graduated(bigint, text, text) to authenticated;

-- 4. BG-014: Device Push Tokens table (FCM for Android / Web Push ready)
create table if not exists public.device_push_tokens (
    id bigint generated always as identity primary key,
    user_id uuid not null references public.profiles(id) on delete cascade,
    fcm_token text not null unique check (char_length(trim(fcm_token)) >= 20),
    platform text not null default 'android' check (platform in ('android', 'web', 'ios')),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create index if not exists idx_device_push_tokens_user_id on public.device_push_tokens(user_id);

alter table public.device_push_tokens enable row level security;

drop policy if exists "Users manage own push tokens" on public.device_push_tokens;
create policy "Users manage own push tokens"
    on public.device_push_tokens
    for all
    to authenticated
    using (user_id = (select auth.uid()))
    with check (user_id = (select auth.uid()));

create or replace function public.register_push_token(
    p_token text,
    p_platform text default 'android'
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_clean_token text := trim(coalesce(p_token, ''));
    v_plat text := case when p_platform in ('android', 'web', 'ios') then p_platform else 'android' end;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;
    if char_length(v_clean_token) < 20 then
        raise exception 'Invalid push token';
    end if;

    insert into public.device_push_tokens (user_id, fcm_token, platform, updated_at)
    values (v_uid, v_clean_token, v_plat, now())
    on conflict (fcm_token) do update
        set user_id = excluded.user_id,
            platform = excluded.platform,
            updated_at = now();
end;
$$;

revoke execute on function public.register_push_token(text, text) from public, anon;
grant execute on function public.register_push_token(text, text) to authenticated;
