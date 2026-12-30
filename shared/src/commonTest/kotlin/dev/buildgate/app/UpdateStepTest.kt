package dev.buildgate.app

import dev.buildgate.app.features.appupdate.UpdateStep
import dev.buildgate.app.features.appupdate.updateStep
import kotlin.test.Test
import kotlin.test.assertEquals

class UpdateStepTest {
    private val day = 24 * 60 * 60 * 1000L
    private val now = 100 * day

    private fun step(
        canInterrupt: Boolean = true, downloaded: Boolean = false, offered: Int? = 13,
        askedVersion: Int = 0, askedAt: Long = 0
    ) = updateStep(canInterrupt, downloaded, offered, askedVersion, askedAt, now)

    @Test fun asksAboutANewVersion() = assertEquals(UpdateStep.ASK, step())

    @Test fun staysQuietWhenUpToDate() = assertEquals(UpdateStep.NONE, step(offered = null))

    @Test fun waitsThreeDaysBeforeAskingAboutTheSameVersionAgain() {
        assertEquals(UpdateStep.NONE, step(askedVersion = 13, askedAt = now - 3 * day + 1))
        assertEquals(UpdateStep.ASK, step(askedVersion = 13, askedAt = now - 3 * day))
    }

    @Test fun anEvenNewerVersionIsAskedAboutRightAway() =
        assertEquals(UpdateStep.ASK, step(offered = 14, askedVersion = 13, askedAt = now))

    @Test fun aClockSetBackDoesNotSilenceItForGood() =
        assertEquals(UpdateStep.ASK, step(askedVersion = 13, askedAt = now + 30 * day))

    @Test fun aDownloadedUpdateIsInstalled() =
        assertEquals(UpdateStep.INSTALL, step(downloaded = true, askedVersion = 13, askedAt = now))

    @Test fun nothingInterruptsACheckIn() {
        assertEquals(UpdateStep.NONE, step(canInterrupt = false))
        assertEquals(UpdateStep.NONE, step(canInterrupt = false, downloaded = true))
    }
}
