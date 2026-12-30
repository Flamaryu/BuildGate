package dev.buildgate.app.shared.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.get
import org.w3c.files.FileReader

@Composable
actual fun rememberAppIconPicker(
    onPicked: (PickedAppIcon) -> Unit,
    onError: (String) -> Unit,
    requireSquare: Boolean,
    maxDimension: Int
): () -> Unit {
    return remember(onPicked, onError, requireSquare, maxDimension) {
        {
            chooseFile("image/png,image/webp,image/jpeg") { file ->
                val reader = FileReader()
                reader.onload = {
                    val buffer = reader.result as? ArrayBuffer
                    if (buffer == null) {
                        onError("Could not read selected image file.")
                    } else {
                        val int8 = Int8Array(buffer)
                        val bytes = ByteArray(int8.length) { i -> int8[i] }
                        when (val res = AppIconValidator.validate(bytes, file.name, requireSquare, maxDimension)) {
                            is AppIconValidationResult.Valid -> onPicked(res.icon)
                            is AppIconValidationResult.Invalid -> onError(res.reason)
                        }
                    }
                }
                reader.readAsArrayBuffer(file)
            }
        }
    }
}

actual fun decodeImageBitmapOrNull(bytes: ByteArray): ImageBitmap? = runCatching {
    Image.makeFromEncoded(bytes).toComposeImageBitmap()
}.getOrNull()
