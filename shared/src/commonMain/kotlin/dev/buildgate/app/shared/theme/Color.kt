package dev.buildgate.app.shared.theme

import androidx.compose.ui.graphics.Color

/**
 * BuildGate palette. Each color has one job:
 *  - Pine: brand, primary action, completed days
 *  - Marigold: something needs you today, or Karma was earned. Fill only, always with ink on top.
 *  - Brick: bugs, penalties and destructive actions
 */
internal object Palette {
    val Pine = Color(0xFF12443A)
    val PineEdge = Color(0xFF082B24)
    val PinePale = Color(0xFFD3E4DC)
    val PineLight = Color(0xFF8CCBB4)
    val PineLightEdge = Color(0xFF5B9882)
    val PineDeep = Color(0xFF1E3D34)

    val Marigold = Color(0xFFF2A900)
    val MarigoldPale = Color(0xFFFBE7B5)
    val MarigoldLight = Color(0xFFF5B83D)
    val MarigoldDeep = Color(0xFF46360F)

    val Brick = Color(0xFFB93A2B)
    val BrickPale = Color(0xFFF7DDD8)
    val BrickInk = Color(0xFF5E1810)
    val BrickLight = Color(0xFFF08A7B)
    val BrickDeep = Color(0xFF4A211B)
    val BrickMist = Color(0xFFFAD3CC)

    val White = Color(0xFFFFFFFF)
    val Page = Color(0xFFEDF1EE)
    val Sunken = Color(0xFFE2E9E5)
    val Ink = Color(0xFF14211D)
    val InkSoft = Color(0xFF52635C)
    val Line = Color(0xFFCBD5CF)
    val LineStrong = Color(0xFF7C8C85)

    val NightPage = Color(0xFF101A17)
    val NightSurface = Color(0xFF18241F)
    val NightSunken = Color(0xFF22312B)
    val NightText = Color(0xFFE9F0EC)
    val NightTextSoft = Color(0xFFA3B5AD)
    val NightLine = Color(0xFF30413A)
    val NightLineStrong = Color(0xFF71847B)
    val NightInk = Color(0xFF0B211B)

    val Black = Color(0xFF000000)
    val OledSurface = Color(0xFF0B110F)
    val OledSunken = Color(0xFF17211D)
}
