package dev.buildgate.app.entities.feedbackitem.repository

import dev.buildgate.app.entities.feedbackitem.model.FeedbackCategory
import dev.buildgate.app.entities.feedbackitem.model.FeedbackComment
import dev.buildgate.app.entities.feedbackitem.model.FeedbackItem
import dev.buildgate.app.entities.feedbackitem.model.FeedbackStatus
import dev.buildgate.app.shared.platform.DeviceMetadata
import dev.buildgate.app.shared.time.BuildGateClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

data class StatusUpdateResult(
    val updatedItem: FeedbackItem?,
    val newlyAwardedBountyToAuthorId: String? = null
)

interface FeedbackRepository {
    /** Loads the latest from the server; on failure the current data stays. */
    suspend fun refresh() {}
    fun getFeedbackForApp(appId: String): Flow<List<FeedbackItem>>
    suspend fun submitFeedback(
        appId: String,
        authorId: String,
        authorUsername: String = "Tester",
        sessionId: String? = null,
        buildVersion: String,
        category: FeedbackCategory,
        title: String,
        description: String,
        deviceMetadata: DeviceMetadata,
        screenshotBytes: ByteArray? = null,
        screenshotFileName: String? = null,
        videoClipBytes: ByteArray? = null,
        videoFileName: String? = null,
        mediaDurationMs: Int? = null,
        localPreviewUri: String? = null
    ): FeedbackItem
    suspend fun updateFeedbackStatus(feedbackId: String, newStatus: FeedbackStatus): StatusUpdateResult
    suspend fun upvoteFeedback(feedbackId: String)
    fun getCommentsForFeedback(feedbackId: String): Flow<List<FeedbackComment>>
    suspend fun addComment(
        feedbackId: String,
        body: String,
        replyToCommentId: String? = null,
        replyToUserId: String? = null
    ): Result<FeedbackComment>
    suspend fun deleteComment(commentId: String): Result<Unit>
    suspend fun flagComment(commentId: String): Result<Unit>
}

class DemoFeedbackRepository : FeedbackRepository {

    private val feedbackState = MutableStateFlow(
        listOf(
            FeedbackItem(
                id = "fb_1",
                appId = "app_1",
                authorId = "tester_1",
                authorUsername = "MKDInteractive",
                buildVersion = "v1.6.0",
                category = FeedbackCategory.BUG,
                status = FeedbackStatus.OPEN,
                title = "Frame dip during heavy enemy spawns on Wave 3",
                description = "Steps to reproduce:\n1. Start Shatter Horde: Arena Survivor.\n2. Reach Wave 3 with area-of-effect upgrades active.\n3. Notice brief frame hitch when swarm spawns simultaneously.",
                deviceMetadata = DeviceMetadata(
                    model = "Samsung Galaxy",
                    osVersion = "Android 15 (API 35)",
                    screenResolution = "1080x2340",
                    aspectRatio = "19.5:9",
                    platformName = "Android Mobile"
                ),
                upvotes = 3,
                createdAtIso = "2026-11-22T14:10:00Z"
            ),
            FeedbackItem(
                id = "fb_2",
                appId = "app_2",
                authorId = "tester_2",
                authorUsername = "MayaQA",
                buildVersion = "v1.3.1",
                category = FeedbackCategory.UX_FRICTION,
                status = FeedbackStatus.IN_PROGRESS,
                title = "Edge bento pieces feel slightly tight near gesture bar",
                description = "Dragging pieces from the bottom tray on Bento Neko occasionally triggers Android back/home gesture.",
                deviceMetadata = DeviceMetadata(
                    model = "Google Pixel 9",
                    osVersion = "Android 15 (API 35)",
                    screenResolution = "1080x2424",
                    aspectRatio = "20:9",
                    platformName = "Android Mobile"
                ),
                upvotes = 6,
                bountyAwarded = true,
                createdAtIso = "2026-11-21T09:30:00Z"
            ),
            FeedbackItem(
                id = "fb_3",
                appId = "app_3",
                authorId = "tester_3",
                authorUsername = "KenjiBuilds",
                buildVersion = "v1.3.0",
                category = FeedbackCategory.IDEA,
                status = FeedbackStatus.FIXED,
                title = "Add subtle haptic pulse when folding space",
                description = "A light vibration cue on Spacefold transitions would make timing feel even snappier.",
                deviceMetadata = DeviceMetadata(
                    model = "Xiaomi 14 Pro",
                    osVersion = "Android 14 (API 34)",
                    screenResolution = "1440x3200",
                    aspectRatio = "20:9",
                    platformName = "Android Mobile"
                ),
                upvotes = 9,
                bountyAwarded = true,
                createdAtIso = "2026-11-19T18:45:00Z"
            )
        )
    )

    override fun getFeedbackForApp(appId: String): Flow<List<FeedbackItem>> =
        feedbackState.map { list -> list.filter { it.appId == appId } }

    override suspend fun submitFeedback(
        appId: String,
        authorId: String,
        authorUsername: String,
        sessionId: String?,
        buildVersion: String,
        category: FeedbackCategory,
        title: String,
        description: String,
        deviceMetadata: DeviceMetadata,
        screenshotBytes: ByteArray?,
        screenshotFileName: String?,
        videoClipBytes: ByteArray?,
        videoFileName: String?,
        mediaDurationMs: Int?,
        localPreviewUri: String?
    ): FeedbackItem {
        val screenshotTag = when {
            !localPreviewUri.isNullOrBlank() && videoClipBytes == null -> localPreviewUri
            screenshotBytes != null -> "demo://media/screenshot_${feedbackState.value.size + 1}_${screenshotFileName ?: "capture.webp"}"
            else -> null
        }
        val videoTag = when {
            !localPreviewUri.isNullOrBlank() && videoClipBytes != null -> localPreviewUri
            videoClipBytes != null -> "demo://media/clip_${feedbackState.value.size + 1}_${videoFileName ?: "clip.mp4"}"
            else -> null
        }

        val item = FeedbackItem(
            id = "fb_${feedbackState.value.size + 1}",
            appId = appId,
            authorId = authorId,
            authorUsername = authorUsername,
            sessionId = sessionId,
            buildVersion = buildVersion,
            category = category,
            status = FeedbackStatus.OPEN,
            title = title.trim(),
            description = description.trim(),
            deviceMetadata = deviceMetadata,
            screenshotUrl = screenshotTag,
            videoClipUrl = videoTag,
            mediaDurationMs = mediaDurationMs,
            upvotes = 1,
            createdAtIso = BuildGateClock.nowIso()
        )
        feedbackState.update { listOf(item) + it }
        return item
    }

    override suspend fun updateFeedbackStatus(feedbackId: String, newStatus: FeedbackStatus): StatusUpdateResult {
        var awardedAuthor: String? = null
        var updatedRef: FeedbackItem? = null

        feedbackState.update { list ->
            list.map { item ->
                if (item.id == feedbackId) {
                    val shouldAward = !item.bountyAwarded &&
                        (newStatus == FeedbackStatus.IN_PROGRESS || newStatus == FeedbackStatus.FIXED)
                    if (shouldAward) {
                        awardedAuthor = item.authorId
                    }
                    val next = item.copy(
                        status = newStatus,
                        bountyAwarded = item.bountyAwarded || shouldAward
                    )
                    updatedRef = next
                    next
                } else {
                    item
                }
            }
        }
        return StatusUpdateResult(updatedRef, awardedAuthor)
    }

    private val commentsState = MutableStateFlow(
        listOf(
            FeedbackComment(
                id = "cmt_1",
                feedbackId = "fb_1",
                authorId = "tester_1",
                authorUsername = "MKDInteractive",
                body = "Thanks for catching this! Does it still hitch on v1.6.1?",
                createdAtIso = "2026-11-23T10:15:00Z"
            )
        )
    )

    override suspend fun upvoteFeedback(feedbackId: String) {
        feedbackState.update { list ->
            list.map {
                if (it.id == feedbackId) {
                    val nextUpvoted = !it.hasUserUpvoted
                    val nextCount = (it.upvotes + if (nextUpvoted) 1 else -1).coerceAtLeast(0)
                    it.copy(upvotes = nextCount, hasUserUpvoted = nextUpvoted)
                } else it
            }
        }
    }

    override fun getCommentsForFeedback(feedbackId: String): Flow<List<FeedbackComment>> =
        commentsState.map { list -> list.filter { it.feedbackId == feedbackId && !it.isFlagged } }

    override suspend fun addComment(
        feedbackId: String,
        body: String,
        replyToCommentId: String?,
        replyToUserId: String?
    ): Result<FeedbackComment> = runCatching {
        val clean = body.trim()
        require(clean.isNotBlank()) { "Reply cannot be empty" }
        val replyTargetName = replyToCommentId?.let { cid ->
            commentsState.value.find { it.id == cid }?.authorUsername
        }
        val comment = FeedbackComment(
            id = "cmt_${commentsState.value.size + 1}",
            feedbackId = feedbackId,
            authorId = "tester_1",
            authorUsername = "You",
            body = clean,
            replyToCommentId = replyToCommentId,
            replyToUserId = replyToUserId,
            replyToUsername = replyTargetName,
            createdAtIso = BuildGateClock.nowIso()
        )
        commentsState.update { it + comment }
        comment
    }

    override suspend fun deleteComment(commentId: String): Result<Unit> = runCatching {
        commentsState.update { list -> list.filterNot { it.id == commentId } }
    }

    override suspend fun flagComment(commentId: String): Result<Unit> = runCatching {
        commentsState.update { list ->
            list.map { if (it.id == commentId) it.copy(isFlagged = true) else it }
        }
    }
}
