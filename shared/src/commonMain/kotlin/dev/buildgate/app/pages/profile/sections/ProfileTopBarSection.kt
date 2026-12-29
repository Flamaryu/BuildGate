package dev.buildgate.app.pages.profile.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.buildgate.app.pages.profile.model.ProfileActions
import dev.buildgate.app.pages.profile.model.ProfileUiState
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgIconButton
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.LocalBgColors
import org.jetbrains.compose.resources.stringResource

/** Back, share and the page menu. Its own section so the hero can be moved or replaced freely. */
object ProfileTopBarSection : ProfileSection {
    override val key: String = "top_bar"
    override val fullBleed: Boolean = true

    @Composable
    override fun Content(state: ProfileUiState, actions: ProfileActions) {
        Box(
            modifier = Modifier.fillMaxWidth().background(LocalBgColors.current.brandBand),
            contentAlignment = Alignment.TopCenter
        ) {
            TopBarRow(state, actions)
        }
    }
}

@Composable
private fun TopBarRow(state: ProfileUiState, actions: ProfileActions) {
    val ink = LocalBgColors.current.onBrandBand
    var menuOpen by remember { mutableStateOf(false) }
    Row(Modifier.widthIn(max = ProfileContentWidth).fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        BgIconButton(BgIcons.Back, stringResource(Res.string.common_back), actions.onBack, tint = ink)
        Spacer(Modifier.weight(1f))
        BgIconButton(BgIcons.Share, stringResource(Res.string.profile_btn_share), actions.onShare, tint = ink)
        if (state.isOwner || state.isSignedIn) {
            Box {
                BgIconButton(BgIcons.More, stringResource(Res.string.common_more_options), { menuOpen = true }, tint = ink)
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    TopBarMenu(state, actions, close = { menuOpen = false })
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.TopBarMenu(state: ProfileUiState, actions: ProfileActions, close: () -> Unit) {
    @Composable
    fun item(text: String, icon: ImageVector, isDanger: Boolean = false, onClick: () -> Unit) {
        val tint = if (isDanger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        DropdownMenuItem(
            text = { Text(text, color = tint) },
            leadingIcon = { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) },
            onClick = {
                close()
                onClick()
            }
        )
    }
    if (state.isOwner) {
        item(stringResource(Res.string.profile_btn_edit), BgIcons.Edit, onClick = actions.onEditProfile)
        if (state.allApps.isNotEmpty()) {
            item(stringResource(Res.string.profile_btn_choose_featured), BgIcons.Pin, onClick = actions.onPickFeaturedApp)
        }
        item(stringResource(Res.string.profile_btn_add_showcase), BgIcons.Add, onClick = actions.onAddShowcaseApp)
    } else {
        item(stringResource(Res.string.profile_btn_report), BgIcons.Flag, isDanger = true, onClick = actions.onReport)
    }
}
