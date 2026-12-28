package dev.buildgate.app.entities.testerprofile.model

enum class SocialNetwork(val label: String, val example: String) {
    BLUESKY("Bluesky", "@name.bsky.social"),
    MASTODON("Mastodon", "@name@mastodon.social"),
    REDDIT("Reddit", "u/name"),
    GITHUB("GitHub", "name"),
    X("X", "@name")
}

/** Links added after the first version of profiles. "" removes a link. A null [reddit] is not sent. */
data class SocialLinks(val bluesky: String, val mastodon: String, val reddit: String?)

private val BlueskyHandle = Regex("""([A-Za-z0-9-]+\.)+[A-Za-z]{2,}|did:[a-z]+:[A-Za-z0-9._:-]+""")
private val MastodonAddress = Regex("""@?([A-Za-z0-9_.-]+)@((?:[A-Za-z0-9-]+\.)+[A-Za-z]{2,})""")
private val MastodonPage = Regex("""((?:[A-Za-z0-9-]+\.)+[A-Za-z]{2,})/(?:@|users/|web/@)([A-Za-z0-9_.-]+)(?:/.*)?""")
private val MastodonRemotePage = Regex("""[^/]+/@([A-Za-z0-9_.-]+@[A-Za-z0-9.-]+)(?:/.*)?""")
private val RedditName = Regex("""[A-Za-z0-9_-]{3,20}""")
private val GitHubPath = Regex("""[A-Za-z0-9-]+(/[A-Za-z0-9._-]+)?""")
private val XName = Regex("""[A-Za-z0-9_]{1,15}""")

/**
 * Turns whatever someone typed or pasted (a handle or a link) into one clean https link.
 * Returns "" for empty input, which removes the link, and null when it is not a profile
 * on [network]. The database checks the result again.
 */
fun normalizeSocialLink(network: SocialNetwork, input: String): String? {
    val text = input.trim()
    if (text.isEmpty()) return ""
    val bare = text.replace(Regex("^https?://", RegexOption.IGNORE_CASE), "")
        .substringBefore('?').substringBefore('#').trimEnd('/')

    /** The part after one of [hosts], or null when this is not a link to them. */
    fun pathOn(vararg hosts: String): String? = hosts.firstNotNullOfOrNull { host ->
        bare.takeIf { it.startsWith("$host/", ignoreCase = true) }?.drop(host.length + 1)
    }

    return when (network) {
        SocialNetwork.BLUESKY -> {
            val handle = pathOn("bsky.app/profile", "www.bsky.app/profile")?.substringBefore('/') ?: bare.removePrefix("@")
            val full = if ('.' in handle || ':' in handle) handle else "$handle.bsky.social"
            full.takeIf(BlueskyHandle::matches)?.let { "https://bsky.app/profile/$it" }
        }
        SocialNetwork.MASTODON -> {
            val address = MastodonRemotePage.matchEntire(bare)?.groupValues?.get(1) ?: bare
            MastodonAddress.matchEntire(address)?.destructured?.let { (name, server) -> "https://${server.lowercase()}/@$name" }
                ?: MastodonPage.matchEntire(bare)?.destructured?.let { (server, name) -> "https://${server.lowercase()}/@$name" }
        }
        SocialNetwork.REDDIT -> {
            val path = pathOn("www.reddit.com", "old.reddit.com", "reddit.com") ?: bare.removePrefix("/").removePrefix("@")
            val name = when {
                path.startsWith("u/") || path.startsWith("user/") -> path.substringAfter('/').substringBefore('/')
                else -> path
            }
            name.takeIf(RedditName::matches)?.let { "https://www.reddit.com/user/$it" }
        }
        SocialNetwork.GITHUB ->
            (pathOn("www.github.com", "github.com") ?: bare.removePrefix("@").takeIf { '/' !in it })
                ?.takeIf(GitHubPath::matches)?.let { "https://github.com/$it" }
        SocialNetwork.X ->
            (pathOn("www.x.com", "x.com", "www.twitter.com", "twitter.com", "mobile.twitter.com")?.substringBefore('/')
                ?: bare.removePrefix("@"))
                .takeIf(XName::matches)?.let { "https://x.com/$it" }
    }
}
