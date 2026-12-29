package dev.buildgate.app

import androidx.compose.runtime.Composable
import dev.buildgate.app.entities.testerprofile.model.PublicDeveloperProfile
import dev.buildgate.app.entities.testerprofile.model.TestedApp
import dev.buildgate.app.entities.testerprofile.model.TesterRecord
import dev.buildgate.app.pages.profile.model.PortfolioApp
import dev.buildgate.app.pages.profile.model.PortfolioAppKind
import dev.buildgate.app.pages.profile.model.ProfileActions
import dev.buildgate.app.pages.profile.model.ProfileSide
import dev.buildgate.app.pages.profile.model.ProfileUiState
import dev.buildgate.app.pages.profile.sections.DefaultProfileSections
import dev.buildgate.app.pages.profile.sections.ProfileFeaturedAppSection
import dev.buildgate.app.pages.profile.sections.ProfileHeroSection
import dev.buildgate.app.pages.profile.sections.ProfilePortfolioSection
import dev.buildgate.app.pages.profile.sections.ProfileSection
import dev.buildgate.app.pages.profile.sections.ProfileSideTabsSection
import dev.buildgate.app.pages.profile.sections.ProfileTestedAppsSection
import dev.buildgate.app.pages.profile.sections.ProfileTesterImpactSection
import dev.buildgate.app.pages.profile.sections.layoutProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Sections can be moved, added or removed by editing the list alone. */
class ProfileLayoutTest {
    private fun app(id: String) = PortfolioApp(
        ref = "bg:$id", kind = PortfolioAppKind.LIVE, title = id, category = "Tools", summary = "", iconUrl = null
    )

    private val one = app("1")
    private val two = app("2")
    private val tester = TesterRecord(bugsConfirmed = 1, appsTested = 1, apps = listOf(TestedApp("9", "Other")))

    private fun state(apps: List<PortfolioApp> = listOf(one, two), record: TesterRecord? = tester) = ProfileUiState(
        profile = PublicDeveloperProfile(id = "u", username = "ada"),
        isOwner = false, isSignedIn = false, shareUrl = "",
        liveApps = apps, testingApps = emptyList(), externalApps = emptyList(),
        featuredApp = apps.firstOrNull(), testerRecord = record
    )

    private object NewSection : ProfileSection {
        override val key = "new"
        @Composable override fun Content(state: ProfileUiState, actions: ProfileActions) = Unit
    }

    @Test fun keysAreUnique() =
        assertEquals(DefaultProfileSections.size, DefaultProfileSections.map { it.key }.toSet().size)

    @Test fun theListAloneDecidesTheOrder() {
        val order = DefaultProfileSections.reversed()
        val shown = layoutProfile(order, state(), null).sections
        assertEquals(order.filter { it in shown }, shown)
    }

    @Test fun aNewSectionLeavesTheOthersAlone() {
        val before = layoutProfile(DefaultProfileSections, state(), null).sections
        val after = layoutProfile(listOf(NewSection) + DefaultProfileSections, state(), null).sections
        assertEquals(listOf(NewSection) + before, after)
    }

    @Test fun theFeaturedAppIsNotListedTwice() =
        assertEquals(setOf(one.ref), layoutProfile(DefaultProfileSections, state(), null).state.highlightedAppRefs)

    @Test fun removingFeaturedPutsItsAppBackInTheList() =
        assertTrue(layoutProfile(DefaultProfileSections - ProfileFeaturedAppSection, state(), null).state.highlightedAppRefs.isEmpty())

    @Test fun theAppListLeavesNoGapWhenFeaturedShowsTheOnlyApp() {
        val only = state(apps = listOf(one), record = null)
        assertFalse(ProfilePortfolioSection in layoutProfile(DefaultProfileSections, only, null).sections)
        assertTrue(ProfilePortfolioSection in layoutProfile(DefaultProfileSections - ProfileFeaturedAppSection, only, null).sections)
    }

    @Test fun tabsShowOneSideAtATime() {
        val shown = layoutProfile(DefaultProfileSections, state(), ProfileSide.TESTER).sections
        assertTrue(ProfileTesterImpactSection in shown)
        assertFalse(ProfilePortfolioSection in shown)
    }

    @Test fun removingTheTabsShowsBothSides() {
        val shown = layoutProfile(DefaultProfileSections - ProfileSideTabsSection, state(), null).sections
        assertTrue(ProfileTesterImpactSection in shown && ProfilePortfolioSection in shown)
    }

    @Test fun removingEveryTesterSectionRemovesTheTab() {
        val sections = DefaultProfileSections - setOf(ProfileTesterImpactSection, ProfileTestedAppsSection)
        val layout = layoutProfile(sections, state(), ProfileSide.TESTER)
        assertEquals(ProfileSide.DEVELOPER, layout.state.side)
        assertFalse(ProfileSideTabsSection in layout.sections)
    }

    @Test fun removingTheHeroKeepsBackAndShare() {
        val before = layoutProfile(DefaultProfileSections, state(), null).sections
        val after = layoutProfile(DefaultProfileSections - ProfileHeroSection, state(), null).sections
        assertEquals("top_bar", after.first().key)
        assertEquals(before - ProfileHeroSection, after)
    }
}
