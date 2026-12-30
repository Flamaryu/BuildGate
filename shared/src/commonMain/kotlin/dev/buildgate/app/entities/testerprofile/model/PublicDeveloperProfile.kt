package dev.buildgate.app.entities.testerprofile.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PublicDeveloperProfile(
    val id: String,
    val username: String,
    val bio: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("website_url") val websiteUrl: String? = null,
    @SerialName("github_url") val githubUrl: String? = null,
    @SerialName("x_url") val xUrl: String? = null,
    @SerialName("bluesky_url") val blueskyUrl: String? = null,
    @SerialName("mastodon_url") val mastodonUrl: String? = null,
    @SerialName("reddit_url") val redditUrl: String? = null,
    @SerialName("play_developer_url") val playDeveloperUrl: String? = null,
    @SerialName("is_profile_public") val isProfilePublic: Boolean = true,
    @SerialName("karma_points") val karmaPoints: Int = 50,
    @SerialName("trusted_score") val trustedScore: Double = 5.0,
    @SerialName("completed_campaigns_count") val completedCampaignsCount: Int = 0,
    @SerialName("member_since") val memberSinceIso: String = "",
    @SerialName("apps_published_count") val appsPublishedCount: Int = 0,
    @SerialName("apps_graduated_count") val appsGraduatedCount: Int = 0,
    @SerialName("play_verified_count") val playVerifiedCount: Int = 0,
    @SerialName("bugs_triaged_count") val bugsTriagedCount: Int = 0,
    @SerialName("reports_filed_count") val reportsFiledCount: Int = 0,
    @SerialName("testers_helped_count") val testersHelpedCount: Int = 0,
    /** Owner-pinned featured app: `bg:<app_listing_id>` or `ext:<showcase_item_id>`. */
    @SerialName("featured_app_ref") val featuredAppRef: String? = null,
    /** 1 to 100 for the first people to list an app or reach day 14 of a test. */
    @SerialName("founder_number") val founderNumber: Int? = null
) {
    val memberSinceLabel: String
        get() = memberSinceIso.take(10).takeIf { it.length == 10 } ?: "2026"

    /** e.g. "Dec 2026" — falls back to the raw year when the ISO date is missing. */
    val memberSinceMonthYear: String
        get() {
            val year = memberSinceIso.take(4).takeIf { it.length == 4 } ?: return "2026"
            val month = memberSinceIso.drop(5).take(2).toIntOrNull()
            val names = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
            return if (month != null && month in 1..12) "${names[month - 1]} $year" else year
        }
}

@Serializable
data class DeveloperShowcaseItem(
    val id: String,
    @SerialName("owner_id") val ownerId: String = "",
    val title: String,
    @SerialName("package_name") val packageName: String? = null,
    @SerialName("play_store_url") val playStoreUrl: String,
    @SerialName("short_description") val shortDescription: String = "",
    @SerialName("icon_url") val iconUrl: String? = null,
    @SerialName("screenshot_urls") val screenshotUrls: List<String> = emptyList(),
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("created_at") val createdAtIso: String = ""
)

data class DeveloperProfileLookupResult(
    val found: Boolean,
    val isPrivate: Boolean = false,
    val isOwner: Boolean = false,
    val profile: PublicDeveloperProfile? = null,
    val showcaseItems: List<DeveloperShowcaseItem> = emptyList(),
    /** False while the server has no place to store a Reddit link yet. */
    val supportsReddit: Boolean = true
)
