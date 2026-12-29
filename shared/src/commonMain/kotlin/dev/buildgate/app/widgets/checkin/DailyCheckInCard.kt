package dev.buildgate.app.widgets.checkin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.enrollment.domain.StreakAndKarmaCalculator
import dev.buildgate.app.entities.testmission.model.TestMission
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgButton
import dev.buildgate.app.shared.designsystem.BgButtonStyle
import dev.buildgate.app.shared.designsystem.BgCard
import dev.buildgate.app.shared.designsystem.BgHero
import dev.buildgate.app.shared.designsystem.BgIconButton
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.BgRadius
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.designsystem.alignQuietButtons
import dev.buildgate.app.shared.platform.prefersReducedMotion
import dev.buildgate.app.shared.ui.AppIconView
import dev.buildgate.app.widgets.daystrip.DayStripState
import dev.buildgate.app.widgets.gate.BuildGateArch
import dev.buildgate.app.widgets.gate.gateStones
import dev.buildgate.app.widgets.daystrip.StreakStanding
import org.jetbrains.compose.resources.stringResource

/**
 * One app's check-in: where the streak stands, then the single next thing to do.
 * Setup and optional permissions fold away once they no longer need attention.
 */
@Composable
fun DailyCheckInCard(
    app: AppListing,
    strip: DayStripState,
    isEnrolled: Boolean = true,
    isInstalled: Boolean,
    installedVersionLabel: String? = null,
    hasJoinedGoogleGroup: Boolean = false,
    hasAcceptedPlayOptIn: Boolean = false,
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
    onReturnToAppClick: () -> Unit,
    onOpenGoogleGroupClick: () -> Unit = {},
    onOptInClick: () -> Unit,
    onRefreshInstallClick: () -> Unit = {},
    onEnableOverlayClick: () -> Unit = {},
    onEnableUsageAccessClick: () -> Unit = {},
    onDeveloperClick: ((String) -> Unit)? = null,
    onReportBug: (() -> Unit)? = null,
    onSkip: (() -> Unit)? = null,
    /** Next app still due today; offered as the main action once this one is checked in. */
    nextAppTitle: String? = null,
    onNextApp: () -> Unit = {},
    onLeaveTest: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showUsageDisclosure by remember { mutableStateOf(false) }
    if (showUsageDisclosure) {
        UsageAccessDisclosure(
            appTitle = app.title,
            onDismiss = { showUsageDisclosure = false },
            onContinue = {
                showUsageDisclosure = false
                onEnableUsageAccessClick()
            }
        )
    }

    val colors = LocalBgColors.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Yellow while it needs you, green once it is done.
        BgHero(if (isVerifiedToday || strip.isComplete) colors.done else colors.today) {
            CheckInHeader(app, installedVersionLabel, onDeveloperClick, onLeaveTest)
            if (isEnrolled) {
                Column {
                    Text(
                        text = stringResource(Res.string.checkin_streak_day, strip.daysDone, strip.targetDays),
                        style = MaterialTheme.typography.displayMedium
                    )
                    if (!strip.isComplete) {
                        Text(
                            text = when (strip.graceDaysLeft) {
                                0 -> stringResource(Res.string.checkin_grace_none)
                                1 -> stringResource(Res.string.checkin_grace_one)
                                else -> stringResource(Res.string.checkin_grace_many, strip.graceDaysLeft)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StreakWarning(strip)
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when {
                    isVerifiedToday -> CheckedInBanner(app, strip)
                    isInstalled || isReadyToClaim -> {
                        val rosterFull = !isEnrolled && app.isRosterFull
                        val cannotStart = rosterFull || app.isTestOver
                        val isWaitingForApp = isSessionRunning && isTargetBackgrounded && !isSessionPaused && !isReadyToClaim
                        BgButton(
                            text = when {
                                isReadyToClaim -> stringResource(Res.string.checkin_btn_claim)
                                app.isTestOver -> stringResource(Res.string.test_over_message)
                                rosterFull -> stringResource(Res.string.checkin_btn_roster_full, app.activeTestersCount, app.targetTesters)
                                isSessionPaused -> stringResource(Res.string.checkin_btn_paused)
                                isWaitingForApp -> stringResource(Res.string.checkin_btn_return, app.title)
                                isSessionRunning -> stringResource(Res.string.checkin_btn_testing, secondsRemaining)
                                !isEnrolled -> stringResource(Res.string.checkin_btn_enroll_start)
                                else -> stringResource(Res.string.checkin_btn_launch_start)
                            },
                            icon = if ((isSessionRunning && !isWaitingForApp) || cannotStart) null else BgIcons.Play,
                            enabled = isReadyToClaim || isWaitingForApp || (!isSessionRunning && !cannotStart),
                            onClick = when {
                                isReadyToClaim -> onClaimSessionClick
                                isWaitingForApp -> onReturnToAppClick
                                else -> onStartSessionClick
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                if (isSessionRunning && (isSessionPaused || isTargetBackgrounded)) {
                    Text(
                        text = if (isSessionPaused) stringResource(Res.string.checkin_timer_paused_bug, secondsRemaining)
                        else stringResource(Res.string.checkin_timer_paused_bg, app.title, secondsRemaining),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                if (isVerifiedToday && nextAppTitle != null) {
                    BgButton(
                        text = stringResource(Res.string.checkin_btn_next_app, nextAppTitle),
                        onClick = onNextApp,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                }
                if (onReportBug != null || onSkip != null) {
                    Row(modifier = Modifier.alignQuietButtons(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (onReportBug != null) {
                            BgButton(
                                stringResource(Res.string.queue_btn_log_bug), onReportBug,
                                style = BgButtonStyle.QUIET, icon = BgIcons.Bug
                            )
                        }
                        if (onSkip != null && !isVerifiedToday) {
                            BgButton(
                                stringResource(Res.string.queue_btn_skip), onSkip,
                                style = BgButtonStyle.QUIET, icon = BgIcons.Skip
                            )
                        }
                    }
                }
            }
        }

        BgCard(contentPadding = PaddingValues(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            if (!isInstalled) {
                SetupSteps(
                    packageName = app.packageName,
                    hasJoinedGoogleGroup = hasJoinedGoogleGroup,
                    hasAcceptedPlayOptIn = hasAcceptedPlayOptIn,
                    onOpenGoogleGroupClick = onOpenGoogleGroupClick,
                    onOptInClick = onOptInClick,
                    onRefreshInstallClick = onRefreshInstallClick
                )
            }

            if (isEnrolled) {
                BuildGateArch(
                    stones = gateStones(strip.daysDone, strip.targetDays, isDueToday = !strip.isDoneToday && !strip.isComplete),
                    description = stringResource(Res.string.checkin_streak_day, strip.daysDone, strip.targetDays),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }

            if (missions.isNotEmpty()) MissionChecklist(missions, onToggleMission)

            HorizontalDivider(color = LocalBgColors.current.line)
            CohortNote(app, isComplete = strip.isComplete)

            Column {
                if (isInstalled) {
                    Expandable(stringResource(Res.string.checkin_setup_done), BgIcons.Check) {
                        SetupLinks(onOpenGoogleGroupClick, onOptInClick, onRefreshInstallClick)
                    }
                }
                Expandable(stringResource(Res.string.checkin_options), BgIcons.Settings) {
                    OptionRow(
                        title = if (canDrawOverlays) stringResource(Res.string.checkin_overlay_enabled_title)
                        else stringResource(Res.string.checkin_overlay_disabled_title),
                        body = if (canDrawOverlays) stringResource(Res.string.checkin_overlay_enabled_sub, app.title)
                        else stringResource(Res.string.checkin_overlay_disabled_sub),
                        actionText = if (canDrawOverlays) null else stringResource(Res.string.checkin_btn_enable),
                        onAction = onEnableOverlayClick
                    )
                    OptionRow(
                        title = if (hasUsageStatsPermission) stringResource(Res.string.checkin_usage_enabled_title)
                        else stringResource(Res.string.checkin_usage_disabled_title),
                        body = if (hasUsageStatsPermission) stringResource(Res.string.checkin_usage_enabled_sub, app.title)
                        else stringResource(Res.string.checkin_usage_disabled_sub),
                        actionText = if (hasUsageStatsPermission) stringResource(Res.string.checkin_btn_manage_off)
                        else stringResource(Res.string.checkin_btn_enable),
                        onAction = {
                            if (hasUsageStatsPermission) onEnableUsageAccessClick() else showUsageDisclosure = true
                        }
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun CheckInHeader(
    app: AppListing,
    installedVersionLabel: String?,
    onDeveloperClick: ((String) -> Unit)?,
    onLeaveTest: (() -> Unit)?
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIconView(iconUrl = app.iconUrl, title = app.title, size = 56.dp, cornerRadius = BgRadius.control)
        Column(modifier = Modifier.weight(1f)) {
            Text(app.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            if (app.ownerUsername.isNotBlank()) {
                Text(
                    text = "@${app.ownerUsername}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(BgRadius.smallShape)
                        .then(
                            if (onDeveloperClick != null) Modifier.clickable { onDeveloperClick(app.ownerUsername) }
                            else Modifier
                        )
                        .padding(vertical = 4.dp)
                )
            }
            Text(
                text = stringResource(Res.string.checkin_target_build, app.currentBuildVersion) +
                    installedVersionLabel?.takeIf { it.isNotBlank() }
                        ?.let { stringResource(Res.string.checkin_installed_version, it) }.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (onLeaveTest != null) {
            var open by remember { mutableStateOf(false) }
            Box {
                BgIconButton(BgIcons.More, stringResource(Res.string.common_more_options), { open = true })
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    DropdownMenuItem(
                        text = {
                            Text(stringResource(Res.string.queue_btn_leave_test), color = MaterialTheme.colorScheme.error)
                        },
                        leadingIcon = {
                            Icon(BgIcons.Leave, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error)
                        },
                        onClick = {
                            open = false
                            onLeaveTest()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun StreakWarning(strip: DayStripState) {
    val message = when (strip.standing) {
        StreakStanding.SAFE, StreakStanding.DUE -> return
        StreakStanding.LAST_CHANCE -> stringResource(Res.string.checkin_warn_last_chance)
        StreakStanding.USES_GRACE -> stringResource(Res.string.checkin_warn_uses_grace)
        StreakStanding.RESTARTS -> stringResource(Res.string.checkin_warn_restarts)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(BgIcons.Warning, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(message, style = MaterialTheme.typography.labelMedium)
    }
}

/** Karma counts up only when the check-in lands while you are looking at it. */
@Composable
private fun CheckedInBanner(app: AppListing, strip: DayStripState) {
    val reward = StreakAndKarmaCalculator.BASE_DAILY_KARMA +
        (if (app.hasDeepLinkHandshake) StreakAndKarmaCalculator.DEEPLINK_HANDSHAKE_BONUS_KARMA else 0) +
        (if (strip.isComplete) StreakAndKarmaCalculator.DAY_14_COMPLETION_BONUS_KARMA else 0)
    var landed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { landed = true }
    val shown by animateIntAsState(
        targetValue = if (landed) reward else 0,
        animationSpec = if (prefersReducedMotion()) snap() else tween(600)
    )
    val colors = LocalBgColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(BgIcons.Check, contentDescription = null, tint = colors.onDone, modifier = Modifier.size(22.dp))
        Text(
            text = if (strip.isComplete) stringResource(Res.string.checkin_test_complete)
            else stringResource(Res.string.checkin_btn_verified_today),
            style = MaterialTheme.typography.labelLarge,
            color = colors.onDone,
            modifier = Modifier.weight(1f)
        )
        Row(
            modifier = Modifier
                .clip(BgRadius.smallShape)
                .background(colors.today)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(BgIcons.Bolt, contentDescription = null, tint = colors.onToday, modifier = Modifier.size(16.dp))
            Text(
                text = stringResource(Res.string.checkin_karma_reward, shown),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onToday
            )
        }
    }
}

@Composable
private fun SetupSteps(
    packageName: String,
    hasJoinedGoogleGroup: Boolean,
    hasAcceptedPlayOptIn: Boolean,
    onOpenGoogleGroupClick: () -> Unit,
    onOptInClick: () -> Unit,
    onRefreshInstallClick: () -> Unit
) {
    val current = when {
        !hasJoinedGoogleGroup -> 1
        !hasAcceptedPlayOptIn -> 2
        else -> 3
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            stringResource(Res.string.checkin_onboarding_header),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        SetupStep(1, current, stringResource(Res.string.checkin_step1_title), stringResource(Res.string.checkin_step1_sub))
        SetupStep(2, current, stringResource(Res.string.checkin_step2_title), stringResource(Res.string.checkin_step2_sub))
        SetupStep(3, current, stringResource(Res.string.checkin_step3_title), packageName)
        when (current) {
            1 -> BgButton(stringResource(Res.string.checkin_step1_join), onOpenGoogleGroupClick, Modifier.fillMaxWidth())
            2 -> BgButton(stringResource(Res.string.checkin_step2_opt_in), onOptInClick, Modifier.fillMaxWidth())
            else -> {
                BgButton(stringResource(Res.string.checkin_btn_install_play), onOptInClick, Modifier.fillMaxWidth())
                BgButton(
                    stringResource(Res.string.checkin_step3_recheck), onRefreshInstallClick,
                    Modifier.fillMaxWidth(), style = BgButtonStyle.QUIET, icon = BgIcons.Refresh
                )
            }
        }
    }
}

@Composable
private fun SetupStep(number: Int, current: Int, title: String, body: String) {
    val colors = LocalBgColors.current
    val isDone = number < current
    val isCurrent = number == current
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(BgRadius.smallShape)
                .background(
                    when {
                        isDone -> colors.done
                        isCurrent -> colors.today
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isDone) {
                Icon(BgIcons.Check, contentDescription = null, tint = colors.onDone, modifier = Modifier.size(18.dp))
            } else {
                Text(
                    number.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isCurrent) colors.onToday else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            if (!isDone) {
                Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SetupLinks(onOpenGroup: () -> Unit, onOpenOptIn: () -> Unit, onRecheck: () -> Unit) {
    BgButton(stringResource(Res.string.checkin_step1_open_again), onOpenGroup, style = BgButtonStyle.QUIET, icon = BgIcons.Group)
    BgButton(stringResource(Res.string.checkin_step2_play_link), onOpenOptIn, style = BgButtonStyle.QUIET, icon = BgIcons.GooglePlay)
    BgButton(stringResource(Res.string.checkin_step3_recheck), onRecheck, style = BgButtonStyle.QUIET, icon = BgIcons.Refresh)
}

@Composable
private fun MissionChecklist(missions: List<TestMission>, onToggleMission: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(Res.string.checkin_missions_header),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        missions.forEach { mission ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(BgRadius.smallShape)
                    .toggleable(
                        value = mission.isCompleted,
                        role = Role.Checkbox,
                        onValueChange = { onToggleMission(mission.id) }
                    )
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Checkbox(checked = mission.isCompleted, onCheckedChange = null)
                Column(Modifier.weight(1f)) {
                    Text(mission.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        mission.instructions,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (mission.isRequired) {
                        Text(
                            stringResource(Res.string.checkin_mission_required),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CohortNote(app: AppListing, isComplete: Boolean) {
    val end = app.safeUninstallDateLabel ?: stringResource(Res.string.checkin_cohort_end_fallback)
    val title: String
    val body: String
    when {
        !app.isCohortClockRunning -> {
            title = stringResource(Res.string.checkin_cohort_warmup_title, app.totalCombinedTesters)
            body = stringResource(Res.string.checkin_cohort_warmup_body, app.targetDays)
        }
        isComplete -> {
            title = stringResource(Res.string.checkin_cohort_complete_title, end)
            body = stringResource(Res.string.checkin_cohort_complete_body, app.title, end)
        }
        else -> {
            title = stringResource(
                Res.string.checkin_cohort_active_title,
                app.safeUninstallDateLabel ?: stringResource(Res.string.checkin_cohort_tbd)
            )
            body = stringResource(
                Res.string.checkin_cohort_active_body,
                app.cohortStartDateLabel ?: stringResource(Res.string.checkin_cohort_recently)
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Expandable(title: String, icon: ImageVector, content: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(BgRadius.smallShape)
            .clickable(role = Role.Button) { open = !open }
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Icon(
            if (open) BgIcons.ChevronUp else BgIcons.ChevronDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
    }
    AnimatedVisibility(open) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) { content() }
    }
}

@Composable
private fun OptionRow(title: String, body: String, actionText: String?, onAction: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (actionText != null) BgButton(actionText, onAction, style = BgButtonStyle.QUIET)
    }
}

@Composable
private fun UsageAccessDisclosure(appTitle: String, onDismiss: () -> Unit, onContinue: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.usage_disclosure_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.usage_disclosure_intro), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(Res.string.usage_disclosure_checked, appTitle), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(Res.string.usage_disclosure_never), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(Res.string.usage_disclosure_revoke), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { BgButton(stringResource(Res.string.usage_disclosure_continue), onContinue) },
        dismissButton = {
            BgButton(stringResource(Res.string.common_not_now), onDismiss, style = BgButtonStyle.QUIET)
        }
    )
}
