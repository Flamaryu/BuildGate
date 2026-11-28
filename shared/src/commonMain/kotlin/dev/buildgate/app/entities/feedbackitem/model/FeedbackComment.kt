package dev.buildgate.app.entities.feedbackitem.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FeedbackComment(
    val id: String,
    @SerialName("feedback_id") val feedbackId: String,
    @SerialName("author_id") val authorId: String,
    val authorUsername: String = "Tester",
    val body: String,
    @SerialName("reply_to_comment_id") val replyToCommentId: String? = null,
    @SerialName("reply_to_user_id") val replyToUserId: String? = null,
    val replyToUsername: String? = null,
    @SerialName("is_flagged") val isFlagged: Boolean = false,
    @SerialName("created_at") val createdAtIso: String = ""
)
