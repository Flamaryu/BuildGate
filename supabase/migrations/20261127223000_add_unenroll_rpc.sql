-- ============================================================================
-- Allow authenticated testers to unenroll (leave) a closed-testing campaign
-- ============================================================================

create or replace function public.unenroll_from_app(
    p_app_id bigint
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_deleted integer := 0;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    delete from public.enrollments
    where app_id = p_app_id
      and tester_id = v_uid;

    get diagnostics v_deleted = row_count;

    return jsonb_build_object(
        'unenrolled', v_deleted > 0,
        'app_id', p_app_id
    );
end;
$$;

revoke all on function public.unenroll_from_app(bigint) from public;
grant execute on function public.unenroll_from_app(bigint) to authenticated;
