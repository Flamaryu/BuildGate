package dev.buildgate.app.widgets.checkin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.testmission.model.TestMission
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgButtonTone
import dev.buildgate.app.shared.designsystem.BgCard
import dev.buildgate.app.shared.designsystem.BgChunkyButton
import dev.buildgate.app.shared.designsystem.BgGradients
import dev.buildgate.app.shared.designsystem.BgPill
import dev.buildgate.app.shared.designsystem.BgRadius
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.ui.AppIconView
import org.jetbrains.compose.resources.stringResource

@Composable
fun DailyCheckInCard(
    app: AppListing,
    isEnrolled: Boolean = true,
    isInstalled: Boolean,
    installedVersionLabel: String? = null,
    hasJoinedGoogleGroup: Boolean = false,
    hasAcceptedPlayOptIn: Boolean = false,
    verifiedDaysCount: Int,
    isSessionRunning: Boolean,
    isSessionPaused: Boolean = false,
    isTargetBackgrounded: Boolean = false,
    secondsRemaining: Int,
    isReadyToClaim: Boolean = false,
    isVerifiedToday: Boolean,
    canDrawOverlays: Boolean = false,
    hasUsageStatsPermission: Boolean = false,
    missions: List<TestMission>,
    onToggleMission: (String) -> Unit,
    onStartSessionClick: () -> Unit,
    onClaimSessionClick: () -> Unit = onStartSessionClick,
    onOpenGoogleGroupClick: () -> Unit = {},
    onOptInClick: () -> Unit,
    onRefreshInstallClick: () -> Unit = {},
    onEnableOverlayClick: () -> Unit = {},
    onEnableUsageAccessClick: () -> Unit = {},
    onDeveloperClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showUsageDisclosure by remember { mutableStateOf(false) }

    if (showUsageDisclosure) {
        AlertDialog(
            onDismissRequest = { showUsageDisclosure = false },
            title = {
                Text(
                    text = stringResource(Res.string.usage_disclosure_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(Res.string.usage_disclosure_intro),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = stringResource(Res.string.usage_disclosure_checked, app.title),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(Res.string.usage_disclosure_never),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(Res.string.usage_disclosure_revoke),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUsageDisclosure = false
                        onEnableUsageAccessClick()
                    }
                ) {
                    Text(stringResource(Res.string.usage_disclosure_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = { showUsageDisclosure = false }) {
                    Text(stringResource(Res.string.common_not_now))
                }
            }
        )
    }

    val bgColors = LocalBgColors.current
    BgCard(
        modifier = modifier.fillMaxWidth(),
        accentBrush = BgGradients.categoryAccent(app.category)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIconView(
                    iconUrl = app.iconUrl,
                    title = app.title,
                    size = 52.dp,
                    cornerRadius = 14.dp
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = app.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (app.ownerUsername.isNotBlank()) {
                        BgPill(
                            text = "@${app.ownerUsername}",
                            onClick = if (onDeveloperClick != null) {
                                { onDeveloperClick(app.ownerUsername) }
                            } else null
                        )
                    }
                    val buildSubtitle = buildString {
                        append(stringResource(Res.string.checkin_target_build, app.currentBuildVersion))
                        if (!installedVersionLabel.isNullOrBlank()) {
                            append(stringResource(Res.string.checkin_installed_version, installedVersionLabel))
                        }
                        if (app.hasDeepLinkHandshake) {
                            append(stringResource(Res.string.checkin_deeplink_verified))
                        }
                    }
                    Text(
                        text = buildSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                BgPill(
                    text = if (isInstalled) stringResource(Res.string.checkin_badge_installed) else stringResource(Res.string.checkin_badge_not_installed),
                    containerColor = if (isInstalled) bgColors.verifiedContainer else MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = if (isInstalled) bgColors.verified else MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            // Guided 3-Step Closed-Testing Onboarding Stepper
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(Res.string.checkin_onboarding_header),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                OnboardingStepRow(
                    stepNumber = 1,
                    title = stringResource(Res.string.checkin_step1_title),
                    subtitle = stringResource(Res.string.checkin_step1_sub),
                    isComplete = hasJoinedGoogleGroup || isInstalled,
                    actionText = if (hasJoinedGoogleGroup) stringResource(Res.string.checkin_step1_open_again) else stringResource(Res.string.checkin_step1_join),
                    onClick = onOpenGoogleGroupClick
                )

                OnboardingStepRow(
                    stepNumber = 2,
                    title = stringResource(Res.string.checkin_step2_title),
                    subtitle = stringResource(Res.string.checkin_step2_sub),
                    isComplete = hasAcceptedPlayOptIn || isInstalled,
                    actionText = if (hasAcceptedPlayOptIn) stringResource(Res.string.checkin_step2_play_link) else stringResource(Res.string.checkin_step2_opt_in),
                    onClick = onOptInClick
                )

                OnboardingStepRow(
                    stepNumber = 3,
                    title = stringResource(Res.string.checkin_step3_title),
                    subtitle = app.packageName,
                    isComplete = isInstalled,
                    actionText = if (isInstalled) stringResource(Res.string.checkin_step3_verified) else stringResource(Res.string.checkin_step3_recheck),
                    onClick = onRefreshInstallClick
                )
            }

            // Floating QA Overlay Quick Enable Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (canDrawOverlays) {
                            stringResource(Res.string.checkin_overlay_enabled_title)
                        } else {
                            stringResource(Res.string.checkin_overlay_disabled_title)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (canDrawOverlays) {
                            stringResource(Res.string.checkin_overlay_enabled_sub, app.title)
                        } else {
                            stringResource(Res.string.checkin_overlay_disabled_sub)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!canDrawOverlays) {
                    TextButton(onClick = onEnableOverlayClick) {
                        Text(stringResource(Res.string.checkin_btn_enable))
                    }
                }
            }

            // Optional Foreground Usage Verification Strip (Anti-Cheat without Deep Links)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasUsageStatsPermission) {
                            stringResource(Res.string.checkin_usage_enabled_title)
                        } else {
                            stringResource(Res.string.checkin_usage_disabled_title)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (hasUsageStatsPermission) {
                            stringResource(Res.string.checkin_usage_enabled_sub, app.title)
                        } else {
                            stringResource(Res.string.checkin_usage_disabled_sub)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!hasUsageStatsPermission) {
                    TextButton(onClick = { showUsageDisclosure = true }) {
                        Text(stringResource(Res.string.checkin_btn_enable))
                    }
                } else {
                    TextButton(onClick = onEnableUsageAccessClick) {
                        Text(stringResource(Res.string.checkin_btn_manage_off))
                    }
                }
            }

            HorizontalDivider()

            // Play Cohort Clock & Synced Safe-to-Uninstall Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        when {
                            !app.isCohortClockRunning -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                            verifiedDaysCount >= app.targetDays -> MaterialTheme.colorScheme.tertiaryContainer
                            else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        }
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val safeDateOrEnd = app.safeUninstallDateLabel ?: stringResource(Res.string.checkin_cohort_end_fallback)
                    val safeDateOrTbd = app.safeUninstallDateLabel ?: stringResource(Res.string.checkin_cohort_tbd)
                    val startedOrRecently = app.cohortStartDateLabel ?: stringResource(Res.string.checkin_cohort_recently)
                    Text(
                        text = when {
                            !app.isCohortClockRunning ->
                                stringResource(Res.string.checkin_cohort_warmup_title, app.totalCombinedTesters)
                            verifiedDaysCount >= app.targetDays ->
                                stringResource(Res.string.checkin_cohort_complete_title, safeDateOrEnd)
                            else ->
                                stringResource(Res.string.checkin_cohort_active_title, safeDateOrTbd)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            !app.isCohortClockRunning ->
                                stringResource(Res.string.checkin_cohort_warmup_body, app.targetDays)
                            verifiedDaysCount >= app.targetDays ->
                                stringResource(Res.string.checkin_cohort_complete_body, app.title, safeDateOrEnd)
                            else ->
                                stringResource(Res.string.checkin_cohort_active_body, startedOrRecently)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Continuity Progress Bar
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(Res.string.checkin_streak_label, app.targetDays),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(Res.string.checkin_streak_day, verifiedDaysCount, app.targetDays),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                LinearProgressIndicator(
                    progress = { (verifiedDaysCount.toFloat() / app.targetDays.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            // Missions Checklist
            if (missions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(Res.string.checkin_missions_header),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    missions.forEach { mission ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = mission.isCompleted,
                                onCheckedChange = { onToggleMission(mission.id) }
                            )
                            Column {
                                Text(
                                    text = mission.title + if (mission.isRequired) " *" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = mission.instructions,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Timer & Pause-Aware Status
            AnimatedVisibility(visible = isSessionRunning) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isSessionPaused) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.primaryContainer
                        )
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when {
                            isSessionPaused -> stringResource(Res.string.checkin_timer_paused_bug, secondsRemaining)
                            isTargetBackgrounded -> stringResource(Res.string.checkin_timer_paused_bg, app.title, secondsRemaining)
                            else -> stringResource(Res.string.checkin_timer_running, secondsRemaining)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isSessionPaused || isTargetBackgrounded) MaterialTheme.colorScheme.onSecondaryContainer
                        else MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            if (isVerifiedToday) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.tertiaryContainer)
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(Res.string.checkin_verified_banner, if (app.hasDeepLinkHandshake) 15 else 10),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isInstalled) {
                    OutlinedButton(
                        onClick = onOptInClick,
                        modifier = Modifier.weight(1f),
                        shape = BgRadius.buttonShape
                    ) {
                        Text(stringResource(Res.string.checkin_btn_install_play), fontWeight = FontWeight.Bold)
                    }
                }

                val blockedByFullRoster = !isEnrolled && app.isRosterFull
                BgChunkyButton(
                    text = when {
                        isReadyToClaim && !isVerifiedToday -> stringResource(Res.string.checkin_btn_claim)
                        blockedByFullRoster -> stringResource(Res.string.checkin_btn_roster_full, app.activeTestersCount, app.targetTesters)
                        isSessionPaused -> stringResource(Res.string.checkin_btn_paused)
                        isSessionRunning -> stringResource(Res.string.checkin_btn_testing, secondsRemaining)
                        isVerifiedToday -> stringResource(Res.string.checkin_btn_verified_today)
                        !isEnrolled -> stringResource(Res.string.checkin_btn_enroll_start)
                        else -> stringResource(Res.string.checkin_btn_launch_start)
                    },
                    tone = when {
                        isReadyToClaim && !isVerifiedToday -> BgButtonTone.VERIFIED
                        isVerifiedToday -> BgButtonTone.VERIFIED
                        else -> BgButtonTone.PRIMARY
                    },
                    enabled = (isReadyToClaim && !isVerifiedToday) || (isInstalled && !isSessionRunning && !isVerifiedToday && !blockedByFullRoster),
                    onClick = {
                        if (isReadyToClaim && !isVerifiedToday) onClaimSessionClick()
                        else onStartSessionClick()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun OnboardingStepRow(
    stepNumber: Int,
    title: String,
    subtitle: String,
    isComplete: Boolean,
    actionText: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isComplete) "✅" else "$stepNumber.",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(actionText, style = MaterialTheme.typography.labelSmall)
        }
    }
}
