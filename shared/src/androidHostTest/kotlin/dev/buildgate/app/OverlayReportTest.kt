package dev.buildgate.app

import dev.buildgate.app.entities.applisting.repository.DemoAppListingRepository
import dev.buildgate.app.entities.auth.repository.DemoAuthRepository
import dev.buildgate.app.entities.enrollment.repository.DemoEnrollmentRepository
import dev.buildgate.app.entities.feedbackitem.model.FeedbackCategory
import dev.buildgate.app.entities.feedbackitem.model.FeedbackItem
import dev.buildgate.app.entities.feedbackitem.repository.DemoFeedbackRepository
import dev.buildgate.app.entities.feedbackitem.repository.FeedbackRepository
import dev.buildgate.app.shared.platform.DeviceMetadata
import dev.buildgate.app.shared.session.FileOverlayReportStore
import dev.buildgate.app.shared.session.GlobalQaSession
import dev.buildgate.app.shared.session.InMemoryOverlayReportStore
import dev.buildgate.app.shared.session.OverlayActionProcessor
import dev.buildgate.app.shared.session.OverlayBugSubmission
import dev.buildgate.app.shared.session.QaMediaCaptureBus
import java.io.File
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class OverlayReportTest {
    private val dir: File = Files.createTempDirectory("reports").toFile()

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
        QaMediaCaptureBus.reportStore = InMemoryOverlayReportStore()
    }

    private fun report(title: String, testerId: String = "", appId: String = "app_1") = OverlayBugSubmission(
        appId = appId, testerId = testerId, sessionToken = "s", buildVersion = "1.0",
        category = FeedbackCategory.BUG, title = title, description = "It broke",
        deviceMetadata = DeviceMetadata("Pixel", "Android 17", "1x1", "1:1", "Android"),
        screenshotBytes = byteArrayOf(1, 2, 3), screenshotFileName = "overlay_shot.webp"
    )

    /** Fails the first [failures] sends, then records what goes out. */
    private class FlakyFeedback(
        private var failures: Int,
        private val sendMs: Long = 0,
        val sent: MutableList<String> = CopyOnWriteArrayList(),
        private val demo: DemoFeedbackRepository = DemoFeedbackRepository()
    ) : FeedbackRepository by demo {
        @Volatile var attempts = 0
        val sentTo: MutableList<String> = CopyOnWriteArrayList()
        val media = ConcurrentHashMap<String, Pair<List<Byte>?, List<Byte>?>>()

        override suspend fun submitFeedback(
            appId: String, authorId: String, authorUsername: String, sessionId: String?, buildVersion: String,
            category: FeedbackCategory, title: String, description: String, deviceMetadata: DeviceMetadata,
            screenshotBytes: ByteArray?, screenshotFileName: String?, videoClipBytes: ByteArray?,
            videoFileName: String?, mediaDurationMs: Int?, localPreviewUri: String?
        ): FeedbackItem {
            attempts++
            delay(sendMs)
            if (failures-- > 0) error("offline")
            sent += title
            sentTo += appId
            media[title] = screenshotBytes?.toList() to videoClipBytes?.toList()
            return demo.submitFeedback(
                appId, authorId, authorUsername, sessionId, buildVersion, category, title, description, deviceMetadata
            )
        }
    }

    private fun startProcessor(feedback: FeedbackRepository) =
        OverlayActionProcessor(DemoAuthRepository(), DemoAppListingRepository(), DemoEnrollmentRepository(), feedback)

    private suspend fun until(condition: () -> Boolean) = withTimeout(5_000) { while (!condition()) delay(10) }

    @Test
    fun aStoredReportSurvivesARestartWithItsScreenshot() {
        FileOverlayReportStore(dir).save("1", report("First"))
        FileOverlayReportStore(dir).save("2", report("Second"))

        val afterRestart = FileOverlayReportStore(dir)
        assertEquals(listOf("1", "2"), afterRestart.ids())
        assertEquals("First", afterRestart.load("1")?.title)
        assertContentEquals(byteArrayOf(1, 2, 3), afterRestart.load("1")?.screenshotBytes)

        afterRestart.remove("1")
        assertEquals(listOf("2"), afterRestart.ids())
        assertEquals(setOf("2.json", "2.shot"), dir.list().orEmpty().toSet())
    }

    @Test
    fun aReportThatFailsToSendIsKeptAndSentWhenTheAppIsOpenedAgain() = runBlocking {
        QaMediaCaptureBus.reportStore = FileOverlayReportStore(dir)
        val feedback = FlakyFeedback(failures = 1)
        startProcessor(feedback)
        delay(200) // Let the startup signals pass, so only the submission triggers a send.

        assertTrue(QaMediaCaptureBus.submitFromOverlay(report("Keep me")))
        until { feedback.attempts == 1 }
        delay(100)
        assertEquals(1, QaMediaCaptureBus.reportStore.ids().size)

        GlobalQaSession.notifyHostResumed()
        until { QaMediaCaptureBus.reportStore.ids().isEmpty() }
        assertEquals(listOf("Keep me"), feedback.sent.toList())
    }

    @Test
    fun reportsLeftFromACrashAreSentOnceAtStartup() = runBlocking {
        QaMediaCaptureBus.reportStore = FileOverlayReportStore(dir).apply {
            save("1", report("One"))
            save("2", report("Two"))
            save("3", report("Three"))
        }
        val feedback = FlakyFeedback(failures = 0)
        startProcessor(feedback)
        until { QaMediaCaptureBus.reportStore.ids().isEmpty() }
        delay(200)
        assertEquals(listOf("One", "Two", "Three"), feedback.sent.toList())
    }

    @Test
    fun bugsFiledForOneAppNeverReachTheNext() = runBlocking {
        QaMediaCaptureBus.reportStore = FileOverlayReportStore(dir)
        val feedback = FlakyFeedback(failures = 0)
        startProcessor(feedback)
        listOf("A1", "A2", "A3").forEach { QaMediaCaptureBus.submitFromOverlay(report(it, appId = "app_1")); delay(5) }
        until { feedback.sent.size == 3 && QaMediaCaptureBus.reportStore.ids().isEmpty() }

        QaMediaCaptureBus.submitFromOverlay(report("B1", appId = "app_2"))
        GlobalQaSession.notifyHostResumed()
        until { feedback.sent.size == 4 && QaMediaCaptureBus.reportStore.ids().isEmpty() }
        delay(200)
        assertEquals(listOf("A1" to "app_1", "A2" to "app_1", "A3" to "app_1", "B1" to "app_2"), feedback.sent.zip(feedback.sentTo))
    }

    /** Later bugs are filed while the first is still uploading, and the first send fails. */
    @Test
    fun severalBugsForOneAppEachKeepTheirOwnScreenshotOrClip() = runBlocking {
        QaMediaCaptureBus.reportStore = FileOverlayReportStore(dir)
        val feedback = FlakyFeedback(failures = 1, sendMs = 100)
        startProcessor(feedback)
        val clip = report("Clip").copy(
            screenshotBytes = null, screenshotFileName = null, videoClipBytes = byteArrayOf(9, 9), videoFileName = "overlay_clip.mp4"
        )
        listOf(
            report("First").copy(screenshotBytes = byteArrayOf(1)),
            report("Second").copy(screenshotBytes = byteArrayOf(2)),
            clip,
            report("No media").copy(screenshotBytes = null, screenshotFileName = null)
        ).forEach { assertTrue(QaMediaCaptureBus.submitFromOverlay(it)); delay(5) }

        delay(700)
        GlobalQaSession.notifyHostResumed()
        until { QaMediaCaptureBus.reportStore.ids().isEmpty() }
        delay(200)
        assertEquals(listOf("Clip", "First", "No media", "Second"), feedback.sent.sorted())
        assertEquals(
            mapOf(
                "First" to (listOf<Byte>(1) to null),
                "Second" to (listOf<Byte>(2) to null),
                "Clip" to (null to listOf<Byte>(9, 9)),
                "No media" to (null to null)
            ),
            feedback.media.toMap()
        )
    }

    @Test
    fun anotherTestersReportWaitsForThem() = runBlocking {
        QaMediaCaptureBus.reportStore = FileOverlayReportStore(dir).apply {
            save("1", report("Theirs", testerId = "someone-else"))
            save("2", report("Mine"))
        }
        val feedback = FlakyFeedback(failures = 0)
        startProcessor(feedback)
        until { feedback.sent.isNotEmpty() }
        delay(200)
        assertEquals(listOf("Mine"), feedback.sent.toList())
        assertEquals(listOf("1"), QaMediaCaptureBus.reportStore.ids())
    }
}
