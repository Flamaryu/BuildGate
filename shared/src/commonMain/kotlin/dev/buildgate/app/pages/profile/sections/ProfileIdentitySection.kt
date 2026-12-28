package dev.buildgate.app.pages.profile.sections

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.buildgate.app.pages.profile.components.ProfileIcons
import dev.buildgate.app.pages.profile.model.ProfileActions
import dev.buildgate.app.pages.profile.model.ProfileUiState
import dev.buildgate.app.resources.Res
import dev.buildgate.app.resources.profile_app_shipped_meta_one
import dev.buildgate.app.resources.profile_apps_portfolio_meta
import dev.buildgate.app.resources.profile_apps_shipped_meta
import dev.buildgate.app.resources.profile_badge_verified_publisher
import dev.buildgate.app.resources.profile_empty_bio_owner
import dev.buildgate.app.resources.profile_joined_label
import dev.buildgate.app.shared.designsystem.LocalBgColors
import org.jetbrains.compose.resources.stringResource

/**
 * Identity block: display name (the developer's handle), @handle subtitle,
 * bio, and clean monochrome metadata row (join date + shipped apps count).
 */
object ProfileIdentitySection : ProfileSection {
    override val key: String = "identity"

    @Composable
    override fun Content(state: ProfileUiState, actions: ProfileActions) {
        val bgColors = LocalBgColors.current
        val profile = state.profile
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        val shippedTotal = maxOf(profile.appsGraduatedCount, state.liveApps.size) + state.externalApps.size

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = profile.username,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "@${profile.username}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = muted
                    )

                    if (state.isVerifiedPublisher) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = bgColors.verifiedContainer.copy(alpha = if (bgColors.isDark) 0.55f else 0.9f),
                            border = BorderStroke(1.dp, bgColors.verified.copy(alpha = 0.25f))
                        ) {
                            Text(
                                text = stringResource(Res.string.profile_badge_verified_publisher),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = bgColors.verified,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            if (profile.bio.isNotBlank()) {
                Text(
                    text = profile.bio,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f)
                )
            } else if (state.isOwner) {
                Text(
                    text = stringResource(Res.string.profile_empty_bio_owner),
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = actions.onEditProfile)
                        .padding(vertical = 2.dp)
                )
            }

            // Metadata line: Joined Month Year · N apps shipped
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = ProfileIcons.Calendar,
                        contentDescription = null,
                        tint = muted,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(Res.string.profile_joined_label, profile.memberSinceMonthYear),
                        style = MaterialTheme.typography.bodySmall,
                        color = muted
                    )
                }

                if (shippedTotal > 0 || state.allApps.isNotEmpty()) {
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.bodySmall,
                        color = muted
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = ProfileIcons.Layers,
                            contentDescription = null,
                            tint = muted,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = when {
                                shippedTotal == 1 -> stringResource(Res.string.profile_app_shipped_meta_one)
                                shippedTotal > 1 -> stringResource(Res.string.profile_apps_shipped_meta, shippedTotal)
                                else -> stringResource(Res.string.profile_apps_portfolio_meta, state.allApps.size)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = muted
                        )
                    }
                }
            }
        }
    }
}
