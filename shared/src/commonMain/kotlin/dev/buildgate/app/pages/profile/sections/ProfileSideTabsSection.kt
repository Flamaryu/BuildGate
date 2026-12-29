package dev.buildgate.app.pages.profile.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import dev.buildgate.app.pages.profile.model.ProfileActions
import dev.buildgate.app.pages.profile.model.ProfileSide
import dev.buildgate.app.pages.profile.model.ProfileUiState
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.BgTab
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
