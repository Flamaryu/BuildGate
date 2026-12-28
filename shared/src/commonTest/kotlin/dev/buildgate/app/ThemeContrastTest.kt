package dev.buildgate.app

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import dev.buildgate.app.shared.designsystem.BgExtendedColors
import dev.buildgate.app.shared.designsystem.BgStage
import dev.buildgate.app.shared.designsystem.DarkBgExtendedColors
import dev.buildgate.app.shared.designsystem.LightBgExtendedColors
import dev.buildgate.app.shared.designsystem.OledBgExtendedColors
import dev.buildgate.app.shared.theme.DarkColorScheme
import dev.buildgate.app.shared.theme.LightColorScheme
import dev.buildgate.app.shared.theme.OledColorScheme
import dev.buildgate.app.shared.theme.Palette
import kotlin.test.Test
import kotlin.test.assertTrue

class ThemeContrastTest {
    private fun ratio(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    private fun check(theme: String, c: ColorScheme, x: BgExtendedColors) {
        val pairs = mapOf(
            "text on page" to (c.onBackground to c.background),
            "text on surface" to (c.onSurface to c.surface),
            "soft text on page" to (c.onSurfaceVariant to c.background),
            "soft text on surface" to (c.onSurfaceVariant to c.surface),
            "soft text on sunken" to (c.onSurfaceVariant to c.surfaceVariant),
            "primary on page" to (c.primary to c.background),
            "primary on surface" to (c.primary to c.surface),
            "primary button" to (c.onPrimary to c.primary),
            "primary container" to (c.onPrimaryContainer to c.primaryContainer),
            "secondary container" to (c.onSecondaryContainer to c.secondaryContainer),
            "error on surface" to (c.error to c.surface),
            "error on page" to (c.error to c.background),
            "error button" to (c.onError to c.error),
            "error container" to (c.onErrorContainer to c.errorContainer),
            "done cell" to (x.onDone to x.done),
            "done words on container" to (x.doneText to x.doneContainer),
            "done words on surface" to (x.doneText to c.surface),
            "problem fill" to (x.onProblem to x.problem),
            "today cell" to (x.onToday to x.today),
            "today container" to (x.onTodayContainer to x.todayContainer),
            "problem container" to (x.onProblemContainer to x.problemContainer),
            "brand band" to (x.onBrandBand to x.brandBand),
            "brand band soft" to (x.onBrandBandSoft to x.brandBand)
        )
        val stages = BgStage.entries.associate { "stage ${it.name}" to (Palette.Ink to it.color) }
        val failures = (pairs + stages).mapNotNull { (name, p) ->
            ratio(p.first, p.second).takeIf { it < 4.5f }?.let { "$theme $name: $it" }
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    @Test fun light() = check("light", LightColorScheme, LightBgExtendedColors)
    @Test fun dark() = check("dark", DarkColorScheme, DarkBgExtendedColors)
    @Test fun oled() = check("oled", OledColorScheme, OledBgExtendedColors)
}
