package dev.buildgate.app.entities.notification.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AppNotification(
    val id: String,
    @SerialName("user_id") val userId: String,
    val type: String,
    val title: String,
    val body: String,
    @SerialName("target_app_id") val targetAppId: String? = null,
    @SerialName("target_feedback_id") val targetFeedbackId: String? = null,
    @SerialName("is_read") val isRead: Boolean = false,
    @SerialName("created_at") val createdAtIso: String = ""
)
