package dev.buildgate.app.shared.session

import dev.buildgate.app.entities.applisting.repository.AppListingRepository
import dev.buildgate.app.entities.auth.repository.AuthRepository
import dev.buildgate.app.entities.dailyverification.model.VerificationMethod
import dev.buildgate.app.entities.enrollment.repository.EnrollmentRepository
import dev.buildgate.app.entities.feedbackitem.repository.FeedbackRepository
import dev.buildgate.app.entities.testerprofile.model.KarmaReason
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Process-wide background processor for actions triggered from the Android Floating QA Overlay.
 *
 * Runs on its own [SupervisorJob] + [Dispatchers.Default] scope so uploads (15s MP4 clips,
 * screenshots) and daily check-in verifications complete reliably even while MainActivity is
 * stopped in the background behind a target app.
 */
class OverlayActionProcessor(
    private val authRepo: AuthRepository,
    private val appListingRepo: AppListingRepository,
    private val enrollmentRepo: EnrollmentRepository,
    private val feedbackRepo: FeedbackRepository
) {
    companion object {
        private var activeScope: CoroutineScope? = null
    }

    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    init {
        activeScope?.cancel()
        activeScope = scope

        scope.launch {
            QaMediaCaptureBus.overlaySubmissions.collect { sub ->
                scope.launch {
                    runCatching {
                        val session = authRepo.getAuthSession().first()
                        val authorId = session.user?.id?.takeIf { it.isNotBlank() }
                            ?: sub.testerId.takeIf { it.isNotBlank() && it != "tester_1" }
                            ?: GlobalQaSession.coordinator.state.value.testerId?.takeIf { it.isNotBlank() && it != "tester_1" }
                            ?: if (session.isDemoMode) "tester_1" else error("Please sign in before submitting feedback")
                        val authorUsername = session.profile?.username
                            ?: session.user?.email?.substringBefore("@")
                            ?: "Tester"

                        val created = feedbackRepo.submitFeedback(
                            appId = sub.appId,
                            authorId = authorId,
                            authorUsername = authorUsername,
                            sessionId = sub.sessionToken,
                            buildVersion = sub.buildVersion,
                            category = sub.category,
                            title = sub.title,
                            description = sub.description,
                            deviceMetadata = sub.deviceMetadata,
                            screenshotBytes = sub.screenshotBytes,
                            screenshotFileName = sub.screenshotFileName,
                            videoClipBytes = sub.videoClipBytes,
                            videoFileName = sub.videoFileName,
                            mediaDurationMs = sub.mediaDurationMs,
                            localPreviewUri = sub.localPreviewUri
                        )
                        val mediaNote = when {
                            sub.videoClipBytes != null && !created.videoClipUrl.isNullOrBlank() -> " + 15s clip uploaded"
                            sub.videoClipBytes != null -> " (clip upload failed, text saved)"
                            sub.screenshotBytes != null && !created.screenshotUrl.isNullOrBlank() -> " + screenshot uploaded"
                            sub.screenshotBytes != null -> " (screenshot upload failed, text saved)"
                            else -> ""
                        }
                        QaMediaCaptureBus.publishStatusMessage("✅ Feedback saved$mediaNote")
                    }.onFailure { err ->
                        println("BuildGate overlay feedback submit failed: ${err.message}")
                        QaMediaCaptureBus.publishStatusMessage("⚠️ Feedback failed: ${err.message ?: "unknown error"}")
                    }
                }
            }
        }

        scope.launch {
            QaMediaCaptureBus.overlayMissionResults.collect { res ->
                scope.launch {
                    runCatching { appListingRepo.toggleMissionCompletion(res.missionId) }
                        .onFailure { err ->
                            println("BuildGate overlay mission toggle failed: ${err.message}")
                        }
                }
            }
        }

        scope.launch {
            QaMediaCaptureBus.overlayVerifyRequests.collect { req ->
                scope.launch {
                    runCatching {
                        val session = authRepo.getAuthSession().first()
                        val tester = session.user?.id?.takeIf { it.isNotBlank() }
                            ?: req.testerId.takeIf { it.isNotBlank() }
                            ?: error("Please sign in to log test sessions")

                        val enrollment = enrollmentRepo.getEnrollment(req.appId, tester)
                            ?: enrollmentRepo.enrollInApp(req.appId, tester)

                        val outcome = enrollmentRepo.recordDailyVerification(
                            enrollmentId = enrollment.id,
                            sessionToken = req.sessionToken,
                            activeDurationSeconds = 60,
                            method = VerificationMethod.ZERO_SDK_SESSION,
                            targetDays = req.targetDays,
                            installedVersionCode = req.installedVersionCode
                        )
                        if (!outcome.alreadyVerifiedToday && outcome.karmaEarned > 0) {
                            authRepo.awardKarma(
                                userId = tester,
                                delta = outcome.karmaEarned,
                                reason = KarmaReason.DAILY_VERIFICATION,
                                appId = req.appId,
                                note = "Day ${outcome.dayNumber}/${req.targetDays} verified via QA Overlay for ${req.appTitle}"
                            )
                        }
                        val msg = if (outcome.alreadyVerifiedToday) {
                            "✅ ${req.appTitle} already verified today (Day ${outcome.dayNumber}/${req.targetDays})"
                        } else {
                            "✅ ${req.appTitle} Day ${outcome.dayNumber}/${req.targetDays} logged! +${outcome.karmaEarned}⚡"
                        }
                        QaMediaCaptureBus.publishStatusMessage(msg)
                    }.onFailure { err ->
                        println("BuildGate overlay verification failed: ${err.message}")
                        QaMediaCaptureBus.publishStatusMessage("⚠️ Session log failed: ${err.message ?: "unknown error"}")
                    }
                }
            }
        }
    }
}
