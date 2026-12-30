package dev.buildgate.app.shared.media

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

/**
 * Which square of a photo someone chose. Offsets are in frames: 0.5 moves the photo half the
 * width of the crop frame. The photo always covers the whole frame.
 */
data class PhotoCrop(
    val width: Int,
    val height: Int,
    val zoom: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
) {
    private val shortSide = minOf(width, height)

    /** Size of the whole photo, in frames. */
    val scaledWidth: Float get() = width * zoom / shortSide
    val scaledHeight: Float get() = height * zoom / shortSide

    /** [aroundX] and [aroundY] are the point between the fingers, measured from the middle of the frame. */
    fun moved(
        panX: Float = 0f,
        panY: Float = 0f,
        zoomBy: Float = 1f,
        aroundX: Float = 0f,
        aroundY: Float = 0f
    ): PhotoCrop {
        val newZoom = (zoom * zoomBy).coerceIn(1f, MAX_ZOOM)
        val change = newZoom / zoom
        val limitX = (width * newZoom / shortSide - 1f) / 2f
        val limitY = (height * newZoom / shortSide - 1f) / 2f
        return copy(
            zoom = newZoom,
            offsetX = ((offsetX - aroundX) * change + aroundX + panX).coerceIn(-limitX, limitX),
            offsetY = ((offsetY - aroundY) * change + aroundY + panY).coerceIn(-limitY, limitY)
        )
    }

    fun zoomedTo(newZoom: Float): PhotoCrop = moved(zoomBy = newZoom / zoom)

    /** Left, top and side length of the chosen square, in the photo's own pixels. */
    fun source(): List<Int> {
        val exactSide = shortSide / zoom
        val side = exactSide.roundToInt().coerceIn(1, shortSide)
        val left = (width / 2f - (offsetX + 0.5f) * exactSide).roundToInt().coerceIn(0, width - side)
        val top = (height / 2f - (offsetY + 0.5f) * exactSide).roundToInt().coerceIn(0, height - side)
        return listOf(left, top, side)
    }

    companion object {
        const val MAX_ZOOM = 4f
    }
}

/** Cuts the chosen square out of [photo]. Transparent parts become white, since the result is a JPEG. */
fun cropPhoto(photo: ImageBitmap, crop: PhotoCrop, outputSize: Int = 512): ImageBitmap {
    val (left, top, side) = crop.source()
    val output = ImageBitmap(outputSize, outputSize)
    Canvas(output).apply {
        drawRect(Rect(0f, 0f, outputSize.toFloat(), outputSize.toFloat()), Paint().apply { color = Color.White })
        drawImageRect(
            image = photo,
            srcOffset = IntOffset(left, top),
            srcSize = IntSize(side, side),
            dstSize = IntSize(outputSize, outputSize),
            paint = Paint().apply { filterQuality = FilterQuality.High }
        )
    }
    return output
}
