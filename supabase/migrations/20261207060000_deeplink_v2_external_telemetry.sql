-- ============================================================================
-- BG-031: Deep-Link Handshake v2
--  1. Backfill & auto-generate opaque deeplink_tester_token on ALL enrollments
--     (supports retroactive No-Code -> Deep-Link upgrades with zero re-enroll)
--  2. Anonymous External Tester daily telemetry (Opened / 10s+ / 60s+ / 14d Unique)
--  3. Service-role heartbeat RPC: auto-credits BuildGate testers (+15⚡ + FCM)
--     on home-screen opens, prunes any prior anon_install_hash to prevent
--     double-counting, and logs anonymous external pings
--  4. Owner RPC: get_external_telemetry_summary(p_app_id)
-- ============================================================================

-- 1. Opaque per-enrollment tester token (zero PII, backfilled for all existing rows)
alter table public.enrollments
    add column if not exists deeplink_tester_token text;

update public.enrollments
set deeplink_tester_token = 'bgt_' || encode(extensions.gen_random_bytes(16), 'hex')
where deeplink_tester_token is null;

alter table public.enrollments
    alter column deeplink_tester_token set default ('bgt_' || encode(extensions.gen_random_bytes(16), 'hex')),
    alter column deeplink_tester_token set not null;

create unique index if not exists idx_enrollments_deeplink_tester_token
    on public.enrollments (deeplink_tester_token);

-- 2. Anonymous External Tester Daily Pings (deduplicated per install per UTC day)
create table if not exists public.external_tester_daily_pings (
    app_id bigint not null references public.app_listings(id) on delete cascade,
    ping_utc_date date not null default ((now() at time zone 'UTC')::date),
    anon_install_hash text not null check (char_length(anon_install_hash) between 16 and 128),
    max_active_seconds integer not null default 0 check (max_active_seconds between 0 and 86400),
    app_version_code bigint,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    primary key (app_id, ping_utc_date, anon_install_hash)
);

create index if not exists idx_ext_pings_app_date
    on public.external_tester_daily_pings (app_id, ping_utc_date desc);

alter table public.external_tester_daily_pings enable row level security;

drop policy if exists "Owners can view external telemetry for own apps" on public.external_tester_daily_pings;
create policy "Owners can view external telemetry for own apps"
    on public.external_tester_daily_pings
    for select
    to authenticated
    using (
        exists (
            select 1 from public.app_listings a
            where a.id = external_tester_daily_pings.app_id
              and a.owner_id = (select auth.uid())
        )
    );

-- 3. Service-role RPC called by verify-deeplink-heartbeat Edge Function
create or replace function public.record_deeplink_heartbeat_service(
    p_package_name text,
    p_tester_token text default null,
    p_anon_install_hash text default null,
    p_active_seconds integer default 0,
    p_version_code bigint default null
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

        -- Prevent double-counting: if this install previously pinged anonymously before linking, prune it
        if v_clean_hash is not null then
            delete from public.external_tester_daily_pings
            where app_id = v_app.id
              and anon_install_hash = v_clean_hash;
        end if;

        if p_version_code is not null then
            update public.enrollments
            set last_seen_version_code = p_version_code
            where id = v_enr.id;
        end if;

        if v_secs < 60 then
            return jsonb_build_object(
                'tester_type', 'buildgate',
                'verified', false,
                'recorded_seconds', v_secs,
                'already_verified_today', (v_enr.last_verified_utc_date = v_today)
            );
        end if;

        if v_enr.last_verified_utc_date = v_today then
            return jsonb_build_object(
                'tester_type', 'buildgate',
                'verified', true,
                'already_verified_today', true,
                'day_number', v_enr.current_streak,
                'karma_earned', 0
            );
        end if;

        -- Create a server-side verification session and apply full +15⚡ Deep-Link Handshake credit
        v_nonce := 'bg_auto_' || encode(extensions.gen_random_bytes(12), 'hex');
        insert into public.verification_sessions (
            enrollment_id, app_id, tester_id, session_nonce, expires_at
        ) values (
            v_enr.id, v_app.id, v_enr.tester_id, v_nonce, now() + interval '10 minutes'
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
            'karma_earned', v_karma
        );
    end if;

    -- Branch B: External Tester (no BuildGate token; anonymous per-install hash)
    if v_clean_hash is null then
        raise exception 'Either bg_tester_token or install_id is required';
    end if;

    insert into public.external_tester_daily_pings (
        app_id, ping_utc_date, anon_install_hash, max_active_seconds, app_version_code, updated_at
    ) values (
        v_app.id, v_today, v_clean_hash, v_secs, p_version_code, now()
    )
    on conflict (app_id, ping_utc_date, anon_install_hash) do update
        set max_active_seconds = greatest(public.external_tester_daily_pings.max_active_seconds, excluded.max_active_seconds),
            app_version_code = coalesce(excluded.app_version_code, public.external_tester_daily_pings.app_version_code),
            updated_at = now();

    return jsonb_build_object(
        'tester_type', 'external',
        'recorded_seconds', v_secs,
        'ping_utc_date', v_today
    );
end;
$$;

revoke execute on function public.record_deeplink_heartbeat_service(text, text, text, integer, bigint) from public, anon, authenticated;
grant execute on function public.record_deeplink_heartbeat_service(text, text, text, integer, bigint) to service_role;

-- 4. Owner RPC: Aggregated anonymous external tester telemetry for 14-Day Health & Play Packet
create or replace function public.get_external_telemetry_summary(
    p_app_id bigint
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_today date := (now() at time zone 'UTC')::date;
    v_owner uuid;
    v_opened_today integer := 0;
    v_active_10s_today integer := 0;
    v_verified_60s_today integer := 0;
    v_unique_14d integer := 0;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    select owner_id into v_owner
    from public.app_listings
    where id = p_app_id;

    if v_owner is distinct from v_uid then
        return jsonb_build_object(
            'opened_today', 0,
            'active_10s_today', 0,
            'verified_60s_today', 0,
            'unique_14d_installs', 0
        );
    end if;

    select
        count(*)::integer,
        count(*) filter (where max_active_seconds >= 10)::integer,
        count(*) filter (where max_active_seconds >= 60)::integer
    into v_opened_today, v_active_10s_today, v_verified_60s_today
    from public.external_tester_daily_pings
    where app_id = p_app_id
      and ping_utc_date = v_today;

    select count(distinct anon_install_hash)::integer
    into v_unique_14d
    from public.external_tester_daily_pings
    where app_id = p_app_id
      and ping_utc_date >= (v_today - 13);

    return jsonb_build_object(
        'opened_today', coalesce(v_opened_today, 0),
        'active_10s_today', coalesce(v_active_10s_today, 0),
        'verified_60s_today', coalesce(v_verified_60s_today, 0),
        'unique_14d_installs', coalesce(v_unique_14d, 0)
    );
end;
$$;

revoke execute on function public.get_external_telemetry_summary(bigint) from public, anon;
grant execute on function public.get_external_telemetry_summary(bigint) to authenticated;
