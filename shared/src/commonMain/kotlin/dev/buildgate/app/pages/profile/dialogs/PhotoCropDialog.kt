package dev.buildgate.app.pages.profile.dialogs

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgDialog
import dev.buildgate.app.shared.designsystem.BgRadius
import dev.buildgate.app.shared.media.PhotoCrop
import dev.buildgate.app.shared.media.keepPinchInApp
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/** Drag and zoom a photo behind the round frame it will be shown in. */
@Composable
fun PhotoCropDialog(photo: ImageBitmap, onUse: (PhotoCrop) -> Unit, onDismiss: () -> Unit) {
    var crop by remember(photo) { mutableStateOf(PhotoCrop(photo.width, photo.height)) }
    val zoomLabel = stringResource(Res.string.profile_photo_zoom)

    DisposableEffect(Unit) {
        keepPinchInApp(true)
        onDispose { keepPinchInApp(false) }
    }

    BgDialog(
        title = stringResource(Res.string.profile_photo_adjust_title),
        body = stringResource(Res.string.profile_photo_adjust_hint),
        confirmText = stringResource(Res.string.profile_photo_use),
        onConfirm = { onUse(crop) },
        dismissText = stringResource(Res.string.common_cancel),
        onDismiss = onDismiss
    ) {
        Canvas(
            Modifier
                .align(Alignment.CenterHorizontally)
                .widthIn(max = 280.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(BgRadius.controlShape)
                .pointerInput(photo) {
                    detectTransformGestures { centroid, pan, zoomBy, _ ->
                        val frame = size.width.toFloat()
                        crop = crop.moved(
                            panX = pan.x / frame,
                            panY = pan.y / frame,
                            zoomBy = zoomBy,
                            aroundX = centroid.x / frame - 0.5f,
                            aroundY = centroid.y / frame - 0.5f
                        )
                    }
                }
        ) {
            val frame = size.width
            val width = crop.scaledWidth * frame
            val height = crop.scaledHeight * frame
            drawRect(Color.White)
            drawImage(
                image = photo,
                dstOffset = IntOffset(
                    (frame / 2 + crop.offsetX * frame - width / 2).roundToInt(),
                    (frame / 2 + crop.offsetY * frame - height / 2).roundToInt()
                ),
                dstSize = IntSize(width.roundToInt(), height.roundToInt())
            )
            val outside = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(Offset.Zero, size))
                addOval(Rect(Offset.Zero, size))
            }
            drawPath(outside, Color.Black.copy(alpha = 0.6f))
            drawCircle(Color.White, radius = frame / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
        }
        Slider(
            value = crop.zoom,
            onValueChange = { crop = crop.zoomedTo(it) },
            valueRange = 1f..PhotoCrop.MAX_ZOOM,
            colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = zoomLabel }
        )
    }
}
