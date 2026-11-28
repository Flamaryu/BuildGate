-- ============================================================================
-- Targeted Comment Replies (Notify Bug Reporter, App Owner, & Replied-To User)
-- ============================================================================

alter table public.feedback_comments
    add column if not exists reply_to_comment_id bigint references public.feedback_comments(id) on delete set null,
    add column if not exists reply_to_user_id uuid references public.profiles(id) on delete set null;

create or replace function private.notify_on_feedback_comment()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_fb public.feedback_items%rowtype;
    v_owner_id uuid;
    v_commenter_name text;
    v_recipient uuid;
begin
    select * into v_fb from public.feedback_items where id = new.feedback_id;
    if v_fb.id is null then
        return new;
    end if;

    select owner_id into v_owner_id
    from public.app_listings
    where id = v_fb.app_id;

    select username into v_commenter_name
    from public.profiles
    where id = new.author_id;

    -- Notify ONLY: bug reporter, app owner, and the specific commenter being replied to (deduplicated, never self)
    for v_recipient in
        select distinct recipient_id
        from (
            select v_fb.author_id as recipient_id
            union all
            select v_owner_id as recipient_id
            union all
            select new.reply_to_user_id as recipient_id
        ) targets
        where recipient_id is not null
          and recipient_id is distinct from new.author_id
    loop
        insert into public.notifications (user_id, type, title, body, target_app_id, target_feedback_id)
        values (
            v_recipient,
            'FEEDBACK_REPLY',
            case
                when v_recipient = new.reply_to_user_id then
                    coalesce(v_commenter_name, 'Someone') || ' replied to your comment on "' || left(v_fb.title, 50) || '"'
                else
                    coalesce(v_commenter_name, 'Someone') || ' replied on "' || left(v_fb.title, 60) || '"'
            end,
            left(new.body, 140),
            v_fb.app_id,
            v_fb.id
        );
    end loop;

    return new;
end;
$$;
