package dev.buildgate.app.pages.profile.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.testerprofile.model.TestedApp
import dev.buildgate.app.pages.profile.model.ProfileActions
import dev.buildgate.app.pages.profile.model.ProfileSide
import dev.buildgate.app.pages.profile.model.ProfileUiState
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgCountTile
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.BgRadius
import dev.buildgate.app.shared.designsystem.BgRow
import dev.buildgate.app.shared.designsystem.BgSectionHeader
import dev.buildgate.app.shared.designsystem.BgStage
import dev.buildgate.app.shared.designsystem.BgTab
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.ui.AppIconView
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Developer or Tester. Left out when there is only one side to show. */
object ProfileSideTabsSection : ProfileSection {
    override val key: String = "sides"

    override fun isVisible(state: ProfileUiState): Boolean = state.sides.size > 1

    @Composable
    override fun Content(state: ProfileUiState, actions: ProfileActions) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.sides.forEach { side ->
                BgTab(
                    text = stringResource(
                        when (side) {
                            ProfileSide.DEVELOPER -> Res.string.profile_side_developer
                            ProfileSide.TESTER -> Res.string.profile_side_tester
                        }
                    ),
                    icon = if (side == ProfileSide.DEVELOPER) BgIcons.Code else BgIcons.Bug,
                    isSelected = side == state.side,
                    onClick = { actions.onSelectSide(side) }
                )
            }
        }
    }
}

/** What their testing led to: bugs that developers confirmed and fixed, then time put in. */
object ProfileTesterImpactSection : ProfileSection {
    override val key: String = "tester_impact"
    override val side = ProfileSide.TESTER

    override fun isVisible(state: ProfileUiState): Boolean = state.testerRecord != null

    @Composable
    override fun Content(state: ProfileUiState, actions: ProfileActions) {
        val record = state.testerRecord ?: return
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BgSectionHeader(
                stringResource(Res.string.tester_impact_title),
                supporting = stringResource(Res.string.tester_impact_note)
            )
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val tile = Modifier.weight(1f).fillMaxHeight()
                BgCountTile(
                    BgStage.CONFIRMED.color, BgStage.CONFIRMED.icon, record.bugsConfirmed,
                    stringResource(Res.string.tester_bugs_confirmed), tile
                )
                BgCountTile(
                    BgStage.FIXED.color, BgStage.FIXED.icon, record.bugsFixed,
                    stringResource(Res.string.tester_bugs_fixed), tile
                )
                BgCountTile(
                    LocalBgColors.current.done, BgIcons.Check, record.testsFinished,
                    stringResource(Res.string.tester_tests_finished), tile
                )
            }
            Text(
                pluralStringResource(Res.plurals.tester_test_days, record.testDays, record.testDays),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** The apps they helped, most useful first. */
object ProfileTestedAppsSection : ProfileSection {
    override val key: String = "tested_apps"
    override val side = ProfileSide.TESTER

    override fun isVisible(state: ProfileUiState): Boolean = !state.testerRecord?.apps.isNullOrEmpty()

    @Composable
    override fun Content(state: ProfileUiState, actions: ProfileActions) {
        val apps = state.testerRecord?.apps.orEmpty()
        Column {
            BgSectionHeader(stringResource(Res.string.tester_apps_title))
            apps.forEachIndexed { index, app ->
                BgRow(
                    title = app.title,
                    supporting = app.progressLine(),
                    leading = { AppIconView(iconUrl = app.iconUrl, title = app.title, size = 52.dp, cornerRadius = BgRadius.control) },
                    showDivider = index < apps.lastIndex,
                    onClick = if (app.packageName.isBlank()) null else ({ actions.onOpenCampaign(app.packageName) })
                )
            }
        }
    }
}

@Composable
private fun TestedApp.progressLine(): String {
    val progress = if (isFinished) stringResource(Res.string.tester_app_finished, days)
    else stringResource(Res.string.tester_app_day, days, targetDays)
    return if (bugsConfirmed == 0) progress
    else progress + ", " + pluralStringResource(Res.plurals.tester_app_bugs, bugsConfirmed, bugsConfirmed)
}
