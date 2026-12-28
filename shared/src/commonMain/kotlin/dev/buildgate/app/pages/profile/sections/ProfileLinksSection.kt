package dev.buildgate.app.pages.profile.sections

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.buildgate.app.pages.profile.components.ProfileIcons
import dev.buildgate.app.pages.profile.model.ProfileActions
import dev.buildgate.app.pages.profile.model.ProfileUiState
import dev.buildgate.app.resources.Res
import dev.buildgate.app.resources.profile_btn_add_links_prompt
import dev.buildgate.app.resources.profile_link_play
import dev.buildgate.app.resources.profile_link_website
import dev.buildgate.app.shared.designsystem.LocalBgColors
import org.jetbrains.compose.resources.stringResource

/**
 * Monochrome outlined social & store icon button bar (Google Play, GitHub, X, Bluesky, Mastodon, Website).
 */
object ProfileLinksSection : ProfileSection {
    override val key: String = "links"

    override fun isVisible(state: ProfileUiState): Boolean =
        hasLinks(state) || state.isOwner

    private fun hasLinks(state: ProfileUiState): Boolean {
        val p = state.profile
        return !p.playDeveloperUrl.isNullOrBlank() ||
            !p.githubUrl.isNullOrBlank() ||
            !p.xUrl.isNullOrBlank() ||
            !p.blueskyUrl.isNullOrBlank() ||
            !p.mastodonUrl.isNullOrBlank() ||
            !p.websiteUrl.isNullOrBlank()
    }

    @Composable
    override fun Content(state: ProfileUiState, actions: ProfileActions) {
        val bgColors = LocalBgColors.current
        val p = state.profile

        val items = buildList<Triple<ImageVector, String, String>> {
            p.playDeveloperUrl?.takeIf { it.isNotBlank() }?.let {
                add(Triple(ProfileIcons.GooglePlay, stringResource(Res.string.profile_link_play), it))
            }
            p.githubUrl?.takeIf { it.isNotBlank() }?.let {
                add(Triple(ProfileIcons.GitHub, "GitHub", it))
            }
            p.xUrl?.takeIf { it.isNotBlank() }?.let {
                add(Triple(ProfileIcons.X, "X", it))
            }
            p.blueskyUrl?.takeIf { it.isNotBlank() }?.let {
                add(Triple(ProfileIcons.Bluesky, "Bluesky", it))
            }
            p.mastodonUrl?.takeIf { it.isNotBlank() }?.let {
                add(Triple(ProfileIcons.Mastodon, "Mastodon", it))
            }
            p.websiteUrl?.takeIf { it.isNotBlank() }?.let {
                add(Triple(ProfileIcons.Globe, stringResource(Res.string.profile_link_website), it))
            }
        }

        if (items.isEmpty()) {
            // Subtle owner-only prompt
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, bgColors.cardBorder),
                modifier = Modifier.clickable(onClick = actions.onEditProfile)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = ProfileIcons.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = stringResource(Res.string.profile_btn_add_links_prompt),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { (icon, label, url) ->
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, bgColors.cardBorder),
                    modifier = Modifier
                        .size(40.dp)
                        .clickable { actions.onOpenUrl(url) }
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (state.isOwner && items.size < 6) {
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, bgColors.cardBorder.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .height(40.dp)
                        .clickable(onClick = actions.onEditProfile)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ProfileIcons.Edit,
                            contentDescription = "Edit links",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}
