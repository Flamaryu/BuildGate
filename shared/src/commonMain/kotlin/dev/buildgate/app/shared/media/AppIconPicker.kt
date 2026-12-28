package dev.buildgate.app.shared.media

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

@Composable
expect fun rememberAppIconPicker(
    onPicked: (PickedAppIcon) -> Unit,
    onError: (String) -> Unit,
    requireSquare: Boolean = true,
    maxDimension: Int = AppIconValidator.MAX_ICON_DIMENSION
): () -> Unit

expect fun decodeImageBitmapOrNull(bytes: ByteArray): ImageBitmap?
