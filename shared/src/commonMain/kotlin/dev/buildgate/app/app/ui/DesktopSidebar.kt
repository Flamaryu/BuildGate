package dev.buildgate.app.app.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.buildgate.app.app.navigation.TopLevelTab
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgAvatar
import dev.buildgate.app.shared.designsystem.BgIconButton
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.BgRadius
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.theme.BuildGateThemeMode
import dev.buildgate.app.shared.ui.BuildGateLogo
import dev.buildgate.app.widgets.notifications.UnreadCount
import org.jetbrains.compose.resources.stringResource

internal val TopLevelTab.navIcon: ImageVector
    get() = when (this) {
        TopLevelTab.DISCOVERY -> BgIcons.Discover
        TopLevelTab.DAILY_QUEUE -> BgIcons.Queue
        TopLevelTab.TRIAGE_BOARD -> BgIcons.Hub
        TopLevelTab.PUBLISH_APP -> BgIcons.Publish
        TopLevelTab.ACCOUNT -> BgIcons.Person
    }

private val BuildGateThemeMode.navIcon: ImageVector
    get() = when (this) {
        BuildGateThemeMode.SYSTEM -> BgIcons.Computer
        BuildGateThemeMode.LIGHT -> BgIcons.Sun
        BuildGateThemeMode.DARK -> BgIcons.Moon
        BuildGateThemeMode.OLED -> BgIcons.Contrast
    }

/** Navigation for wide windows: places at the top, you and your settings at the bottom. */
@Composable
internal fun DesktopSidebar(
    activeTab: TopLevelTab,
    tabs: List<TopLevelTab>,
    isCollapsed: Boolean,
    onToggleCollapse: () -> Unit,
    isSignedIn: Boolean,
    isDemoMode: Boolean,
    username: String,
    avatarUrl: String?,
    karmaPoints: Int,
    themeMode: BuildGateThemeMode,
    onCycleTheme: () -> Unit,
    unreadNotificationCount: Int,
    onOpenNotifications: () -> Unit,
    onOpenKarmaInfo: () -> Unit,
    onOpenDeveloperProfile: (String) -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenSupportTip: (() -> Unit)?,
    onTabSelected: (TopLevelTab) -> Unit
) {
    val width by animateDpAsState(targetValue = if (isCollapsed) 72.dp else 232.dp)

    Surface(Modifier.width(width).fillMaxHeight(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 16.dp)) {
            SidebarHeader(isCollapsed, onToggleCollapse)
            Column(
                modifier = Modifier.weight(1f).padding(top = 16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                tabs.forEach { tab ->
                    SidebarItem(
                        icon = tab.navIcon,
                        label = stringResource(
                            when (tab) {
                                TopLevelTab.DISCOVERY -> Res.string.nav_discover
                                TopLevelTab.DAILY_QUEUE -> Res.string.nav_daily_queue
                                TopLevelTab.TRIAGE_BOARD -> Res.string.nav_dev_hub
                                TopLevelTab.PUBLISH_APP -> Res.string.nav_publish_app
                                TopLevelTab.ACCOUNT -> Res.string.nav_account
                            }
                        ),
                        isCollapsed = isCollapsed,
                        isSelected = tab == activeTab,
                        onClick = { onTabSelected(tab) }
                    )
                }
                if (isSignedIn) {
                    SidebarItem(
                        icon = BgIcons.Bell,
                        label = stringResource(Res.string.notifications_title),
                        isCollapsed = isCollapsed,
                        badgeCount = unreadNotificationCount,
                        onClick = onOpenNotifications
                    )
                }
            }
            HorizontalDivider(color = LocalBgColors.current.line)
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (isSignedIn) {
                    SidebarProfile(isCollapsed, isDemoMode, username, avatarUrl) { onOpenDeveloperProfile(username) }
                    SidebarItem(
                        icon = BgIcons.Bolt,
                        label = stringResource(Res.string.shell_karma_points, karmaPoints),
                        isCollapsed = isCollapsed,
                        onClick = onOpenKarmaInfo
                    )
                } else {
                    SidebarItem(
                        icon = BgIcons.Person,
                        label = stringResource(Res.string.shell_click_to_sign_in),
                        isCollapsed = isCollapsed,
                        onClick = { onTabSelected(TopLevelTab.ACCOUNT) }
                    )
                }
                SidebarItem(
                    icon = themeMode.navIcon,
                    label = stringResource(Res.string.shell_theme_label, themeMode.label),
                    isCollapsed = isCollapsed,
                    onClick = onCycleTheme
                )
                SidebarItem(BgIcons.Lock, stringResource(Res.string.shell_privacy_policy), isCollapsed, onClick = onOpenPrivacyPolicy)
                if (onOpenSupportTip != null) {
                    SidebarItem(BgIcons.Coffee, stringResource(Res.string.shell_support_kofi), isCollapsed, onClick = onOpenSupportTip)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.SidebarHeader(isCollapsed: Boolean, onToggleCollapse: () -> Unit) {
    val toggle: @Composable () -> Unit = {
        BgIconButton(
            icon = if (isCollapsed) BgIcons.SidebarOpen else BgIcons.SidebarClose,
            contentDescription = stringResource(
                if (isCollapsed) Res.string.shell_expand_sidebar else Res.string.shell_collapse_sidebar
            ),
            onClick = onToggleCollapse
        )
    }
    if (isCollapsed) {
        BuildGateLogo(size = 34.dp, modifier = Modifier.align(Alignment.CenterHorizontally))
        Column(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)) { toggle() }
    } else {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BuildGateLogo(size = 32.dp)
            Text(
                text = stringResource(Res.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(1f).padding(start = 10.dp)
            )
            toggle()
        }
    }
}

@Composable
private fun SidebarItem(
    icon: ImageVector,
    label: String,
    isCollapsed: Boolean,
    isSelected: Boolean = false,
    badgeCount: Int = 0,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val ink = if (isSelected) scheme.onPrimaryContainer else scheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(BgRadius.controlShape)
            .background(if (isSelected) scheme.primaryContainer else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                selected = isSelected
                if (isCollapsed) contentDescription = label
            }
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (isCollapsed) Arrangement.Center else Arrangement.spacedBy(12.dp)
    ) {
        if (isCollapsed && badgeCount > 0) {
            BadgedBox(badge = { UnreadCount(badgeCount) }) {
                Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
            }
        } else {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
        }
        if (!isCollapsed) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (badgeCount > 0) UnreadCount(badgeCount)
        }
    }
}

@Composable
private fun SidebarProfile(
    isCollapsed: Boolean,
    isDemoMode: Boolean,
    username: String,
    avatarUrl: String?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(BgRadius.controlShape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (isCollapsed) Arrangement.Center else Arrangement.spacedBy(10.dp)
    ) {
        BgAvatar(handle = username, avatarUrl = avatarUrl, size = 32.dp)
        if (!isCollapsed) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = username,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isDemoMode) {
                    Text(
                        text = stringResource(Res.string.shell_status_demo),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
