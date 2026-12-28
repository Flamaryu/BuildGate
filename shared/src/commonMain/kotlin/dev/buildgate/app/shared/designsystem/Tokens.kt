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

object BgRadius {
    val chip = 12.dp
    val button = 16.dp
    val card = 24.dp
    val sheet = 28.dp
    val pill = 999.dp

    val chipShape = RoundedCornerShape(chip)
    val buttonShape = RoundedCornerShape(button)
    val cardShape = RoundedCornerShape(card)
    val sheetShape = RoundedCornerShape(sheet)
    val pillShape = RoundedCornerShape(pill)
}

object BgElevation {
    val flat = 0.dp
    val subtle = 2.dp
    val raised = 6.dp
    val ledge = 4.dp
}
