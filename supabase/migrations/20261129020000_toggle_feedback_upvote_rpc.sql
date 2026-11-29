-- ============================================================================
-- Atomic Toggle Feedback Upvote RPC + Accurate Upvotes Column Sync
-- ============================================================================

alter table public.feedback_items
    add column if not exists upvotes integer not null default 0;

-- Backfill existing upvote counts from public.feedback_upvotes
update public.feedback_items fi
set upvotes = coalesce((
    select count(*)::integer
    from public.feedback_upvotes fu
    where fu.feedback_id = fi.id
), 0);

create or replace function public.toggle_feedback_upvote(
    p_feedback_id bigint
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_already boolean := false;
    v_new_count integer := 0;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    select exists (
        select 1 from public.feedback_upvotes
        where feedback_id = p_feedback_id
          and user_id = v_uid
    ) into v_already;

    if v_already then
        delete from public.feedback_upvotes
        where feedback_id = p_feedback_id
          and user_id = v_uid;
    else
        insert into public.feedback_upvotes (feedback_id, user_id)
        values (p_feedback_id, v_uid)
        on conflict do nothing;
    end if;

    select count(*)::integer into v_new_count
    from public.feedback_upvotes
    where feedback_id = p_feedback_id;

    update public.feedback_items
    set upvotes = v_new_count
    where id = p_feedback_id;

    return jsonb_build_object(
        'feedback_id', p_feedback_id,
        'upvoted', (not v_already),
        'upvotes', v_new_count
    );
end;
$$;

revoke all on function public.toggle_feedback_upvote(bigint) from public;
grant execute on function public.toggle_feedback_upvote(bigint) to authenticated;
