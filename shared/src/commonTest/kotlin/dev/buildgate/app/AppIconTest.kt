package dev.buildgate.app

import dev.buildgate.app.shared.appicon.AppIcon
import dev.buildgate.app.shared.appicon.canSwitchLauncherIcon
import dev.buildgate.app.shared.appicon.toSvg
import dev.buildgate.app.shared.session.QaSessionPhase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AppIconTest {
    @Test
    fun unknownIconNameFallsBackToGate() {
        assertEquals(AppIcon.GATE, AppIcon.fromName("OLD"))
        assertEquals(AppIcon.GATE, AppIcon.fromName(null))
        assertEquals(AppIcon.MINT, AppIcon.fromName("MINT"))
    }

    @Test
    fun theHomeScreenIconNeverChangesDuringATest() {
        assertEquals(
            listOf(QaSessionPhase.IDLE, QaSessionPhase.VERIFIED),
            QaSessionPhase.entries.filter(::canSwitchLauncherIcon)
        )
    }

    @Test
    fun theBrowserIconUsesTheChosenColors() {
        val svg = AppIcon.PAPER.toSvg()
        assertTrue("fill=\"#ffffff\"" in svg && "stroke=\"#17142b\"" in svg && "fill=\"#ff8068\"" in svg, svg)
    }
}
