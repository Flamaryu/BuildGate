package dev.buildgate.app.shared.session

import dev.buildgate.app.entities.feedbackitem.model.FeedbackCategory
import dev.buildgate.app.shared.platform.DeviceMetadata
import dev.buildgate.app.shared.time.BuildGateClock
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

data class CapturedQaMediaDraft(
    val appId: String,
    val appTitle: String,
    val buildVersion: String,
    val sessionToken: String,
    val screenshotBytes: ByteArray? = null,
    val screenshotFileName: String? = null,
    val videoClipBytes: ByteArray? = null,
    val videoFileName: String? = null,
    val mediaDurationMs: Int? = null,
    val localPreviewUri: String? = null
)

data class OverlayBugSubmission(
    val appId: String,
    val testerId: String = "",
    val sessionToken: String,
    val buildVersion: String,
    val category: FeedbackCategory,
    val title: String,
    val description: String,
    val deviceMetadata: DeviceMetadata,
    val screenshotBytes: ByteArray? = null,
    val screenshotFileName: String? = null,
    val videoClipBytes: ByteArray? = null,
    val videoFileName: String? = null,
    val mediaDurationMs: Int? = null,
    val localPreviewUri: String? = null
)

data class OverlayVerifyRequest(
    val appId: String,
    val appTitle: String,
    val enrollmentId: String?,
    val testerId: String,
    val sessionToken: String,
    val targetDays: Int,
    val installedVersionCode: Long?
)

data class OverlayMissionResult(
    val missionId: String,
    val appId: String,
    val testerId: String,
    val passed: Boolean
)

object QaMediaCaptureBus {
    private val _pendingDraft = MutableStateFlow<CapturedQaMediaDraft?>(null)
    val pendingDraft: StateFlow<CapturedQaMediaDraft?> = _pendingDraft.asStateFlow()

    /** Replaced at startup on Android, where reports have to outlive the process. */
    var reportStore: OverlayReportStore = InMemoryOverlayReportStore()

    private val _reportSaved = Channel<Unit>(Channel.CONFLATED)
    val reportSaved = _reportSaved.receiveAsFlow()

    private val _overlayVerifyRequests = Channel<OverlayVerifyRequest>(Channel.BUFFERED)
    val overlayVerifyRequests = _overlayVerifyRequests.receiveAsFlow()

    private val _overlayMissionResults = Channel<OverlayMissionResult>(Channel.BUFFERED)
    val overlayMissionResults = _overlayMissionResults.receiveAsFlow()

    private val _statusMessages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val statusMessages: SharedFlow<String> = _statusMessages.asSharedFlow()

    fun publishStatusMessage(message: String) {
        _statusMessages.tryEmit(message)
    }

    fun publishCapturedDraft(draft: CapturedQaMediaDraft) {
        _pendingDraft.value = draft
    }

    fun consumeDraft() {
        _pendingDraft.value = null
    }

    /** Returns whether the report is safely stored. Sending it happens afterwards. */
    fun submitFromOverlay(submission: OverlayBugSubmission): Boolean = runCatching {
        // Time first, so ids sort in the order the reports were written.
        reportStore.save("${BuildGateClock.nowEpochMs()}_${(1000..9999).random()}", submission)
        _reportSaved.trySend(Unit)
    }.isSuccess

    fun requestVerifyFromOverlay(request: OverlayVerifyRequest) {
        _overlayVerifyRequests.trySend(request)
    }

    fun publishMissionResult(result: OverlayMissionResult) {
        _overlayMissionResults.trySend(result)
    }
}
