-- ============================================================================
-- Official Launch Cleanup & Fresh Standing Reset
--   1. Delete the 3 pre-launch test apps (#8 NovaPulse Test, #11 FocusPulse Pro, #13 TestApp)
--   2. Reset all profiles to 50⚡ Karma & 5.00★ Trust Score (keeping real apps, enrollments & streaks)
--   3. Reset karma_ledger to a clean +50⚡ launch baseline per user
--   4. Broadcast celebratory launch reset notification to all users
-- ============================================================================

-- 1. Delete ONLY the 3 confirmed fake/test apps (double-guarded by id + package_name)
delete from public.app_listings
where id in (8, 11, 13)
  and package_name in ('com.novapulse.app', 'com.focuspulse.app', 'com.example.testapp');

-- 2. Reset all users' Karma & Trust Score to brand-new launch standing
update public.profiles
set karma_points = 50,
    trusted_score = 5.00,
    updated_at = now();

-- 3. Replace pre-launch karma_ledger history with a clean +50⚡ launch baseline per user
delete from public.karma_ledger;

insert into public.karma_ledger (user_id, delta, reason, app_id, note)
select
    p.id,
    50,
    'SIGNUP_WELCOME',
    null,
    'Official Launch Reset — Fresh 50⚡ Starter Karma & 5.0★ Trust Score'
from public.profiles p;

-- 4. Notify all users (in-app + FCM push via notifications webhook)
insert into public.notifications (user_id, type, title, body, target_app_id)
select
    p.id,
    'SYSTEM',
    '🚀 BuildGate Is Officially Live — Fresh Karma & Trust Reset!',
    'BuildGate is now live on Google Play! Everyone''s Karma (50⚡) and Trust Score (5.0★) have been reset to a clean slate for launch. Your active apps, enrollments, and streaks are untouched — happy testing!',
    null
from public.profiles p;
