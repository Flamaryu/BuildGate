package dev.buildgate.app.shared.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import dev.buildgate.app.resources.Res
import dev.buildgate.app.resources.barlow_bold
import dev.buildgate.app.resources.barlow_medium
import dev.buildgate.app.resources.barlow_regular
import dev.buildgate.app.resources.barlow_semi_condensed_semibold
import dev.buildgate.app.resources.barlow_semibold
import org.jetbrains.compose.resources.Font

/** Barlow, drawn from highway signs and plates. Scripts it lacks fall back to the platform font. */
@Composable
private fun barlow(): FontFamily = FontFamily(
    Font(Res.font.barlow_regular, FontWeight.Normal),
    Font(Res.font.barlow_medium, FontWeight.Medium),
    Font(Res.font.barlow_semibold, FontWeight.SemiBold),
    Font(Res.font.barlow_bold, FontWeight.Bold)
)

@Composable
private fun barlowSemiCondensed(): FontFamily = FontFamily(
    Font(Res.font.barlow_semi_condensed_semibold, FontWeight.SemiBold)
)

private fun style(
    family: FontFamily,
    weight: FontWeight,
    size: TextUnit,
    line: TextUnit,
    tracking: TextUnit = 0.sp
) = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = size,
    lineHeight = line,
    letterSpacing = tracking
)

/** Barlow runs narrow and small for its size, so body text sits one step above Material's defaults. */
@Composable
internal fun buildGateTypography(): Typography {
    val text = barlow()
    val numbers = barlowSemiCondensed()
    return Typography(
        displayLarge = style(numbers, FontWeight.SemiBold, 56.sp, 58.sp),
        displayMedium = style(numbers, FontWeight.SemiBold, 44.sp, 46.sp),
        displaySmall = style(numbers, FontWeight.SemiBold, 34.sp, 38.sp),
        headlineLarge = style(text, FontWeight.Bold, 32.sp, 37.sp, (-0.3).sp),
        headlineMedium = style(text, FontWeight.Bold, 27.sp, 32.sp, (-0.2).sp),
        headlineSmall = style(text, FontWeight.Bold, 23.sp, 28.sp),
        titleLarge = style(text, FontWeight.SemiBold, 21.sp, 26.sp),
        titleMedium = style(text, FontWeight.SemiBold, 18.sp, 23.sp),
        titleSmall = style(text, FontWeight.SemiBold, 16.sp, 21.sp),
        bodyLarge = style(text, FontWeight.Normal, 17.sp, 25.sp),
        bodyMedium = style(text, FontWeight.Normal, 15.5.sp, 22.sp),
        bodySmall = style(text, FontWeight.Normal, 14.sp, 19.sp),
        labelLarge = style(text, FontWeight.SemiBold, 16.sp, 20.sp),
        labelMedium = style(text, FontWeight.Medium, 14.sp, 18.sp),
        labelSmall = style(text, FontWeight.Medium, 12.5.sp, 16.sp)
    )
}
