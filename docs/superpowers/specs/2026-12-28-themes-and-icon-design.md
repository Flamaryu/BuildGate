# Color themes and app icon

Date: 2026-12-28. Status: approved 2026-12-28.
Mockups: https://claude.ai/artifact/DHqB4ZaNxZj4yY59owGdCt

## Why

The launcher icon and browser icon still use the old purple gradient, which no longer matches the app. People should also be able to make BuildGate their own by picking its colors and its icon, on top of the existing System, Light, Dark and OLED setting.

## What people get

On Account, under Appearance:

1. **Color theme:** Ink (default, exactly today's colors), Tide, Moss, Berry, Ember, Graphite. Tapping one recolors the app at once.
2. **Brightness:** System, Light, Dark, OLED, as now. Any theme works with any brightness.
3. **App icon:** Gate (default), Sunny, Sky, Paper, Mint, Blackout.
4. **Language**, as now.

Theme and icon are separate choices, saved on the device. Choosing Berry does not change the icon.

## Rules

- Themes change page, cards, sunken areas, lines, text, main buttons and the brand band.
- Found, Confirmed, Fixed, Retested, "due today" yellow, "done" green and problem colors never change with the theme. They carry meaning.
- Every theme at every brightness passes the existing 4.5:1 contrast test.
- Someone who never opens Appearance sees no color change after updating.

## Not included

Custom color pickers, wallpaper-matched app colors, syncing the choice between devices, showing a developer's theme to visitors, and recoloring the small gate logo inside the app.

## Approaches considered

- **Ready-made themes (chosen by the owner).** Every combination can be checked ahead of time.
- **Any color.** More freedom, but choices could be unreadable or clash with the stage colors.
- **Match the wallpaper.** Android 12 and later only, and BuildGate loses its own look.

Main icon: **Gate (chosen by the owner)** over Keystone and Pipeline. It is already the logo in the app and is clearest when small.

## Theme colors

Ink keeps the current `Palette` values unchanged, including its OLED values. The others:

| Theme | Page | Card | Sunken | Line | Soft text | Text | Button | On button | Band | On band |
|---|---|---|---|---|---|---|---|---|---|---|
| Tide light | #E1F4FB | #FFFFFF | #C7E5F2 | #BCD8E4 | #2F5665 | #011C26 | #025066 | #FFFFFF | #025066 | #FFFFFF |
| Tide dark | #00141D | #01222D | #013646 | #174353 | #A4C0CC | #EBF5FA | #9EE3FF | #011C26 | #04556D | #FFFFFF |
| Moss light | #E7F4E9 | #FFFFFF | #D1E6D5 | #C5D9C8 | #3E5743 | #091D0E | #035725 | #FFFFFF | #035725 | #FFFFFF |
| Moss dark | #06160A | #0F2314 | #1B3822 | #29452F | #ADC1B0 | #EFF6F0 | #B4E6BD | #091D0E | #0F5D2B | #FFFFFF |
| Berry light | #FDEAF2 | #FFFFFF | #F4D6E3 | #E6CAD6 | #664454 | #280E1B | #782051 | #FFFFFF | #782051 | #FFFFFF |
| Berry dark | #1E0A14 | #2E1421 | #472235 | #543041 | #CEB1BE | #FBF0F5 | #FFC4DE | #280E1B | #7C2957 | #FFFFFF |
| Ember light | #FDECE5 | #FFFFFF | #F4D9CD | #E6CDC2 | #66483A | #281107 | #772E02 | #FFFFFF | #772E02 | #FFFFFF |
| Ember dark | #1E0C05 | #2F170C | #472718 | #543426 | #CEB4A9 | #FBF1ED | #FECAB4 | #281107 | #7D3409 | #FFFFFF |
| Graphite light | #F0F0F1 | #FFFFFF | #DFDFE1 | #D2D2D4 | #4F5051 | #18181A | #46484C | #FFFFFF | #46484C | #FFFFFF |
| Graphite dark | #111213 | #1D1E1F | #303032 | #3C3D3F | #BABABC | #F3F3F4 | #D6D7DB | #18181A | #4B4D51 | #FFFFFF |

OLED for these five is the dark row with a black page and the dark page color as the card. Strong outlines use the soft text color.

## How it is built

**Themes**
- A `BuildGateColorTheme` enum sits beside `BuildGateThemeMode`. One function takes theme and brightness and returns the Material color scheme and `BgExtendedColors`, so there is one place to add a theme.
- `BuildGateThemePreferences` holds the choice. It is saved next to the brightness setting on Android, wasmJs and js. An unknown saved value falls back to Ink.
- `BgHero` always draws dark ink on its block. That is right on stage colors but unreadable on the new dark bands, so it must take its content color from the block. This affects the Discover "Test your first app" hero; the profile band already uses `onBrandBand`.

**Android icon**
- Each icon is an `activity-alias` with a launcher entry. Exactly one is enabled.
- The launcher entry cannot stay on the real activity, because disabling that would disable the app. The real activity is renamed, and the default alias keeps the old name `.MainActivity`, so home screen shortcuts people already have should survive the update. Website links and `buildgate://` links stay on the real activity.
- Disabling the entry that opened the app can close it on some phones. The change is therefore saved at once and applied when the person leaves the app, never during a running test session. The picker says: "Your home screen icon changes after you leave the app."
- The new entry is enabled before the old one is disabled. On start, the app checks that the enabled entry matches the saved choice.
- Each icon gets adaptive layers and older-Android PNGs. All share one single-color layer for Android 13+ themed icons.
- Notifications currently use the full launcher icon, which Android flattens to a plain shape. They get a proper single-color gate.

**Website**
- `favicon.svg` becomes Gate, which also updates the Worker's public pages. The loading screen and browser color move from the old indigo to the app's ink.
- In the web app, the chosen icon replaces the browser tab icon while the app runs. Public pages and shared links always show Gate.

**Google Play**
- A 512 px Gate PNG is produced for the store listing. The owner uploads it.

**Words**
- New headings and the icon note are translated into all nine languages. Theme and icon names stay the same in every language.

**Accessibility**
- Swatches and icons are real choices with names and a selected state for screen readers, at least 48 dp, and marked by a ring rather than color alone.

## Checks

- The contrast test runs for all 6 themes at light, dark and OLED (18 combinations) and covers hero text.
- Tests: Ink equals today's colors; stage colors are identical in every theme; saved choices load; unknown values fall back.
- On an emulator: update over the current version and confirm the existing shortcut still opens; switch through all six icons; confirm exactly one launcher entry each time, that website links open the app, and that a running test is not interrupted.
- On the web: theme and tab icon survive a reload.

## Limits to accept

- Some phones take a moment to refresh the icon or drop the old shortcut after a change of icon.
- Android users get this with the next app release. The website can have it on the next deploy.
