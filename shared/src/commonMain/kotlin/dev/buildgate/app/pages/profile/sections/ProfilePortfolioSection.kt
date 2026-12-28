package dev.buildgate.app.pages.profile.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
import dev.buildgate.app.shared.designsystem.BgEmptyState
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.BgRadius
import dev.buildgate.app.shared.designsystem.BgRow
import dev.buildgate.app.shared.designsystem.BgSectionHeader
import dev.buildgate.app.shared.ui.AppIconView
import dev.buildgate.app.widgets.daystrip.DayStripCompact
import org.jetbrains.compose.resources.stringResource

/** Every app, grouped by where it stands. Empty groups are left out. */
object ProfilePortfolioSection : ProfileSection {
    override val key: String = "portfolio"
    override val side = ProfileSide.DEVELOPER

    @Composable
    override fun Content(state: ProfileUiState, actions: ProfileActions) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(28.dp)) {
            AppGroup(stringResource(Res.string.profile_group_live), state.liveApps, state, actions)
            AppGroup(stringResource(Res.string.profile_group_testing), state.testingApps, state, actions)
            AppGroup(stringResource(Res.string.profile_group_other), state.externalApps, state, actions)

            if (state.allApps.isEmpty()) {
                BgEmptyState(
                    title = stringResource(Res.string.profile_empty_title),
                    body = if (state.isOwner) stringResource(Res.string.profile_empty_showcase_owner)
                    else stringResource(Res.string.profile_empty_showcase),
                    actionText = if (state.isOwner) stringResource(Res.string.profile_btn_add_showcase) else null,
                    onAction = actions.onAddShowcaseApp
                )
            } else if (state.isOwner) {
                BgButton(
                    stringResource(Res.string.profile_btn_add_showcase), actions.onAddShowcaseApp,
                    style = BgButtonStyle.SECONDARY, icon = BgIcons.Add
                )
            }
        }
    }
}

@Composable
private fun AppGroup(title: String, apps: List<PortfolioApp>, state: ProfileUiState, actions: ProfileActions) {
    // The featured app already has its own section above.
    val rows = apps.filter { it.ref != state.featuredApp?.ref }
    if (rows.isEmpty()) return
    Column {
        BgSectionHeader(title)
        rows.forEachIndexed { index, app ->
            val stats = state.statsFor(app)
            val strip = app.testStrip
            val extras: (@Composable ColumnScope.() -> Unit)? = if (stats == null && strip == null) null else {
                {
                    PlayStoreStatsRow(stats = stats, compact = true)
                    if (strip != null) DayStripCompact(strip, Modifier.padding(top = 8.dp).widthIn(max = 360.dp))
                }
            }
            BgRow(
                title = app.title,
                supporting = app.statusLine(),
                leading = { AppIconView(iconUrl = app.iconUrl, title = app.title, size = 52.dp, cornerRadius = BgRadius.control) },
                showDivider = index < rows.lastIndex,
                onClick = { actions.onOpenAppDetails(app) },
                below = extras
            )
        }
    }
}

/** Category, plus how full the test is while it is running. */
@Composable
internal fun PortfolioApp.statusLine(): String =
    if (kind == PortfolioAppKind.TESTING && targetTesters > 0) {
        stringResource(Res.string.profile_testing_status, category, activeTesters, targetTesters)
    } else {
        category
    }
