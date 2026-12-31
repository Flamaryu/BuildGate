package dev.buildgate.app

import dev.buildgate.app.widgets.daystrip.DayCell
import dev.buildgate.app.widgets.daystrip.StreakStanding
import dev.buildgate.app.widgets.daystrip.dayStripProgress
import dev.buildgate.app.widgets.daystrip.dayStripState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DayStripStateTest {
    private val started = "2026-12-01"
    private val today = "2026-12-28"

    private fun counts(cells: List<DayCell>) =
        Triple(cells.count { it == DayCell.DONE }, cells.count { it == DayCell.TODAY }, cells.count { it == DayCell.AHEAD })

    @Test
    fun notStarted_marksDayOneAsToday() {
        val s = dayStripState(0, null, today, clockStartedDay = started)
        assertEquals(Triple(0, 1, 13), counts(s.cells))
        assertEquals(DayCell.TODAY, s.cells.first())
        assertEquals(StreakStanding.SAFE, s.standing)
        assertEquals(1, s.graceDaysLeft)
    }

    @Test
    fun checkedInToday_hasNothingDue() {
        val s = dayStripState(9, today, today, clockStartedDay = started)
        assertEquals(Triple(9, 0, 5), counts(s.cells))
        assertTrue(s.isDoneToday)
        assertEquals(StreakStanding.SAFE, s.standing)
    }

    @Test
    fun checkedInYesterday_isDueOnTheNextDay() {
        val s = dayStripState(9, "2026-12-27", today, clockStartedDay = started)
        assertEquals(DayCell.TODAY, s.cells[9])
        assertEquals(StreakStanding.DUE, s.standing)
        assertFalse(s.isDoneToday)
    }

    @Test
    fun dueWithGraceSpent_isLastChance() {
        val s = dayStripState(9, "2026-12-27", today, clockStartedDay = started, missedDaysUsed = 1)
        assertEquals(StreakStanding.LAST_CHANCE, s.standing)
        assertEquals(0, s.graceDaysLeft)
    }

    @Test
    fun missedYesterday_spendsGraceAndKeepsStreak() {
        val s = dayStripState(9, "2026-12-26", today, clockStartedDay = started)
        assertEquals(StreakStanding.USES_GRACE, s.standing)
        assertEquals(9, s.daysDone)
    }

    @Test
    fun missedYesterday_withGraceSpent_restarts() {
        val s = dayStripState(9, "2026-12-26", today, clockStartedDay = started, missedDaysUsed = 1)
        assertEquals(StreakStanding.RESTARTS, s.standing)
        assertEquals(0, s.daysDone)
        assertEquals(DayCell.TODAY, s.cells.first())
    }

    @Test
    fun purchasedGraceShield_extendsGrace() {
        val s = dayStripState(9, "2026-12-26", today, clockStartedDay = started, missedDaysUsed = 1, extraGraceDays = 1)
        assertEquals(StreakStanding.USES_GRACE, s.standing)
    }

    @Test
    fun longLapse_restartsEvenWithGrace() {
        assertEquals(StreakStanding.RESTARTS, dayStripState(9, "2026-12-20", today, clockStartedDay = started, extraGraceDays = 3).standing)
    }

    @Test
    fun complete_fillsEveryCellWithNothingDue() {
        val s = dayStripState(14, "2026-12-01", today, clockStartedDay = started)
        assertTrue(s.isComplete)
        assertEquals(Triple(14, 0, 0), counts(s.cells))
        assertEquals(StreakStanding.SAFE, s.standing)
    }

    @Test
    fun finishedStatus_winsOverStreakCount() {
        assertTrue(dayStripState(0, null, today, clockStartedDay = started, isFinished = true).isComplete)
    }

    @Test
    fun thirtyDayTarget_hasThirtyCells_andTargetsAreClamped() {
        assertEquals(30, dayStripState(20, today, today, clockStartedDay = started, targetDays = 30).cells.size)
        assertEquals(14, dayStripState(1, today, today, clockStartedDay = started, targetDays = 3).cells.size)
    }

    @Test
    fun badDate_isTreatedAsNotStarted() {
        assertEquals(StreakStanding.SAFE, dayStripState(3, "nope", today, clockStartedDay = started).standing)
    }

    @Test
    fun progress_hasNoDueCell() {
        assertEquals(Triple(6, 0, 8), counts(dayStripProgress(6, 14).cells))
    }
}
