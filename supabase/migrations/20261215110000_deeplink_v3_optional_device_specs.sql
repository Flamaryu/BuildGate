-- Deep-Link Handshake v3 (BG-032): Optional Non-PII Device Specs & Unified Hardware Coverage Matrix
-- 1. Opt-in server-side toggle on app_listings (defaults to false so existing campaigns are unaffected)
alter table public.app_listings
    add column if not exists collect_device_specs boolean not null default false;

-- Expose collect_device_specs at the end of app_discovery_feed (preserving column order)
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
    a.collect_device_specs
from public.app_listings a
left join public.profiles p on p.id = a.owner_id
left join public.enrollments e on e.app_id = a.id
where a.is_active = true
group by a.id, p.karma_points;

-- 2. Nullable non-PII hardware columns on enrollments & external_tester_daily_pings
alter table public.enrollments
    add column if not exists os_version text,
    add column if not exists device_model text,
    add column if not exists device_type text,
    add column if not exists screen_resolution text,
    add column if not exists screen_dpi integer,
    add column if not exists app_version_name text;

alter table public.external_tester_daily_pings
    add column if not exists os_version text,
    add column if not exists device_model text,
    add column if not exists device_type text,
    add column if not exists screen_resolution text,
    add column if not exists screen_dpi integer,
    add column if not exists app_version_name text;

-- 3. Upgrade record_deeplink_heartbeat_service with optional non-PII device spec parameters
--    Drop previous 5-arg overload so PostgREST resolves cleanly without ambiguity
drop function if exists public.record_deeplink_heartbeat_service(text, text, text, integer, bigint);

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

revoke execute on function public.record_deeplink_heartbeat_service(text, text, text, integer, bigint, text, text, text, text, integer, text) from public, anon, authenticated;
grant execute on function public.record_deeplink_heartbeat_service(text, text, text, integer, bigint, text, text, text, text, integer, text) to service_role;

-- 4. Upgrade get_external_telemetry_summary to also return unified Device & OS Coverage across BuildGate + External installs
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
    v_device_types jsonb := '{}'::jsonb;
    v_os_versions jsonb := '[]'::jsonb;
    v_models jsonb := '[]'::jsonb;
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
            'unique_14d_installs', 0,
            'device_types', '{}'::jsonb,
            'os_versions', '[]'::jsonb,
            'models', '[]'::jsonb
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

    -- Unified deduplicated hardware coverage: 1 row per BuildGate tester + 1 row per 14d unique external install
    with unified_devices as (
        select
            'bg_' || e.id::text as subject_key,
            e.os_version,
            e.device_model,
            coalesce(e.device_type, 'Phone') as device_type,
            e.screen_resolution,
            e.screen_dpi
        from public.enrollments e
        where e.app_id = p_app_id
          and e.status in ('ACTIVE', 'COMPLETED')
          and (e.device_model is not null or e.os_version is not null)

        union all

        select
            'ext_' || ext.anon_install_hash as subject_key,
            ext.os_version,
            ext.device_model,
            coalesce(ext.device_type, 'Phone') as device_type,
            ext.screen_resolution,
            ext.screen_dpi
        from (
            select distinct on (anon_install_hash)
                anon_install_hash,
                os_version,
                device_model,
                device_type,
                screen_resolution,
                screen_dpi
            from public.external_tester_daily_pings
            where app_id = p_app_id
              and ping_utc_date >= (v_today - 13)
              and (device_model is not null or os_version is not null)
            order by anon_install_hash, updated_at desc
        ) ext
    )
    select
        coalesce((
            select jsonb_object_agg(dt.device_type, dt.cnt)
            from (
                select device_type, count(*)::integer as cnt
                from unified_devices
                where device_type is not null
                group by device_type
            ) dt
        ), '{}'::jsonb),
        coalesce((
            select jsonb_agg(jsonb_build_object('label', os.os_version, 'count', os.cnt) order by os.cnt desc, os.os_version desc)
            from (
                select os_version, count(*)::integer as cnt
                from unified_devices
                where os_version is not null
                group by os_version
            ) os
        ), '[]'::jsonb),
        coalesce((
            select jsonb_agg(
                jsonb_build_object(
                    'model', m.device_model,
                    'device_type', m.device_type,
                    'os_version', coalesce(m.os_version, ''),
                    'screen_resolution', coalesce(m.screen_resolution, ''),
                    'screen_dpi', m.screen_dpi,
                    'count', m.cnt
                )
                order by m.cnt desc, m.device_model asc
            )
            from (
                select
                    coalesce(device_model, 'Unknown Android Device') as device_model,
                    device_type,
                    max(os_version) as os_version,
                    max(screen_resolution) as screen_resolution,
                    max(screen_dpi) as screen_dpi,
                    count(*)::integer as cnt
                from unified_devices
                group by coalesce(device_model, 'Unknown Android Device'), device_type
                limit 25
            ) m
        ), '[]'::jsonb)
    into v_device_types, v_os_versions, v_models;

    return jsonb_build_object(
        'opened_today', coalesce(v_opened_today, 0),
        'active_10s_today', coalesce(v_active_10s_today, 0),
        'verified_60s_today', coalesce(v_verified_60s_today, 0),
        'unique_14d_installs', coalesce(v_unique_14d, 0),
        'device_types', v_device_types,
        'os_versions', v_os_versions,
        'models', v_models
    );
end;
$$;
