package dev.buildgate.app.shared.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.buildgate.app.shared.media.decodeImageBitmapOrNull
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import io.ktor.http.isSuccess
import org.koin.compose.koinInject

private object BgMediaBitmapCache {
    private val map = LinkedHashMap<String, ImageBitmap>()
    private const val MAX = 80

    fun get(url: String): ImageBitmap? = map[url]
    fun put(url: String, bmp: ImageBitmap) {
        if (map.size >= MAX) {
            map.keys.firstOrNull()?.let { map.remove(it) }
        }
        map[url] = bmp
    }
}

enum class BgButtonTone {
    PRIMARY,
    VERIFIED,
    KARMA,
    CORAL,
    NEUTRAL
}

/**
 * Playful rounded card with crisp outline and optional top gradient accent bar.
 */
@Composable
fun BgCard(
    modifier: Modifier = Modifier,
    accentBrush: Brush? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = LocalBgColors.current.cardBorder,
    contentPadding: PaddingValues = PaddingValues(BgSpacing.md),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val clickableMod = if (onClick != null) {
        Modifier.clip(BgRadius.cardShape).clickable(onClick = onClick)
    } else Modifier

    Card(
        modifier = modifier.then(clickableMod),
        shape = BgRadius.cardShape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.5.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (accentBrush != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .background(accentBrush)
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content
            )
        }
    }
}

/**
 * Signature Duolingo-style tactile 3D button with a darker bottom ledge that presses down on tap.
 */
@Composable
fun BgChunkyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: BgButtonTone = BgButtonTone.PRIMARY,
    enabled: Boolean = true,
    leadingEmoji: String? = null,
    compact: Boolean = false
) {
    val bgColors = LocalBgColors.current
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val (faceColor, ledgeColor, textColor) = when {
        !enabled -> Triple(
            scheme.surfaceVariant,
            bgColors.cardBorder,
            scheme.onSurfaceVariant.copy(alpha = 0.6f)
        )
        tone == BgButtonTone.PRIMARY -> Triple(scheme.primary, bgColors.primaryLedge, scheme.onPrimary)
        tone == BgButtonTone.VERIFIED -> Triple(bgColors.verified, bgColors.verifiedLedge, bgColors.onVerified)
        tone == BgButtonTone.KARMA -> Triple(bgColors.karma, bgColors.karmaLedge, bgColors.onKarma)
        tone == BgButtonTone.CORAL -> Triple(bgColors.coral, bgColors.coralLedge, bgColors.onCoral)
        else -> Triple(scheme.surfaceVariant, bgColors.cardBorder, scheme.onSurface)
    }

    val ledgeHeight = if (compact) 3.dp else 4.dp
    val topTravel = if (isPressed && enabled) ledgeHeight - 1.dp else 0.dp
    val remainingLedge = (ledgeHeight - topTravel).coerceAtLeast(1.dp)
    val vPad = if (compact) 8.dp else 11.dp
    val hPad = if (compact) 14.dp else 18.dp

    Box(
        modifier = modifier
            .padding(top = topTravel)
            .clip(BgRadius.buttonShape)
            .background(ledgeColor)
            .padding(bottom = remainingLedge)
            .clip(BgRadius.buttonShape)
            .background(faceColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .padding(horizontal = hPad, vertical = vPad),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!leadingEmoji.isNullOrBlank()) {
                Text(
                    text = leadingEmoji,
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge
                )
            }
            Text(
                text = text,
                style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = textColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Vibrant rounded pill badge for status tags, links, and metrics.
 */
@Composable
fun BgPill(
    text: String,
    modifier: Modifier = Modifier,
    emoji: String? = null,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    onClick: (() -> Unit)? = null
) {
    val clickMod = if (onClick != null) {
        Modifier.clip(BgRadius.pillShape).clickable(onClick = onClick)
    } else {
        Modifier.clip(BgRadius.pillShape)
    }
    Row(
        modifier = modifier
            .then(clickMod)
            .background(containerColor)
            .padding(horizontal = 11.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (!emoji.isNullOrBlank()) {
            Text(text = emoji, style = MaterialTheme.typography.labelSmall)
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = contentColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Playful reputation / KPI stat tile with tinted icon bubble and ExtraBold counter.
 */
@Composable
fun BgStatTile(
    emoji: String,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    accentContainer: Color = MaterialTheme.colorScheme.primaryContainer
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.5.dp, LocalBgColors.current.cardBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(text = emoji, style = MaterialTheme.typography.labelMedium)
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor,
                maxLines = 1,
                softWrap = false
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun BgSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    emoji: String? = null,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!emoji.isNullOrBlank()) {
                    Text(text = emoji, style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

/**
 * Circular developer avatar with a playful gradient Trust ring and remote image caching.
 */
@Composable
fun BgAvatar(
    handle: String,
    avatarUrl: String?,
    modifier: Modifier = Modifier,
    previewBytes: ByteArray? = null,
    size: Dp = 72.dp,
    ringWidth: Dp = 3.dp,
    onClick: (() -> Unit)? = null
) {
    val httpClient: HttpClient = koinInject()
    val localBmp = remember(previewBytes) { previewBytes?.let { decodeImageBitmapOrNull(it) } }
    var remoteBmp by remember(avatarUrl) {
        mutableStateOf(avatarUrl?.trim()?.takeIf { it.isNotBlank() }?.let { BgMediaBitmapCache.get(it) })
    }

    LaunchedEffect(avatarUrl) {
        val clean = avatarUrl?.trim().orEmpty()
        if (clean.isBlank()) {
            remoteBmp = null
            return@LaunchedEffect
        }
        BgMediaBitmapCache.get(clean)?.let {
            remoteBmp = it
            return@LaunchedEffect
        }
        val loaded = runCatching {
            val res = httpClient.get(clean)
            if (res.status.isSuccess()) decodeImageBitmapOrNull(res.readRawBytes()) else null
        }.getOrNull()
        if (loaded != null) {
            BgMediaBitmapCache.put(clean, loaded)
            remoteBmp = loaded
        }
    }

    val bmp = localBmp ?: remoteBmp
    val initials = handle.trim().removePrefix("@").take(2).uppercase().ifBlank { "BG" }
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(BgGradients.trustRing)
            .then(clickMod)
            .padding(ringWidth)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .padding(2.dp)
            .clip(CircleShape)
            .background(BgGradients.heroPrimary),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = "@$handle avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = initials,
                style = if (size >= 64.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
        }
    }
}

/**
 * Cached remote image tile for showcase app screenshots (Android + Web WasmJS).
 */
@Composable
fun BgNetworkImage(
    imageUrl: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    onClick: (() -> Unit)? = null
) {
    val httpClient: HttpClient = koinInject()
    var bmp by remember(imageUrl) { mutableStateOf(BgMediaBitmapCache.get(imageUrl)) }

    LaunchedEffect(imageUrl) {
        val clean = imageUrl.trim()
        if (clean.isBlank()) return@LaunchedEffect
        BgMediaBitmapCache.get(clean)?.let {
            bmp = it
            return@LaunchedEffect
        }
        val loaded = runCatching {
            val res = httpClient.get(clean)
            if (res.status.isSuccess()) decodeImageBitmapOrNull(res.readRawBytes()) else null
        }.getOrNull()
        if (loaded != null) {
            BgMediaBitmapCache.put(clean, loaded)
            bmp = loaded
        }
    }

    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, LocalBgColors.current.cardBorder, RoundedCornerShape(cornerRadius))
            .then(clickMod),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp!!,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Spacer(modifier = Modifier.size(24.dp))
        }
    }
}
