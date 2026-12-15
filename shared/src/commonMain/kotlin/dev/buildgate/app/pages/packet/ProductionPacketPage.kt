package dev.buildgate.app.pages.packet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.applisting.repository.AppListingRepository
import dev.buildgate.app.entities.enrollment.model.EnrollmentStatus
import dev.buildgate.app.entities.enrollment.repository.EnrollmentRepository
import dev.buildgate.app.entities.feedbackitem.model.FeedbackCategory
import dev.buildgate.app.entities.feedbackitem.model.FeedbackStatus
import dev.buildgate.app.entities.feedbackitem.repository.FeedbackRepository
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.platform.PlatformVerifier
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

private data class PlayQuestionDraft(
    val number: Int,
    val question: String,
    val answer: String,
    val charLimit: Int = 300
)

private fun fitLimit(raw: String, maxChars: Int = 300): String {
    val clean = raw.replace(Regex("\\s+"), " ").trim()
    return if (clean.length <= maxChars) clean else clean.take(maxChars - 1).trimEnd() + "…"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductionPacketPage(
    appId: String,
    appListingRepository: AppListingRepository,
    enrollmentRepository: EnrollmentRepository,
    feedbackRepository: FeedbackRepository,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val app by appListingRepository.observeListingByIdOrPackage(appId).collectAsState(initial = null)
    val enrollments by enrollmentRepository.getEnrollmentsForApp(appId).collectAsState(initial = emptyList())
    val missions by appListingRepository.getMissionsForApp(appId).collectAsState(initial = emptyList())
    val feedback by feedbackRepository.getFeedbackForApp(appId).collectAsState(initial = emptyList())

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val authRepo: dev.buildgate.app.entities.auth.repository.AuthRepository = koinInject()
    val platformVerifier: PlatformVerifier = koinInject()
    var extTelemetry by remember(appId) {
        mutableStateOf(dev.buildgate.app.entities.enrollment.model.ExternalTelemetrySummary())
    }
    LaunchedEffect(appId) {
        extTelemetry = enrollmentRepository.getExternalTelemetry(appId)
    }

    val buildGateActiveCount = enrollments.count {
        it.status == EnrollmentStatus.ACTIVE || it.status == EnrollmentStatus.COMPLETED
    }.coerceAtLeast(app?.activeTestersCount ?: 0)
    val externalTestersCount = maxOf(
        (app?.externalTestersCount ?: 0).coerceAtLeast(0),
        extTelemetry.unique14dInstalls
    )
    val combinedActiveCount = buildGateActiveCount + externalTestersCount
    val targetDays = app?.targetDays ?: 14
    val targetTesters = (app?.targetTesters ?: 16).coerceAtLeast(12)

    val completed14Count = enrollments.count { it.status == EnrollmentStatus.COMPLETED }
        .coerceAtLeast(app?.completedTestersCount ?: 0)

    val totalVerifiedDays = enrollments.sumOf { it.verifiedDaysCount }
    val telemetryDevices = extTelemetry.deviceSpecs.mapNotNull { spec ->
        val model = spec.model.trim()
        if (model.isBlank()) null else {
            val detail = listOfNotNull(
                spec.osVersion.trim().takeIf { it.isNotBlank() },
                spec.deviceType.trim().takeIf { it.isNotBlank() }
            ).joinToString(" · ")
            if (detail.isNotBlank()) "$model ($detail)" else model
        }
    }
    val feedbackDevices = feedback.mapNotNull { fb ->
        val model = fb.deviceMetadata.model.trim()
        val os = fb.deviceMetadata.osVersion.trim()
        when {
            model.isNotBlank() && os.isNotBlank() -> "$model ($os)"
            model.isNotBlank() -> model
            else -> null
        }
    }
    val distinctDevices = (telemetryDevices + feedbackDevices).distinct()
    val fixedIssues = feedback.filter { it.status == FeedbackStatus.FIXED || it.status == FeedbackStatus.IN_PROGRESS }
    val bugCount = feedback.count { it.category == FeedbackCategory.BUG }
    val uxCount = feedback.count { it.category == FeedbackCategory.UX_FRICTION }
    val ideaCount = feedback.count { it.category == FeedbackCategory.IDEA }

    val questionDrafts = remember(
        app, buildGateActiveCount, externalTestersCount, combinedActiveCount, targetDays, completed14Count, totalVerifiedDays, missions, feedback, distinctDevices, fixedIssues
    ) {
        val title = app?.title ?: "this app"
        val buildVer = app?.currentBuildVersion ?: "v1.0.0"
        val category = app?.category ?: "Android"
        val summary = app?.shortSummary?.takeIf { it.isNotBlank() } ?: "solving everyday user workflows cleanly"
        val deviceSummary = distinctDevices.take(3).joinToString(", ").ifBlank { "multiple Android phone models & OS versions" }
        val topFixes = fixedIssues.take(2).joinToString("; ") { it.title }
            .ifBlank { "resolved UI layout polish, stability edge cases, and onboarding clarity on $buildVer" }
        val cohortBreakdown = if (externalTestersCount > 0) {
            "$combinedActiveCount real Android testers ($buildGateActiveCount via BuildGate Hub + $externalTestersCount external testers)"
        } else {
            "$combinedActiveCount real Android testers through BuildGate Hub and Android developer communities"
        }

        listOf(
            PlayQuestionDraft(
                number = 1,
                question = "How did you recruit testers for your closed test?",
                answer = fitLimit(
                    "Recruited $cohortBreakdown using our Google Group and Play Web Opt-In link, prioritizing diverse devices and active daily participation across the ${targetDays}-day window."
                )
            ),
            PlayQuestionDraft(
                number = 2,
                question = "Describe the engagement you received from testers during your closed test.",
                answer = fitLimit(
                    "$combinedActiveCount testers opted in ($completed14Count completed ${targetDays}d on BuildGate; $totalVerifiedDays verified daily sessions). Testers completed ${missions.size.coerceAtLeast(1)} guided QA mission(s) with active foreground sessions and submitted ${feedback.size} structured report(s)."
                )
            ),
            PlayQuestionDraft(
                number = 3,
                question = "Provide a summary of the feedback that you received from testers.",
                answer = fitLimit(
                    "Received ${feedback.size} report(s) ($bugCount bugs, $uxCount UX friction notes, $ideaCount feature ideas) with screenshots, screen clips, and device specs across ${distinctDevices.size.coerceAtLeast(1)} device config(s) ($deviceSummary)."
                )
            ),
            PlayQuestionDraft(
                number = 4,
                question = "Who is the intended audience of your app?",
                answer = fitLimit(
                    "$title is built for Android users in the $category category looking for a fast, reliable mobile experience focused on $summary."
                )
            ),
            PlayQuestionDraft(
                number = 5,
                question = "What changes did you make to your app based on what you learned during your closed test?",
                answer = fitLimit(
                    "Triaged ${fixedIssues.size} priority item(s) and shipped build $buildVer: $topFixes. Re-verified fixes with testers via direct reply threads."
                )
            ),
            PlayQuestionDraft(
                number = 6,
                question = "How did you decide that your app is ready for production?",
                answer = fitLimit(
                    "All critical bugs and UX blockers reported during the ${targetDays}-day closed test are resolved on build $buildVer, core QA missions pass across tested Android devices ($deviceSummary), and daily tester retention remained stable."
                )
            )
        )
    }

    val packetMarkdown = remember(app, questionDrafts, combinedActiveCount, buildGateActiveCount, externalTestersCount, targetDays) {
        val title = app?.title ?: "Android Application"
        val pkg = app?.packageName ?: appId
        val buildVer = app?.currentBuildVersion ?: "v1.0.0"
        val testerSummary = if (externalTestersCount > 0) {
            "$combinedActiveCount Total ($buildGateActiveCount BuildGate + $externalTestersCount External; $completed14Count @ ${targetDays}d)"
        } else {
            "$combinedActiveCount Active ($completed14Count @ ${targetDays}d)"
        }

        buildString {
            appendLine("# Google Play Console — Production Access Readiness Packet")
            appendLine("App: $title ($pkg) • Build: $buildVer • Target: ${targetDays}d")
            appendLine("Testers: $testerSummary • Feedback: ${feedback.size} (${fixedIssues.size} Triaged/Fixed)")
            appendLine()
            questionDrafts.forEach { q ->
                appendLine("## ${q.number}. ${q.question}")
                appendLine(q.answer)
                appendLine()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(Res.string.packet_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(Res.string.packet_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Text("⬅️")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (platformVerifier.supportsDeviceVerification) {
                item {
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
                            Text(
                                text = stringResource(Res.string.packet_desktop_tip_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = stringResource(Res.string.packet_desktop_tip_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        platformVerifier.copyToClipboard("Web Dev Hub URL", "https://buildgatehub.com/hub")
                                        scope.launch {
                                            snackbarHostState.showSnackbar(getString(Res.string.packet_copied_hub_url))
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(stringResource(Res.string.common_copy_link), maxLines = 1, softWrap = false)
                                }
                                Button(
                                    onClick = {
                                        scope.launch {
                                            val handoffUrl = authRepo.createWebHubHandoffUrl("https://buildgatehub.com/hub")
                                            platformVerifier.openExternalUrl(handoffUrl)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(stringResource(Res.string.common_open_web), maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(Res.string.packet_buffer_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (externalTestersCount > 0) {
                                    stringResource(Res.string.packet_buffer_total_ext, buildGateActiveCount, externalTestersCount, completed14Count, targetDays)
                                } else {
                                    stringResource(Res.string.packet_buffer_active, combinedActiveCount, completed14Count, targetDays)
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (combinedActiveCount / targetTesters.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                        )
                        val extSuffix = if (externalTestersCount > 0) {
                            stringResource(Res.string.packet_buffer_includes_ext, externalTestersCount)
                        } else {
                            "."
                        }
                        Text(
                            text = when {
                                combinedActiveCount >= targetTesters ->
                                    stringResource(Res.string.packet_buffer_healthy, combinedActiveCount - 12, extSuffix)
                                combinedActiveCount >= 12 ->
                                    stringResource(Res.string.packet_buffer_meets, combinedActiveCount, targetTesters - combinedActiveCount)
                                else ->
                                    stringResource(Res.string.packet_buffer_needs, 12 - combinedActiveCount, targetTesters - combinedActiveCount)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                val safePkgSlug = (app?.packageName ?: "buildgate_app").replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val qaCsv = remember(feedback) {
                    fun csvCell(raw: String?): String = "\"${(raw ?: "").replace("\"", "\"\"").replace("\n", " ")}\""
                    buildString {
                        appendLine("id,category,status,build_version,author,device_model,os_version,title,description,screenshot_url,video_url")
                        feedback.forEach { fb ->
                            appendLine(
                                listOf(
                                    csvCell(fb.id),
                                    csvCell(fb.category.name),
                                    csvCell(fb.status.name),
                                    csvCell(fb.buildVersion),
                                    csvCell(fb.authorUsername),
                                    csvCell(fb.deviceMetadata.model),
                                    csvCell(fb.deviceMetadata.osVersion),
                                    csvCell(fb.title),
                                    csvCell(fb.description),
                                    csvCell(fb.screenshotUrl),
                                    csvCell(fb.videoClipUrl)
                                ).joinToString(",")
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(Res.string.packet_questionnaire_header),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                platformVerifier.copyToClipboard("Play Production Packet", packetMarkdown)
                                scope.launch {
                                    snackbarHostState.showSnackbar(getString(Res.string.packet_copied_all))
                                }
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(Res.string.packet_btn_copy_all))
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val fileName = "${safePkgSlug}_play_production_packet.md"
                                val downloaded = platformVerifier.downloadTextFile(fileName, "text/markdown", packetMarkdown)
                                if (!downloaded) {
                                    platformVerifier.copyToClipboard("Play Production Packet (.md)", packetMarkdown)
                                }
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (downloaded) getString(Res.string.packet_downloaded_file, fileName)
                                        else getString(Res.string.packet_copied_md)
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(Res.string.packet_btn_download_md))
                        }
                        OutlinedButton(
                            onClick = {
                                val fileName = "${safePkgSlug}_qa_bug_log.csv"
                                val downloaded = platformVerifier.downloadTextFile(fileName, "text/csv", qaCsv)
                                if (!downloaded) {
                                    platformVerifier.copyToClipboard("QA Bug Log (.csv)", qaCsv)
                                }
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (downloaded) getString(Res.string.packet_downloaded_csv, fileName, feedback.size)
                                        else getString(Res.string.packet_copied_csv, feedback.size)
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(Res.string.packet_btn_export_csv))
                        }
                    }
                }
            }

            itemsIndexed(questionDrafts, key = { _, q -> q.number }) { _, draft ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${draft.number}. ${draft.question}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = {
                                    platformVerifier.copyToClipboard("Play Q${draft.number}", draft.answer)
                                    scope.launch {
                                        snackbarHostState.showSnackbar(getString(Res.string.packet_copied_q, draft.number, draft.answer.length, draft.charLimit))
                                    }
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(stringResource(Res.string.packet_btn_copy))
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = draft.answer,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Default,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = stringResource(Res.string.packet_char_count, draft.answer.length, draft.charLimit),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
