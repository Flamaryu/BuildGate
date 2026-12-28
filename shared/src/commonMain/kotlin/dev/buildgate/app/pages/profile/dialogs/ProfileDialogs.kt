package dev.buildgate.app.pages.profile.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import dev.buildgate.app.entities.applisting.repository.AppListingRepository
import dev.buildgate.app.entities.testerprofile.model.DeveloperProfileLookupResult
import dev.buildgate.app.entities.testerprofile.model.DeveloperShowcaseItem
import dev.buildgate.app.entities.testerprofile.model.PublicDeveloperProfile
import dev.buildgate.app.pages.profile.components.PortfolioPrimaryButton
import dev.buildgate.app.pages.profile.components.PortfolioSecondaryButton
import dev.buildgate.app.pages.profile.components.PortfolioStatusBadge
import dev.buildgate.app.pages.profile.components.ProfileIcons
import dev.buildgate.app.pages.profile.model.PortfolioApp
import dev.buildgate.app.pages.profile.model.PortfolioAppKind
import dev.buildgate.app.pages.profile.playstats.PlayStoreStats
import dev.buildgate.app.pages.profile.playstats.PlayStoreStatsRow
import dev.buildgate.app.resources.Res
import dev.buildgate.app.resources.common_cancel
import dev.buildgate.app.resources.common_save
import dev.buildgate.app.resources.common_saving
import dev.buildgate.app.resources.profile_badge_featured
import dev.buildgate.app.resources.profile_btn_pin_featured
import dev.buildgate.app.resources.profile_btn_report
import dev.buildgate.app.resources.profile_btn_upload_avatar
import dev.buildgate.app.resources.profile_cta_get_on_play
import dev.buildgate.app.resources.profile_cta_join_test
import dev.buildgate.app.resources.profile_cta_open_project
import dev.buildgate.app.resources.profile_edit_title
import dev.buildgate.app.resources.profile_featured_auto_option
import dev.buildgate.app.resources.profile_featured_picker_subtitle
import dev.buildgate.app.resources.profile_featured_picker_title
import dev.buildgate.app.resources.profile_field_bio
import dev.buildgate.app.resources.profile_field_play_url
import dev.buildgate.app.resources.profile_field_public_toggle
import dev.buildgate.app.resources.profile_field_website
import dev.buildgate.app.resources.profile_report_reason_label
import dev.buildgate.app.resources.profile_report_title
import dev.buildgate.app.resources.profile_section_featured
import dev.buildgate.app.resources.profile_showcase_add_shot
import dev.buildgate.app.resources.profile_showcase_add_title
import dev.buildgate.app.resources.profile_showcase_edit_title
import dev.buildgate.app.resources.profile_showcase_field_pkg
import dev.buildgate.app.resources.profile_showcase_field_summary
import dev.buildgate.app.resources.profile_showcase_field_title
import dev.buildgate.app.resources.profile_showcase_field_url
import dev.buildgate.app.resources.profile_showcase_screenshots_label
import dev.buildgate.app.resources.profile_showcase_upload_icon
import dev.buildgate.app.shared.designsystem.BgAvatar
import dev.buildgate.app.shared.designsystem.BgNetworkImage
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.media.AppIconValidator
import dev.buildgate.app.shared.media.rememberAppIconPicker
import dev.buildgate.app.shared.ui.AppIconView
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Clean modal picker allowing the developer to pin any of their BuildGate or external
 * showcase apps as their portfolio's Featured app (or revert to Automatic).
 */
@Composable
fun FeaturedAppPickerDialog(
    apps: List<PortfolioApp>,
    currentFeaturedRef: String?,
    appListingRepository: AppListingRepository,
    onDismiss: () -> Unit,
    onSaved: (String?) -> Unit,
    onError: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val bgColors = LocalBgColors.current
    var selectedRef by remember(currentFeaturedRef) { mutableStateOf(currentFeaturedRef) }
    var isSaving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(Res.string.profile_featured_picker_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = stringResource(Res.string.profile_featured_picker_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Automatic option
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selectedRef == null) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (selectedRef == null) MaterialTheme.colorScheme.primary else bgColors.cardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { selectedRef = null }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RadioButton(
                            selected = selectedRef == null,
                            onClick = { selectedRef = null }
                        )
                        Text(
                            text = stringResource(Res.string.profile_featured_auto_option),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                apps.forEach { app ->
                    val isSelected = selectedRef == app.ref
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else bgColors.cardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { selectedRef = app.ref }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { selectedRef = app.ref }
                            )
                            AppIconView(
                                iconUrl = app.iconUrl,
                                title = app.title,
                                size = 38.dp,
                                cornerRadius = 10.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = app.category,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            PortfolioStatusBadge(kind = app.kind, longLabel = false)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isSaving) return@Button
                    isSaving = true
                    scope.launch {
                        appListingRepository.setFeaturedPortfolioApp(selectedRef).fold(
                            onSuccess = {
                                isSaving = false
                                onSaved(selectedRef)
                            },
                            onFailure = { err ->
                                isSaving = false
                                onError(err.message ?: "Could not update featured app.")
                            }
                        )
                    }
                },
                enabled = !isSaving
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

/**
 * Detail modal opened when tapping any portfolio app tile or the featured app card.
 * Shows full description, screenshots (with lightbox), Play Store stats slot, primary CTA,
 * and owner controls (pin as featured, edit/delete external showcase item).
 */
@Composable
fun PortfolioAppDetailDialog(
    app: PortfolioApp,
    isOwner: Boolean,
    isCurrentlyFeatured: Boolean,
    stats: PlayStoreStats?,
    onDismiss: () -> Unit,
    onPrimaryAction: () -> Unit,
    onPreviewScreenshot: (String) -> Unit,
    onPinFeatured: () -> Unit,
    onEditShowcase: ((DeveloperShowcaseItem) -> Unit)? = null,
    onDeleteShowcase: ((DeveloperShowcaseItem) -> Unit)? = null
) {
    val bgColors = LocalBgColors.current
    val (ctaLabel, ctaIcon) = when {
        app.kind == PortfolioAppKind.LIVE ->
            stringResource(Res.string.profile_cta_get_on_play) to ProfileIcons.GooglePlay
        app.kind == PortfolioAppKind.TESTING ->
            stringResource(Res.string.profile_cta_join_test) to ProfileIcons.Flask
        app.externalUrl?.contains("play.google.com") == true ->
            stringResource(Res.string.profile_cta_get_on_play) to ProfileIcons.GooglePlay
        else ->
            stringResource(Res.string.profile_cta_open_project) to ProfileIcons.OpenInNew
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppIconView(
                    iconUrl = app.iconUrl,
                    title = app.title,
                    size = 52.dp,
                    cornerRadius = 14.dp
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = app.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = app.category,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        PortfolioStatusBadge(kind = app.kind, longLabel = false)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PlayStoreStatsRow(stats = stats)

                if (!app.packageName.isNullOrBlank()) {
                    Text(
                        text = app.packageName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (app.summary.isNotBlank()) {
                    Text(
                        text = app.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (app.screenshotUrls.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        app.screenshotUrls.forEachIndexed { idx, url ->
                            BgNetworkImage(
                                imageUrl = url,
                                contentDescription = "${app.title} screenshot ${idx + 1}",
                                cornerRadius = 12.dp,
                                modifier = Modifier
                                    .width(128.dp)
                                    .height(206.dp),
                                onClick = { onPreviewScreenshot(url) }
                            )
                        }
                    }
                }

                PortfolioPrimaryButton(
                    text = ctaLabel,
                    icon = ctaIcon,
                    onClick = {
                        onDismiss()
                        onPrimaryAction()
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (isOwner) {
                    HorizontalDivider(color = bgColors.cardBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PortfolioSecondaryButton(
                            text = if (isCurrentlyFeatured) {
                                stringResource(Res.string.profile_badge_featured)
                            } else {
                                stringResource(Res.string.profile_btn_pin_featured)
                            },
                            icon = if (isCurrentlyFeatured) ProfileIcons.Check else ProfileIcons.Pin,
                            tint = if (isCurrentlyFeatured) bgColors.verified else MaterialTheme.colorScheme.onSurface,
                            onClick = {
                                if (!isCurrentlyFeatured) {
                                    onDismiss()
                                    onPinFeatured()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )

                        val showcase = app.showcaseItem
                        if (showcase != null && onEditShowcase != null) {
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onEditShowcase(showcase)
                                },
                                modifier = Modifier.height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, bgColors.cardBorder)
                            ) {
                                Icon(
                                    imageVector = ProfileIcons.Edit,
                                    contentDescription = "Edit",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        if (showcase != null && onDeleteShowcase != null) {
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onDeleteShowcase(showcase)
                                },
                                modifier = Modifier.height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
                            ) {
                                Icon(
                                    imageVector = ProfileIcons.Delete,
                                    contentDescription = "Delete",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.common_cancel))
            }
        }
    )
}

@Composable
fun EditDeveloperProfileDialog(
    profile: PublicDeveloperProfile,
    allApps: List<PortfolioApp>,
    appListingRepository: AppListingRepository,
    onDismiss: () -> Unit,
    onSaved: (DeveloperProfileLookupResult, String?) -> Unit,
    onError: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val bgColors = LocalBgColors.current
    var bio by remember(profile) { mutableStateOf(profile.bio) }
    var avatarUrl by remember(profile) { mutableStateOf(profile.avatarUrl) }
    var avatarPreviewBytes by remember { mutableStateOf<ByteArray?>(null) }
    var websiteUrl by remember(profile) { mutableStateOf(profile.websiteUrl.orEmpty()) }
    var githubUrl by remember(profile) { mutableStateOf(profile.githubUrl.orEmpty()) }
    var xUrl by remember(profile) { mutableStateOf(profile.xUrl.orEmpty()) }
    var blueskyUrl by remember(profile) { mutableStateOf(profile.blueskyUrl.orEmpty()) }
    var mastodonUrl by remember(profile) { mutableStateOf(profile.mastodonUrl.orEmpty()) }
    var playDevUrl by remember(profile) { mutableStateOf(profile.playDeveloperUrl.orEmpty()) }
    var isPublic by remember(profile) { mutableStateOf(profile.isProfilePublic) }
    var featuredRef by remember(profile) { mutableStateOf(profile.featuredAppRef) }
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

                if (allApps.isNotEmpty()) {
                    Text(
                        text = stringResource(Res.string.profile_section_featured),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val autoSelected = featuredRef == null
                        FeaturedChoiceChip(
                            label = stringResource(Res.string.profile_featured_auto_option),
                            selected = autoSelected,
                            borderColor = if (autoSelected) MaterialTheme.colorScheme.primary else bgColors.cardBorder,
                            onClick = { featuredRef = null }
                        )
                        allApps.forEach { app ->
                            val isSelected = featuredRef == app.ref
                            FeaturedChoiceChip(
                                label = app.title,
                                selected = isSelected,
                                borderColor = if (isSelected) MaterialTheme.colorScheme.primary else bgColors.cardBorder,
                                onClick = { featuredRef = app.ref }
                            )
                        }
                    }
                }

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
                OutlinedTextField(
                    value = blueskyUrl,
                    onValueChange = { blueskyUrl = it.take(250) },
                    label = { Text("Bluesky URL or @handle") },
                    placeholder = { Text("https://bsky.app/profile/you.bsky.social") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = mastodonUrl,
                    onValueChange = { mastodonUrl = it.take(250) },
                    label = { Text("Mastodon URL or @user@server") },
                    placeholder = { Text("https://androiddev.social/@you") },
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
                        if (featuredRef != profile.featuredAppRef) {
                            appListingRepository.setFeaturedPortfolioApp(featuredRef)
                        }
                        appListingRepository.updateDeveloperProfile(
                            bio = bio,
                            avatarUrl = avatarUrl,
                            websiteUrl = websiteUrl.trim().ifBlank { null },
                            githubUrl = githubUrl.trim().ifBlank { null },
                            xUrl = xUrl.trim().ifBlank { null },
                            blueskyUrl = blueskyUrl.trim().ifBlank { null },
                            mastodonUrl = mastodonUrl.trim().ifBlank { null },
                            playDeveloperUrl = playDevUrl.trim().ifBlank { null },
                            isProfilePublic = isPublic
                        ).fold(
                            onSuccess = { res ->
                                isSaving = false
                                onSaved(res, featuredRef)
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
private fun FeaturedChoiceChip(
    label: String,
    selected: Boolean,
    borderColor: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            maxLines = 1
        )
    }
}

@Composable
fun UpsertShowcaseItemDialog(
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
                                    Text("×", color = Color.White, style = MaterialTheme.typography.labelSmall)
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

@Composable
fun ReportDeveloperProfileDialog(
    username: String,
    appListingRepository: AppListingRepository,
    onDismiss: () -> Unit,
    onReported: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var reportReason by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Text(
                stringResource(Res.string.profile_report_title, username),
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Spacer(modifier = Modifier.height(2.dp))
                OutlinedTextField(
                    value = reportReason,
                    onValueChange = { reportReason = it.take(180) },
                    label = { Text(stringResource(Res.string.profile_report_reason_label)) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isSubmitting) return@Button
                    isSubmitting = true
                    scope.launch {
                        appListingRepository.reportDeveloperProfile(
                            username,
                            reportReason.ifBlank { "Flagged profile" }
                        )
                        isSubmitting = false
                        onReported()
                    }
                },
                enabled = !isSubmitting
            ) {
                Text(stringResource(Res.string.profile_btn_report))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text(stringResource(Res.string.common_cancel))
            }
        }
    )
}
