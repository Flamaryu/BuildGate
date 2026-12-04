package dev.buildgate.app.entities.enrollment.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class EnrollmentStatus {
    PENDING_INSTALL,
    ACTIVE,
    COMPLETED,
    DROPPED_UNINSTALLED,
    DROPPED_INACTIVE
}

@Serializable
data class Enrollment(
    val id: String,
    @SerialName("app_id") val appId: String,
    @SerialName("tester_id") val testerId: String,
    @SerialName("has_joined_google_group") val hasJoinedGoogleGroup: Boolean = false,
    @SerialName("has_accepted_play_opt_in") val hasAcceptedPlayOptIn: Boolean = false,
    @SerialName("verified_days_count") val verifiedDaysCount: Int = 0,
    @SerialName("current_streak") val currentStreak: Int = 0,
    @SerialName("missed_days_used") val missedDaysUsed: Int = 0,
    @SerialName("extra_grace_days") val extraGraceDays: Int = 0,
    @SerialName("last_verified_utc_date") val lastVerifiedUtcDate: String? = null,
    @SerialName("last_seen_version_code") val lastSeenVersionCode: Long? = null,
    val status: EnrollmentStatus = EnrollmentStatus.ACTIVE,
    @SerialName("enrolled_at") val enrolledAtIso: String = "",
    @kotlinx.serialization.Transient val testerUsername: String? = null,
    @kotlinx.serialization.Transient val testerTrustScore: Double? = null,
    @kotlinx.serialization.Transient val testerCompletedCampaigns: Int = 0
) {
    val testerDisplayHandle: String?
        get() = testerUsername?.trim()?.takeIf { it.isNotBlank() }?.let { "@$it" }

    val testerTrustLabel: String
        get() {
            val score = testerTrustScore ?: 5.0
            val rounded = ((score * 10.0).toInt() / 10.0)
            val badge = when {
                testerCompletedCampaigns >= 2 && score >= 4.5 -> "⭐ Veteran"
                score >= 4.5 -> "🛡️ Reliable"
                score >= 3.5 -> "🟡 Watch"
                else -> "⚠️ Low Trust"
            }
            return "★ $rounded · $badge"
        }
}
