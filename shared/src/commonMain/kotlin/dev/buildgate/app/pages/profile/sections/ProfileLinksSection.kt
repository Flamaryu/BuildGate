package dev.buildgate.app.pages.profile.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.buildgate.app.pages.profile.model.ProfileActions
import dev.buildgate.app.pages.profile.model.ProfileUiState
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgButton
import dev.buildgate.app.shared.designsystem.BgButtonStyle
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.alignQuietButtons
import org.jetbrains.compose.resources.stringResource

/** Where else to find this developer, plus Edit for the owner. */
object ProfileLinksSection : ProfileSection {
    override val key: String = "links"

    override fun isVisible(state: ProfileUiState): Boolean = state.isOwner || linksOf(state).isNotEmpty()

    private fun linksOf(state: ProfileUiState): List<String> = with(state.profile) {
        listOfNotNull(playDeveloperUrl, githubUrl, blueskyUrl, mastodonUrl, redditUrl, xUrl, websiteUrl).filter { it.isNotBlank() }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    override fun Content(state: ProfileUiState, actions: ProfileActions) {
        val p = state.profile
        val links = listOf(
            Triple(BgIcons.GooglePlay, stringResource(Res.string.profile_link_play), p.playDeveloperUrl),
            Triple(BgIcons.GitHub, "GitHub", p.githubUrl),
            Triple(BgIcons.Bluesky, "Bluesky", p.blueskyUrl),
            Triple(BgIcons.Mastodon, "Mastodon", p.mastodonUrl),
            Triple(BgIcons.Reddit, "Reddit", p.redditUrl),
            Triple(BgIcons.X, "X", p.xUrl),
            Triple(BgIcons.Globe, stringResource(Res.string.profile_link_website), p.websiteUrl)
        )
        FlowRow(Modifier.alignQuietButtons(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            links.forEach { (icon, label, url) ->
                if (!url.isNullOrBlank()) {
                    BgButton(label, { actions.onOpenUrl(url) }, style = BgButtonStyle.QUIET, icon = icon)
                }
            }
            if (state.isOwner) {
                BgButton(
                    text = if (linksOf(state).isEmpty()) stringResource(Res.string.profile_btn_add_links_prompt)
                    else stringResource(Res.string.profile_btn_edit),
                    onClick = actions.onEditProfile,
                    style = BgButtonStyle.QUIET,
                    icon = BgIcons.Edit
                )
            }
        }
    }
}
