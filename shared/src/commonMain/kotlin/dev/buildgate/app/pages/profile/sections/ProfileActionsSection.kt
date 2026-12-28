package dev.buildgate.app.pages.profile.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.buildgate.app.pages.profile.components.PortfolioPrimaryButton
import dev.buildgate.app.pages.profile.components.PortfolioSecondaryButton
import dev.buildgate.app.pages.profile.components.ProfileIcons
import dev.buildgate.app.pages.profile.model.ProfileActions
import dev.buildgate.app.pages.profile.model.ProfileUiState
import dev.buildgate.app.resources.Res
import dev.buildgate.app.resources.profile_btn_edit
import dev.buildgate.app.resources.profile_btn_share
import org.jetbrains.compose.resources.stringResource

/**
 * Primary action bar below the identity & links block.
 *
 * Modular note: When a Follow system is ready, add a secondary `PortfolioSecondaryButton`
 * beside `Share profile` in the visitor branch here — no other section needs to change.
 */
object ProfileActionsSection : ProfileSection {
    override val key: String = "actions"

    @Composable
    override fun Content(state: ProfileUiState, actions: ProfileActions) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PortfolioPrimaryButton(
                text = stringResource(Res.string.profile_btn_share),
                icon = ProfileIcons.Share,
                onClick = actions.onShare,
                modifier = Modifier.weight(1f)
            )

            if (state.isOwner) {
                PortfolioSecondaryButton(
                    text = stringResource(Res.string.profile_btn_edit),
                    icon = ProfileIcons.Edit,
                    onClick = actions.onEditProfile,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
