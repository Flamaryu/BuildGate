package dev.buildgate.app.pages.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.buildgate.app.features.auth.AuthViewModel
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgButton
import dev.buildgate.app.shared.designsystem.BgButtonStyle
import dev.buildgate.app.shared.designsystem.BgCard
import dev.buildgate.app.shared.designsystem.BgTab
import dev.buildgate.app.shared.designsystem.BgTextField
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SignInPanel(viewModel: AuthViewModel, onForgotPassword: () -> Unit, modifier: Modifier = Modifier) {
    val email by viewModel.emailInput.collectAsState()
    val name by viewModel.usernameInput.collectAsState()
    val password by viewModel.passwordInput.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()
    val nameStatus by viewModel.displayNameStatus.collectAsState()
    val isCheckingName by viewModel.isCheckingDisplayName.collectAsState()
    var isCreating by remember { mutableStateOf(false) }

    BgCard(modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BgTab(stringResource(Res.string.account_tab_sign_in), !isCreating, { isCreating = false }, containerColor = MaterialTheme.colorScheme.surfaceVariant)
                BgTab(stringResource(Res.string.account_tab_create), isCreating, { isCreating = true }, containerColor = MaterialTheme.colorScheme.surfaceVariant)
            }
            Text(
                stringResource(if (isCreating) Res.string.account_header_create else Res.string.account_header_signin),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                stringResource(Res.string.account_google_email_tip),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            BgButton(
                stringResource(Res.string.account_btn_continue_google),
                { viewModel.signInWithGoogle() },
                Modifier.fillMaxWidth(),
                enabled = !isBusy
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (isCreating) {
                val status = nameStatus
                BgTextField(
                    value = name,
                    onValueChange = { viewModel.onUsernameChanged(it) },
                    label = stringResource(Res.string.account_field_display_name),
                    placeholder = stringResource(Res.string.account_field_display_name_hint),
                    isError = status?.isAvailable == false,
                    supporting = when {
                        isCheckingName -> stringResource(Res.string.account_checking_name)
                        status == null -> null
                        status.isAvailable -> stringResource(Res.string.account_name_available, status.query)
                        else -> status.errorMessage ?: stringResource(Res.string.account_name_taken, status.query)
                    }
                )
                if (!isCheckingName && status?.isAvailable == false) {
                    NameSuggestions(status.suggestions.map { it to it }) { viewModel.selectSuggestedDisplayName(it) }
                }
            }
            BgTextField(
                email,
                { viewModel.onEmailChanged(it) },
                stringResource(Res.string.account_field_email),
                Modifier.semantics { contentType = ContentType.EmailAddress }
            )
            BgTextField(
                password,
                { viewModel.onPasswordChanged(it) },
                stringResource(Res.string.account_label_password),
                Modifier.semantics { contentType = if (isCreating) ContentType.NewPassword else ContentType.Password },
                isPassword = true
            )

            val isNameReady = !isCreating ||
                (!isCheckingName && name.trim().length >= 2 && nameStatus?.isAvailable != false)
            BgButton(
                text = stringResource(
                    when {
                        isBusy -> Res.string.common_working
                        isCreating -> Res.string.account_tab_create
                        else -> Res.string.account_tab_sign_in
                    }
                ),
                onClick = { if (isCreating) viewModel.signUpWithEmail() else viewModel.signInWithEmail() },
                style = BgButtonStyle.SECONDARY,
                enabled = !isBusy && isNameReady,
                modifier = Modifier.fillMaxWidth()
            )
            if (!isCreating) {
                BgButton(
                    stringResource(Res.string.account_btn_forgot_password),
                    onForgotPassword,
                    Modifier.align(Alignment.CenterHorizontally),
                    BgButtonStyle.QUIET,
                    enabled = !isBusy
                )
            }
        }
    }
}
