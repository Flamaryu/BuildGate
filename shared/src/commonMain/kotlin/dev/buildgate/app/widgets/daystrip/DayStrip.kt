package dev.buildgate.app.widgets.daystrip

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import dev.buildgate.app.resources.Res
import dev.buildgate.app.resources.checkin_streak_day
import dev.buildgate.app.shared.designsystem.BgCard
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.BgRadius
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.platform.prefersReducedMotion
import org.jetbrains.compose.resources.stringResource

private const val FILL_MS = 260
private const val GATE_MS = 420

/**
 * The closed test, day by day. The last cell is the gate from the logo; it opens when every day is done.
 * Read by screen readers as a single "Day 9 / 14".
 */
@Composable
fun DayStrip(
    state: DayStripState,
    modifier: Modifier = Modifier
) {
    val label = stringResource(Res.string.checkin_streak_day, state.daysDone, state.targetDays)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = label },
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        state.cells.withIndex().chunked(7).forEach { week ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                week.forEach { (index, cell) ->
                    val cellModifier = Modifier.weight(1f).height(40.dp)
                    if (index == state.cells.lastIndex) {
                        GateCell(cell, state.isComplete, cellModifier)
                    } else {
                        NumberedCell(index + 1, cell, cellModifier)
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** One-line version for list rows. */
@Composable
fun DayStripCompact(
    state: DayStripState,
    modifier: Modifier = Modifier
) {
    val colors = LocalBgColors.current
    val label = stringResource(Res.string.checkin_streak_day, state.daysDone, state.targetDays)
    val gap = if (state.targetDays > 14) 2.dp else 3.dp
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        state.cells.dropLast(1).forEach { cell ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    // Today is taller as well as marigold, so it does not depend on color.
                    .height(if (cell == DayCell.TODAY) 14.dp else 8.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        when (cell) {
                            DayCell.DONE -> colors.done
                            DayCell.TODAY -> colors.today
                            DayCell.AHEAD -> colors.line
                        }
                    )
            )
        }
        GateCell(state.cells.last(), state.isComplete, Modifier.size(20.dp))
    }
}

@Composable
private fun NumberedCell(day: Int, cell: DayCell, modifier: Modifier) {
    val colors = LocalBgColors.current
    val fill by animateColorAsState(
        targetValue = when (cell) {
            DayCell.DONE -> colors.done
            DayCell.TODAY -> colors.today
            DayCell.AHEAD -> MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = motion(FILL_MS)
    )
    Box(
        modifier = modifier
            .clip(BgRadius.smallShape)
            .background(fill)
            .then(
                if (cell == DayCell.TODAY) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, BgRadius.smallShape)
                else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        if (cell == DayCell.DONE) {
            Icon(BgIcons.Check, contentDescription = null, tint = colors.onDone, modifier = Modifier.size(18.dp))
        } else {
            Text(
                text = day.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = if (cell == DayCell.TODAY) colors.onToday else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GateCell(cell: DayCell, isOpen: Boolean, modifier: Modifier) {
    val colors = LocalBgColors.current
    val openness by animateFloatAsState(if (isOpen) 1f else 0f, motion(GATE_MS))
    val fill by animateColorAsState(
        targetValue = when (cell) {
            DayCell.DONE -> colors.done
            DayCell.TODAY -> colors.today
            DayCell.AHEAD -> MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = motion(FILL_MS)
    )
    val ink = when (cell) {
        DayCell.DONE -> colors.onDone
        DayCell.TODAY -> colors.onToday
        DayCell.AHEAD -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(modifier.clip(BgRadius.smallShape).background(fill), contentAlignment = Alignment.Center) {
        GateGlyph(openness = openness, ink = ink, threshold = colors.today, modifier = Modifier.matchParentSize())
    }
}

/** The logo's arch. The door lifts as [openness] goes from 0 to 1, leaving the marigold threshold. */
@Composable
private fun GateGlyph(openness: Float, ink: Color, threshold: Color, modifier: Modifier = Modifier) {
    val arch = remember { Path() }
    Canvas(modifier) {
        val unit = size.minDimension
        val width = unit * 0.5f
        val top = (size.height - unit * 0.64f) / 2f
        val base = top + unit * 0.64f
        val left = (size.width - width) / 2f
        arch.reset()
        arch.moveTo(left, base)
        arch.lineTo(left, top + width / 2f)
        arch.arcTo(Rect(left, top, left + width, top + width), 180f, 180f, false)
        arch.lineTo(left + width, base)

        if (openness < 1f) {
            clipPath(arch) {
                val doorHeight = (base - top) * (1f - openness)
                drawRect(ink.copy(alpha = ink.alpha * 0.35f), Offset(left, top), Size(width, doorHeight))
            }
        }
        drawPath(arch, ink, style = Stroke(width = unit * 0.09f))
        if (openness > 0f) {
            val span = width * 1.35f * openness
            drawRect(
                threshold,
                Offset((size.width - span) / 2f, base),
                Size(span, unit * 0.08f)
            )
        }
    }
}

private fun <T> motion(millis: Int): FiniteAnimationSpec<T> = if (prefersReducedMotion()) snap() else tween(millis)

/** A titled strip on its own panel. */
@Composable
fun DayStripPanel(title: String, state: DayStripState, modifier: Modifier = Modifier) {
    BgCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(Res.string.checkin_streak_day, state.daysDone, state.targetDays),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.height(12.dp))
        DayStrip(state)
    }
}
