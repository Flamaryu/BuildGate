package dev.buildgate.app.pages.sessionverification

import dev.buildgate.app.features.refresh.PullToRefresh
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.buildgate.app.app.navigation.DeepLinkRouter
import dev.buildgate.app.features.verifysession.SessionUiEvent
import dev.buildgate.app.features.verifysession.VerifySessionViewModel
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.platform.PlatformVerifier
import dev.buildgate.app.shared.time.BuildGateClock
import dev.buildgate.app.widgets.checkin.DailyCheckInCard
import dev.buildgate.app.widgets.daystrip.dayStripProgress
import dev.buildgate.app.widgets.daystrip.dayStripState
import dev.buildgate.app.widgets.qr.QrHandoffCard
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionVerificationPage(
    appId: String,
    testerId: String,
    viewModel: VerifySessionViewModel,
    onNavigateBack: () -> Unit,
    onOpenTriageBoard: (String) -> Unit = {},
    onOpenDeveloperProfile: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val platformVerifier: PlatformVerifier = koinInject()

    LaunchedEffect(appId, testerId) {
        viewModel.loadSessionForApp(appId, testerId)
    }

    LaunchedEffect(Unit) {
        viewModel.eventFlow.collect { event ->
            when (event) {
                is SessionUiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.msg)
                SessionUiEvent.SessionCompleted -> Unit
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = state.selectedApp?.title ?: stringResource(Res.string.session_default_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        state.selectedApp?.let { app ->
                            Text(
                                text = DeepLinkRouter.buildShareableCampaignUrl(app.packageName),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Text("⬅️")
                    }
                },
                actions = {
                    state.selectedApp?.let { app ->
                        TextButton(onClick = { onOpenTriageBoard(app.id) }) {
                            Text(stringResource(Res.string.session_action_qa_bugs))
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier
    ) { innerPadding ->
        val selectedApp = state.selectedApp

        PullToRefresh(Modifier.fillMaxSize().padding(innerPadding)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (selectedApp != null) {
                    if (!state.supportsDeviceVerification) {
                        val shareUrl = DeepLinkRouter.buildShareableCampaignUrl(selectedApp.packageName)
                        QrHandoffCard(
                            appTitle = selectedApp.title,
                            shareableUrl = shareUrl,
                            androidDeepLink = DeepLinkRouter.buildAndroidDeepLinkUrl(selectedApp.packageName),
                            onCopyUrl = {
                                platformVerifier.copyToClipboard("Campaign Link", shareUrl)
                                scope.launch { snackbarHostState.showSnackbar(getString(Res.string.session_copied_url, shareUrl)) }
                            },
                            onOpenGoogleGroup = { viewModel.openGoogleGroupAndMarkJoined() },
                            onOpenPlayOptIn = { viewModel.openPlayOptInAndMarkAccepted() }
                        )
                    } else {
                        DailyCheckInCard(
                            app = selectedApp,
                            strip = state.enrollment?.dayStripState(BuildGateClock.todayUtcDate(), selectedApp.targetDays)
                                ?: dayStripProgress(0, selectedApp.targetDays),
                            isEnrolled = state.enrollment != null,
                            isInstalled = state.isInstalled,
                            installedVersionLabel = state.packageInfo.versionName,
                            hasJoinedGoogleGroup = state.hasJoinedGoogleGroup,
                            hasAcceptedPlayOptIn = state.hasAcceptedPlayOptIn,
                            isSessionRunning = state.isSessionRunning,
                            isSessionPaused = state.isSessionPaused,
                            isTargetBackgrounded = state.isTargetBackgrounded,
                            secondsRemaining = state.secondsRemaining,
                            isReadyToClaim = state.isReadyToClaim,
                            isVerifiedToday = state.isVerifiedToday,
                            canDrawOverlays = state.canDrawOverlays,
                            hasUsageStatsPermission = state.hasUsageStatsPermission,
                            missions = state.missions,
                            onToggleMission = { viewModel.toggleMission(it) },
                            onStartSessionClick = { viewModel.startDailyTestSession() },
                            onClaimSessionClick = { viewModel.claimCompletedSession() },
                            onReturnToAppClick = { viewModel.returnToTargetApp() },
                            onOpenGoogleGroupClick = { viewModel.openGoogleGroupAndMarkJoined() },
                            onOptInClick = { viewModel.openPlayOptInAndMarkAccepted() },
                            onRefreshInstallClick = { viewModel.refreshInstallStatus() },
                            onEnableOverlayClick = { viewModel.requestOverlayPermission() },
                            onEnableUsageAccessClick = { viewModel.requestUsageStatsPermission() },
                            onDeveloperClick = onOpenDeveloperProfile
                        )
                    }

                } else {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(Res.string.session_loading_details),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
