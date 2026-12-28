package dev.buildgate.app.pages.account

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.auth.repository.DisplayNameAvailability
import dev.buildgate.app.features.auth.AuthViewModel
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgDialog
import dev.buildgate.app.shared.designsystem.BgTab
import dev.buildgate.app.shared.designsystem.BgTextField
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ForgotPasswordDialog(initialEmail: String, isBusy: Boolean, onSend: (String) -> Unit, onDismiss: () -> Unit) {
    var email by remember { mutableStateOf(initialEmail) }
    BgDialog(
        title = stringResource(Res.string.account_reset_title),
        body = stringResource(Res.string.account_reset_body),
        confirmText = stringResource(if (isBusy) Res.string.common_sending else Res.string.account_reset_btn),
        onConfirm = { onSend(email) },
        canConfirm = !isBusy && email.trim().contains("@"),
        dismissText = stringResource(Res.string.common_cancel),
        onDismiss = onDismiss,
        canDismiss = !isBusy
    ) {
        BgTextField(
            email,
            { email = it },
            stringResource(Res.string.account_field_email),
            Modifier.semantics { contentType = ContentType.EmailAddress }
        )
    }
}

@Composable
internal fun EditHandleDialog(viewModel: AuthViewModel, currentHandle: String, isBusy: Boolean, onDismiss: () -> Unit) {
    var input by remember { mutableStateOf(currentHandle) }
    var status by remember { mutableStateOf<DisplayNameAvailability?>(null) }
    var isChecking by remember { mutableStateOf(false) }
    val trimmed = input.trim()
    val current = currentHandle.trim()

    LaunchedEffect(input) {
        if (trimmed.isBlank() || trimmed.equals(current, ignoreCase = true)) {
            status = null
            isChecking = false
            return@LaunchedEffect
        }
        if (trimmed.length < 2) {
            status = DisplayNameAvailability(
                query = trimmed,
                isAvailable = false,
                errorMessage = getString(Res.string.account_handle_min_len)
            )
            isChecking = false
            return@LaunchedEffect
        }
        isChecking = true
        delay(350L)
        status = viewModel.checkHandleAvailability(trimmed)
        isChecking = false
    }

    BgDialog(
        title = stringResource(Res.string.account_handle_title),
        body = stringResource(Res.string.account_handle_body),
        confirmText = stringResource(if (isBusy) Res.string.common_saving else Res.string.account_handle_save),
        onConfirm = { viewModel.updateDisplayName(trimmed) { onDismiss() } },
        canConfirm = !isBusy && !isChecking && trimmed.length in 2..32 &&
            !trimmed.equals(current, ignoreCase = true) && status?.isAvailable != false,
        dismissText = stringResource(Res.string.common_cancel),
        onDismiss = onDismiss,
        canDismiss = !isBusy
    ) {
        BgTextField(
            value = input,
            onValueChange = { input = it.take(32) },
            label = stringResource(Res.string.account_handle_field),
            prefix = "@",
            isError = status?.isAvailable == false,
            supporting = when {
                isChecking -> stringResource(Res.string.account_handle_checking)
                else -> status?.let {
                    if (it.isAvailable) stringResource(Res.string.account_handle_available, it.query)
                    else it.errorMessage ?: stringResource(Res.string.account_handle_taken, it.query)
                }
            }
        )
        if (!isChecking) NameSuggestions(status?.suggestions.orEmpty().map { "@$it" to it }) { input = it }
    }
}

/** Free names to pick from when the typed one is taken. */
@Composable
internal fun NameSuggestions(suggestions: List<Pair<String, String>>, onPick: (String) -> Unit) {
    if (suggestions.isEmpty()) return
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        suggestions.forEach { (label, value) ->
            BgTab(label, isSelected = false, onClick = { onPick(value) }, containerColor = MaterialTheme.colorScheme.surfaceVariant)
        }
    }
}

@Composable
internal fun ChangeEmailDialog(currentEmail: String, isBusy: Boolean, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var input by remember { mutableStateOf(currentEmail) }
    val trimmed = input.trim()
    BgDialog(
        title = stringResource(Res.string.account_email_title),
        body = stringResource(Res.string.account_email_body),
        confirmText = stringResource(if (isBusy) Res.string.common_sending else Res.string.account_email_btn),
        onConfirm = { onSave(trimmed) },
        canConfirm = !isBusy && trimmed.contains("@") && !trimmed.equals(currentEmail, ignoreCase = true),
        dismissText = stringResource(Res.string.common_cancel),
        onDismiss = onDismiss,
        canDismiss = !isBusy
    ) {
        BgTextField(input, { input = it }, stringResource(Res.string.account_email_field))
    }
}

@Composable
internal fun ChangePasswordDialog(isRecovery: Boolean, isBusy: Boolean, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    val isMismatch = confirmation.isNotEmpty() && password != confirmation
    BgDialog(
        title = stringResource(if (isRecovery) Res.string.account_pw_title_recovery else Res.string.account_pw_title_change),
        body = stringResource(if (isRecovery) Res.string.account_pw_body_recovery else Res.string.account_pw_body_change),
        confirmText = stringResource(if (isBusy) Res.string.common_saving else Res.string.account_pw_save),
        onConfirm = { onSave(password) },
        canConfirm = !isBusy && password.length >= 6 && password == confirmation,
        dismissText = stringResource(Res.string.common_cancel),
        onDismiss = onDismiss,
        canDismiss = !isBusy
    ) {
        BgTextField(
            password,
            { password = it },
            stringResource(Res.string.account_pw_field_new),
            Modifier.semantics { contentType = ContentType.NewPassword },
            isPassword = true
        )
        BgTextField(
            confirmation,
            { confirmation = it },
            stringResource(Res.string.account_pw_field_confirm),
            isPassword = true,
            isError = isMismatch,
            supporting = if (isMismatch) stringResource(Res.string.account_pw_mismatch) else null
        )
    }
}

@Composable
internal fun UsageAccessDialog(onContinue: () -> Unit, onDismiss: () -> Unit) {
    BgDialog(
        title = stringResource(Res.string.usage_disclosure_title),
        body = stringResource(Res.string.account_usage_body),
        confirmText = stringResource(Res.string.usage_disclosure_continue),
        onConfirm = onContinue,
        dismissText = stringResource(Res.string.common_not_now),
        onDismiss = onDismiss
    ) {
        Text(stringResource(Res.string.account_usage_never), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Two steps on purpose: what will be erased, then typing the word DELETE. */
@Composable
internal fun DeleteAccountDialog(email: String, isBusy: Boolean, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var isFinalStep by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    if (!isFinalStep) {
        BgDialog(
            title = stringResource(Res.string.account_delete_step1_title),
            body = stringResource(Res.string.account_delete_step1_body),
            confirmText = stringResource(Res.string.account_delete_step1_btn),
            onConfirm = { isFinalStep = true },
            isDestructive = true,
            dismissText = stringResource(Res.string.common_cancel),
            onDismiss = onDismiss
        ) {
            Text(stringResource(Res.string.account_delete_step1_bullets), style = MaterialTheme.typography.bodyMedium)
        }
    } else {
        BgDialog(
            title = stringResource(Res.string.account_delete_step2_title),
            body = stringResource(Res.string.account_delete_step2_body, email),
            confirmText = stringResource(if (isBusy) Res.string.account_delete_deleting else Res.string.account_delete_confirm_btn),
            onConfirm = onDelete,
            canConfirm = typed.trim() == "DELETE" && !isBusy,
            isDestructive = true,
            dismissText = stringResource(Res.string.common_cancel),
            onDismiss = onDismiss
        ) {
            BgTextField(typed, { typed = it }, stringResource(Res.string.account_delete_step2_field))
        }
    }
}
