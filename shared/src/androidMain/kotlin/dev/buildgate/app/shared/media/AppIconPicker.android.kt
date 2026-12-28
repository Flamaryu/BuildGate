package dev.buildgate.app.shared.media

import android.graphics.BitmapFactory
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberAppIconPicker(
    onPicked: (PickedAppIcon) -> Unit,
    onError: (String) -> Unit,
    requireSquare: Boolean,
    maxDimension: Int
): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val resolver = context.contentResolver
        val fileName = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: "app_icon.png"

        val bytes = runCatching {
            resolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()

        if (bytes == null) {
            onError("Could not read selected image file.")
            return@rememberLauncherForActivityResult
        }

        when (val result = AppIconValidator.validate(bytes, fileName, requireSquare, maxDimension)) {
            is AppIconValidationResult.Valid -> onPicked(result.icon)
            is AppIconValidationResult.Invalid -> onError(result.reason)
        }
    }
    return { launcher.launch("image/*") }
}

actual fun decodeImageBitmapOrNull(bytes: ByteArray): ImageBitmap? = runCatching {
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}.getOrNull()
