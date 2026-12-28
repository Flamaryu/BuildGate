package dev.buildgate.app.pages.discovery

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.applisting.repository.AppListingRepository
import dev.buildgate.app.entities.applisting.ui.AppListingCard
import dev.buildgate.app.entities.auth.model.AuthSession
import dev.buildgate.app.entities.enrollment.repository.EnrollmentRepository
import dev.buildgate.app.entities.testerprofile.ui.TesterProfileBadge
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgButtonTone
import dev.buildgate.app.shared.designsystem.BgCard
import dev.buildgate.app.shared.designsystem.BgChunkyButton
import dev.buildgate.app.shared.designsystem.BgGradients
import dev.buildgate.app.shared.designsystem.BgPill
import dev.buildgate.app.shared.designsystem.BgRadius
import dev.buildgate.app.shared.designsystem.LocalBgColors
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
                        BuildGateLogo(size = 34.dp)
                        Column {
                            Text(
                                text = stringResource(Res.string.discover_hub_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold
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
                                .clickable { onOpenDeveloperProfile(profile.username) }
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
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(BgRadius.cardShape)
                        .background(BgGradients.heroPrimary)
                        .border(1.5.dp, Color.White.copy(alpha = 0.22f), BgRadius.cardShape)
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp)
                    ) {
                        val isCompactHero = maxWidth < 540.dp
                        if (isCompactHero) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(
                                        text = if (pendingDailyCount > 0) {
                                            stringResource(Res.string.discover_hero_waiting, pendingDailyCount)
                                        } else {
                                            stringResource(Res.string.discover_hero_complete)
                                        },
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = stringResource(Res.string.discover_hero_karma_pitch),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.92f)
                                    )
                                    BgPill(
                                        text = stringResource(Res.string.discover_hero_ranked_link),
                                        containerColor = Color.White.copy(alpha = 0.18f),
                                        contentColor = Color.White,
                                        onClick = { showKarmaSheet = true },
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    BgChunkyButton(
                                        text = stringResource(Res.string.discover_btn_publish),
                                        leadingEmoji = "🚀",
                                        tone = BgButtonTone.NEUTRAL,
                                        onClick = onOpenPublishWizard,
                                        modifier = Modifier.weight(1f)
                                    )
                                    BgChunkyButton(
                                        text = stringResource(Res.string.discover_btn_run_queue),
                                        leadingEmoji = "▶️",
                                        tone = if (pendingDailyCount > 0) BgButtonTone.KARMA else BgButtonTone.VERIFIED,
                                        onClick = onOpenDailyQueue,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = if (pendingDailyCount > 0) {
                                            stringResource(Res.string.discover_hero_waiting, pendingDailyCount)
                                        } else {
                                            stringResource(Res.string.discover_hero_complete)
                                        },
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = stringResource(Res.string.discover_hero_karma_pitch),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.92f)
                                    )
                                    BgPill(
                                        text = stringResource(Res.string.discover_hero_ranked_link),
                                        containerColor = Color.White.copy(alpha = 0.18f),
                                        contentColor = Color.White,
                                        onClick = { showKarmaSheet = true },
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    BgChunkyButton(
                                        text = stringResource(Res.string.discover_btn_publish),
                                        leadingEmoji = "🚀",
                                        tone = BgButtonTone.NEUTRAL,
                                        onClick = onOpenPublishWizard
                                    )
                                    BgChunkyButton(
                                        text = stringResource(Res.string.discover_btn_run_queue),
                                        leadingEmoji = "▶️",
                                        tone = if (pendingDailyCount > 0) BgButtonTone.KARMA else BgButtonTone.VERIFIED,
                                        onClick = onOpenDailyQueue
                                    )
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
                            label = {
                                Text(
                                    stringResource(Res.string.discover_tab_closed_tests, closedTestListings.size),
                                    fontWeight = if (!showGraduatedTab) FontWeight.ExtraBold else FontWeight.SemiBold
                                )
                            }
                        )
                        FilterChip(
                            selected = showGraduatedTab,
                            onClick = { showGraduatedTab = true },
                            label = {
                                Text(
                                    stringResource(Res.string.discover_tab_live_on_play, graduatedListings.size),
                                    fontWeight = if (showGraduatedTab) FontWeight.ExtraBold else FontWeight.SemiBold
                                )
                            }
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
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            modifier = Modifier.weight(1f)
                        )
                        BgPill(
                            text = if (showGraduatedTab) {
                                stringResource(Res.string.discover_count_graduated, graduatedListings.size)
                            } else {
                                stringResource(Res.string.discover_count_open_total, openCount, closedTestListings.size)
                            }
                        )
                    }
                }
            }

            if (showGraduatedTab) {
                if (graduatedListings.isEmpty()) {
                    item {
                        BgCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = stringResource(Res.string.discover_empty_graduated_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold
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
                            onOpenPlayStore = { platformVerifier.openExternalUrl(app.resolvedPlayStoreUrl) },
                            onDeveloperClick = { handle -> onOpenDeveloperProfile(handle) }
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
                        },
                        onDeveloperClick = { handle ->
                            onOpenDeveloperProfile(handle)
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
    onOpenPlayStore: () -> Unit,
    onDeveloperClick: ((String) -> Unit)? = null
) {
    val bgColors = LocalBgColors.current
    BgCard(
        modifier = Modifier.fillMaxWidth(),
        accentBrush = BgGradients.verifiedMint
    ) {
        Column(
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
                    size = 52.dp,
                    cornerRadius = 14.dp
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = listing.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (listing.ownerUsername.isNotBlank()) {
                            BgPill(
                                text = "@${listing.ownerUsername}",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                onClick = if (onDeveloperClick != null) {
                                    { onDeveloperClick(listing.ownerUsername) }
                                } else null
                            )
                        }
                        Text(
                            text = stringResource(Res.string.discover_graduated_tested_by, listing.category, listing.totalCombinedTesters) +
                                (listing.graduatedDateLabel?.let { stringResource(Res.string.discover_graduated_live_date, it) } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                BgPill(
                    text = if (listing.isPlayVerified) {
                        stringResource(Res.string.discover_graduated_verified_badge)
                    } else {
                        stringResource(Res.string.discover_graduated_badge)
                    },
                    containerColor = bgColors.verifiedContainer,
                    contentColor = bgColors.verified
                )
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
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BgChunkyButton(
                    text = stringResource(Res.string.discover_btn_view_play),
                    tone = BgButtonTone.VERIFIED,
                    onClick = onOpenPlayStore,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = onOpenPlayStore,
                    modifier = Modifier.weight(1f),
                    shape = BgRadius.buttonShape,
                    border = BorderStroke(1.5.dp, bgColors.cardBorder)
                ) {
                    Text(
                        stringResource(Res.string.discover_btn_honest_review),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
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
