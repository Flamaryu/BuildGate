package dev.buildgate.app

import dev.buildgate.app.entities.testerprofile.model.TesterRecord
import dev.buildgate.app.pages.profile.model.ProfileSide.DEVELOPER
import dev.buildgate.app.pages.profile.model.ProfileSide.TESTER
import dev.buildgate.app.pages.profile.model.defaultProfileSide
import dev.buildgate.app.pages.profile.model.profileSides
import kotlin.test.Test
import kotlin.test.assertEquals

class ProfileSideTest {
    private val tester = TesterRecord(bugsConfirmed = 5, appsTested = 3)

    @Test fun bothSidesWhenBothHaveSomething() =
        assertEquals(listOf(DEVELOPER, TESTER), profileSides(appCount = 1, record = tester, isOwner = false))

    @Test fun anEmptySideIsLeftOut() {
        assertEquals(listOf(DEVELOPER), profileSides(2, TesterRecord(), isOwner = false))
        assertEquals(listOf(TESTER), profileSides(0, tester, isOwner = false))
    }

    @Test fun ownersCanAlwaysReachTheSideWhereAppsAreAdded() =
        assertEquals(listOf(DEVELOPER, TESTER), profileSides(0, tester, isOwner = true))

    @Test fun somethingIsAlwaysShown() = assertEquals(listOf(DEVELOPER), profileSides(0, null, isOwner = false))

    @Test fun opensOnTheMoreActiveSide() {
        assertEquals(TESTER, defaultProfileSide(appCount = 1, bugsReviewed = 2, record = tester))
        assertEquals(DEVELOPER, defaultProfileSide(appCount = 3, bugsReviewed = 14, record = tester))
        assertEquals(DEVELOPER, defaultProfileSide(appCount = 0, bugsReviewed = 0, record = null))
    }
}
