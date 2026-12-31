@file:OptIn(kotlin.time.ExperimentalTime::class)

package dev.buildgate.app.entities.applisting.domain

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** The calendar day of a moment, where the person is. */
fun localDay(iso: String?, zone: TimeZone = TimeZone.currentSystemDefault()): String? = localDate(iso, zone)?.toString()

/**
 * The first day an app can be uninstalled at any hour, where the person is.
 *
 * A test ends at a time of day, so on the day it ends it may still be running. Google Play asks for 14
 * continuous days and does not name a time zone, so the date shown is never early.
 * Keep in step with private.safe_uninstall_day() and formatSafeDay() in the website's sharedApp.ts.
 */
fun safeUninstallDay(endsAtIso: String?, zone: TimeZone = TimeZone.currentSystemDefault()): String? =
    localDate(endsAtIso, zone)?.plus(DatePeriod(days = 1))?.toString()

private fun localDate(iso: String?, zone: TimeZone): LocalDate? =
    iso?.let { runCatching { Instant.parse(it).toLocalDateTime(zone).date }.getOrNull() }
