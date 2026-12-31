package dev.buildgate.app.pages.dailyqueue

import dev.buildgate.app.features.refresh.PullToRefresh
import dev.buildgate.app.entities.enrollment.domain.hasWaitedTooLong
import dev.buildgate.app.entities.enrollment.domain.isLeavingFree
import dev.buildgate.app.entities.enrollment.domain.runningTests
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.buildgate.app.app.navigation.DeepLinkRouter
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.applisting.repository.AppListingRepository
import dev.buildgate.app.entities.auth.repository.AuthRepository
import dev.buildgate.app.entities.enrollment.model.EnrollmentStatus
import dev.buildgate.app.entities.enrollment.repository.EnrollmentRepository
import dev.buildgate.app.entities.enrollment.repository.UnenrollReason
import dev.buildgate.app.entities.testerprofile.model.KarmaReason
import dev.buildgate.app.features.verifysession.SessionUiEvent
import dev.buildgate.app.features.verifysession.VerifySessionViewModel
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgEmptyState
import dev.buildgate.app.shared.designsystem.BgIconButton
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.BgRadius
import dev.buildgate.app.shared.designsystem.BgRow
import dev.buildgate.app.shared.designsystem.BgSectionHeader
import dev.buildgate.app.shared.designsystem.BgTopBar
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.platform.PlatformVerifier
import dev.buildgate.app.shared.session.QaSessionCoordinator
import dev.buildgate.app.shared.time.BuildGateClock
import dev.buildgate.app.shared.ui.AppIconView
import dev.buildgate.app.widgets.checkin.DailyCheckInCard
import dev.buildgate.app.widgets.daystrip.DayStripCompact
import dev.buildgate.app.widgets.daystrip.DayStripState
import dev.buildgate.app.widgets.daystrip.dayStripProgress
import dev.buildgate.app.widgets.daystrip.dayStripState
import dev.buildgate.app.widgets.qr.QrHandoffCard
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyQueuePage(
    testerId: String,
    appListingRepository: AppListingRepository,
    enrollmentRepository: EnrollmentRepository,
    verifySessionViewModel: VerifySessionViewModel,
    onOpenTriageForApp: (String) -> Unit,
    onBrowseDiscovery: () -> Unit,
    onOpenDeveloperProfile: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val allListings by remember(appListingRepository) { appListingRepository.getListings() }.collectAsState(initial = emptyList())
    val enrollments by remember(enrollmentRepository, testerId) {
        enrollmentRepository.getEnrollmentsForTester(testerId)
    }.collectAsState(initial = emptyList())
    val sessionState by verifySessionViewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val coordinator: QaSessionCoordinator = koinInject()
    val platformVerifier: PlatformVerifier = koinInject()

    val todayUtc = BuildGateClock.todayUtcDate()

    val enrolledApps = remember(allListings, enrollments) {
        runningTests(enrollments, allListings)
    }

    val coordinatorState by coordinator.state.collectAsState()
    var currentIndex by remember { mutableIntStateOf(0) }
    val safeIndex = currentIndex.coerceIn(0, (enrolledApps.size - 1).coerceAtLeast(0))
    val currentQueueApp = enrolledApps.getOrNull(safeIndex)
    val scope = rememberCoroutineScope()
    var pendingUnenrollApp by remember { mutableStateOf<dev.buildgate.app.entities.applisting.model.AppListing?>(null) }

    // Keep queue UI index in sync if tester advanced directly from the Floating QA Overlay pill
    LaunchedEffect(coordinatorState.currentQueueIndex, enrolledApps.size) {
        if (coordinatorState.queueApps.isNotEmpty() &&
            coordinatorState.currentQueueIndex in enrolledApps.indices
        ) {
            currentIndex = coordinatorState.currentQueueIndex
        }
    }

    val alreadyVerifiedTodayIds = remember(enrollments, todayUtc) {
        enrollments.filter { it.lastVerifiedUtcDate == todayUtc }.map { it.appId }.toSet()
    }

    LaunchedEffect(enrolledApps, alreadyVerifiedTodayIds) {
        if (enrolledApps.isNotEmpty()) {
            coordinator.startQueue(
                apps = enrolledApps,
                testerId = testerId,
                alreadyVerifiedAppIds = alreadyVerifiedTodayIds
            )
        }
    }

    LaunchedEffect(currentQueueApp?.id, testerId) {
        if (currentQueueApp != null) {
            verifySessionViewModel.loadSessionForApp(currentQueueApp.id, testerId)
        }
    }

    LaunchedEffect(Unit) {
        verifySessionViewModel.eventFlow.collect { event ->
            when (event) {
                is SessionUiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.msg)
                SessionUiEvent.SessionCompleted -> Unit
            }
        }
    }

    val finishedAppIds = remember(enrollments) {
        enrollments.filter { it.status == EnrollmentStatus.COMPLETED }.map { it.appId }.toSet()
    }
    fun stripFor(app: AppListing): DayStripState =
        enrollments.find { it.appId == app.id }?.dayStripState(todayUtc, app)
            ?: dayStripProgress(0, app.targetDays)
    val doneTodayCount = enrolledApps.count { it.id in alreadyVerifiedTodayIds || it.id in finishedAppIds }

    // Start looking after the current app and wrap around, so the order stays the one in the list.
    val nextDueApp = (enrolledApps.drop(safeIndex + 1) + enrolledApps.take(safeIndex))
        .firstOrNull { it.id !in alreadyVerifiedTodayIds && it.id !in finishedAppIds }

    Scaffold(
        topBar = { BgTopBar(stringResource(Res.string.nav_daily_queue), contentMaxWidth = QueueMaxWidth + 32.dp) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
    ) { innerPadding ->
        PullToRefresh(Modifier.fillMaxSize().padding(innerPadding)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (enrolledApps.isEmpty()) {
                    item {
                        BgEmptyState(
                            title = stringResource(Res.string.queue_empty_title),
                            body = stringResource(Res.string.queue_empty_body),
                            actionText = stringResource(Res.string.queue_btn_browse_discovery),
                            onAction = onBrowseDiscovery,
                            modifier = Modifier.widthIn(max = QueueMaxWidth)
                        )
                    }
                    return@LazyColumn
                }

                item(key = "progress") {
                    TodayProgress(
                        done = doneTodayCount,
                        total = enrolledApps.size,
                        modifier = Modifier.widthIn(max = QueueMaxWidth)
                    )
                }

                if (currentQueueApp != null) {
                    item(key = "current") {
                        Box(Modifier.widthIn(max = QueueMaxWidth)) {
                            if (!sessionState.supportsDeviceVerification) {
                                val shareUrl = DeepLinkRouter.buildShareableCampaignUrl(currentQueueApp.packageName)
                                QrHandoffCard(
                                    appTitle = currentQueueApp.title,
                                    shareableUrl = shareUrl,
                                    androidDeepLink = DeepLinkRouter.buildAndroidDeepLinkUrl(currentQueueApp.packageName),
                                    onCopyUrl = {
                                        platformVerifier.copyToClipboard("BuildGate Queue Link", "buildgate://queue")
                                        scope.launch { snackbarHostState.showSnackbar(getString(Res.string.queue_web_copied_link)) }
                                    },
                                    onOpenGoogleGroup = { verifySessionViewModel.openGoogleGroupAndMarkJoined() },
                                    onOpenPlayOptIn = { verifySessionViewModel.openPlayOptInAndMarkAccepted() },
                                    copyLabel = stringResource(Res.string.queue_btn_copy_phone_link),
                                    onOpenDevHub = { onOpenTriageForApp(currentQueueApp.id) }
                                )
                            } else if (sessionState.selectedApp?.id == currentQueueApp.id) {
                                DailyCheckInCard(
                                    app = currentQueueApp,
                                    strip = stripFor(currentQueueApp),
                                    isEnrolled = sessionState.enrollment != null,
                                    isInstalled = sessionState.isInstalled,
                                    installedVersionLabel = sessionState.packageInfo.versionName,
                                    hasJoinedGoogleGroup = sessionState.hasJoinedGoogleGroup,
                                    hasAcceptedPlayOptIn = sessionState.hasAcceptedPlayOptIn,
                                    isSessionRunning = sessionState.isSessionRunning,
                                    isSessionPaused = sessionState.isSessionPaused,
                                    isTargetBackgrounded = sessionState.isTargetBackgrounded,
                                    secondsRemaining = sessionState.secondsRemaining,
                                    isReadyToClaim = sessionState.isReadyToClaim,
                                    isVerifiedToday = sessionState.isVerifiedToday,
                                    canDrawOverlays = sessionState.canDrawOverlays,
                                    hasUsageStatsPermission = sessionState.hasUsageStatsPermission,
                                    missions = sessionState.missions,
                                    onToggleMission = { verifySessionViewModel.toggleMission(it) },
                                    onStartSessionClick = { verifySessionViewModel.startDailyTestSession() },
                                    onClaimSessionClick = { verifySessionViewModel.claimCompletedSession() },
                                    onReturnToAppClick = { verifySessionViewModel.returnToTargetApp() },
                                    onOpenGoogleGroupClick = { verifySessionViewModel.openGoogleGroupAndMarkJoined() },
                                    onOptInClick = { verifySessionViewModel.openPlayOptInAndMarkAccepted() },
                                    onRefreshInstallClick = { verifySessionViewModel.refreshInstallStatus() },
                                    onEnableOverlayClick = { verifySessionViewModel.requestOverlayPermission() },
                                    onEnableUsageAccessClick = { verifySessionViewModel.requestUsageStatsPermission() },
                                    onDeveloperClick = onOpenDeveloperProfile,
                                    onReportBug = {
                                        verifySessionViewModel.pauseSessionForFeedback("Paused from Queue to log bug")
                                        onOpenTriageForApp(currentQueueApp.id)
                                    },
                                    onSkip = if (enrolledApps.size > 1) {
                                        {
                                            val skipped = coordinator.skipCurrentQueuedApp()
                                            currentIndex = enrolledApps.indexOfFirst { it.id == skipped?.id }
                                                .takeIf { it >= 0 } ?: ((safeIndex + 1) % enrolledApps.size)
                                        }
                                    } else null,
                                    nextAppTitle = nextDueApp?.title,
                                    onNextApp = { currentIndex = enrolledApps.indexOf(nextDueApp).coerceAtLeast(0) },
                                    onLeaveTest = { pendingUnenrollApp = currentQueueApp }
                                )
                            }
                        }
                    }
                }

                item(key = "tests") {
                    Column(Modifier.widthIn(max = QueueMaxWidth)) {
                        BgSectionHeader(stringResource(Res.string.queue_playlist_overview), Modifier.padding(bottom = 4.dp))
                        enrolledApps.forEachIndexed { idx, app ->
                            QueueRow(
                                app = app,
                                strip = stripFor(app),
                                isCurrent = idx == safeIndex,
                                showDivider = idx < enrolledApps.lastIndex,
                                onClick = {
                                    coordinator.selectQueueIndex(idx)
                                    currentIndex = idx
                                },
                                onLeave = { pendingUnenrollApp = app }
                            )
                        }
                    }
                }
            }
        }
    }

    pendingUnenrollApp?.let { targetApp ->
        val authRepo: AuthRepository = koinInject()
        val targetEnrollment = enrollments.find { it.appId == targetApp.id }
        val verifiedDays = targetEnrollment?.verifiedDaysCount ?: 0
        var selectedReason by remember(targetApp.id) { mutableStateOf(UnenrollReason.STEPPING_AWAY) }

        val previewNotice = when {
            targetEnrollment?.status == EnrollmentStatus.COMPLETED ->
                stringResource(Res.string.queue_leave_preview_completed)
            targetEnrollment != null && verifiedDays > 0 && hasWaitedTooLong(targetApp, targetEnrollment) ->
                stringResource(Res.string.queue_leave_preview_waiting)
            targetEnrollment == null || isLeavingFree(targetApp, targetEnrollment) ->
                stringResource(Res.string.queue_leave_preview_day0)
            selectedReason == UnenrollReason.CRASHES_ON_LAUNCH ->
                stringResource(Res.string.queue_leave_preview_crash, targetApp.title)
            else ->
                stringResource(Res.string.queue_leave_preview_mid, verifiedDays, targetApp.targetDays)
        }

        AlertDialog(
            onDismissRequest = { pendingUnenrollApp = null },
            title = { Text(stringResource(Res.string.queue_leave_dialog_title, targetApp.title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(Res.string.queue_leave_dialog_prompt),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    UnenrollReason.entries.forEach { reason ->
                        val isPicked = selectedReason == reason
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isPicked) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                )
                                .selectable(selected = isPicked, role = Role.RadioButton) { selectedReason = reason }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = reason.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isPicked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = reason.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isPicked) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = previewNotice,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val chosen = selectedReason
                        pendingUnenrollApp = null
                        scope.launch {
                            if (coordinator.state.value.activeApp?.id == targetApp.id) {
                                coordinator.stopSession()
                            }
                            enrollmentRepository.unenrollFromApp(targetApp.id, testerId, chosen).fold(
                                onSuccess = { outcome ->
                                    currentIndex = 0
                                    if (outcome.penaltyApplied) {
                                        runCatching {
                                            authRepo.awardKarma(
                                                userId = testerId,
                                                delta = outcome.karmaDelta,
                                                reason = KarmaReason.EARLY_UNINSTALL_PENALTY,
                                                appId = targetApp.id,
                                                note = "Left ${targetApp.title} early"
                                            )
                                        }
                                        snackbarHostState.showSnackbar(
                                            getString(Res.string.queue_left_with_penalty, targetApp.title, outcome.karmaDelta, outcome.trustDelta.toString())
                                        )
                                    } else {
                                        snackbarHostState.showSnackbar(
                                            getString(Res.string.queue_left_no_penalty, targetApp.title)
                                        )
                                    }
                                },
                                onFailure = { err ->
                                    snackbarHostState.showSnackbar(getString(Res.string.queue_unenroll_failed, err.message ?: "try again"))
                                }
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(Res.string.queue_btn_confirm_leave))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingUnenrollApp = null }) {
                    Text(stringResource(Res.string.common_cancel))
                }
            }
        )
    }
}

private val QueueMaxWidth = 680.dp

/** Today at a glance: a count, and one block per app that fills as you check in. */
@Composable
private fun TodayProgress(done: Int, total: Int, modifier: Modifier = Modifier) {
    val colors = LocalBgColors.current
    val allDone = done >= total
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = if (allDone) stringResource(Res.string.queue_subtitle_done)
            else stringResource(Res.string.queue_today_progress, done, total),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(total) { index ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (index < done) colors.done else colors.today)
                )
            }
        }
        if (allDone) {
            Text(
                stringResource(Res.string.queue_done_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun QueueRow(
    app: AppListing,
    strip: DayStripState,
    isCurrent: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
    onLeave: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    BgRow(
        title = app.title,
        supporting = stringResource(Res.string.checkin_streak_day, strip.daysDone, strip.targetDays) + ", " + when {
            strip.isDoneToday || strip.isComplete -> stringResource(Res.string.queue_status_verified)
            isCurrent -> stringResource(Res.string.queue_status_current)
            else -> stringResource(Res.string.queue_status_queued)
        },
        leading = { AppIconView(iconUrl = app.iconUrl, title = app.title, size = 48.dp, cornerRadius = BgRadius.control) },
        trailing = {
            Box {
                BgIconButton(BgIcons.More, stringResource(Res.string.common_more_options), { menuOpen = true })
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = {
                            Text(stringResource(Res.string.queue_btn_leave_test), color = MaterialTheme.colorScheme.error)
                        },
                        onClick = {
                            menuOpen = false
                            onLeave()
                        }
                    )
                }
            }
        },
        showDivider = showDivider,
        onClick = onClick,
        below = { DayStripCompact(strip, Modifier.padding(top = 8.dp).widthIn(max = 360.dp)) }
    )
}
