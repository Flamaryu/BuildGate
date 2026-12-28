package dev.buildgate.app.widgets.devicetable

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.buildgate.app.resources.Res
import dev.buildgate.app.resources.device_spec_aspect
import dev.buildgate.app.resources.device_spec_model
import dev.buildgate.app.resources.device_spec_os
import dev.buildgate.app.resources.device_spec_platform
import dev.buildgate.app.resources.device_spec_resolution
import dev.buildgate.app.resources.device_table_title
import dev.buildgate.app.shared.designsystem.BgSection
import dev.buildgate.app.shared.platform.DeviceMetadata
import org.jetbrains.compose.resources.stringResource

@Composable
fun DeviceMetadataTable(
    metadata: DeviceMetadata,
    modifier: Modifier = Modifier
) {
    BgSection(stringResource(Res.string.device_table_title), modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SpecRow(label = stringResource(Res.string.device_spec_model), value = metadata.model)
            SpecRow(label = stringResource(Res.string.device_spec_os), value = metadata.osVersion)
            SpecRow(label = stringResource(Res.string.device_spec_resolution), value = metadata.screenResolution)
            SpecRow(label = stringResource(Res.string.device_spec_aspect), value = metadata.aspectRatio)
            SpecRow(label = stringResource(Res.string.device_spec_platform), value = metadata.platformName)
        }
    }
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
