-- ============================================================================
-- Exact 3-Rule Comment Notification Routing (Zero Noise)
-- 1) Direct Reply under a comment -> ONLY the replied-to comment owner
-- 2) Top-level comment by bug reporter or app owner -> ONLY the other one
-- 3) Top-level comment by non-bug-reporter / non-owner -> ONLY the app owner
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
    v_commenter_name text;
    v_recipient uuid := null;
    v_title text;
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

    if new.reply_to_user_id is not null then
        -- Rule 3: Direct reply under a comment -> ONLY that comment's author
        v_recipient := new.reply_to_user_id;
        v_title := coalesce(v_commenter_name, 'Someone') || ' replied to your comment on "' || left(v_fb.title, 50) || '"';
    elsif new.author_id = v_owner_id then
        -- Rule 1a: App owner commented -> ONLY the bug reporter
        v_recipient := v_fb.author_id;
        v_title := coalesce(v_commenter_name, 'Developer') || ' commented on "' || left(v_fb.title, 60) || '"';
    else
        -- Rule 1b (bug reporter commented) & Rule 2 (non-bug-reporter commented) -> ONLY the app owner
        v_recipient := v_owner_id;
        v_title := coalesce(v_commenter_name, 'Tester') || ' commented on "' || left(v_fb.title, 60) || '"';
    end if;

    -- Never notify yourself
    if v_recipient is not null and v_recipient is distinct from new.author_id then
        insert into public.notifications (user_id, type, title, body, target_app_id, target_feedback_id)
        values (
            v_recipient,
            'FEEDBACK_REPLY',
            v_title,
            left(new.body, 140),
            v_fb.app_id,
            v_fb.id
        );
    end if;

    return new;
end;
$$;
