package dev.buildgate.app.shared.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

/** Text input. [supporting] sits under the field and turns red with [isError]. */
@Composable
fun BgTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    supporting: String? = null,
    prefix: String? = null,
    isError: Boolean = false,
    isPassword: Boolean = false,
    minLines: Int = 1,
    enabled: Boolean = true
) {
    val scheme = MaterialTheme.colorScheme
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        supportingText = supporting?.let { { Text(it) } },
        prefix = prefix?.let { { Text(it) } },
        isError = isError,
        enabled = enabled,
        singleLine = minLines == 1,
        minLines = minLines,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        shape = BgRadius.controlShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = scheme.surface,
            unfocusedContainerColor = scheme.surface
        ),
        modifier = modifier.fillMaxWidth()
    )
}

/** A question or short form. The confirm button says what will happen. */
@Composable
fun BgDialog(
    title: String,
    confirmText: String,
    onConfirm: () -> Unit,
    dismissText: String,
    onDismiss: () -> Unit,
    body: String? = null,
    isDestructive: Boolean = false,
    canConfirm: Boolean = true,
    canDismiss: Boolean = true,
    content: @Composable ColumnScope.() -> Unit = {}
) {
    AlertDialog(
        onDismissRequest = { if (canDismiss) onDismiss() },
        shape = BgRadius.panelShape,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (body != null) {
                    Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                content()
            }
        },
        confirmButton = {
            BgButton(
                text = confirmText,
                onClick = onConfirm,
                style = if (isDestructive) BgButtonStyle.DESTRUCTIVE else BgButtonStyle.PRIMARY,
                enabled = canConfirm
            )
        },
        dismissButton = { BgButton(dismissText, onDismiss, style = BgButtonStyle.QUIET, enabled = canDismiss) }
    )
}

/** Setting that is on or off. The whole row toggles it. */
@Composable
fun BgSwitchRow(
    title: String,
    isOn: Boolean,
    onChange: (Boolean) -> Unit,
    supporting: String? = null,
    showDivider: Boolean = true
) {
    val colors = LocalBgColors.current
    BgRow(
        title = title,
        supporting = supporting,
        showDivider = showDivider,
        modifier = Modifier.toggleable(value = isOn, role = Role.Switch, onValueChange = onChange),
        trailing = {
            Switch(
                checked = isOn,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(checkedTrackColor = colors.done, checkedThumbColor = colors.onDone)
            )
        }
    )
}

/** Titled group of rows on a panel. */
@Composable
fun BgSection(
    title: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BgSectionHeader(title, supporting = supporting, trailing = trailing)
        BgCard(Modifier.fillMaxWidth(), content = content)
    }
}
