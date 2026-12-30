package dev.buildgate.app.pages.profile.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.buildgate.app.pages.profile.model.ProfileActions
import dev.buildgate.app.pages.profile.model.ProfileUiState
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.appicon.AppIcon
import dev.buildgate.app.shared.designsystem.BgAvatar
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.BgRadius
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.ui.BuildGateLogo
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Brand band: who this developer is, in their own words, and one line of proof. */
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
            Column(
                modifier = Modifier
                    .widthIn(max = ProfileContentWidth)
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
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
                        profile.founderNumber?.let { FounderBadge(it) }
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

/** The BuildGate arch on its own ink tile: solid where the notes under it are plain text, but one line tall. */
@Composable
private fun FounderBadge(number: Int) {
    Row(
        modifier = Modifier
            .padding(vertical = 4.dp)
            .clip(BgRadius.filterShape)
            .background(AppIcon.GATE.tile)
            .padding(start = 6.dp, end = 14.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        BuildGateLogo(size = 28.dp)
        Text(
            stringResource(Res.string.profile_badge_founder, number),
            style = MaterialTheme.typography.labelLarge,
            color = AppIcon.GATE.arch,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MaterialTheme.typography.labelLarge.fontSize, stepSize = 0.5.sp)
        )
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
