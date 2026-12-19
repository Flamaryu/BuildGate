package dev.buildgate.app.pages.publish

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.buildgate.app.features.publishapp.DeepLinkSnippetLanguage
import dev.buildgate.app.features.publishapp.PublishAppEvent
import dev.buildgate.app.features.publishapp.PublishAppViewModel
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.media.rememberAppIconPicker
import dev.buildgate.app.shared.platform.PlatformVerifier
import dev.buildgate.app.shared.ui.AppIconView
import dev.buildgate.app.widgets.karma.KarmaExplainerSheet
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PublishAppPage(
    ownerId: String,
    ownerKarma: Int,
    isSignedIn: Boolean = true,
    editAppId: String? = null,
    viewModel: PublishAppViewModel,
    onPublished: (String) -> Unit,
    onNavigateToAccount: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val platformVerifier: PlatformVerifier = koinInject()
    val appListingRepo: dev.buildgate.app.entities.applisting.repository.AppListingRepository = koinInject()
    var isSuggestingMission by remember { mutableStateOf(false) }
    var showKarmaSheet by remember { mutableStateOf(false) }
    val launchIconPicker = rememberAppIconPicker(
        onPicked = { viewModel.onIconPicked(it) },
        onError = { viewModel.onIconError(it) }
    )

    if (showKarmaSheet) {
        KarmaExplainerSheet(
            currentKarma = ownerKarma,
            onDismiss = { showKarmaSheet = false }
        )
    }

    LaunchedEffect(editAppId) {
        if (!editAppId.isNullOrBlank()) {
            viewModel.loadForEditing(editAppId)
        } else {
            viewModel.resetForNewCampaign()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.eventFlow.collect { event ->
            when (event) {
                is PublishAppEvent.ShowMessage -> snackbarHostState.showSnackbar(event.msg)
                is PublishAppEvent.Published -> onPublished(event.packageName)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (state.isEditMode) stringResource(Res.string.publish_title_edit) else stringResource(Res.string.publish_title_new),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when {
                                !isSignedIn -> stringResource(Res.string.publish_sub_signed_out)
                                state.isEditMode -> stringResource(Res.string.publish_sub_edit)
                                else -> stringResource(Res.string.publish_sub_karma, ownerKarma, ownerKarma * 2)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                actions = {
                    TextButton(onClick = { showKarmaSheet = true }) {
                        Text(stringResource(Res.string.publish_action_karma))
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier
    ) { innerPadding ->
        if (!isSignedIn || ownerId.isBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp)
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.publish_signed_out_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(Res.string.publish_signed_out_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onNavigateToAccount,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(stringResource(Res.string.publish_btn_sign_in))
                        }
                    }
                }
            }
            return@Scaffold
        }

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
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.publish_section_details),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        // App Icon Upload & Edit (Play Store Spec: Square, <= 512x512 px, <= 1 MB)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIconView(
                                iconUrl = state.iconUrl,
                                title = state.title.ifBlank { "A" },
                                previewBytes = state.pendingIcon?.bytes,
                                size = 56.dp,
                                cornerRadius = 14.dp
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(Res.string.publish_icon_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = state.pendingIcon?.let {
                                        stringResource(Res.string.publish_icon_ready, it.width, it.height, it.bytes.size / 1024)
                                    } ?: stringResource(Res.string.publish_icon_spec),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = launchIconPicker,
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            if (state.iconUrl != null || state.pendingIcon != null) stringResource(Res.string.publish_btn_change_icon)
                                            else stringResource(Res.string.publish_btn_upload_icon)
                                        )
                                    }
                                    if (state.iconUrl != null || state.pendingIcon != null) {
                                        TextButton(onClick = { viewModel.onRemoveIcon() }) {
                                            Text(stringResource(Res.string.publish_btn_remove), color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = state.title,
                            onValueChange = { viewModel.onTitleChanged(it) },
                            label = { Text(stringResource(Res.string.publish_field_app_name)) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        OutlinedTextField(
                            value = state.packageName,
                            onValueChange = { viewModel.onPackageNameChanged(it) },
                            enabled = !state.isEditMode,
                            label = {
                                Text(
                                    if (state.isEditMode) stringResource(Res.string.publish_field_pkg_locked)
                                    else stringResource(Res.string.publish_field_pkg)
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        OutlinedTextField(
                            value = state.shortSummary,
                            onValueChange = { viewModel.onSummaryChanged(it) },
                            label = { Text(stringResource(Res.string.publish_field_pitch)) },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2,
                            shape = RoundedCornerShape(12.dp)
                        )

                        // App Category Picker (Publish & Edit)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(Res.string.publish_category_label, state.category),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val categories = listOf(
                                "Games",
                                "Tools",
                                "Productivity",
                                "Health & Fitness",
                                "Finance",
                                "Education",
                                "Lifestyle",
                                "Social",
                                "Entertainment",
                                "Photography",
                                "Utilities",
                                "Other"
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                categories.forEach { cat ->
                                    FilterChip(
                                        selected = state.category.equals(cat, ignoreCase = true),
                                        onClick = { viewModel.onCategoryChanged(cat) },
                                        label = { Text(cat) }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = state.googleGroupUrl,
                            onValueChange = { viewModel.onGoogleGroupUrlChanged(it) },
                            label = { Text(stringResource(Res.string.publish_field_group_url)) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        OutlinedTextField(
                            value = state.playStoreOptInUrl,
                            onValueChange = { viewModel.onPlayOptInUrlChanged(it) },
                            label = { Text(stringResource(Res.string.publish_field_optin_url)) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = state.currentBuildVersion,
                                onValueChange = { viewModel.onBuildVersionChanged(it) },
                                label = { Text(stringResource(Res.string.publish_field_build_ver)) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = state.minVersionCode,
                                onValueChange = { viewModel.onMinVersionCodeChanged(it) },
                                label = { Text(stringResource(Res.string.publish_field_min_vcode)) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        OutlinedTextField(
                            value = state.targetTesters,
                            onValueChange = { viewModel.onTargetTestersChanged(it) },
                            label = { Text(stringResource(Res.string.publish_field_target_testers)) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        // Target Test Duration Picker (Min 14d, Recommended 16d buffer)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(Res.string.publish_duration_label, state.targetDays),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(Res.string.publish_duration_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val dayOptions = listOf(
                                14 to stringResource(Res.string.publish_duration_14),
                                16 to stringResource(Res.string.publish_duration_16),
                                21 to stringResource(Res.string.publish_duration_21),
                                30 to stringResource(Res.string.publish_duration_30)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                dayOptions.forEach { (days, label) ->
                                    FilterChip(
                                        selected = state.targetDays == days,
                                        onClick = { viewModel.onTargetDaysChanged(days) },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.publish_section_mission),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(Res.string.publish_mission_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = state.initialMissionTitle,
                            onValueChange = { viewModel.onInitialMissionTitleChanged(it) },
                            label = { Text(stringResource(Res.string.publish_field_mission_title)) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        OutlinedTextField(
                            value = state.initialMissionInstructions,
                            onValueChange = { viewModel.onInitialMissionInstructionsChanged(it) },
                            label = { Text(stringResource(Res.string.publish_field_mission_steps)) },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2,
                            shape = RoundedCornerShape(12.dp)
                        )

                        OutlinedButton(
                            onClick = {
                                if (isSuggestingMission) return@OutlinedButton
                                if (state.title.isBlank()) {
                                    scope.launch { snackbarHostState.showSnackbar("Enter your App Title in Step 1 first so AI can tailor a mission.") }
                                    return@OutlinedButton
                                }
                                isSuggestingMission = true
                                scope.launch {
                                    appListingRepo.generateQaMissionsWithAi(
                                        appId = editAppId,
                                        appTitle = state.title.trim(),
                                        category = state.category,
                                        shortSummary = state.shortSummary.trim(),
                                        buildVersion = state.currentBuildVersion.trim().ifBlank { "v1.0.0" },
                                        count = 1
                                    ).fold(
                                        onSuccess = { res ->
                                            isSuggestingMission = false
                                            val first = res.missions.firstOrNull()
                                            if (first != null) {
                                                viewModel.onInitialMissionTitleChanged(first.title)
                                                viewModel.onInitialMissionInstructionsChanged(first.instructions)
                                                snackbarHostState.showSnackbar("✨ Suggested a tailored first QA mission!")
                                            }
                                        },
                                        onFailure = { err ->
                                            isSuggestingMission = false
                                            snackbarHostState.showSnackbar(err.message ?: "Couldn't generate mission right now.")
                                        }
                                    )
                                }
                            },
                            enabled = !isSuggestingMission,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = if (isSuggestingMission) stringResource(Res.string.publish_ai_suggesting)
                                else stringResource(Res.string.publish_ai_suggest_mission),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        var showUriExplainer by remember { mutableStateOf(false) }
                        var showAdvancedScheme by remember { mutableStateOf(false) }
                        var showAdbHelp by remember { mutableStateOf(false) }
                        var showHowToUseGuide by remember { mutableStateOf(false) }

                        Text(
                            text = stringResource(Res.string.publish_section_verify),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(Res.string.publish_verify_intro),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Side-by-side (wide) or stacked (mobile) verification method comparison cards
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val isWide = maxWidth >= 600.dp
                            val noCodeCard: @Composable (Modifier) -> Unit = { cardMod ->
                                VerificationMethodOptionCard(
                                    title = stringResource(Res.string.publish_nocode_title),
                                    badge = stringResource(Res.string.publish_nocode_badge),
                                    badgeHighlight = false,
                                    selected = !state.enableDeepLinkHandshake,
                                    howItWorks = stringResource(Res.string.publish_nocode_how),
                                    pros = listOf(
                                        stringResource(Res.string.publish_nocode_pro1),
                                        stringResource(Res.string.publish_nocode_pro2),
                                        stringResource(Res.string.publish_nocode_pro3)
                                    ),
                                    cons = listOf(
                                        stringResource(Res.string.publish_nocode_con1),
                                        stringResource(Res.string.publish_nocode_con2),
                                        stringResource(Res.string.publish_nocode_con3)
                                    ),
                                    onClick = { viewModel.onToggleDeepLinkHandshake(false) },
                                    modifier = cardMod
                                )
                            }
                            val deepLinkCard: @Composable (Modifier) -> Unit = { cardMod ->
                                VerificationMethodOptionCard(
                                    title = stringResource(Res.string.publish_deeplink_title),
                                    badge = stringResource(Res.string.publish_deeplink_badge),
                                    badgeHighlight = true,
                                    selected = state.enableDeepLinkHandshake,
                                    howItWorks = stringResource(Res.string.publish_deeplink_how),
                                    pros = listOf(
                                        stringResource(Res.string.publish_deeplink_pro1),
                                        stringResource(Res.string.publish_deeplink_pro2),
                                        stringResource(Res.string.publish_deeplink_pro3),
                                        stringResource(Res.string.publish_deeplink_pro4)
                                    ),
                                    cons = listOf(
                                        stringResource(Res.string.publish_deeplink_con1),
                                        stringResource(Res.string.publish_deeplink_con2)
                                    ),
                                    onClick = { viewModel.onToggleDeepLinkHandshake(true) },
                                    modifier = cardMod
                                )
                            }

                            if (isWide) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    noCodeCard(Modifier.weight(1f))
                                    deepLinkCard(Modifier.weight(1f))
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    deepLinkCard(Modifier.fillMaxWidth())
                                    noCodeCard(Modifier.fillMaxWidth())
                                }
                            }
                        }

                        if (!state.enableDeepLinkHandshake) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = stringResource(Res.string.publish_nocode_tip),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            HorizontalDivider()

                            // Unified URI Preview + Beginner Explainer Toggle
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(Res.string.publish_uri_header),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    TextButton(onClick = { showUriExplainer = !showUriExplainer }) {
                                        Text(
                                            if (showUriExplainer) stringResource(Res.string.publish_uri_hide_info) else stringResource(Res.string.publish_uri_what_is),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                                Text(
                                    text = state.unifiedFullUriPreview,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (showUriExplainer) {
                                    Text(
                                        text = stringResource(Res.string.publish_uri_explainer),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = { showAdvancedScheme = !showAdvancedScheme }) {
                                    Text(
                                        if (showAdvancedScheme) stringResource(Res.string.publish_scheme_hide) else stringResource(Res.string.publish_scheme_advanced),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                if (showAdvancedScheme) {
                                    OutlinedTextField(
                                        value = state.deepLinkScheme,
                                        onValueChange = { viewModel.onDeepLinkSchemeChanged(it) },
                                        label = { Text(stringResource(Res.string.publish_scheme_field, state.unifiedDefaultScheme)) },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                }
                            }

                            // Inline Transparency Card: What Deep-Link Handshake Does & Does NOT Do
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(Res.string.publish_dl_transparency_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(Res.string.publish_dl_does_header),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = stringResource(Res.string.publish_dl_does_1),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(Res.string.publish_dl_does_2),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(Res.string.publish_dl_does_3),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(Res.string.publish_dl_does_4),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = stringResource(Res.string.publish_dl_does_not_header),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = stringResource(Res.string.publish_dl_does_not_1),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = stringResource(Res.string.publish_dl_does_not_2),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = stringResource(Res.string.publish_dl_does_not_3),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = stringResource(Res.string.publish_dl_does_not_4),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(
                                    onClick = { showHowToUseGuide = !showHowToUseGuide },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                ) {
                                    Text(
                                        text = if (showHowToUseGuide) {
                                            stringResource(Res.string.publish_dl_guide_hide)
                                        } else {
                                            stringResource(Res.string.publish_dl_guide_show)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (showHowToUseGuide) {
                                    Text(
                                        text = stringResource(Res.string.publish_dl_guide_body),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // Optional Non-PII Device Specs Toggle (both snippet flag + server gate)
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (state.collectDeviceSpecs) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    }
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (state.collectDeviceSpecs) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = stringResource(Res.string.publish_dl_specs_toggle_title),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (state.collectDeviceSpecs) {
                                                stringResource(Res.string.publish_dl_specs_toggle_on)
                                            } else {
                                                stringResource(Res.string.publish_dl_specs_toggle_off)
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = state.collectDeviceSpecs,
                                        onCheckedChange = { viewModel.onToggleCollectDeviceSpecs(it) }
                                    )
                                }
                            }

                            // 6-Language Stack Selector
                            Text(
                                text = stringResource(Res.string.publish_choose_lang),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DeepLinkSnippetLanguage.entries.forEach { lang ->
                                    FilterChip(
                                        selected = state.selectedSnippetLanguage == lang,
                                        onClick = { viewModel.onSnippetLanguageSelected(lang) },
                                        label = { Text(lang.label) }
                                    )
                                }
                            }

                            val split = state.currentSplitSnippet

                            // Step A: Manifest XML (separate copyable block)
                            SnippetStepBlock(
                                stepTitle = stringResource(Res.string.publish_step_a_title),
                                filePathHint = split.manifestPath,
                                code = split.manifestXml,
                                copyButtonLabel = stringResource(Res.string.publish_step_a_copy),
                                onCopy = {
                                    platformVerifier.copyToClipboard("Manifest Intent Filter", split.manifestXml)
                                    scope.launch { snackbarHostState.showSnackbar(getString(Res.string.publish_step_a_copied)) }
                                }
                            )

                            // Step B: Language Handler Code (separate copyable block)
                            SnippetStepBlock(
                                stepTitle = stringResource(Res.string.publish_step_b_title, state.selectedSnippetLanguage.label),
                                filePathHint = split.handlerPath,
                                code = split.handlerCode,
                                copyButtonLabel = stringResource(Res.string.publish_step_b_copy, state.selectedSnippetLanguage.label),
                                onCopy = {
                                    val langLabel = state.selectedSnippetLanguage.label
                                    platformVerifier.copyToClipboard("$langLabel Deep-Link Handler", split.handlerCode)
                                    scope.launch { snackbarHostState.showSnackbar(getString(Res.string.publish_step_b_copied, langLabel)) }
                                }
                            )

                            // Step C: ADB Local Test Command + Beginner Tooltip / Guide
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(Res.string.publish_step_c_title),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    TextButton(onClick = { showAdbHelp = !showAdbHelp }) {
                                        Text(
                                            if (showAdbHelp) stringResource(Res.string.publish_step_c_hide) else stringResource(Res.string.publish_step_c_help),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                                if (showAdbHelp) {
                                    Text(
                                        text = stringResource(Res.string.publish_step_c_guide),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = state.adbTestCommand,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        platformVerifier.copyToClipboard("ADB Deep-Link Test", state.adbTestCommand)
                                        scope.launch { snackbarHostState.showSnackbar(getString(Res.string.publish_step_c_copied)) }
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(stringResource(Res.string.publish_step_c_copy))
                                }
                            }
                        }

                        Button(
                            onClick = { viewModel.publishCampaign(ownerId, ownerKarma) },
                            enabled = !state.isSubmitting,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                when {
                                    state.isSubmitting && state.isEditMode -> stringResource(Res.string.publish_btn_saving)
                                    state.isSubmitting -> stringResource(Res.string.publish_btn_publishing)
                                    state.isEditMode -> stringResource(Res.string.publish_btn_save_edit)
                                    else -> stringResource(Res.string.publish_btn_launch)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VerificationMethodOptionCard(
    title: String,
    badge: String,
    badgeHighlight: Boolean,
    selected: Boolean,
    howItWorks: String,
    pros: List<String>,
    cons: List<String>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    Card(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (selected) "● $title" else "○ $title",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (badgeHighlight) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (badgeHighlight) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = howItWorks,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                pros.forEach { pro ->
                    Text(
                        text = "✅ $pro",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                cons.forEach { con ->
                    Text(
                        text = "⚠️ $con",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SnippetStepBlock(
    stepTitle: String,
    filePathHint: String,
    code: String,
    copyButtonLabel: String,
    onCopy: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stepTitle,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = filePathHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(10.dp)
        ) {
            Text(
                text = code,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        OutlinedButton(
            onClick = onCopy,
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(copyButtonLabel)
        }
    }
}
