package dev.buildgate.app.shared.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.buildgate.app.shared.appicon.AppIcon

/**
 * The BuildGate arch: white gate, yellow threshold, ink tile.
 * Keep in step with webApp/src/webMain/resources/favicon.svg, `AppIcon.toSvg`, tools/icons/make_icons.mjs and
 * cloudflare-worker/src/pages/layout.ts.
 */
@Composable
fun BuildGateLogo(
    size: Dp = 36.dp,
    modifier: Modifier = Modifier,
    icon: AppIcon = AppIcon.GATE
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension / 256f
        drawRoundRect(
            color = icon.tile,
            size = Size(256f * s, 256f * s),
            cornerRadius = CornerRadius(56f * s, 56f * s)
        )
        val arch = Path().apply {
            moveTo(78f * s, 182f * s)
            lineTo(78f * s, 112f * s)
            arcTo(Rect(78f * s, 62f * s, 178f * s, 162f * s), 180f, 180f, false)
            lineTo(178f * s, 182f * s)
        }
        drawPath(arch, icon.arch, style = Stroke(width = 28f * s))
        drawRect(icon.threshold, Offset(52f * s, 182f * s), Size(152f * s, 20f * s))
    }
}
