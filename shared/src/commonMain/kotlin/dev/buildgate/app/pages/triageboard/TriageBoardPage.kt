package dev.buildgate.app.pages.triageboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.applisting.model.AppBoostType
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.feedbackitem.model.FeedbackCategory
import dev.buildgate.app.entities.feedbackitem.model.FeedbackItem
import dev.buildgate.app.entities.feedbackitem.model.FeedbackStatus
import dev.buildgate.app.entities.feedbackitem.ui.FeedbackItemCard
import dev.buildgate.app.entities.testmission.model.TestMission
import dev.buildgate.app.features.managemissions.ManageMissionsViewModel
import dev.buildgate.app.features.managemissions.MissionUiEvent
import dev.buildgate.app.features.managemissions.MissionUiState
import dev.buildgate.app.features.submitfeedback.SubmitFeedbackEvent
import dev.buildgate.app.features.submitfeedback.SubmitFeedbackUiState
import dev.buildgate.app.features.submitfeedback.SubmitFeedbackViewModel
import dev.buildgate.app.features.triagefeedback.TriageFeedbackViewModel
import dev.buildgate.app.features.triagefeedback.TriageUiEvent
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.platform.PlatformVerifier
import dev.buildgate.app.widgets.devicetable.DeviceMetadataTable
import dev.buildgate.app.widgets.kanban.TriageKanbanBoard
import dev.buildgate.app.widgets.retention.RetentionTracker14Day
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

    var selectedSubTabName by rememberSaveable { mutableStateOf(TriageSubTab.ISSUES.name) }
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
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = if (triageState.canTriage) stringResource(Res.string.triage_title_owner) else stringResource(Res.string.triage_title_tester),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = currentApp?.let {
                                        "${it.title} (${it.currentBuildVersion})"
                                    } ?: if (isSignedIn) stringResource(Res.string.triage_sub_select_app) else stringResource(Res.string.triage_sub_signed_out),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        actions = {
                            if (triageState.canTriage && currentApp != null) {
                                TextButton(onClick = { onEditCampaign(currentApp.id) }) {
                                    Text(stringResource(Res.string.triage_action_edit))
                                }
                                OutlinedButton(
                                    onClick = { onOpenProductionPacket(currentApp.id) },
                                    modifier = Modifier.padding(end = 12.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(stringResource(Res.string.triage_action_play_packet))
                                }
                            }
                        }
                    )
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            if (currentApp == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(20.dp)
                ) {
                    EmptyOrSignedOutTriageState(
                        isSignedIn = isSignedIn,
                        onNavigateToAccount = onNavigateToAccount,
                        onNavigateToDiscovery = onNavigateToDiscovery,
                        onPublishNewApp = onPublishNewApp
                    )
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

                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                        onSelectApp = { triageViewModel.selectApp(it) }
                    )

                    SubTabRow(
                        activeSubTab = activeSubTab,
                        canTriage = triageState.canTriage,
                        issuesCount = triageState.items.size,
                        missionsCount = missionState.missions.size,
                        onSelectTab = { selectedSubTabName = it.name }
                    )

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                                                        FeedbackStatus.OPEN -> FeedbackStatus.IN_PROGRESS to "Move to Progress ➔"
                                                        FeedbackStatus.IN_PROGRESS -> FeedbackStatus.FIXED to "Mark Fixed ✅"
                                                        else -> FeedbackStatus.OPEN to "Reopen ↺"
                                                    }
                                                    OutlinedButton(
                                                        onClick = { triageViewModel.updateStatus(item.id, nextStatus) },
                                                        modifier = Modifier.fillMaxWidth(),
                                                        shape = RoundedCornerShape(10.dp)
                                                    ) {
                                                        Text(nextLabel, style = MaterialTheme.typography.labelMedium)
                                                    }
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
private fun DesktopAppSwitcherPanel(
    selectedApp: AppListing,
    ownedApps: List<AppListing>,
    enrolledApps: List<AppListing>,
    onSelectApp: (String) -> Unit,
    onPublishNewApp: () -> Unit
) {
    var isCollapsed by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var publishedExpanded by remember { mutableStateOf(true) }
    var testingExpanded by remember { mutableStateOf(true) }
    var graduatedExpanded by remember { mutableStateOf(false) }

    val activeOwned = remember(ownedApps) { ownedApps.filter { !it.isGraduated } }
    val graduatedOwned = remember(ownedApps) { ownedApps.filter { it.isGraduated } }
    val activeEnrolled = remember(enrolledApps) { enrolledApps.filter { !it.isGraduated } }
    val totalCount = ownedApps.size + activeEnrolled.size

    val q = searchQuery.trim().lowercase()
    val filteredActiveOwned = activeOwned.filter { q.isBlank() || it.title.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
    val filteredGraduatedOwned = graduatedOwned.filter { q.isBlank() || it.title.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
    val filteredTesting = activeEnrolled.filter { q.isBlank() || it.title.lowercase().contains(q) || it.packageName.lowercase().contains(q) }

    if (isCollapsed) {
        Surface(
            modifier = Modifier
                .width(46.dp)
                .fillMaxHeight(),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                        .clickable { isCollapsed = false }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "»",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${activeOwned.size}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        return
    }

    Surface(
        modifier = Modifier
            .width(236.dp)
            .fillMaxHeight(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(Res.string.triage_workspace_header),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .clickable { isCollapsed = true }
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "«",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (totalCount > 4) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(Res.string.triage_filter_apps), style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                if (filteredActiveOwned.isNotEmpty()) {
                    WorkspaceGroupHeader(
                        label = stringResource(Res.string.triage_group_published, filteredActiveOwned.size),
                        expanded = publishedExpanded || q.isNotBlank(),
                        accent = MaterialTheme.colorScheme.primary,
                        onToggle = { publishedExpanded = !publishedExpanded }
                    )
                    if (publishedExpanded || q.isNotBlank()) {
                        filteredActiveOwned.forEach { app ->
                            AppSwitcherTile(
                                app = app,
                                isSelected = app.id == selectedApp.id,
                                roleBadge = stringResource(Res.string.triage_role_owner),
                                onClick = { onSelectApp(app.id) }
                            )
                        }
                    }
                }

                if (filteredTesting.isNotEmpty()) {
                    if (filteredActiveOwned.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    }
                    WorkspaceGroupHeader(
                        label = stringResource(Res.string.triage_group_testing, filteredTesting.size),
                        expanded = testingExpanded || q.isNotBlank(),
                        accent = MaterialTheme.colorScheme.onSurfaceVariant,
                        onToggle = { testingExpanded = !testingExpanded }
                    )
                    if (testingExpanded || q.isNotBlank()) {
                        filteredTesting.forEach { app ->
                            AppSwitcherTile(
                                app = app,
                                isSelected = app.id == selectedApp.id,
                                roleBadge = stringResource(Res.string.triage_role_tester),
                                onClick = { onSelectApp(app.id) }
                            )
                        }
                    }
                }

                if (filteredGraduatedOwned.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    WorkspaceGroupHeader(
                        label = stringResource(Res.string.triage_group_live, filteredGraduatedOwned.size),
                        expanded = graduatedExpanded || q.isNotBlank() || graduatedOwned.any { it.id == selectedApp.id },
                        accent = MaterialTheme.colorScheme.tertiary,
                        onToggle = { graduatedExpanded = !graduatedExpanded }
                    )
                    if (graduatedExpanded || q.isNotBlank() || graduatedOwned.any { it.id == selectedApp.id }) {
                        filteredGraduatedOwned.forEach { app ->
                            AppSwitcherTile(
                                app = app,
                                isSelected = app.id == selectedApp.id,
                                roleBadge = stringResource(Res.string.triage_role_live),
                                onClick = { onSelectApp(app.id) }
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Button(
                    onClick = onPublishNewApp,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(Res.string.triage_btn_publish_new), maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun WorkspaceGroupHeader(
    label: String,
    expanded: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = if (expanded) "▾" else "▸",
            style = MaterialTheme.typography.labelSmall,
            color = accent
        )
    }
}

@Composable
private fun AppSwitcherTile(
    app: AppListing,
    isSelected: Boolean,
    roleBadge: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            dev.buildgate.app.shared.ui.AppIconView(
                iconUrl = app.iconUrl,
                title = app.title,
                size = 28.dp,
                cornerRadius = 7.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = app.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = app.currentBuildVersion,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (app.isGraduated) stringResource(Res.string.discover_graduated_badge) else stringResource(Res.string.triage_slots_count, app.activeTestersCount, app.targetTesters),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = roleBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when (roleBadge) {
                            "Owner" -> MaterialTheme.colorScheme.tertiary
                            "Live" -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        softWrap = false
                    )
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
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = app.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = stringResource(Res.string.triage_header_code, app.currentBuildVersion, app.minVersionCode),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (canTriage) MaterialTheme.colorScheme.tertiaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (canTriage) stringResource(Res.string.triage_badge_owner_access) else stringResource(Res.string.triage_badge_readonly_tester),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (canTriage) MaterialTheme.colorScheme.onTertiaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            val verifyModeLabel = if (app.deepLinkScheme.isNullOrBlank()) stringResource(Res.string.triage_mode_nocode) else stringResource(Res.string.triage_mode_deeplink)
            Text(
                text = "${app.packageName}  •  ${app.category}  •  $verifyModeLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (canTriage) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onEditCampaign,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(Res.string.triage_btn_edit_app))
                }
                Button(
                    onClick = onOpenProductionPacket,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(Res.string.triage_btn_play_packet))
                }
            }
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
            FilterChip(
                selected = activeSubTab == tab,
                onClick = { onSelectTab(tab) },
                label = { Text(displayLabel) }
            )
        }
    }
}

@Composable
private fun DeveloperOverviewTab(
    app: AppListing,
    items: List<FeedbackItem>,
    missions: List<TestMission>,
    enrolledCount: Int,
    bestStreak: Int,
    onAddMissionClick: () -> Unit,
    onEditCampaignClick: () -> Unit,
    onOpenPacketClick: () -> Unit,
    onPurchaseBoost: (AppBoostType) -> Unit,
    onInspectIssue: (FeedbackItem) -> Unit
) {
    val openIssues = items.filter { it.status == FeedbackStatus.OPEN }
    val fixedIssues = items.filter { it.status == FeedbackStatus.FIXED }
    val requiredMissions = missions.count { it.isRequired }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
    ) {
        val isCompactOverview = maxWidth < 640.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // KPI Stat Cards (2x2 grid on mobile, 4-across row on desktop)
            if (isCompactOverview) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KpiStatCard(
                            label = "Active Testers",
                            value = "$enrolledCount / ${app.targetTesters}",
                            subtitle = "Google Play min: 12",
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            label = "Open Bugs",
                            value = "${openIssues.size}",
                            subtitle = "${fixedIssues.size} fixed · ${items.size} total",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KpiStatCard(
                            label = "QA Missions",
                            value = "${missions.size}",
                            subtitle = "$requiredMissions req · ${app.currentBuildVersion}",
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            label = "Best Streak",
                            value = "$bestStreak / ${app.targetDays}d",
                            subtitle = "Verified daily check-ins",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KpiStatCard(
                        label = "Active Testers",
                        value = "$enrolledCount / ${app.targetTesters}",
                        subtitle = "Google Play min: 12",
                        modifier = Modifier.weight(1f)
                    )
                    KpiStatCard(
                        label = "Open Bugs",
                        value = "${openIssues.size}",
                        subtitle = "${fixedIssues.size} fixed · ${items.size} total",
                        modifier = Modifier.weight(1f)
                    )
                    KpiStatCard(
                        label = "QA Missions",
                        value = "${missions.size}",
                        subtitle = "$requiredMissions required for ${app.currentBuildVersion}",
                        modifier = Modifier.weight(1f)
                    )
                    KpiStatCard(
                        label = "Best 14-Day Streak",
                        value = "$bestStreak / ${app.targetDays}d",
                        subtitle = "Verified daily check-ins",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 14-Day Retention Pulse
            RetentionTracker14Day(
                verifiedDaysCount = bestStreak,
                testerName = "$enrolledCount Enrolled Testers · ${app.title}",
                targetDays = app.targetDays
            )

            // Quick Actions Bar (stacked on mobile, horizontal row on desktop)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                if (isCompactOverview) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onAddMissionClick,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("🎯 Manage QA Missions")
                        }
                        OutlinedButton(
                            onClick = onEditCampaignClick,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("✏️ Bump Build / Edit Details")
                        }
                        OutlinedButton(
                            onClick = onOpenPacketClick,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("📦 Export Play Packet")
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(onClick = onAddMissionClick, shape = RoundedCornerShape(12.dp)) {
                            Text("🎯 Manage QA Missions")
                        }
                        OutlinedButton(onClick = onEditCampaignClick, shape = RoundedCornerShape(12.dp)) {
                            Text("✏️ Bump Build / Edit Details")
                        }
                        OutlinedButton(onClick = onOpenPacketClick, shape = RoundedCornerShape(12.dp)) {
                            Text("📦 Export Play Packet")
                        }
                    }
                }
            }

            // Share & Recruit Testers Card (Rich OpenGraph Link + Reddit/Discord Post Template)
            val overviewPlatformVerifier: dev.buildgate.app.shared.platform.PlatformVerifier = koinInject()
            var showDesktopHubTip by remember { mutableStateOf(true) }
            var desktopHubCopyNotice by remember { mutableStateOf(false) }

            if (overviewPlatformVerifier.supportsDeviceVerification && showDesktopHubTip) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "💻 Manage Faster on Desktop",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { showDesktopHubTip = false }) {
                                Text("✕", maxLines = 1, softWrap = false)
                            }
                        }
                        Text(
                            text = "Open buildgatehub.com/hub on your computer to watch 15s bug clips inline, copy bugs as GitHub Issues, and edit QA missions on a full keyboard.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    overviewPlatformVerifier.copyToClipboard("Web Dev Hub URL", "https://buildgatehub.com/hub")
                                    desktopHubCopyNotice = true
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    if (desktopHubCopyNotice) "✅ Copied!" else "🔗 Copy Link",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            val overviewAuthRepo: dev.buildgate.app.entities.auth.repository.AuthRepository = koinInject()
                            val overviewScope = rememberCoroutineScope()
                            Button(
                                onClick = {
                                    overviewScope.launch {
                                        val handoffUrl = overviewAuthRepo.createWebHubHandoffUrl("https://buildgatehub.com/hub")
                                        overviewPlatformVerifier.openExternalUrl(handoffUrl)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("↗ Open Hub", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }

            var shareCopyNotice by remember(app.id) { mutableStateOf<String?>(null) }
            val shareUrl = "https://buildgatehub.com/app/${app.packageName}"
            val slotsOpen = (app.targetTesters - enrolledCount).coerceAtLeast(0)
            val redditDiscordTemplate = buildString {
                appendLine("Looking for Android closed testers for **${app.title}** (${app.targetDays}-day test — $slotsOpen/${app.targetTesters} slots open)!")
                if (app.shortSummary.isNotBlank()) {
                    appendLine()
                    appendLine(app.shortSummary.trim())
                }
                appendLine()
                appendLine("1. Google Group: ${app.googleGroupUrl}")
                appendLine("2. Play Web Opt-In: ${app.playStoreOptInUrl}")
                appendLine("3. Track & earn Karma on BuildGate Hub: $shareUrl")
                appendLine()
                append("Happy to test your app back for 14+ days — drop your links!")
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "📣 Share & Recruit Testers",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Share your rich OpenGraph link on Reddit, Discord, or X: $shareUrl",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                overviewPlatformVerifier.copyToClipboard("Campaign Share Link", shareUrl)
                                shareCopyNotice = "✅ Copied share link: $shareUrl"
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("🔗 Copy Share Link")
                        }
                        Button(
                            onClick = {
                                overviewPlatformVerifier.copyToClipboard("Reddit / Discord Post", redditDiscordTemplate)
                                shareCopyNotice = "✅ Copied ready-to-paste Reddit / Discord recruitment post!"
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("📝 Copy Post Template")
                        }
                    }
                    shareCopyNotice?.let { notice ->
                        Text(
                            text = notice,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Karma Boosts Store (Spend Karma for High-Impact App Boosts)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "⚡ Karma Boosts Store",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Spend earned Karma to accelerate your 12-tester closed test (Balance: ${app.ownerKarmaBalance}⚡)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    AppBoostType.entries.forEach { boost ->
                        val activeBadge = when (boost) {
                            AppBoostType.FEATURED_SPOTLIGHT -> if (app.isFeaturedSpotlight) "ACTIVE" else null
                            AppBoostType.PRIORITY_BOUNTY_POOL -> if (app.priorityBountyRemaining > 0) "${app.priorityBountyRemaining} left" else null
                            AppBoostType.BUILD_RETEST_PING -> if (!app.retestPingUntilIso.isNullOrBlank()) "PINGED" else null
                            AppBoostType.VETERAN_WAVE -> if (!app.veteranWaveUntilIso.isNullOrBlank()) "ACTIVE" else null
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = boost.icon, style = MaterialTheme.typography.titleMedium)
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = boost.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (activeBadge != null) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(MaterialTheme.colorScheme.tertiaryContainer)
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = activeBadge,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = boost.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onPurchaseBoost(boost) },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("-${boost.costKarma}⚡", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Recent Open Issues Preview
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Recent Open Reports (${openIssues.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (openIssues.isEmpty()) {
                        Text(
                            text = "No open bugs right now — your testers' bug reports will appear here for triage.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        openIssues.take(5).forEach { bug ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onInspectIssue(bug) },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = bug.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${bug.category.name} · ${bug.buildVersion} · ${bug.deviceMetadata.model}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "Inspect ➔",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiStatCard(
    label: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun DesktopTriageWorkspace(
    currentApp: AppListing,
    items: List<FeedbackItem>,
    selectedItem: FeedbackItem?,
    canTriage: Boolean,
    onStatusChange: (String, FeedbackStatus) -> Unit,
    onUpvote: (String) -> Unit,
    onSelectItem: (FeedbackItem?) -> Unit,
    onOpenMediaUrl: (String) -> Unit,
    onOpenDeveloperProfile: (String) -> Unit = {}
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!canTriage) {
            ReadOnlyNoticeBanner()
        }

        if (items.isEmpty()) {
            EmptyIssuesCard(currentApp.title)
        } else {
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                TriageKanbanBoard(
                    items = items,
                    canTriage = canTriage,
                    onStatusChange = onStatusChange,
                    onUpvote = onUpvote,
                    onItemSelect = { onSelectItem(it) },
                    onAuthorClick = onOpenDeveloperProfile,
                    modifier = Modifier.weight(1f)
                )

                if (selectedItem != null) {
                    Surface(
                        modifier = Modifier
                            .width(360.dp)
                            .fillMaxHeight(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SelectedFeedbackDetailContent(
                                item = selectedItem,
                                canTriage = canTriage,
                                onOpenMediaUrl = onOpenMediaUrl,
                                onStatusChange = { status -> onStatusChange(selectedItem.id, status) },
                                onClose = { onSelectItem(null) },
                                onOpenDeveloperProfile = onOpenDeveloperProfile
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QaMissionsStudio(
    isWide: Boolean,
    app: AppListing,
    missionState: MissionUiState,
    missionsViewModel: ManageMissionsViewModel
) {
    val appListingRepo: dev.buildgate.app.entities.applisting.repository.AppListingRepository = koinInject()
    val scope = rememberCoroutineScope()
    var aiFocusNotes by remember(app.id) { mutableStateOf("") }
    var isGeneratingMissions by remember(app.id) { mutableStateOf(false) }
    var aiSuggestions by remember(app.id) {
        mutableStateOf<List<dev.buildgate.app.entities.applisting.repository.AiMissionSuggestion>>(emptyList())
    }
    var addedSuggestionTitles by remember(app.id) { mutableStateOf<Set<String>>(emptySet()) }
    var aiError by remember(app.id) { mutableStateOf<String?>(null) }

    val aiGeneratorCard: @Composable () -> Unit = {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(Res.string.missions_ai_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(Res.string.missions_ai_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = aiFocusNotes,
                    onValueChange = { aiFocusNotes = it.take(400) },
                    label = { Text(stringResource(Res.string.missions_ai_focus_label)) },
                    placeholder = { Text(stringResource(Res.string.missions_ai_focus_placeholder)) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Button(
                    onClick = {
                        if (isGeneratingMissions) return@Button
                        isGeneratingMissions = true
                        aiError = null
                        scope.launch {
                            appListingRepo.generateQaMissionsWithAi(
                                appId = app.id,
                                appTitle = app.title,
                                category = app.category,
                                shortSummary = app.shortSummary,
                                buildVersion = app.currentBuildVersion,
                                releaseNotes = aiFocusNotes.trim(),
                                existingMissionTitles = missionState.missions.map { it.title },
                                count = 4
                            ).fold(
                                onSuccess = { res ->
                                    isGeneratingMissions = false
                                    aiSuggestions = res.missions
                                    addedSuggestionTitles = emptySet()
                                },
                                onFailure = { err ->
                                    isGeneratingMissions = false
                                    aiError = err.message ?: "Couldn't generate missions right now."
                                }
                            )
                        }
                    },
                    enabled = !isGeneratingMissions,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = if (isGeneratingMissions) stringResource(Res.string.missions_ai_btn_generating)
                        else stringResource(Res.string.missions_ai_btn_generate),
                        maxLines = 1,
                        softWrap = false
                    )
                }
                if (!aiError.isNullOrBlank()) {
                    Text(
                        text = aiError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (aiSuggestions.isNotEmpty()) {
                    aiSuggestions.forEach { suggestion ->
                        val alreadyAdded = addedSuggestionTitles.contains(suggestion.title)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = (if (suggestion.isRequired) "⭐ " else "• ") + suggestion.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            if (alreadyAdded) return@OutlinedButton
                                            addedSuggestionTitles = addedSuggestionTitles + suggestion.title
                                            scope.launch {
                                                appListingRepo.createMission(
                                                    TestMission(
                                                        id = "",
                                                        appId = app.id,
                                                        buildVersion = app.currentBuildVersion,
                                                        title = suggestion.title,
                                                        instructions = suggestion.instructions,
                                                        isRequired = suggestion.isRequired
                                                    )
                                                )
                                            }
                                        },
                                        enabled = !alreadyAdded,
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = if (alreadyAdded) stringResource(Res.string.missions_ai_btn_added)
                                            else stringResource(Res.string.missions_ai_btn_add),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                Text(
                                    text = suggestion.instructions,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    val remainingToAdd = aiSuggestions.filterNot { addedSuggestionTitles.contains(it.title) }
                    if (remainingToAdd.size > 1) {
                        OutlinedButton(
                            onClick = {
                                addedSuggestionTitles = addedSuggestionTitles + remainingToAdd.map { it.title }
                                scope.launch {
                                    remainingToAdd.forEach { s ->
                                        appListingRepo.createMission(
                                            TestMission(
                                                id = "",
                                                appId = app.id,
                                                buildVersion = app.currentBuildVersion,
                                                title = s.title,
                                                instructions = s.instructions,
                                                isRequired = s.isRequired
                                            )
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(Res.string.missions_ai_btn_add_all), maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }

    if (isWide) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Left: Active Missions List
            Column(
                modifier = Modifier
                    .weight(1.15f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Active QA Missions for ${app.title} (${missionState.missions.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (missionState.missions.isEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "No QA missions yet",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Use the Mission Editor on the right to add concrete test scenarios. Testers see these right inside the Floating QA Overlay.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    missionState.missions.forEach { m ->
                        MissionStudioCard(
                            mission = m,
                            isBeingEdited = missionState.editingMissionId == m.id,
                            onEdit = { missionsViewModel.startEditing(m) },
                            onToggleRequired = { missionsViewModel.toggleMissionRequired(m) },
                            onDelete = { missionsViewModel.deleteMission(m.id) }
                        )
                    }
                }
            }

            // Right: AI Generator + Create / Edit Mission Editor
            Column(
                modifier = Modifier
                    .weight(0.85f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                aiGeneratorCard()
                MissionEditorCard(
                    state = missionState,
                    onTitleChange = { missionsViewModel.onTitleChanged(it) },
                    onBuildVersionChange = { missionsViewModel.onBuildVersionChanged(it) },
                    onInstructionsChange = { missionsViewModel.onInstructionsChanged(it) },
                    onRequiredChange = { missionsViewModel.onRequiredChanged(it) },
                    onSave = { missionsViewModel.saveMission() },
                    onCancelEdit = { missionsViewModel.cancelEditing() }
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            aiGeneratorCard()
            MissionEditorCard(
                state = missionState,
                onTitleChange = { missionsViewModel.onTitleChanged(it) },
                onBuildVersionChange = { missionsViewModel.onBuildVersionChanged(it) },
                onInstructionsChange = { missionsViewModel.onInstructionsChanged(it) },
                onRequiredChange = { missionsViewModel.onRequiredChanged(it) },
                onSave = { missionsViewModel.saveMission() },
                onCancelEdit = { missionsViewModel.cancelEditing() }
            )
            missionState.missions.forEach { m ->
                MissionStudioCard(
                    mission = m,
                    isBeingEdited = missionState.editingMissionId == m.id,
                    onEdit = { missionsViewModel.startEditing(m) },
                    onToggleRequired = { missionsViewModel.toggleMissionRequired(m) },
                    onDelete = { missionsViewModel.deleteMission(m.id) }
                )
            }
        }
    }
}

@Composable
private fun MissionStudioCard(
    mission: TestMission,
    isBeingEdited: Boolean,
    onEdit: () -> Unit,
    onToggleRequired: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isBeingEdited) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (isBeingEdited) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = mission.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = mission.buildVersion,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (mission.isRequired) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .clickable(onClick = onToggleRequired)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (mission.isRequired) "Required" else "Optional",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (mission.isRequired) MaterialTheme.colorScheme.onSecondaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Text(
                text = mission.instructions,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            InlineTranslateBlock(
                sourceText = if (mission.instructions.isNotBlank()) "${mission.title}\n${mission.instructions}" else mission.title,
                appId = mission.appId
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onToggleRequired) {
                    Text(if (mission.isRequired) "Set Optional" else "Set Required")
                }
                TextButton(onClick = onEdit) {
                    Text(if (isBeingEdited) "Editing..." else "✏️ Edit")
                }
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("🗑️ Delete")
                }
            }
        }
    }
}

@Composable
private fun MissionEditorCard(
    state: MissionUiState,
    onTitleChange: (String) -> Unit,
    onBuildVersionChange: (String) -> Unit,
    onInstructionsChange: (String) -> Unit,
    onRequiredChange: (Boolean) -> Unit,
    onSave: () -> Unit,
    onCancelEdit: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (state.isEditing) "✏️ Edit QA Mission" else "🎯 New QA Mission",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (state.isEditing) {
                    TextButton(onClick = onCancelEdit) {
                        Text("Cancel Edit")
                    }
                }
            }

            OutlinedTextField(
                value = state.newTitle,
                onValueChange = onTitleChange,
                label = { Text("Mission Title (min 3 chars)") },
                placeholder = { Text("e.g. Complete Tutorial & Test Pause Recovery") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            OutlinedTextField(
                value = state.newBuildVersion,
                onValueChange = onBuildVersionChange,
                label = { Text("Target Build Version") },
                placeholder = { Text("e.g. v1.3.0") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            OutlinedTextField(
                value = state.newInstructions,
                onValueChange = onInstructionsChange,
                label = { Text("Step-by-Step Instructions for Testers") },
                placeholder = { Text("Describe exactly what testers should tap, play, or verify...") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Required Mission",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Highlight as priority inside the Floating QA Overlay",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = state.newIsRequired,
                    onCheckedChange = onRequiredChange
                )
            }

            Button(
                onClick = onSave,
                enabled = !state.isSaving,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    when {
                        state.isSaving -> "Saving..."
                        state.isEditing -> "Save Mission Changes"
                        else -> "+ Publish QA Mission"
                    }
                )
            }
        }
    }
}

@Composable
private fun ReportBugTabContent(
    isSignedIn: Boolean,
    submitViewModel: SubmitFeedbackViewModel,
    submitState: SubmitFeedbackUiState,
    testerId: String,
    testerUsername: String,
    onNavigateToAccount: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!isSignedIn) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Sign In to Report a Bug",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Sign in so your bug report earns +25⚡ Bounty Karma when the developer accepts it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onNavigateToAccount, shape = RoundedCornerShape(12.dp)) {
                        Text("Go to Account & Sign In")
                    }
                }
            }
        } else {
            FeedbackComposerSection(
                submitViewModel = submitViewModel,
                submitState = submitState,
                onSubmit = { submitViewModel.submit(testerId, testerUsername) }
            )
        }
    }
}

@Composable
private fun HealthTabContent(
    app: AppListing,
    bestStreak: Int,
    enrolledCount: Int,
    enrollments: List<dev.buildgate.app.entities.enrollment.model.Enrollment>,
    feedbackItems: List<FeedbackItem>,
    onShowMessage: (String) -> Unit,
    onOpenProductionPacket: () -> Unit,
    onEditCampaign: () -> Unit
) {
    val enrollmentRepo: dev.buildgate.app.entities.enrollment.repository.EnrollmentRepository = koinInject()
    val appListingRepo: dev.buildgate.app.entities.applisting.repository.AppListingRepository = koinInject()
    val scope = rememberCoroutineScope()
    var isNudging by remember(app.id) { mutableStateOf(false) }
    var nudgeFeedback by remember(app.id) { mutableStateOf<String?>(null) }
    var isSweepingInactive by remember(app.id) { mutableStateOf(false) }
    var extTelemetry by remember(app.id) {
        mutableStateOf(dev.buildgate.app.entities.enrollment.model.ExternalTelemetrySummary())
    }

    // Auto-sweep 3+ day ghost testers + load anonymous external Deep-Link telemetry
    LaunchedEffect(app.id) {
        extTelemetry = enrollmentRepo.getExternalTelemetry(app.id)
        enrollmentRepo.sweepInactiveEnrollments(app.id).onSuccess { dropped ->
            if (dropped > 0) {
                onShowMessage("🧹 Auto-removed $dropped inactive ghost tester(s) (3+ days silent) and freed their roster slot(s).")
            }
        }
    }
    var externalTestersInput by remember(app.id, app.externalTestersCount) {
        mutableStateOf(if (app.externalTestersCount > 0) app.externalTestersCount.toString() else "")
    }
    var isStartingClock by remember(app.id) { mutableStateOf(false) }
    var clockFeedback by remember(app.id) { mutableStateOf<String?>(null) }
    var showGraduateDialog by remember(app.id) { mutableStateOf(false) }
    var graduatePlayUrl by remember(app.id, app.productionPlayUrl) {
        mutableStateOf(app.resolvedPlayStoreUrl)
    }
    var graduateNote by remember(app.id, app.graduationNote) {
        mutableStateOf(app.graduationNote ?: "")
    }
    var isGraduating by remember(app.id) { mutableStateOf(false) }
    var showEditLaunchNoteDialog by remember(app.id) { mutableStateOf(false) }
    var isSavingLaunchNote by remember(app.id) { mutableStateOf(false) }

    if (showEditLaunchNoteDialog) {
        AlertDialog(
            onDismissRequest = { if (!isSavingLaunchNote) showEditLaunchNoteDialog = false },
            title = { Text(stringResource(Res.string.triage_grad_edit_note_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(Res.string.triage_grad_edit_note_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = graduateNote,
                        onValueChange = { graduateNote = it.take(200) },
                        label = { Text("Optional 1-line launch note") },
                        placeholder = { Text("Now live on Google Play — thanks for testing!") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isSavingLaunchNote) return@Button
                        isSavingLaunchNote = true
                        scope.launch {
                            appListingRepo.updateGraduatedAppNote(
                                appId = app.id,
                                graduationNote = graduateNote.trim()
                            ).fold(
                                onSuccess = {
                                    isSavingLaunchNote = false
                                    showEditLaunchNoteDialog = false
                                    onShowMessage("✅ Launch note updated in Discover → Live on Play!")
                                },
                                onFailure = { err ->
                                    isSavingLaunchNote = false
                                    onShowMessage(err.message ?: "Couldn't update launch note right now.")
                                }
                            )
                        }
                    },
                    enabled = !isSavingLaunchNote
                ) {
                    Text(if (isSavingLaunchNote) stringResource(Res.string.common_saving) else stringResource(Res.string.common_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEditLaunchNoteDialog = false },
                    enabled = !isSavingLaunchNote
                ) {
                    Text(stringResource(Res.string.common_cancel))
                }
            }
        )
    }

    if (showGraduateDialog) {
        AlertDialog(
            onDismissRequest = { if (!isGraduating) showGraduateDialog = false },
            title = { Text(stringResource(Res.string.triage_grad_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(Res.string.triage_grad_dialog_body, app.title),
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = graduatePlayUrl,
                        onValueChange = { graduatePlayUrl = it },
                        label = { Text("Public Google Play URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = graduateNote,
                        onValueChange = { graduateNote = it.take(200) },
                        label = { Text("Optional 1-line launch note") },
                        placeholder = { Text("Now live on Google Play — thanks for testing!") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isGraduating) return@Button
                        isGraduating = true
                        scope.launch {
                            appListingRepo.markAppGraduated(
                                appId = app.id,
                                productionPlayUrl = graduatePlayUrl.trim(),
                                graduationNote = graduateNote.trim()
                            ).fold(
                                onSuccess = { result ->
                                    isGraduating = false
                                    showGraduateDialog = false
                                    val bonusNote = if (result.bonusesAwardedCount > 0) {
                                        " Awarded +${result.totalBonusKarma}⚡ pro-rated bonuses to ${result.bonusesAwardedCount} active tester(s)."
                                    } else ""
                                    val communityNote = if (result.notifiedCommunity > 0) {
                                        " Notified ${result.notifiedCommunity} community member(s)!"
                                    } else ""
                                    onShowMessage("✅ Verified live on Google Play! ${app.title} is now in Live on Play.$bonusNote$communityNote")
                                },
                                onFailure = { err ->
                                    isGraduating = false
                                    onShowMessage(err.message ?: "Couldn't verify app on Google Play right now.")
                                }
                            )
                        }
                    },
                    enabled = !isGraduating
                ) {
                    Text(
                        if (isGraduating) stringResource(Res.string.triage_grad_btn_verifying)
                        else stringResource(Res.string.triage_grad_btn_confirm)
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showGraduateDialog = false },
                    enabled = !isGraduating
                ) {
                    Text(stringResource(Res.string.common_cancel))
                }
            }
        )
    }

    val todayUtc = dev.buildgate.app.shared.time.BuildGateClock.todayUtcDate()
    val activeEnrollments = enrollments.filter {
        it.status == dev.buildgate.app.entities.enrollment.model.EnrollmentStatus.ACTIVE ||
            it.status == dev.buildgate.app.entities.enrollment.model.EnrollmentStatus.COMPLETED
    }
    val completedCount = enrollments.count {
        it.status == dev.buildgate.app.entities.enrollment.model.EnrollmentStatus.COMPLETED
    }.coerceAtLeast(app.completedTestersCount)
    val verifiedTodayCount = activeEnrollments.count { it.lastVerifiedUtcDate == todayUtc }
    val pendingTodayList = enrollments.filter {
        it.status == dev.buildgate.app.entities.enrollment.model.EnrollmentStatus.ACTIVE &&
            it.lastVerifiedUtcDate != todayUtc
    }
    val atRiskCount = pendingTodayList.count {
        val lastDate = it.lastVerifiedUtcDate
        lastDate == null || lastDate < todayUtc
    }

    val upToDateBuildCount = activeEnrollments.count {
        (it.lastSeenVersionCode ?: 0L) >= app.minVersionCode
    }
    val outdatedBuildCount = activeEnrollments.count {
        val code = it.lastSeenVersionCode
        code != null && code > 0L && code < app.minVersionCode
    }

    val feedbackModels = feedbackItems.map { it.deviceMetadata.model.trim() }.filter { it.isNotBlank() }.distinct()
    val feedbackOs = feedbackItems.map { it.deviceMetadata.osVersion.trim() }.filter { it.isNotBlank() }.distinct()
    val telemetryModelNames = extTelemetry.deviceSpecs.map { it.model.trim() }.filter { it.isNotBlank() }.distinct()
    val telemetryOsNames = extTelemetry.osVersionCounts.map { it.label.trim() }.filter { it.isNotBlank() }.distinct()
    val distinctModels = (telemetryModelNames + feedbackModels).distinct()
    val distinctOs = (telemetryOsNames + feedbackOs).distinct()
    val mergedOsCounts: List<Pair<String, Int>> = buildList {
        val seen = mutableSetOf<String>()
        extTelemetry.osVersionCounts.forEach { item ->
            val label = item.label.trim()
            if (label.isNotBlank()) {
                seen += label.lowercase()
                add(label to item.count)
            }
        }
        feedbackOs.forEach { os ->
            if (seen.add(os.lowercase())) {
                add(os to feedbackItems.count { it.deviceMetadata.osVersion.trim().equals(os, ignoreCase = true) })
            }
        }
    }
    val extraFeedbackOnlyModels = feedbackModels.filter { m ->
        telemetryModelNames.none { it.equals(m, ignoreCase = true) }
    }

    val effectiveExternalCount = maxOf(app.externalTestersCount, extTelemetry.unique14dInstalls)
    val combinedTestersCount = (enrolledCount + effectiveExternalCount).coerceAtLeast(app.totalCombinedTesters)
    val (readinessLabel, readinessSubtitle) = when {
        completedCount >= 12 -> "🏆 Ready for Production" to "12+ testers have completed the full ${app.targetDays}-day closed test!"
        combinedTestersCount >= 16 -> "🟢 Healthy Buffer" to "+${combinedTestersCount - 12} testers above Google Play's 12-tester minimum."
        combinedTestersCount >= 12 -> "🟡 Tight Roster" to "Meets 12-tester minimum, but recruit ${(16 - combinedTestersCount).coerceAtLeast(1)} more for dropout safety."
        else -> "🔴 Below 12 Testers" to "Need ${12 - combinedTestersCount} more active testers (or external testers) to start Google Play's ${app.targetDays}-day clock."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Google Play 12-Tester Readiness Gate + 2x2 KPI Grid + Nudge Button
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Play Store 14-Day Readiness Gate",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = readinessLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Text(
                    text = readinessSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                LinearProgressIndicator(
                    progress = { (combinedTestersCount / app.targetTesters.coerceAtLeast(12).toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HealthStatTile(
                        value = if (effectiveExternalCount > 0) {
                            "$enrolledCount+$effectiveExternalCount / ${app.targetTesters}"
                        } else {
                            "$enrolledCount / ${app.targetTesters}"
                        },
                        label = if (effectiveExternalCount > 0) "BuildGate + External" else "Active Roster",
                        modifier = Modifier.weight(1f)
                    )
                    HealthStatTile(
                        value = "$verifiedTodayCount / ${activeEnrollments.size}",
                        label = "Verified Today",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HealthStatTile(
                        value = "$atRiskCount",
                        label = "Pending / At Risk",
                        modifier = Modifier.weight(1f)
                    )
                    HealthStatTile(
                        value = "$completedCount / 12",
                        label = "${app.targetDays}-Day Graduates",
                        modifier = Modifier.weight(1f)
                    )
                }

                // Play Cohort Clock Control (Warm-Up vs. Synced Safe-to-Uninstall Window)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (app.isCohortClockRunning) {
                            "🟢 Play Cohort Clock Active (${app.targetDays}d)"
                        } else {
                            "🔥 Warm-Up Mode • Play Clock Not Started Yet"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (app.isCohortClockRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    if (app.isCohortClockRunning) {
                        Text(
                            text = buildString {
                                append("Started ${app.cohortStartDateLabel ?: "recently"} • Synced Safe-to-Uninstall Date: ${app.safeUninstallDateLabel ?: "TBD"}")
                                if (effectiveExternalCount > 0) {
                                    append(" • Includes $effectiveExternalCount external tester(s)")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "Early testers earn +10⚡/day right away. The synced ${app.targetDays}-day clock auto-starts at 12 testers — or start it now if you recruited external testers outside BuildGate.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = externalTestersInput,
                                onValueChange = { raw ->
                                    externalTestersInput = raw.filter { it.isDigit() }.take(2)
                                },
                                label = { Text("External testers") },
                                placeholder = { Text("0") },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            Button(
                                onClick = {
                                    if (isStartingClock) return@Button
                                    isStartingClock = true
                                    clockFeedback = null
                                    val extCount = externalTestersInput.toIntOrNull()?.coerceIn(0, 50) ?: 0
                                    scope.launch {
                                        appListingRepo.startPlayCohortClock(app.id, extCount).fold(
                                            onSuccess = {
                                                isStartingClock = false
                                                val msg = "⏱️ Play Cohort Clock started! All enrolled testers have been notified of the synced Safe-to-Uninstall date."
                                                clockFeedback = msg
                                                onShowMessage(msg)
                                            },
                                            onFailure = { err ->
                                                isStartingClock = false
                                                val msg = err.message?.takeIf { it.isNotBlank() }
                                                    ?: "Couldn't start the cohort clock right now. Please try again."
                                                clockFeedback = msg
                                                onShowMessage(msg)
                                            }
                                        )
                                    }
                                },
                                enabled = !isStartingClock,
                                modifier = Modifier.weight(1.2f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(if (isStartingClock) "Starting..." else "▶ Start Clock Now")
                            }
                        }
                        clockFeedback?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        if (isNudging) return@Button
                        isNudging = true
                        nudgeFeedback = null
                        scope.launch {
                            enrollmentRepo.nudgePendingTesters(app.id).fold(
                                onSuccess = { count ->
                                    isNudging = false
                                    val msg = if (count > 0) {
                                        "📣 Nudged $count pending tester(s) for ${app.title}!"
                                    } else {
                                        "✅ All enrolled testers are already verified today!"
                                    }
                                    nudgeFeedback = msg
                                    onShowMessage(msg)
                                },
                                onFailure = { err ->
                                    isNudging = false
                                    val raw = err.message.orEmpty()
                                    val msg = when {
                                        raw.contains("24 hours", ignoreCase = true) ||
                                            raw.contains("already nudged", ignoreCase = true) ->
                                            "⏳ You've already nudged testers today. You can send another reminder after 24 hours."
                                        raw.contains("owner", ignoreCase = true) ->
                                            "Only the app owner can nudge enrolled testers."
                                        raw.contains("Authentication", ignoreCase = true) ->
                                            "Please sign in on the Account tab to nudge testers."
                                        else ->
                                            "Couldn't send reminder right now. Please try again in a moment."
                                    }
                                    nudgeFeedback = msg
                                    onShowMessage(msg)
                                }
                            )
                        }
                    },
                    enabled = !isNudging && pendingTodayList.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        when {
                            isNudging -> "Sending Nudge..."
                            pendingTodayList.isEmpty() -> "✅ All Testers Checked In Today"
                            else -> "📣 Nudge ${pendingTodayList.size} Pending Tester(s) (1×/24h)"
                        }
                    )
                }

                nudgeFeedback?.let { feedbackMsg ->
                    Text(
                        text = feedbackMsg,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                OutlinedButton(
                    onClick = {
                        if (isSweepingInactive) return@OutlinedButton
                        isSweepingInactive = true
                        scope.launch {
                            enrollmentRepo.sweepInactiveEnrollments(app.id).fold(
                                onSuccess = { dropped ->
                                    isSweepingInactive = false
                                    val msg = if (dropped > 0) {
                                        "🧹 Removed $dropped inactive tester(s) (3+ days silent), applied -10⚡ / -0.25★, and freed their slot(s)!"
                                    } else {
                                        "✅ No inactive ghost testers (3+ days silent) to remove."
                                    }
                                    nudgeFeedback = msg
                                    onShowMessage(msg)
                                },
                                onFailure = { err ->
                                    isSweepingInactive = false
                                    onShowMessage(err.message ?: "Couldn't run inactive sweep right now.")
                                }
                            )
                        }
                    },
                    enabled = !isSweepingInactive,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (isSweepingInactive) "Sweeping Inactive Testers..." else "🧹 Sweep Inactive Ghost Testers (3+ Days Silent)")
                }
            }
        }

        // 1b. 🌍 External Tester Telemetry & Home-Screen Auto-Credit (Deep-Link v2)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🌍 External Tester Telemetry",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (app.hasDeepLinkHandshake) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (app.hasDeepLinkHandshake) "Deep-Link Active" else "Optional",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (app.hasDeepLinkHandshake) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                if (app.hasDeepLinkHandshake || extTelemetry.unique14dInstalls > 0) {
                    Text(
                        text = "Anonymous daily pings from non-BuildGate testers (zero PII). BuildGate testers who open your app from their home screen also auto-verify at 60s.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HealthStatTile(
                            value = "${extTelemetry.openedToday}",
                            label = "Opened Today",
                            modifier = Modifier.weight(1f)
                        )
                        HealthStatTile(
                            value = "${extTelemetry.active10sToday}",
                            label = "10s+ Active",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HealthStatTile(
                            value = "${extTelemetry.verified60sToday}",
                            label = "60s+ Verified",
                            modifier = Modifier.weight(1f)
                        )
                        HealthStatTile(
                            value = "${extTelemetry.unique14dInstalls}",
                            label = "14d Unique External",
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Text(
                        text = "Enable the optional Deep-Link Handshake in Edit Campaign to track anonymous external tester opens (0s / 10s+ / 60s+) and auto-verify BuildGate testers when they open your app from their home screen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onEditCampaign,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("🔗 Enable Deep-Link Handshake")
                    }
                }
            }
        }

        // 2. Latest Build Adoption Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "📲 Build Adoption (${app.currentBuildVersion} · min vCode ${app.minVersionCode})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "$upToDateBuildCount on latest build • $outdatedBuildCount on older build • ${(activeEnrollments.size - upToDateBuildCount - outdatedBuildCount).coerceAtLeast(0)} not yet synced",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 3. Unified Hardware & OS Coverage Matrix Card (Deep-Link Heartbeats + Bug Reports)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(Res.string.triage_device_coverage_title, distinctModels.size, distinctOs.size),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (distinctModels.isEmpty() && distinctOs.isEmpty() && extTelemetry.deviceTypeCounts.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.triage_device_coverage_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    if (extTelemetry.deviceTypeCounts.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(Res.string.triage_device_coverage_section_types),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                extTelemetry.deviceTypeCounts.entries
                                    .sortedByDescending { it.value }
                                    .forEach { (typeLabel, typeCount) ->
                                        val icon = when (typeLabel.lowercase()) {
                                            "foldable" -> "📲"
                                            "tablet" -> "📟"
                                            "desktop/tv" -> "🖥️"
                                            else -> "📱"
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                        ) {
                                            Text(
                                                text = "$icon $typeLabel · $typeCount",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                            }
                        }
                    }

                    if (mergedOsCounts.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(Res.string.triage_device_coverage_section_os),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                mergedOsCounts.forEach { (osLabel, count) ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f))
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = if (count > 0) "$osLabel · $count" else osLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (extTelemetry.deviceSpecs.isNotEmpty() || extraFeedbackOnlyModels.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(Res.string.triage_device_coverage_section_models),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                extTelemetry.deviceSpecs.forEach { spec ->
                                    val parts = buildList {
                                        add(spec.model)
                                        if (spec.screenResolution.isNotBlank()) add(spec.screenResolution)
                                        spec.screenDpi?.takeIf { it > 0 }?.let { add("${it}dpi") }
                                        if (spec.count > 1) add("${spec.count}×")
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = parts.joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                extraFeedbackOnlyModels.forEach { model ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = model,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (app.hasDeepLinkHandshake && !app.collectDeviceSpecs) {
                    Text(
                        text = stringResource(Res.string.triage_device_coverage_enable_tip),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // 4. Live Tester Roster Breakdown
        if (enrollments.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "👥 Enrolled Tester Roster (${enrollments.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val sortedRoster = enrollments.sortedWith(
                        compareByDescending<dev.buildgate.app.entities.enrollment.model.Enrollment> {
                            it.status == dev.buildgate.app.entities.enrollment.model.EnrollmentStatus.COMPLETED
                        }.thenByDescending { it.currentStreak }
                    )
                    sortedRoster.forEachIndexed { idx, enr ->
                        val statusTag = when {
                            enr.status == dev.buildgate.app.entities.enrollment.model.EnrollmentStatus.COMPLETED -> "🏆 ${app.targetDays}d Done"
                            enr.status == dev.buildgate.app.entities.enrollment.model.EnrollmentStatus.DROPPED_INACTIVE -> "❌ Removed (Inactive)"
                            enr.status == dev.buildgate.app.entities.enrollment.model.EnrollmentStatus.DROPPED_UNINSTALLED -> "❌ Uninstalled Early"
                            enr.lastVerifiedUtcDate == todayUtc -> "✅ Verified Today"
                            enr.verifiedDaysCount > 0 -> "⏳ Pending Today"
                            else -> "⚠️ Day 0"
                        }
                        val buildTag = enr.lastSeenVersionCode?.let { vc ->
                            if (vc >= app.minVersionCode) "vCode $vc ✓" else "vCode $vc (old)"
                        } ?: "Unverified build"

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${enr.testerDisplayHandle ?: "Tester #${idx + 1}"} • Day ${enr.currentStreak}/${app.targetDays}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = statusTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = buildString {
                                    append(enr.testerTrustLabel)
                                    if (enr.testerCompletedCampaigns > 0) {
                                        append(" • ${enr.testerCompletedCampaigns} closed test(s) completed")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LinearProgressIndicator(
                                progress = { (enr.currentStreak.toFloat() / app.targetDays.coerceAtLeast(1)).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            Text(
                                text = "$buildTag • Last check-in: ${enr.lastVerifiedUtcDate ?: "None yet"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        RetentionTracker14Day(
            verifiedDaysCount = bestStreak,
            testerName = "$enrolledCount Enrolled Testers · ${app.title}",
            targetDays = app.targetDays
        )
        if (app.isGraduated) {
            var showReopenDialog by remember(app.id) { mutableStateOf(false) }
            var reopenBuildVersion by remember(app.id, app.currentBuildVersion) { mutableStateOf(app.currentBuildVersion) }
            var reopenDays by remember(app.id, app.targetDays) { mutableStateOf(app.targetDays) }
            var isReopening by remember(app.id) { mutableStateOf(false) }

            if (showReopenDialog) {
                AlertDialog(
                    onDismissRequest = { if (!isReopening) showReopenDialog = false },
                    title = { Text("🔄 Start New Beta / Update Test?", fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Re-opening ${app.title} puts it back into Discover → Closed Tests so testers can test your new update while keeping all past bugs & QA missions.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            OutlinedTextField(
                                value = reopenBuildVersion,
                                onValueChange = { reopenBuildVersion = it },
                                label = { Text("New Beta Build Version") },
                                placeholder = { Text("e.g. v2.0.0-beta") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(14, 16, 21, 30).forEach { days ->
                                    FilterChip(
                                        selected = reopenDays == days,
                                        onClick = { reopenDays = days },
                                        label = { Text("${days}d") }
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                if (isReopening) return@Button
                                isReopening = true
                                scope.launch {
                                    appListingRepo.reopenAppForBetaTesting(
                                        appId = app.id,
                                        newBuildVersion = reopenBuildVersion.trim(),
                                        targetDays = reopenDays
                                    ).fold(
                                        onSuccess = {
                                            isReopening = false
                                            showReopenDialog = false
                                            onShowMessage("🔄 ${app.title} (${reopenBuildVersion.trim()}) is back open for ${reopenDays}d beta testing!")
                                        },
                                        onFailure = { err ->
                                            isReopening = false
                                            onShowMessage(err.message ?: "Couldn't reopen beta testing right now.")
                                        }
                                    )
                                }
                            },
                            enabled = !isReopening
                        ) {
                            Text(if (isReopening) "Re-opening..." else "Re-open Beta 🔄")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { showReopenDialog = false },
                            enabled = !isReopening
                        ) {
                            Text("Cancel")
                        }
                    }
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (app.isPlayVerified) {
                            "✅ Play-Verified & Live on Google Play (${app.graduatedDateLabel ?: "Graduated"})"
                        } else {
                            "🏆 Approved & Live on Google Play (${app.graduatedDateLabel ?: "Graduated"})"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Text(
                        text = "Removed from active testing queues and spotlighted in Discover → Live on Play.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f)
                    )
                    OutlinedButton(
                        onClick = {
                            graduateNote = app.graduationNote ?: ""
                            showEditLaunchNoteDialog = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(stringResource(Res.string.triage_grad_edit_note_btn))
                    }
                    OutlinedButton(
                        onClick = { showReopenDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("🔄 Re-open for Update / Beta Testing")
                    }
                }
            }
        } else {
            Button(
                onClick = { showGraduateDialog = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
            ) {
                Text("🏆 Mark Approved for Production (Remove from Queue)")
            }
        }
        Button(
            onClick = onOpenProductionPacket,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("📦 Open Google Play Production Access Packet")
        }
        OutlinedButton(
            onClick = onEditCampaign,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("✏️ Edit Campaign, Build Version & Deep-Link Settings")
        }
    }
}

@Composable
private fun HealthStatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ReadOnlyNoticeBanner() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = stringResource(Res.string.triage_readonly_banner),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun EmptyIssuesCard(appTitle: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(Res.string.triage_empty_issues_title, appTitle),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(Res.string.triage_empty_issues_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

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
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!isSignedIn) {
                    Button(onClick = onNavigateToAccount, shape = RoundedCornerShape(12.dp)) {
                        Text(stringResource(Res.string.triage_btn_signin_create))
                    }
                } else {
                    Button(onClick = onPublishNewApp, shape = RoundedCornerShape(12.dp)) {
                        Text(stringResource(Res.string.triage_btn_publish_your_app))
                    }
                }
                OutlinedButton(onClick = onNavigateToDiscovery, shape = RoundedCornerShape(12.dp)) {
                    Text(stringResource(Res.string.triage_btn_browse_discover))
                }
            }
        }
    }
}

@Composable
private fun GroupedAppPickerBar(
    selectedApp: AppListing,
    canTriage: Boolean,
    ownedApps: List<AppListing>,
    enrolledApps: List<AppListing>,
    onSelectApp: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val activeOwned = remember(ownedApps) { ownedApps.filter { !it.isGraduated } }
    val graduatedOwned = remember(ownedApps) { ownedApps.filter { it.isGraduated } }
    val activeEnrolled = remember(enrolledApps) { enrolledApps.filter { !it.isGraduated } }
    val totalScoped = activeOwned.size + activeEnrolled.size + graduatedOwned.size
    val bgColors = dev.buildgate.app.shared.designsystem.LocalBgColors.current

    Box(modifier = Modifier.fillMaxWidth()) {
        dev.buildgate.app.shared.designsystem.BgCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 11.dp),
            onClick = if (totalScoped > 1) ({ expanded = true }) else null
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedApp.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = if (totalScoped > 1) stringResource(Res.string.triage_picker_switch_hint, totalScoped) else selectedApp.packageName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val (badgeLabel, badgeBg, badgeFg) = when {
                    selectedApp.isGraduated && canTriage -> Triple(
                        stringResource(Res.string.triage_picker_badge_graduated),
                        bgColors.verifiedContainer,
                        bgColors.verified
                    )
                    canTriage -> Triple(
                        stringResource(Res.string.triage_picker_badge_owner),
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    else -> Triple(
                        stringResource(Res.string.triage_picker_badge_readonly),
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                dev.buildgate.app.shared.designsystem.BgPill(
                    text = badgeLabel,
                    containerColor = badgeBg,
                    contentColor = badgeFg
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = {
                expanded = false
                searchQuery = ""
            }
        ) {
            if (totalScoped > 5) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text(stringResource(Res.string.triage_picker_filter_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            val q = searchQuery.trim().lowercase()
            val filteredActiveOwned = activeOwned.filter { q.isBlank() || it.title.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
            val filteredEnrolled = activeEnrolled.filter { q.isBlank() || it.title.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
            val filteredGraduatedOwned = graduatedOwned.filter { q.isBlank() || it.title.lowercase().contains(q) || it.packageName.lowercase().contains(q) }

            // 1. My Apps (Currently in Closed Testing / Working On) — Top
            if (filteredActiveOwned.isNotEmpty()) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(Res.string.triage_picker_header_owned, filteredActiveOwned.size),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    },
                    onClick = {},
                    enabled = false
                )
                filteredActiveOwned.forEach { app ->
                    val isSelected = app.id == selectedApp.id
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "🛠️ ${app.title} (${app.currentBuildVersion})" + if (isSelected) "  ✓" else "",
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = {
                            onSelectApp(app.id)
                            expanded = false
                            searchQuery = ""
                        }
                    )
                }
            }

            // 2. Apps I'm Testing — Middle
            if (filteredEnrolled.isNotEmpty()) {
                if (filteredActiveOwned.isNotEmpty()) HorizontalDivider()
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(Res.string.triage_picker_header_testing, filteredEnrolled.size),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    onClick = {},
                    enabled = false
                )
                filteredEnrolled.forEach { app ->
                    val isSelected = app.id == selectedApp.id
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "🧪 ${app.title} (${app.currentBuildVersion})" + if (isSelected) "  ✓" else "",
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = {
                            onSelectApp(app.id)
                            expanded = false
                            searchQuery = ""
                        }
                    )
                }
            }

            // 3. Published Apps (Graduated / Closed to Testing) — Bottom
            if (filteredGraduatedOwned.isNotEmpty()) {
                if (filteredActiveOwned.isNotEmpty() || filteredEnrolled.isNotEmpty()) HorizontalDivider()
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(Res.string.triage_picker_header_graduated, filteredGraduatedOwned.size),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = bgColors.verified
                        )
                    },
                    onClick = {},
                    enabled = false
                )
                filteredGraduatedOwned.forEach { app ->
                    val isSelected = app.id == selectedApp.id
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "🏆 ${app.title} (${app.currentBuildVersion})" + if (isSelected) "  ✓" else "",
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isSelected) bgColors.verified else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = {
                            onSelectApp(app.id)
                            expanded = false
                            searchQuery = ""
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectedFeedbackDetailCard(
    item: FeedbackItem,
    canTriage: Boolean,
    onOpenMediaUrl: (String) -> Unit,
    onStatusChange: (FeedbackStatus) -> Unit,
    onClose: () -> Unit,
    onOpenDeveloperProfile: (String) -> Unit = {}
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SelectedFeedbackDetailContent(
                item = item,
                canTriage = canTriage,
                onOpenMediaUrl = onOpenMediaUrl,
                onStatusChange = onStatusChange,
                onClose = onClose,
                onOpenDeveloperProfile = onOpenDeveloperProfile
            )
        }
    }
}

@Composable
private fun SelectedFeedbackDetailContent(
    item: FeedbackItem,
    canTriage: Boolean,
    onOpenMediaUrl: (String) -> Unit,
    onStatusChange: (FeedbackStatus) -> Unit,
    onClose: () -> Unit,
    onOpenDeveloperProfile: (String) -> Unit = {}
) {
    val detailPlatformVerifier: dev.buildgate.app.shared.platform.PlatformVerifier = koinInject()
    var copiedGithubNotice by remember(item.id) { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Inspecting: ${item.title}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onClose) { Text("Close ✕") }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "${item.category.name} · Build ${item.buildVersion} · By",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "@${item.authorUsername}",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable {
                    if (item.authorUsername.isNotBlank()) onOpenDeveloperProfile(item.authorUsername)
                }
                .padding(horizontal = 4.dp, vertical = 2.dp)
        )
    }

    Text(text = item.description, style = MaterialTheme.typography.bodyMedium)
    InlineTranslateBlock(
        sourceText = "${item.title}\n\n${item.description}",
        appId = item.appId
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item.screenshotUrl?.let { url ->
            OutlinedButton(
                onClick = {
                    if (!detailPlatformVerifier.showInlineMediaLightbox(url, isVideo = false, title = item.title)) {
                        onOpenMediaUrl(url)
                    }
                },
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("📸 Preview Screenshot")
            }
        }
        item.videoClipUrl?.let { url ->
            OutlinedButton(
                onClick = {
                    if (!detailPlatformVerifier.showInlineMediaLightbox(url, isVideo = true, title = item.title)) {
                        onOpenMediaUrl(url)
                    }
                },
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("🎥 Play 15s Clip")
            }
        }
        OutlinedButton(
            onClick = {
                val md = buildString {
                    appendLine("### [${item.category.name}] ${item.title}")
                    appendLine()
                    appendLine(item.description)
                    appendLine()
                    appendLine("| Field | Value |")
                    appendLine("| :--- | :--- |")
                    appendLine("| **Build Version** | `${item.buildVersion}` |")
                    appendLine("| **Status** | `${item.status.name}` |")
                    appendLine("| **Reporter** | ${item.authorUsername} |")
                    appendLine("| **Device** | ${item.deviceMetadata.model} |")
                    appendLine("| **Android / OS** | ${item.deviceMetadata.osVersion} |")
                    appendLine("| **Screen** | ${item.deviceMetadata.screenResolution} (${item.deviceMetadata.aspectRatio}) |")
                    item.screenshotUrl?.let { appendLine("| **Screenshot** | [View Screenshot]($it) |") }
                    item.videoClipUrl?.let { appendLine("| **15s Screen Clip** | [Watch Clip]($it) |") }
                    appendLine()
                    append("_Captured via BuildGate Hub QA Pipeline_")
                }
                detailPlatformVerifier.copyToClipboard("GitHub Issue Markdown", md)
                copiedGithubNotice = true
            },
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(if (copiedGithubNotice) "✅ Copied Issue MD" else "📋 Copy as GitHub Issue")
        }
    }

    DeviceMetadataTable(metadata = item.deviceMetadata)

    if (canTriage) {
        Text(
            text = "Triage Status",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FeedbackStatus.entries.forEach { st ->
                FilterChip(
                    selected = item.status == st,
                    onClick = { onStatusChange(st) },
                    label = { Text(st.name) }
                )
            }
        }
    }

    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
    FeedbackRepliesThread(
        feedbackId = item.id,
        canModerateAll = canTriage,
        onOpenDeveloperProfile = onOpenDeveloperProfile
    )
}

@Composable
private fun FeedbackRepliesThread(
    feedbackId: String,
    canModerateAll: Boolean,
    onOpenDeveloperProfile: (String) -> Unit = {}
) {
    val feedbackRepo: dev.buildgate.app.entities.feedbackitem.repository.FeedbackRepository = koinInject()
    val authRepo: dev.buildgate.app.entities.auth.repository.AuthRepository = koinInject()
    val authSession by authRepo.getAuthSession().collectAsState(
        initial = dev.buildgate.app.entities.auth.model.AuthSession()
    )
    val comments by remember(feedbackId) {
        feedbackRepo.getCommentsForFeedback(feedbackId)
    }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var replyDraft by remember(feedbackId) { mutableStateOf("") }
    var replyingTo by remember(feedbackId) {
        mutableStateOf<dev.buildgate.app.entities.feedbackitem.model.FeedbackComment?>(null)
    }
    var isSending by remember(feedbackId) { mutableStateOf(false) }
    var statusBanner by remember(feedbackId) { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "💬 Replies (${comments.size})",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold
        )

        if (comments.isEmpty()) {
            Text(
                text = "No replies yet. Ask a follow-up question or confirm a fix below.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            comments.forEach { comment ->
                val canDelete = canModerateAll || comment.authorId == authSession.user?.id
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f))
                        .padding(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "@${comment.authorUsername}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            if (comment.authorUsername.isNotBlank()) {
                                                onOpenDeveloperProfile(comment.authorUsername)
                                            }
                                        }
                                        .padding(vertical = 1.dp)
                                )
                                comment.replyToUsername?.takeIf { it.isNotBlank() }?.let { targetName ->
                                    Text(
                                        text = "↩ Replying to @$targetName",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (authSession.isLoggedIn && comment.authorId != authSession.user?.id) {
                                    TextButton(
                                        onClick = { replyingTo = comment }
                                    ) {
                                        Text("↩ Reply", style = MaterialTheme.typography.labelSmall)
                                    }
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                feedbackRepo.flagComment(comment.id).onSuccess {
                                                    statusBanner = "Comment reported and hidden."
                                                }
                                            }
                                        }
                                    ) {
                                        Text("🚩", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                if (canDelete) {
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                feedbackRepo.deleteComment(comment.id)
                                            }
                                        }
                                    ) {
                                        Text(
                                            "Delete",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = comment.body,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        InlineTranslateBlock(
                            sourceText = comment.body,
                            appId = null
                        )
                    }
                }
            }
        }

        statusBanner?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (authSession.isLoggedIn) {
            replyingTo?.let { target ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "↩ Replying to @${target.authorUsername}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    TextButton(onClick = { replyingTo = null }) {
                        Text("✕", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = replyDraft,
                    onValueChange = { replyDraft = it },
                    placeholder = {
                        Text(
                            replyingTo?.let { "Reply to @${it.authorUsername}..." }
                                ?: "Write a quick reply..."
                        )
                    },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
                Button(
                    onClick = {
                        val text = replyDraft.trim()
                        if (text.isBlank() || isSending) return@Button
                        val target = replyingTo
                        isSending = true
                        statusBanner = null
                        scope.launch {
                            feedbackRepo.addComment(
                                feedbackId = feedbackId,
                                body = text,
                                replyToCommentId = target?.id,
                                replyToUserId = target?.authorId
                            ).fold(
                                onSuccess = {
                                    replyDraft = ""
                                    replyingTo = null
                                    isSending = false
                                },
                                onFailure = { err ->
                                    isSending = false
                                    statusBanner = err.message ?: "Could not post reply"
                                }
                            )
                        }
                    },
                    enabled = replyDraft.isNotBlank() && !isSending,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (isSending) "..." else "Send")
                }
            }
        } else {
            Text(
                text = "Sign in on the Account tab to reply.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FeedbackComposerSection(
    submitViewModel: SubmitFeedbackViewModel,
    submitState: SubmitFeedbackUiState,
    onSubmit: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Log Bug or UX Friction (+25⚡ Bounty When Triaged)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FeedbackCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = submitState.category == cat,
                        onClick = { submitViewModel.onCategoryChanged(cat) },
                        label = { Text(cat.name.replace("_", " ")) }
                    )
                }
            }

            if (submitState.attachedScreenshotBytes != null || submitState.attachedVideoBytes != null) {
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (submitState.attachedScreenshotBytes != null) {
                            "📸 Overlay Screenshot Ready (${submitState.attachedScreenshotBytes.size / 1024} KB)"
                        } else {
                            "🎥 Overlay ${(submitState.attachedMediaDurationMs ?: 5000) / 1000}s Clip Ready"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    TextButton(onClick = { submitViewModel.clearAttachments() }) {
                        Text("Remove")
                    }
                }
            }

            OutlinedTextField(
                value = submitState.title,
                onValueChange = { submitViewModel.onTitleChanged(it) },
                label = { Text("Issue Title") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            OutlinedTextField(
                value = submitState.description,
                onValueChange = { submitViewModel.onDescriptionChanged(it) },
                label = { Text("Reproduction Steps / Expected vs Actual") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                shape = RoundedCornerShape(12.dp)
            )

            submitState.capturedSpecs?.let { specs ->
                Text(
                    text = "📱 Auto-attached Specs: ${specs.model} (${specs.screenResolution})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Button(
                onClick = onSubmit,
                enabled = !submitState.isSubmitting,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (submitState.isSubmitting) "Uploading..." else "Submit Report with Hardware Specs")
            }
        }
    }
}

@Composable
private fun InlineTranslateBlock(
    sourceText: String,
    appId: String? = null
) {
    if (sourceText.isBlank()) return
    val appListingRepo: dev.buildgate.app.entities.applisting.repository.AppListingRepository = koinInject()
    val scope = rememberCoroutineScope()
    val targetLang = dev.buildgate.app.shared.i18n.BuildGateLanguagePreferences.effectiveLanguageCode()
    var translatedText by remember(sourceText, targetLang) { mutableStateOf<String?>(null) }
    var isVisible by remember(sourceText, targetLang) { mutableStateOf(false) }
    var isLoading by remember(sourceText, targetLang) { mutableStateOf(false) }
    var errorMsg by remember(sourceText, targetLang) { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(
            onClick = {
                if (isLoading) return@TextButton
                if (translatedText != null) {
                    isVisible = !isVisible
                    return@TextButton
                }
                isLoading = true
                errorMsg = null
                scope.launch {
                    appListingRepo.translateText(
                        text = sourceText,
                        targetLang = targetLang,
                        appId = appId
                    ).fold(
                        onSuccess = { out ->
                            isLoading = false
                            translatedText = out
                            isVisible = true
                        },
                        onFailure = { err ->
                            isLoading = false
                            errorMsg = err.message ?: "Translation unavailable right now."
                        }
                    )
                }
            },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 0.dp)
        ) {
            Text(
                text = when {
                    isLoading -> stringResource(Res.string.translate_btn_loading)
                    isVisible && translatedText != null -> stringResource(Res.string.translate_btn_hide)
                    else -> stringResource(Res.string.translate_btn)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (isVisible && !translatedText.isNullOrBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(Res.string.translate_badge, targetLang.uppercase()),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = translatedText!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        if (!errorMsg.isNullOrBlank()) {
            Text(
                text = errorMsg!!,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
