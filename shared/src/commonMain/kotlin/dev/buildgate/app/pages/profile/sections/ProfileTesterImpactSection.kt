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
import dev.buildgate.app.pages.profile.model.ProfileActions
import dev.buildgate.app.pages.profile.model.ProfileSide
import dev.buildgate.app.pages.profile.model.ProfileUiState
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgCountTile
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.BgSectionHeader
import dev.buildgate.app.shared.designsystem.BgStage
import dev.buildgate.app.shared.designsystem.LocalBgColors
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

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
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (record.suggestionsAccepted > 0) {
                    ImpactLine(
                        pluralStringResource(
                            Res.plurals.tester_suggestions, record.suggestionsAccepted, record.suggestionsAccepted
                        )
                    )
                }
                ImpactLine(pluralStringResource(Res.plurals.tester_test_days, record.testDays, record.testDays))
            }
        }
    }
}

@Composable
private fun ImpactLine(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
