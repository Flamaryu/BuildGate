package dev.buildgate.app.shared.theme

import androidx.compose.ui.graphics.Color

/**
 * BuildGate palette. Screens stay neutral; color marks where a bug is in the pipeline.
 * All four stage colors take [Ink] on top, in light and dark, at 7:1 or better.
 */
internal object Palette {
    val Found = Color(0xFFFF8068)
    val Confirmed = Color(0xFFFFC928)
    val Fixed = Color(0xFF74B2FF)
    val Retested = Color(0xFF35D39A)

    val FoundPale = Color(0xFFFFE2DB)
    val FoundInk = Color(0xFF7A1B0A)
    val FoundText = Color(0xFFB3301A)
    val FoundDeep = Color(0xFF4F2019)
    val ConfirmedPale = Color(0xFFFFEFC2)
    val ConfirmedDeep = Color(0xFF453610)
    val RetestedPale = Color(0xFFD3F6E7)
    val RetestedText = Color(0xFF07694A)
    val RetestedDeep = Color(0xFF123F31)

    val White = Color(0xFFFFFFFF)
    val Black = Color(0xFF000000)
    val Ink = Color(0xFF17142B)
    val InkSoft = Color(0xFF565269)
    val Page = Color(0xFFF4F4F8)
    val Sunken = Color(0xFFE6E5EE)
    val Line = Color(0xFFDAD9E3)
    val LineStrong = Color(0xFF807C93)

    val NightPage = Color(0xFF121020)
    val NightSurface = Color(0xFF1E1B30)
    val NightSunken = Color(0xFF2B2841)
    val NightText = Color(0xFFF5F4FA)
    val NightTextSoft = Color(0xFFB9B5CC)
    val NightLine = Color(0xFF37334D)
    val NightLineStrong = Color(0xFF8580A0)

    val OledSurface = Color(0xFF110F1C)
    val OledSunken = Color(0xFF201D30)
}
