package dev.buildgate.app.pages.profile.playstats

/**
 * Google Play listing stats shown on portfolio cards.
 *
 * MVP status: modelled and rendered, NOT wired to a data source yet. The profile page
 * uses [NoOpPlayStoreStatsProvider] by default, so every lookup returns null and the
 * stats UI stays hidden. To go live, implement [PlayStoreStatsProvider] (e.g. a Supabase
 * Edge Function that caches Play listing data) and pass it to `DeveloperProfilePage`
 * or bind it in Koin.
 */
data class PlayStoreStats(
    val rating: Double? = null,
    val ratingsCount: Long? = null,
    /** Play's bucketed label, e.g. "10K+". */
    val installsLabel: String? = null,
    /** ISO date of the last Play update. */
    val lastUpdatedIso: String? = null
) {
    val hasAnyData: Boolean
        get() = rating != null || ratingsCount != null || !installsLabel.isNullOrBlank() || !lastUpdatedIso.isNullOrBlank()
}

fun interface PlayStoreStatsProvider {
    /** Returns stats for [packageName], or null when unavailable. Must not throw. */
    suspend fun fetch(packageName: String): PlayStoreStats?
}

/** Default provider for MVP 1: no network calls, no stats. */
object NoOpPlayStoreStatsProvider : PlayStoreStatsProvider {
    override suspend fun fetch(packageName: String): PlayStoreStats? = null
}

/** Compact count formatting for review totals: 1234 -> "1.2K", 2_500_000 -> "2.5M". */
fun formatCompactCount(value: Long): String {
    fun oneDecimal(v: Double): String {
        val rounded = (v * 10).toLong() / 10.0
        return if (rounded % 1.0 == 0.0) rounded.toLong().toString() else rounded.toString()
    }
    return when {
        value >= 1_000_000 -> oneDecimal(value / 1_000_000.0) + "M"
        value >= 1_000 -> oneDecimal(value / 1_000.0) + "K"
        else -> value.toString()
    }
}
