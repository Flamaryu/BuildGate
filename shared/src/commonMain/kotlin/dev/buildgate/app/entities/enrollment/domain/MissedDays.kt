@file:OptIn(kotlin.time.ExperimentalTime::class)

package dev.buildgate.app.entities.enrollment.domain

import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.enrollment.model.Enrollment
import dev.buildgate.app.entities.enrollment.model.EnrollmentStatus
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * The day to count missed days from: the last check-in, or the day the 14-day clock started if that is later.
 * With no clock it is always yesterday, so nothing is missed. Mirrors private.last_counted_day().
 */
fun lastCountedDay(lastCheckIn: LocalDate, clockStarted: LocalDate?, today: LocalDate): LocalDate =
    if (lastCheckIn >= today) lastCheckIn
    else minOf(today.minus(DatePeriod(days = 1)), maxOf(lastCheckIn, clockStarted ?: today))

/** Whether leaving or uninstalling costs nothing. Mirrors private.is_leaving_free(). */
fun isLeavingFree(app: AppListing, enrollment: Enrollment, now: Instant = Clock.System.now()): Boolean {
    val joined = instantOrNull(enrollment.enrolledAtIso)
    val clockEnds = instantOrNull(app.cohortEndsAtIso)
    return app.isTestOver ||
        (clockEnds != null && now >= clockEnds) ||
        (clockEnds == null && enrollment.status == EnrollmentStatus.COMPLETED) ||
        enrollment.verifiedDaysCount == 0 ||
        (joined != null && joined > now - 24.hours) ||
        hasWaitedTooLong(app, enrollment, now)
}

/** The clock has not started a week after this tester joined. */
fun hasWaitedTooLong(app: AppListing, enrollment: Enrollment, now: Instant = Clock.System.now()): Boolean =
    !app.isCohortClockRunning && instantOrNull(enrollment.enrolledAtIso)?.let { it < now - 7.days } == true

private fun instantOrNull(iso: String?): Instant? = iso?.let { runCatching { Instant.parse(it) }.getOrNull() }
