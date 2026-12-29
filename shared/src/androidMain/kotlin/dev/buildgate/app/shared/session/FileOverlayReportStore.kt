package dev.buildgate.app.shared.session

import dev.buildgate.app.entities.feedbackitem.model.FeedbackCategory
import dev.buildgate.app.shared.platform.DeviceMetadata
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Keeps each report as a small JSON file with its screenshot or clip beside it. */
class FileOverlayReportStore(private val dir: File) : OverlayReportStore {
    private val json = Json { ignoreUnknownKeys = true }

    override fun save(id: String, report: OverlayBugSubmission) {
        check(dir.isDirectory || dir.mkdirs()) { "No room to save the report" }
        report.screenshotBytes?.let { shotFile(id).writeBytes(it) }
        report.videoClipBytes?.let { clipFile(id).writeBytes(it) }
        // Renamed into place last: a report only exists once all of it is on disk.
        val partial = File(dir, "$id.partial")
        partial.writeText(json.encodeToString(StoredReport.serializer(), report.toStored()))
        check(partial.renameTo(reportFile(id))) { "The report could not be saved" }
    }

    override fun ids(): List<String> =
        dir.listFiles { file -> file.extension == "json" }.orEmpty().map { it.nameWithoutExtension }.sorted()

    override fun load(id: String): OverlayBugSubmission? = runCatching {
        json.decodeFromString(StoredReport.serializer(), reportFile(id).readText()).toSubmission(
            screenshot = shotFile(id).takeIf { it.exists() }?.readBytes(),
            clip = clipFile(id).takeIf { it.exists() }?.readBytes()
        )
    }.getOrNull()

    override fun remove(id: String) {
        reportFile(id).delete()
        shotFile(id).delete()
        clipFile(id).delete()
    }

    private fun reportFile(id: String) = File(dir, "$id.json")
    private fun shotFile(id: String) = File(dir, "$id.shot")
    private fun clipFile(id: String) = File(dir, "$id.clip")
}

@Serializable
private data class StoredReport(
    val appId: String,
    val testerId: String,
    val sessionToken: String,
    val buildVersion: String,
    val category: FeedbackCategory,
    val title: String,
    val description: String,
    val deviceMetadata: DeviceMetadata,
    val screenshotFileName: String? = null,
    val videoFileName: String? = null,
    val mediaDurationMs: Int? = null
) {
    fun toSubmission(screenshot: ByteArray?, clip: ByteArray?) = OverlayBugSubmission(
        appId = appId, testerId = testerId, sessionToken = sessionToken, buildVersion = buildVersion,
        category = category, title = title, description = description, deviceMetadata = deviceMetadata,
        screenshotBytes = screenshot, screenshotFileName = screenshotFileName,
        videoClipBytes = clip, videoFileName = videoFileName, mediaDurationMs = mediaDurationMs
    )
}

private fun OverlayBugSubmission.toStored() = StoredReport(
    appId = appId, testerId = testerId, sessionToken = sessionToken, buildVersion = buildVersion,
    category = category, title = title, description = description, deviceMetadata = deviceMetadata,
    screenshotFileName = screenshotFileName, videoFileName = videoFileName, mediaDurationMs = mediaDurationMs
)
