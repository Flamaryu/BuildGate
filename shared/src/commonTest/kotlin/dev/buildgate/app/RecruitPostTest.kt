package dev.buildgate.app

import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.features.recruit.PostVenue
import dev.buildgate.app.features.recruit.recruitPost
import dev.buildgate.app.features.recruit.redditSubmitUrl
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecruitPostTest {
    private fun app(title: String = "Tide Tables", summary: String = "Tide times for your beach") = AppListing(
        id = "1", ownerId = "u", packageName = "com.demo.tides", title = title, shortSummary = summary,
        playStoreOptInUrl = "https://play.google.com/apps/testing/x", googleGroupUrl = "https://groups.google.com/g/x"
    )

    @Test fun bothVersionsNameTheAppAndLinkToItsPage() = PostVenue.entries.forEach {
        val body = recruitPost(app(), 2, it).body
        assertContains(body, "Tide Tables")
        assertContains(body, "Tide times for your beach")
        assertContains(body, "https://buildgatehub.com/app/com.demo.tides")
    }

    @Test fun onlyRedditHasATitle() {
        assertContains(recruitPost(app(), 2, PostVenue.REDDIT).title, "Tide Tables")
        assertEquals("", recruitPost(app(), 2, PostVenue.DISCORD).title)
    }

    @Test fun saysHowManyTestersThereAreButNotWhenThereAreNone() {
        assertContains(recruitPost(app(), 2, PostVenue.REDDIT).body, "I have 2 so far")
        assertFalse("so far" in recruitPost(app(), 0, PostVenue.REDDIT).body)
    }

    @Test fun googleAsksForFourteenDaysHoweverLongTheTestIs() {
        val post = recruitPost(app().copy(targetDays = 21), 0, PostVenue.REDDIT)
        assertContains(post.title, "21-day")
        assertContains(post.body, "12 testers for 14 days")
    }

    @Test fun leavesOutTheStandardSummary() {
        val standard = AppListing("1", "u", "a.b", "T", playStoreOptInUrl = "", googleGroupUrl = "").shortSummary
        PostVenue.entries.forEach {
            assertFalse(standard in recruitPost(app(summary = standard), 0, it).body)
            assertFalse("\n\n\n" in recruitPost(app(summary = " "), 0, it).body)
        }
    }

    @Test fun doesNotCountTestersOnceThereAreEnough() {
        assertContains(recruitPost(app(), 11, PostVenue.REDDIT).body, "I have 11 so far")
        PostVenue.entries.forEach { assertFalse("so far" in recruitPost(app(), 12, it).body) }
    }

    /** Reddit's usual editor shows formatting marks as typed. Discord turns them into bold. */
    @Test fun onlyDiscordUsesFormattingMarks() {
        val post = recruitPost(app("my_app *beta*", "Runs on 5_1"), 2, PostVenue.REDDIT)
        assertContains(post.body, "my_app *beta*")
        assertFalse("**" in post.body || "\\" in post.body)
        assertContains(recruitPost(app("my_app *beta*"), 0, PostVenue.DISCORD).body, """**my\_app \*beta\***""")
    }

    @Test fun discordFitsInOneMessage() =
        assertTrue(recruitPost(app("T".repeat(80), "s".repeat(5000)), 11, PostVenue.DISCORD).body.length <= 2000)

    @Test fun redditLinkCarriesTheWholePost() {
        val url = redditSubmitUrl(recruitPost(app("Q&A #1"), 2, PostVenue.REDDIT))
        assertTrue(url.startsWith("https://www.reddit.com/submit?"))
        assertFalse(" " in url || "\n" in url || "#" in url)
        assertEquals(3, url.substringAfter("?").split("&").size)
        assertContains(url, "Q%26A%20%231")
    }
}
