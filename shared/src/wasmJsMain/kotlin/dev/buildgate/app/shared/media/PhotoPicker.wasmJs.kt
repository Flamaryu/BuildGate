@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlin.io.encoding.ExperimentalEncodingApi::class)

package dev.buildgate.app.shared.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import kotlin.io.encoding.Base64
import kotlinx.browser.document
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.w3c.dom.CanvasRenderingContext2D
import org.w3c.dom.HTMLCanvasElement
import org.w3c.dom.HTMLImageElement
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.url.URL
import org.w3c.files.File

@Composable
actual fun rememberPhotoPicker(onPicked: (ImageBitmap) -> Unit, onUnreadable: () -> Unit): () -> Unit =
    remember(onPicked, onUnreadable) {
        { chooseFile("image/*") { file -> readPhoto(file, onPicked, onUnreadable) } }
    }

/** The input has to be on the page: Safari can drop the result of one that is not. */
internal fun chooseFile(accept: String, onChosen: (File) -> Unit) {
    val input = document.createElement("input") as HTMLInputElement
    input.type = "file"
    input.accept = accept
    input.style.display = "none"
    input.onchange = {
        input.files?.item(0)?.let(onChosen)
        input.remove()
    }
    input.addEventListener("cancel", { input.remove() })
    document.body?.appendChild(input)
    input.click()
}

/** The browser decodes, turns upright and shrinks the photo, so a huge one never enters the app's memory. */
private fun readPhoto(file: File, onPicked: (ImageBitmap) -> Unit, onUnreadable: () -> Unit) {
    val url = URL.createObjectURL(file)
    val image = document.createElement("img") as HTMLImageElement
    image.onload = {
        val scale = minOf(1.0, MAX_PHOTO_SIDE.toDouble() / maxOf(image.naturalWidth, image.naturalHeight, 1))
        val canvas = document.createElement("canvas") as HTMLCanvasElement
        canvas.width = (image.naturalWidth * scale).toInt().coerceAtLeast(1)
        canvas.height = (image.naturalHeight * scale).toInt().coerceAtLeast(1)
        val photo = runCatching {
            val context = canvas.getContext("2d") as CanvasRenderingContext2D
            whiteBackground(context, canvas.width.toDouble(), canvas.height.toDouble())
            context.drawImage(image, 0.0, 0.0, canvas.width.toDouble(), canvas.height.toDouble())
            decodeImageBitmapOrNull(Base64.decode(canvas.toDataURL("image/jpeg").substringAfter(",")))
        }.getOrNull()
        URL.revokeObjectURL(url)
        if (photo != null) onPicked(photo) else onUnreadable()
    }
    image.onerror = { _, _, _, _, _ ->
        URL.revokeObjectURL(url)
        onUnreadable()
        null
    }
    image.src = url
}

actual fun encodeJpeg(bitmap: ImageBitmap): ByteArray? =
    Image.makeFromBitmap(bitmap.asSkiaBitmap()).encodeToData(EncodedImageFormat.JPEG, 90)?.bytes

@JsFun("(context, width, height) => { context.fillStyle = '#fff'; context.fillRect(0, 0, width, height); }")
private external fun whiteBackground(context: CanvasRenderingContext2D, width: Double, height: Double)

@JsFun("(active) => { if (window.buildGateKeepPinch) window.buildGateKeepPinch(active); }")
private external fun setKeepPinch(active: Boolean)

actual fun keepPinchInApp(active: Boolean) = setKeepPinch(active)
