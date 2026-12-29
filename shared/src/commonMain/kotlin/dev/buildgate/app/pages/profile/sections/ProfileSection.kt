package dev.buildgate.app.pages.profile.sections

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import dev.buildgate.app.pages.profile.model.ProfileActions
import dev.buildgate.app.pages.profile.model.ProfileSide
import dev.buildgate.app.pages.profile.model.ProfileUiState

/**
 * A drop-in building block of the developer portfolio page.
 *
 * To add a new module (e.g. Follow, Changelog, Testimonials):
 *  1. Create an `object MyThingSection : ProfileSection` in this package.
 *  2. Add it to [DefaultProfileSections] where it should appear.
 * No other section needs to change. Reordering the list reorders the page.
 *
 * Sections never refer to each other. New data goes in [ProfileUiState]; a new kind of tap
 * goes in [ProfileActions] and is handled by the page.
 */
interface ProfileSection {
    /** Stable LazyColumn key. */
    val key: String

    /** Full-bleed sections (e.g. the cover) skip the page's horizontal gutter. */
    val fullBleed: Boolean get() = false

    /** The side of the profile this belongs to, or null to show it on both. */
    val side: ProfileSide? get() = null

    /** Hide the module entirely for this state (e.g. no links, no featured app for visitors). */
    fun isVisible(state: ProfileUiState): Boolean = true

    /** Apps this section shows in full, so app lists do not repeat them. */
    fun highlightedAppRefs(state: ProfileUiState): Set<String> = emptySet()

    @Composable
    fun Content(state: ProfileUiState, actions: ProfileActions)
}

/** Reading width shared by every section, including the text inside full-bleed ones. */
internal val ProfileContentWidth = 760.dp

/** Page order, top to bottom. */
val DefaultProfileSections: List<ProfileSection> = listOf(
    ProfileTopBarSection,
    ProfileHeroSection,
    ProfileLinksSection,
    ProfileSideTabsSection,
    ProfileFeaturedAppSection,
    ProfilePortfolioSection,
    ProfileTesterImpactSection,
    ProfileTestedAppsSection
)
