package dev.buildgate.app

import dev.buildgate.app.widgets.gate.Stone
import dev.buildgate.app.widgets.gate.gateStones
import kotlin.test.Test
import kotlin.test.assertEquals

class GateStonesTest {
    private fun List<Stone>.count(s: Stone) = count { it == s }

    @Test fun oneStonePerDay() {
        val s = gateStones(9, 14)
        assertEquals(14, s.size)
        assertEquals(9, s.count(Stone.LAID))
        assertEquals(5, s.count(Stone.EMPTY))
    }

    @Test fun todayIsTheNextStone() = assertEquals(Stone.TODAY, gateStones(4, 14, isDueToday = true)[4])

    @Test fun everyLooseBugMovesOneStone() {
        for (days in 2..30) for (bugs in 0 until days) {
            assertEquals(bugs, gateStones(days, 30, bugs).count(Stone.LOOSE), "days=$days bugs=$bugs")
        }
    }

    @Test fun thresholdNeverComesLoose() {
        assertEquals(Stone.LAID, gateStones(3, 14, looseCount = 50).first())
        assertEquals(0, gateStones(1, 14, looseCount = 3).count(Stone.LOOSE))
        assertEquals(0, gateStones(0, 14, looseCount = 3).count(Stone.LOOSE))
    }

    @Test fun finishedGateHasNoGaps() = assertEquals(14, gateStones(20, 14, isDueToday = true).count(Stone.LAID))
}
