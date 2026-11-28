package dev.buildgate.app.shared.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.buildgate.app.shared.media.decodeImageBitmapOrNull
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import io.ktor.http.isSuccess
import org.koin.compose.koinInject

private object AppIconBitmapCache {
    private val cache = LinkedHashMap<String, ImageBitmap>()
    private const val MAX_ENTRIES = 64

    fun get(url: String): ImageBitmap? = cache[url]

    fun put(url: String, bitmap: ImageBitmap) {
        if (cache.size >= MAX_ENTRIES) {
            cache.keys.firstOrNull()?.let { cache.remove(it) }
        }
        cache[url] = bitmap
    }
}

@Composable
fun AppIconView(
    iconUrl: String?,
    title: String,
    modifier: Modifier = Modifier,
    previewBytes: ByteArray? = null,
    size: Dp = 48.dp,
    cornerRadius: Dp = 12.dp
) {
    val httpClient: HttpClient = koinInject()
    val localBitmap = remember(previewBytes) {
        previewBytes?.let { decodeImageBitmapOrNull(it) }
    }
    var remoteBitmap by remember(iconUrl) {
        mutableStateOf(iconUrl?.let { AppIconBitmapCache.get(it) })
    }

    LaunchedEffect(iconUrl) {
        val cleanUrl = iconUrl?.trim().orEmpty()
        if (cleanUrl.isBlank()) {
            remoteBitmap = null
            return@LaunchedEffect
        }
        AppIconBitmapCache.get(cleanUrl)?.let { cached ->
            remoteBitmap = cached
            return@LaunchedEffect
        }
        val fetched = runCatching {
            val response = httpClient.get(cleanUrl)
            if (response.status.isSuccess()) {
                decodeImageBitmapOrNull(response.readRawBytes())
            } else null
        }.getOrNull()
        if (fetched != null) {
            AppIconBitmapCache.put(cleanUrl, fetched)
            remoteBitmap = fetched
        }
    }

    val activeBitmap = localBitmap ?: remoteBitmap

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        if (activeBitmap != null) {
            Image(
                bitmap = activeBitmap,
                contentDescription = "$title icon",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = title.trim().take(1).uppercase().ifBlank { "A" },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
