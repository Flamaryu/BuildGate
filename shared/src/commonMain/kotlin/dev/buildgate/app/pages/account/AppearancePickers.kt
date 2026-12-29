package dev.buildgate.app.pages.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.buildgate.app.shared.appicon.AppIcon
import dev.buildgate.app.shared.designsystem.BgRadius
import dev.buildgate.app.shared.theme.BuildGateColorTheme
import dev.buildgate.app.shared.theme.ThemeBrightness
import dev.buildgate.app.shared.theme.themeColors
import dev.buildgate.app.shared.ui.BuildGateLogo

private const val CHOICES_PER_ROW = 3

/** Each theme drawn in its own band, sunken and button colors, at the brightness in use. */
@Composable
internal fun ThemePicker(
    selected: BuildGateColorTheme,
    brightness: ThemeBrightness,
    onSelect: (BuildGateColorTheme) -> Unit,
    modifier: Modifier = Modifier
) {
    ChoiceGrid(BuildGateColorTheme.entries, selected, { it.label }, onSelect, modifier) { theme ->
        val colors = themeColors(theme, brightness)
        Row(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(10.dp))) {
            listOf(colors.extended.brandBand, colors.scheme.surfaceVariant, colors.scheme.primary).forEach {
                Box(Modifier.weight(1f).fillMaxHeight().background(it))
            }
        }
    }
}

@Composable
internal fun AppIconPicker(selected: AppIcon, onSelect: (AppIcon) -> Unit, modifier: Modifier = Modifier) {
    ChoiceGrid(AppIcon.entries, selected, { it.label }, onSelect, modifier) { icon ->
        // The hairline keeps an icon visible on a card of its own color.
        BuildGateLogo(
            size = 56.dp,
            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.25.dp)),
            icon = icon
        )
    }
}

/** A row of pictures to choose one from. The chosen one has a ring, not only a color. */
@Composable
private fun <T> ChoiceGrid(
    choices: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier,
    picture: @Composable (T) -> Unit
) {
    Column(modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.chunked(CHOICES_PER_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { choice ->
                    val isSelected = choice == selected
                    val scheme = MaterialTheme.colorScheme
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(BgRadius.controlShape)
                            .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(choice) })
                            .border(
                                width = if (isSelected) 3.dp else 1.dp,
                                color = if (isSelected) scheme.onSurface else scheme.outlineVariant,
                                shape = BgRadius.controlShape
                            )
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        picture(choice)
                        Text(
                            text = label(choice),
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}
