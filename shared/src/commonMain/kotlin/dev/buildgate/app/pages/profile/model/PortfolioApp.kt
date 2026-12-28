package dev.buildgate.app.pages.profile.model

import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.testerprofile.model.DeveloperShowcaseItem
import dev.buildgate.app.shared.time.BuildGateClock
import dev.buildgate.app.widgets.daystrip.DayStripState
import dev.buildgate.app.widgets.daystrip.dayStripProgress
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** Where an app sits in a developer's portfolio. Drives tabs, badges and the primary CTA. */
enum class PortfolioAppKind { LIVE, TESTING, EXTERNAL }

/**
 * One display model for every app on a profile, whether it is a BuildGate listing
 * or an external showcase item. Sections only ever render [PortfolioApp], so new
 * app sources can be added by writing another `toPortfolioApp()` mapper.
 */
data class PortfolioApp(
    /** Stable reference persisted as `profiles.featured_app_ref` (`bg:<id>` / `ext:<id>`). */
    val ref: String,
    val kind: PortfolioAppKind,
    val title: String,
    val category: String,
    val summary: String,
    val iconUrl: String?,
    val screenshotUrls: List<String> = emptyList(),
    /** Android package, used for Play stats lookups. May be null for non-Play projects. */
    val packageName: String? = null,
    /** External destination (Play listing or project URL). */
    val externalUrl: String? = null,
    /** BuildGate campaign package to open in-app for closed tests. */
    val campaignPackage: String? = null,
    val isPlayVerified: Boolean = false,
    val activeTesters: Int = 0,
    val targetTesters: Int = 0,
    val buildVersion: String? = null,
    /** Days into the shared test clock. Null when no test is running. */
    val testStrip: DayStripState? = null,
    /** Original showcase row, kept so owners can edit/delete it. */
    val showcaseItem: DeveloperShowcaseItem? = null
) {
    val isEditableShowcase: Boolean get() = showcaseItem != null
}

fun AppListing.toPortfolioApp(): PortfolioApp {
    val live = isGraduated
    return PortfolioApp(
        ref = "bg:$id",
        kind = if (live) PortfolioAppKind.LIVE else PortfolioAppKind.TESTING,
        title = title,
        category = category,
        summary = (if (live) graduationNote else null)?.takeIf { it.isNotBlank() } ?: shortSummary,
        iconUrl = iconUrl,
        packageName = packageName,
        externalUrl = if (live) resolvedPlayStoreUrl else null,
        campaignPackage = if (live) null else packageName,
        isPlayVerified = isPlayVerified,
        activeTesters = activeTestersCount,
        targetTesters = targetTesters,
        buildVersion = currentBuildVersion,
        testStrip = if (live) null else cohortStartDateLabel?.let { start ->
            runCatching { LocalDate.parse(start).daysUntil(LocalDate.parse(BuildGateClock.todayUtcDate())) }
                .getOrNull()
                ?.let { dayStripProgress(it, targetDays) }
        }
    )
}

fun DeveloperShowcaseItem.toPortfolioApp(): PortfolioApp = PortfolioApp(
    ref = "ext:$id",
    kind = PortfolioAppKind.EXTERNAL,
    title = title,
    category = when {
        playStoreUrl.contains("play.google.com") -> "Google Play"
        else -> playStoreUrl.removePrefix("https://").substringBefore('/').removePrefix("www.")
    },
    summary = shortDescription,
    iconUrl = iconUrl,
    screenshotUrls = screenshotUrls,
    packageName = packageName?.takeIf { it.isNotBlank() } ?: extractPlayPackage(playStoreUrl),
    externalUrl = playStoreUrl,
    showcaseItem = this
)

/** Pulls `id=` out of a Play listing URL so external apps can still get Play stats. */
internal fun extractPlayPackage(url: String): String? {
    if (!url.contains("play.google.com")) return null
    return url.substringAfter("id=", "").substringBefore('&').takeIf { it.isNotBlank() }
}
