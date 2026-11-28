-- ============================================================================
-- Notify ALL thread participants (bug author, app owner, and prior commenters)
-- ============================================================================

create or replace function private.notify_on_feedback_comment()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_fb public.feedback_items%rowtype;
    v_owner_id uuid;
    v_app_title text;
    v_commenter_name text;
    v_recipient uuid;
begin
    select * into v_fb from public.feedback_items where id = new.feedback_id;
    if v_fb.id is null then
        return new;
    end if;

    select owner_id, title into v_owner_id, v_app_title
    from public.app_listings
    where id = v_fb.app_id;

    select username into v_commenter_name
    from public.profiles
    where id = new.author_id;

    for v_recipient in
        select distinct recipient_id
        from (
            select v_fb.author_id as recipient_id
            union all
            select v_owner_id as recipient_id
            union all
            select fc.author_id as recipient_id
            from public.feedback_comments fc
            where fc.feedback_id = new.feedback_id
        ) participants
        where recipient_id is not null
          and recipient_id is distinct from new.author_id
    loop
        insert into public.notifications (user_id, type, title, body, target_app_id, target_feedback_id)
        values (
            v_recipient,
            'FEEDBACK_REPLY',
            coalesce(v_commenter_name, 'Someone') || ' replied on "' || left(v_fb.title, 60) || '"',
            left(new.body, 140),
            v_fb.app_id,
            v_fb.id
        );
    end loop;

    return new;
end;
$$;
