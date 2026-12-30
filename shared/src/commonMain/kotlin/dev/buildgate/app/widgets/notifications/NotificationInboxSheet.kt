package dev.buildgate.app.widgets.notifications

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.notification.model.AppNotification
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgButton
import dev.buildgate.app.shared.designsystem.BgButtonStyle
import dev.buildgate.app.shared.designsystem.BgEmptyState
import dev.buildgate.app.shared.designsystem.BgIconButton
import dev.buildgate.app.shared.designsystem.BgIconTile
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.BgRow
import dev.buildgate.app.shared.designsystem.BgSectionHeader
import dev.buildgate.app.shared.designsystem.BgStage
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.designsystem.alignQuietButtons
import org.jetbrains.compose.resources.stringResource

@Composable
fun NotificationBellButton(
    unreadCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(onClick = onClick, modifier = modifier) {
        BadgedBox(badge = { if (unreadCount > 0) UnreadCount(unreadCount) }) {
            Icon(
                BgIcons.Bell,
                contentDescription = stringResource(Res.string.notifications_title),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
fun UnreadCount(count: Int) {
    val colors = LocalBgColors.current
    Badge(containerColor = colors.today, contentColor = colors.onToday) {
        Text(if (count > 99) "99+" else count.toString())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationInboxSheet(
    notifications: List<AppNotification>,
    onRefresh: () -> Unit,
    onMarkAllRead: () -> Unit,
    onOpenNotification: (AppNotification) -> Unit,
    onDeleteNotification: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val unreadCount = notifications.count { !it.isRead }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)
        ) {
            BgSectionHeader(
                title = stringResource(Res.string.notifications_title),
                supporting = if (unreadCount > 0) {
                    stringResource(Res.string.notifications_unread_count, unreadCount)
                } else {
                    stringResource(Res.string.notifications_all_caught_up)
                },
                trailing = { BgIconButton(BgIcons.Refresh, stringResource(Res.string.common_refresh), onRefresh) }
            )
            if (unreadCount > 0) {
                BgButton(
                    text = stringResource(Res.string.notifications_mark_all_read),
                    icon = BgIcons.Check,
                    onClick = onMarkAllRead,
                    style = BgButtonStyle.QUIET,
                    modifier = Modifier.alignQuietButtons()
                )
            }

            if (notifications.isEmpty()) {
                BgEmptyState(
                    title = stringResource(Res.string.notifications_empty_title),
                    body = stringResource(Res.string.notifications_empty_body)
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
                    items(notifications, key = { it.id }) { item ->
                        NotificationRow(
                            item = item,
                            onOpen = { onOpenNotification(item) },
                            onDelete = { onDeleteNotification(item.id) }
                        )
                    }
                }
            }
        }
    }
}

/** Unread ones carry a colored tile; read ones go neutral. */
@Composable
private fun NotificationRow(item: AppNotification, onOpen: () -> Unit, onDelete: () -> Unit) {
    val colors = LocalBgColors.current
    val scheme = MaterialTheme.colorScheme
    val (icon, color) = when (item.type) {
        "KARMA_BOUNTY" -> BgIcons.Bolt to colors.today
        "NEW_FEEDBACK" -> BgStage.FOUND.icon to BgStage.FOUND.color
        "FEEDBACK_REPLY" -> BgIcons.Chat to BgStage.FIXED.color
        "FEEDBACK_STATUS" -> BgIcons.Check to colors.done
        "PROFILE" -> BgIcons.Person to colors.done
        else -> BgIcons.Bell to colors.today
    }
    BgRow(
        title = item.title,
        supporting = item.body,
        leading = {
            if (item.isRead) BgIconTile(scheme.surfaceVariant, icon, tint = scheme.onSurfaceVariant) else BgIconTile(color, icon)
        },
        trailing = { BgIconButton(BgIcons.Close, stringResource(Res.string.notifications_delete), onDelete) },
        onClick = onOpen
    )
}
