package dev.buildgate.app.pages.profile.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.buildgate.app.pages.profile.model.PortfolioAppKind
import dev.buildgate.app.resources.Res
import dev.buildgate.app.resources.profile_badge_live_play
import dev.buildgate.app.resources.profile_badge_live_short
import dev.buildgate.app.resources.profile_badge_showcase_short
import dev.buildgate.app.resources.profile_badge_testing_short
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.LocalBgColors
import org.jetbrains.compose.resources.stringResource

/**
 * Draws a subtle architectural mesh + fine grid overlay matching the portfolio cover & hero banners.
 */
fun Modifier.architecturalGridBackdrop(
    isDark: Boolean,
    gridSpacingDp: Dp = 24.dp
): Modifier = this.drawBehind {
    val baseBg = if (isDark) Color(0xFF0F172A) else Color(0xFF1E1B4B)
    drawRect(color = baseBg)

    // Atmospheric ambient colour washes (blurple left, violet center, pink right)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF5865F2).copy(alpha = 0.50f), Color.Transparent),
            center = Offset(size.width * 0.22f, size.height * 0.35f),
            radius = size.width * 0.65f
        ),
        radius = size.width * 0.65f,
        center = Offset(size.width * 0.22f, size.height * 0.35f)
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFA855F7).copy(alpha = 0.42f), Color.Transparent),
            center = Offset(size.width * 0.62f, size.height * 0.25f),
            radius = size.width * 0.55f
        ),
        radius = size.width * 0.55f,
        center = Offset(size.width * 0.62f, size.height * 0.25f)
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFEC4899).copy(alpha = 0.38f), Color.Transparent),
            center = Offset(size.width * 0.88f, size.height * 0.65f),
            radius = size.width * 0.50f
        ),
        radius = size.width * 0.50f,
        center = Offset(size.width * 0.88f, size.height * 0.65f)
    )

    // Crisp architectural grid lines
    val stepPx = gridSpacingDp.toPx().coerceAtLeast(12f)
    val lineColor = Color.White.copy(alpha = 0.07f)
    var x = 0f
    while (x <= size.width) {
        drawLine(
            color = lineColor,
            start = Offset(x, 0f),
            end = Offset(x, size.height),
            strokeWidth = 1f
        )
        x += stepPx
    }
    var y = 0f
    while (y <= size.height) {
        drawLine(
            color = lineColor,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = 1f
        )
        y += stepPx
    }

    // Soft bottom vignette for clean seam contrast
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.28f)),
            startY = size.height * 0.45f,
            endY = size.height
        )
    )
}

/**
 * Circular translucent glass icon button used on the cover header bar.
 */
@Composable
fun CoverGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.38f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Refined primary gradient CTA button for portfolio actions (no cartoonish 3D ledge).
 */
@Composable
fun PortfolioPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val brush = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFF5865F2),
            Color(0xFF8B5CF6)
        )
    )
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                brush = if (enabled) brush else Brush.horizontalGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.colorScheme.surfaceVariant
                    )
                )
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(17.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Refined secondary outlined button matching [PortfolioPrimaryButton]'s 44.dp geometry.
 */
@Composable
fun PortfolioSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    val bgColors = LocalBgColors.current
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, bgColors.line),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = tint
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(17.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Clean, emoji-free status badge for portfolio apps.
 */
@Composable
fun PortfolioStatusBadge(
    kind: PortfolioAppKind,
    longLabel: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bgColors = LocalBgColors.current
    val (bg, fg, label, leadingIcon) = when (kind) {
        PortfolioAppKind.LIVE -> Quad(
            bgColors.doneContainer.copy(alpha = if (bgColors.isDark) 0.75f else 1f),
            bgColors.done,
            if (longLabel) stringResource(Res.string.profile_badge_live_play)
            else stringResource(Res.string.profile_badge_live_short),
            if (longLabel) BgIcons.Check else null
        )
        PortfolioAppKind.TESTING -> Quad(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (bgColors.isDark) 0.55f else 0.85f),
            MaterialTheme.colorScheme.primary,
            stringResource(Res.string.profile_badge_testing_short),
            null
        )
        PortfolioAppKind.EXTERNAL -> Quad(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            stringResource(Res.string.profile_badge_showcase_short),
            null
        )
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(
            width = 1.dp,
            color = fg.copy(alpha = 0.24f)
        )
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (longLabel) 10.dp else 8.dp,
                vertical = if (longLabel) 4.dp else 3.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (leadingIcon != null) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(fg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = if (bgColors.isDark) Color(0xFF022C22) else Color.White,
                        modifier = Modifier.size(9.dp)
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 1
            )
        }
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
