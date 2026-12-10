package dev.buildgate.app.widgets.devicetable

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.buildgate.app.resources.Res
import dev.buildgate.app.resources.device_spec_aspect
import dev.buildgate.app.resources.device_spec_model
import dev.buildgate.app.resources.device_spec_os
import dev.buildgate.app.resources.device_spec_platform
import dev.buildgate.app.resources.device_spec_resolution
import dev.buildgate.app.resources.device_table_title
import dev.buildgate.app.shared.platform.DeviceMetadata
import org.jetbrains.compose.resources.stringResource

@Composable
fun DeviceMetadataTable(
    metadata: DeviceMetadata,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(Res.string.device_table_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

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
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
