package dev.buildgate.app.widgets.gate

enum class Stone { LAID, LOOSE, TODAY, EMPTY }

/**
 * One stone per test day. Bugs that are confirmed but not fixed knock laid stones loose, spread evenly
 * so they stay easy to see. The first stone is the threshold and never comes loose.
 */
fun gateStones(daysDone: Int, targetDays: Int, looseCount: Int = 0, isDueToday: Boolean = false): List<Stone> {
    val target = targetDays.coerceIn(14, 30)
    val laid = daysDone.coerceIn(0, target)
    val movable = (laid - 1).coerceAtLeast(0)
    val loose = looseCount.coerceIn(0, movable)
    val looseAt = (1..loose).map { (it * (movable + 1)) / (loose + 1) }.map { it.coerceIn(1, movable) }.toSet()
    return List(target) { i ->
        when {
            i in looseAt -> Stone.LOOSE
            i < laid -> Stone.LAID
            i == laid && isDueToday -> Stone.TODAY
            else -> Stone.EMPTY
        }
    }
}
