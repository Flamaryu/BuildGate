@file:OptIn(kotlin.time.ExperimentalTime::class)

package dev.buildgate.app

import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.enrollment.domain.hasWaitedTooLong
import dev.buildgate.app.entities.enrollment.domain.isLeavingFree
import dev.buildgate.app.entities.enrollment.domain.lastCountedDay
import dev.buildgate.app.entities.enrollment.model.Enrollment
import dev.buildgate.app.entities.enrollment.model.EnrollmentStatus
import dev.buildgate.app.widgets.daystrip.StreakStanding
import dev.buildgate.app.widgets.daystrip.dayStripState
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class MissedDaysTest {
    private val now = Instant.parse("2026-12-28T12:00:00Z")
    private val today = LocalDate.parse("2026-12-28")
    private fun d(day: Int) = LocalDate(2026, 12, day)

    @Test
    fun daysBeforeTheClockAreNotMissed() {
        assertEquals(d(27), lastCountedDay(d(10), null, today))
        assertEquals(d(27), lastCountedDay(d(10), d(28), today))
        assertEquals(d(26), lastCountedDay(d(10), d(26), today))
        assertEquals(d(25), lastCountedDay(d(25), d(20), today))
        assertEquals(today, lastCountedDay(today, null, today))
    }

    @Test
    fun aCheckInStillCountsForTodayAfterFlyingWest() {
        assertTrue(tester("2026-12-01T00:00:00Z").copy(lastCheckInDay = "2026-12-29").isCheckedIn("2026-12-28"))
        assertTrue(tester("2026-12-01T00:00:00Z").copy(lastCheckInDay = "2026-12-28").isCheckedIn("2026-12-28"))
        assertFalse(tester("2026-12-01T00:00:00Z").copy(lastCheckInDay = "2026-12-27").isCheckedIn("2026-12-28"))
        assertFalse(tester("2026-12-01T00:00:00Z").isCheckedIn("2026-12-28"))
    }

    @Test
    fun aGapBeforeTheClockKeepsTheStreakAndWarnsAboutNothing() {
        val waiting = dayStripState(5, "2026-12-10", "2026-12-28", clockStartedDay = null, missedDaysUsed = 1)
        assertEquals(StreakStanding.SAFE, waiting.standing)
        assertEquals(5, waiting.daysDone)
        assertFalse(waiting.isDoneToday)

        val firstDay = dayStripState(5, "2026-12-10", "2026-12-28", clockStartedDay = "2026-12-28", missedDaysUsed = 1)
        assertEquals(StreakStanding.SAFE, firstDay.standing)

        val missedOne = dayStripState(5, "2026-12-10", "2026-12-28", clockStartedDay = "2026-12-26")
        assertEquals(StreakStanding.USES_GRACE, missedOne.standing)
        val missedTwo = dayStripState(5, "2026-12-10", "2026-12-28", clockStartedDay = "2026-12-25")
        assertEquals(StreakStanding.RESTARTS, missedTwo.standing)
    }

    private fun app(started: String? = null, ends: String? = null, closed: String? = null) = AppListing(
        id = "1", ownerId = "o", packageName = "com.a.b", title = "A", playStoreOptInUrl = "", googleGroupUrl = "",
        cohortStartedAtIso = started, cohortEndsAtIso = ends, testingClosedAtIso = closed
    )

    private fun tester(joined: String, days: Int = 3, status: EnrollmentStatus = EnrollmentStatus.ACTIVE) = Enrollment(
        id = "1", appId = "1", testerId = "t", enrolledAtIso = joined, verifiedDaysCount = days, status = status
    )

    @Test
    fun leavingIsFreeAfterAWeekWithoutTheClock() {
        val week = tester("2026-12-20T00:00:00Z")
        assertTrue(hasWaitedTooLong(app(), week, now))
        assertTrue(isLeavingFree(app(), week, now))
        assertFalse(isLeavingFree(app(), tester("2026-12-23T00:00:00Z"), now))
        assertFalse(isLeavingFree(app("2026-12-24T00:00:00Z", "2027-01-07T00:00:00Z"), week, now))
    }

    @Test
    fun leavingIsFreeOnTheFirstDayAndOnceTheTestIsOver() {
        val old = tester("2026-12-01T00:00:00Z")
        assertTrue(isLeavingFree(app(), tester("2026-12-28T01:00:00Z"), now))
        assertTrue(isLeavingFree(app("2026-12-24T00:00:00Z", "2027-01-07T00:00:00Z"), old.copy(verifiedDaysCount = 0), now))
        assertTrue(isLeavingFree(app("2026-12-10T00:00:00Z", "2026-12-24T00:00:00Z"), old, now))
        assertTrue(isLeavingFree(app("2026-12-24T00:00:00Z", "2027-01-07T00:00:00Z", closed = "2026-12-27T00:00:00Z"), old, now))
    }
}
