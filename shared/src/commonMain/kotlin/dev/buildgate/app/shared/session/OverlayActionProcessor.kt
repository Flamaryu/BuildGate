package dev.buildgate.app.shared.session

import dev.buildgate.app.entities.applisting.repository.AppListingRepository
import dev.buildgate.app.entities.auth.repository.AuthRepository
import dev.buildgate.app.entities.dailyverification.model.VerificationMethod
import dev.buildgate.app.entities.enrollment.repository.EnrollmentRepository
import dev.buildgate.app.entities.feedbackitem.repository.FeedbackRepository
import dev.buildgate.app.entities.testerprofile.model.KarmaReason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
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
            // A new report, a sign-in, or the app being opened: each is a chance to send what is waiting.
            merge(
                QaMediaCaptureBus.reportSaved,
                authRepo.getAuthSession().map { it.user?.id }.distinctUntilChanged().map { },
                GlobalQaSession.resumeTick.map { }
            ).collect { sendSavedReports() }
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

    private suspend fun sendSavedReports() {
        val store = QaMediaCaptureBus.reportStore
        val ids = store.ids()
        if (ids.isEmpty()) return
        val session = authRepo.getAuthSession().first()
        // Signing in calls this again.
        val authorId = session.user?.id?.takeIf { it.isNotBlank() } ?: if (session.isDemoMode) "tester_1" else return
        val authorUsername = session.profile?.username ?: "Tester"

        for (id in ids) {
            val report = store.load(id)?.takeIf { it.belongsTo(authorId) } ?: continue
            try {
                feedbackRepo.submitFeedback(
                    appId = report.appId,
                    authorId = authorId,
                    authorUsername = authorUsername,
                    sessionId = report.sessionToken,
                    buildVersion = report.buildVersion,
                    category = report.category,
                    title = report.title,
                    description = report.description,
                    deviceMetadata = report.deviceMetadata,
                    screenshotBytes = report.screenshotBytes,
                    screenshotFileName = report.screenshotFileName,
                    videoClipBytes = report.videoClipBytes,
                    videoFileName = report.videoFileName,
                    mediaDurationMs = report.mediaDurationMs,
                    localPreviewUri = report.localPreviewUri
                )
                store.remove(id)
                val mediaNote = when {
                    report.videoClipBytes != null -> " + clip uploaded"
                    report.screenshotBytes != null -> " + screenshot uploaded"
                    else -> ""
                }
                QaMediaCaptureBus.publishStatusMessage("✅ Feedback saved$mediaNote")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                println("BuildGate overlay feedback submit failed: ${e.message}")
                QaMediaCaptureBus.publishStatusMessage(
                    "⚠️ Report not sent yet. It is saved on this phone and will be sent when you next open BuildGate."
                )
            }
        }
    }
}
