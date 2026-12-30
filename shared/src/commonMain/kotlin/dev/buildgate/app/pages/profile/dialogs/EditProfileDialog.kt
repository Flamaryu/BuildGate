package dev.buildgate.app.pages.profile.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.applisting.repository.AppListingRepository
import dev.buildgate.app.entities.testerprofile.model.DeveloperProfileLookupResult
import dev.buildgate.app.entities.testerprofile.model.PublicDeveloperProfile
import dev.buildgate.app.entities.testerprofile.model.SocialLinks
import dev.buildgate.app.entities.testerprofile.model.SocialNetwork
import dev.buildgate.app.entities.testerprofile.model.normalizeSocialLink
import dev.buildgate.app.pages.profile.model.PortfolioApp
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgAvatar
import dev.buildgate.app.shared.designsystem.BgButton
import dev.buildgate.app.shared.designsystem.BgButtonStyle
import dev.buildgate.app.shared.designsystem.BgDialog
import dev.buildgate.app.shared.designsystem.BgSectionHeader
import dev.buildgate.app.shared.designsystem.BgSwitchRow
import dev.buildgate.app.shared.designsystem.BgTab
import dev.buildgate.app.shared.designsystem.BgTextField
import dev.buildgate.app.shared.media.PhotoCrop
import dev.buildgate.app.shared.media.cropPhoto
import dev.buildgate.app.shared.media.encodeJpeg
import dev.buildgate.app.shared.media.rememberPhotoPicker
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private const val BioLimit = 280

/** Photo, bio, links, featured app and visibility. Problems show inside the dialog, next to their field. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditDeveloperProfileDialog(
    profile: PublicDeveloperProfile,
    allApps: List<PortfolioApp>,
    supportsReddit: Boolean,
    appListingRepository: AppListingRepository,
    onDismiss: () -> Unit,
    onSaved: (DeveloperProfileLookupResult, String?) -> Unit
) {
    val scope = rememberCoroutineScope()
    var bio by remember(profile) { mutableStateOf(profile.bio) }
    var avatarUrl by remember(profile) { mutableStateOf(profile.avatarUrl) }
    var avatarPreview by remember { mutableStateOf<ByteArray?>(null) }
    var photoToCrop by remember { mutableStateOf<ImageBitmap?>(null) }
    var photoError by remember { mutableStateOf<String?>(null) }
    var websiteUrl by remember(profile) { mutableStateOf(profile.websiteUrl.orEmpty()) }
    var playDevUrl by remember(profile) { mutableStateOf(profile.playDeveloperUrl.orEmpty()) }
    val social = remember(profile) {
        mutableStateMapOf(
            SocialNetwork.BLUESKY to profile.blueskyUrl.orEmpty(),
            SocialNetwork.MASTODON to profile.mastodonUrl.orEmpty(),
            SocialNetwork.REDDIT to profile.redditUrl.orEmpty(),
            SocialNetwork.GITHUB to profile.githubUrl.orEmpty(),
            SocialNetwork.X to profile.xUrl.orEmpty()
        )
    }
    val networks = SocialNetwork.entries.filter { it != SocialNetwork.REDDIT || supportsReddit }
    var invalid by remember { mutableStateOf(emptySet<SocialNetwork>()) }
    val fieldPositions = remember { SocialNetwork.entries.associateWith { BringIntoViewRequester() } }
    var isPublic by remember(profile) { mutableStateOf(profile.isProfilePublic) }
    var featuredRef by remember(profile) { mutableStateOf(profile.featuredAppRef) }
    var error by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var isUploading by remember { mutableStateOf(false) }

    val photoFailed = stringResource(Res.string.profile_photo_failed)
    val saveFailed = stringResource(Res.string.profile_save_failed)

    val photoUnreadable = stringResource(Res.string.profile_photo_unreadable)
    val pickPhoto = rememberPhotoPicker(
        onPicked = {
            photoError = null
            photoToCrop = it
        },
        onUnreadable = { photoError = photoUnreadable }
    )

    fun usePhoto(photo: ImageBitmap, crop: PhotoCrop) {
        photoToCrop = null
        val bytes = runCatching { encodeJpeg(cropPhoto(photo, crop)) }.getOrNull()
        if (bytes == null) {
            photoError = photoUnreadable
            return
        }
        avatarPreview = bytes
        isUploading = true
        scope.launch {
            appListingRepository.uploadAppIcon("avatar_${profile.username}", bytes, "photo.jpg", "image/jpeg")
                .onSuccess { avatarUrl = it }
                .onFailure {
                    avatarPreview = null
                    photoError = photoFailed
                }
            isUploading = false
        }
    }

    fun save() {
        val links = networks.associateWith { normalizeSocialLink(it, social[it].orEmpty()) }
        invalid = links.filterValues { it == null }.keys
        invalid.firstOrNull()?.let { first ->
            scope.launch { fieldPositions.getValue(first).bringIntoView() }
            return
        }
        isSaving = true
        error = null
        scope.launch {
            if (featuredRef != profile.featuredAppRef) appListingRepository.setFeaturedPortfolioApp(featuredRef)
            appListingRepository.updateDeveloperProfile(
                bio = bio,
                avatarUrl = avatarUrl,
                websiteUrl = websiteUrl.asHttps(),
                githubUrl = links[SocialNetwork.GITHUB]?.ifBlank { null },
                xUrl = links[SocialNetwork.X]?.ifBlank { null },
                playDeveloperUrl = playDevUrl.asHttps(),
                isProfilePublic = isPublic,
                socialLinks = SocialLinks(
                    bluesky = links[SocialNetwork.BLUESKY].orEmpty(),
                    mastodon = links[SocialNetwork.MASTODON].orEmpty(),
                    reddit = links[SocialNetwork.REDDIT]
                )
            ).onSuccess { onSaved(it, featuredRef) }
                .onFailure { error = it.message ?: saveFailed }
            isSaving = false
        }
    }

    BgDialog(
        title = stringResource(Res.string.profile_btn_edit),
        confirmText = if (isSaving) stringResource(Res.string.common_saving) else stringResource(Res.string.common_save),
        onConfirm = ::save,
        dismissText = stringResource(Res.string.common_cancel),
        onDismiss = onDismiss,
        canConfirm = !isSaving && !isUploading,
        canDismiss = !isSaving && !isUploading
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            BgAvatar(handle = profile.username, avatarUrl = avatarUrl, previewBytes = avatarPreview, size = 64.dp)
            BgButton(
                text = if (isUploading) stringResource(Res.string.common_saving) else stringResource(Res.string.profile_btn_upload_avatar),
                onClick = pickPhoto,
                style = BgButtonStyle.SECONDARY,
                enabled = !isUploading && !isSaving
            )
        }
        photoError?.let { ErrorText(it) }

        BgTextField(
            value = bio,
            onValueChange = { bio = it.take(BioLimit) },
            label = stringResource(Res.string.profile_field_bio),
            supporting = "${bio.length}/$BioLimit",
            minLines = 3
        )

        BgSectionHeader(stringResource(Res.string.profile_links_title), supporting = stringResource(Res.string.profile_links_hint))
        networks.forEach { network ->
            BgTextField(
                value = social[network].orEmpty(),
                onValueChange = {
                    social[network] = it.take(250)
                    invalid = invalid - network
                },
                label = network.label,
                placeholder = network.example,
                supporting = if (network in invalid) stringResource(Res.string.profile_link_error, network.example) else null,
                isError = network in invalid,
                modifier = Modifier.bringIntoViewRequester(fieldPositions.getValue(network))
            )
        }
        BgTextField(
            value = playDevUrl,
            onValueChange = { playDevUrl = it.take(250) },
            label = stringResource(Res.string.profile_field_play_url),
            placeholder = "https://play.google.com/store/apps/dev?id="
        )
        BgTextField(
            value = websiteUrl,
            onValueChange = { websiteUrl = it.take(250) },
            label = stringResource(Res.string.profile_field_website),
            placeholder = "https://"
        )

        if (allApps.size > 1) {
            BgSectionHeader(stringResource(Res.string.profile_section_featured))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val unselected = MaterialTheme.colorScheme.surfaceVariant
                BgTab(
                    stringResource(Res.string.profile_featured_auto_option), featuredRef == null, { featuredRef = null },
                    containerColor = unselected
                )
                allApps.forEach { app ->
                    BgTab(app.title, featuredRef == app.ref, { featuredRef = app.ref }, containerColor = unselected)
                }
            }
        }

        Column {
            BgSwitchRow(
                title = stringResource(Res.string.profile_field_public_toggle),
                supporting = stringResource(Res.string.profile_field_public_hint),
                isOn = isPublic,
                onChange = { isPublic = it },
                showDivider = false
            )
        }

        error?.let { ErrorText(it) }
    }

    photoToCrop?.let { photo ->
        PhotoCropDialog(photo, onUse = { usePhoto(photo, it) }, onDismiss = { photoToCrop = null })
    }
}

@Composable
private fun ErrorText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    )
}

/** Adds https:// when someone types a bare address. Null when empty. */
private fun String.asHttps(): String? {
    val text = trim()
    return when {
        text.isEmpty() -> null
        "://" in text -> text
        else -> "https://$text"
    }
}
