package dev.buildgate.app.shared.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgButton
import dev.buildgate.app.shared.designsystem.BgButtonStyle
import dev.buildgate.app.shared.designsystem.BgTab
import org.jetbrains.compose.resources.stringResource

/** Previous and next for a paged list, and how many items a page holds. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PageControls(
    slice: PageSlice,
    sizes: List<Int>,
    onPage: (Int) -> Unit,
    onSize: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.pager_per_page),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            sizes.forEach { size -> BgTab(size.toString(), isSelected = size == slice.size, onClick = { onSize(size) }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.pager_range, slice.first, slice.last, slice.total),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (slice.pageCount > 1) {
                BgButton(
                    stringResource(Res.string.pager_previous),
                    onClick = { onPage(slice.page - 1) },
                    style = BgButtonStyle.SECONDARY,
                    enabled = slice.page > 0
                )
                BgButton(
                    stringResource(Res.string.pager_next),
                    onClick = { onPage(slice.page + 1) },
                    style = BgButtonStyle.SECONDARY,
                    enabled = slice.page < slice.pageCount - 1
                )
            }
        }
    }
}
