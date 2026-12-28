package dev.buildgate.app.shared.designsystem

import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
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

enum class BgButtonStyle {
    /** The one main action on a screen. Presses down on its edge. */
    PRIMARY,
    SECONDARY,
    QUIET,
    DESTRUCTIVE
}

/** A panel for something you act on as a unit. Use [BgRow] for lists. */
@Composable
fun BgCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    contentPadding: PaddingValues = PaddingValues(BgSpacing.md),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .clip(BgRadius.panelShape)
            .background(containerColor)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun BgButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: BgButtonStyle = BgButtonStyle.PRIMARY,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val colors = LocalBgColors.current
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val face = when {
        style == BgButtonStyle.QUIET || style == BgButtonStyle.SECONDARY -> Color.Transparent
        !enabled -> scheme.surfaceVariant
        style == BgButtonStyle.DESTRUCTIVE -> colors.problem
        else -> scheme.primary
    }
    val content = when {
        !enabled -> scheme.onSurfaceVariant
        style == BgButtonStyle.PRIMARY -> scheme.onPrimary
        style == BgButtonStyle.DESTRUCTIVE -> colors.onProblem
        else -> scheme.primary
    }
    val edge = if (style == BgButtonStyle.PRIMARY && enabled) PrimaryEdgeHeight else 0.dp
    val travel = if (isPressed) edge else 0.dp

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .padding(top = travel)
            .clip(BgRadius.controlShape)
            .background(if (edge > 0.dp) colors.primaryEdge else Color.Transparent)
            .padding(bottom = edge - travel)
            .clip(BgRadius.controlShape)
            .background(face)
            .then(
                if (style == BgButtonStyle.SECONDARY) {
                    Modifier.border(1.dp, if (enabled) scheme.outline else colors.line, BgRadius.controlShape)
                } else Modifier
            )
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = if (style == BgButtonStyle.QUIET) QuietButtonInset else 18.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(19.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = content,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private val PrimaryEdgeHeight = 3.dp
private val QuietButtonInset = 10.dp

/** Put on a row of quiet buttons so their icons line up with the text above and below. */
fun Modifier.alignQuietButtons(): Modifier = offset(x = -QuietButtonInset)

@Composable
fun BgIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(22.dp))
    }
}

/** Small status label. Most rows need none; use one only when the state is not obvious. */
@Composable
fun BgTag(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .clip(BgRadius.smallShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .background(containerColor)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(14.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

/** List row: leading picture or icon, a title, supporting content, then a trailing slot. */
@Composable
fun BgRow(
    title: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    showDivider: Boolean = true,
    onClick: (() -> Unit)? = null,
    below: (@Composable ColumnScope.() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            leading?.invoke()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!supporting.isNullOrBlank()) {
                    Text(
                        text = supporting,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                below?.invoke(this)
            }
            trailing?.invoke()
        }
        if (showDivider) HorizontalDivider(color = LocalBgColors.current.line)
    }
}

@Composable
fun BgSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (!supporting.isNullOrBlank()) {
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailing?.invoke()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BgTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backLabel: String = "",
    contentMaxWidth: Dp = Dp.Unspecified,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Box(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
        TopAppBar(
            title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
            modifier = Modifier.widthIn(max = contentMaxWidth),
            navigationIcon = {
                if (onBack != null) {
                    BgIconButton(BgIcons.Back, backLabel, onBack, tint = MaterialTheme.colorScheme.onBackground)
                }
            },
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                scrolledContainerColor = MaterialTheme.colorScheme.background
            )
        )
    }
}

@Composable
fun BgEmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: () -> Unit = {}
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = BgSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(BgSpacing.xs)
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(max = 520.dp)
        )
        if (actionText != null) {
            BgButton(actionText, onAction, Modifier.padding(top = BgSpacing.xs))
        }
    }
}

/**
 * Circular developer avatar with remote image caching.
 */
@Composable
fun BgAvatar(
    handle: String,
    avatarUrl: String?,
    modifier: Modifier = Modifier,
    previewBytes: ByteArray? = null,
    size: Dp = 72.dp,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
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
            .background(containerColor)
            .then(clickMod),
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
                color = contentColor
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
    cornerRadius: Dp = BgRadius.control,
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
            .border(1.dp, LocalBgColors.current.line, RoundedCornerShape(cornerRadius))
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
