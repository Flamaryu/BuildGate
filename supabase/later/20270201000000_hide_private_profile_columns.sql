-- NOT READY TO RUN. Move this into supabase/migrations once most people have an app
-- version that includes get_own_devices() (added with migration 20261228230000).
-- Older versions read every profile column at sign-in, so running it early signs them
-- in without a profile.
--
-- Hides registered_devices and google_email from everyone.
-- A new column on public.profiles stays private until it is added to this list.
revoke select on public.profiles from anon, authenticated;
grant select (
    id, username, karma_points, trusted_score, completed_campaigns_count,
    notify_community_launches, notify_new_apps_digest, timezone_offset_minutes,
    bio, avatar_url, website_url, github_url, x_url, play_developer_url,
    bluesky_url, mastodon_url, reddit_url, featured_app_ref,
    is_profile_public, created_at, updated_at
) on public.profiles to anon, authenticated;
