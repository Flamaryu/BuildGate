package dev.buildgate.app

import androidx.compose.ui.graphics.Color
import dev.buildgate.app.shared.designsystem.DarkBgExtendedColors
import dev.buildgate.app.shared.designsystem.LightBgExtendedColors
import dev.buildgate.app.shared.theme.BuildGateColorTheme
import dev.buildgate.app.shared.theme.DarkColorScheme
import dev.buildgate.app.shared.theme.LightColorScheme
import dev.buildgate.app.shared.theme.OledColorScheme
import dev.buildgate.app.shared.theme.Palette
import dev.buildgate.app.shared.theme.ThemeBrightness
import dev.buildgate.app.shared.theme.contentColorOn
import dev.buildgate.app.shared.theme.themeColors
import kotlin.test.Test
import kotlin.test.assertEquals

class ColorThemeTest {
    @Test
    fun inkKeepsTheOriginalColors() {
        val light = themeColors(BuildGateColorTheme.INK, ThemeBrightness.LIGHT)
        val dark = themeColors(BuildGateColorTheme.INK, ThemeBrightness.DARK)
        assertEquals(LightColorScheme.toString(), light.scheme.toString())
        assertEquals(LightBgExtendedColors, light.extended)
        assertEquals(DarkColorScheme.toString(), dark.scheme.toString())
        assertEquals(DarkBgExtendedColors, dark.extended)
        assertEquals(OledColorScheme.toString(), themeColors(BuildGateColorTheme.INK, ThemeBrightness.OLED).scheme.toString())
    }

    @Test
    fun colorsWithAMeaningNeverChange() {
        for (theme in BuildGateColorTheme.entries) for (brightness in ThemeBrightness.entries) {
            val ink = themeColors(BuildGateColorTheme.INK, brightness).extended
            val themed = themeColors(theme, brightness).extended
            assertEquals(
                ink.copy(line = themed.line, brandBand = themed.brandBand, onBrandBand = themed.onBrandBand, onBrandBandSoft = themed.onBrandBandSoft),
                themed,
                "$theme $brightness"
            )
        }
    }

    @Test
    fun bannerTextFollowsTheBannerColor() {
        assertEquals(Palette.Ink, contentColorOn(Palette.Confirmed))
        assertEquals(Palette.White, contentColorOn(Color(0xFF025066)))
    }

    @Test
    fun oledPageIsBlackInEveryTheme() = BuildGateColorTheme.entries.forEach {
        assertEquals(Palette.Black, themeColors(it, ThemeBrightness.OLED).scheme.background, it.name)
    }

    @Test
    fun unknownThemeNameFallsBackToInk() {
        assertEquals(BuildGateColorTheme.INK, BuildGateColorTheme.fromName("NEON"))
        assertEquals(BuildGateColorTheme.INK, BuildGateColorTheme.fromName(null))
        assertEquals(BuildGateColorTheme.BERRY, BuildGateColorTheme.fromName("BERRY"))
    }
}
