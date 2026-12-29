# Color Themes and App Icon Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Let people pick one of six color themes and one of six app icons, with Gate as the new main icon.

**Architecture:** A theme is a small table of colors turned into the existing `ColorScheme` and `BgExtendedColors`. Icon choice is a saved preference; Android applies it by switching launcher `activity-alias` entries when the app is left, and the web swaps the tab icon.

**Tech Stack:** Kotlin Multiplatform, Compose Material 3, Android (minSdk 24), wasmJs and js.

**Spec:** `docs/superpowers/specs/2026-12-28-themes-and-icon-design.md`

## Global Constraints

- Ink is the default and must equal today's colors exactly. Stage, today, done and problem colors never change with the theme.
- 4.5:1 text contrast in all 18 theme and brightness combinations.
- Theme names: Ink, Tide, Moss, Berry, Ember, Graphite. Icon names: Gate, Sunny, Sky, Paper, Mint, Blackout. Not translated. New headings and the note are translated in all nine `values*` folders.
- Choices are saved on the device only. Controls are at least 48dp and expose name and selected state.
- The version stays 1.1.5 (10): that build was never uploaded to Google Play. Building a release and installing on the owner's phone each need the owner's yes.

## Review Focus

1. Updating with an existing home screen shortcut: the shortcut still opens the app.
2. Choosing several icons quickly: the last one wins, and exactly one launcher entry stays enabled.
3. Leaving BuildGate to run a test: no icon change until the session is over.
4. A saved name the app doesn't know: falls back to Ink or Gate.
5. Opening from a notification or website link while a non-default icon is active: works.

---

### Task 1: Theme colors

**Files:**
- Create: `shared/src/commonMain/kotlin/dev/buildgate/app/shared/theme/ColorTheme.kt`
- Modify: `Theme.kt`, `shared/designsystem/BgColors.kt`, `shared/designsystem/BgStage.kt`
- Test: `shared/src/commonTest/kotlin/dev/buildgate/app/ThemeContrastTest.kt`, new `ColorThemeTest.kt`

**Produces:**
- `enum class BuildGateColorTheme(val label: String) { INK, TIDE, MOSS, BERRY, EMBER, GRAPHITE }`
- `enum class ThemeBrightness { LIGHT, DARK, OLED }`
- `class ThemeColors(val scheme: ColorScheme, val extended: BgExtendedColors)`
- `fun themeColors(theme: BuildGateColorTheme, brightness: ThemeBrightness): ThemeColors`
- `fun contentColorOn(fill: Color): Color`: `Palette.Ink` when its contrast on `fill` is at least 4.5, else white

- [ ] **Step 1: Write the failing tests.** Loop `ThemeContrastTest.check` over all 18 combinations and add the pair "hero on band" (`contentColorOn(x.brandBand)` on `x.brandBand`). In `ColorThemeTest`:

```kotlin
@Test fun inkIsUnchanged() {
    assertEquals(LightColorScheme.toString(), themeColors(INK, LIGHT).scheme.toString())
    assertEquals(DarkBgExtendedColors, themeColors(INK, DARK).extended)
    assertEquals(OledColorScheme.toString(), themeColors(INK, OLED).scheme.toString())
}
@Test fun meaningColorsNeverChange() = everyCombination { theme, b ->
    val ink = themeColors(INK, b).extended
    val x = themeColors(theme, b).extended
    assertEquals(listOf(ink.done, ink.today, ink.problem), listOf(x.done, x.today, x.problem))
}
@Test fun heroTextFollowsTheBlock() {
    assertEquals(Palette.Ink, contentColorOn(Palette.Confirmed))
    assertEquals(Palette.White, contentColorOn(Color(0xFF025066)))
}
@Test fun oledPageIsBlack() = BuildGateColorTheme.entries.forEach {
    assertEquals(Palette.Black, themeColors(it, OLED).scheme.background)
}
```

- [ ] **Step 2:** Run `./gradlew :shared:testAndroidHostTest`. Expected: FAIL, unresolved `themeColors`.
- [ ] **Step 3:** Implement with the spec's color table. Each theme copies the Ink scheme for its brightness and replaces: page to `background`, `surfaceDim`; card to `surface`, `surfaceTint`, `surfaceContainer*`; sunken to `surfaceVariant`, `primaryContainer`, `surfaceContainerHighest`; line to `outlineVariant`, `extended.line`; soft text to `onSurfaceVariant`, `outline`, `secondary`; text to `onBackground`, `onSurface`, `onPrimaryContainer`; button to `primary`, `onPrimary`; band to `brandBand`, with on-band for `onBrandBand` and `onBrandBandSoft`. Inverse roles use the opposite brightness.
- [ ] **Step 4:** `BgHero` uses `contentColorOn(color)`. When that is white, its inner scheme has white text and outline, a white primary with ink `onPrimary`, and `DarkBgExtendedColors`. When it is ink, nothing changes.
- [ ] **Step 5:** Run the tests. Expected: PASS. Commit `feat(theme): six color themes`.

### Task 2: Save and pick a theme

**Files:** Modify `ThemeStorage.kt` and its android, js and wasmJs versions, `Theme.kt`, `AppShell.kt:90-93`, `AccountPage.kt` `AppearanceSection`, nine `strings.xml`. Create `pages/account/ThemePicker.kt`. Test `ColorThemeTest.kt`.

**Consumes:** Task 1.

**Produces:**
- `internal expect fun loadPersistedColorThemeName(): String?`, `savePersistedColorThemeName(name: String)`; keys `color_theme` on Android, `buildgate_color_theme` on web
- `BuildGateColorTheme.fromName(raw: String?): BuildGateColorTheme`
- `BuildGateThemePreferences.colorTheme: StateFlow<BuildGateColorTheme>`, `setColorTheme(theme)`; `reloadFromStorage()` reloads both
- `BuildGateTheme(themeMode, colorTheme, content)`
- `@Composable fun ThemePicker(selected: BuildGateColorTheme, brightness: ThemeBrightness, onSelect: (BuildGateColorTheme) -> Unit)`

- [ ] **Step 1: Write the failing test**

```kotlin
@Test fun unknownNameFallsBackToInk() {
    assertEquals(INK, BuildGateColorTheme.fromName("NEON"))
    assertEquals(INK, BuildGateColorTheme.fromName(null))
    assertEquals(BERRY, BuildGateColorTheme.fromName("BERRY"))
}
```

- [ ] **Step 2:** Run the tests. Expected: FAIL, unresolved `fromName`.
- [ ] **Step 3:** Implement storage, preferences and the picker: three per row, swatch of band, sunken and button colors, name below, ring when selected, `Modifier.selectable(role = Role.RadioButton)` inside `selectableGroup()`. Order: Color theme, Brightness, App icon (Task 4), Language. New strings: `account_color_theme_title`, `account_brightness_title`.
- [ ] **Step 4:** Run tests and build Android debug and web. Expected: all pass. Commit `feat(theme): theme picker in Account`.

### Task 3: Gate icon and the Android icon set

**Files:** Under `androidApp/src/main/res`: replace `ic_launcher_*`; add `ic_launcher_{sunny,sky,paper,mint,blackout}` adaptive icons, one shared `drawable/ic_gate_mono.xml` and `drawable/ic_notification.xml`, and mipmap PNGs. Create `tools/icons/make_icons.mjs` and `docs/play-store/icon-512.png`. Modify `BuildGateFirebaseMessagingService.kt:99` and any other `setSmallIcon` using the launcher icon.

**Produces:** `@mipmap/ic_launcher` (Gate) and `@mipmap/ic_launcher_<name>`, each with a round version.

Colors (tile, arch, threshold): Gate `#17142B #FFFFFF #FFC928`; Sunny `#FFC928 #17142B #FFFFFF`; Sky `#74B2FF #17142B #FFFFFF`; Paper `#FFFFFF #17142B #FF8068`; Mint `#35D39A #17142B #FFFFFF`; Blackout `#000000 #8A8A92 #8A8A92`.

- [ ] **Step 1:** Write the script. It renders PNGs at 48, 72, 96, 144 and 192 px plus the 512 px store image (full square, no transparency) from the same shape as `BuildGateLogo.kt`, using installed Chrome. In adaptive layers the whole gate stays inside the 66dp safe circle of the 108dp canvas.
- [ ] **Step 2:** Run it, wire the drawables, add `<monochrome>` to every adaptive icon. The notification icon is white on transparent, 24dp.
- [ ] **Step 3:** Run `./gradlew :androidApp:assembleDebug`. Expected: success. Check circle and rounded-square masks and a themed icon on the emulator. Commit `feat(android): Gate icon and choices`.

### Task 4: Choose the app icon

**Files:**
- Create: `shared/src/commonMain/kotlin/dev/buildgate/app/shared/appicon/AppIcon.kt` with platform storage files beside the theme ones, `pages/account/AppIconPicker.kt`, `androidApp/src/main/kotlin/dev/buildgate/app/appicon/LauncherIconSwitcher.kt`
- Rename: `MainActivity.kt` to `BuildGateActivity.kt`, updating `QaOverlayService.kt` and `BuildGateFirebaseMessagingService.kt`
- Modify: `AndroidManifest.xml`, `BuildGateLogo.kt`, `AccountPage.kt`, `strings.xml` files
- Test: `shared/src/commonTest/kotlin/dev/buildgate/app/AppIconTest.kt`

**Produces:**
- `enum class AppIcon(val label: String, val tile: Color, val arch: Color, val threshold: Color)`, with `fromName(raw: String?)`
- `AppIconPreferences.icon: StateFlow<AppIcon>`, `setIcon(icon)`, `reloadFromStorage()`; keys `app_icon` and `buildgate_app_icon`
- `fun canSwitchLauncherIcon(phase: QaSessionPhase): Boolean`: true only for `IDLE` and `VERIFIED`
- `expect fun applyWebAppIcon(icon: AppIcon)`: swaps `link[rel=icon]` for an SVG data address; does nothing on Android
- `LauncherIconSwitcher(context).apply(icon: AppIcon)`

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun unknownIconIsGate() = assertEquals(AppIcon.GATE, AppIcon.fromName("OLD"))
@Test fun neverSwitchesDuringATest() {
    val allowed = QaSessionPhase.entries.filter(::canSwitchLauncherIcon)
    assertEquals(listOf(QaSessionPhase.IDLE, QaSessionPhase.VERIFIED), allowed)
}
```

- [ ] **Step 2:** Run the tests. Expected: FAIL, unresolved `AppIcon`.
- [ ] **Step 3:** Rename the activity. In the manifest, `.BuildGateActivity` keeps the web and `buildgate://` filters and loses MAIN/LAUNCHER. Six exported aliases target it, each with MAIN/LAUNCHER: `.MainActivity` (Gate, enabled) and `.IconSunny`, `.IconSky`, `.IconPaper`, `.IconMint`, `.IconBlackout` (disabled).
- [ ] **Step 4:** `apply` enables the chosen alias, then disables the rest, always with `DONT_KILL_APP`, and does nothing when already correct. Alias class names use the code namespace `dev.buildgate.app`, not the application id. Call it from `onStop` when not changing configuration and `canSwitchLauncherIcon` allows. This also repairs a mismatch.
- [ ] **Step 5:** Add the picker below Brightness, drawing icons through `BuildGateLogo` with new `tile`, `arch`, `threshold` parameters that default to today's. Android only, show `account_app_icon_note`: "Your home screen icon changes after you leave the app." Title string: `account_app_icon_title`. On web, apply at startup and on change.
- [ ] **Step 6:** Run tests, Android debug and web builds. Expected: all pass. Commit `feat: choose your app icon`.

### Task 5: Check on a device and hand over

- [ ] **Step 1:** On a throwaway emulator: install the current version, pin a shortcut, update to the new build. Expected: the shortcut opens the app.
- [ ] **Step 2:** Pick each icon and leave the app. Expected: `adb shell cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.LAUNCHER com.buildgatehub.app` lists exactly one entry each time. Tap through several quickly; the last one wins.
- [ ] **Step 3:** With Sunny active: open a `buildgate://` link, a notification, and return from the overlay. Pick an icon, start a test and leave. Expected: everything opens, the timer keeps running, the icon changes only after the session.
- [ ] **Step 4:** Screenshot Discover, Profile and Account in all six themes, light and dark. Expected: readable banner, no leftover Ink-only areas. On the web, reload: theme and tab icon stay.
- [ ] **Step 5:** Show the owner the results and `docs/play-store/icon-512.png`. Ask before deploying the web app or building a release.
