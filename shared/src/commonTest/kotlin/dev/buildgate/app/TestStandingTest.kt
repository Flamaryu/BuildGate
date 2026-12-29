package dev.buildgate.app

import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.enrollment.domain.TestStanding
import dev.buildgate.app.entities.enrollment.domain.appsByStanding
import dev.buildgate.app.entities.enrollment.domain.checkInsDue
import dev.buildgate.app.entities.enrollment.domain.standingIn
import dev.buildgate.app.entities.enrollment.model.Enrollment
import dev.buildgate.app.entities.enrollment.model.EnrollmentStatus
import kotlin.test.Test
import kotlin.test.assertEquals

class TestStandingTest {
    private val today = "2026-12-28"

    private fun app(id: String, live: Boolean = false) = AppListing(
        id = id, ownerId = "dev", packageName = "com.$id", title = id, playStoreOptInUrl = "", googleGroupUrl = "",
        targetDays = 14, graduatedAtIso = if (live) "2026-12-20" else null
    )

    private fun test(appId: String, status: EnrollmentStatus, days: Int = 4, last: String? = "2026-12-16") =
        Enrollment(id = appId, appId = appId, testerId = "me", status = status, verifiedDaysCount = days, lastVerifiedUtcDate = last)

    @Test fun droppedAndFinishedTestsAreNeverDue() {
        val apps = listOf("a", "b", "c", "d", "e").map { app(it) } + app("live", live = true)
        val tests = listOf(
            test("a", EnrollmentStatus.ACTIVE, last = today),
            test("b", EnrollmentStatus.DROPPED_UNINSTALLED),
            test("c", EnrollmentStatus.DROPPED_INACTIVE),
            test("d", EnrollmentStatus.COMPLETED),
            test("live", EnrollmentStatus.ACTIVE),
            test("removed", EnrollmentStatus.ACTIVE)
        )
        assertEquals(emptyList(), checkInsDue(tests, apps, today))
        val waiting = test("e", EnrollmentStatus.ACTIVE)
        assertEquals(listOf("e"), checkInsDue(tests + waiting, apps, today).map { it.id })
    }

    @Test fun aNewTestIsDueUntilItsFirstCheckIn() =
        assertEquals(1, checkInsDue(listOf(test("a", EnrollmentStatus.PENDING_INSTALL, 0, null)), listOf(app("a")), today).size)

    @Test fun uninstallingAfterTheLastDayStillCountsAsFinished() {
        assertEquals(TestStanding.FINISHED, test("a", EnrollmentStatus.DROPPED_UNINSTALLED, days = 14).standingIn(app("a")))
        assertEquals(TestStanding.LEFT, test("a", EnrollmentStatus.DROPPED_UNINSTALLED, days = 8).standingIn(app("a")))
    }

    @Test fun anyTestCountsAsFinishedOnceTheAppIsLive() {
        val live = app("a", live = true)
        listOf(EnrollmentStatus.ACTIVE, EnrollmentStatus.COMPLETED, EnrollmentStatus.DROPPED_UNINSTALLED, EnrollmentStatus.DROPPED_INACTIVE)
            .forEach { assertEquals(TestStanding.FINISHED, test("a", it, days = 1).standingIn(live)) }
    }

    @Test fun withoutACheckInThereIsNothingToFinish() =
        assertEquals(TestStanding.WENT_LIVE, test("a", EnrollmentStatus.COMPLETED, days = 0).standingIn(app("a", live = true)))

    @Test fun anAppFoundOnPlayEndsItsTest() {
        val found = app("a").copy(liveOnPlayAtIso = "2026-12-27")
        val active = test("a", EnrollmentStatus.ACTIVE)
        assertEquals(TestStanding.FINISHED, active.standingIn(found))
        assertEquals(emptyList(), checkInsDue(listOf(active), listOf(found), today))
        assertEquals(true, found.isLiveUnmarked)
        assertEquals(false, found.copy(graduatedAtIso = "2026-12-28").isLiveUnmarked)
    }

    @Test fun closingATestLeavesNothingDue() {
        val closed = app("a").copy(testingClosedAtIso = "2026-12-27")
        assertEquals(TestStanding.FINISHED, test("a", EnrollmentStatus.COMPLETED).standingIn(closed))
        assertEquals(TestStanding.LEFT, test("a", EnrollmentStatus.DROPPED_UNINSTALLED).standingIn(closed))
        assertEquals(TestStanding.CLOSED, test("a", EnrollmentStatus.COMPLETED, days = 0).standingIn(closed))
        assertEquals(emptyList(), checkInsDue(listOf(test("a", EnrollmentStatus.ACTIVE)), listOf(closed), today))
    }

    @Test fun ownAppsAreNotListedAsTests() {
        val listed = appsByStanding(
            listOf(test("a", EnrollmentStatus.ACTIVE), test("b", EnrollmentStatus.COMPLETED)),
            listOf(app("a"), app("b")), except = setOf("b")
        )
        assertEquals(listOf("a" to TestStanding.RUNNING), listed.map { it.app.id to it.standing })
    }
}
