package dev.buildgate.app.shared.media

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

/** Large enough to zoom into, small enough to hold in memory whatever camera took it. */
internal const val MAX_PHOTO_SIDE = 1600

/** Opens the photo picker. Any size of photo is accepted; it arrives upright and shrunk to [MAX_PHOTO_SIDE]. */
@Composable
expect fun rememberPhotoPicker(onPicked: (ImageBitmap) -> Unit, onUnreadable: () -> Unit): () -> Unit

expect fun encodeJpeg(bitmap: ImageBitmap): ByteArray?

/** While [active], a pinch belongs to the app instead of zooming the web page. Does nothing on Android. */
expect fun keepPinchInApp(active: Boolean)
