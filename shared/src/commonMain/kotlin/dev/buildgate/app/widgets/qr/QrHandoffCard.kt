package dev.buildgate.app.widgets.qr

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgButton
import dev.buildgate.app.shared.designsystem.BgButtonStyle
import dev.buildgate.app.shared.designsystem.BgCard
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.BgRadius
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.designsystem.alignQuietButtons
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QrHandoffCard(
    appTitle: String,
    shareableUrl: String,
    androidDeepLink: String,
    onCopyUrl: () -> Unit,
    onOpenGoogleGroup: () -> Unit,
    onOpenPlayOptIn: () -> Unit,
    modifier: Modifier = Modifier,
    copyLabel: String = stringResource(Res.string.qr_handoff_copy_campaign),
    onOpenDevHub: (() -> Unit)? = null
) {
    BgCard(modifier = modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val code: @Composable () -> Unit = {
                Box(
                    modifier = Modifier.clip(BgRadius.controlShape).background(Color.White)
                        .border(1.dp, LocalBgColors.current.line, BgRadius.controlShape).padding(8.dp),
                    contentAlignment = Alignment.Center
                ) { ScannableQrCode(payload = androidDeepLink) }
            }
            val words: @Composable (Modifier) -> Unit = { m ->
                Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(Res.string.qr_handoff_title, appTitle),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(Res.string.qr_handoff_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    BgButton(
                        text = copyLabel,
                        onClick = onCopyUrl,
                        icon = BgIcons.Copy,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
            if (maxWidth < 480.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    code()
                    words(Modifier.fillMaxWidth())
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    code()
                    words(Modifier.weight(1f))
                }
            }
        }
        FlowRow(Modifier.padding(top = 12.dp).alignQuietButtons(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            BgButton(stringResource(Res.string.qr_handoff_join_group), onOpenGoogleGroup, style = BgButtonStyle.QUIET, icon = BgIcons.Group)
            BgButton(stringResource(Res.string.qr_handoff_play_opt_in), onOpenPlayOptIn, style = BgButtonStyle.QUIET, icon = BgIcons.GooglePlay)
            if (onOpenDevHub != null) {
                BgButton(stringResource(Res.string.queue_btn_open_qa_hub), onOpenDevHub, style = BgButtonStyle.QUIET, icon = BgIcons.Bug)
            }
        }
    }
}

@Composable
private fun ScannableQrCode(payload: String) {
    val matrix = remember(payload) { QrCodeEncoder.encode(payload) }
    val quietZone = 2
    val totalModules = matrix.size + quietZone * 2

    Canvas(modifier = Modifier.size(144.dp)) {
        val cell = size.width / totalModules
        drawRect(color = Color.White, size = size)
        for (r in 0 until matrix.size) {
            for (c in 0 until matrix.size) {
                if (matrix.get(r, c)) {
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset((c + quietZone) * cell, (r + quietZone) * cell),
                        size = Size(cell + 0.35f, cell + 0.35f)
                    )
                }
            }
        }
    }
}
