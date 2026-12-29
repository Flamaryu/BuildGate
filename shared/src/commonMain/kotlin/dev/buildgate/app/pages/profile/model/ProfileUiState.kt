package dev.buildgate.app.pages.profile.model

import dev.buildgate.app.entities.testerprofile.model.PublicDeveloperProfile
import dev.buildgate.app.entities.testerprofile.model.TesterRecord
import dev.buildgate.app.pages.profile.playstats.PlayStoreStats

/**
 * Immutable snapshot every profile section reads from. Sections never fetch data
 * themselves — add a field here and every module can use it.
 */
data class ProfileUiState(
    val profile: PublicDeveloperProfile,
    val isOwner: Boolean,
    val isSignedIn: Boolean,
    val shareUrl: String,
    val liveApps: List<PortfolioApp>,
    val testingApps: List<PortfolioApp>,
    val externalApps: List<PortfolioApp>,
    val featuredApp: PortfolioApp?,
    /** Keyed by package name. Empty until a real [dev.buildgate.app.pages.profile.playstats.PlayStoreStatsProvider] is wired. */
    val playStats: Map<String, PlayStoreStats> = emptyMap(),
    val testerRecord: TesterRecord? = null,
    /** Sides that have something to show, and the one on screen. */
    val sides: List<ProfileSide> = listOf(ProfileSide.DEVELOPER),
    val side: ProfileSide = ProfileSide.DEVELOPER,
    /** Apps another section on screen already shows in full, so lists can leave them out. */
    val highlightedAppRefs: Set<String> = emptySet()
) {
    val allApps: List<PortfolioApp> get() = liveApps + testingApps + externalApps
    val isVerifiedPublisher: Boolean get() = profile.playVerifiedCount > 0 || profile.appsGraduatedCount > 0

    fun statsFor(app: PortfolioApp): PlayStoreStats? =
        app.packageName?.let { playStats[it] }?.takeIf { it.hasAnyData }
}

/**
 * Every user intent a section can raise. The page host implements these once,
 * so sections stay pure UI and can be added, removed or reordered freely.
 */
class ProfileActions(
    val onBack: () -> Unit,
    val onShare: () -> Unit,
    val onEditProfile: () -> Unit,
    val onAddShowcaseApp: () -> Unit,
    val onOpenAppDetails: (PortfolioApp) -> Unit,
    val onPrimaryAppAction: (PortfolioApp) -> Unit,
    val onPickFeaturedApp: () -> Unit,
    val onSelectSide: (ProfileSide) -> Unit,
    val onOpenCampaign: (String) -> Unit,
    val onOpenUrl: (String) -> Unit,
    val onReport: () -> Unit
)
