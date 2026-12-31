# BuildGate — Live Product Roadmap & Feature Tracker

🚀 **[Open the Live Interactive GitHub Roadmap Board](https://github.com/users/Flamaryu/projects/3)** · 💡 **[Suggest a Feature or Report a Bug](https://github.com/Flamaryu/BuildGate/issues/new/choose)** · ☕ **[Support on Ko-fi](https://ko-fi.com/flamaryu)**

> **How to use this live document:**
> - Vote on features by adding a **👍 reaction** on the linked GitHub Issue (sorted in the **🔥 Most Requested** view on our public board).
> - Move any feature row between status sections as it progresses (`Suggested` → `Considering` → `Planned` → `In Build` → `In Preview` → `Shipped` or `Rejected`).
> - Update **Votes / Engagement** and **Times Suggested** to prioritize what indie Android devs actually want most.

---

## Status Pipeline
`💡 Suggested` ➔ `🤔 Considering` ➔ `📋 Planned (To Add)` ➔ `🚧 In Build` ➔ `🧪 In Preview` ➔ `✅ Shipped` *(or `🚫 Rejected`)*

---

## ✅ Shipped (Added & Verified)
Features live in the Android app, Web Companion, and Supabase backend.

| ID | Feature | Area | Votes / Engagement | Times Suggested | Notes |
| :--- | :--- | :--- | :---: | :---: | :--- |
| `BG` | KMP Android + Web Companion (WasmJS/JS) shared UI | Core | — | — | Single Compose codebase with URL hash routing |
| `BG` | Live Supabase Auth (PKCE + Email/Google) & Postgres RLS | Backend | — | — | Profiles, Karma ledger triggers, `feedback-media` bucket |
| `BG` | 3-Step Guided Closed-Testing Opt-In Wizard | Tester | — | — | Google Group ➔ Play Web Opt-In ➔ `PackageManager` detect |
| `BG` | Daily Testing Queue Playlist & 14-Day Streak + 1-Day Grace | Tester | — | — | Sequential 60s daily check-ins + Karma rewards |
| `BG` | Floating QA Overlay Pill (`QaOverlayService`) | Android QA | — | — | Pause-safe bug logging, 1-tap screenshot, 15s screen clip |
| `BG` | Direct **Verify & Launch Next** + **Close Pill** in Overlay | Android QA | — | — | Advance through daily queue without returning to BuildGate |
| `BG` | Opt-In Foreground Anti-Cheat (`UsageStatsManager`) | Anti-Cheat | — | — | Freezes 60s timer if target app is backgrounded or screen locks |
| `BG` | Real ISO/IEC 18004 Scannable Web ➔ Phone QR Handoff | Web / Mobile | — | — | Pure-Kotlin QR encoder launching `buildgate://app/<pkg>` |
| `BG` | Unified Tier-2 Deep-Link Handshake + 6-Stack Publish Wizard | Developer | — | — | No-Code vs. Deep-Link cards; Kotlin/Java/Flutter/RN/Unity/Godot split snippets + ADB test |
| `BG` | Role-Scoped QA & Triage Hub (Owner vs. Read-Only Known Issues) | Developer / Tester | — | — | Grouped App Picker, sub-tabs, +25⚡ bug bounties, Play Packet export |
| `BG` | Foldable Continuity (Cover ↔ Inner Screen) | Android UX | — | — | `configChanges` + `movableContentOf` + `rememberSaveable` |
| `BG-013` | Hosted Web Companion + Cloudflare R2 Media Storage | Web / Infra | 0 | 1 | Live at `https://buildgatehub.com` on Cloudflare Workers Static Assets + `buildgate-media` R2 bucket |
| `BG-002` | Google OAuth Sign-In Provider (PKCE) | Auth | 0 | 1 | Live Google Sign-In on Android (`buildgate://auth`) and Web (`https://buildgatehub.com`) |
| `BG-010` | In-Overlay Mission Checklist & Pass/Fail Tap | Android QA | 0 | 1 | Mark QA missions Pass/Fail or file failed-mission bugs directly inside the Floating QA Pill |
| `BG-015` | Edit / Update Published Campaign & Build Version | Developer | 0 | 1 | Update build version, Play/Group links, category, custom icon, or Deep-Link Handshake anytime |
| `BG-016` | In-App Notifications + Targeted Bug Report Replies | Retention / QA | 0 | 1 | Live notification bell inbox + top toast banner + targeted `↩ Reply` threads with Play UGC flag/delete |
| `BG-004` | Play Console Production Access Questionnaire Helper | Developer | 0 | 1 | Auto-drafts all 6 Play Console answers (`≤ 300 chars` each) with 1-tap copy from live QA data |
| `BG-017` | Karma Economy v2 (Boosts Store & Fair-Play Penalties) | Economy | 0 | 1 | 48h Featured Spotlight, 2× Bug Bounty Pool, Re-Test Ping, Veteran Wave, Extra Grace Shield & SPAM penalties |
| `BG-018` | Play-Spec App Icon Upload/Edit & App Category Picker | Developer | 0 | 1 | Square `≤ 512×512 px` (`≤ 1 MB`) icon upload to R2 + 12-category selector on Publish & Edit |
| `BG-019` | System / Light / Dark / True OLED Black Themes | UX | 0 | 1 | Persistent theme switcher (`#000000` OLED Black) across Android and Web |
| `BG-020` | Fair Unenroll ("Leave Test") + Delayed Enrollment | Anti-Cheat / UX | 0 | 1 | Enrolls only on verified **Enroll & Start**; Leave dialog with reason picker, 24h grace, crash-report escape hatch & `-15⚡ / -0.25★` early-exit penalty |
| `BG-021` | Enhanced 14-Day Health Dashboard + 1-Tap Daily Nudge | Developer | 0 | 1 | 12-tester Readiness Gate, Build Adoption, Device/OS Matrix, Tester Roster & 24h rate-limited Nudge RPC |
| `BG-022` | Atomic Bug Upvote Toggle (`▲`) & Verified App Links | QA / Infra | 0 | 1 | Persistent `toggle_feedback_upvote` RPC + live Play App Signing `/.well-known/assetlinks.json` |
| `BG-023` | Release R8 Shrinking (`mapping.txt`) & Native Debug Symbols | Android Release | 0 | 1 | Enabled R8 minification/resource shrinking + `SYMBOL_TABLE` debug symbols (4 MB release APK) |
| `BG-025` | Configurable Test Duration (`14d–30d`), Play Cohort Clock & Roster Slot Cap | Developer / Tester | 0 | 1 | Owner-configurable `14d/16d/21d/30d` targets, Warm-Up + Synced Safe-to-Uninstall date (auto-starts at 12 testers or manual owner start with external tester count), 7-day anti-trap free exit, and hard `target_testers` roster cap (`16/16 Full`) |
| `BG-027` | Web Companion & Developer Hub v2 (`/`, `/app/<pkg>`, `/hub`) | Web / Developer | 0 | 1 | Instant HTML landing page with live stats, dynamic OpenGraph shareable campaign pages, Developer-first `/hub` nav, inline HTML5 video/screenshot lightbox, 1-click Copy as GitHub Issue, downloadable `.md`/`.csv` Play Packets, Share/Reddit post templates, and Phone Queue Launchpad |
| `BG-026` | Graduated to Production Showcase & Organic Play Review Links | Developer / Community | 0 | 1 | Owner `🏆 Mark Approved for Production` RPC removes app from active testing queues, notifies testers, and spotlights it in Discover `🏆 Live on Play` with policy-safe, zero-Karma Play Store & honest review links |
| `BG-014` | Firebase Push Notifications (FCM) + Crashlytics | Retention / Ops | 0 | 1 | Live Firebase BoM `35.2.0` + Crashlytics + `BuildGateFirebaseMessagingService` + Supabase `device_push_tokens` + `send-push-notification` FCM v1 Edge Function |
| `BG-029` | Tester `@handle` & Trust Score on Developer Roster | Developer / Trust | 0 | 1 | Shows each enrolled tester's public BuildGate `@handle`, `★` trust rating, reliability badge (`⭐ Veteran` / `🛡️ Reliable` / `🟡 Watch`), and completed test count in `📈 14-Day Health` (never exposing personal email) |
| `BG-031` | Deep-Link Handshake v2: Home-Screen Auto-Credit & External Tester Telemetry | Anti-Cheat / Developer | 0 | 1 | Per-enrollment opaque `bg_tester_token` (backfilled retroactively for No-Code → Deep-Link upgrades) auto-verifies BuildGate testers at 60s from home-screen opens (`+15⚡` + quiet FCM push), while anonymous SHA-256 `install_id` heartbeats track external tester daily opens (`0s / 10s+ / 60s+` & `14d Unique`) into `📈 14-Day Health` & Play Production Packet |
| `BG-032` | Deep-Link Handshake v3: Optional Non-PII Device Specs & Transparency Guide | Anti-Cheat / Developer | 0 | 1 | Opt-in `COLLECT_DEVICE_SPECS` toggle + server-side `app_listings.collect_device_specs` gate captures non-PII OS, model, form factor (`Phone/Tablet/Foldable`), screen resolution, DPI & app version across all 6 language snippets; adds inline "What It Does / Does NOT Do" & Play Data Safety guide, unified `📱 Device & OS Coverage Matrix` in `📈 14-Day Health`, and auto-feeds Play Production Packet (`Q3` & `Q6`) |
| `BG-033` | Verified Production Graduation v2 (Play Check, Pro-Rated Tester Bonuses & Community Launch Alerts) | Developer / Community | 0 | 1 | `verify-and-graduate-app` Edge Function verifies the package is publicly live (`HTTP 200`, non-Early Access) on Google Play before graduating (`✅ Play-Verified`), guards graduated apps against any negative Karma penalty, awards mid-clock active testers a pro-rated Graduation Bonus (`15–100⚡` + `+0.10★` trust), and notifies both testers and the opt-out BuildGate community |
| `BG-011` | AI QA Mission Generator + Play Production Packet v2 (Gemini) | AI / Developer | 0 | 1 | Rate-limited `ai-qa-assistant` Edge Function (Gemini 3.5 Flash-Lite) powers 1-tap QA mission generation in QA Missions Studio & Publish Wizard, plus streamlined, grammar-clean, inline-editable Play Production Access answers with **✨ AI Polish** |
| `BG-034` | Timezone-Aware Daily Digests (New Apps Looking for Testers + Live on Play) | Retention / Community | 0 | 1 | Hourly Cloudflare Worker Cron (`0 * * * *`) ➔ `send-daily-digests` Edge Function ➔ `dispatch_hourly_daily_digests()` sends once-a-day local-timezone roundups at **11:00 AM local** (new apps needing testers) and **6:00 PM local** (newly Play-verified launches), with automatic Android/Web timezone sync & separate Account Settings opt-out toggles |
| `BG-028` | Hybrid Multi-Language UI (9 Languages) + On-Demand Cached `🌐 Translate` in QA Hub | Global / AI | 0 | 1 | System/Browser auto-detected UI + Account Settings Language Picker (`en/es/pt/fr/de/hi/id/ja/ko`), plus 1-tap `🌐 Translate` on QA Hub bug reports, comments & missions backed by Supabase `translation_cache` + Gemini 3.5 Flash-Lite |
| `BG-035` | Public Developer Profiles & App Portfolio Showcase (`/dev/<handle>`) | Community / Growth | 0 | 1 | Public developer portfolios with R2 avatar, bio, validated social/Play links, reputation stats (`⚡ Karma`, `★ Trust`, `🚀 Shipped`, `🐞 Bugs Triaged`, `🧪 Apps Tested`), BuildGate `🏆 Live on Play` & `🧪 Testing Now` tabs, external `⭐ More Apps` showcase (`≤ 6` apps × `4` screenshots with lightbox), Public/Private toggle + UGC Report, Android App Link (`buildgate://dev/<handle>`), and Cloudflare Worker OpenGraph SSR share page (`https://buildgatehub.com/dev/<handle>`) |
| `BG-036` | Bold & Playful Design System Refresh (`BgCard`, `BgChunkyButton`, `BgPill`, `BgAvatar`) | Design / UX | 0 | 1 | Duolingo / Discord-inspired Blurple-Violet, Fuchsia, Emerald Mint & Karma Gold palette across System / Light / Dark / OLED Black, tactile 3D chunky buttons with press travel, `24.dp` bordered cards with gradient accent bars, clickable `@handle` pills across Discover, Queue, Campaign, QA Hub & Account, and aligned Floating QA Overlay colors |
| `BG-037` | Redesigned App, Hub & Sign-In Pages | Design / UX | 0 | 1 | New stage colors, Barlow type and flat components replace the BG-036 look across Discover, Queue, Dev Hub, Account and the QA overlay. Dev Hub opens on your next step, and the gate graphic shows how ready each test is |
| `BG-038` | Modular Developer Profiles v2 | Community / Growth | 0 | 1 | One profile layout everywhere, with Developer and Tester sides, a featured app, and Bluesky, Mastodon and Reddit links. Account and profile numbers now always match |
| `BG-039` | Six Color Themes | Design / UX | 0 | 1 | Pick from six themes in Account. Each works in Light, Dark and OLED Black |
| `BG-040` | New Gate App Icon + Icon Picker | Design / UX | 0 | 1 | New launcher icon with five alternatives to choose from, plus a proper notification icon. On the web the choice changes the browser tab icon |
| `BG-041` | Redesigned Landing, Privacy & Shared App Pages | Web | 0 | 1 | `buildgatehub.com` matches the app, shows live counts, and says clearly when a shared test has closed or gone live. The privacy policy is updated |
| `BG-042` | Daily Google Play Check + Fair Finishes | Developer / Tester | 0 | 1 | A daily check spots apps that went live on Google Play but were not marked. Tests that go live or close early count as finished, with prorated Karma for testers who checked in |
| `BG-043` | Clearer Daily Queue & Past Tests | Tester | 0 | 1 | One rule for check-ins due everywhere, and tests you no longer run move to Past tests |
| `BG-044` | More Reliable Overlay Bug Reports | Android QA | 0 | 1 | Unsent reports are kept and sent later, several bugs per app each keep their own screenshot or clip, screen capture asks once per session, and the timer resumes on return |
| `BG-045` | Private Emails & Locked Scores | Security | 0 | 1 | Emails stay out of public profiles, and Karma, trust and streak values can only be changed by the server |
| `BG-046` | Pull Down to Refresh | UX | 0 | 1 | Works on Discover, Queue, Dev Hub, Account, profiles and app pages, on Android and mobile web |
| `BG-047` | Pinch Zoom & Back Swipe on Mobile Web | Web / Mobile | 0 | 1 | Zoom in on any page, and go back a page with the browser's back gesture or button |
| `BG-048` | Discover Pages | UX | 0 | 1 | 9 apps per page by default, with 18 and 36 as options. Your choice is remembered |
| `BG-049` | Profile Photo Editor | Community / UX | 0 | 1 | Use a photo of any size, then drag and zoom it to fit the round frame, with a preview before saving |
| `BG-050` | Recruit Testers Post | Growth | 0 | 1 | A ready-to-post Reddit or Discord message with your app page link. Copy it, or open Reddit with it filled in |
| `BG-051` | Founding Member Badge | Community | 0 | 1 | A numbered, permanent profile badge for the first 100 people to list an app or reach day 14 of a test |
| `BG-053` | Update Prompt on Android | UX | 0 | 1 | Google Play's own "Update available" message when you open an older version. Never during a check-in, and "No thanks" keeps it quiet for 3 days |
| `BG-054` | Fair Rules Before the Clock | Economy | 0 | 1 | Missed days cost nothing until a test's 14 days start. Leaving or uninstalling is free after 7 days without a start |
| `BG-055` | Local Check-in Days | UX | 0 | 1 | Check-in days end at midnight where you are, and safe uninstall dates use your own time zone |

---

## 🧪 In Preview (Built / Testing Internally Before Public Rollout)
Features working in local/closed builds awaiting live testing and polish.

| ID | Feature | Area | Votes / Engagement | Times Suggested | Preview Status |
| :--- | :--- | :--- | :---: | :---: | :--- |
| `BG-001` | Live Supabase Edge Function (`verify-deeplink-heartbeat`) | Anti-Cheat | 0 | 1 | Live & upgraded to v3 (supports legacy `nonce`, `bg_tester_token`, anonymous `install_id` heartbeats, and server-gated optional non-PII device specs) |

---

## 🚧 In Build (Actively Being Developed)
Features currently in progress.

| ID | Feature | Area | Votes / Engagement | Times Suggested | Owner / Branch |
| :--- | :--- | :--- | :---: | :---: | :--- |
| — | *(Move next priority item from **Planned** here when starting work)* | — | — | — | — |

---

## 📋 Planned (Committed — To Add Next)
High-priority features approved for upcoming milestones.

| ID | Feature | Area | Votes / Engagement | Times Suggested | Priority | Summary |
| :--- | :--- | :--- | :---: | :---: | :---: | :--- |
| `BG-030` | **Launch Day Spotlight (`-150⚡` Karma Ping for Graduated Apps)** | Economy / Growth | 0 | 1 | P1 | Let owners of `🏆 Live on Play` graduated apps spend `-150⚡` (1×/30d cooldown) to pin their app for 72h and send a policy-safe, zero-Karma-for-reviewers launch announcement push (with an Account opt-out toggle) |
| `BG-012` | **Randomized / Stratified Mission Assignment** | AI / QA | 0 | 1 | P1 | Randomly assigns different missions across your 16+ testers so every screen/flow gets coverage instead of everyone testing screen 1 |
| `BG-052` | **Referral Karma Link** | Growth / Economy | 0 | 1 | P2 | Invite a developer from your profile link; both get Karma once the new person has checked in on 3 different days |
| `BG-024` | **Passkeys (WebAuthn Biometric Sign-In)** | Auth | 0 | 1 | P2 | Passwordless Face/Fingerprint sign-in via Android Credential Manager + WebAuthn (`assetlinks.json` prepped) |

---

## 🤔 Considering (Thinking About Adding)
Strong ideas under evaluation — move to **Planned** once scoped or **Rejected** if out of scope.

| ID | Feature | Area | Votes / Engagement | Times Suggested | Why We're Thinking About It |
| :--- | :--- | :--- | :---: | :---: | :--- |
| `BG-003` | **AI Bug Deduplication & Repro Cleanup** | AI / Triage | 0 | 0 | Auto-clusters duplicate tester reports (*"4 testers hit this on Android 15"*) and formats messy notes into clean repro steps |
| `BG-005` | **Device & OS Coverage Matrix Recruiting** | QA / Matching | 0 | 0 | Let devs request hardware gaps (*"Need 3 Samsung or Android 13 testers"*) with bonus Karma for matching devices |
| `BG-006` | **Build-Update "Verify Fix" Regression Loop** | QA Pipeline | 0 | 0 | When a dev bumps version (`v1.6.0 ➔ v1.6.1`), auto-assign a quick "Verify Fix" mission for bugs marked Fixed |
| `BG-007` | **GitHub Issues / Linear / Discord Webhook Sync** | Integrations | 0 | 0 | Push triaged bugs (with screenshot, video clip, device specs) directly to a developer's repo or Discord channel |
| `BG-008` | **Tester Reliability Tiers & Anti-Churn Score** | Anti-Cheat | 0 | 0 | Surface 14-day completion rate & accepted bug ratio; prioritize reliable testers' apps and throttle Day-2 uninstallers |
| `BG-009` | **Optional Logcat / Crash Stack-Trace Attachment** | Android QA | 0 | 0 | Lightweight optional helper to attach recent crash logs alongside screenshots and 15s clips |

---

## 💡 Community Suggested (Inbox)
New ideas submitted by indie devs & testers. Triage into **Considering**, **Planned**, or **Rejected**.

| ID | Feature | Suggested By | Votes / Engagement | Times Suggested | GitHub Issue | Notes |
| :--- | :--- | :--- | :---: | :---: | :---: | :--- |
| — | *(Add community suggestions here as they come in)* | — | 0 | 0 | — | — |

---

## 🚫 Rejected / Won't Build
Documenting what we intentionally say **no** to (and why) saves contributors time and keeps BuildGate secure and Play-Store compliant.

| ID | Feature | Votes / Engagement | Times Suggested | Reason Rejected |
| :--- | :--- | :---: | :---: | :--- |
| `BG-R01` | Browser-only 60s check-ins (no Android device) | 0 | 0 | Easily spoofed; undermines Google Play's real-device 14-day engagement requirement |
| `BG-R02` | Mandatory `UsageStatsManager` for all testers | 0 | 0 | Hurts onboarding and Play Store review; kept strictly opt-in with graceful fallback |
| `BG-R03` | Automated / bot-driven app opening or auto-clicking | 0 | 0 | Violates Google Play policies and defeats real QA feedback |

---

## Quick Template for Adding a Feature
```markdown
| `BG-0XX` | **Feature Title** | Area | 0 | 1 | Short description of the developer/tester benefit |
```
