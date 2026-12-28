package dev.buildgate.app.widgets.gate

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.platform.prefersReducedMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val W = 260f
private const val H = 212f
private const val CX = W / 2
private const val CY = 114f
private const val OUTER = 104f
private const val INNER = 62f
private const val LEGS = 2

private class StoneShape(val path: Path, val side: Int)

/**
 * The logo's arch, built one stone per day: the threshold first, then up both sides, keystone last.
 * A newly laid stone drops into place once. Loose stones are pushed out as well as recolored.
 */
@Composable
fun BuildGateArch(stones: List<Stone>, description: String, modifier: Modifier = Modifier, width: Dp = 236.dp) {
    val colors = LocalBgColors.current
    val ink = MaterialTheme.colorScheme.onSurface
    val empty = MaterialTheme.colorScheme.outline
    val shapes = remember(stones.size) { stoneShapes(stones.size) }
    val laid = stones.count { it == Stone.LAID || it == Stone.LOOSE }
    var shownLaid by remember { mutableIntStateOf(laid) }
    val drop = remember { Animatable(0f) }
    LaunchedEffect(laid) {
        if (laid > shownLaid && !prefersReducedMotion()) {
            drop.snapTo(1f)
            shownLaid = laid
            drop.animateTo(0f, tween(420, easing = FastOutLinearInEasing))
        }
        shownLaid = laid
    }

    Canvas(modifier.width(width).aspectRatio(W / H).semantics { contentDescription = description }) {
        val k = size.width / W
        withTransform({ scale(k, k, androidx.compose.ui.geometry.Offset.Zero) }) {
            stones.forEachIndexed { i, stone ->
                val shape = shapes[i]
                val bounds = shape.path.getBounds()
                withTransform({
                    if (stone == Stone.LOOSE) {
                        translate(left = shape.side * 12f)
                        rotate(shape.side * 9f, bounds.center)
                    } else if (i == laid - 1 && drop.value > 0f) {
                        translate(top = -70f * drop.value)
                        rotate(-14f * drop.value, bounds.center)
                    }
                }) {
                    when (stone) {
                        Stone.LAID -> stone(shape.path, colors.done, ink, 1.5f)
                        Stone.LOOSE -> stone(shape.path, colors.problem, ink, 2.5f)
                        Stone.TODAY -> stone(shape.path, colors.today, ink, 2.5f)
                        Stone.EMPTY -> drawPath(shape.path, empty, style = Stroke(1.5f))
                    }
                }
            }
        }
    }
}

private fun DrawScope.stone(path: Path, fill: androidx.compose.ui.graphics.Color, edge: androidx.compose.ui.graphics.Color, line: Float) {
    drawPath(path, fill)
    drawPath(path, edge, style = Stroke(line))
}

private fun stoneShapes(count: Int): List<StoneShape> {
    val thickness = OUTER - INNER
    fun box(x: Float, y: Float, w: Float, h: Float, side: Int) =
        StoneShape(Path().apply { addRect(Rect(x, y, x + w, y + h)) }, side)

    val result = mutableListOf(box(CX - OUTER - 10f, CY + 74f, 2 * OUTER + 20f, 18f, 0))
    repeat(LEGS) { i ->
        val y = CY + 71f - (i + 1) * 35f
        result += box(CX - OUTER, y, thickness, 32f, -1)
        result += box(CX + INNER, y, thickness, 32f, 1)
    }

    val arc = count - 1 - LEGS * 2
    val gap = 0.028f
    fun wedge(i: Int): StoneShape {
        val from = PI.toFloat() * (1 - i / arc.toFloat()) - gap
        val to = PI.toFloat() * (1 - (i + 1) / arc.toFloat()) + gap
        fun deg(a: Float) = -a * 180f / PI.toFloat()
        val path = Path().apply {
            moveTo(CX + OUTER * cos(from), CY - OUTER * sin(from))
            arcTo(Rect(CX - OUTER, CY - OUTER, CX + OUTER, CY + OUTER), deg(from), deg(to) - deg(from), false)
            lineTo(CX + INNER * cos(to), CY - INNER * sin(to))
            arcTo(Rect(CX - INNER, CY - INNER, CX + INNER, CY + INNER), deg(to), deg(from) - deg(to), false)
            close()
        }
        return StoneShape(path, if (i < arc / 2f) -1 else 1)
    }
    // From the ground up, left then right, so the middle stone closes the arch.
    result += (0 until arc).sortedWith(compareBy({ min(it, arc - 1 - it) }, { it })).map(::wedge)
    return result
}
