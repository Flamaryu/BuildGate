package dev.buildgate.app.features.recruit

import dev.buildgate.app.app.navigation.DeepLinkRouter
import dev.buildgate.app.entities.applisting.model.AppListing
import io.ktor.http.encodeURLParameter

enum class PostVenue { REDDIT, DISCORD }

/** [title] is empty where posts have none. */
data class RecruitPost(val title: String, val body: String)

private const val PLAY_MIN_TESTERS = 12
private const val PLAY_MIN_DAYS = 14
private const val MAX_SUMMARY = 400
private const val STANDARD_SUMMARY = "Closed testing campaign on BuildGate"
private val MARKDOWN = Regex("""[\\*_`~|\[\]]""")

/**
 * A post asking for testers. Plain text for Reddit, whose usual editor shows formatting marks as typed. English in every app language, because the groups it goes to are.
 */
fun recruitPost(app: AppListing, testersSoFar: Int, venue: PostVenue): RecruitPost {
    val name = app.title.trim()
    val summary = app.shortSummary.trim().takeIf { it.isNotEmpty() && it != STANDARD_SUMMARY }?.take(MAX_SUMMARY)
    val link = DeepLinkRouter.buildShareableCampaignUrl(app.packageName)
    val soFar = if (testersSoFar in 1..<PLAY_MIN_TESTERS) " I have $testersSoFar so far." else ""
    val need = "Google Play wants $PLAY_MIN_TESTERS testers for $PLAY_MIN_DAYS days before I can release it.$soFar"

    return when (venue) {
        PostVenue.REDDIT -> RecruitPost(
            title = "Looking for Android testers: $name (${app.targetDays}-day closed test)",
            body = listOfNotNull(
                "Hi! I'm looking for people to test my Android app, $name.",
                summary,
                need,
                "What you'd do: open the app for about a minute a day, and tell me about anything that breaks.",
                "What you'd get: Karma on BuildGate, which helps your own app get testers. You can also see which of your bugs were fixed.",
                "Join here: $link"
            ).joinToString("\n\n")
        )
        PostVenue.DISCORD -> RecruitPost(
            title = "",
            body = listOfNotNull(
                "Looking for Android testers for **${escaped(name)}**" + (summary?.let { "\n" + escaped(it) } ?: ""),
                "$need It takes about a minute a day, and you earn Karma that helps your own app get testers.",
                "Join here: $link"
            ).joinToString("\n\n")
        )
    }
}

/** Opens Reddit's own form with the post filled in. The person still picks the community and posts it. */
fun redditSubmitUrl(post: RecruitPost): String =
    "https://www.reddit.com/submit?type=TEXT&title=${post.title.encodeURLParameter()}&text=${post.body.encodeURLParameter()}"

private fun escaped(text: String): String = text.replace(MARKDOWN) { "\\" + it.value }
