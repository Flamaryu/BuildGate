package dev.buildgate.app.pages.discovery

import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import dev.buildgate.app.shared.theme.saveUiPreference
import dev.buildgate.app.shared.theme.loadUiPreference
import dev.buildgate.app.shared.ui.PageSlice
import dev.buildgate.app.shared.ui.PageControls
import dev.buildgate.app.features.refresh.PullToRefresh
import dev.buildgate.app.entities.enrollment.domain.checkInsDue
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.applisting.repository.AppListingRepository
import dev.buildgate.app.entities.auth.model.AuthSession
import dev.buildgate.app.entities.enrollment.repository.EnrollmentRepository
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgAvatar
import dev.buildgate.app.shared.designsystem.BgButton
import dev.buildgate.app.shared.designsystem.BgButtonStyle
import dev.buildgate.app.shared.designsystem.BgEmptyState
import dev.buildgate.app.shared.designsystem.BgHero
import dev.buildgate.app.shared.designsystem.BgSectionHeader
import dev.buildgate.app.shared.designsystem.BgTab
import dev.buildgate.app.shared.designsystem.BgTopBar
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.platform.PlatformVerifier
import dev.buildgate.app.shared.time.BuildGateClock
import dev.buildgate.app.widgets.daystrip.dayStripState
import dev.buildgate.app.widgets.karma.KarmaExplainerSheet
import dev.buildgate.app.widgets.notifications.NotificationBellButton
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@Composable
fun DiscoveryPage(
    appListingRepository: AppListingRepository,
    enrollmentRepository: EnrollmentRepository,
    authSession: AuthSession,
    onOpenCampaign: (String) -> Unit,
    onOpenDailyQueue: () -> Unit,
    onOpenPublishWizard: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenDeveloperProfile: (String) -> Unit = {},
    unreadNotificationCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val listings by appListingRepository.getListings().collectAsState(initial = emptyList())
    val testerId = authSession.user?.id ?: "tester_1"
    val enrollments by enrollmentRepository.getEnrollmentsForTester(testerId).collectAsState(initial = emptyList())
    val todayUtc = BuildGateClock.todayUtcDate()
    val platformVerifier: PlatformVerifier = koinInject()
    val dueTodayCount = checkInsDue(enrollments, listings, todayUtc).size
    val testingApps = remember(listings) {
        listings.filter { !it.isTestOver }.sortedBy { if (it.isRosterFull) 1 else 0 }
    }
    val shippedApps = remember(listings) {
        listings.filter { it.isLive }.sortedByDescending { it.graduatedAtIso ?: it.liveOnPlayAtIso ?: "" }
    }
    // Saved, so coming back from an app returns to the same page of the list.
    var showShipped by rememberSaveable { mutableStateOf(false) }
    var requestedPage by rememberSaveable { mutableIntStateOf(0) }
    var pageSize by remember {
        mutableIntStateOf(loadUiPreference(PAGE_SIZE_KEY)?.toIntOrNull()?.takeIf { it in PageSizes } ?: PageSizes.first())
    }
    val shown = if (showShipped) shippedApps else testingApps
    val slice = PageSlice(shown.size, pageSize, requestedPage)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var showKarmaSheet by remember { mutableStateOf(false) }

    if (showKarmaSheet) {
        KarmaExplainerSheet(
            currentKarma = authSession.profile?.karmaPoints ?: 50,
            onDismiss = { showKarmaSheet = false }
        )
    }

    BoxWithConstraints(modifier) {
        val isPhone = maxWidth < 600.dp
        val columns = when {
            maxWidth < 720.dp -> 1
            maxWidth < 1240.dp -> 2
            else -> 3
        }
        val openApp: (AppListing) -> Unit = { onOpenCampaign(it.packageName) }

        Scaffold(
            topBar = {
                BgTopBar(stringResource(Res.string.nav_discover), contentMaxWidth = DiscoverMaxWidth + SideMargin * 2) {
                    // The sidebar already carries these on a wide screen.
                    if (isPhone) {
                        if (authSession.isLoggedIn) {
                            NotificationBellButton(unreadCount = unreadNotificationCount, onClick = onOpenNotifications)
                        }
                        authSession.profile?.let { profile ->
                            BgAvatar(
                                handle = profile.username,
                                avatarUrl = profile.avatarUrl,
                                size = 40.dp,
                                onClick = { onOpenDeveloperProfile(profile.username) },
                                modifier = Modifier.padding(start = 4.dp, end = 12.dp)
                            )
                        }
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.background
        ) { innerPadding ->
            PullToRefresh(Modifier.fillMaxSize().padding(innerPadding)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = SideMargin, end = SideMargin, top = 4.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    item(key = "hero") {
                        TodayHero(
                            dueTodayCount = dueTodayCount,
                            hasJoinedATest = enrollments.isNotEmpty(),
                            isPhone = isPhone,
                            onOpenDailyQueue = onOpenDailyQueue,
                            onPublish = onOpenPublishWizard,
                            onExplainRanking = { showKarmaSheet = true },
                            modifier = Modifier.widthIn(max = DiscoverMaxWidth)
                        )
                    }

                    item(key = "tabs") {
                        Column(
                            modifier = Modifier.widthIn(max = DiscoverMaxWidth).fillMaxWidth().padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BgTab(stringResource(Res.string.discover_tab_closed_tests, testingApps.size), !showShipped, { showShipped = false; requestedPage = 0 })
                                BgTab(stringResource(Res.string.discover_tab_live_on_play, shippedApps.size), showShipped, { showShipped = true; requestedPage = 0 })
                            }
                            if (showShipped) {
                                BgSectionHeader(
                                    stringResource(Res.string.discover_section_graduated),
                                    supporting = stringResource(Res.string.discover_graduated_policy_note)
                                )
                            } else {
                                BgSectionHeader(
                                    stringResource(Res.string.discover_section_closed),
                                    supporting = stringResource(
                                        Res.string.discover_count_open_total,
                                        testingApps.count { !it.isRosterFull },
                                        testingApps.size
                                    )
                                )
                            }
                        }
                    }

                    if (showShipped && shippedApps.isEmpty()) {
                        item(key = "none-shipped") {
                            BgEmptyState(
                                title = stringResource(Res.string.discover_empty_graduated_title),
                                body = stringResource(Res.string.discover_empty_graduated_body),
                                modifier = Modifier.widthIn(max = DiscoverMaxWidth)
                            )
                        }
                    }

                    items(slice.of(shown).chunked(columns), key = { row -> row.first().id }) { row ->
                        Row(
                            modifier = Modifier.widthIn(max = DiscoverMaxWidth).fillMaxWidth().height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            row.forEach { app ->
                                val cell = Modifier.weight(1f).fillMaxHeight()
                                if (showShipped) {
                                    ShippedAppCard(
                                        listing = app,
                                        onOpenPlayStore = { platformVerifier.openExternalUrl(app.resolvedPlayStoreUrl) },
                                        onOpenDeveloper = onOpenDeveloperProfile,
                                        modifier = cell
                                    )
                                } else {
                                    TestingAppCard(
                                        listing = app,
                                        strip = enrollments.find { it.appId == app.id }?.dayStripState(todayUtc, app.targetDays),
                                        onOpen = { openApp(app) },
                                        onOpenDeveloper = onOpenDeveloperProfile,
                                        modifier = cell
                                    )
                                }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }

                    if (shown.size > PageSizes.first()) {
                        item(key = "pages") {
                            PageControls(
                                slice = slice,
                                sizes = PageSizes,
                                onPage = {
                                    requestedPage = it
                                    // Item 1 is the tabs, so the new page starts at the top of the list.
                                    scope.launch { listState.scrollToItem(1) }
                                },
                                onSize = {
                                    requestedPage = slice.pageAfterResize(it)
                                    pageSize = it
                                    saveUiPreference(PAGE_SIZE_KEY, it.toString())
                                },
                                modifier = Modifier.widthIn(max = DiscoverMaxWidth).padding(top = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Check-ins due come first. With none due, the next useful thing is joining a test or publishing an app. */
@Composable
private fun TodayHero(
    dueTodayCount: Int,
    hasJoinedATest: Boolean,
    isPhone: Boolean,
    onOpenDailyQueue: () -> Unit,
    onPublish: () -> Unit,
    onExplainRanking: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalBgColors.current
    val isDue = dueTodayCount > 0
    val color = when {
        isDue -> colors.today
        hasJoinedATest -> colors.done
        else -> colors.brandBand
    }
    BgHero(color, modifier) {
        Text(
            text = when {
                isDue -> pluralStringResource(Res.plurals.discover_hero_waiting, dueTodayCount, dueTodayCount)
                hasJoinedATest -> stringResource(Res.string.discover_hero_complete)
                else -> stringResource(Res.string.discover_hero_first)
            },
            style = MaterialTheme.typography.displaySmall
        )
        Text(
            text = stringResource(Res.string.discover_hero_karma_pitch),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.widthIn(max = 560.dp)
        )
        val actions: @Composable (Modifier) -> Unit = { buttonModifier ->
            if (isDue) {
                BgButton(stringResource(Res.string.discover_btn_run_queue), onOpenDailyQueue, buttonModifier)
            } else {
                BgButton(stringResource(Res.string.discover_btn_publish), onPublish, buttonModifier)
            }
            BgButton(stringResource(Res.string.discover_hero_ranked_link), onExplainRanking, buttonModifier, BgButtonStyle.SECONDARY)
        }
        if (isPhone) {
            Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { actions(Modifier.fillMaxWidth()) }
        } else {
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { actions(Modifier) }
        }
    }
}

private val DiscoverMaxWidth = 1120.dp

/** The first is the default. */
private val PageSizes = listOf(9, 18, 36)
private const val PAGE_SIZE_KEY = "buildgate_discover_page_size"

/** Matches the inset of the title in the top bar. */
private val SideMargin = 16.dp
