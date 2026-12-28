package dev.buildgate.app

import dev.buildgate.app.entities.testerprofile.model.SocialNetwork
import dev.buildgate.app.entities.testerprofile.model.SocialNetwork.BLUESKY
import dev.buildgate.app.entities.testerprofile.model.SocialNetwork.GITHUB
import dev.buildgate.app.entities.testerprofile.model.SocialNetwork.MASTODON
import dev.buildgate.app.entities.testerprofile.model.SocialNetwork.REDDIT
import dev.buildgate.app.entities.testerprofile.model.SocialNetwork.X
import dev.buildgate.app.entities.testerprofile.model.normalizeSocialLink
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SocialLinkTest {
    private fun check(network: SocialNetwork, expected: String, vararg inputs: String) =
        inputs.forEach { assertEquals(expected, normalizeSocialLink(network, it), it) }

    @Test fun bluesky() {
        check(
            BLUESKY, "https://bsky.app/profile/ann.bsky.social",
            "ann", "@ann", "@ann.bsky.social", " ann.bsky.social ", "bsky.app/profile/ann.bsky.social",
            "https://bsky.app/profile/ann.bsky.social/", "https://bsky.app/profile/ann.bsky.social/post/3k?ref=x"
        )
        check(BLUESKY, "https://bsky.app/profile/ann.dev", "@ann.dev")
        check(BLUESKY, "https://bsky.app/profile/did:plc:abc123", "https://bsky.app/profile/did:plc:abc123")
    }

    @Test fun mastodon() {
        check(
            MASTODON, "https://hachyderm.io/@ann",
            "@ann@hachyderm.io", "ann@hachyderm.io", "https://hachyderm.io/@ann", "hachyderm.io/@ann/",
            "https://hachyderm.io/users/ann", "https://hachyderm.io/web/@ann", "https://hachyderm.io/@ann/112233",
            // A profile seen from another server points back to its own
            "https://mastodon.social/@ann@hachyderm.io"
        )
    }

    @Test fun reddit() = check(
        REDDIT, "https://www.reddit.com/user/ann_dev",
        "ann_dev", "u/ann_dev", "/u/ann_dev", "https://reddit.com/u/ann_dev", "https://old.reddit.com/user/ann_dev/comments/"
    )

    @Test fun githubAndX() {
        check(GITHUB, "https://github.com/ann", "ann", "@ann", "github.com/ann", "https://www.github.com/ann/")
        check(GITHUB, "https://github.com/ann/app", "https://github.com/ann/app")
        check(X, "https://x.com/ann", "@ann", "https://twitter.com/ann", "https://x.com/ann?s=20")
    }

    @Test fun emptyMeansRemove() = SocialNetwork.entries.forEach { assertEquals("", normalizeSocialLink(it, "  ")) }

    @Test fun rejectsAnythingElse() {
        listOf(
            BLUESKY to "https://evil.com/profile/ann", BLUESKY to "https://bsky.app.evil.com/profile/ann", BLUESKY to "a b",
            MASTODON to "ann", MASTODON to "@ann", MASTODON to "https://evil.com/login?@ann", MASTODON to "javascript:alert(1)",
            MASTODON to "@ann@localhost", MASTODON to "@a\"><script>@x.com",
            REDDIT to "r/androiddev", REDDIT to "https://reddit.com/r/androiddev", REDDIT to "https://evil.com/user/ann",
            GITHUB to "https://evil.com/github.com/ann", X to "https://x.com.evil.com/ann", X to "javascript:alert(1)"
        ).forEach { (network, input) -> assertNull(normalizeSocialLink(network, input), "$network $input") }
    }
}
