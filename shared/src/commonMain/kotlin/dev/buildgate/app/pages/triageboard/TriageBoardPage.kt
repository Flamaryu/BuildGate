package dev.buildgate.app.pages.triageboard

import dev.buildgate.app.features.refresh.PullToRefresh
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.feedbackitem.model.FeedbackStatus
import dev.buildgate.app.entities.feedbackitem.ui.FeedbackItemCard
import dev.buildgate.app.features.managemissions.ManageMissionsViewModel
import dev.buildgate.app.features.managemissions.MissionUiEvent
import dev.buildgate.app.features.submitfeedback.SubmitFeedbackEvent
import dev.buildgate.app.features.submitfeedback.SubmitFeedbackViewModel
import dev.buildgate.app.features.triagefeedback.TriageFeedbackViewModel
import dev.buildgate.app.features.triagefeedback.TriageUiEvent
import dev.buildgate.app.pages.triageboard.components.DesktopAppSwitcherPanel
import dev.buildgate.app.pages.triageboard.components.GroupedAppPickerBar
import dev.buildgate.app.pages.triageboard.health.HealthTabContent
import dev.buildgate.app.pages.triageboard.issues.DesktopTriageWorkspace
import dev.buildgate.app.pages.triageboard.issues.EmptyIssuesCard
import dev.buildgate.app.pages.triageboard.issues.ReadOnlyNoticeBanner
import dev.buildgate.app.pages.triageboard.issues.SelectedFeedbackDetailCard
import dev.buildgate.app.pages.triageboard.missions.QaMissionsStudio
import dev.buildgate.app.pages.triageboard.overview.DeveloperOverviewTab
import dev.buildgate.app.pages.triageboard.report.ReportBugTabContent
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgButton
import dev.buildgate.app.shared.designsystem.BgButtonStyle
import dev.buildgate.app.shared.designsystem.BgIconButton
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.BgTab
import dev.buildgate.app.shared.designsystem.BgTopBar
import dev.buildgate.app.shared.platform.PlatformVerifier
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

private enum class TriageSubTab(val label: String, val ownerOnly: Boolean) {
    OVERVIEW("Overview", ownerOnly = true),
    ISSUES("Triage Board", ownerOnly = false),
    MISSIONS("QA Missions", ownerOnly = true),
    REPORT("Report Bug", ownerOnly = false),
    HEALTH("14-Day Health", ownerOnly = true)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TriageBoardPage(
    appId: String,
    triageViewModel: TriageFeedbackViewModel,
    submitViewModel: SubmitFeedbackViewModel,
    missionsViewModel: ManageMissionsViewModel,
    testerId: String,
    testerUsername: String = "Tester",
    isSignedIn: Boolean = false,
    onOpenProductionPacket: (String) -> Unit = {},
    onEditCampaign: (String) -> Unit = {},
    onPublishNewApp: () -> Unit = {},
    onNavigateToAccount: () -> Unit = {},
    onNavigateToDiscovery: () -> Unit = {},
    onOpenDeveloperProfile: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val triageState by triageViewModel.uiState.collectAsState()
    val submitState by submitViewModel.uiState.collectAsState()
    val missionState by missionsViewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val platformVerifier: PlatformVerifier = koinInject()

    var selectedSubTabName by rememberSaveable { mutableStateOf(TriageSubTab.OVERVIEW.name) }
    val requestedSubTab = TriageSubTab.entries.find { it.name == selectedSubTabName } ?: TriageSubTab.ISSUES
    val activeSubTab = if (requestedSubTab.ownerOnly && !triageState.canTriage) {
        TriageSubTab.ISSUES
    } else {
        requestedSubTab
    }

    LaunchedEffect(testerId, isSignedIn) {
        triageViewModel.setUserContext(userId = testerId, isSignedIn = isSignedIn)
    }

    LaunchedEffect(appId) {
        triageViewModel.selectApp(appId)
    }

    LaunchedEffect(triageState.selectedApp?.id, triageState.selectedApp?.currentBuildVersion) {
        val currentApp = triageState.selectedApp ?: return@LaunchedEffect
        submitViewModel.setAppContext(currentApp.id, currentApp.currentBuildVersion)
        missionsViewModel.selectApp(currentApp.id, currentApp.currentBuildVersion)
    }

    LaunchedEffect(Unit) {
        submitViewModel.eventFlow.collect { event ->
            when (event) {
                is SubmitFeedbackEvent.ShowMessage -> snackbarHostState.showSnackbar(event.msg)
                SubmitFeedbackEvent.SubmissionSuccess -> {
                    selectedSubTabName = TriageSubTab.ISSUES.name
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        triageViewModel.eventFlow.collect { event ->
            when (event) {
                is TriageUiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.msg)
            }
        }
    }

    LaunchedEffect(Unit) {
        missionsViewModel.eventFlow.collect { event ->
            when (event) {
                is MissionUiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.msg)
            }
        }
    }

    val currentApp = triageState.selectedApp
    val bestStreak = triageState.enrollmentsForApp.maxOfOrNull { it.currentStreak } ?: 0

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isCommandCenter = maxWidth >= 900.dp

        Scaffold(
            topBar = {
                if (!isCommandCenter) {
                    BgTopBar(
                        title = stringResource(if (triageState.canTriage || currentApp == null) Res.string.nav_dev_hub else Res.string.triage_title_tester),
                        actions = {
                            if (triageState.canTriage && currentApp != null) {
                                BgIconButton(BgIcons.Edit, stringResource(Res.string.hub_tool_edit), { onEditCampaign(currentApp.id) })
                                BgIconButton(BgIcons.Document, stringResource(Res.string.hub_tool_packet), { onOpenProductionPacket(currentApp.id) })
                            }
                        }
                    )
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            if (currentApp == null) {
                PullToRefresh(Modifier.fillMaxSize().padding(innerPadding)) {
                    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
                        EmptyOrSignedOutTriageState(
                            isSignedIn = isSignedIn,
                            onNavigateToAccount = onNavigateToAccount,
                            onNavigateToDiscovery = onNavigateToDiscovery,
                            onPublishNewApp = onPublishNewApp
                        )
                    }
                }
            } else if (isCommandCenter) {
                // =====================================================================
                // WEB / WIDE-SCREEN DEVELOPER COMMAND CENTER (2-PANE WORKSPACE)
                // =====================================================================
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    DesktopAppSwitcherPanel(
                        selectedApp = currentApp,
                        ownedApps = triageState.ownedApps,
                        enrolledApps = triageState.enrolledApps,
                        pastTests = triageState.pastTests,
                        onSelectApp = { triageViewModel.selectApp(it) },
                        onPublishNewApp = onPublishNewApp
                    )

                    VerticalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 24.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CommandCenterHeader(
                            app = currentApp,
                            canTriage = triageState.canTriage,
                            onEditCampaign = { onEditCampaign(currentApp.id) },
                            onOpenProductionPacket = { onOpenProductionPacket(currentApp.id) }
                        )

                        SubTabRow(
                            activeSubTab = activeSubTab,
                            canTriage = triageState.canTriage,
                            issuesCount = triageState.items.size,
                            missionsCount = missionState.missions.size,
                            onSelectTab = { selectedSubTabName = it.name }
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                        PullToRefresh(Modifier.weight(1f).fillMaxWidth(), enabled = activeSubTab != TriageSubTab.REPORT) {
                            when (activeSubTab) {
                                TriageSubTab.OVERVIEW -> {
                                    DeveloperOverviewTab(
                                        app = currentApp,
                                        items = triageState.items,
                                        missions = missionState.missions,
                                        enrolledCount = maxOf(currentApp.activeTestersCount, triageState.enrollmentsForApp.size),
                                        bestStreak = bestStreak,
                                        onAddMissionClick = { selectedSubTabName = TriageSubTab.MISSIONS.name },
                                        onEditCampaignClick = { onEditCampaign(currentApp.id) },
                                        onOpenPacketClick = { onOpenProductionPacket(currentApp.id) },
                                        onPurchaseBoost = { boost -> triageViewModel.purchaseAppBoost(boost) },
                                        onStatusChange = { id, st -> triageViewModel.updateStatus(id, st) },
                                        onOpenBoard = { selectedSubTabName = TriageSubTab.ISSUES.name },
                                        onInspectIssue = { item ->
                                            triageViewModel.selectItem(item)
                                            selectedSubTabName = TriageSubTab.ISSUES.name
                                        }
                                    )
                                }

                                TriageSubTab.ISSUES -> {
                                    DesktopTriageWorkspace(
                                        currentApp = currentApp,
                                        items = triageState.items,
                                        selectedItem = triageState.selectedItem,
                                        canTriage = triageState.canTriage,
                                        onStatusChange = { id, st -> triageViewModel.updateStatus(id, st) },
                                        onUpvote = { id -> triageViewModel.upvote(id) },
                                        onSelectItem = { item -> triageViewModel.selectItem(item) },
                                        onOpenMediaUrl = { url -> platformVerifier.openExternalUrl(url) },
                                        onOpenDeveloperProfile = onOpenDeveloperProfile
                                    )
                                }

                                TriageSubTab.MISSIONS -> {
                                    QaMissionsStudio(
                                        isWide = true,
                                        app = currentApp,
                                        missionState = missionState,
                                        missionsViewModel = missionsViewModel
                                    )
                                }

                                TriageSubTab.REPORT -> {
                                    ReportBugTabContent(
                                        isSignedIn = isSignedIn,
                                        submitViewModel = submitViewModel,
                                        submitState = submitState,
                                        testerId = testerId,
                                        testerUsername = testerUsername,
                                        onNavigateToAccount = onNavigateToAccount
                                    )
                                }

                                TriageSubTab.HEALTH -> {
                                    HealthTabContent(
                                        app = currentApp,
                                        bestStreak = bestStreak,
                                        enrolledCount = maxOf(currentApp.activeTestersCount, triageState.enrollmentsForApp.size),
                                        enrollments = triageState.enrollmentsForApp,
                                        feedbackItems = triageState.items,
                                        onShowMessage = { msg ->
                                            // surface via snackbar
                                            triageViewModel.emitInfoMessage(msg)
                                        },
                                        onOpenProductionPacket = { onOpenProductionPacket(currentApp.id) },
                                        onEditCampaign = { onEditCampaign(currentApp.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // =====================================================================
                // MOBILE / COMPACT LAYOUT
                // =====================================================================
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GroupedAppPickerBar(
                        selectedApp = currentApp,
                        canTriage = triageState.canTriage,
                        ownedApps = triageState.ownedApps,
                        enrolledApps = triageState.enrolledApps,
                        pastTests = triageState.pastTests,
                        onSelectApp = { triageViewModel.selectApp(it) }
                    )

                    SubTabRow(
                        activeSubTab = activeSubTab,
                        canTriage = triageState.canTriage,
                        issuesCount = triageState.items.size,
                        missionsCount = missionState.missions.size,
                        onSelectTab = { selectedSubTabName = it.name }
                    )

                    PullToRefresh(Modifier.weight(1f).fillMaxWidth(), enabled = activeSubTab != TriageSubTab.REPORT) {
                        when (activeSubTab) {
                            TriageSubTab.OVERVIEW -> {
                                DeveloperOverviewTab(
                                    app = currentApp,
                                    items = triageState.items,
                                    missions = missionState.missions,
                                    enrolledCount = maxOf(currentApp.activeTestersCount, triageState.enrollmentsForApp.size),
                                    bestStreak = bestStreak,
                                    onAddMissionClick = { selectedSubTabName = TriageSubTab.MISSIONS.name },
                                    onEditCampaignClick = { onEditCampaign(currentApp.id) },
                                    onOpenPacketClick = { onOpenProductionPacket(currentApp.id) },
                                    onPurchaseBoost = { boost -> triageViewModel.purchaseAppBoost(boost) },
                                    onStatusChange = { id, st -> triageViewModel.updateStatus(id, st) },
                                    onOpenBoard = { selectedSubTabName = TriageSubTab.ISSUES.name },
                                    onInspectIssue = { item ->
                                        triageViewModel.selectItem(item)
                                        selectedSubTabName = TriageSubTab.ISSUES.name
                                    }
                                )
                            }

                            TriageSubTab.ISSUES -> {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    triageState.selectedItem?.let { sel ->
                                        item(key = "selected_issue_${sel.id}") {
                                            SelectedFeedbackDetailCard(
                                                item = sel,
                                                canTriage = triageState.canTriage,
                                                onOpenMediaUrl = { platformVerifier.openExternalUrl(it) },
                                                onStatusChange = { status -> triageViewModel.updateStatus(sel.id, status) },
                                                onClose = { triageViewModel.selectItem(null) },
                                                onOpenDeveloperProfile = onOpenDeveloperProfile
                                            )
                                        }
                                    }

                                    if (!triageState.canTriage) {
                                        item(key = "readonly_notice") {
                                            ReadOnlyNoticeBanner()
                                        }
                                    }

                                    if (triageState.items.isEmpty()) {
                                        item(key = "empty_issues") {
                                            EmptyIssuesCard(currentApp.title)
                                        }
                                    } else {
                                        items(triageState.items, key = { it.id }) { item ->
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                FeedbackItemCard(
                                                    item = item,
                                                    onUpvoteClick = { triageViewModel.upvote(item.id) },
                                                    onCardClick = { triageViewModel.selectItem(item) },
                                                    onAuthorClick = onOpenDeveloperProfile
                                                )
                                                if (triageState.canTriage) {
                                                    val (nextStatus, nextLabel) = when (item.status) {
                                                        FeedbackStatus.OPEN -> FeedbackStatus.IN_PROGRESS to Res.string.hub_btn_confirm
                                                        FeedbackStatus.IN_PROGRESS -> FeedbackStatus.FIXED to Res.string.hub_btn_fixed
                                                        else -> FeedbackStatus.OPEN to Res.string.hub_btn_reopen
                                                    }
                                                    BgButton(
                                                        text = stringResource(nextLabel),
                                                        onClick = { triageViewModel.updateStatus(item.id, nextStatus) },
                                                        modifier = Modifier.fillMaxWidth(),
                                                        style = BgButtonStyle.SECONDARY
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            TriageSubTab.MISSIONS -> {
                                QaMissionsStudio(
                                    isWide = false,
                                    app = currentApp,
                                    missionState = missionState,
                                    missionsViewModel = missionsViewModel
                                )
                            }

                            TriageSubTab.REPORT -> {
                                ReportBugTabContent(
                                    isSignedIn = isSignedIn,
                                    submitViewModel = submitViewModel,
                                    submitState = submitState,
                                    testerId = testerId,
                                    testerUsername = testerUsername,
                                    onNavigateToAccount = onNavigateToAccount
                                )
                            }

                            TriageSubTab.HEALTH -> {
                                HealthTabContent(
                                    app = currentApp,
                                    bestStreak = bestStreak,
                                    enrolledCount = maxOf(currentApp.activeTestersCount, triageState.enrollmentsForApp.size),
                                    enrollments = triageState.enrollmentsForApp,
                                    feedbackItems = triageState.items,
                                    onShowMessage = { msg -> triageViewModel.emitInfoMessage(msg) },
                                    onOpenProductionPacket = { onOpenProductionPacket(currentApp.id) },
                                    onEditCampaign = { onEditCampaign(currentApp.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandCenterHeader(
    app: AppListing,
    canTriage: Boolean,
    onEditCampaign: () -> Unit,
    onOpenProductionPacket: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = app.title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(Res.string.checkin_target_build, app.currentBuildVersion) + ", " + app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (canTriage) {
            BgIconButton(BgIcons.Edit, stringResource(Res.string.hub_tool_edit), onEditCampaign)
            BgIconButton(BgIcons.Document, stringResource(Res.string.hub_tool_packet), onOpenProductionPacket)
        }
    }
}

@Composable
private fun SubTabRow(
    activeSubTab: TriageSubTab,
    canTriage: Boolean,
    issuesCount: Int,
    missionsCount: Int,
    onSelectTab: (TriageSubTab) -> Unit
) {
    val visibleTabs = TriageSubTab.entries.filter { !it.ownerOnly || canTriage }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        visibleTabs.forEach { tab ->
            val displayLabel = when (tab) {
                TriageSubTab.ISSUES -> if (canTriage) stringResource(Res.string.triage_tab_board, issuesCount) else stringResource(Res.string.triage_tab_known_issues, issuesCount)
                TriageSubTab.MISSIONS -> stringResource(Res.string.triage_tab_missions, missionsCount)
                TriageSubTab.OVERVIEW -> stringResource(Res.string.triage_tab_overview)
                TriageSubTab.REPORT -> stringResource(Res.string.triage_tab_report)
                TriageSubTab.HEALTH -> stringResource(Res.string.triage_tab_health)
            }
            BgTab(displayLabel, isSelected = activeSubTab == tab, onClick = { onSelectTab(tab) })
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun EmptyOrSignedOutTriageState(
    isSignedIn: Boolean,
    onNavigateToAccount: () -> Unit,
    onNavigateToDiscovery: () -> Unit,
    onPublishNewApp: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isSignedIn) stringResource(Res.string.triage_empty_hub_title) else stringResource(Res.string.triage_signed_out_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (isSignedIn) {
                    stringResource(Res.string.triage_empty_hub_body)
                } else {
                    stringResource(Res.string.triage_signed_out_body)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BgButton(
                    text = if (isSignedIn) stringResource(Res.string.triage_btn_publish_your_app)
                    else stringResource(Res.string.triage_btn_signin_create),
                    onClick = if (isSignedIn) onPublishNewApp else onNavigateToAccount
                )
                BgButton(stringResource(Res.string.triage_btn_browse_discover), onNavigateToDiscovery, style = BgButtonStyle.SECONDARY)
            }
        }
    }
}
