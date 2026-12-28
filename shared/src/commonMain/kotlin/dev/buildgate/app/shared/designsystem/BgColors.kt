package dev.buildgate.app.shared.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import dev.buildgate.app.shared.theme.Palette

/** Colors Material has no slot for, named by the job they do. */
@Immutable
data class BgExtendedColors(
    val isDark: Boolean,
    /** Lower edge of the one pressable primary button on a screen. */
    val primaryEdge: Color,
    /** Completed days, finished steps, live apps. */
    val done: Color,
    val onDone: Color,
    val doneContainer: Color,
    /** Needs you today, or Karma earned. A fill: put [onToday] on it, never use it for text. */
    val today: Color,
    val onToday: Color,
    val todayContainer: Color,
    val onTodayContainer: Color,
    /** Bugs, penalties, destructive actions. */
    val problem: Color,
    val onProblem: Color,
    val problemContainer: Color,
    val onProblemContainer: Color,
    val line: Color,
    /** Solid pine band that carries identity in every theme. */
    val brandBand: Color,
    val onBrandBand: Color,
    val onBrandBandSoft: Color
)

val LightBgExtendedColors = BgExtendedColors(
    isDark = false,
    primaryEdge = Palette.PineEdge,
    done = Palette.Pine,
    onDone = Palette.White,
    doneContainer = Palette.PinePale,
    today = Palette.Marigold,
    onToday = Palette.Ink,
    todayContainer = Palette.MarigoldPale,
    onTodayContainer = Palette.Ink,
    problem = Palette.Brick,
    onProblem = Palette.White,
    problemContainer = Palette.BrickPale,
    onProblemContainer = Palette.BrickInk,
    line = Palette.Line,
    brandBand = Palette.Pine,
    onBrandBand = Palette.White,
    onBrandBandSoft = Palette.PinePale
)

val DarkBgExtendedColors = BgExtendedColors(
    isDark = true,
    primaryEdge = Palette.PineLightEdge,
    done = Palette.PineLight,
    onDone = Palette.NightInk,
    doneContainer = Palette.PineDeep,
    today = Palette.MarigoldLight,
    onToday = Palette.Ink,
    todayContainer = Palette.MarigoldDeep,
    onTodayContainer = Palette.MarigoldPale,
    problem = Palette.BrickLight,
    onProblem = Palette.NightInk,
    problemContainer = Palette.BrickDeep,
    onProblemContainer = Palette.BrickMist,
    line = Palette.NightLine,
    brandBand = Palette.Pine,
    onBrandBand = Palette.White,
    onBrandBandSoft = Palette.PinePale
)

val OledBgExtendedColors = DarkBgExtendedColors.copy(brandBand = Palette.PineEdge)

val LocalBgColors = staticCompositionLocalOf { LightBgExtendedColors }
