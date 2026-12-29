package dev.buildgate.app.pages.triageboard.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.enrollment.domain.TestStanding
import dev.buildgate.app.entities.enrollment.domain.TestedListing
import dev.buildgate.app.resources.*
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.BgIconButton
import dev.buildgate.app.shared.designsystem.BgButtonStyle
import dev.buildgate.app.shared.designsystem.BgButton
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun DesktopAppSwitcherPanel(
    selectedApp: AppListing,
    ownedApps: List<AppListing>,
    enrolledApps: List<AppListing>,
    pastTests: List<TestedListing>,
    onSelectApp: (String) -> Unit,
    onPublishNewApp: () -> Unit
) {
    var isCollapsed by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var publishedExpanded by remember { mutableStateOf(true) }
    var testingExpanded by remember { mutableStateOf(true) }
    var graduatedExpanded by remember { mutableStateOf(false) }
    var pastExpanded by remember { mutableStateOf(false) }

    val activeOwned = remember(ownedApps) { ownedApps.filter { !it.isGraduated } }
    val graduatedOwned = remember(ownedApps) { ownedApps.filter { it.isGraduated } }
    val activeEnrolled = remember(enrolledApps) { enrolledApps.filter { !it.isGraduated } }
    val totalCount = ownedApps.size + activeEnrolled.size + pastTests.size

    val q = searchQuery.trim().lowercase()
    val filteredActiveOwned = activeOwned.filter { q.isBlank() || it.title.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
    val filteredGraduatedOwned = graduatedOwned.filter { q.isBlank() || it.title.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
    val filteredTesting = activeEnrolled.filter { q.isBlank() || it.title.lowercase().contains(q) || it.packageName.lowercase().contains(q) }

    val filteredPast = pastTests.filter { (app, _) -> q.isBlank() || app.title.lowercase().contains(q) || app.packageName.lowercase().contains(q) }

    if (isCollapsed) {
        Surface(
            modifier = Modifier
                .width(46.dp)
                .fillMaxHeight(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BgIconButton(BgIcons.SidebarOpen, stringResource(Res.string.shell_expand_sidebar), { isCollapsed = false })
                Text(
                    text = "${activeOwned.size}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        return
    }

    Surface(
        modifier = Modifier
            .width(236.dp)
            .fillMaxHeight(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(Res.string.triage_workspace_header),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    BgIconButton(BgIcons.SidebarClose, stringResource(Res.string.shell_collapse_sidebar), { isCollapsed = true })
                }

                if (totalCount > 4) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(Res.string.triage_filter_apps), style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                if (filteredActiveOwned.isNotEmpty()) {
                    WorkspaceGroupHeader(
                        label = stringResource(Res.string.triage_group_published, filteredActiveOwned.size),
                        expanded = publishedExpanded || q.isNotBlank(),
                        accent = MaterialTheme.colorScheme.primary,
                        onToggle = { publishedExpanded = !publishedExpanded }
                    )
                    if (publishedExpanded || q.isNotBlank()) {
                        filteredActiveOwned.forEach { app ->
                            AppSwitcherTile(
                                app = app,
                                isSelected = app.id == selectedApp.id,
                                roleBadge = stringResource(Res.string.triage_role_owner),
                                onClick = { onSelectApp(app.id) }
                            )
                        }
                    }
                }

                if (filteredTesting.isNotEmpty()) {
                    if (filteredActiveOwned.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    }
                    WorkspaceGroupHeader(
                        label = stringResource(Res.string.triage_group_testing, filteredTesting.size),
                        expanded = testingExpanded || q.isNotBlank(),
                        accent = MaterialTheme.colorScheme.onSurfaceVariant,
                        onToggle = { testingExpanded = !testingExpanded }
                    )
                    if (testingExpanded || q.isNotBlank()) {
                        filteredTesting.forEach { app ->
                            AppSwitcherTile(
                                app = app,
                                isSelected = app.id == selectedApp.id,
                                roleBadge = stringResource(Res.string.triage_role_tester),
                                onClick = { onSelectApp(app.id) }
                            )
                        }
                    }
                }

                if (filteredGraduatedOwned.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    WorkspaceGroupHeader(
                        label = stringResource(Res.string.triage_group_live, filteredGraduatedOwned.size),
                        expanded = graduatedExpanded || q.isNotBlank() || graduatedOwned.any { it.id == selectedApp.id },
                        accent = MaterialTheme.colorScheme.tertiary,
                        onToggle = { graduatedExpanded = !graduatedExpanded }
                    )
                    if (graduatedExpanded || q.isNotBlank() || graduatedOwned.any { it.id == selectedApp.id }) {
                        filteredGraduatedOwned.forEach { app ->
                            AppSwitcherTile(
                                app = app,
                                isSelected = app.id == selectedApp.id,
                                roleBadge = stringResource(Res.string.triage_role_live),
                                onClick = { onSelectApp(app.id) }
                            )
                        }
                    }
                }

                // Closed by default, so it never competes with work that is still open.
                if (filteredPast.isNotEmpty()) {
                    val isOpen = pastExpanded || q.isNotBlank() || pastTests.any { it.app.id == selectedApp.id }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    WorkspaceGroupHeader(
                        label = stringResource(Res.string.triage_group_past, filteredPast.size),
                        expanded = isOpen,
                        accent = MaterialTheme.colorScheme.onSurfaceVariant,
                        onToggle = { pastExpanded = !pastExpanded }
                    )
                    if (isOpen) {
                        filteredPast.forEach { (app, standing) ->
                            AppSwitcherTile(
                                app = app,
                                isSelected = app.id == selectedApp.id,
                                roleBadge = standing.label(),
                                onClick = { onSelectApp(app.id) }
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                BgButton(
                    text = stringResource(Res.string.triage_btn_publish_new),
                    onClick = onPublishNewApp,
                    modifier = Modifier.fillMaxWidth(),
                    style = BgButtonStyle.SECONDARY
                )
            }
        }
    }
}

@Composable
private fun TestStanding.label(): String = stringResource(
    when (this) {
        TestStanding.RUNNING -> Res.string.triage_role_tester
        TestStanding.FINISHED -> Res.string.triage_past_finished
        TestStanding.LEFT -> Res.string.triage_past_left
        TestStanding.WENT_LIVE -> Res.string.triage_role_live
        TestStanding.CLOSED -> Res.string.triage_past_closed
    }
)

@Composable
internal fun WorkspaceGroupHeader(
    label: String,
    expanded: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
            softWrap = false
        )
        Icon(
            if (expanded) BgIcons.ChevronDown else BgIcons.ChevronRight,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
internal fun AppSwitcherTile(
    app: AppListing,
    isSelected: Boolean,
    roleBadge: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) MaterialTheme.colorScheme.surface
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 2.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            dev.buildgate.app.shared.ui.AppIconView(
                iconUrl = app.iconUrl,
                title = app.title,
                size = 28.dp,
                cornerRadius = 7.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = app.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = app.currentBuildVersion,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            app.isGraduated -> stringResource(Res.string.discover_graduated_badge)
                            app.isLiveUnmarked -> stringResource(Res.string.live_unmarked_badge)
                            app.isTestOver -> stringResource(Res.string.test_closed_title)
                            else -> stringResource(Res.string.triage_slots_count, app.activeTestersCount, app.targetTesters)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = roleBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when (roleBadge) {
                            "Owner" -> MaterialTheme.colorScheme.tertiary
                            "Live" -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
internal fun GroupedAppPickerBar(
    selectedApp: AppListing,
    canTriage: Boolean,
    ownedApps: List<AppListing>,
    enrolledApps: List<AppListing>,
    pastTests: List<TestedListing>,
    onSelectApp: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val activeOwned = remember(ownedApps) { ownedApps.filter { !it.isGraduated } }
    val graduatedOwned = remember(ownedApps) { ownedApps.filter { it.isGraduated } }
    val activeEnrolled = remember(enrolledApps) { enrolledApps.filter { !it.isGraduated } }
    val totalScoped = activeOwned.size + activeEnrolled.size + graduatedOwned.size + pastTests.size
    val bgColors = dev.buildgate.app.shared.designsystem.LocalBgColors.current

    Box(modifier = Modifier.fillMaxWidth()) {
        dev.buildgate.app.shared.designsystem.BgCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 11.dp),
            onClick = if (totalScoped > 1) ({ expanded = true }) else null
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedApp.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = if (totalScoped > 1) stringResource(Res.string.triage_picker_switch_hint, totalScoped) else selectedApp.packageName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val (badgeLabel, badgeBg, badgeFg) = when {
                    selectedApp.isGraduated && canTriage -> Triple(
                        stringResource(Res.string.triage_picker_badge_graduated),
                        bgColors.doneContainer,
                        bgColors.doneText
                    )
                    canTriage -> Triple(
                        stringResource(Res.string.triage_picker_badge_owner),
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    else -> Triple(
                        stringResource(Res.string.triage_picker_badge_readonly),
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                dev.buildgate.app.shared.designsystem.BgTag(
                    text = badgeLabel,
                    containerColor = badgeBg,
                    contentColor = badgeFg
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = {
                expanded = false
                searchQuery = ""
            }
        ) {
            if (totalScoped > 5) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text(stringResource(Res.string.triage_picker_filter_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            val q = searchQuery.trim().lowercase()
            val filteredActiveOwned = activeOwned.filter { q.isBlank() || it.title.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
            val filteredEnrolled = activeEnrolled.filter { q.isBlank() || it.title.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
            val filteredGraduatedOwned = graduatedOwned.filter { q.isBlank() || it.title.lowercase().contains(q) || it.packageName.lowercase().contains(q) }

            // 1. My Apps (Currently in Closed Testing / Working On) — Top
            if (filteredActiveOwned.isNotEmpty()) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(Res.string.triage_picker_header_owned, filteredActiveOwned.size),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    },
                    onClick = {},
                    enabled = false
                )
                filteredActiveOwned.forEach { app ->
                    val isSelected = app.id == selectedApp.id
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "🛠️ ${app.title} (${app.currentBuildVersion})" + if (isSelected) "  ✓" else "",
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = {
                            onSelectApp(app.id)
                            expanded = false
                            searchQuery = ""
                        }
                    )
                }
            }

            // 2. Apps I'm Testing — Middle
            if (filteredEnrolled.isNotEmpty()) {
                if (filteredActiveOwned.isNotEmpty()) HorizontalDivider()
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(Res.string.triage_picker_header_testing, filteredEnrolled.size),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    onClick = {},
                    enabled = false
                )
                filteredEnrolled.forEach { app ->
                    val isSelected = app.id == selectedApp.id
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "🧪 ${app.title} (${app.currentBuildVersion})" + if (isSelected) "  ✓" else "",
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = {
                            onSelectApp(app.id)
                            expanded = false
                            searchQuery = ""
                        }
                    )
                }
            }

            // 3. Published Apps (Graduated / Closed to Testing) — Bottom
            if (filteredGraduatedOwned.isNotEmpty()) {
                if (filteredActiveOwned.isNotEmpty() || filteredEnrolled.isNotEmpty()) HorizontalDivider()
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(Res.string.triage_picker_header_graduated, filteredGraduatedOwned.size),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = bgColors.doneText
                        )
                    },
                    onClick = {},
                    enabled = false
                )
                filteredGraduatedOwned.forEach { app ->
                    val isSelected = app.id == selectedApp.id
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "🏆 ${app.title} (${app.currentBuildVersion})" + if (isSelected) "  ✓" else "",
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isSelected) bgColors.doneText else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = {
                            onSelectApp(app.id)
                            expanded = false
                            searchQuery = ""
                        }
                    )
                }
            }

            // 4. Tests that are over: finished, left, or live now
            val filteredPast = pastTests.filter { (app, _) -> q.isBlank() || app.title.lowercase().contains(q) || app.packageName.lowercase().contains(q) }
            if (filteredPast.isNotEmpty()) {
                HorizontalDivider()
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(Res.string.triage_group_past, filteredPast.size),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    onClick = {},
                    enabled = false
                )
                filteredPast.forEach { (app, standing) ->
                    val isSelected = app.id == selectedApp.id
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "${app.title} (${standing.label()})" + if (isSelected) "  ✓" else "",
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        onClick = {
                            onSelectApp(app.id)
                            expanded = false
                            searchQuery = ""
                        }
                    )
                }
            }
        }
    }
}
