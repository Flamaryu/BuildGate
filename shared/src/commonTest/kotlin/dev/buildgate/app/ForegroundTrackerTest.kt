package dev.buildgate.app

import dev.buildgate.app.shared.platform.ForegroundTracker
import kotlin.test.Test
import kotlin.test.assertEquals

class ForegroundTrackerTest {
    private val tracker = ForegroundTracker().apply { onResumed("game", "Main") }

    @Test
    fun aHalfSwipeTowardsHomeReturnsToTheApp() {
        tracker.onResumed("launcher", "Home")
        assertEquals("launcher", tracker.foregroundPackage)
        tracker.onPaused("launcher", "Home")
        assertEquals("game", tracker.foregroundPackage)
    }

    @Test
    fun reallyLeavingTheAppCounts() {
        tracker.onResumed("launcher", "Home")
        tracker.onPaused("game", "Main")
        assertEquals("launcher", tracker.foregroundPackage)
        tracker.onPaused("launcher", "Home")
        tracker.onResumed("game", "Main")
        assertEquals("game", tracker.foregroundPackage)
    }

    @Test
    fun movingBetweenScreensStaysInTheApp() {
        tracker.onPaused("game", "Main")
        tracker.onResumed("game", "Ad")
        tracker.onPaused("game", "Ad")
        tracker.onResumed("game", "Main")
        assertEquals("game", tracker.foregroundPackage)
    }
}
