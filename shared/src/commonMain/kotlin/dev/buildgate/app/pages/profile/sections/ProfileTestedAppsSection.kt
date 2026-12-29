package dev.buildgate.app.pages.profile.sections

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.testerprofile.model.TestedApp
import dev.buildgate.app.pages.profile.model.ProfileActions
import dev.buildgate.app.pages.profile.model.ProfileSide
import dev.buildgate.app.pages.profile.model.ProfileUiState
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgRadius
import dev.buildgate.app.shared.designsystem.BgRow
import dev.buildgate.app.shared.designsystem.BgSectionHeader
import dev.buildgate.app.shared.ui.AppIconView
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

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
