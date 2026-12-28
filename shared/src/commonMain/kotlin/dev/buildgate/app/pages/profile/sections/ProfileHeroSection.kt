package dev.buildgate.app.pages.profile.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.buildgate.app.pages.profile.components.CoverGlassIconButton
import dev.buildgate.app.pages.profile.components.ProfileIcons
import dev.buildgate.app.pages.profile.components.architecturalGridBackdrop
import dev.buildgate.app.pages.profile.model.ProfileActions
import dev.buildgate.app.pages.profile.model.ProfileUiState
import dev.buildgate.app.resources.Res
import dev.buildgate.app.resources.common_back
import dev.buildgate.app.resources.profile_badge_private
import dev.buildgate.app.resources.profile_btn_add_showcase
import dev.buildgate.app.resources.profile_btn_choose_featured
import dev.buildgate.app.resources.profile_btn_edit
import dev.buildgate.app.resources.profile_btn_report
import dev.buildgate.app.resources.profile_btn_share
import dev.buildgate.app.shared.designsystem.BgAvatar
import dev.buildgate.app.shared.designsystem.LocalBgColors
import org.jetbrains.compose.resources.stringResource

/**
 * Full-bleed cover banner with architectural mesh-grid backdrop, glass utility bar,
 * and overlapping verified developer avatar.
 */
object ProfileHeroSection : ProfileSection {
    override val key: String = "hero"
    override val fullBleed: Boolean = true

    @Composable
    override fun Content(state: ProfileUiState, actions: ProfileActions) {
        val bgColors = LocalBgColors.current
        var menuExpanded by remember { mutableStateOf(false) }

        val coverHeight = 144.dp
        val avatarSize = 96.dp
        val avatarOverlap = 44.dp

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(coverHeight + avatarOverlap)
        ) {
            // Cover banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(coverHeight)
                    .architecturalGridBackdrop(isDark = bgColors.isDark)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                // Top-left: back button + brand watermark
                Row(
                    modifier = Modifier.align(Alignment.TopStart),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CoverGlassIconButton(
                        icon = ProfileIcons.Back,
                        contentDescription = stringResource(Res.string.common_back),
                        onClick = actions.onBack
                    )
                    Text(
                        text = "BuildGate",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }

                // Top-right: privacy pill (if private) + share + overflow menu
                Row(
                    modifier = Modifier.align(Alignment.TopEnd),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!state.profile.isProfilePublic) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Black.copy(alpha = 0.48f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = ProfileIcons.Lock,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = stringResource(Res.string.profile_badge_private),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    CoverGlassIconButton(
                        icon = ProfileIcons.Share,
                        contentDescription = stringResource(Res.string.profile_btn_share),
                        onClick = actions.onShare
                    )

                    Box {
                        CoverGlassIconButton(
                            icon = ProfileIcons.More,
                            contentDescription = "More options",
                            onClick = { menuExpanded = true }
                        )
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            if (state.isOwner) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.profile_btn_edit)) },
                                    leadingIcon = {
                                        Icon(
                                            ProfileIcons.Edit,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        actions.onEditProfile()
                                    }
                                )
                                if (state.allApps.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(Res.string.profile_btn_choose_featured)) },
                                        leadingIcon = {
                                            Icon(
                                                ProfileIcons.Pin,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            actions.onPickFeaturedApp()
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.profile_btn_add_showcase)) },
                                    leadingIcon = {
                                        Icon(
                                            ProfileIcons.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        actions.onAddShowcaseApp()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.profile_btn_share)) },
                                leadingIcon = {
                                    Icon(
                                        ProfileIcons.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    actions.onShare()
                                }
                            )
                            if (!state.isOwner && state.isSignedIn) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(Res.string.profile_btn_report),
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            ProfileIcons.Flag,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        actions.onReport()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Bottom seam line
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = coverHeight - 1.dp)
                    .height(1.dp)
                    .background(bgColors.cardBorder.copy(alpha = 0.6f))
            )

            // Overlapping circular avatar + verified publisher badge
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 20.dp)
                    .size(avatarSize)
            ) {
                Box(
                    modifier = Modifier
                        .size(avatarSize)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.background)
                        .padding(4.dp)
                ) {
                    BgAvatar(
                        handle = state.profile.username,
                        avatarUrl = state.profile.avatarUrl,
                        size = avatarSize - 8.dp,
                        ringWidth = 2.5.dp,
                        onClick = if (state.isOwner) actions.onEditProfile else null
                    )
                }

                if (state.isVerifiedPublisher) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 2.dp, bottom = 2.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.background)
                            .padding(2.5.dp)
                            .clip(CircleShape)
                            .background(bgColors.verified)
                            .border(1.dp, bgColors.verified.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ProfileIcons.Check,
                            contentDescription = "Verified Publisher",
                            tint = Color(0xFF022C22),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}
