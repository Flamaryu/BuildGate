package dev.buildgate.app

import dev.buildgate.app.features.refresh.AppDataRefresher
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AppDataRefresherTest {

    @Test
    fun everySourceLoadsAtTheSameTime() = runTest {
        var loaded = 0
        AppDataRefresher(List(3) { suspend { delay(2_000); loaded++; Unit } }).refresh()
        assertEquals(3, loaded)
        assertEquals(2_000, currentTime)
    }

    @Test
    fun aSourceThatFailsDoesNotStopTheOthers() = runTest {
        var loaded = false
        AppDataRefresher(listOf(suspend { error("offline") }, suspend { delay(100); loaded = true })).refresh()
        assertEquals(true, loaded)
    }

    /** The spinner sticks on screen if it is switched on and off within one frame. */
    @Test
    fun anInstantRefreshStillShowsTheSpinnerBriefly() = runTest {
        AppDataRefresher(listOf(suspend { })).refresh()
        assertEquals(AppDataRefresher.MIN_VISIBLE_MS, currentTime)
    }

    @Test
    fun aSourceThatNeverAnswersIsGivenUpOn() = runTest {
        AppDataRefresher(listOf(suspend { awaitCancellation() })).refresh()
        assertEquals(AppDataRefresher.TIMEOUT_MS, currentTime)
    }

    @Test
    fun aPagesOwnDataLoadsWithTheRest() = runTest {
        val order = CompletableDeferred<Unit>()
        AppDataRefresher(listOf(suspend { order.await() })).refresh { order.complete(Unit) }
        assertEquals(AppDataRefresher.MIN_VISIBLE_MS, currentTime)
    }
}
