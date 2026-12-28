package dev.buildgate.app.pages.triageboard.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.applisting.model.AppBoostType
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.auth.repository.AuthRepository
import dev.buildgate.app.entities.feedbackitem.model.FeedbackItem
import dev.buildgate.app.entities.feedbackitem.model.FeedbackStatus
import dev.buildgate.app.entities.testmission.model.TestMission
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgButton
import dev.buildgate.app.shared.designsystem.BgButtonStyle
import dev.buildgate.app.shared.designsystem.BgCard
import dev.buildgate.app.shared.designsystem.BgHero
import dev.buildgate.app.shared.designsystem.BgIconButton
import dev.buildgate.app.shared.designsystem.BgIconTile
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.BgPipeline
import dev.buildgate.app.shared.designsystem.BgRow
import dev.buildgate.app.shared.designsystem.BgSectionHeader
import dev.buildgate.app.shared.designsystem.BgStage
import dev.buildgate.app.shared.designsystem.BgStageLabel
import dev.buildgate.app.shared.designsystem.BgTag
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.platform.PlatformVerifier
import dev.buildgate.app.widgets.gate.BuildGateArch
import dev.buildgate.app.widgets.gate.gateStones
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

private const val PLAY_MIN_TESTERS = 12

/** Dev Hub home: the next report to deal with, the pipeline behind it, and how close the app is to shipping. */
@Composable
internal fun DeveloperOverviewTab(
    app: AppListing,
    items: List<FeedbackItem>,
    missions: List<TestMission>,
    enrolledCount: Int,
    bestStreak: Int,
    onAddMissionClick: () -> Unit,
    onEditCampaignClick: () -> Unit,
    onOpenPacketClick: () -> Unit,
    onPurchaseBoost: (AppBoostType) -> Unit,
    onStatusChange: (String, FeedbackStatus) -> Unit,
    onOpenBoard: () -> Unit,
    onInspectIssue: (FeedbackItem) -> Unit
) {
    val queue = workQueue(items)
    val work: @Composable (Modifier) -> Unit = { m ->
        Column(m, verticalArrangement = Arrangement.spacedBy(24.dp)) {
            NextMoveHero(app, queue.firstOrNull(), enrolledCount, onStatusChange, onInspectIssue)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BgSectionHeader(stringResource(Res.string.hub_pipeline))
                BgPipeline(
                    counts = BgStage.entries.associateWith { stage -> items.count { it.status.stage == stage } },
                    onOpen = { onOpenBoard() }
                )
            }
            if (queue.size > 1) UpNext(queue.drop(1).take(3), onInspectIssue)
        }
    }
    val rest: @Composable (Modifier) -> Unit = { m ->
        Column(m, verticalArrangement = Arrangement.spacedBy(24.dp)) {
            ReadyToShip(app, unfixedBugs(items), enrolledCount, bestStreak)
            Tools(missions.size, onAddMissionClick, onEditCampaignClick, onOpenPacketClick)
            InviteTesters(app, enrolledCount)
            Boosts(app, onPurchaseBoost)
            DesktopTip()
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 760.dp
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            if (isWide) {
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    work(Modifier.weight(1.15f))
                    rest(Modifier.weight(1f))
                }
            } else {
                work(Modifier.fillMaxWidth())
                rest(Modifier.fillMaxWidth().padding(top = 24.dp))
            }
        }
    }
}

@Composable
private fun NextMoveHero(
    app: AppListing,
    next: FeedbackItem?,
    enrolledCount: Int,
    onStatusChange: (String, FeedbackStatus) -> Unit,
    onInspectIssue: (FeedbackItem) -> Unit
) {
    if (next == null) {
        val missing = PLAY_MIN_TESTERS - enrolledCount
        BgHero(LocalBgColors.current.done) {
            Icon(BgIcons.Check, contentDescription = null, modifier = Modifier.size(26.dp))
            HeroText(
                title = if (missing > 0) stringResource(Res.string.hub_recruit_title, missing) else stringResource(Res.string.hub_clear_title),
                body = if (missing > 0) stringResource(Res.string.hub_recruit_body) else stringResource(Res.string.hub_clear_body)
            )
            if (missing > 0) CopyButton(stringResource(Res.string.hub_btn_copy_link), app.shareUrl, BgButtonStyle.PRIMARY, Modifier.fillMaxWidth())
        }
        return
    }
    val isNew = next.status == FeedbackStatus.OPEN
    val stage = next.status.stage ?: BgStage.FOUND
    BgHero(stage.color) {
        BgStageLabel(stage)
        HeroText(
            title = next.title,
            body = if (isNew) stringResource(Res.string.hub_found_by, next.authorUsername, next.deviceMetadata.model, next.buildVersion)
            else stringResource(Res.string.hub_confirmed_body)
        )
        BgButton(
            text = stringResource(if (isNew) Res.string.hub_btn_confirm else Res.string.hub_btn_fixed),
            onClick = { onStatusChange(next.id, if (isNew) FeedbackStatus.IN_PROGRESS else FeedbackStatus.FIXED) },
            modifier = Modifier.fillMaxWidth()
        )
        BgButton(
            text = stringResource(Res.string.hub_btn_details),
            onClick = { onInspectIssue(next) },
            modifier = Modifier.fillMaxWidth(),
            style = BgButtonStyle.SECONDARY
        )
    }
}

@Composable
private fun HeroText(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.displaySmall)
        Text(body, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun UpNext(items: List<FeedbackItem>, onInspectIssue: (FeedbackItem) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BgSectionHeader(stringResource(Res.string.hub_up_next))
        ListCard {
            items.forEachIndexed { i, item ->
                val stage = item.status.stage ?: BgStage.FOUND
                BgRow(
                    title = item.title,
                    supporting = stringResource(stage.label) + ", " + item.buildVersion,
                    leading = { BgIconTile(stage.color, stage.icon) },
                    trailing = { Chevron() },
                    showDivider = i < items.lastIndex,
                    onClick = { onInspectIssue(item) }
                )
            }
        }
    }
}

@Composable
private fun ReadyToShip(app: AppListing, looseBugs: Int, enrolledCount: Int, bestStreak: Int) {
    val colors = LocalBgColors.current
    val days = bestStreak.coerceAtMost(app.targetDays)
    BgCard(contentPadding = PaddingValues(18.dp)) {
        Text(stringResource(Res.string.hub_gate_title), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        BuildGateArch(
            stones = gateStones(days, app.targetDays, looseBugs),
            description = stringResource(Res.string.checkin_streak_day, days, app.targetDays),
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 16.dp, bottom = 12.dp)
        )
        Text(
            text = if (looseBugs > 0) stringResource(Res.string.hub_gate_loose) else stringResource(Res.string.hub_gate_solid),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Check(stringResource(Res.string.hub_check_testers), "$enrolledCount / $PLAY_MIN_TESTERS", enrolledCount >= PLAY_MIN_TESTERS)
        Check(stringResource(Res.string.hub_check_days), "$days / ${app.targetDays}", days >= app.targetDays)
        BgRow(
            title = stringResource(Res.string.hub_check_bugs),
            leading = {
                if (looseBugs == 0) BgIconTile(colors.done, BgIcons.Check) else BgIconTile(colors.problem, BgIcons.Alert)
            },
            trailing = { Amount(looseBugs.toString()) },
            showDivider = false
        )
    }
}

@Composable
private fun Check(title: String, value: String, isDone: Boolean) {
    val colors = LocalBgColors.current
    BgRow(
        title = title,
        leading = { if (isDone) BgIconTile(colors.done, BgIcons.Check) else BgIconTile(colors.today, BgIcons.Clock) },
        trailing = { Amount(value) }
    )
}

@Composable
private fun Tools(missionCount: Int, onMissions: () -> Unit, onEdit: () -> Unit, onPacket: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BgSectionHeader(stringResource(Res.string.hub_tools))
        ListCard {
            ToolRow(BgIcons.Target, stringResource(Res.string.hub_tool_missions), onMissions, value = missionCount.toString())
            ToolRow(BgIcons.Edit, stringResource(Res.string.hub_tool_edit), onEdit)
            ToolRow(BgIcons.Document, stringResource(Res.string.hub_tool_packet), onPacket, isLast = true)
        }
    }
}

@Composable
private fun ToolRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    onClick: () -> Unit,
    value: String? = null,
    isLast: Boolean = false
) {
    BgRow(
        title = title,
        leading = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp)) },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (value != null) Amount(value)
                Chevron()
            }
        },
        showDivider = !isLast,
        onClick = onClick
    )
}

@Composable
private fun InviteTesters(app: AppListing, enrolledCount: Int) {
    val slotsOpen = (app.targetTesters - enrolledCount).coerceAtLeast(0)
    val post = buildString {
        appendLine("Looking for Android closed testers for **${app.title}** (${app.targetDays}-day test, $slotsOpen of ${app.targetTesters} spots open).")
        if (app.shortSummary.isNotBlank()) {
            appendLine()
            appendLine(app.shortSummary.trim())
        }
        appendLine()
        appendLine("1. Google Group: ${app.googleGroupUrl}")
        appendLine("2. Play testing page: ${app.playStoreOptInUrl}")
        appendLine("3. Check in and report bugs on BuildGate: ${app.shareUrl}")
        appendLine()
        append("Every report gets reviewed, and you will see which of your bugs were fixed.")
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BgSectionHeader(stringResource(Res.string.hub_invite_title), supporting = stringResource(Res.string.hub_invite_body))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CopyButton(stringResource(Res.string.hub_btn_copy_link), app.shareUrl, BgButtonStyle.SECONDARY, Modifier.weight(1f))
            CopyButton(stringResource(Res.string.hub_btn_copy_post), post, BgButtonStyle.SECONDARY, Modifier.weight(1f))
        }
    }
}

@Composable
private fun CopyButton(label: String, text: String, style: BgButtonStyle, modifier: Modifier = Modifier) {
    val platform: PlatformVerifier = koinInject()
    var copied by remember(text) { mutableStateOf(false) }
    BgButton(
        text = if (copied) stringResource(Res.string.hub_copied) else label,
        onClick = {
            platform.copyToClipboard(label, text)
            copied = true
        },
        modifier = modifier,
        style = style,
        icon = if (copied) BgIcons.Check else BgIcons.Copy
    )
}

@Composable
private fun Boosts(app: AppListing, onPurchaseBoost: (AppBoostType) -> Unit) {
    val active = stringResource(Res.string.hub_boost_active)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BgSectionHeader(
            stringResource(Res.string.hub_boosts_title),
            supporting = stringResource(Res.string.hub_boosts_balance, app.ownerKarmaBalance)
        )
        ListCard {
            AppBoostType.entries.forEachIndexed { i, boost ->
                val badge = when (boost) {
                    AppBoostType.FEATURED_SPOTLIGHT -> active.takeIf { app.isFeaturedSpotlight }
                    AppBoostType.PRIORITY_BOUNTY_POOL -> stringResource(Res.string.hub_boost_left, app.priorityBountyRemaining)
                        .takeIf { app.priorityBountyRemaining > 0 }
                    AppBoostType.BUILD_RETEST_PING -> active.takeIf { !app.retestPingUntilIso.isNullOrBlank() }
                    AppBoostType.VETERAN_WAVE -> active.takeIf { !app.veteranWaveUntilIso.isNullOrBlank() }
                }
                BgRow(
                    title = boost.title,
                    supporting = boost.description,
                    leading = { Icon(boost.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp)) },
                    trailing = {
                        BgButton(
                            stringResource(Res.string.shell_karma_points, boost.costKarma),
                            { onPurchaseBoost(boost) },
                            style = BgButtonStyle.SECONDARY
                        )
                    },
                    showDivider = i < AppBoostType.entries.lastIndex,
                    below = badge?.let { text ->
                        { BgTag(text, Modifier.padding(top = 4.dp), containerColor = LocalBgColors.current.done, contentColor = LocalBgColors.current.onDone) }
                    }
                )
            }
        }
    }
}

private val AppBoostType.icon
    get() = when (this) {
        AppBoostType.FEATURED_SPOTLIGHT -> BgIcons.Megaphone
        AppBoostType.PRIORITY_BOUNTY_POOL -> BgIcons.Bug
        AppBoostType.BUILD_RETEST_PING -> BgIcons.Refresh
        AppBoostType.VETERAN_WAVE -> BgIcons.Star
    }

@Composable
private fun DesktopTip() {
    val platform: PlatformVerifier = koinInject()
    val auth: AuthRepository = koinInject()
    val scope = rememberCoroutineScope()
    var isOpen by remember { mutableStateOf(true) }
    if (!platform.supportsDeviceVerification || !isOpen) return
    BgCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.hub_desktop_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            BgIconButton(BgIcons.Close, stringResource(Res.string.common_close), { isOpen = false })
        }
        Text(
            stringResource(Res.string.hub_desktop_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CopyButton(stringResource(Res.string.hub_btn_copy_link), HUB_URL, BgButtonStyle.SECONDARY, Modifier.weight(1f))
            BgButton(
                stringResource(Res.string.hub_btn_open),
                { scope.launch { platform.openExternalUrl(auth.createWebHubHandoffUrl(HUB_URL)) } },
                Modifier.weight(1f),
                style = BgButtonStyle.SECONDARY,
                icon = BgIcons.OpenInNew
            )
        }
    }
}

private const val HUB_URL = "https://buildgatehub.com/hub"
private val AppListing.shareUrl: String get() = "https://buildgatehub.com/app/$packageName"

@Composable
private fun ListCard(content: @Composable () -> Unit) {
    BgCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp)) { content() }
}

@Composable
private fun Amount(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun Chevron() {
    Icon(BgIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
}
