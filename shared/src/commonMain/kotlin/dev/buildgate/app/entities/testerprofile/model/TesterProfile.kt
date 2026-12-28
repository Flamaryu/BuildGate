package dev.buildgate.app.entities.testerprofile.model

import dev.buildgate.app.shared.platform.DeviceMetadata
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class KarmaReason {
    SIGNUP_WELCOME,
    DAILY_VERIFICATION,
    DEEPLINK_VERIFIED_BONUS,
    TRIAGED_BUG_BOUNTY,
    DAY_14_COMPLETION_BONUS,
    GRADUATION_COMPLETION_BONUS,
    EARLY_UPGRADER_BONUS,
    FEATURED_SPOTLIGHT_SPEND,
    PRIORITY_BOUNTY_POOL_SPEND,
    BUILD_RETEST_PING_SPEND,
    VETERAN_WAVE_SPEND,
    EXTRA_GRACE_SHIELD_SPEND,
    EARLY_UNINSTALL_PENALTY,
    SPAM_REPORT_PENALTY,
    GHOST_ENROLLMENT_TIMEOUT,
    EARLY_UNENROLL_PENALTY,
    INACTIVE_DROPOUT_PENALTY
}

@Serializable
data class KarmaEntry(
    val id: String,
    @SerialName("user_id") val userId: String,
    val delta: Int,
    val reason: KarmaReason,
    @SerialName("app_id") val appId: String? = null,
    val note: String = "",
    @SerialName("created_at") val createdAtIso: String
)

@Serializable
data class TesterProfile(
    val id: String,
    val username: String,
    @SerialName("google_email") val googleEmail: String = "",
    @SerialName("karma_points") val karmaPoints: Int = 50,
    @SerialName("trusted_score") val trustedScore: Double = 5.0,
    @SerialName("completed_campaigns_count") val completedCampaignsCount: Int = 0,
    @SerialName("registered_devices") val registeredDevices: List<DeviceMetadata> = emptyList(),
    @SerialName("notify_community_launches") val notifyCommunityLaunches: Boolean = true,
    @SerialName("notify_new_apps_digest") val notifyNewAppsDigest: Boolean = true,
    @SerialName("timezone_offset_minutes") val timezoneOffsetMinutes: Int = 0,
    val bio: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("website_url") val websiteUrl: String? = null,
    @SerialName("github_url") val githubUrl: String? = null,
    @SerialName("x_url") val xUrl: String? = null,
    @SerialName("bluesky_url") val blueskyUrl: String? = null,
    @SerialName("mastodon_url") val mastodonUrl: String? = null,
    @SerialName("play_developer_url") val playDeveloperUrl: String? = null,
    @SerialName("is_profile_public") val isProfilePublic: Boolean = true
)
