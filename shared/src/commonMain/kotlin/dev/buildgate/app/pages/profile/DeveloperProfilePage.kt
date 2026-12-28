package dev.buildgate.app.pages.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.buildgate.app.app.navigation.DeepLinkRouter
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.applisting.repository.AppListingRepository
import dev.buildgate.app.entities.testerprofile.model.DeveloperProfileLookupResult
import dev.buildgate.app.entities.testerprofile.model.DeveloperShowcaseItem
import dev.buildgate.app.entities.testerprofile.model.PublicDeveloperProfile
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgAvatar
import dev.buildgate.app.shared.designsystem.BgButtonTone
import dev.buildgate.app.shared.designsystem.BgCard
import dev.buildgate.app.shared.designsystem.BgChunkyButton
import dev.buildgate.app.shared.designsystem.BgGradients
import dev.buildgate.app.shared.designsystem.BgNetworkImage
import dev.buildgate.app.shared.designsystem.BgPill
import dev.buildgate.app.shared.designsystem.BgSectionHeader
import dev.buildgate.app.shared.designsystem.BgSpacing
import dev.buildgate.app.shared.designsystem.BgStatTile
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.media.AppIconValidator
import dev.buildgate.app.shared.media.rememberAppIconPicker
import dev.buildgate.app.shared.platform.PlatformVerifier
import dev.buildgate.app.shared.ui.AppIconView
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import kotlin.math.roundToInt

private enum class ProfilePortfolioTab {
    LIVE_ON_PLAY,
    TESTING_NOW,
    EXTERNAL_SHOWCASE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeveloperProfilePage(
    handleOrId: String,
    currentUserId: String,
    isSignedIn: Boolean,
    appListingRepository: AppListingRepository,
    onNavigateBack: () -> Unit,
    onOpenCampaign: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val platformVerifier: PlatformVerifier = koinInject()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val bgColors = LocalBgColors.current

    val allListings by appListingRepository.getListings().collectAsState(initial = emptyList())

    var isLoading by remember(handleOrId) { mutableStateOf(true) }
    var lookup by remember(handleOrId) { mutableStateOf<DeveloperProfileLookupResult?>(null) }
    var refreshTrigger by remember { mutableStateOf(0) }

    var activeTab by remember { mutableStateOf(ProfilePortfolioTab.LIVE_ON_PLAY) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var editingShowcaseItem by remember { mutableStateOf<DeveloperShowcaseItem?>(null) }
    var showShowcaseDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }

    LaunchedEffect(handleOrId, refreshTrigger) {
        isLoading = true
        appListingRepository.getPublicDeveloperProfile(handleOrId).fold(
            onSuccess = { res ->
                lookup = res
                isLoading = false
                val profId = res.profile?.id.orEmpty()
                val owned = allListings.filter { it.ownerId == profId }
                val liveCnt = owned.count { it.isGraduated }
                val testCnt = owned.count { !it.isGraduated }
                activeTab = when {
                    liveCnt > 0 -> ProfilePortfolioTab.LIVE_ON_PLAY
                    testCnt > 0 -> ProfilePortfolioTab.TESTING_NOW
                    res.showcaseItems.isNotEmpty() -> ProfilePortfolioTab.EXTERNAL_SHOWCASE
                    else -> ProfilePortfolioTab.LIVE_ON_PLAY
                }
            },
            onFailure = {
                lookup = DeveloperProfileLookupResult(found = false)
                isLoading = false
            }
        )
    }

    val profile = lookup?.profile
    val isOwner = (lookup?.isOwner == true) || (profile != null && currentUserId.isNotBlank() && profile.id == currentUserId)
    val ownedListings = remember(allListings, profile?.id) {
        val pid = profile?.id.orEmpty()
        if (pid.isBlank()) emptyList() else allListings.filter { it.ownerId == pid }
    }
    val liveApps = remember(ownedListings) { ownedListings.filter { it.isGraduated } }
    val testingApps = remember(ownedListings) { ownedListings.filter { !it.isGraduated } }
    val showcaseItems = lookup?.showcaseItems.orEmpty()

    if (showEditProfileDialog && profile != null) {
        EditDeveloperProfileDialog(
            profile = profile,
            appListingRepository = appListingRepository,
            onDismiss = { showEditProfileDialog = false },
            onSaved = { updated ->
                lookup = updated
                showEditProfileDialog = false
                scope.launch {
                    snackbarHostState.showSnackbar(getString(Res.string.profile_toast_saved))
                }
            },
            onError = { msg ->
                scope.launch { snackbarHostState.showSnackbar(msg) }
            }
        )
    }

    if (showShowcaseDialog && profile != null) {
        UpsertShowcaseItemDialog(
            ownerHandle = profile.username,
            existing = editingShowcaseItem,
            appListingRepository = appListingRepository,
            onDismiss = {
                showShowcaseDialog = false
                editingShowcaseItem = null
            },
            onSaved = {
                showShowcaseDialog = false
                editingShowcaseItem = null
                refreshTrigger++
                scope.launch {
                    snackbarHostState.showSnackbar(getString(Res.string.profile_showcase_saved))
                }
            },
            onError = { msg ->
                scope.launch { snackbarHostState.showSnackbar(msg) }
            }
        )
    }

    if (showReportDialog && profile != null) {
        var reportReason by remember { mutableStateOf("") }
        var isSubmittingReport by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!isSubmittingReport) showReportDialog = false },
            title = { Text(stringResource(Res.string.profile_report_title, profile.username), fontWeight = FontWeight.ExtraBold) },
            text = {
                OutlinedTextField(
                    value = reportReason,
                    onValueChange = { reportReason = it.take(180) },
                    label = { Text(stringResource(Res.string.profile_report_reason_label)) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isSubmittingReport) return@Button
                        isSubmittingReport = true
                        scope.launch {
                            appListingRepository.reportDeveloperProfile(profile.username, reportReason.ifBlank { "Flagged profile" })
                            isSubmittingReport = false
                            showReportDialog = false
                            snackbarHostState.showSnackbar(getString(Res.string.profile_report_sent))
                        }
                    },
                    enabled = !isSubmittingReport
                ) {
                    Text(stringResource(Res.string.profile_btn_report))
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) {
                    Text(stringResource(Res.string.common_cancel))
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (profile != null) "@${profile.username}" else stringResource(Res.string.profile_nav_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = stringResource(Res.string.profile_nav_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Text("⬅️")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier
    ) { innerPadding ->
        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            profile == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(BgSpacing.lg),
                    contentAlignment = Alignment.Center
                ) {
                    BgCard(accentBrush = BgGradients.heroPrimary) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(BgSpacing.sm),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("🕵️", style = MaterialTheme.typography.headlineLarge)
                            Text(
                                text = if (lookup?.isPrivate == true) {
                                    stringResource(Res.string.profile_private_title)
                                } else {
                                    stringResource(Res.string.profile_not_found_title)
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = if (lookup?.isPrivate == true) {
                                    stringResource(Res.string.profile_private_body)
                                } else {
                                    stringResource(Res.string.profile_not_found_body)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            BgChunkyButton(
                                text = stringResource(Res.string.common_back),
                                leadingEmoji = "⬅️",
                                onClick = onNavigateBack
                            )
                        }
                    }
                }
            }

            else -> {
                val shareUrl = DeepLinkRouter.buildShareableProfileUrl(profile.username)
                val formattedTrust = ((profile.trustedScore * 10.0).roundToInt() / 10.0).toString() + "★"

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(BgSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(BgSpacing.md)
                ) {
                    // 1. Hero Developer Banner Card
                    item {
                        BgCard(
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            // Playful gradient cover strip
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(86.dp)
                                    .background(BgGradients.heroPrimary)
                                    .padding(horizontal = BgSpacing.md, vertical = BgSpacing.sm),
                                contentAlignment = Alignment.TopEnd
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (!profile.isProfilePublic) {
                                        BgPill(
                                            text = stringResource(Res.string.profile_badge_private),
                                            emoji = "🔒",
                                            containerColor = Color.Black.copy(alpha = 0.45f),
                                            contentColor = Color.White
                                        )
                                    }
                                    BgPill(
                                        text = stringResource(Res.string.profile_member_since, profile.memberSinceLabel),
                                        emoji = "🗓️",
                                        containerColor = Color.White.copy(alpha = 0.22f),
                                        contentColor = Color.White
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(BgSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(BgSpacing.sm)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(BgSpacing.md),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    BgAvatar(
                                        handle = profile.username,
                                        avatarUrl = profile.avatarUrl,
                                        size = 76.dp,
                                        ringWidth = 3.5.dp
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "@${profile.username}",
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            BgPill(
                                                text = "${profile.karmaPoints}⚡",
                                                containerColor = bgColors.karmaContainer,
                                                contentColor = bgColors.karma
                                            )
                                            BgPill(
                                                text = formattedTrust,
                                                containerColor = bgColors.trustContainer,
                                                contentColor = bgColors.trust
                                            )
                                            if (profile.playVerifiedCount > 0) {
                                                BgPill(
                                                    text = stringResource(Res.string.profile_badge_shipped_dev),
                                                    emoji = "✅",
                                                    containerColor = bgColors.verifiedContainer,
                                                    contentColor = bgColors.verified
                                                )
                                            }
                                        }
                                    }
                                }

                                if (profile.bio.isNotBlank()) {
                                    Text(
                                        text = profile.bio,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                } else if (isOwner) {
                                    Text(
                                        text = stringResource(Res.string.profile_empty_bio_owner),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                // Social & Store Links Row
                                val links = buildList {
                                    profile.playDeveloperUrl?.let { add(Triple("▶️", stringResource(Res.string.profile_link_play), it)) }
                                    profile.websiteUrl?.let { add(Triple("🌐", stringResource(Res.string.profile_link_website), it)) }
                                    profile.githubUrl?.let { add(Triple("🐙", "GitHub", it)) }
                                    profile.xUrl?.let { add(Triple("𝕏", "X", it)) }
                                }
                                if (links.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        links.forEach { (emoji, label, url) ->
                                            BgPill(
                                                text = "$label ↗",
                                                emoji = emoji,
                                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                contentColor = MaterialTheme.colorScheme.onSurface,
                                                onClick = { platformVerifier.openExternalUrl(url) }
                                            )
                                        }
                                    }
                                }

                                // Action Buttons Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isOwner) {
                                        BgChunkyButton(
                                            text = stringResource(Res.string.profile_btn_edit),
                                            leadingEmoji = "✏️",
                                            tone = BgButtonTone.PRIMARY,
                                            compact = true,
                                            onClick = { showEditProfileDialog = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                        BgChunkyButton(
                                            text = stringResource(Res.string.profile_btn_add_showcase),
                                            leadingEmoji = "➕",
                                            tone = BgButtonTone.VERIFIED,
                                            compact = true,
                                            onClick = {
                                                editingShowcaseItem = null
                                                showShowcaseDialog = true
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    } else {
                                        BgChunkyButton(
                                            text = stringResource(Res.string.profile_btn_share),
                                            leadingEmoji = "🔗",
                                            tone = BgButtonTone.PRIMARY,
                                            compact = true,
                                            onClick = {
                                                platformVerifier.copyToClipboard("Developer Profile URL", shareUrl)
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(getString(Res.string.profile_toast_copied_link, shareUrl))
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isSignedIn) {
                                            BgChunkyButton(
                                                text = stringResource(Res.string.profile_btn_report),
                                                leadingEmoji = "🚩",
                                                tone = BgButtonTone.NEUTRAL,
                                                compact = true,
                                                onClick = { showReportDialog = true }
                                            )
                                        }
                                    }
                                }

                                if (isOwner) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                            .clickable {
                                                platformVerifier.copyToClipboard("Developer Profile URL", shareUrl)
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(getString(Res.string.profile_toast_copied_link, shareUrl))
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "🔗 $shareUrl",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = stringResource(Res.string.packet_btn_copy),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2. Reputation Stats Grid
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BgStatTile(
                                    emoji = "🚀",
                                    value = "${profile.appsGraduatedCount}",
                                    label = stringResource(Res.string.profile_stat_shipped),
                                    accentColor = bgColors.verified,
                                    accentContainer = bgColors.verifiedContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                BgStatTile(
                                    emoji = "🐞",
                                    value = "${profile.bugsTriagedCount}",
                                    label = stringResource(Res.string.profile_stat_triaged),
                                    accentColor = bgColors.coral,
                                    accentContainer = bgColors.coralContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                BgStatTile(
                                    emoji = "🧪",
                                    value = "${profile.testersHelpedCount}",
                                    label = stringResource(Res.string.profile_stat_tested),
                                    accentColor = bgColors.sky,
                                    accentContainer = bgColors.skyContainer,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // 3. Portfolio Tabs Selector
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(BgSpacing.sm)) {
                            BgSectionHeader(
                                title = stringResource(Res.string.profile_section_portfolio),
                                emoji = "🎮"
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = activeTab == ProfilePortfolioTab.LIVE_ON_PLAY,
                                    onClick = { activeTab = ProfilePortfolioTab.LIVE_ON_PLAY },
                                    label = {
                                        Text(
                                            stringResource(Res.string.profile_tab_live, liveApps.size),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                )
                                FilterChip(
                                    selected = activeTab == ProfilePortfolioTab.TESTING_NOW,
                                    onClick = { activeTab = ProfilePortfolioTab.TESTING_NOW },
                                    label = {
                                        Text(
                                            stringResource(Res.string.profile_tab_testing, testingApps.size),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                )
                                FilterChip(
                                    selected = activeTab == ProfilePortfolioTab.EXTERNAL_SHOWCASE,
                                    onClick = { activeTab = ProfilePortfolioTab.EXTERNAL_SHOWCASE },
                                    label = {
                                        Text(
                                            stringResource(Res.string.profile_tab_showcase, showcaseItems.size),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                )
                            }
                        }
                    }

                    // 4. Portfolio Items
                    when (activeTab) {
                        ProfilePortfolioTab.LIVE_ON_PLAY -> {
                            if (liveApps.isEmpty()) {
                                item {
                                    EmptyPortfolioCard(
                                        emoji = "🏆",
                                        message = stringResource(Res.string.profile_empty_live)
                                    )
                                }
                            } else {
                                items(liveApps, key = { "live_${it.id}" }) { app ->
                                    ProfileBuildGateAppCard(
                                        app = app,
                                        isGraduated = true,
                                        onPrimaryClick = { platformVerifier.openExternalUrl(app.resolvedPlayStoreUrl) }
                                    )
                                }
                            }
                        }

                        ProfilePortfolioTab.TESTING_NOW -> {
                            if (testingApps.isEmpty()) {
                                item {
                                    EmptyPortfolioCard(
                                        emoji = "🧪",
                                        message = stringResource(Res.string.profile_empty_testing)
                                    )
                                }
                            } else {
                                items(testingApps, key = { "test_${it.id}" }) { app ->
                                    ProfileBuildGateAppCard(
                                        app = app,
                                        isGraduated = false,
                                        onPrimaryClick = { onOpenCampaign(app.packageName) }
                                    )
                                }
                            }
                        }

                        ProfilePortfolioTab.EXTERNAL_SHOWCASE -> {
                            if (showcaseItems.isEmpty()) {
                                item {
                                    EmptyPortfolioCard(
                                        emoji = "⭐",
                                        message = if (isOwner) {
                                            stringResource(Res.string.profile_empty_showcase_owner)
                                        } else {
                                            stringResource(Res.string.profile_empty_showcase)
                                        },
                                        actionButton = if (isOwner) {
                                            {
                                                BgChunkyButton(
                                                    text = stringResource(Res.string.profile_btn_add_showcase),
                                                    leadingEmoji = "➕",
                                                    tone = BgButtonTone.VERIFIED,
                                                    compact = true,
                                                    onClick = {
                                                        editingShowcaseItem = null
                                                        showShowcaseDialog = true
                                                    }
                                                )
                                            }
                                        } else null
                                    )
                                }
                            } else {
                                items(showcaseItems, key = { "ext_${it.id}" }) { item ->
                                    ExternalShowcaseCard(
                                        item = item,
                                        isOwner = isOwner,
                                        onOpenStore = { platformVerifier.openExternalUrl(item.playStoreUrl) },
                                        onPreviewScreenshot = { url ->
                                            if (!platformVerifier.showInlineMediaLightbox(url, isVideo = false, title = item.title)) {
                                                platformVerifier.openExternalUrl(url)
                                            }
                                        },
                                        onEdit = {
                                            editingShowcaseItem = item
                                            showShowcaseDialog = true
                                        },
                                        onDelete = {
                                            scope.launch {
                                                appListingRepository.deleteDeveloperShowcaseItem(item.id).onSuccess {
                                                    refreshTrigger++
                                                }
                                            }
                                        }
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
private fun EmptyPortfolioCard(
    emoji: String,
    message: String,
    actionButton: (@Composable () -> Unit)? = null
) {
    BgCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = BgSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(BgSpacing.xs)
        ) {
            Text(text = emoji, style = MaterialTheme.typography.headlineMedium)
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (actionButton != null) {
                Spacer(modifier = Modifier.height(4.dp))
                actionButton()
            }
        }
    }
}

@Composable
private fun ProfileBuildGateAppCard(
    app: AppListing,
    isGraduated: Boolean,
    onPrimaryClick: () -> Unit
) {
    val bgColors = LocalBgColors.current
    BgCard(accentBrush = BgGradients.categoryAccent(app.category)) {
        Column(verticalArrangement = Arrangement.spacedBy(BgSpacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BgSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIconView(
                    iconUrl = app.iconUrl,
                    title = app.title,
                    size = 54.dp,
                    cornerRadius = 16.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "${app.category} · ${app.currentBuildVersion}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isGraduated) {
                    BgPill(
                        text = if (app.isPlayVerified) {
                            stringResource(Res.string.discover_graduated_verified_badge)
                        } else {
                            stringResource(Res.string.discover_graduated_badge)
                        },
                        containerColor = bgColors.verifiedContainer,
                        contentColor = bgColors.verified
                    )
                } else {
                    BgPill(
                        text = stringResource(Res.string.card_app_slots_open, app.activeTestersCount, app.targetTesters),
                        emoji = "🧪"
                    )
                }
            }

            val summary = (if (isGraduated) app.graduationNote else null)?.takeIf { it.isNotBlank() } ?: app.shortSummary
            if (summary.isNotBlank()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            BgChunkyButton(
                text = if (isGraduated) {
                    stringResource(Res.string.discover_btn_view_play)
                } else {
                    stringResource(Res.string.profile_btn_view_campaign)
                },
                leadingEmoji = if (isGraduated) null else "🧪",
                tone = if (isGraduated) BgButtonTone.VERIFIED else BgButtonTone.PRIMARY,
                compact = true,
                onClick = onPrimaryClick,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ExternalShowcaseCard(
    item: DeveloperShowcaseItem,
    isOwner: Boolean,
    onOpenStore: () -> Unit,
    onPreviewScreenshot: (String) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    BgCard(accentBrush = BgGradients.karmaFlame) {
        Column(verticalArrangement = Arrangement.spacedBy(BgSpacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BgSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIconView(
                    iconUrl = item.iconUrl,
                    title = item.title,
                    size = 54.dp,
                    cornerRadius = 16.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (!item.packageName.isNullOrBlank()) {
                        Text(
                            text = item.packageName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (isOwner) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = onEdit) { Text("✏️") }
                        TextButton(onClick = onDelete) {
                            Text("🗑️", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            if (item.shortDescription.isNotBlank()) {
                Text(
                    text = item.shortDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (item.screenshotUrls.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item.screenshotUrls.forEachIndexed { idx, url ->
                        BgNetworkImage(
                            imageUrl = url,
                            contentDescription = "${item.title} screenshot ${idx + 1}",
                            cornerRadius = 14.dp,
                            modifier = Modifier
                                .width(136.dp)
                                .height(220.dp),
                            onClick = { onPreviewScreenshot(url) }
                        )
                    }
                }
            }

            BgChunkyButton(
                text = stringResource(Res.string.profile_btn_open_project),
                leadingEmoji = "🚀",
                tone = BgButtonTone.PRIMARY,
                compact = true,
                onClick = onOpenStore,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun EditDeveloperProfileDialog(
    profile: PublicDeveloperProfile,
    appListingRepository: AppListingRepository,
    onDismiss: () -> Unit,
    onSaved: (DeveloperProfileLookupResult) -> Unit,
    onError: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var bio by remember(profile) { mutableStateOf(profile.bio) }
    var avatarUrl by remember(profile) { mutableStateOf(profile.avatarUrl) }
    var avatarPreviewBytes by remember { mutableStateOf<ByteArray?>(null) }
    var websiteUrl by remember(profile) { mutableStateOf(profile.websiteUrl.orEmpty()) }
    var githubUrl by remember(profile) { mutableStateOf(profile.githubUrl.orEmpty()) }
    var xUrl by remember(profile) { mutableStateOf(profile.xUrl.orEmpty()) }
    var playDevUrl by remember(profile) { mutableStateOf(profile.playDeveloperUrl.orEmpty()) }
    var isPublic by remember(profile) { mutableStateOf(profile.isProfilePublic) }
    var isSaving by remember { mutableStateOf(false) }
    var isUploadingAvatar by remember { mutableStateOf(false) }

    val pickAvatar = rememberAppIconPicker(
        requireSquare = false,
        maxDimension = 1024,
        onPicked = { picked ->
            avatarPreviewBytes = picked.bytes
            isUploadingAvatar = true
            scope.launch {
                appListingRepository.uploadAppIcon(
                    packageName = "avatar_${profile.username}",
                    bytes = picked.bytes,
                    fileName = picked.fileName,
                    mimeType = picked.mimeType
                ).fold(
                    onSuccess = { uploadedUrl ->
                        isUploadingAvatar = false
                        avatarUrl = uploadedUrl
                    },
                    onFailure = { err ->
                        isUploadingAvatar = false
                        onError(err.message ?: "Could not upload avatar.")
                    }
                )
            }
        },
        onError = onError
    )

    AlertDialog(
        onDismissRequest = { if (!isSaving && !isUploadingAvatar) onDismiss() },
        title = { Text(stringResource(Res.string.profile_edit_title), fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BgAvatar(
                        handle = profile.username,
                        avatarUrl = avatarUrl,
                        previewBytes = avatarPreviewBytes,
                        size = 64.dp
                    )
                    OutlinedButton(
                        onClick = pickAvatar,
                        enabled = !isUploadingAvatar && !isSaving,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            if (isUploadingAvatar) stringResource(Res.string.common_saving)
                            else stringResource(Res.string.profile_btn_upload_avatar)
                        )
                    }
                }

                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it.take(280) },
                    label = { Text("${stringResource(Res.string.profile_field_bio)} (${bio.length}/280)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = playDevUrl,
                    onValueChange = { playDevUrl = it.take(250) },
                    label = { Text(stringResource(Res.string.profile_field_play_url)) },
                    placeholder = { Text("https://play.google.com/store/apps/dev?id=...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = websiteUrl,
                    onValueChange = { websiteUrl = it.take(250) },
                    label = { Text(stringResource(Res.string.profile_field_website)) },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = githubUrl,
                    onValueChange = { githubUrl = it.take(250) },
                    label = { Text("GitHub URL") },
                    placeholder = { Text("https://github.com/...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = xUrl,
                    onValueChange = { xUrl = it.take(250) },
                    label = { Text("X / Twitter URL") },
                    placeholder = { Text("https://x.com/...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(Res.string.profile_field_public_toggle),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = isPublic, onCheckedChange = { isPublic = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isSaving || isUploadingAvatar) return@Button
                    isSaving = true
                    scope.launch {
                        appListingRepository.updateDeveloperProfile(
                            bio = bio,
                            avatarUrl = avatarUrl,
                            websiteUrl = websiteUrl.trim().ifBlank { null },
                            githubUrl = githubUrl.trim().ifBlank { null },
                            xUrl = xUrl.trim().ifBlank { null },
                            playDeveloperUrl = playDevUrl.trim().ifBlank { null },
                            isProfilePublic = isPublic
                        ).fold(
                            onSuccess = { res ->
                                isSaving = false
                                onSaved(res)
                            },
                            onFailure = { err ->
                                isSaving = false
                                onError(err.message ?: "Could not save profile.")
                            }
                        )
                    }
                },
                enabled = !isSaving && !isUploadingAvatar
            ) {
                Text(if (isSaving) stringResource(Res.string.common_saving) else stringResource(Res.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text(stringResource(Res.string.common_cancel))
            }
        }
    )
}

@Composable
private fun UpsertShowcaseItemDialog(
    ownerHandle: String,
    existing: DeveloperShowcaseItem?,
    appListingRepository: AppListingRepository,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    onError: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var packageName by remember(existing) { mutableStateOf(existing?.packageName.orEmpty()) }
    var playStoreUrl by remember(existing) { mutableStateOf(existing?.playStoreUrl.orEmpty()) }
    var shortDesc by remember(existing) { mutableStateOf(existing?.shortDescription.orEmpty()) }
    var iconUrl by remember(existing) { mutableStateOf(existing?.iconUrl) }
    var screenshotUrls by remember(existing) { mutableStateOf(existing?.screenshotUrls.orEmpty()) }
    var isUploadingMedia by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    val pickIcon = rememberAppIconPicker(
        requireSquare = true,
        maxDimension = AppIconValidator.MAX_ICON_DIMENSION,
        onPicked = { picked ->
            isUploadingMedia = true
            scope.launch {
                appListingRepository.uploadAppIcon(
                    packageName = "showcase_icon_$ownerHandle",
                    bytes = picked.bytes,
                    fileName = picked.fileName,
                    mimeType = picked.mimeType
                ).fold(
                    onSuccess = { url ->
                        isUploadingMedia = false
                        iconUrl = url
                    },
                    onFailure = { err ->
                        isUploadingMedia = false
                        onError(err.message ?: "Could not upload icon.")
                    }
                )
            }
        },
        onError = onError
    )

    val pickScreenshot = rememberAppIconPicker(
        requireSquare = false,
        maxDimension = AppIconValidator.MAX_SCREENSHOT_DIMENSION,
        onPicked = { picked ->
            if (screenshotUrls.size >= 4) {
                onError("Max 4 screenshots per showcase app.")
                return@rememberAppIconPicker
            }
            isUploadingMedia = true
            scope.launch {
                appListingRepository.uploadAppIcon(
                    packageName = "showcase_shot_$ownerHandle",
                    bytes = picked.bytes,
                    fileName = picked.fileName,
                    mimeType = picked.mimeType
                ).fold(
                    onSuccess = { url ->
                        isUploadingMedia = false
                        screenshotUrls = (screenshotUrls + url).take(4)
                    },
                    onFailure = { err ->
                        isUploadingMedia = false
                        onError(err.message ?: "Could not upload screenshot.")
                    }
                )
            }
        },
        onError = onError
    )

    AlertDialog(
        onDismissRequest = { if (!isSaving && !isUploadingMedia) onDismiss() },
        title = {
            Text(
                if (existing == null) stringResource(Res.string.profile_showcase_add_title)
                else stringResource(Res.string.profile_showcase_edit_title),
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AppIconView(
                        iconUrl = iconUrl,
                        title = title.ifBlank { "A" },
                        size = 52.dp,
                        cornerRadius = 14.dp
                    )
                    OutlinedButton(
                        onClick = pickIcon,
                        enabled = !isUploadingMedia && !isSaving,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(stringResource(Res.string.profile_showcase_upload_icon))
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(80) },
                    label = { Text(stringResource(Res.string.profile_showcase_field_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = playStoreUrl,
                    onValueChange = { playStoreUrl = it.take(300) },
                    label = { Text(stringResource(Res.string.profile_showcase_field_url)) },
                    placeholder = { Text("https://play.google.com/store/apps/details?id=...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = packageName,
                    onValueChange = { packageName = it.take(120) },
                    label = { Text(stringResource(Res.string.profile_showcase_field_pkg)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = shortDesc,
                    onValueChange = { shortDesc = it.take(240) },
                    label = { Text("${stringResource(Res.string.profile_showcase_field_summary)} (${shortDesc.length}/240)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(Res.string.profile_showcase_screenshots_label, screenshotUrls.size),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (screenshotUrls.size < 4) {
                        OutlinedButton(
                            onClick = pickScreenshot,
                            enabled = !isUploadingMedia && !isSaving,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                if (isUploadingMedia) stringResource(Res.string.common_saving)
                                else stringResource(Res.string.profile_showcase_add_shot)
                            )
                        }
                    }
                }

                if (screenshotUrls.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        screenshotUrls.forEachIndexed { idx, url ->
                            Box {
                                BgNetworkImage(
                                    imageUrl = url,
                                    contentDescription = "Screenshot ${idx + 1}",
                                    cornerRadius = 10.dp,
                                    modifier = Modifier
                                        .width(84.dp)
                                        .height(136.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.7f))
                                        .clickable {
                                            screenshotUrls = screenshotUrls.filterIndexed { i, _ -> i != idx }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("✕", color = Color.White, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isSaving || isUploadingMedia) return@Button
                    isSaving = true
                    scope.launch {
                        appListingRepository.upsertDeveloperShowcaseItem(
                            itemId = existing?.id,
                            title = title,
                            packageName = packageName.trim().ifBlank { null },
                            playStoreUrl = playStoreUrl,
                            shortDescription = shortDesc,
                            iconUrl = iconUrl,
                            screenshotUrls = screenshotUrls
                        ).fold(
                            onSuccess = {
                                isSaving = false
                                onSaved()
                            },
                            onFailure = { err ->
                                isSaving = false
                                onError(err.message ?: "Could not save showcase app.")
                            }
                        )
                    }
                },
                enabled = !isSaving && !isUploadingMedia && title.trim().length >= 2 && playStoreUrl.trim().startsWith("https://")
            ) {
                Text(if (isSaving) stringResource(Res.string.common_saving) else stringResource(Res.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text(stringResource(Res.string.common_cancel))
            }
        }
    )
}
