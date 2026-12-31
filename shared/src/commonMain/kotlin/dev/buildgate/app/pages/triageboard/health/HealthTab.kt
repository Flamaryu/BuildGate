package dev.buildgate.app.pages.triageboard.health

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.feedbackitem.model.FeedbackItem
import dev.buildgate.app.entities.applisting.repository.AppListingRepository
import dev.buildgate.app.resources.*
import dev.buildgate.app.widgets.daystrip.DayStripPanel
import dev.buildgate.app.widgets.daystrip.dayStripProgress
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@Composable
internal fun HealthTabContent(
    app: AppListing,
    bestStreak: Int,
    enrolledCount: Int,
    enrollments: List<dev.buildgate.app.entities.enrollment.model.Enrollment>,
    feedbackItems: List<FeedbackItem>,
    onShowMessage: (String) -> Unit,
    onOpenProductionPacket: () -> Unit,
    onEditCampaign: () -> Unit
) {
    val enrollmentRepo: dev.buildgate.app.entities.enrollment.repository.EnrollmentRepository = koinInject()
    val appListingRepo: dev.buildgate.app.entities.applisting.repository.AppListingRepository = koinInject()
    val scope = rememberCoroutineScope()
    var isNudging by remember(app.id) { mutableStateOf(false) }
    var nudgeFeedback by remember(app.id) { mutableStateOf<String?>(null) }
    var isSweepingInactive by remember(app.id) { mutableStateOf(false) }
    var extTelemetry by remember(app.id) {
        mutableStateOf(dev.buildgate.app.entities.enrollment.model.ExternalTelemetrySummary())
    }

    // Auto-sweep 3+ day ghost testers + load anonymous external Deep-Link telemetry
    LaunchedEffect(app.id) {
        extTelemetry = enrollmentRepo.getExternalTelemetry(app.id)
        enrollmentRepo.sweepInactiveEnrollments(app.id).onSuccess { dropped ->
            if (dropped > 0) {
                onShowMessage("🧹 Auto-removed $dropped inactive ghost tester(s) (3+ days silent) and freed their roster slot(s).")
            }
        }
    }
    var externalTestersInput by remember(app.id, app.externalTestersCount) {
        mutableStateOf(if (app.externalTestersCount > 0) app.externalTestersCount.toString() else "")
    }
    var isStartingClock by remember(app.id) { mutableStateOf(false) }
    var clockFeedback by remember(app.id) { mutableStateOf<String?>(null) }
    var showGraduateDialog by remember(app.id) { mutableStateOf(false) }
    var graduatePlayUrl by remember(app.id, app.productionPlayUrl) {
        mutableStateOf(app.resolvedPlayStoreUrl)
    }
    var graduateNote by remember(app.id, app.graduationNote) {
        mutableStateOf(app.graduationNote ?: "")
    }
    var isGraduating by remember(app.id) { mutableStateOf(false) }
    var showEditLaunchNoteDialog by remember(app.id) { mutableStateOf(false) }
    var isSavingLaunchNote by remember(app.id) { mutableStateOf(false) }

    if (showEditLaunchNoteDialog) {
        AlertDialog(
            onDismissRequest = { if (!isSavingLaunchNote) showEditLaunchNoteDialog = false },
            title = { Text(stringResource(Res.string.triage_grad_edit_note_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(Res.string.triage_grad_edit_note_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = graduateNote,
                        onValueChange = { graduateNote = it.take(200) },
                        label = { Text("Optional 1-line launch note") },
                        placeholder = { Text("Now live on Google Play — thanks for testing!") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isSavingLaunchNote) return@Button
                        isSavingLaunchNote = true
                        scope.launch {
                            appListingRepo.updateGraduatedAppNote(
                                appId = app.id,
                                graduationNote = graduateNote.trim()
                            ).fold(
                                onSuccess = {
                                    isSavingLaunchNote = false
                                    showEditLaunchNoteDialog = false
                                    onShowMessage("✅ Launch note updated in Discover → Live on Play!")
                                },
                                onFailure = { err ->
                                    isSavingLaunchNote = false
                                    onShowMessage(err.message ?: "Couldn't update launch note right now.")
                                }
                            )
                        }
                    },
                    enabled = !isSavingLaunchNote
                ) {
                    Text(if (isSavingLaunchNote) stringResource(Res.string.common_saving) else stringResource(Res.string.common_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEditLaunchNoteDialog = false },
                    enabled = !isSavingLaunchNote
                ) {
                    Text(stringResource(Res.string.common_cancel))
                }
            }
        )
    }

    if (showGraduateDialog) {
        AlertDialog(
            onDismissRequest = { if (!isGraduating) showGraduateDialog = false },
            title = { Text(stringResource(Res.string.triage_grad_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(Res.string.triage_grad_dialog_body, app.title),
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = graduatePlayUrl,
                        onValueChange = { graduatePlayUrl = it },
                        label = { Text("Public Google Play URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = graduateNote,
                        onValueChange = { graduateNote = it.take(200) },
                        label = { Text("Optional 1-line launch note") },
                        placeholder = { Text("Now live on Google Play — thanks for testing!") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isGraduating) return@Button
                        isGraduating = true
                        scope.launch {
                            appListingRepo.markAppGraduated(
                                appId = app.id,
                                productionPlayUrl = graduatePlayUrl.trim(),
                                graduationNote = graduateNote.trim()
                            ).fold(
                                onSuccess = { result ->
                                    isGraduating = false
                                    showGraduateDialog = false
                                    val bonusNote = if (result.bonusesAwardedCount > 0) {
                                        " Awarded +${result.totalBonusKarma}⚡ pro-rated bonuses to ${result.bonusesAwardedCount} active tester(s)."
                                    } else ""
                                    val communityNote = if (result.notifiedCommunity > 0) {
                                        " Notified ${result.notifiedCommunity} community member(s)!"
                                    } else ""
                                    onShowMessage("✅ Verified live on Google Play! ${app.title} is now in Live on Play.$bonusNote$communityNote")
                                },
                                onFailure = { err ->
                                    isGraduating = false
                                    onShowMessage(err.message ?: "Couldn't verify app on Google Play right now.")
                                }
                            )
                        }
                    },
                    enabled = !isGraduating
                ) {
                    Text(
                        if (isGraduating) stringResource(Res.string.triage_grad_btn_verifying)
                        else stringResource(Res.string.triage_grad_btn_confirm)
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showGraduateDialog = false },
                    enabled = !isGraduating
                ) {
                    Text(stringResource(Res.string.common_cancel))
                }
            }
        )
    }

    val todayUtc = dev.buildgate.app.shared.time.BuildGateClock.todayUtcDate()
    val activeEnrollments = enrollments.filter {
        it.status == dev.buildgate.app.entities.enrollment.model.EnrollmentStatus.ACTIVE ||
            it.status == dev.buildgate.app.entities.enrollment.model.EnrollmentStatus.COMPLETED
    }
    val completedCount = enrollments.count {
        it.status == dev.buildgate.app.entities.enrollment.model.EnrollmentStatus.COMPLETED
    }.coerceAtLeast(app.completedTestersCount)
    val verifiedTodayCount = activeEnrollments.count { it.lastVerifiedUtcDate == todayUtc }
    val pendingTodayList = enrollments.filter {
        it.status == dev.buildgate.app.entities.enrollment.model.EnrollmentStatus.ACTIVE &&
            it.lastVerifiedUtcDate != todayUtc
    }
    val atRiskCount = pendingTodayList.count {
        val lastDate = it.lastVerifiedUtcDate
        lastDate == null || lastDate < todayUtc
    }

    val upToDateBuildCount = activeEnrollments.count {
        (it.lastSeenVersionCode ?: 0L) >= app.minVersionCode
    }
    val outdatedBuildCount = activeEnrollments.count {
        val code = it.lastSeenVersionCode
        code != null && code > 0L && code < app.minVersionCode
    }

    val feedbackModels = feedbackItems.map { it.deviceMetadata.model.trim() }.filter { it.isNotBlank() }.distinct()
    val feedbackOs = feedbackItems.map { it.deviceMetadata.osVersion.trim() }.filter { it.isNotBlank() }.distinct()
    val telemetryModelNames = extTelemetry.deviceSpecs.map { it.model.trim() }.filter { it.isNotBlank() }.distinct()
    val telemetryOsNames = extTelemetry.osVersionCounts.map { it.label.trim() }.filter { it.isNotBlank() }.distinct()
    val distinctModels = (telemetryModelNames + feedbackModels).distinct()
    val distinctOs = (telemetryOsNames + feedbackOs).distinct()
    val mergedOsCounts: List<Pair<String, Int>> = buildList {
        val seen = mutableSetOf<String>()
        extTelemetry.osVersionCounts.forEach { item ->
            val label = item.label.trim()
            if (label.isNotBlank()) {
                seen += label.lowercase()
                add(label to item.count)
            }
        }
        feedbackOs.forEach { os ->
            if (seen.add(os.lowercase())) {
                add(os to feedbackItems.count { it.deviceMetadata.osVersion.trim().equals(os, ignoreCase = true) })
            }
        }
    }
    val extraFeedbackOnlyModels = feedbackModels.filter { m ->
        telemetryModelNames.none { it.equals(m, ignoreCase = true) }
    }

    val effectiveExternalCount = maxOf(app.externalTestersCount, extTelemetry.unique14dInstalls)
    val combinedTestersCount = (enrolledCount + effectiveExternalCount).coerceAtLeast(app.totalCombinedTesters)
    val (readinessLabel, readinessSubtitle) = when {
        completedCount >= 12 -> "🏆 Ready for Production" to "12+ testers have completed the full ${app.targetDays}-day closed test!"
        combinedTestersCount >= 16 -> "🟢 Healthy Buffer" to "+${combinedTestersCount - 12} testers above Google Play's 12-tester minimum."
        combinedTestersCount >= 12 -> "🟡 Tight Roster" to "Meets 12-tester minimum, but recruit ${(16 - combinedTestersCount).coerceAtLeast(1)} more for dropout safety."
        else -> "🔴 Below 12 Testers" to "Need ${12 - combinedTestersCount} more active testers (or external testers) to start Google Play's ${app.targetDays}-day clock."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Google Play 12-Tester Readiness Gate + 2x2 KPI Grid + Nudge Button
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Play Store 14-Day Readiness Gate",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = readinessLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Text(
                    text = readinessSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                LinearProgressIndicator(
                    progress = { (combinedTestersCount / app.targetTesters.coerceAtLeast(12).toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HealthStatTile(
                        value = if (effectiveExternalCount > 0) {
                            "$enrolledCount+$effectiveExternalCount / ${app.targetTesters}"
                        } else {
                            "$enrolledCount / ${app.targetTesters}"
                        },
                        label = if (effectiveExternalCount > 0) "BuildGate + External" else "Active Roster",
                        modifier = Modifier.weight(1f)
                    )
                    HealthStatTile(
                        value = "$verifiedTodayCount / ${activeEnrollments.size}",
                        label = "Verified Today",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HealthStatTile(
                        value = "$atRiskCount",
                        label = "Pending / At Risk",
                        modifier = Modifier.weight(1f)
                    )
                    HealthStatTile(
                        value = "$completedCount / 12",
                        label = "${app.targetDays}-Day Graduates",
                        modifier = Modifier.weight(1f)
                    )
                }

                // Play Cohort Clock Control (Warm-Up vs. Synced Safe-to-Uninstall Window)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (app.isCohortClockRunning) {
                            "🟢 Play Cohort Clock Active (${app.targetDays}d)"
                        } else {
                            "🔥 Warm-Up Mode • Play Clock Not Started Yet"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (app.isCohortClockRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    if (app.isCohortClockRunning) {
                        Text(
                            text = buildString {
                                append("Started ${app.cohortStartDateLabel ?: "recently"} • Synced Safe-to-Uninstall Date: ${app.safeUninstallDateLabel ?: "TBD"}")
                                if (effectiveExternalCount > 0) {
                                    append(" • Includes $effectiveExternalCount external tester(s)")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "Early testers earn +10⚡/day right away. The synced ${app.targetDays}-day clock auto-starts at 12 testers — or start it now if you recruited external testers outside BuildGate.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = externalTestersInput,
                                onValueChange = { raw ->
                                    externalTestersInput = raw.filter { it.isDigit() }.take(2)
                                },
                                label = { Text("External testers") },
                                placeholder = { Text("0") },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            Button(
                                onClick = {
                                    if (isStartingClock) return@Button
                                    isStartingClock = true
                                    clockFeedback = null
                                    val extCount = externalTestersInput.toIntOrNull()?.coerceIn(0, 50) ?: 0
                                    scope.launch {
                                        appListingRepo.startPlayCohortClock(app.id, extCount).fold(
                                            onSuccess = {
                                                isStartingClock = false
                                                val msg = "⏱️ Play Cohort Clock started! All enrolled testers have been notified of the synced Safe-to-Uninstall date."
                                                clockFeedback = msg
                                                onShowMessage(msg)
                                            },
                                            onFailure = { err ->
                                                isStartingClock = false
                                                val msg = err.message?.takeIf { it.isNotBlank() }
                                                    ?: "Couldn't start the cohort clock right now. Please try again."
                                                clockFeedback = msg
                                                onShowMessage(msg)
                                            }
                                        )
                                    }
                                },
                                enabled = !isStartingClock,
                                modifier = Modifier.weight(1.2f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(if (isStartingClock) "Starting..." else "▶ Start Clock Now")
                            }
                        }
                        clockFeedback?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        if (isNudging) return@Button
                        isNudging = true
                        nudgeFeedback = null
                        scope.launch {
                            enrollmentRepo.nudgePendingTesters(app.id).fold(
                                onSuccess = { count ->
                                    isNudging = false
                                    val msg = if (count > 0) {
                                        "📣 Nudged $count pending tester(s) for ${app.title}!"
                                    } else {
                                        "✅ All enrolled testers are already verified today!"
                                    }
                                    nudgeFeedback = msg
                                    onShowMessage(msg)
                                },
                                onFailure = { err ->
                                    isNudging = false
                                    val raw = err.message.orEmpty()
                                    val msg = when {
                                        raw.contains("24 hours", ignoreCase = true) ||
                                            raw.contains("already nudged", ignoreCase = true) ->
                                            "⏳ You've already nudged testers today. You can send another reminder after 24 hours."
                                        raw.contains("owner", ignoreCase = true) ->
                                            "Only the app owner can nudge enrolled testers."
                                        raw.contains("Authentication", ignoreCase = true) ->
                                            "Please sign in on the Account tab to nudge testers."
                                        else ->
                                            "Couldn't send reminder right now. Please try again in a moment."
                                    }
                                    nudgeFeedback = msg
                                    onShowMessage(msg)
                                }
                            )
                        }
                    },
                    enabled = !isNudging && pendingTodayList.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        when {
                            isNudging -> "Sending Nudge..."
                            pendingTodayList.isEmpty() -> "✅ All Testers Checked In Today"
                            else -> "📣 Nudge ${pendingTodayList.size} Pending Tester(s) (1×/24h)"
                        }
                    )
                }

                nudgeFeedback?.let { feedbackMsg ->
                    Text(
                        text = feedbackMsg,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                // Nobody is late until the 14 days have started.
                if (app.isCohortClockRunning && !app.isTestOver) {
                    OutlinedButton(
                        onClick = {
                            if (isSweepingInactive) return@OutlinedButton
                            isSweepingInactive = true
                            scope.launch {
                                enrollmentRepo.sweepInactiveEnrollments(app.id).fold(
                                    onSuccess = { dropped ->
                                        isSweepingInactive = false
                                        val msg = if (dropped > 0) {
                                            "🧹 Removed $dropped inactive tester(s) (3+ days silent), applied -10⚡ / -0.25★, and freed their slot(s)!"
                                        } else {
                                            "✅ No inactive ghost testers (3+ days silent) to remove."
                                        }
                                        nudgeFeedback = msg
                                        onShowMessage(msg)
                                    },
                                    onFailure = { err ->
                                        isSweepingInactive = false
                                        onShowMessage(err.message ?: "Couldn't run inactive sweep right now.")
                                    }
                                )
                            }
                        },
                        enabled = !isSweepingInactive,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (isSweepingInactive) "Sweeping Inactive Testers..." else "🧹 Sweep Inactive Ghost Testers (3+ Days Silent)")
                    }
                }
            }
        }

        // 1b. 🌍 External Tester Telemetry & Home-Screen Auto-Credit (Deep-Link v2)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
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
                    Text(
                        text = "🌍 External Tester Telemetry",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (app.hasDeepLinkHandshake) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (app.hasDeepLinkHandshake) "Deep-Link Active" else "Optional",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (app.hasDeepLinkHandshake) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                if (app.hasDeepLinkHandshake || extTelemetry.unique14dInstalls > 0) {
                    Text(
                        text = "Anonymous daily pings from non-BuildGate testers (zero PII). BuildGate testers who open your app from their home screen also auto-verify at 60s.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HealthStatTile(
                            value = "${extTelemetry.openedToday}",
                            label = "Opened Today",
                            modifier = Modifier.weight(1f)
                        )
                        HealthStatTile(
                            value = "${extTelemetry.active10sToday}",
                            label = "10s+ Active",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HealthStatTile(
                            value = "${extTelemetry.verified60sToday}",
                            label = "60s+ Verified",
                            modifier = Modifier.weight(1f)
                        )
                        HealthStatTile(
                            value = "${extTelemetry.unique14dInstalls}",
                            label = "14d Unique External",
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Text(
                        text = "Enable the optional Deep-Link Handshake in Edit Campaign to track anonymous external tester opens (0s / 10s+ / 60s+) and auto-verify BuildGate testers when they open your app from their home screen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onEditCampaign,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("🔗 Enable Deep-Link Handshake")
                    }
                }
            }
        }

        // 2. Latest Build Adoption Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "📲 Build Adoption (${app.currentBuildVersion} · min vCode ${app.minVersionCode})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "$upToDateBuildCount on latest build • $outdatedBuildCount on older build • ${(activeEnrollments.size - upToDateBuildCount - outdatedBuildCount).coerceAtLeast(0)} not yet synced",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 3. Unified Hardware & OS Coverage Matrix Card (Deep-Link Heartbeats + Bug Reports)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(Res.string.triage_device_coverage_title, distinctModels.size, distinctOs.size),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (distinctModels.isEmpty() && distinctOs.isEmpty() && extTelemetry.deviceTypeCounts.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.triage_device_coverage_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    if (extTelemetry.deviceTypeCounts.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(Res.string.triage_device_coverage_section_types),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                extTelemetry.deviceTypeCounts.entries
                                    .sortedByDescending { it.value }
                                    .forEach { (typeLabel, typeCount) ->
                                        val icon = when (typeLabel.lowercase()) {
                                            "foldable" -> "📲"
                                            "tablet" -> "📟"
                                            "desktop/tv" -> "🖥️"
                                            else -> "📱"
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                        ) {
                                            Text(
                                                text = "$icon $typeLabel · $typeCount",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                            }
                        }
                    }

                    if (mergedOsCounts.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(Res.string.triage_device_coverage_section_os),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                mergedOsCounts.forEach { (osLabel, count) ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f))
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = if (count > 0) "$osLabel · $count" else osLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (extTelemetry.deviceSpecs.isNotEmpty() || extraFeedbackOnlyModels.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(Res.string.triage_device_coverage_section_models),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                extTelemetry.deviceSpecs.forEach { spec ->
                                    val parts = buildList {
                                        add(spec.model)
                                        if (spec.screenResolution.isNotBlank()) add(spec.screenResolution)
                                        spec.screenDpi?.takeIf { it > 0 }?.let { add("${it}dpi") }
                                        if (spec.count > 1) add("${spec.count}×")
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = parts.joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                extraFeedbackOnlyModels.forEach { model ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = model,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (app.hasDeepLinkHandshake && !app.collectDeviceSpecs) {
                    Text(
                        text = stringResource(Res.string.triage_device_coverage_enable_tip),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // 4. Live Tester Roster Breakdown
        if (enrollments.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "👥 Enrolled Tester Roster (${enrollments.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val sortedRoster = enrollments.sortedWith(
                        compareByDescending<dev.buildgate.app.entities.enrollment.model.Enrollment> {
                            it.status == dev.buildgate.app.entities.enrollment.model.EnrollmentStatus.COMPLETED
                        }.thenByDescending { it.currentStreak }
                    )
                    sortedRoster.forEachIndexed { idx, enr ->
                        val statusTag = when {
                            enr.status == dev.buildgate.app.entities.enrollment.model.EnrollmentStatus.COMPLETED -> "🏆 ${app.targetDays}d Done"
                            enr.status == dev.buildgate.app.entities.enrollment.model.EnrollmentStatus.DROPPED_INACTIVE -> "❌ Removed (Inactive)"
                            enr.status == dev.buildgate.app.entities.enrollment.model.EnrollmentStatus.DROPPED_UNINSTALLED -> "❌ Uninstalled Early"
                            enr.lastVerifiedUtcDate == todayUtc -> "✅ Verified Today"
                            enr.verifiedDaysCount > 0 -> "⏳ Pending Today"
                            else -> "⚠️ Day 0"
                        }
                        val buildTag = enr.lastSeenVersionCode?.let { vc ->
                            if (vc >= app.minVersionCode) "vCode $vc ✓" else "vCode $vc (old)"
                        } ?: "Unverified build"

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${enr.testerDisplayHandle ?: "Tester #${idx + 1}"} • Day ${enr.currentStreak}/${app.targetDays}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = statusTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = buildString {
                                    append(enr.testerTrustLabel)
                                    if (enr.testerCompletedCampaigns > 0) {
                                        append(" • ${enr.testerCompletedCampaigns} closed test(s) completed")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LinearProgressIndicator(
                                progress = { (enr.currentStreak.toFloat() / app.targetDays.coerceAtLeast(1)).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            Text(
                                text = "$buildTag • Last check-in: ${enr.lastVerifiedUtcDate ?: "None yet"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        DayStripPanel(title = "$enrolledCount Enrolled Testers · ${app.title}", state = dayStripProgress(bestStreak, app.targetDays))
        if (app.isTestOver) {
            var showReopenDialog by remember(app.id) { mutableStateOf(false) }
            var reopenBuildVersion by remember(app.id, app.currentBuildVersion) { mutableStateOf(app.currentBuildVersion) }
            var reopenDays by remember(app.id, app.targetDays) { mutableStateOf(app.targetDays) }
            var isReopening by remember(app.id) { mutableStateOf(false) }

            if (showReopenDialog) {
                AlertDialog(
                    onDismissRequest = { if (!isReopening) showReopenDialog = false },
                    title = { Text("🔄 Start New Beta / Update Test?", fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Re-opening ${app.title} puts it back into Discover → Closed Tests so testers can test your new update while keeping all past bugs & QA missions.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            OutlinedTextField(
                                value = reopenBuildVersion,
                                onValueChange = { reopenBuildVersion = it },
                                label = { Text("New Beta Build Version") },
                                placeholder = { Text("e.g. v2.0.0-beta") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(14, 16, 21, 30).forEach { days ->
                                    FilterChip(
                                        selected = reopenDays == days,
                                        onClick = { reopenDays = days },
                                        label = { Text("${days}d") }
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                if (isReopening) return@Button
                                isReopening = true
                                scope.launch {
                                    appListingRepo.reopenAppForBetaTesting(
                                        appId = app.id,
                                        newBuildVersion = reopenBuildVersion.trim(),
                                        targetDays = reopenDays
                                    ).fold(
                                        onSuccess = {
                                            isReopening = false
                                            showReopenDialog = false
                                            onShowMessage("🔄 ${app.title} (${reopenBuildVersion.trim()}) is back open for ${reopenDays}d beta testing!")
                                        },
                                        onFailure = { err ->
                                            isReopening = false
                                            onShowMessage(err.message ?: "Couldn't reopen beta testing right now.")
                                        }
                                    )
                                }
                            },
                            enabled = !isReopening
                        ) {
                            Text(if (isReopening) "Re-opening..." else "Re-open Beta 🔄")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { showReopenDialog = false },
                            enabled = !isReopening
                        ) {
                            Text("Cancel")
                        }
                    }
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (app.isLiveUnmarked) {
                            stringResource(Res.string.live_unmarked_badge)
                        } else if (!app.isGraduated) {
                            stringResource(Res.string.test_closed_title)
                        } else if (app.isPlayVerified) {
                            "✅ Play-Verified & Live on Google Play (${app.graduatedDateLabel ?: "Graduated"})"
                        } else {
                            "🏆 Approved & Live on Google Play (${app.graduatedDateLabel ?: "Graduated"})"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Text(
                        text = when {
                            app.isLiveUnmarked -> stringResource(Res.string.live_unmarked_body)
                            !app.isGraduated -> stringResource(Res.string.test_closed_body)
                            else -> "Removed from active testing queues and spotlighted in Discover → Live on Play."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f)
                    )
                    if (!app.isGraduated) {
                        Button(
                            onClick = { showGraduateDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(Res.string.test_mark_live_btn))
                        }
                    }
                    if (app.isGraduated) OutlinedButton(
                        onClick = {
                            graduateNote = app.graduationNote ?: ""
                            showEditLaunchNoteDialog = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(stringResource(Res.string.triage_grad_edit_note_btn))
                    }
                    OutlinedButton(
                        onClick = { showReopenDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("🔄 Re-open for Update / Beta Testing")
                    }
                }
            }
        } else {
            Button(
                onClick = { showGraduateDialog = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
            ) {
                Text("🏆 Mark Approved for Production (Remove from Queue)")
            }
            CloseTestingButton(app, onShowMessage)
        }
        Button(
            onClick = onOpenProductionPacket,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("📦 Open Google Play Production Access Packet")
        }
        OutlinedButton(
            onClick = onEditCampaign,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("✏️ Edit Campaign, Build Version & Deep-Link Settings")
        }
    }
}

/** Ends the test without the app being live, after asking first. */
@Composable
private fun CloseTestingButton(app: AppListing, onShowMessage: (String) -> Unit) {
    val repository: AppListingRepository = koinInject()
    val scope = rememberCoroutineScope()
    var isAsking by remember(app.id) { mutableStateOf(false) }
    var isClosing by remember(app.id) { mutableStateOf(false) }

    OutlinedButton(
        onClick = { isAsking = true },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp)
    ) {
        Text(stringResource(Res.string.test_close_btn))
    }
    if (!isAsking) return
    AlertDialog(
        onDismissRequest = { if (!isClosing) isAsking = false },
        title = { Text(stringResource(Res.string.test_close_dialog_title, app.title), fontWeight = FontWeight.Bold) },
        text = { Text(stringResource(Res.string.test_close_dialog_body)) },
        confirmButton = {
            Button(
                enabled = !isClosing,
                onClick = {
                    isClosing = true
                    scope.launch {
                        val result = repository.closeAppTesting(app.id)
                        isClosing = false
                        isAsking = false
                        onShowMessage(
                            result.fold(
                                onSuccess = { getString(Res.string.test_closed_title) },
                                onFailure = { it.message?.lineSequence()?.firstOrNull() ?: getString(Res.string.test_close_failed) }
                            )
                        )
                    }
                }
            ) { Text(stringResource(Res.string.test_close_btn)) }
        },
        dismissButton = {
            TextButton(onClick = { isAsking = false }, enabled = !isClosing) { Text(stringResource(Res.string.common_cancel)) }
        }
    )
}

@Composable
internal fun HealthStatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
