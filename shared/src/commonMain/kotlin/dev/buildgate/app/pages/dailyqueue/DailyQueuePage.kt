package dev.buildgate.app.pages.dailyqueue

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.buildgate.app.app.navigation.DeepLinkRouter
import dev.buildgate.app.entities.applisting.repository.AppListingRepository
import dev.buildgate.app.entities.enrollment.model.EnrollmentStatus
import dev.buildgate.app.entities.enrollment.repository.EnrollmentRepository
import dev.buildgate.app.entities.enrollment.repository.UnenrollReason
import dev.buildgate.app.entities.auth.repository.AuthRepository
import dev.buildgate.app.entities.testerprofile.model.KarmaReason
import dev.buildgate.app.features.verifysession.SessionUiEvent
import dev.buildgate.app.features.verifysession.VerifySessionViewModel
import dev.buildgate.app.shared.platform.PlatformVerifier
import dev.buildgate.app.shared.session.QaSessionCoordinator
import dev.buildgate.app.shared.time.BuildGateClock
import dev.buildgate.app.widgets.checkin.DailyCheckInCard
import dev.buildgate.app.widgets.qr.QrHandoffCard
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
        enrollments
            .filter { it.status == EnrollmentStatus.ACTIVE || it.status == EnrollmentStatus.PENDING_INSTALL }
            .sortedWith(compareBy({ it.enrolledAtIso }, { it.id }))
            .mapNotNull { enr -> allListings.find { it.id == enr.appId && !it.isGraduated } }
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

    val remainingUnverifiedCount = enrollments.count {
        it.status != EnrollmentStatus.COMPLETED && it.lastVerifiedUtcDate != todayUtc
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (!sessionState.supportsDeviceVerification) {
                                "📱 Phone Queue Launchpad"
                            } else {
                                "Daily Testing Queue Playlist"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (remainingUnverifiedCount > 0) {
                                "$remainingUnverifiedCount app(s) left today • Pause-safe bug logging active"
                            } else {
                                "All queued apps verified for today!"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (enrolledApps.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Your Daily Queue is Empty",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Enroll in closed-testing apps from Discovery to step through all your daily 60-second check-ins in one streamlined playlist.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = onBrowseDiscovery, shape = RoundedCornerShape(12.dp)) {
                                Text("Browse Discovery Hub")
                            }
                        }
                    }
                }
            } else {
                // Queue Playlist Strip (Android) or Phone Queue Launchpad (Web)
                if (sessionState.supportsDeviceVerification) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Queue Step ${safeIndex + 1} of ${enrolledApps.size}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                currentQueueApp?.let {
                                                    verifySessionViewModel.pauseSessionForFeedback("Paused from Queue to log bug")
                                                    onOpenTriageForApp(it.id)
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("⏸️ Log Bug")
                                        }
                                        Button(
                                            onClick = {
                                                val skipped = coordinator.skipCurrentQueuedApp()
                                                if (enrolledApps.size > 1) {
                                                    val nextIdx = if (skipped != null) {
                                                        enrolledApps.indexOfFirst { it.id == skipped.id }.takeIf { it >= 0 }
                                                            ?: ((safeIndex + 1) % enrolledApps.size)
                                                    } else {
                                                        (safeIndex + 1) % enrolledApps.size
                                                    }
                                                    currentIndex = nextIdx
                                                }
                                            },
                                            enabled = enrolledApps.size > 1,
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("⏭️ Skip")
                                        }
                                    }
                                }
                                if (currentQueueApp != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = currentQueueApp.title,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        TextButton(
                                            onClick = { pendingUnenrollApp = currentQueueApp },
                                            colors = ButtonDefaults.textButtonColors(
                                                contentColor = MaterialTheme.colorScheme.error
                                            )
                                        ) {
                                            Text("Leave Test")
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "📱 Scan on Android to Run Today’s Queue ($remainingUnverifiedCount/${enrolledApps.size} Pending)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "60-second foreground check-ins run on your Android phone with the Floating QA Overlay. Scan the QR code below or jump straight into your Android queue.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            platformVerifier.copyToClipboard("BuildGate Queue Link", "buildgate://queue")
                                            scope.launch { snackbarHostState.showSnackbar("Copied buildgate://queue — open on your Android phone!") }
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("📋 Copy Phone Queue Link")
                                    }
                                    currentQueueApp?.let { activeApp ->
                                        Button(
                                            onClick = { onOpenTriageForApp(activeApp.id) },
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("🐞 Open QA Hub")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Active Queue Card
                if (currentQueueApp != null) {
                    item {
                        if (!sessionState.supportsDeviceVerification) {
                            val shareUrl = DeepLinkRouter.buildShareableCampaignUrl(currentQueueApp.packageName)
                            QrHandoffCard(
                                appTitle = currentQueueApp.title,
                                shareableUrl = shareUrl,
                                androidDeepLink = DeepLinkRouter.buildAndroidDeepLinkUrl(currentQueueApp.packageName),
                                onCopyUrl = { platformVerifier.copyToClipboard("Campaign Link", shareUrl) },
                                onOpenGoogleGroup = { verifySessionViewModel.openGoogleGroupAndMarkJoined() },
                                onOpenPlayOptIn = { verifySessionViewModel.openPlayOptInAndMarkAccepted() }
                            )
                        } else {
                            DailyCheckInCard(
                                app = currentQueueApp,
                                isEnrolled = sessionState.enrollment != null,
                                isInstalled = sessionState.isInstalled,
                                installedVersionLabel = sessionState.packageInfo.versionName,
                                hasJoinedGoogleGroup = sessionState.hasJoinedGoogleGroup,
                                hasAcceptedPlayOptIn = sessionState.hasAcceptedPlayOptIn,
                                verifiedDaysCount = sessionState.enrollment?.currentStreak ?: 0,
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
                                onOpenGoogleGroupClick = { verifySessionViewModel.openGoogleGroupAndMarkJoined() },
                                onOptInClick = { verifySessionViewModel.openPlayOptInAndMarkAccepted() },
                                onRefreshInstallClick = { verifySessionViewModel.refreshInstallStatus() },
                                onEnableOverlayClick = { verifySessionViewModel.requestOverlayPermission() },
                                onEnableUsageAccessClick = { verifySessionViewModel.requestUsageStatsPermission() }
                            )
                        }
                    }
                }

                // Upcoming Playlist Items
                item {
                    Text(
                        text = "Playlist Overview",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                itemsIndexed(enrolledApps, key = { _, app -> app.id }) { idx, app ->
                    val enr = enrollments.find { it.appId == app.id }
                    val doneToday = enr?.lastVerifiedUtcDate == todayUtc
                    val isSelected = idx == safeIndex

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surface
                            )
                            .clickable {
                                coordinator.selectQueueIndex(idx)
                                currentIndex = idx
                            }
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${idx + 1}. ${app.title}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Streak: Day ${enr?.currentStreak ?: 0}/${app.targetDays}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (doneToday) "✅ Verified" else if (isSelected) "▶️ Current" else "⏳ Queued",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                TextButton(
                                    onClick = { pendingUnenrollApp = app },
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    )
                                ) {
                                    Text("Leave")
                                }
                            }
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
                "✅ Free exit — you completed the full 14-day test!"
            verifiedDays == 0 ->
                "✅ Free exit — Day 0 / 24h grace window (no Karma or Trust penalty)."
            selectedReason == UnenrollReason.CRASHES_ON_LAUNCH ->
                "🛡️ Free exit if you've submitted a bug/crash report for ${targetApp.title}; otherwise -15⚡ & -0.25★ Trust Score."
            else ->
                "⚠️ Mid-campaign exit (Day $verifiedDays/${targetApp.targetDays}): -15⚡ Karma & -0.25★ Trust Score (free only within first 24h)."
        }

        AlertDialog(
            onDismissRequest = { pendingUnenrollApp = null },
            title = { Text("Leave ${targetApp.title}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Why are you leaving this closed test?",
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
                                .clickable { selectedReason = reason }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = (if (isPicked) "● " else "○ ") + reason.label,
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
                                            "Left ${targetApp.title} (${outcome.karmaDelta}⚡ Karma, ${outcome.trustDelta}★ Trust)"
                                        )
                                    } else {
                                        snackbarHostState.showSnackbar(
                                            "Left ${targetApp.title} (no penalty)"
                                        )
                                    }
                                },
                                onFailure = { err ->
                                    snackbarHostState.showSnackbar("Could not unenroll: ${err.message ?: "try again"}")
                                }
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Confirm Leave")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingUnenrollApp = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
