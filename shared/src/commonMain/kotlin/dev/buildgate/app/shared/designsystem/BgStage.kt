package dev.buildgate.app.shared.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.buildgate.app.resources.Res
import dev.buildgate.app.resources.stage_confirmed
import dev.buildgate.app.resources.stage_fixed
import dev.buildgate.app.resources.stage_found
import dev.buildgate.app.shared.theme.DarkColorScheme
import dev.buildgate.app.shared.theme.LightColorScheme
import dev.buildgate.app.shared.theme.Palette
import dev.buildgate.app.shared.theme.contentColorOn
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Where a report is on its way to a better app. Always shown with its icon and name, never color alone. */
enum class BgStage(val color: Color, val icon: ImageVector, val label: StringResource) {
    FOUND(Palette.Found, BgIcons.Alert, Res.string.stage_found),
    CONFIRMED(Palette.Confirmed, BgIcons.Flag, Res.string.stage_confirmed),
    FIXED(Palette.Fixed, BgIcons.Wrench, Res.string.stage_fixed)
}

/**
 * The one big block of color on a screen: the next thing to do.
 * Everything inside is drawn in ink, whatever the brightness, because the block keeps its color in the dark.
 * On a theme's dark band, where ink can't be read, it is drawn in white instead.
 */
@Composable
fun BgHero(
    color: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val onBlock = contentColorOn(color)
    val isInk = onBlock == Palette.Ink
    val scheme = (if (isInk) LightColorScheme else DarkColorScheme).copy(
        primary = onBlock,
        onPrimary = if (isInk) Palette.White else Palette.Ink,
        surface = color,
        background = color,
        onSurface = onBlock,
        onBackground = onBlock,
        onSurfaceVariant = onBlock,
        surfaceVariant = onBlock.copy(alpha = 0.12f),
        primaryContainer = Palette.White,
        onPrimaryContainer = Palette.Ink,
        outline = onBlock,
        error = if (isInk) Palette.FoundInk else Palette.FoundPale
    )
    val extendedColors = if (isInk) LightBgExtendedColors else DarkBgExtendedColors
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        CompositionLocalProvider(LocalBgColors provides extendedColors, LocalContentColor provides onBlock) {
            Column(
                modifier = modifier.fillMaxWidth().clip(BgRadius.panelShape).background(color).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(BgSpacing.sm),
                content = content
            )
        }
    }
}

/** Icon and stage name, for the top of a [BgHero]. */
@Composable
fun BgStageLabel(stage: BgStage, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(stage.icon, contentDescription = null, modifier = Modifier.size(22.dp))
        Text(stringResource(stage.label), style = MaterialTheme.typography.labelLarge)
    }
}

/** Colored square with an ink icon, for the start of a row. */
@Composable
fun BgIconTile(color: Color, icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 38.dp, tint: Color = Palette.Ink) {
    Box(modifier.size(size).clip(BgRadius.smallShape).background(color), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.56f))
    }
}

/** One big number on a stage color. */
@Composable
fun BgCountTile(
    color: Color,
    icon: ImageVector,
    count: Int,
    label: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .clip(BgRadius.controlShape)
            .background(color)
            .then(
                if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick)
                else Modifier.semantics(mergeDescendants = true) {}
            )
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = Palette.Ink, modifier = Modifier.size(22.dp))
        Text(count.toString(), style = MaterialTheme.typography.displaySmall, color = Palette.Ink)
        Text(label, style = MaterialTheme.typography.labelMedium, color = Palette.Ink, textAlign = TextAlign.Center, maxLines = 2)
    }
}

/** How many reports sit at each stage. */
@Composable
fun BgPipeline(counts: Map<BgStage, Int>, onOpen: (BgStage) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BgStage.entries.forEach { stage ->
            BgCountTile(stage.color, stage.icon, counts[stage] ?: 0, stringResource(stage.label), Modifier.weight(1f)) { onOpen(stage) }
        }
    }
}

/** Switches between views of the same thing. The selected one is solid, so it does not depend on hue. */
@Composable
fun BgTab(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface
) {
    val scheme = MaterialTheme.colorScheme
    val content = if (isSelected) scheme.onPrimary else scheme.onSurface
    Row(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(BgRadius.filterShape)
            .background(if (isSelected) scheme.primary else containerColor)
            .selectable(selected = isSelected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1)
    }
}
