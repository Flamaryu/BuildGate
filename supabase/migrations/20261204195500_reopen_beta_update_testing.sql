-- ============================================================================
-- Re-open a Graduated App for a New Beta / Update Testing Cycle
-- ============================================================================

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
