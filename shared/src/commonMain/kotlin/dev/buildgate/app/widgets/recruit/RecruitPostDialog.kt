package dev.buildgate.app.widgets.recruit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.features.recruit.PostVenue
import dev.buildgate.app.features.recruit.recruitPost
import dev.buildgate.app.features.recruit.redditSubmitUrl
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgButton
import dev.buildgate.app.shared.designsystem.BgButtonStyle
import dev.buildgate.app.shared.designsystem.BgDialog
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.BgRadius
import dev.buildgate.app.shared.designsystem.BgTab
import dev.buildgate.app.shared.platform.PlatformVerifier
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** A ready-made post asking for testers: pick the place, see it, copy it. */
@Composable
fun RecruitPostDialog(app: AppListing, testersSoFar: Int, onDismiss: () -> Unit) {
    val platform: PlatformVerifier = koinInject()
    var venue by remember { mutableStateOf(PostVenue.REDDIT) }
    val post = remember(app, testersSoFar, venue) { recruitPost(app, testersSoFar, venue) }
    var copied by remember(post) { mutableStateOf(false) }
    val copyLabel = stringResource(Res.string.hub_btn_copy_post)

    BgDialog(
        title = stringResource(Res.string.recruit_title),
        body = stringResource(Res.string.recruit_body),
        confirmText = if (copied) stringResource(Res.string.hub_copied) else copyLabel,
        onConfirm = {
            platform.copyToClipboard(copyLabel, listOf(post.title, post.body).filter { it.isNotEmpty() }.joinToString("\n\n"))
            copied = true
        },
        dismissText = stringResource(Res.string.common_close),
        onDismiss = onDismiss
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BgTab("Reddit", venue == PostVenue.REDDIT, { venue = PostVenue.REDDIT }, containerColor = MaterialTheme.colorScheme.surfaceVariant)
            BgTab("Discord", venue == PostVenue.DISCORD, { venue = PostVenue.DISCORD }, containerColor = MaterialTheme.colorScheme.surfaceVariant)
        }
        SelectionContainer {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(BgRadius.controlShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .heightIn(max = 300.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val color = MaterialTheme.colorScheme.onSurface
                if (post.title.isNotEmpty()) Text(post.title, style = MaterialTheme.typography.titleSmall, color = color)
                Text(post.body, style = MaterialTheme.typography.bodyMedium, color = color)
            }
        }
        if (venue == PostVenue.REDDIT) {
            BgButton(
                text = stringResource(Res.string.recruit_btn_open_reddit),
                onClick = { platform.openExternalUrl(redditSubmitUrl(post)) },
                modifier = Modifier.fillMaxWidth(),
                style = BgButtonStyle.SECONDARY,
                icon = BgIcons.Reddit
            )
        }
    }
}
