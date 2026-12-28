package dev.buildgate.app.pages.profile.playstats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.buildgate.app.pages.profile.components.ProfileIcons
import dev.buildgate.app.resources.Res
import dev.buildgate.app.resources.profile_play_downloads_fmt
import dev.buildgate.app.resources.profile_play_reviews_fmt
import dev.buildgate.app.shared.designsystem.LocalBgColors
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * Modular Google Play Store metrics row (rating, review count, and download tier).
 *
 * Coded and ready for portfolio cards & app detail sheets, but intentionally
 * unwired for MVP 1 ([NoOpPlayStoreStatsProvider] returns `null`, so this composable
 * emits nothing until a real [PlayStoreStatsProvider] is supplied).
 */
@Composable
fun PlayStoreStatsRow(
    stats: PlayStoreStats?,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    if (stats == null || !stats.hasAnyData) return

    val bgColors = LocalBgColors.current
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val textStyle = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        stats.rating?.let { rawRating ->
            val formattedRating = ((rawRating * 10.0).roundToInt() / 10.0).toString()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = formattedRating,
                    style = textStyle,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    imageVector = ProfileIcons.Star,
                    contentDescription = null,
                    tint = bgColors.karma,
                    modifier = Modifier.size(if (compact) 12.dp else 14.dp)
                )
            }
            if (!compact && stats.ratingsCount != null && stats.ratingsCount > 0) {
                Text(
                    text = stringResource(Res.string.profile_play_reviews_fmt, formatCompactCount(stats.ratingsCount)),
                    style = textStyle,
                    color = mutedColor
                )
            }
        }

        val installs = stats.installsLabel?.takeIf { it.isNotBlank() }
        if (installs != null) {
            if (stats.rating != null) {
                Text(
                    text = "·",
                    style = textStyle,
                    color = mutedColor
                )
            }
            if (compact) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = ProfileIcons.Download,
                        contentDescription = null,
                        tint = mutedColor,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = installs,
                        style = textStyle,
                        color = mutedColor
                    )
                }
            } else {
                Text(
                    text = stringResource(Res.string.profile_play_downloads_fmt, installs),
                    style = textStyle,
                    color = mutedColor
                )
            }
        }
    }
}
