# Public website redesign

Date: 2026-12-28. Status: approved 2026-12-28. Ships before the app themes.
Mockups: https://claude.ai/artifact/DHqB4ZaNxZj4yY59owGdCt (Website page)

## Why

The landing, privacy and shared app pages still use the old indigo look, and the landing page lists features in insider terms. A developer who has never heard of BuildGate should understand it and list an app.

## Pages

- **Landing (`/`):** blue top block with "Get your app through Google's 14-day test" and a gate of 14 stones; live counts; the four bug stages; three steps each for developers and testers; up to three real apps with open tester spots; closing call to action. Main buttons: "List your app" (`/hub`) and "Get the Android app". The Google Group link sits in the tester steps, because the Android test needs it first.
- **Privacy (`/privacy`, `/privacy-policy`):** new look, contents list, wording kept except the additions below.
- **Shared app pages (`/app/...`) and the "Open in BuildGate" fallback:** same look, all existing content and links kept.
- **`favicon.svg`, the web app loading screen and `theme-color`:** Gate icon and ink.

## Must keep working

- Sign-in returns: `/?code=`, `/?error=` and `#access_token=` still forward to `/hub`, as do old `#/` links.
- `#account-deletion` on the privacy page (Google Play may point to it), link previews, cache times, and escaping of everything that comes from the database.
- If live data can't load, the counts and app list are left out. No made-up numbers.

## Privacy wording to draft for the owner

- Crash reports through Firebase Crashlytics.
- The device token used for push notifications.
- One screen capture approval covers the whole test session.

The owner reviews this wording before it goes live, and checks the Google Play data safety answers.

## How it is built

Shared styles, header, footer, logo and `escapeHtml` move to one Worker file; each page gets its own file, so `index.ts` only routes. Barlow is loaded the same way for all pages. No scripts beyond the existing sign-in forwarding.

Approaches: recolor the old pages (quick, but keeps the confusing copy); move the pages into the Compose app (slower first load, worse link previews); **rebuild as plain Worker pages (chosen)**.

## Checks

Type check; page tests for routes, forwarding, escaping and missing data; screenshots at phone and computer width; contrast 4.5:1; keyboard focus visible.

## Not included

Dark version of the public pages, translations, and changes to `/hub` or `/dev` beyond the icon and loading screen.
