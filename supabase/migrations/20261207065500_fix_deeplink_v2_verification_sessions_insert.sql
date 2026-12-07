-- Fix: public.verification_sessions has columns (enrollment_id, tester_id, session_nonce, expires_at) — no app_id column.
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
