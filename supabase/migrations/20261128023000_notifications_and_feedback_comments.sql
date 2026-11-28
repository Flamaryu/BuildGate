-- ============================================================================
-- In-App Notifications + Bug Report Reply Threads (with Play UGC Flag/Delete)
-- ============================================================================

-- 1. Feedback Comments (Dev <-> Tester reply thread on feedback_items)
create table if not exists public.feedback_comments (
    id bigint generated always as identity primary key,
    feedback_id bigint not null references public.feedback_items(id) on delete cascade,
    author_id uuid not null references public.profiles(id) on delete cascade,
    body text not null check (char_length(trim(body)) between 1 and 1000),
    is_flagged boolean not null default false,
    created_at timestamptz not null default now()
);

create index if not exists feedback_comments_feedback_id_idx
    on public.feedback_comments (feedback_id, created_at asc);

alter table public.feedback_comments enable row level security;

grant select, insert, delete on public.feedback_comments to authenticated;
grant select on public.feedback_comments to anon;

drop policy if exists "feedback_comments_select_visible" on public.feedback_comments;
create policy "feedback_comments_select_visible" on public.feedback_comments
    for select to anon, authenticated
    using (not is_flagged or (select auth.uid()) = author_id);

drop policy if exists "feedback_comments_insert_own" on public.feedback_comments;
create policy "feedback_comments_insert_own" on public.feedback_comments
    for insert to authenticated
    with check ((select auth.uid()) = author_id);

drop policy if exists "feedback_comments_delete_own_or_app_owner" on public.feedback_comments;
create policy "feedback_comments_delete_own_or_app_owner" on public.feedback_comments
    for delete to authenticated
    using (
        (select auth.uid()) = author_id
        or exists (
            select 1
            from public.feedback_items fi
            join public.app_listings al on al.id = fi.app_id
            where fi.id = feedback_id
              and al.owner_id = (select auth.uid())
        )
    );

-- Safe UGC report/flag RPC
create or replace function public.flag_feedback_comment(p_comment_id bigint)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    update public.feedback_comments
    set is_flagged = true
    where id = p_comment_id;

    return jsonb_build_object('flagged', true, 'comment_id', p_comment_id);
end;
$$;

revoke all on function public.flag_feedback_comment(bigint) from public;
grant execute on function public.flag_feedback_comment(bigint) to authenticated;

-- 2. In-App Notifications Feed
create table if not exists public.notifications (
    id bigint generated always as identity primary key,
    user_id uuid not null references public.profiles(id) on delete cascade,
    type text not null,
    title text not null,
    body text not null,
    target_app_id bigint references public.app_listings(id) on delete cascade,
    target_feedback_id bigint references public.feedback_items(id) on delete cascade,
    is_read boolean not null default false,
    created_at timestamptz not null default now()
);

create index if not exists notifications_user_created_idx
    on public.notifications (user_id, is_read, created_at desc);

alter table public.notifications enable row level security;

grant select, delete on public.notifications to authenticated;
grant update (is_read) on public.notifications to authenticated;

drop policy if exists "notifications_select_own" on public.notifications;
create policy "notifications_select_own" on public.notifications
    for select to authenticated
    using ((select auth.uid()) = user_id);

drop policy if exists "notifications_update_read_own" on public.notifications;
create policy "notifications_update_read_own" on public.notifications
    for update to authenticated
    using ((select auth.uid()) = user_id)
    with check ((select auth.uid()) = user_id);

drop policy if exists "notifications_delete_own" on public.notifications;
create policy "notifications_delete_own" on public.notifications
    for delete to authenticated
    using ((select auth.uid()) = user_id);

-- 3. Automatic Triggers (Server-Side Notification Generation)

-- A. Notify app owner when a tester submits new feedback
create or replace function private.notify_on_new_feedback()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_owner_id uuid;
    v_app_title text;
    v_author_name text;
begin
    select owner_id, title into v_owner_id, v_app_title
    from public.app_listings
    where id = new.app_id;

    if v_owner_id is null or v_owner_id = new.author_id then
        return new;
    end if;

    select username into v_author_name
    from public.profiles
    where id = new.author_id;

    insert into public.notifications (user_id, type, title, body, target_app_id, target_feedback_id)
    values (
        v_owner_id,
        'NEW_FEEDBACK',
        'New ' || replace(new.category, '_', ' ') || ' on ' || coalesce(v_app_title, 'your app'),
        coalesce(v_author_name, 'A tester') || ': ' || left(new.title, 120),
        new.app_id,
        new.id
    );
    return new;
end;
$$;

drop trigger if exists trg_notify_on_new_feedback on public.feedback_items;
create trigger trg_notify_on_new_feedback
    after insert on public.feedback_items
    for each row execute function private.notify_on_new_feedback();

-- B. Notify feedback author when dev updates status or awards bounty
create or replace function private.notify_on_feedback_triaged()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_app_title text;
    v_title text;
    v_body text;
begin
    if new.status is not distinct from old.status and new.bounty_awarded is not distinct from old.bounty_awarded then
        return new;
    end if;

    select title into v_app_title
    from public.app_listings
    where id = new.app_id;

    if new.bounty_awarded = true and coalesce(old.bounty_awarded, false) = false then
        v_title := 'Bug Bounty Earned! +25⚡ on ' || coalesce(v_app_title, 'App');
        v_body := 'Developer accepted "' || left(new.title, 100) || '" (' || replace(new.status, '_', ' ') || ').';
    elsif new.status = 'FIXED' then
        v_title := 'Issue Marked Fixed on ' || coalesce(v_app_title, 'App');
        v_body := '"' || left(new.title, 100) || '" was marked Fixed by the developer.';
    elsif new.status = 'IN_PROGRESS' then
        v_title := 'Developer Reviewing Your Report';
        v_body := '"' || left(new.title, 100) || '" on ' || coalesce(v_app_title, 'App') || ' is now In Progress.';
    else
        return new;
    end if;

    insert into public.notifications (user_id, type, title, body, target_app_id, target_feedback_id)
    values (
        new.author_id,
        case when new.bounty_awarded and not coalesce(old.bounty_awarded, false) then 'KARMA_BOUNTY' else 'FEEDBACK_STATUS' end,
        v_title,
        v_body,
        new.app_id,
        new.id
    );
    return new;
end;
$$;

drop trigger if exists trg_notify_on_feedback_triaged on public.feedback_items;
create trigger trg_notify_on_feedback_triaged
    after update on public.feedback_items
    for each row execute function private.notify_on_feedback_triaged();

-- C. Notify bug author & app owner when someone replies in a feedback thread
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

    -- Notify bug author if someone else replied
    if v_fb.author_id is distinct from new.author_id then
        insert into public.notifications (user_id, type, title, body, target_app_id, target_feedback_id)
        values (
            v_fb.author_id,
            'FEEDBACK_REPLY',
            coalesce(v_commenter_name, 'Developer') || ' replied on "' || left(v_fb.title, 60) || '"',
            left(new.body, 140),
            v_fb.app_id,
            v_fb.id
        );
    end if;

    -- Notify app owner if someone else (not owner, not already notified as bug author) replied
    if v_owner_id is not null and v_owner_id is distinct from new.author_id and v_owner_id is distinct from v_fb.author_id then
        insert into public.notifications (user_id, type, title, body, target_app_id, target_feedback_id)
        values (
            v_owner_id,
            'FEEDBACK_REPLY',
            coalesce(v_commenter_name, 'Tester') || ' replied on ' || coalesce(v_app_title, 'your app'),
            left(new.body, 140),
            v_fb.app_id,
            v_fb.id
        );
    end if;

    return new;
end;
$$;

drop trigger if exists trg_notify_on_feedback_comment on public.feedback_comments;
create trigger trg_notify_on_feedback_comment
    after insert on public.feedback_comments
    for each row execute function private.notify_on_feedback_comment();
