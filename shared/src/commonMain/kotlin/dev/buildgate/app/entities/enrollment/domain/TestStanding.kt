package dev.buildgate.app.entities.enrollment.domain

import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.enrollment.model.Enrollment
import dev.buildgate.app.entities.enrollment.model.EnrollmentStatus

/**
 * Where a tester stands with an app. Only [RUNNING] tests can ask for a check-in.
 * [WENT_LIVE] and [CLOSED] are for tests that ended before the tester's first check-in.
 */
enum class TestStanding { RUNNING, FINISHED, LEFT, WENT_LIVE, CLOSED }

data class TestedListing(val app: AppListing, val standing: TestStanding)

/**
 * Whether the test counts as done. An app going live ends its test, so any tester who checked in
 * at least once finished it, however many days that was. Karma is still prorated by the server.
 * Keep in step with `is_finished` in the database function `get_public_tester_record`.
 */
fun Enrollment.isFinishedIn(app: AppListing): Boolean =
    verifiedDaysCount >= 1 &&
        (app.isLive || status == EnrollmentStatus.COMPLETED || verifiedDaysCount >= app.targetDays)

fun Enrollment.standingIn(app: AppListing): TestStanding = when {
    // Reaching the day count is not the end while someone is still checking in.
    !app.isTestOver && (status == EnrollmentStatus.ACTIVE || status == EnrollmentStatus.PENDING_INSTALL) -> TestStanding.RUNNING
    isFinishedIn(app) -> TestStanding.FINISHED
    app.isLive -> TestStanding.WENT_LIVE
    app.isTestOver && verifiedDaysCount == 0 -> TestStanding.CLOSED
    else -> TestStanding.LEFT
}

/** Every listed app someone has tested, in the order they joined, leaving out [except]. */
fun appsByStanding(
    enrollments: List<Enrollment>,
    listings: List<AppListing>,
    except: Set<String> = emptySet()
): List<TestedListing> {
    val byId = listings.associateBy { it.id }
    return enrollments
        .sortedWith(compareBy({ it.enrolledAtIso }, { it.id }))
        .mapNotNull { enr -> byId[enr.appId]?.let { TestedListing(it, enr.standingIn(it)) } }
        .filter { it.app.id !in except }
        .distinctBy { it.app.id }
}

/** The apps in the Queue. */
fun runningTests(enrollments: List<Enrollment>, listings: List<AppListing>): List<AppListing> =
    appsByStanding(enrollments, listings).filter { it.standing == TestStanding.RUNNING }.map { it.app }

/** Apps still waiting for today's check-in. Every "due today" number comes from here. */
fun checkInsDue(enrollments: List<Enrollment>, listings: List<AppListing>, todayUtc: String): List<AppListing> {
    val doneToday = enrollments.filter { it.lastVerifiedUtcDate == todayUtc }.map { it.appId }.toSet()
    return runningTests(enrollments, listings).filter { it.id !in doneToday }
}
