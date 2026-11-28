package dev.buildgate.app.shared.media

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

@Composable
expect fun rememberAppIconPicker(
    onPicked: (PickedAppIcon) -> Unit,
    onError: (String) -> Unit
): () -> Unit

expect fun decodeImageBitmapOrNull(bytes: ByteArray): ImageBitmap?
