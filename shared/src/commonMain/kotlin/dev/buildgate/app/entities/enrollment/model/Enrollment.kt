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
    /** The tester's own calendar day, `yyyy-MM-dd`. */
    @SerialName("last_verified_local_date") val lastCheckInDay: String? = null,
    @SerialName("last_seen_version_code") val lastSeenVersionCode: Long? = null,
    @SerialName("deeplink_tester_token") val deeplinkTesterToken: String? = null,
    val status: EnrollmentStatus = EnrollmentStatus.ACTIVE,
    @SerialName("enrolled_at") val enrolledAtIso: String = "",
    @kotlinx.serialization.Transient val testerUsername: String? = null,
    @kotlinx.serialization.Transient val testerTrustScore: Double? = null,
    @kotlinx.serialization.Transient val testerCompletedCampaigns: Int = 0
) {
    /** Later than [today] happens when someone checks in and then flies west. */
    fun isCheckedIn(today: String): Boolean = lastCheckInDay != null && lastCheckInDay >= today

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

@Serializable
data class TelemetryLabelCount(
    val label: String,
    val count: Int = 0
)

@Serializable
data class TelemetryDeviceSpec(
    val model: String,
    @SerialName("device_type") val deviceType: String = "Phone",
    @SerialName("os_version") val osVersion: String = "",
    @SerialName("screen_resolution") val screenResolution: String = "",
    @SerialName("screen_dpi") val screenDpi: Int? = null,
    val count: Int = 1
)

@Serializable
data class ExternalTelemetrySummary(
    @SerialName("opened_today") val openedToday: Int = 0,
    @SerialName("active_10s_today") val active10sToday: Int = 0,
    @SerialName("verified_60s_today") val verified60sToday: Int = 0,
    @SerialName("unique_14d_installs") val unique14dInstalls: Int = 0,
    @SerialName("device_types") val deviceTypeCounts: Map<String, Int> = emptyMap(),
    @SerialName("os_versions") val osVersionCounts: List<TelemetryLabelCount> = emptyList(),
    @SerialName("models") val deviceSpecs: List<TelemetryDeviceSpec> = emptyList()
)
