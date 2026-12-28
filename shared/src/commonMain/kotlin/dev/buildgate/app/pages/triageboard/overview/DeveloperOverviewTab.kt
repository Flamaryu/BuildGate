package dev.buildgate.app.pages.triageboard.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.applisting.model.AppBoostType
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.feedbackitem.model.FeedbackItem
import dev.buildgate.app.entities.feedbackitem.model.FeedbackStatus
import dev.buildgate.app.entities.testmission.model.TestMission
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.platform.PlatformVerifier
import dev.buildgate.app.widgets.daystrip.DayStripPanel
import dev.buildgate.app.widgets.daystrip.dayStripProgress
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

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
    onInspectIssue: (FeedbackItem) -> Unit
) {
    val openIssues = items.filter { it.status == FeedbackStatus.OPEN }
    val fixedIssues = items.filter { it.status == FeedbackStatus.FIXED }
    val requiredMissions = missions.count { it.isRequired }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
    ) {
        val isCompactOverview = maxWidth < 640.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // KPI Stat Cards (2x2 grid on mobile, 4-across row on desktop)
            if (isCompactOverview) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KpiStatCard(
                            label = "Active Testers",
                            value = "$enrolledCount / ${app.targetTesters}",
                            subtitle = "Google Play min: 12",
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            label = "Open Bugs",
                            value = "${openIssues.size}",
                            subtitle = "${fixedIssues.size} fixed · ${items.size} total",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KpiStatCard(
                            label = "QA Missions",
                            value = "${missions.size}",
                            subtitle = "$requiredMissions req · ${app.currentBuildVersion}",
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            label = "Best Streak",
                            value = "$bestStreak / ${app.targetDays}d",
                            subtitle = "Verified daily check-ins",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KpiStatCard(
                        label = "Active Testers",
                        value = "$enrolledCount / ${app.targetTesters}",
                        subtitle = "Google Play min: 12",
                        modifier = Modifier.weight(1f)
                    )
                    KpiStatCard(
                        label = "Open Bugs",
                        value = "${openIssues.size}",
                        subtitle = "${fixedIssues.size} fixed · ${items.size} total",
                        modifier = Modifier.weight(1f)
                    )
                    KpiStatCard(
                        label = "QA Missions",
                        value = "${missions.size}",
                        subtitle = "$requiredMissions required for ${app.currentBuildVersion}",
                        modifier = Modifier.weight(1f)
                    )
                    KpiStatCard(
                        label = "Best 14-Day Streak",
                        value = "$bestStreak / ${app.targetDays}d",
                        subtitle = "Verified daily check-ins",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 14-Day Retention Pulse
            DayStripPanel(title = "$enrolledCount Enrolled Testers · ${app.title}", state = dayStripProgress(bestStreak, app.targetDays))

            // Quick Actions Bar (stacked on mobile, horizontal row on desktop)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                if (isCompactOverview) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onAddMissionClick,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("🎯 Manage QA Missions")
                        }
                        OutlinedButton(
                            onClick = onEditCampaignClick,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("✏️ Bump Build / Edit Details")
                        }
                        OutlinedButton(
                            onClick = onOpenPacketClick,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("📦 Export Play Packet")
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(onClick = onAddMissionClick, shape = RoundedCornerShape(12.dp)) {
                            Text("🎯 Manage QA Missions")
                        }
                        OutlinedButton(onClick = onEditCampaignClick, shape = RoundedCornerShape(12.dp)) {
                            Text("✏️ Bump Build / Edit Details")
                        }
                        OutlinedButton(onClick = onOpenPacketClick, shape = RoundedCornerShape(12.dp)) {
                            Text("📦 Export Play Packet")
                        }
                    }
                }
            }

            // Share & Recruit Testers Card (Rich OpenGraph Link + Reddit/Discord Post Template)
            val overviewPlatformVerifier: dev.buildgate.app.shared.platform.PlatformVerifier = koinInject()
            var showDesktopHubTip by remember { mutableStateOf(true) }
            var desktopHubCopyNotice by remember { mutableStateOf(false) }

            if (overviewPlatformVerifier.supportsDeviceVerification && showDesktopHubTip) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "💻 Manage Faster on Desktop",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { showDesktopHubTip = false }) {
                                Text("✕", maxLines = 1, softWrap = false)
                            }
                        }
                        Text(
                            text = "Open buildgatehub.com/hub on your computer to watch 15s bug clips inline, copy bugs as GitHub Issues, and edit QA missions on a full keyboard.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    overviewPlatformVerifier.copyToClipboard("Web Dev Hub URL", "https://buildgatehub.com/hub")
                                    desktopHubCopyNotice = true
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    if (desktopHubCopyNotice) "✅ Copied!" else "🔗 Copy Link",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            val overviewAuthRepo: dev.buildgate.app.entities.auth.repository.AuthRepository = koinInject()
                            val overviewScope = rememberCoroutineScope()
                            Button(
                                onClick = {
                                    overviewScope.launch {
                                        val handoffUrl = overviewAuthRepo.createWebHubHandoffUrl("https://buildgatehub.com/hub")
                                        overviewPlatformVerifier.openExternalUrl(handoffUrl)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("↗ Open Hub", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }

            var shareCopyNotice by remember(app.id) { mutableStateOf<String?>(null) }
            val shareUrl = "https://buildgatehub.com/app/${app.packageName}"
            val slotsOpen = (app.targetTesters - enrolledCount).coerceAtLeast(0)
            val redditDiscordTemplate = buildString {
                appendLine("Looking for Android closed testers for **${app.title}** (${app.targetDays}-day test — $slotsOpen/${app.targetTesters} slots open)!")
                if (app.shortSummary.isNotBlank()) {
                    appendLine()
                    appendLine(app.shortSummary.trim())
                }
                appendLine()
                appendLine("1. Google Group: ${app.googleGroupUrl}")
                appendLine("2. Play Web Opt-In: ${app.playStoreOptInUrl}")
                appendLine("3. Track & earn Karma on BuildGate Hub: $shareUrl")
                appendLine()
                append("Happy to test your app back for 14+ days — drop your links!")
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "📣 Share & Recruit Testers",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Share your rich OpenGraph link on Reddit, Discord, or X: $shareUrl",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                overviewPlatformVerifier.copyToClipboard("Campaign Share Link", shareUrl)
                                shareCopyNotice = "✅ Copied share link: $shareUrl"
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("🔗 Copy Share Link")
                        }
                        Button(
                            onClick = {
                                overviewPlatformVerifier.copyToClipboard("Reddit / Discord Post", redditDiscordTemplate)
                                shareCopyNotice = "✅ Copied ready-to-paste Reddit / Discord recruitment post!"
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("📝 Copy Post Template")
                        }
                    }
                    shareCopyNotice?.let { notice ->
                        Text(
                            text = notice,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Karma Boosts Store (Spend Karma for High-Impact App Boosts)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "⚡ Karma Boosts Store",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Spend earned Karma to accelerate your 12-tester closed test (Balance: ${app.ownerKarmaBalance}⚡)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    AppBoostType.entries.forEach { boost ->
                        val activeBadge = when (boost) {
                            AppBoostType.FEATURED_SPOTLIGHT -> if (app.isFeaturedSpotlight) "ACTIVE" else null
                            AppBoostType.PRIORITY_BOUNTY_POOL -> if (app.priorityBountyRemaining > 0) "${app.priorityBountyRemaining} left" else null
                            AppBoostType.BUILD_RETEST_PING -> if (!app.retestPingUntilIso.isNullOrBlank()) "PINGED" else null
                            AppBoostType.VETERAN_WAVE -> if (!app.veteranWaveUntilIso.isNullOrBlank()) "ACTIVE" else null
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = boost.icon, style = MaterialTheme.typography.titleMedium)
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = boost.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (activeBadge != null) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(MaterialTheme.colorScheme.tertiaryContainer)
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = activeBadge,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = boost.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onPurchaseBoost(boost) },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("-${boost.costKarma}⚡", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Recent Open Issues Preview
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Recent Open Reports (${openIssues.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (openIssues.isEmpty()) {
                        Text(
                            text = "No open bugs right now — your testers' bug reports will appear here for triage.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        openIssues.take(5).forEach { bug ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onInspectIssue(bug) },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = bug.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${bug.category.name} · ${bug.buildVersion} · ${bug.deviceMetadata.model}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "Inspect ➔",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun KpiStatCard(
    label: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
