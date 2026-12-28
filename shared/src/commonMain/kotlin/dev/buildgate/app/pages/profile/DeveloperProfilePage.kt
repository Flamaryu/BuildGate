package dev.buildgate.app.pages.profile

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.buildgate.app.app.navigation.DeepLinkRouter
import dev.buildgate.app.entities.applisting.repository.AppListingRepository
import dev.buildgate.app.entities.testerprofile.model.DeveloperProfileLookupResult
import dev.buildgate.app.entities.testerprofile.model.DeveloperShowcaseItem
import dev.buildgate.app.pages.profile.dialogs.EditDeveloperProfileDialog
import dev.buildgate.app.pages.profile.dialogs.FeaturedAppPickerDialog
import dev.buildgate.app.pages.profile.dialogs.PortfolioAppDetailDialog
import dev.buildgate.app.pages.profile.dialogs.ReportDeveloperProfileDialog
import dev.buildgate.app.pages.profile.dialogs.UpsertShowcaseItemDialog
import dev.buildgate.app.pages.profile.model.PortfolioApp
import dev.buildgate.app.pages.profile.model.ProfileActions
import dev.buildgate.app.pages.profile.model.ProfileUiState
import dev.buildgate.app.pages.profile.model.defaultProfileSide
import dev.buildgate.app.pages.profile.model.profileSides
import dev.buildgate.app.pages.profile.model.toPortfolioApp
import dev.buildgate.app.pages.profile.model.ProfileSide
import dev.buildgate.app.entities.testerprofile.model.TesterRecord
import dev.buildgate.app.pages.profile.playstats.NoOpPlayStoreStatsProvider
import dev.buildgate.app.pages.profile.playstats.PlayStoreStats
import dev.buildgate.app.pages.profile.playstats.PlayStoreStatsProvider
import dev.buildgate.app.pages.profile.sections.DefaultProfileSections
import dev.buildgate.app.pages.profile.sections.ProfileContentWidth
import dev.buildgate.app.pages.profile.sections.ProfileSection
import dev.buildgate.app.resources.Res
import dev.buildgate.app.resources.common_back
import dev.buildgate.app.resources.profile_featured_saved
import dev.buildgate.app.resources.profile_not_found_body
import dev.buildgate.app.resources.profile_not_found_title
import dev.buildgate.app.resources.profile_private_body
import dev.buildgate.app.resources.profile_private_title
import dev.buildgate.app.resources.profile_report_sent
import dev.buildgate.app.resources.profile_showcase_saved
import dev.buildgate.app.resources.profile_toast_copied_link
import dev.buildgate.app.resources.profile_toast_saved
import dev.buildgate.app.shared.designsystem.BgButton
import dev.buildgate.app.shared.designsystem.BgButtonStyle
import dev.buildgate.app.shared.designsystem.BgCard
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.platform.PlatformVerifier
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * Modular Developer Portfolio Showcase (`/dev/<handle>`).
 *
 * Composed from [sections] ([DefaultProfileSections] by default). To add, remove, or reorder
 * a section on the profile page, implement [ProfileSection] and update [DefaultProfileSections].
 *
 * Google Play rating/download metrics are rendered via [PlayStoreStatsProvider] and default to
 * [NoOpPlayStoreStatsProvider] (unwired in MVP 1).
 */
@Composable
fun DeveloperProfilePage(
    handleOrId: String,
    currentUserId: String,
    isSignedIn: Boolean,
    appListingRepository: AppListingRepository,
    onNavigateBack: () -> Unit,
    onOpenCampaign: (String) -> Unit,
    modifier: Modifier = Modifier,
    sections: List<ProfileSection> = DefaultProfileSections,
    playStatsProvider: PlayStoreStatsProvider = NoOpPlayStoreStatsProvider
) {
    val platformVerifier: PlatformVerifier = koinInject()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val allListings by appListingRepository.getListings().collectAsState(initial = emptyList())

    var isLoading by remember(handleOrId) { mutableStateOf(true) }
    var lookup by remember(handleOrId) { mutableStateOf<DeveloperProfileLookupResult?>(null) }
    var testerRecord by remember(handleOrId) { mutableStateOf<TesterRecord?>(null) }
    var chosenSide by rememberSaveable(handleOrId) { mutableStateOf<ProfileSide?>(null) }
    var refreshTrigger by remember { mutableStateOf(0) }
    var playStatsMap by remember(handleOrId) { mutableStateOf<Map<String, PlayStoreStats>>(emptyMap()) }

    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showFeaturedPickerDialog by remember { mutableStateOf(false) }
    var editingShowcaseItem by remember { mutableStateOf<DeveloperShowcaseItem?>(null) }
    var showShowcaseDialog by remember { mutableStateOf(false) }
    var inspectedApp by remember { mutableStateOf<PortfolioApp?>(null) }
    var showReportDialog by remember { mutableStateOf(false) }

    LaunchedEffect(handleOrId, refreshTrigger) {
        isLoading = true
        // Both load before anything shows, so the page does not switch sides under the reader.
        coroutineScope {
            val record = async { appListingRepository.getTesterRecord(handleOrId) }
            lookup = appListingRepository.getPublicDeveloperProfile(handleOrId)
                .getOrDefault(DeveloperProfileLookupResult(found = false))
            testerRecord = record.await()
        }
        isLoading = false
    }

    val profile = lookup?.profile
    val isOwner = (lookup?.isOwner == true) ||
        (profile != null && currentUserId.isNotBlank() && profile.id == currentUserId)

    val ownedListings = remember(allListings, profile?.id) {
        val pid = profile?.id.orEmpty()
        if (pid.isBlank()) emptyList() else allListings.filter { it.ownerId == pid }
    }
    val liveApps = remember(ownedListings) {
        ownedListings.filter { it.isGraduated }.map { it.toPortfolioApp() }
    }
    val testingApps = remember(ownedListings) {
        ownedListings.filter { !it.isGraduated }.map { it.toPortfolioApp() }
    }
    val externalApps = remember(lookup?.showcaseItems) {
        lookup?.showcaseItems.orEmpty().map { it.toPortfolioApp() }
    }
    val allPortfolioApps = remember(liveApps, testingApps, externalApps) {
        liveApps + testingApps + externalApps
    }

    // Fetch Play Store stats when a non-NoOp provider is supplied (no-op in MVP 1)
    LaunchedEffect(allPortfolioApps, playStatsProvider) {
        if (playStatsProvider === NoOpPlayStoreStatsProvider) return@LaunchedEffect
        val packages = allPortfolioApps.mapNotNull { it.packageName }.distinct()
        if (packages.isEmpty()) return@LaunchedEffect
        val resolved = buildMap {
            packages.forEach { pkg ->
                runCatching { playStatsProvider.fetch(pkg) }.getOrNull()
                    ?.takeIf { it.hasAnyData }
                    ?.let { put(pkg, it) }
            }
        }
        playStatsMap = resolved
    }

    val featuredApp = remember(profile?.featuredAppRef, liveApps, externalApps, testingApps) {
        val pinned = profile?.featuredAppRef?.let { ref ->
            (liveApps + testingApps + externalApps).firstOrNull { it.ref == ref }
        }
        pinned ?: liveApps.firstOrNull() ?: externalApps.firstOrNull() ?: testingApps.firstOrNull()
    }

    fun launchPrimaryAppAction(app: PortfolioApp) {
        when {
            !app.campaignPackage.isNullOrBlank() -> onOpenCampaign(app.campaignPackage)
            !app.externalUrl.isNullOrBlank() -> platformVerifier.openExternalUrl(app.externalUrl)
        }
    }

    fun applyPinnedFeaturedRef(newRef: String?) {
        val current = lookup ?: return
        val prof = current.profile ?: return
        lookup = current.copy(profile = prof.copy(featuredAppRef = newRef))
    }

    // Dialogs
    if (showEditProfileDialog && profile != null) {
        EditDeveloperProfileDialog(
            profile = profile,
            allApps = allPortfolioApps,
            supportsSocialLinks = lookup?.supportsSocialLinks == true,
            appListingRepository = appListingRepository,
            onDismiss = { showEditProfileDialog = false },
            onSaved = { updated, chosenFeaturedRef ->
                val updatedWithRef = updated.profile?.let { p ->
                    updated.copy(profile = p.copy(featuredAppRef = chosenFeaturedRef ?: p.featuredAppRef))
                } ?: updated
                lookup = updatedWithRef
                showEditProfileDialog = false
                scope.launch {
                    snackbarHostState.showSnackbar(getString(Res.string.profile_toast_saved))
                }
            }
        )
    }

    if (showFeaturedPickerDialog && profile != null) {
        FeaturedAppPickerDialog(
            apps = allPortfolioApps,
            currentFeaturedRef = profile.featuredAppRef,
            appListingRepository = appListingRepository,
            onDismiss = { showFeaturedPickerDialog = false },
            onSaved = { newRef ->
                applyPinnedFeaturedRef(newRef)
                showFeaturedPickerDialog = false
                scope.launch {
                    snackbarHostState.showSnackbar(getString(Res.string.profile_featured_saved))
                }
            },
            onError = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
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
            onError = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
        )
    }

    inspectedApp?.let { activeApp ->
        PortfolioAppDetailDialog(
            app = activeApp,
            isOwner = isOwner,
            isCurrentlyFeatured = featuredApp?.ref == activeApp.ref && profile?.featuredAppRef == activeApp.ref,
            stats = activeApp.packageName?.let { playStatsMap[it] },
            onDismiss = { inspectedApp = null },
            onPrimaryAction = { launchPrimaryAppAction(activeApp) },
            onPreviewScreenshot = { url ->
                if (!platformVerifier.showInlineMediaLightbox(url, isVideo = false, title = activeApp.title)) {
                    platformVerifier.openExternalUrl(url)
                }
            },
            onPinFeatured = {
                scope.launch {
                    appListingRepository.setFeaturedPortfolioApp(activeApp.ref).fold(
                        onSuccess = {
                            applyPinnedFeaturedRef(activeApp.ref)
                            snackbarHostState.showSnackbar(getString(Res.string.profile_featured_saved))
                        },
                        onFailure = { err ->
                            snackbarHostState.showSnackbar(err.message ?: "Could not feature app.")
                        }
                    )
                }
            },
            onEditShowcase = { item ->
                editingShowcaseItem = item
                showShowcaseDialog = true
            },
            onDeleteShowcase = { item ->
                scope.launch {
                    appListingRepository.deleteDeveloperShowcaseItem(item.id).onSuccess {
                        refreshTrigger++
                    }
                }
            }
        )
    }

    if (showReportDialog && profile != null) {
        ReportDeveloperProfileDialog(
            username = profile.username,
            appListingRepository = appListingRepository,
            onDismiss = { showReportDialog = false },
            onReported = {
                showReportDialog = false
                scope.launch {
                    snackbarHostState.showSnackbar(getString(Res.string.profile_report_sent))
                }
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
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
                NotFoundOrPrivateState(
                    isPrivate = lookup?.isPrivate == true,
                    onBack = onNavigateBack,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }

            else -> {
                val shareUrl = DeepLinkRouter.buildShareableProfileUrl(profile.username)
                val uiState = remember(
                    profile,
                    isOwner,
                    isSignedIn,
                    shareUrl,
                    liveApps,
                    testingApps,
                    externalApps,
                    featuredApp,
                    playStatsMap,
                    testerRecord,
                    chosenSide
                ) {
                    val sides = profileSides(allPortfolioApps.size, testerRecord, isOwner)
                    val preferred = chosenSide
                        ?: defaultProfileSide(allPortfolioApps.size, profile.bugsTriagedCount, testerRecord)
                    ProfileUiState(
                        profile = profile,
                        isOwner = isOwner,
                        isSignedIn = isSignedIn,
                        shareUrl = shareUrl,
                        liveApps = liveApps,
                        testingApps = testingApps,
                        externalApps = externalApps,
                        featuredApp = featuredApp,
                        playStats = playStatsMap,
                        testerRecord = testerRecord,
                        sides = sides,
                        side = preferred.takeIf { it in sides } ?: sides.first()
                    )
                }

                val actions = remember(shareUrl, profile.username) {
                    ProfileActions(
                        onBack = onNavigateBack,
                        onShare = {
                            platformVerifier.copyToClipboard("Developer Profile URL", shareUrl)
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    getString(Res.string.profile_toast_copied_link, shareUrl)
                                )
                            }
                        },
                        onEditProfile = { showEditProfileDialog = true },
                        onAddShowcaseApp = {
                            editingShowcaseItem = null
                            showShowcaseDialog = true
                        },
                        onOpenAppDetails = { app -> inspectedApp = app },
                        onPrimaryAppAction = { app -> launchPrimaryAppAction(app) },
                        onPickFeaturedApp = { showFeaturedPickerDialog = true },
                        onSelectSide = { chosenSide = it },
                        onOpenCampaign = onOpenCampaign,
                        onOpenUrl = { url -> platformVerifier.openExternalUrl(url) },
                        onReport = { showReportDialog = true }
                    )
                }

                val visibleSections = remember(sections, uiState) {
                    sections.filter { (it.side == null || it.side == uiState.side) && it.isVisible(uiState) }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        contentPadding = PaddingValues(bottom = 40.dp)
                    ) {
                        items(visibleSections, key = { it.key }) { section ->
                            val sectionModifier = if (section.fullBleed) {
                                Modifier.fillMaxWidth()
                            } else {
                                Modifier
                                    .widthIn(max = ProfileContentWidth)
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp)
                                    .padding(top = 20.dp)
                            }
                            Box(modifier = sectionModifier) {
                                section.Content(state = uiState, actions = actions)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotFoundOrPrivateState(
    isPrivate: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = BgIcons.Back,
                    contentDescription = stringResource(Res.string.common_back)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            BgCard(modifier = Modifier.widthIn(max = 420.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (isPrivate) BgIcons.Lock else BgIcons.Layers,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = if (isPrivate) {
                            stringResource(Res.string.profile_private_title)
                        } else {
                            stringResource(Res.string.profile_not_found_title)
                        },
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = if (isPrivate) {
                            stringResource(Res.string.profile_private_body)
                        } else {
                            stringResource(Res.string.profile_not_found_body)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    BgButton(
                        text = stringResource(Res.string.common_back),
                        style = BgButtonStyle.SECONDARY,
                        icon = BgIcons.Back,
                        onClick = onBack
                    )
                }
            }
        }
    }
}
