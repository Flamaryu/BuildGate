-- Account Management: self-service handle update RPC + automatic profile email sync on auth.users email change

create or replace function public.update_own_username(
    p_username text
)
returns text
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_clean text := trim(coalesce(p_username, ''));
    v_taken boolean := false;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    if length(v_clean) < 2 then
        raise exception 'Handle must be at least 2 characters.';
    end if;

    if length(v_clean) > 32 then
        raise exception 'Handle must be 32 characters or fewer.';
    end if;

    select exists(
        select 1
        from public.profiles
        where id <> v_uid
          and lower(trim(username)) = lower(v_clean)
    ) into v_taken;

    if v_taken then
        raise exception 'That handle is already taken. Try another one.';
    end if;

    update public.profiles
    set username = v_clean,
        updated_at = now()
    where id = v_uid;

    if not found then
        raise exception 'Profile not found for current user.';
    end if;

    return v_clean;
end;
$$;

revoke execute on function public.update_own_username(text) from public, anon;
grant execute on function public.update_own_username(text) to authenticated;

-- Keep public.profiles.google_email in sync whenever auth.users.email changes
create or replace function private.sync_profile_email_from_auth()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
    if new.email is distinct from old.email and new.email is not null then
        update public.profiles
        set google_email = new.email,
            updated_at = now()
        where id = new.id;
    end if;
    return new;
end;
$$;

drop trigger if exists trg_sync_profile_email_on_auth_update on auth.users;
create trigger trg_sync_profile_email_on_auth_update
    after update of email on auth.users
    for each row
    execute function private.sync_profile_email_from_auth();
