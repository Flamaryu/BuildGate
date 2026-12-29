package dev.buildgate.app.pages.profile.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.buildgate.app.pages.profile.model.PortfolioApp
import dev.buildgate.app.pages.profile.model.PortfolioAppKind
import dev.buildgate.app.pages.profile.model.ProfileActions
import dev.buildgate.app.pages.profile.model.ProfileSide
import dev.buildgate.app.pages.profile.model.ProfileUiState
import dev.buildgate.app.pages.profile.playstats.PlayStoreStatsRow
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgButton
import dev.buildgate.app.shared.designsystem.BgButtonStyle
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.BgNetworkImage
import dev.buildgate.app.shared.designsystem.BgRadius
import dev.buildgate.app.shared.designsystem.BgSectionHeader
import dev.buildgate.app.shared.ui.AppIconView
import dev.buildgate.app.widgets.daystrip.DayStrip
import org.jetbrains.compose.resources.stringResource

/** The developer's pick, or their latest live app. Screenshots lead; they are the best color on the page. */
object ProfileFeaturedAppSection : ProfileSection {
    override val key: String = "featured_app"
    override val side = ProfileSide.DEVELOPER

    override fun isVisible(state: ProfileUiState): Boolean = state.featuredApp != null

    override fun highlightedAppRefs(state: ProfileUiState): Set<String> = setOfNotNull(state.featuredApp?.ref)

    @Composable
    override fun Content(state: ProfileUiState, actions: ProfileActions) {
        val app = state.featuredApp ?: return
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BgSectionHeader(
                title = stringResource(Res.string.profile_section_featured),
                trailing = if (state.isOwner && state.allApps.size > 1) {
                    {
                        BgButton(
                            stringResource(Res.string.profile_btn_choose_featured), actions.onPickFeaturedApp,
                            style = BgButtonStyle.QUIET
                        )
                    }
                } else null
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(BgRadius.panelShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable { actions.onOpenAppDetails(app) }
            ) {
                if (app.screenshotUrls.isNotEmpty()) Screenshots(app) { actions.onOpenAppDetails(app) }
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppIconView(iconUrl = app.iconUrl, title = app.title, size = 72.dp, cornerRadius = BgRadius.panel)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                app.title,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                app.statusLine(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    PlayStoreStatsRow(stats = state.statsFor(app))
                    if (app.summary.isNotBlank()) {
                        Text(
                            app.summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    app.testStrip?.let { DayStrip(it) }
                    val opensPlay = app.kind == PortfolioAppKind.LIVE || app.externalUrl?.contains("play.google.com") == true
                    BgButton(
                        text = when {
                            app.kind == PortfolioAppKind.TESTING -> stringResource(Res.string.profile_cta_join_test)
                            opensPlay -> stringResource(Res.string.profile_cta_get_on_play)
                            else -> stringResource(Res.string.profile_cta_open_project)
                        },
                        icon = if (opensPlay) BgIcons.GooglePlay else null,
                        onClick = { actions.onPrimaryAppAction(app) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun Screenshots(app: PortfolioApp, onOpen: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .horizontalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        app.screenshotUrls.forEachIndexed { index, url ->
            BgNetworkImage(
                imageUrl = url,
                contentDescription = "${app.title} ${index + 1}",
                modifier = Modifier.width(158.dp).height(316.dp),
                onClick = onOpen
            )
        }
    }
}
