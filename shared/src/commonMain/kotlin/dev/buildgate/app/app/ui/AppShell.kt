package dev.buildgate.app.app.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import dev.buildgate.app.app.di.appModule
import dev.buildgate.app.app.navigation.BuildGateRoute
import dev.buildgate.app.app.navigation.DeepLinkRouter
import dev.buildgate.app.app.navigation.IncomingDeepLink
import dev.buildgate.app.app.navigation.TopLevelTab
import dev.buildgate.app.app.navigation.getInitialBrowserRouteHash
import dev.buildgate.app.app.navigation.syncBrowserRouteHash
import dev.buildgate.app.entities.applisting.repository.AppListingRepository
import dev.buildgate.app.entities.auth.repository.AuthRepository
import dev.buildgate.app.entities.enrollment.repository.EnrollmentRepository
import dev.buildgate.app.entities.feedbackitem.repository.FeedbackRepository
import dev.buildgate.app.shared.session.QaMediaCaptureBus
import dev.buildgate.app.features.auth.AuthViewModel
import dev.buildgate.app.features.managemissions.ManageMissionsViewModel
import dev.buildgate.app.features.publishapp.PublishAppViewModel
import dev.buildgate.app.features.submitfeedback.SubmitFeedbackViewModel
import dev.buildgate.app.features.triagefeedback.TriageFeedbackViewModel
import dev.buildgate.app.features.verifysession.VerifySessionViewModel
import dev.buildgate.app.pages.account.AccountPage
import dev.buildgate.app.pages.dailyqueue.DailyQueuePage
import dev.buildgate.app.pages.discovery.DiscoveryPage
import dev.buildgate.app.pages.packet.ProductionPacketPage
import dev.buildgate.app.pages.profile.DeveloperProfilePage
import dev.buildgate.app.pages.publish.PublishAppPage
import dev.buildgate.app.pages.sessionverification.SessionVerificationPage
import dev.buildgate.app.pages.triageboard.TriageBoardPage
import dev.buildgate.app.app.di.koinScopedViewModel
import dev.buildgate.app.shared.designsystem.BgAvatar
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.notifications.DailyQueueReminderPreferences
import dev.buildgate.app.shared.notifications.syncDailyQueueReminder
import dev.buildgate.app.shared.theme.BuildGateTheme
import dev.buildgate.app.shared.theme.BuildGateThemeMode
import dev.buildgate.app.shared.theme.BuildGateThemePreferences
import dev.buildgate.app.shared.time.BuildGateClock
import dev.buildgate.app.shared.ui.BuildGateLogo
import dev.buildgate.app.resources.*
import dev.buildgate.app.widgets.karma.KarmaExplainerSheet
import dev.buildgate.app.widgets.notifications.NotificationBellButton
import dev.buildgate.app.widgets.notifications.NotificationInboxSheet
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.KoinApplication
import org.koin.compose.koinInject

@Composable
fun AppShell() {
    KoinApplication(application = { modules(appModule) }) {
        val themeMode by BuildGateThemePreferences.themeMode.collectAsState()
        val selectedLanguage by dev.buildgate.app.shared.i18n.BuildGateLanguagePreferences.selectedLanguage.collectAsState()
        androidx.compose.runtime.key(selectedLanguage) {
            BuildGateTheme(themeMode = themeMode) {
            val navController = rememberNavController()
            var activeTabName by rememberSaveable { mutableStateOf(TopLevelTab.DISCOVERY.name) }
            var showKarmaSheet by remember { mutableStateOf(false) }
            var showNotificationsSheet by remember { mutableStateOf(false) }
            var isSidebarCollapsed by rememberSaveable { mutableStateOf(false) }
            val activeTab = TopLevelTab.entries.find { it.name == activeTabName } ?: TopLevelTab.DISCOVERY
            val shellScope = rememberCoroutineScope()

            val authViewModel: AuthViewModel = koinScopedViewModel()
            val verifySessionViewModel: VerifySessionViewModel = koinScopedViewModel()
            val triageViewModel: TriageFeedbackViewModel = koinScopedViewModel()
            val submitViewModel: SubmitFeedbackViewModel = koinScopedViewModel()
            val missionsViewModel: ManageMissionsViewModel = koinScopedViewModel()
            val publishAppViewModel: PublishAppViewModel = koinScopedViewModel()

            val appListingRepo: AppListingRepository = koinInject()
            val enrollmentRepo: EnrollmentRepository = koinInject()
            val authRepo: AuthRepository = koinInject()
            val feedbackRepo: FeedbackRepository = koinInject()
            val notificationRepo: dev.buildgate.app.entities.notification.repository.NotificationRepository = koinInject()
            val platformVerifier: dev.buildgate.app.shared.platform.PlatformVerifier = koinInject()

            val authSession by authViewModel.sessionState.collectAsState()
            val notifications by notificationRepo.getNotifications().collectAsState(initial = emptyList())
            val unreadNotificationCount = notifications.count { !it.isRead }
            var seenNotificationIds by remember { mutableStateOf<Set<String>?>(null) }
            var liveBannerNotification by remember {
                mutableStateOf<dev.buildgate.app.entities.notification.model.AppNotification?>(null)
            }

            // On Web (which does not receive Android FCM pushes), show a live top banner for new unread notifications.
            // On Android, FCM handles heads-up/lock-screen alerts so we avoid duplicate pop-ups while keeping the 🔔 bell inbox.
            LaunchedEffect(notifications) {
                if (platformVerifier.supportsDeviceVerification) return@LaunchedEffect
                val currentIds = notifications.map { it.id }.toSet()
                val prev = seenNotificationIds
                if (prev == null) {
                    seenNotificationIds = currentIds
                } else {
                    val newestUnread = notifications.firstOrNull { !it.isRead && it.id !in prev }
                    seenNotificationIds = prev + currentIds
                    if (newestUnread != null) {
                        liveBannerNotification = newestUnread
                        kotlinx.coroutines.delay(5500L)
                        if (liveBannerNotification?.id == newestUnread.id) {
                            liveBannerNotification = null
                        }
                    }
                }
            }
            val allListings by appListingRepo.getListings().collectAsState(initial = emptyList())
            val currentUserId = authSession.user?.id ?: if (authSession.isDemoMode) "tester_1" else ""
            val currentUsername = authSession.profile?.username ?: "Tester"
            val remindersEnabled by DailyQueueReminderPreferences.enabled.collectAsState()
            val userEnrollmentsFlow = remember(currentUserId) { enrollmentRepo.getEnrollmentsForTester(currentUserId) }
            val userEnrollments by userEnrollmentsFlow.collectAsState(initial = emptyList())

            // Keep native Android Daily Queue streak reminder synchronized with remaining apps today
            LaunchedEffect(remindersEnabled, userEnrollments, allListings) {
                val todayUtc = BuildGateClock.todayUtcDate()
                val pendingEnrollments = userEnrollments.filter { enr ->
                    val target = allListings.find { it.id == enr.appId }?.targetDays ?: 14
                    enr.status == dev.buildgate.app.entities.enrollment.model.EnrollmentStatus.ACTIVE &&
                        enr.lastVerifiedUtcDate != todayUtc &&
                        enr.currentStreak < target
                }
                val titles = pendingEnrollments.mapNotNull { enr ->
                    allListings.find { it.id == enr.appId }?.title
                }
                syncDailyQueueReminder(pendingEnrollments.size, titles)
            }

            val incomingLink by DeepLinkRouter.incomingLinks.collectAsState()
            val pendingMediaDraft by QaMediaCaptureBus.pendingDraft.collectAsState()

            // Auto-attach screenshots / 15s clips captured from the Android Floating QA Overlay
            LaunchedEffect(pendingMediaDraft) {
                val draft = pendingMediaDraft ?: return@LaunchedEffect
                submitViewModel.setAppContext(draft.appId, draft.buildVersion, draft.sessionToken)
                if (draft.screenshotBytes != null) {
                    submitViewModel.attachScreenshot(
                        bytes = draft.screenshotBytes,
                        fileName = draft.screenshotFileName ?: "overlay_shot.webp",
                        previewUri = draft.localPreviewUri
                    )
                } else if (draft.videoClipBytes != null) {
                    submitViewModel.attachVideoClip(
                        bytes = draft.videoClipBytes,
                        durationMs = draft.mediaDurationMs ?: 5000,
                        fileName = draft.videoFileName ?: "overlay_clip.mp4",
                        previewUri = draft.localPreviewUri
                    )
                }
                QaMediaCaptureBus.consumeDraft()
            }

            // Ensure the process-wide OverlayActionProcessor is instantiated so Floating QA Overlay
            // bug clips, mission toggles, and "Verify & Next" check-ins always execute on a background scope.
            val overlayProcessor: dev.buildgate.app.shared.session.OverlayActionProcessor = koinInject()
            LaunchedEffect(overlayProcessor) { Unit }

            fun navigateTo(route: BuildGateRoute) {
                activeTabName = when (route) {
                    BuildGateRoute.Discovery -> TopLevelTab.DISCOVERY
                    BuildGateRoute.DailyQueue -> TopLevelTab.DAILY_QUEUE
                    is BuildGateRoute.AppCampaign -> TopLevelTab.DISCOVERY
                    is BuildGateRoute.TriageBoard, is BuildGateRoute.ProductionPacket -> TopLevelTab.TRIAGE_BOARD
                    BuildGateRoute.PublishApp, is BuildGateRoute.EditApp -> TopLevelTab.PUBLISH_APP
                    BuildGateRoute.Account -> TopLevelTab.ACCOUNT
                    is BuildGateRoute.DeveloperProfile -> {
                        if (authSession.isLoggedIn && route.handle.equals(currentUsername, ignoreCase = true)) {
                            TopLevelTab.ACCOUNT
                        } else {
                            activeTab
                        }
                    }
                }.name
                syncBrowserRouteHash(DeepLinkRouter.toWebHash(route))
                navController.navigate(route) {
                    launchSingleTop = true
                }
            }

            val isWebCompanion = !platformVerifier.supportsDeviceVerification
            val orderedTabs = remember(isWebCompanion) {
                if (isWebCompanion) {
                    listOf(
                        TopLevelTab.TRIAGE_BOARD,
                        TopLevelTab.DISCOVERY,
                        TopLevelTab.PUBLISH_APP,
                        TopLevelTab.DAILY_QUEUE,
                        TopLevelTab.ACCOUNT
                    )
                } else {
                    TopLevelTab.entries
                }
            }
            var hasAppliedWebDefaultHub by rememberSaveable { mutableStateOf(false) }

            // Apply initial Web URL hash on first load
            LaunchedEffect(Unit) {
                val initialHash = getInitialBrowserRouteHash()
                if (!initialHash.isNullOrBlank()) {
                    hasAppliedWebDefaultHub = true
                    DeepLinkRouter.dispatchUri(initialHash)
                }
            }

            fun resolveDefaultHubAppId(): String {
                val activeOwnedId = allListings.firstOrNull {
                    it.ownerId.equals(currentUserId, ignoreCase = true) && !it.isGraduated
                }?.id
                if (activeOwnedId != null) return activeOwnedId

                val activeTestingId = userEnrollments.asSequence()
                    .mapNotNull { enr -> allListings.find { it.id == enr.appId && !it.isGraduated } }
                    .firstOrNull()?.id
                if (activeTestingId != null) return activeTestingId

                return allListings.firstOrNull {
                    it.ownerId.equals(currentUserId, ignoreCase = true) && it.isGraduated
                }?.id ?: ""
            }

            // On Web Dev Hub (/hub), default signed-in developers straight into Dev Hub
            LaunchedEffect(isWebCompanion, authSession.isLoggedIn, allListings.size) {
                if (isWebCompanion && authSession.isLoggedIn && !hasAppliedWebDefaultHub) {
                    hasAppliedWebDefaultHub = true
                    navigateTo(BuildGateRoute.TriageBoard(resolveDefaultHubAppId()))
                }
            }

            // React to deep links (Android App Links, custom scheme, OAuth callback, Web URL hash)
            LaunchedEffect(incomingLink) {
                when (val link = incomingLink) {
                    is IncomingDeepLink.Navigate -> {
                        navigateTo(link.route)
                        DeepLinkRouter.consume()
                    }
                    is IncomingDeepLink.VerificationCallback -> {
                        verifySessionViewModel.handleDeepLinkCallbackVerification(link.sessionToken)
                        DeepLinkRouter.consume()
                    }
                    is IncomingDeepLink.AuthCallback -> {
                        authRepo.handleAuthCallbackUri(link.rawUri)
                        DeepLinkRouter.consume()
                    }
                    null -> Unit
                }
            }

            fun onTabSelected(tab: TopLevelTab) {
                when (tab) {
                    TopLevelTab.DISCOVERY -> navigateTo(BuildGateRoute.Discovery)
                    TopLevelTab.DAILY_QUEUE -> navigateTo(BuildGateRoute.DailyQueue)
                    TopLevelTab.TRIAGE_BOARD -> {
                        if (!authSession.isLoggedIn) {
                            navigateTo(BuildGateRoute.TriageBoard(""))
                        } else {
                            navigateTo(BuildGateRoute.TriageBoard(resolveDefaultHubAppId()))
                        }
                    }
                    TopLevelTab.PUBLISH_APP -> navigateTo(BuildGateRoute.PublishApp)
                    TopLevelTab.ACCOUNT -> navigateTo(BuildGateRoute.Account)
                }
            }

            val movableNavHost = remember {
                movableContentOf<Modifier> { contentModifier ->
                    val liveAuthSession by authViewModel.sessionState.collectAsState()
                    val liveUserId = liveAuthSession.user?.id ?: if (liveAuthSession.isDemoMode) "tester_1" else ""
                    val liveUsername = liveAuthSession.profile?.username ?: "Tester"

                    NavHost(
                        navController = navController,
                        startDestination = BuildGateRoute.Discovery,
                        modifier = contentModifier
                    ) {
                        composable<BuildGateRoute.Discovery> {
                            DiscoveryPage(
                                appListingRepository = appListingRepo,
                                enrollmentRepository = enrollmentRepo,
                                authSession = liveAuthSession,
                                onOpenCampaign = { appIdOrPkg ->
                                    navigateTo(BuildGateRoute.AppCampaign(appIdOrPkg))
                                },
                                onOpenDailyQueue = {
                                    navigateTo(BuildGateRoute.DailyQueue)
                                },
                                onOpenPublishWizard = {
                                    navigateTo(BuildGateRoute.PublishApp)
                                },
                                onOpenAccount = {
                                    navigateTo(BuildGateRoute.Account)
                                },
                                onOpenDeveloperProfile = { handle ->
                                    navigateTo(BuildGateRoute.DeveloperProfile(handle))
                                },
                                unreadNotificationCount = unreadNotificationCount,
                                onOpenNotifications = {
                                    shellScope.launch { notificationRepo.refresh() }
                                    showNotificationsSheet = true
                                }
                            )
                        }

                        composable<BuildGateRoute.AppCampaign> { backStackEntry ->
                            val route: BuildGateRoute.AppCampaign = backStackEntry.toRoute()
                            SessionVerificationPage(
                                appId = route.appIdOrPackage,
                                testerId = liveUserId,
                                viewModel = verifySessionViewModel,
                                onNavigateBack = { navigateTo(BuildGateRoute.Discovery) },
                                onOpenTriageBoard = { resolvedAppId ->
                                    navigateTo(BuildGateRoute.TriageBoard(resolvedAppId))
                                },
                                onOpenDeveloperProfile = { handle ->
                                    navigateTo(BuildGateRoute.DeveloperProfile(handle))
                                }
                            )
                        }

                        composable<BuildGateRoute.TriageBoard> { backStackEntry ->
                            val route: BuildGateRoute.TriageBoard = backStackEntry.toRoute()
                            TriageBoardPage(
                                appId = route.appId,
                                triageViewModel = triageViewModel,
                                submitViewModel = submitViewModel,
                                missionsViewModel = missionsViewModel,
                                testerId = liveUserId,
                                testerUsername = liveUsername,
                                isSignedIn = liveAuthSession.isLoggedIn,
                                onOpenProductionPacket = { targetAppId ->
                                    navigateTo(BuildGateRoute.ProductionPacket(targetAppId))
                                },
                                onEditCampaign = { targetAppId ->
                                    navigateTo(BuildGateRoute.EditApp(targetAppId))
                                },
                                onPublishNewApp = {
                                    navigateTo(BuildGateRoute.PublishApp)
                                },
                                onNavigateToAccount = {
                                    navigateTo(BuildGateRoute.Account)
                                },
                                onNavigateToDiscovery = {
                                    navigateTo(BuildGateRoute.Discovery)
                                },
                                onOpenDeveloperProfile = { handle ->
                                    navigateTo(BuildGateRoute.DeveloperProfile(handle))
                                }
                            )
                        }

                        composable<BuildGateRoute.DailyQueue> {
                            DailyQueuePage(
                                testerId = liveUserId,
                                appListingRepository = appListingRepo,
                                enrollmentRepository = enrollmentRepo,
                                verifySessionViewModel = verifySessionViewModel,
                                onOpenTriageForApp = { appId ->
                                    navigateTo(BuildGateRoute.TriageBoard(appId))
                                },
                                onBrowseDiscovery = {
                                    navigateTo(BuildGateRoute.Discovery)
                                },
                                onOpenDeveloperProfile = { handle ->
                                    navigateTo(BuildGateRoute.DeveloperProfile(handle))
                                }
                            )
                        }

                        composable<BuildGateRoute.PublishApp> {
                            PublishAppPage(
                                ownerId = liveUserId,
                                ownerKarma = liveAuthSession.profile?.karmaPoints ?: 50,
                                isSignedIn = liveAuthSession.isLoggedIn,
                                editAppId = null,
                                viewModel = publishAppViewModel,
                                onPublished = { publishedPkg ->
                                    navigateTo(BuildGateRoute.AppCampaign(publishedPkg))
                                },
                                onNavigateToAccount = {
                                    navigateTo(BuildGateRoute.Account)
                                }
                            )
                        }

                        composable<BuildGateRoute.EditApp> { backStackEntry ->
                            val route: BuildGateRoute.EditApp = backStackEntry.toRoute()
                            PublishAppPage(
                                ownerId = liveUserId,
                                ownerKarma = liveAuthSession.profile?.karmaPoints ?: 50,
                                isSignedIn = liveAuthSession.isLoggedIn,
                                editAppId = route.appId,
                                viewModel = publishAppViewModel,
                                onPublished = { _ ->
                                    navigateTo(BuildGateRoute.TriageBoard(route.appId))
                                },
                                onNavigateToAccount = {
                                    navigateTo(BuildGateRoute.Account)
                                }
                            )
                        }

                        composable<BuildGateRoute.ProductionPacket> { backStackEntry ->
                            val route: BuildGateRoute.ProductionPacket = backStackEntry.toRoute()
                            ProductionPacketPage(
                                appId = route.appId,
                                appListingRepository = appListingRepo,
                                enrollmentRepository = enrollmentRepo,
                                feedbackRepository = feedbackRepo,
                                onNavigateBack = {
                                    navigateTo(BuildGateRoute.TriageBoard(route.appId))
                                }
                            )
                        }

                        composable<BuildGateRoute.Account> {
                            AccountPage(
                                viewModel = authViewModel,
                                onOpenDeveloperProfile = { handle ->
                                    navigateTo(BuildGateRoute.DeveloperProfile(handle))
                                }
                            )
                        }

                        composable<BuildGateRoute.DeveloperProfile> { backStackEntry ->
                            val route: BuildGateRoute.DeveloperProfile = backStackEntry.toRoute()
                            DeveloperProfilePage(
                                handleOrId = route.handle,
                                currentUserId = liveUserId,
                                isSignedIn = liveAuthSession.isLoggedIn,
                                appListingRepository = appListingRepo,
                                onNavigateBack = {
                                    if (!navController.popBackStack()) {
                                        navigateTo(BuildGateRoute.Discovery)
                                    }
                                },
                                onOpenCampaign = { pkg ->
                                    navigateTo(BuildGateRoute.AppCampaign(pkg))
                                }
                            )
                        }
                    }
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWideScreen = maxWidth >= 840.dp

                if (isWideScreen) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        DesktopBrandSidebar(
                            activeTab = activeTab,
                            tabs = orderedTabs,
                            isWebCompanion = isWebCompanion,
                            isCollapsed = isSidebarCollapsed,
                            onToggleCollapse = { isSidebarCollapsed = !isSidebarCollapsed },
                            isSignedIn = authSession.isLoggedIn,
                            isDemoMode = authSession.isDemoMode,
                            username = currentUsername,
                            avatarUrl = authSession.profile?.avatarUrl,
                            karmaPoints = authSession.profile?.karmaPoints ?: 0,
                            themeMode = themeMode,
                            onCycleTheme = { BuildGateThemePreferences.cycleThemeMode() },
                            unreadNotificationCount = unreadNotificationCount,
                            onOpenNotifications = {
                                shellScope.launch { notificationRepo.refresh() }
                                showNotificationsSheet = true
                            },
                            onOpenKarmaInfo = { showKarmaSheet = true },
                            onOpenDeveloperProfile = { handle -> navigateTo(BuildGateRoute.DeveloperProfile(handle)) },
                            onOpenPrivacyPolicy = { platformVerifier.openExternalUrl("https://buildgatehub.com/privacy") },
                            onOpenSupportTip = if (!platformVerifier.supportsDeviceVerification) {
                                { platformVerifier.openExternalUrl("https://ko-fi.com/flamaryu") }
                            } else null,
                            onTabSelected = { onTabSelected(it) }
                        )
                        VerticalDivider(
                            color = LocalBgColors.current.cardBorder
                        )
                        movableNavHost(Modifier.weight(1f))
                    }
                } else {
                    Scaffold(
                        bottomBar = {
                            Column {
                                HorizontalDivider(color = LocalBgColors.current.cardBorder, thickness = 1.dp)
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    tonalElevation = 0.dp
                                ) {
                                    orderedTabs.forEach { tab ->
                                        val isSelected = activeTab == tab
                                        val tabLabel = when (tab) {
                                            TopLevelTab.DISCOVERY -> stringResource(Res.string.nav_discover)
                                            TopLevelTab.DAILY_QUEUE -> stringResource(Res.string.nav_queue)
                                            TopLevelTab.TRIAGE_BOARD -> if (isWebCompanion) stringResource(Res.string.nav_dev_hub) else stringResource(Res.string.nav_qa_hub)
                                            TopLevelTab.PUBLISH_APP -> stringResource(Res.string.nav_publish)
                                            TopLevelTab.ACCOUNT -> stringResource(Res.string.nav_account)
                                        }
                                        NavigationBarItem(
                                            selected = isSelected,
                                            onClick = { onTabSelected(tab) },
                                            icon = { Text(tab.icon, style = MaterialTheme.typography.titleMedium) },
                                            label = {
                                                Text(
                                                    text = tabLabel,
                                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                                )
                                            },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        movableNavHost(Modifier.padding(innerPadding))
                    }
                }

                // Live In-App Notification Toast Banner (visible on every tab)
                liveBannerNotification?.let { banner ->
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 16.dp, vertical = 48.dp)
                            .fillMaxWidth()
                            .clickable {
                                liveBannerNotification = null
                                shellScope.launch { notificationRepo.markRead(banner.id) }
                                banner.targetAppId?.takeIf { it.isNotBlank() }?.let { appId ->
                                    navigateTo(BuildGateRoute.TriageBoard(appId))
                                } ?: run { showNotificationsSheet = true }
                            },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        tonalElevation = 6.dp,
                        shadowElevation = 8.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(text = "🔔", style = MaterialTheme.typography.titleMedium)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = banner.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = banner.body,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                    maxLines = 2
                                )
                            }
                            Text(
                                text = stringResource(Res.string.shell_banner_view),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (showKarmaSheet) {
                KarmaExplainerSheet(
                    currentKarma = authSession.profile?.karmaPoints ?: 50,
                    onDismiss = { showKarmaSheet = false }
                )
            }

            if (showNotificationsSheet) {
                NotificationInboxSheet(
                    notifications = notifications,
                    onRefresh = { shellScope.launch { notificationRepo.refresh() } },
                    onMarkAllRead = { shellScope.launch { notificationRepo.markAllRead() } },
                    onOpenNotification = { notif ->
                        shellScope.launch { notificationRepo.markRead(notif.id) }
                        showNotificationsSheet = false
                        notif.targetAppId?.takeIf { it.isNotBlank() }?.let { appId ->
                            navigateTo(BuildGateRoute.TriageBoard(appId))
                        }
                    },
                    onDeleteNotification = { id ->
                        shellScope.launch { notificationRepo.deleteNotification(id) }
                    },
                    onDismiss = { showNotificationsSheet = false }
                )
            }
        }
        }
    }
}

@Composable
private fun DesktopBrandSidebar(
    activeTab: TopLevelTab,
    tabs: List<TopLevelTab> = TopLevelTab.entries,
    isWebCompanion: Boolean = false,
    isCollapsed: Boolean,
    onToggleCollapse: () -> Unit,
    isSignedIn: Boolean,
    isDemoMode: Boolean,
    username: String,
    avatarUrl: String? = null,
    karmaPoints: Int,
    themeMode: BuildGateThemeMode,
    onCycleTheme: () -> Unit,
    unreadNotificationCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
    onOpenKarmaInfo: () -> Unit,
    onOpenDeveloperProfile: (String) -> Unit = {},
    onOpenPrivacyPolicy: () -> Unit,
    onOpenSupportTip: (() -> Unit)? = null,
    onTabSelected: (TopLevelTab) -> Unit
) {
    val sidebarWidth by animateDpAsState(targetValue = if (isCollapsed) 74.dp else 224.dp)

    Surface(
        modifier = Modifier
            .width(sidebarWidth)
            .fillMaxHeight(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isCollapsed) 10.dp else 14.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = if (isCollapsed) Alignment.CenterHorizontally else Alignment.Start
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = if (isCollapsed) Alignment.CenterHorizontally else Alignment.Start
            ) {
                if (isCollapsed) {
                    BuildGateLogo(size = 34.dp)
                    if (isSignedIn) {
                        NotificationBellButton(
                            unreadCount = unreadNotificationCount,
                            onClick = onOpenNotifications
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .clickable(onClick = onToggleCollapse)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "»",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            BuildGateLogo(size = 34.dp)
                            Column {
                                Text(
                                    text = stringResource(Res.string.app_name),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isWebCompanion) stringResource(Res.string.shell_subtitle_web) else stringResource(Res.string.shell_subtitle_mobile),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (isSignedIn) {
                            NotificationBellButton(
                                unreadCount = unreadNotificationCount,
                                onClick = onOpenNotifications
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .clickable(onClick = onToggleCollapse)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "«",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Spacer(modifier = Modifier.height(4.dp))

                tabs.forEach { tab ->
                    val selected = activeTab == tab
                    val label = when {
                        tab == TopLevelTab.TRIAGE_BOARD -> stringResource(Res.string.nav_developer_hub)
                        isWebCompanion && tab == TopLevelTab.DAILY_QUEUE -> stringResource(Res.string.nav_phone_queue)
                        tab == TopLevelTab.DISCOVERY -> stringResource(Res.string.nav_discover)
                        tab == TopLevelTab.DAILY_QUEUE -> stringResource(Res.string.nav_daily_queue)
                        tab == TopLevelTab.PUBLISH_APP -> stringResource(Res.string.nav_publish_app)
                        tab == TopLevelTab.ACCOUNT -> stringResource(Res.string.nav_account)
                        else -> tab.title
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primaryContainer
                                else androidx.compose.ui.graphics.Color.Transparent
                            )
                            .clickable { onTabSelected(tab) }
                            .padding(
                                horizontal = if (isCollapsed) 0.dp else 12.dp,
                                vertical = 11.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (isCollapsed) Arrangement.Center else Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = tab.icon,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        if (!isCollapsed) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = if (isCollapsed) Alignment.CenterHorizontally else Alignment.Start
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                if (isCollapsed) {
                    // Compact icon-only Theme toggle
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .clickable(onClick = onCycleTheme)
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = themeMode.icon, style = MaterialTheme.typography.bodyMedium)
                    }
                    // Compact icon-only Karma / Account trigger
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .clickable { if (isSignedIn) onOpenKarmaInfo() else onTabSelected(TopLevelTab.ACCOUNT) }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isSignedIn) "⚡$karmaPoints" else "👤",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    // Compact icon-only Privacy Policy link
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenPrivacyPolicy)
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "🔒", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (onOpenSupportTip != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onOpenSupportTip)
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "☕", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .clickable(onClick = onCycleTheme)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(Res.string.shell_theme_label, themeMode.icon),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = themeMode.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .clickable {
                                if (isSignedIn) onOpenDeveloperProfile(username)
                                else onTabSelected(TopLevelTab.ACCOUNT)
                            }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isSignedIn) {
                                BgAvatar(
                                    handle = username,
                                    avatarUrl = avatarUrl,
                                    size = 30.dp,
                                    ringWidth = 2.dp
                                )
                            }
                            Text(
                                text = if (isSignedIn) "@$username" else stringResource(Res.string.shell_not_signed_in),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (isDemoMode) stringResource(Res.string.shell_status_demo) else if (isSignedIn) stringResource(Res.string.shell_status_live) else "⚪",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSignedIn && !isDemoMode) LocalBgColors.current.verified
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isSignedIn) stringResource(Res.string.shell_karma_points, karmaPoints) else stringResource(Res.string.shell_click_to_sign_in),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (isSignedIn) {
                                Text(
                                    text = stringResource(Res.string.shell_how_short),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(onClick = onOpenKarmaInfo)
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenPrivacyPolicy)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(Res.string.shell_privacy_policy),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "↗",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (onOpenSupportTip != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onOpenSupportTip)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(Res.string.shell_support_kofi),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "↗",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
