package dev.buildgate.app.widgets.daystrip

import dev.buildgate.app.entities.applisting.domain.localDay
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.enrollment.domain.StreakAndKarmaCalculator
import dev.buildgate.app.entities.enrollment.domain.lastCountedDay
import dev.buildgate.app.entities.enrollment.model.Enrollment
import dev.buildgate.app.entities.enrollment.model.EnrollmentStatus
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil

enum class DayCell { DONE, TODAY, AHEAD }

/** What missing or making today's check-in means for the streak. */
enum class StreakStanding {
    /** Nothing at stake right now: not started, checked in today, or finished. */
    SAFE,
    /** Due today, with a grace day still in hand. */
    DUE,
    /** Due today with no grace day left: missing today restarts the streak. */
    LAST_CHANCE,
    /** Yesterday was missed: checking in today spends a grace day and keeps the streak. */
    USES_GRACE,
    /** Too many days missed: the next check-in is day 1. */
    RESTARTS
}

data class DayStripState(
    val cells: List<DayCell>,
    val daysDone: Int,
    val targetDays: Int,
    val standing: StreakStanding,
    val graceDaysLeft: Int,
    val isDoneToday: Boolean
) {
    val isComplete: Boolean get() = daysDone >= targetDays
}

private fun cellsFor(daysDone: Int, targetDays: Int, isDueToday: Boolean): List<DayCell> =
    List(targetDays) { index ->
        when {
            index < daysDone -> DayCell.DONE
            index == daysDone && isDueToday -> DayCell.TODAY
            else -> DayCell.AHEAD
        }
    }

/**
 * Mirrors the streak rules in `apply_session_verification` so the strip never promises
 * something the next check-in won't do. Dates are UTC, `yyyy-MM-dd`.
 *
 * [clockStartedDay] is the day the test's 14 days began, or null while it waits for testers. Days missed
 * before it cost nothing.
 */
fun dayStripState(
    currentStreak: Int,
    lastVerifiedUtcDate: String?,
    todayUtcDate: String,
    clockStartedDay: String?,
    targetDays: Int = 14,
    missedDaysUsed: Int = 0,
    extraGraceDays: Int = 0,
    isFinished: Boolean = false
): DayStripState {
    val target = targetDays.coerceIn(14, 30)
    val streak = currentStreak.coerceIn(0, target)
    val graceLeft = (StreakAndKarmaCalculator.MAX_GRACE_DAYS + extraGraceDays - missedDaysUsed).coerceAtLeast(0)
    val today = LocalDate.parse(todayUtcDate)
    val clockStarted = clockStartedDay?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val isClockCounting = clockStarted != null && clockStarted < today
    val daysSinceLast = lastVerifiedUtcDate
        ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        ?.let { lastCountedDay(it, clockStarted, today).daysUntil(today) }

    if (isFinished || streak >= target) {
        return DayStripState(
            cells = cellsFor(target, target, isDueToday = false),
            daysDone = target,
            targetDays = target,
            standing = StreakStanding.SAFE,
            graceDaysLeft = graceLeft,
            isDoneToday = daysSinceLast != null && daysSinceLast <= 0
        )
    }

    val isDoneToday = daysSinceLast != null && daysSinceLast <= 0
    val standing = when {
        daysSinceLast == null || isDoneToday || !isClockCounting -> StreakStanding.SAFE
        daysSinceLast == 1 -> if (graceLeft > 0) StreakStanding.DUE else StreakStanding.LAST_CHANCE
        daysSinceLast == 2 && graceLeft > 0 -> StreakStanding.USES_GRACE
        else -> StreakStanding.RESTARTS
    }
    val daysDone = if (standing == StreakStanding.RESTARTS || daysSinceLast == null) 0 else streak

    return DayStripState(
        cells = cellsFor(daysDone, target, isDueToday = !isDoneToday),
        daysDone = daysDone,
        targetDays = target,
        standing = standing,
        graceDaysLeft = graceLeft,
        isDoneToday = isDoneToday
    )
}

fun Enrollment.dayStripState(todayUtcDate: String, app: AppListing): DayStripState = dayStripState(
    currentStreak = currentStreak,
    lastVerifiedUtcDate = lastVerifiedUtcDate,
    todayUtcDate = todayUtcDate,
    clockStartedDay = localDay(app.cohortStartedAtIso, TimeZone.UTC),
    targetDays = app.targetDays,
    missedDaysUsed = missedDaysUsed,
    extraGraceDays = extraGraceDays,
    isFinished = status == EnrollmentStatus.COMPLETED
)

/** Progress with no personal due date, such as a whole group's or another developer's test. */
fun dayStripProgress(daysDone: Int, targetDays: Int): DayStripState {
    val target = targetDays.coerceIn(14, 30)
    val done = daysDone.coerceIn(0, target)
    return DayStripState(
        cells = cellsFor(done, target, isDueToday = false),
        daysDone = done,
        targetDays = target,
        standing = StreakStanding.SAFE,
        graceDaysLeft = 0,
        isDoneToday = false
    )
}
