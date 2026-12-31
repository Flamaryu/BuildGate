package dev.buildgate.app

import dev.buildgate.app.entities.applisting.domain.localDay
import dev.buildgate.app.entities.applisting.domain.safeUninstallDay
import dev.buildgate.app.entities.testerprofile.model.TesterRecord
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** "Keep it installed until <day>" has to be right for someone who uninstalls first thing that morning. */
class TestDatesTest {
    private val end = "2026-12-17T19:19:41.615402+00:00"

    @Test fun safeDayIsTheFirstFullDayAfterTheEndWhereTheyLive() {
        assertEquals("2026-12-18", safeUninstallDay(end, TimeZone.of("UTC")))
        assertEquals("2026-12-18", safeUninstallDay(end, TimeZone.of("America/New_York")))
        assertEquals("2026-12-19", safeUninstallDay(end, TimeZone.of("Asia/Tokyo")))
        assertEquals("2026-12-17", safeUninstallDay("2026-12-17T03:00:00+00:00", TimeZone.of("America/New_York")))
    }

    @Test fun startDayIsLocalToo() {
        assertEquals("2026-12-02", localDay("2026-12-03T02:00:00Z", TimeZone.of("America/New_York")))
        assertEquals("2026-12-03", localDay("2026-12-03T02:00:00Z", TimeZone.of("Asia/Tokyo")))
    }

    @Test fun missingOrBrokenDatesShowNothing() {
        listOf(null, "", "soon").forEach { assertNull(safeUninstallDay(it, TimeZone.of("UTC"))) }
    }

    @Test fun someoneWithOnlyAcceptedSuggestionsStillHasARecord() =
        assertFalse(TesterRecord(suggestionsAccepted = 1).isEmpty)
}
