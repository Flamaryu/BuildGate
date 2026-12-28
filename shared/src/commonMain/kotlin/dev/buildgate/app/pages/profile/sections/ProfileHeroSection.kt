package dev.buildgate.app.pages.profile.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import dev.buildgate.app.shared.designsystem.BgAvatar
import dev.buildgate.app.shared.designsystem.BgIconButton
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.LocalBgColors
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Pine band: who this developer is, in their own words, and one line of proof. */
object ProfileHeroSection : ProfileSection {
    override val key: String = "hero"
    override val fullBleed: Boolean = true

    @Composable
    override fun Content(state: ProfileUiState, actions: ProfileActions) {
        val colors = LocalBgColors.current
        val profile = state.profile
        Box(
            modifier = Modifier.fillMaxWidth().background(colors.brandBand),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(Modifier.widthIn(max = ProfileContentWidth).fillMaxWidth()) {
                HeroBar(state, actions)
                Column(
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BgAvatar(
                            handle = profile.username,
                            avatarUrl = profile.avatarUrl,
                            size = 84.dp,
                            containerColor = colors.onBrandBand,
                            contentColor = colors.brandBand,
                            onClick = if (state.isOwner) actions.onEditProfile else null
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = profile.username,
                                style = MaterialTheme.typography.headlineLarge,
                                color = colors.onBrandBand
                            )
                            if (state.isVerifiedPublisher) {
                                BandNote(BgIcons.Check, stringResource(Res.string.profile_badge_verified_publisher))
                            }
                            if (!profile.isProfilePublic) {
                                BandNote(BgIcons.Lock, stringResource(Res.string.profile_badge_private))
                            }
                        }
                    }

                    if (profile.bio.isNotBlank()) {
                        Text(
                            text = profile.bio,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onBrandBand,
                            modifier = Modifier.widthIn(max = 560.dp)
                        )
                    } else if (state.isOwner) {
                        Text(
                            text = stringResource(Res.string.profile_empty_bio_owner),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onBrandBandSoft,
                            modifier = Modifier.clickable(onClick = actions.onEditProfile).widthIn(max = 560.dp)
                        )
                    }

                    val proof = proofSentence(state)
                    if (proof.isNotBlank()) {
                        Text(proof, style = MaterialTheme.typography.labelLarge, color = colors.onBrandBandSoft)
                    }
                }
            }
        }
    }
}

/** "2 apps shipped, 14 bugs reviewed, 6 apps tested". Leaves out anything that is still zero. */
@Composable
private fun proofSentence(state: ProfileUiState): String {
    val p = state.profile
    val shipped = maxOf(p.appsGraduatedCount, state.liveApps.size) + state.externalApps.size
    val parts = buildList {
        if (shipped > 0) add(pluralStringResource(Res.plurals.profile_proof_shipped, shipped, shipped))
        if (p.bugsTriagedCount > 0) {
            add(pluralStringResource(Res.plurals.profile_proof_reviewed, p.bugsTriagedCount, p.bugsTriagedCount))
        }
        if (p.testersHelpedCount > 0) {
            add(pluralStringResource(Res.plurals.profile_proof_tested, p.testersHelpedCount, p.testersHelpedCount))
        }
        add(stringResource(Res.string.profile_proof_trust, p.trustedScore.toString()))
    }
    return parts.joinToString(", ")
}

@Composable
private fun BandNote(icon: ImageVector, text: String) {
    val tint = LocalBgColors.current.onBrandBandSoft
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

@Composable
private fun HeroBar(state: ProfileUiState, actions: ProfileActions) {
    val ink = LocalBgColors.current.onBrandBand
    var menuOpen by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        BgIconButton(BgIcons.Back, stringResource(Res.string.common_back), actions.onBack, tint = ink)
        Spacer(Modifier.weight(1f))
        BgIconButton(BgIcons.Share, stringResource(Res.string.profile_btn_share), actions.onShare, tint = ink)
        if (state.isOwner || state.isSignedIn) {
            Box {
                BgIconButton(BgIcons.More, stringResource(Res.string.common_more_options), { menuOpen = true }, tint = ink)
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    HeroMenu(state, actions, close = { menuOpen = false })
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.HeroMenu(state: ProfileUiState, actions: ProfileActions, close: () -> Unit) {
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
