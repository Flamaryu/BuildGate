package dev.buildgate.app.shared.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

object BgSpacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
}

/** Three radii, by role: day cells and tags, controls, and panels. */
object BgRadius {
    val small = 8.dp
    val control = 14.dp
    val panel = 20.dp

    val smallShape = RoundedCornerShape(small)
    val controlShape = RoundedCornerShape(control)
    val panelShape = RoundedCornerShape(panel)

    /** Filters only. */
    val filterShape = RoundedCornerShape(percent = 50)
}
