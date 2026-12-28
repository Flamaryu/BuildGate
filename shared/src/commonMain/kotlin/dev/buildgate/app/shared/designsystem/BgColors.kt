package dev.buildgate.app.shared.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class BgExtendedColors(
    val isDark: Boolean,
    val primaryLedge: Color,
    val karma: Color,
    val onKarma: Color,
    val karmaContainer: Color,
    val karmaLedge: Color,
    val trust: Color,
    val trustContainer: Color,
    val verified: Color,
    val onVerified: Color,
    val verifiedContainer: Color,
    val verifiedLedge: Color,
    val coral: Color,
    val onCoral: Color,
    val coralContainer: Color,
    val coralLedge: Color,
    val sky: Color,
    val skyContainer: Color,
    val cardBorder: Color,
    val neutralLedge: Color
)

val LightBgExtendedColors = BgExtendedColors(
    isDark = false,
    primaryLedge = Color(0xFF4338CA),
    karma = Color(0xFFF59E0B),
    onKarma = Color(0xFF451A03),
    karmaContainer = Color(0xFFFEF3C7),
    karmaLedge = Color(0xFFD97706),
    trust = Color(0xFF9333EA),
    trustContainer = Color(0xFFF3E8FF),
    verified = Color(0xFF10B981),
    onVerified = Color(0xFFFFFFFF),
    verifiedContainer = Color(0xFFD1FAE5),
    verifiedLedge = Color(0xFF059669),
    coral = Color(0xFFF43F5E),
    onCoral = Color(0xFFFFFFFF),
    coralContainer = Color(0xFFFFE4E6),
    coralLedge = Color(0xFFE11D48),
    sky = Color(0xFF0EA5E9),
    skyContainer = Color(0xFFE0F2FE),
    cardBorder = Color(0xFFE2E8F0),
    neutralLedge = Color(0xFFCBD5E1)
)

val DarkBgExtendedColors = BgExtendedColors(
    isDark = true,
    primaryLedge = Color(0xFF3730A3),
    karma = Color(0xFFFBBF24),
    onKarma = Color(0xFF451A03),
    karmaContainer = Color(0xFF3B2806),
    karmaLedge = Color(0xFFB45309),
    trust = Color(0xFFC084FC),
    trustContainer = Color(0xFF2E1065),
    verified = Color(0xFF34D399),
    onVerified = Color(0xFF022C22),
    verifiedContainer = Color(0xFF064E3B),
    verifiedLedge = Color(0xFF059669),
    coral = Color(0xFFFB7185),
    onCoral = Color(0xFF4C0519),
    coralContainer = Color(0xFF4C0519),
    coralLedge = Color(0xFFBE123C),
    sky = Color(0xFF38BDF8),
    skyContainer = Color(0xFF0C4A6E),
    cardBorder = Color(0xFF334155),
    neutralLedge = Color(0xFF0F172A)
)

val LocalBgColors = staticCompositionLocalOf { LightBgExtendedColors }
