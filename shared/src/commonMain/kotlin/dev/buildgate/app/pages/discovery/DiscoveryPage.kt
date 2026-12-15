package dev.buildgate.app.pages.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import dev.buildgate.app.entities.applisting.repository.AppListingRepository
import dev.buildgate.app.entities.applisting.ui.AppListingCard
import dev.buildgate.app.entities.auth.model.AuthSession
import dev.buildgate.app.entities.enrollment.repository.EnrollmentRepository
import dev.buildgate.app.entities.testerprofile.ui.TesterProfileBadge
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.platform.PlatformVerifier
import dev.buildgate.app.shared.time.BuildGateClock
import dev.buildgate.app.shared.ui.AppIconView
import dev.buildgate.app.shared.ui.BuildGateLogo
import dev.buildgate.app.widgets.karma.KarmaExplainerSheet
import dev.buildgate.app.widgets.notifications.NotificationBellButton
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoveryPage(
    appListingRepository: AppListingRepository,
    enrollmentRepository: EnrollmentRepository,
    authSession: AuthSession,
    onOpenCampaign: (String) -> Unit,
    onOpenDailyQueue: () -> Unit,
    onOpenPublishWizard: () -> Unit,
    onOpenAccount: () -> Unit,
    unreadNotificationCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val listings by appListingRepository.getListings().collectAsState(initial = emptyList())
    val testerId = authSession.user?.id ?: "tester_1"
    val enrollments by enrollmentRepository.getEnrollmentsForTester(testerId).collectAsState(initial = emptyList())
    val todayUtc = BuildGateClock.todayUtcDate()
    val platformVerifier: PlatformVerifier = koinInject()
    val pendingDailyCount = enrollments.count { enr ->
        val listing = listings.find { it.id == enr.appId }
        val target = listing?.targetDays ?: 14
        listing != null && !listing.isGraduated && enr.lastVerifiedUtcDate != todayUtc && enr.currentStreak < target
    }
    val closedTestListings = remember(listings) {
        listings.filter { !it.isGraduated }.sortedBy { if (it.isRosterFull) 1 else 0 }
    }
    val graduatedListings = remember(listings) {
        listings.filter { it.isGraduated }.sortedByDescending { it.graduatedAtIso ?: "" }
    }
    val openCount = closedTestListings.count { !it.isRosterFull }
    var showGraduatedTab by remember { mutableStateOf(false) }
    var showKarmaSheet by remember { mutableStateOf(false) }

    if (showKarmaSheet) {
        KarmaExplainerSheet(
            currentKarma = authSession.profile?.karmaPoints ?: 50,
            onDismiss = { showKarmaSheet = false }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BuildGateLogo(size = 32.dp)
                        Column {
                            Text(
                                text = stringResource(Res.string.discover_hub_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(Res.string.discover_hub_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    if (authSession.isLoggedIn) {
                        NotificationBellButton(
                            unreadCount = unreadNotificationCount,
                            onClick = onOpenNotifications,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }
                    authSession.profile?.let { profile ->
                        TesterProfileBadge(
                            profile = profile,
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .clickable { onOpenAccount() }
                        )
                    }
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        val isCompactHero = maxWidth < 520.dp
                        if (isCompactHero) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = if (pendingDailyCount > 0) {
                                            stringResource(Res.string.discover_hero_waiting, pendingDailyCount)
                                        } else {
                                            stringResource(Res.string.discover_hero_complete)
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = stringResource(Res.string.discover_hero_karma_pitch),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = stringResource(Res.string.discover_hero_ranked_link),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .padding(top = 4.dp)
                                            .clickable { showKarmaSheet = true }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onOpenPublishWizard,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(stringResource(Res.string.discover_btn_publish), maxLines = 1, softWrap = false)
                                    }
                                    Button(
                                        onClick = onOpenDailyQueue,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(stringResource(Res.string.discover_btn_run_queue), maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (pendingDailyCount > 0) {
                                            stringResource(Res.string.discover_hero_waiting, pendingDailyCount)
                                        } else {
                                            stringResource(Res.string.discover_hero_complete)
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = stringResource(Res.string.discover_hero_karma_pitch),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = stringResource(Res.string.discover_hero_ranked_link),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .padding(top = 6.dp)
                                            .clickable { showKarmaSheet = true }
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = onOpenPublishWizard,
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(stringResource(Res.string.discover_btn_publish), maxLines = 1, softWrap = false)
                                    }
                                    Button(
                                        onClick = onOpenDailyQueue,
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(stringResource(Res.string.discover_btn_run_queue), maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !showGraduatedTab,
                            onClick = { showGraduatedTab = false },
                            label = { Text(stringResource(Res.string.discover_tab_closed_tests, closedTestListings.size)) }
                        )
                        FilterChip(
                            selected = showGraduatedTab,
                            onClick = { showGraduatedTab = true },
                            label = { Text(stringResource(Res.string.discover_tab_live_on_play, graduatedListings.size)) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (showGraduatedTab) {
                                stringResource(Res.string.discover_section_graduated)
                            } else {
                                stringResource(Res.string.discover_section_closed)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (showGraduatedTab) {
                                stringResource(Res.string.discover_count_graduated, graduatedListings.size)
                            } else {
                                stringResource(Res.string.discover_count_open_total, openCount, closedTestListings.size)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (showGraduatedTab) {
                if (graduatedListings.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(Res.string.discover_empty_graduated_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(Res.string.discover_empty_graduated_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(graduatedListings, key = { it.id }) { app ->
                        GraduatedShowcaseCard(
                            listing = app,
                            onOpenPlayStore = { platformVerifier.openExternalUrl(app.resolvedPlayStoreUrl) }
                        )
                    }
                }
            } else {
                items(closedTestListings, key = { it.id }) { app ->
                    val enrollment = enrollments.find { it.appId == app.id }
                    val isEnrolled = enrollment != null
                    val streakDays = enrollment?.currentStreak ?: 0

                    AppListingCard(
                        listing = app,
                        isEnrolled = isEnrolled,
                        verifiedDaysCount = streakDays,
                        onOptInClick = {
                            onOpenCampaign(app.packageName)
                        },
                        onOpenSessionClick = {
                            onOpenCampaign(app.packageName)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun GraduatedShowcaseCard(
    listing: AppListing,
    onOpenPlayStore: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIconView(
                    iconUrl = listing.iconUrl,
                    title = listing.title,
                    size = 48.dp,
                    cornerRadius = 12.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = listing.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(Res.string.discover_graduated_tested_by, listing.category, listing.totalCombinedTesters) +
                            (listing.graduatedDateLabel?.let { stringResource(Res.string.discover_graduated_live_date, it) } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.tertiaryContainer)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (listing.isPlayVerified) {
                            stringResource(Res.string.discover_graduated_verified_badge)
                        } else {
                            stringResource(Res.string.discover_graduated_badge)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            val blurb = listing.graduationNote?.takeIf { it.isNotBlank() } ?: listing.shortSummary
            if (blurb.isNotBlank()) {
                Text(
                    text = blurb,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenPlayStore,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(Res.string.discover_btn_view_play))
                }
                OutlinedButton(
                    onClick = onOpenPlayStore,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(Res.string.discover_btn_honest_review))
                }
            }
            Text(
                text = stringResource(Res.string.discover_graduated_policy_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
