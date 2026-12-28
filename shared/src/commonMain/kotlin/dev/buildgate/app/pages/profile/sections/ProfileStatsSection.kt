package dev.buildgate.app.pages.profile.sections

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.buildgate.app.pages.profile.components.ProfileIcons
import dev.buildgate.app.pages.profile.model.ProfileActions
import dev.buildgate.app.pages.profile.model.ProfileUiState
import dev.buildgate.app.resources.Res
import dev.buildgate.app.resources.profile_stat_shipped_short
import dev.buildgate.app.resources.profile_stat_tested_short
import dev.buildgate.app.resources.profile_stat_triaged_short
import dev.buildgate.app.resources.profile_stat_trust_short
import dev.buildgate.app.shared.designsystem.LocalBgColors
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * Single unified 4-column reputation strip separated by crisp 1.dp dividers.
 */
object ProfileStatsSection : ProfileSection {
    override val key: String = "stats"

    @Composable
    override fun Content(state: ProfileUiState, actions: ProfileActions) {
        val bgColors = LocalBgColors.current
        val p = state.profile
        val shippedTotal = maxOf(p.appsGraduatedCount, state.liveApps.size) + state.externalApps.size
        val formattedTrust = ((p.trustedScore * 10.0).roundToInt() / 10.0).toString()

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, bgColors.cardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatCell(
                    value = shippedTotal.toString(),
                    label = stringResource(Res.string.profile_stat_shipped_short),
                    modifier = Modifier.weight(1f)
                )
                StatDivider(color = bgColors.cardBorder)
                StatCell(
                    value = p.bugsTriagedCount.toString(),
                    label = stringResource(Res.string.profile_stat_triaged_short),
                    modifier = Modifier.weight(1f)
                )
                StatDivider(color = bgColors.cardBorder)
                StatCell(
                    value = p.testersHelpedCount.toString(),
                    label = stringResource(Res.string.profile_stat_tested_short),
                    modifier = Modifier.weight(1f)
                )
                StatDivider(color = bgColors.cardBorder)
                StatCell(
                    value = formattedTrust,
                    label = stringResource(Res.string.profile_stat_trust_short),
                    trailingStarColor = bgColors.karma,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun StatDivider(color: Color) {
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .padding(vertical = 4.dp)
            .width(1.dp)
            .background(color)
    )
}

@Composable
private fun StatCell(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    trailingStarColor: Color? = null
) {
    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            if (trailingStarColor != null) {
                Icon(
                    imageVector = ProfileIcons.Star,
                    contentDescription = null,
                    tint = trailingStarColor,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
