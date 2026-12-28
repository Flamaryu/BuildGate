-- ============================================================================
-- Privacy and integrity fix for public.profiles and public.enrollments.
-- Safe for app versions that are already installed.
--   1. Emails are no longer copied into public.profiles, which anyone can read.
--      Sign-in keeps its own copy in auth.users, where it is still unique.
--   2. Karma, trust score, streaks and test status can only change through the
--      server's functions. The first migration granted single columns, but Supabase
--      grants whole tables by default, so without a revoke those grants did not limit
--      anything.
--   3. get_own_devices(): lets the app load your devices without a public read, so
--      supabase/later/20270201000000_hide_private_profile_columns.sql can follow.
-- ============================================================================

-- 1. Stop copying emails, then clear the copies that exist
create or replace function private.handle_new_auth_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
    base_name text;
    candidate text;
    suffix integer := 1;
begin
    base_name := coalesce(
        nullif(trim(new.raw_user_meta_data->>'username'), ''),
        nullif(trim(new.raw_user_meta_data->>'full_name'), ''),
        split_part(coalesce(new.email, 'tester'), '@', 1)
    );
    if char_length(base_name) < 2 then
        base_name := 'Tester';
    end if;
    base_name := left(base_name, 34);
    candidate := base_name;

    while exists (
        select 1 from public.profiles p
        where lower(trim(p.username)) = lower(trim(candidate))
    ) loop
        suffix := suffix + 1;
        candidate := left(base_name, 32) || '_' || suffix::text;
    end loop;

    insert into public.profiles (id, username, karma_points)
    values (new.id, left(candidate, 40), 50)
    on conflict (id) do nothing;

    insert into public.karma_ledger (user_id, delta, reason, note)
    values (new.id, 50, 'SIGNUP_WELCOME', 'Welcome starter Karma credit');

    return new;
end;
$$;

drop trigger if exists trg_sync_profile_email_on_auth_update on auth.users;
drop function if exists private.sync_profile_email_from_auth();

update public.profiles set google_email = '' where google_email <> '';

-- 2. Only these columns can be written directly, and only on your own row (RLS)
revoke insert, update, delete, truncate on public.profiles from anon, authenticated;
grant update (username, registered_devices, updated_at) on public.profiles to authenticated;

revoke update, delete, truncate on public.enrollments from anon, authenticated;
grant update (has_joined_google_group, has_accepted_play_opt_in, last_seen_version_code)
    on public.enrollments to authenticated;

-- 3. Your own registered devices
create or replace function public.get_own_devices()
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
    select p.registered_devices from public.profiles p where p.id = (select auth.uid());
$$;

revoke all on function public.get_own_devices() from public, anon;
grant execute on function public.get_own_devices() to authenticated;
