package dev.buildgate.app.shared.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import dev.buildgate.app.shared.theme.Palette

/** Colors Material has no slot for, named by the job they do. */
@Immutable
data class BgExtendedColors(
    val isDark: Boolean,
    /** Completed days, finished steps, live apps. A fill: put [onDone] on it, use [doneText] for words. */
    val done: Color,
    val doneText: Color,
    val onDone: Color,
    val doneContainer: Color,
    /** Needs you today, or Karma earned. A fill: put [onToday] on it, never use it for text. */
    val today: Color,
    val onToday: Color,
    val todayContainer: Color,
    val onTodayContainer: Color,
    /** Bugs, penalties, destructive actions. A fill: put [onProblem] on it. */
    val problem: Color,
    val onProblem: Color,
    val problemContainer: Color,
    val onProblemContainer: Color,
    val line: Color,
    /** Large block of color behind a developer's identity, the same in every theme. */
    val brandBand: Color,
    val onBrandBand: Color,
    val onBrandBandSoft: Color
)

val LightBgExtendedColors = BgExtendedColors(
    isDark = false,
    done = Palette.Retested,
    doneText = Palette.RetestedText,
    onDone = Palette.Ink,
    doneContainer = Palette.RetestedPale,
    today = Palette.Confirmed,
    onToday = Palette.Ink,
    todayContainer = Palette.ConfirmedPale,
    onTodayContainer = Palette.Ink,
    problem = Palette.Found,
    onProblem = Palette.Ink,
    problemContainer = Palette.FoundPale,
    onProblemContainer = Palette.FoundInk,
    line = Palette.Line,
    brandBand = Palette.Fixed,
    onBrandBand = Palette.Ink,
    onBrandBandSoft = Palette.Ink
)

val DarkBgExtendedColors = LightBgExtendedColors.copy(
    isDark = true,
    doneText = Palette.Retested,
    doneContainer = Palette.RetestedDeep,
    todayContainer = Palette.ConfirmedDeep,
    onTodayContainer = Palette.ConfirmedPale,
    problemContainer = Palette.FoundDeep,
    onProblemContainer = Palette.FoundPale,
    line = Palette.NightLine
)

val OledBgExtendedColors = DarkBgExtendedColors

val LocalBgColors = staticCompositionLocalOf { LightBgExtendedColors }
