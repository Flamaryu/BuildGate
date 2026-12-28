package dev.buildgate.app.pages.triageboard.issues

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.feedbackitem.model.FeedbackCategory
import dev.buildgate.app.entities.feedbackitem.model.FeedbackItem
import dev.buildgate.app.entities.feedbackitem.model.FeedbackStatus
import dev.buildgate.app.features.submitfeedback.SubmitFeedbackUiState
import dev.buildgate.app.features.submitfeedback.SubmitFeedbackViewModel
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.platform.PlatformVerifier
import dev.buildgate.app.widgets.devicetable.DeviceMetadataTable
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@Composable
internal fun SelectedFeedbackDetailCard(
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
internal fun SelectedFeedbackDetailContent(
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
internal fun FeedbackRepliesThread(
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
internal fun FeedbackComposerSection(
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
internal fun InlineTranslateBlock(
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
