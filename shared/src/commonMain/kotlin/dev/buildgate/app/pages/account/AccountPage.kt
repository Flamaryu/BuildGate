package dev.buildgate.app.pages.account

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.enrollment.model.EnrollmentStatus
import dev.buildgate.app.entities.enrollment.repository.EnrollmentRepository
import dev.buildgate.app.entities.testerprofile.model.KarmaEntry
import dev.buildgate.app.entities.testerprofile.model.KarmaReason
import dev.buildgate.app.features.auth.AuthUiEvent
import dev.buildgate.app.features.auth.AuthViewModel
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgAvatar
import dev.buildgate.app.shared.designsystem.BgButtonTone
import dev.buildgate.app.shared.designsystem.BgCard
import dev.buildgate.app.shared.designsystem.BgChunkyButton
import dev.buildgate.app.shared.designsystem.BgGradients
import dev.buildgate.app.shared.notifications.DailyQueueReminderPreferences
import dev.buildgate.app.shared.notifications.sendTestDailyQueueReminder
import dev.buildgate.app.shared.notifications.supportsLocalReminders
import dev.buildgate.app.shared.platform.PlatformVerifier
import dev.buildgate.app.shared.theme.BuildGateThemeMode
import dev.buildgate.app.shared.theme.BuildGateThemePreferences
import dev.buildgate.app.shared.time.BuildGateClock
import dev.buildgate.app.widgets.devicetable.DeviceMetadataTable
import dev.buildgate.app.widgets.karma.KarmaExplainerSheet
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountPage(
    viewModel: AuthViewModel,
    onOpenDeveloperProfile: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val session by viewModel.sessionState.collectAsState()
    val karmaLedger by viewModel.karmaLedger.collectAsState()
    val emailInput by viewModel.emailInput.collectAsState()
    val usernameInput by viewModel.usernameInput.collectAsState()
    val passwordInput by viewModel.passwordInput.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()
    val displayNameStatus by viewModel.displayNameStatus.collectAsState()
    val isCheckingDisplayName by viewModel.isCheckingDisplayName.collectAsState()
    val themeMode by BuildGateThemePreferences.themeMode.collectAsState()
    val selectedLanguage by dev.buildgate.app.shared.i18n.BuildGateLanguagePreferences.selectedLanguage.collectAsState()
    val remindersEnabled by DailyQueueReminderPreferences.enabled.collectAsState()
    val scope = rememberCoroutineScope()
    val enrollmentRepo: EnrollmentRepository = koinInject()
    val authRepo: dev.buildgate.app.entities.auth.repository.AuthRepository = koinInject()
    val platformVerifier: PlatformVerifier = koinInject()
    val activeUserId = session.user?.id ?: if (session.isDemoMode) "tester_1" else ""
    val enrollmentsFlow = remember(activeUserId) { enrollmentRepo.getEnrollmentsForTester(activeUserId) }
    val userEnrollments by enrollmentsFlow.collectAsState(initial = emptyList())
    val activeTestsCount = userEnrollments.count { it.status == EnrollmentStatus.ACTIVE }
    val totalVerifiedDays = userEnrollments.sumOf { it.verifiedDaysCount }
    val todayUtc = BuildGateClock.todayUtcDate()
    val pendingTodayCount = userEnrollments.count {
        it.status == EnrollmentStatus.ACTIVE && it.lastVerifiedUtcDate != todayUtc && it.currentStreak < 14
    }
    var isCreateAccountMode by remember { mutableStateOf(false) }
    var showKarmaSheet by remember { mutableStateOf(false) }
    var showUsageDisclosure by remember { mutableStateOf(false) }
    var showForgotPasswordDialog by remember { mutableStateOf(false) }
    var forgotPasswordEmail by remember { mutableStateOf("") }
    var showEditHandleDialog by remember { mutableStateOf(false) }
    var editHandleInput by remember { mutableStateOf("") }
    var editHandleStatus by remember { mutableStateOf<dev.buildgate.app.entities.auth.repository.DisplayNameAvailability?>(null) }
    var isCheckingEditHandle by remember { mutableStateOf(false) }
    var showChangeEmailDialog by remember { mutableStateOf(false) }
    var changeEmailInput by remember { mutableStateOf("") }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var newPasswordInput by remember { mutableStateOf("") }
    var confirmPasswordInput by remember { mutableStateOf("") }
    var deleteDialogStep by remember { mutableStateOf(0) } // 0 = closed, 1 = warning, 2 = type DELETE
    var deleteConfirmInput by remember { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(session.isPasswordRecoveryPending) {
        if (session.isPasswordRecoveryPending) {
            newPasswordInput = ""
            confirmPasswordInput = ""
            showChangePasswordDialog = true
        }
    }

    LaunchedEffect(showEditHandleDialog, editHandleInput) {
        if (!showEditHandleDialog) return@LaunchedEffect
        val trimmed = editHandleInput.trim()
        val currentName = session.profile?.username?.trim().orEmpty()
        if (trimmed.isBlank() || trimmed.equals(currentName, ignoreCase = true)) {
            editHandleStatus = null
            isCheckingEditHandle = false
            return@LaunchedEffect
        }
        if (trimmed.length < 2) {
            editHandleStatus = dev.buildgate.app.entities.auth.repository.DisplayNameAvailability(
                query = trimmed,
                isAvailable = false,
                errorMessage = "Handle must be at least 2 characters."
            )
            isCheckingEditHandle = false
            return@LaunchedEffect
        }
        isCheckingEditHandle = true
        kotlinx.coroutines.delay(350L)
        editHandleStatus = viewModel.checkHandleAvailability(trimmed)
        isCheckingEditHandle = false
    }

    if (showForgotPasswordDialog) {
        AlertDialog(
            onDismissRequest = { if (!isBusy) showForgotPasswordDialog = false },
            title = { Text(stringResource(Res.string.account_reset_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(Res.string.account_reset_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = forgotPasswordEmail,
                        onValueChange = { forgotPasswordEmail = it },
                        label = { Text(stringResource(Res.string.account_field_email)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.sendPasswordResetEmail(
                            email = forgotPasswordEmail,
                            isAndroid = platformVerifier.supportsDeviceVerification
                        )
                        showForgotPasswordDialog = false
                    },
                    enabled = !isBusy && forgotPasswordEmail.trim().contains("@")
                ) {
                    Text(if (isBusy) stringResource(Res.string.common_sending) else stringResource(Res.string.account_reset_btn))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showForgotPasswordDialog = false },
                    enabled = !isBusy
                ) { Text(stringResource(Res.string.common_cancel)) }
            }
        )
    }

    if (showEditHandleDialog) {
        val currentName = session.profile?.username?.trim().orEmpty()
        val trimmed = editHandleInput.trim()
        val canSaveHandle = !isBusy && !isCheckingEditHandle &&
            trimmed.length in 2..32 &&
            !trimmed.equals(currentName, ignoreCase = true) &&
            (editHandleStatus?.isAvailable != false)
        AlertDialog(
            onDismissRequest = { if (!isBusy) showEditHandleDialog = false },
            title = { Text(stringResource(Res.string.account_handle_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(Res.string.account_handle_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = editHandleInput,
                        onValueChange = { editHandleInput = it.take(32) },
                        label = { Text(stringResource(Res.string.account_handle_field)) },
                        prefix = { Text("@") },
                        singleLine = true,
                        isError = editHandleStatus != null && !editHandleStatus!!.isAvailable,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    if (isCheckingEditHandle) {
                        Text(
                            text = stringResource(Res.string.account_handle_checking),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        editHandleStatus?.let { st ->
                            if (st.isAvailable) {
                                Text(
                                    text = stringResource(Res.string.account_handle_available, st.query),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            } else {
                                Text(
                                    text = st.errorMessage ?: stringResource(Res.string.account_handle_taken, st.query),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                                if (st.suggestions.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        st.suggestions.forEach { sug ->
                                            FilterChip(
                                                selected = false,
                                                onClick = { editHandleInput = sug },
                                                label = { Text("@$sug") }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateDisplayName(trimmed) {
                            showEditHandleDialog = false
                        }
                    },
                    enabled = canSaveHandle
                ) {
                    Text(if (isBusy) stringResource(Res.string.common_saving) else stringResource(Res.string.account_handle_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEditHandleDialog = false },
                    enabled = !isBusy
                ) { Text(stringResource(Res.string.common_cancel)) }
            }
        )
    }

    if (showChangeEmailDialog) {
        val currentEmail = session.user?.email.orEmpty()
        val trimmed = changeEmailInput.trim()
        val canSaveEmail = !isBusy && trimmed.contains("@") && !trimmed.equals(currentEmail, ignoreCase = true)
        AlertDialog(
            onDismissRequest = { if (!isBusy) showChangeEmailDialog = false },
            title = { Text(stringResource(Res.string.account_email_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(Res.string.account_email_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = changeEmailInput,
                        onValueChange = { changeEmailInput = it },
                        label = { Text(stringResource(Res.string.account_email_field)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateEmail(trimmed) {
                            showChangeEmailDialog = false
                        }
                    },
                    enabled = canSaveEmail
                ) {
                    Text(if (isBusy) stringResource(Res.string.common_sending) else stringResource(Res.string.account_email_btn))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showChangeEmailDialog = false },
                    enabled = !isBusy
                ) { Text(stringResource(Res.string.common_cancel)) }
            }
        )
    }

    if (showChangePasswordDialog) {
        val passwordsMatch = newPasswordInput.length >= 6 && newPasswordInput == confirmPasswordInput
        AlertDialog(
            onDismissRequest = {
                if (!isBusy) {
                    showChangePasswordDialog = false
                    viewModel.dismissPasswordRecoveryPrompt()
                }
            },
            title = {
                Text(
                    text = if (session.isPasswordRecoveryPending) stringResource(Res.string.account_pw_title_recovery) else stringResource(Res.string.account_pw_title_change),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (session.isPasswordRecoveryPending) {
                            stringResource(Res.string.account_pw_body_recovery)
                        } else {
                            stringResource(Res.string.account_pw_body_change)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newPasswordInput,
                        onValueChange = { newPasswordInput = it },
                        label = { Text(stringResource(Res.string.account_pw_field_new)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentType = ContentType.NewPassword },
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = confirmPasswordInput,
                        onValueChange = { confirmPasswordInput = it },
                        label = { Text(stringResource(Res.string.account_pw_field_confirm)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        isError = confirmPasswordInput.isNotEmpty() && newPasswordInput != confirmPasswordInput,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    if (confirmPasswordInput.isNotEmpty() && newPasswordInput != confirmPasswordInput) {
                        Text(
                            text = stringResource(Res.string.account_pw_mismatch),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updatePassword(newPasswordInput) {
                            newPasswordInput = ""
                            confirmPasswordInput = ""
                            showChangePasswordDialog = false
                        }
                    },
                    enabled = !isBusy && passwordsMatch
                ) {
                    Text(if (isBusy) stringResource(Res.string.common_saving) else stringResource(Res.string.account_pw_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showChangePasswordDialog = false
                        viewModel.dismissPasswordRecoveryPrompt()
                    },
                    enabled = !isBusy
                ) { Text(stringResource(Res.string.common_cancel)) }
            }
        )
    }

    if (showKarmaSheet) {
        KarmaExplainerSheet(
            currentKarma = session.profile?.karmaPoints ?: 50,
            onDismiss = { showKarmaSheet = false }
        )
    }

    if (showUsageDisclosure) {
        AlertDialog(
            onDismissRequest = { showUsageDisclosure = false },
            title = { Text(stringResource(Res.string.usage_disclosure_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(Res.string.account_usage_body),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = stringResource(Res.string.account_usage_never),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUsageDisclosure = false
                        platformVerifier.requestUsageStatsPermission()
                    }
                ) { Text(stringResource(Res.string.usage_disclosure_continue)) }
            },
            dismissButton = {
                TextButton(onClick = { showUsageDisclosure = false }) { Text(stringResource(Res.string.common_not_now)) }
            }
        )
    }

    if (deleteDialogStep == 1) {
        AlertDialog(
            onDismissRequest = { deleteDialogStep = 0 },
            title = {
                Text(
                    text = stringResource(Res.string.account_delete_step1_title),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(Res.string.account_delete_step1_body),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = stringResource(Res.string.account_delete_step1_bullets),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleteConfirmInput = ""
                        deleteDialogStep = 2
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(Res.string.account_delete_step1_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteDialogStep = 0 }) {
                    Text(stringResource(Res.string.common_cancel))
                }
            }
        )
    } else if (deleteDialogStep == 2) {
        val isConfirmed = deleteConfirmInput.trim() == "DELETE"
        AlertDialog(
            onDismissRequest = {
                deleteDialogStep = 0
                deleteConfirmInput = ""
            },
            title = {
                Text(
                    text = stringResource(Res.string.account_delete_step2_title),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(Res.string.account_delete_step2_body, session.user?.email.orEmpty()),
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = deleteConfirmInput,
                        onValueChange = { deleteConfirmInput = it },
                        label = { Text(stringResource(Res.string.account_delete_step2_field)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleteDialogStep = 0
                        deleteConfirmInput = ""
                        viewModel.deleteAccount()
                    },
                    enabled = isConfirmed && !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(if (isBusy) stringResource(Res.string.account_delete_deleting) else stringResource(Res.string.account_delete_confirm_btn))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        deleteDialogStep = 0
                        deleteConfirmInput = ""
                    }
                ) {
                    Text(stringResource(Res.string.common_cancel))
                }
            }
        )
    }

    LaunchedEffect(Unit) {
        viewModel.eventFlow.collect { event ->
            when (event) {
                is AuthUiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(Res.string.account_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (session.isDemoMode) {
                                stringResource(Res.string.account_sub_demo)
                            } else {
                                stringResource(Res.string.account_sub_live)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (platformVerifier.supportsDeviceVerification) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(Res.string.account_web_hub_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = stringResource(Res.string.account_web_hub_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        platformVerifier.copyToClipboard("Web Dev Hub URL", "https://buildgatehub.com/hub")
                                        scope.launch {
                                            snackbarHostState.showSnackbar(getString(Res.string.packet_copied_hub_url))
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(stringResource(Res.string.common_copy_link), maxLines = 1, softWrap = false)
                                }
                                Button(
                                    onClick = {
                                        scope.launch {
                                            val handoffUrl = authRepo.createWebHubHandoffUrl("https://buildgatehub.com/hub")
                                            platformVerifier.openExternalUrl(handoffUrl)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(stringResource(Res.string.common_open_hub), maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.account_appearance_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            BuildGateThemeMode.entries.chunked(2).forEach { rowModes ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowModes.forEach { mode ->
                                        FilterChip(
                                            selected = themeMode == mode,
                                            onClick = { BuildGateThemePreferences.setThemeMode(mode) },
                                            label = { Text("${mode.icon} ${mode.label}") },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                var languageMenuExpanded by remember { mutableStateOf(false) }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stringResource(Res.string.account_language_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(Res.string.account_language_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box {
                            OutlinedButton(
                                onClick = { languageMenuExpanded = true },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = "${selectedLanguage.flag} ${selectedLanguage.nativeLabel} ▾",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            DropdownMenu(
                                expanded = languageMenuExpanded,
                                onDismissRequest = { languageMenuExpanded = false }
                            ) {
                                dev.buildgate.app.shared.i18n.BuildGateLanguage.entries.forEach { lang ->
                                    val isSelected = selectedLanguage == lang
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "${lang.flag} ${lang.nativeLabel}" + if (isSelected) "  ✓" else "",
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        onClick = {
                                            languageMenuExpanded = false
                                            dev.buildgate.app.shared.i18n.BuildGateLanguagePreferences.setLanguage(lang)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (supportsLocalReminders) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(Res.string.account_reminders_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = stringResource(Res.string.account_reminders_body, pendingTodayCount),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = remindersEnabled,
                                    onCheckedChange = { DailyQueueReminderPreferences.setEnabled(it) }
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val sent = sendTestDailyQueueReminder(pendingTodayCount, emptyList())
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (sent) getString(Res.string.account_reminders_test_sent)
                                            else getString(Res.string.account_reminders_enable_hint)
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(stringResource(Res.string.account_reminders_btn_test))
                            }
                        }
                    }
                }
            }

            if (session.isLoggedIn && session.profile != null) {
                val profile = session.profile!!
                item {
                    BgCard(
                        modifier = Modifier.fillMaxWidth(),
                        accentBrush = BgGradients.heroPrimary
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BgAvatar(
                                    handle = profile.username,
                                    avatarUrl = profile.avatarUrl,
                                    size = 64.dp,
                                    onClick = { onOpenDeveloperProfile(profile.username) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "@${profile.username}",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = session.user?.email.orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = { viewModel.signOut() },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(stringResource(Res.string.account_btn_sign_out))
                                }
                            }

                            BgChunkyButton(
                                text = stringResource(Res.string.account_btn_view_profile),
                                tone = BgButtonTone.PRIMARY,
                                onClick = { onOpenDeveloperProfile(profile.username) },
                                modifier = Modifier.fillMaxWidth()
                            )

                            HorizontalDivider()

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StatPill(
                                        label = stringResource(Res.string.account_stat_karma),
                                        value = "${profile.karmaPoints}",
                                        subtitle = stringResource(Res.string.account_stat_karma_sub),
                                        onClick = { showKarmaSheet = true },
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatPill(
                                        label = stringResource(Res.string.account_stat_trust),
                                        value = "${profile.trustedScore}",
                                        subtitle = stringResource(Res.string.account_stat_trust_sub),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StatPill(
                                        label = stringResource(Res.string.account_stat_active_tests),
                                        value = "$activeTestsCount",
                                        subtitle = if (totalVerifiedDays == 1) stringResource(Res.string.account_stat_verified_one) else stringResource(Res.string.account_stat_verified_many, totalVerifiedDays),
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatPill(
                                        label = stringResource(Res.string.account_stat_finishes),
                                        value = "${profile.completedCampaignsCount}",
                                        subtitle = stringResource(Res.string.account_stat_finishes_sub),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                if (profile.registeredDevices.isNotEmpty()) {
                    item {
                        DeviceMetadataTable(metadata = profile.registeredDevices.first())
                    }
                }

                // Account & Security Card: Change Handle, Email, Password, Link Google & Digests (collapsible)
                item {
                    var accountSettingsExpanded by remember { mutableStateOf(false) }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { accountSettingsExpanded = !accountSettingsExpanded },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = stringResource(Res.string.account_security_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = stringResource(Res.string.account_security_sub),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = { accountSettingsExpanded = !accountSettingsExpanded },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = if (accountSettingsExpanded) {
                                            stringResource(Res.string.ledger_btn_hide)
                                        } else {
                                            stringResource(Res.string.ledger_btn_show)
                                        },
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            if (accountSettingsExpanded) {
                                HorizontalDivider()

                                // 1. Public Handle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(Res.string.account_label_public_handle),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "@${profile.username}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        editHandleInput = profile.username
                                        editHandleStatus = null
                                        showEditHandleDialog = true
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(stringResource(Res.string.common_edit), maxLines = 1, softWrap = false)
                                }
                            }

                            HorizontalDivider()

                            // 2. Login Email
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(Res.string.account_label_login_email),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = session.user?.email.orEmpty().ifBlank { profile.googleEmail },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        changeEmailInput = session.user?.email.orEmpty()
                                        showChangeEmailDialog = true
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(stringResource(Res.string.common_change), maxLines = 1, softWrap = false)
                                }
                            }

                            HorizontalDivider()

                            // 3. Password
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(Res.string.account_label_password),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (session.user?.hasEmailProvider == true) stringResource(Res.string.account_password_enabled) else stringResource(Res.string.account_password_add),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        newPasswordInput = ""
                                        confirmPasswordInput = ""
                                        showChangePasswordDialog = true
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        if (session.user?.hasEmailProvider == true) stringResource(Res.string.common_change) else stringResource(Res.string.common_set),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            HorizontalDivider()

                            // 4. Google Sign-In Linking
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(Res.string.account_label_google_signin),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (session.user?.isGoogleLinked == true) stringResource(Res.string.account_google_connected) else stringResource(Res.string.account_google_not_linked),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (session.user?.isGoogleLinked == true) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (session.user?.isGoogleLinked != true) {
                                    Button(
                                        onClick = { viewModel.linkGoogleAccount() },
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(stringResource(Res.string.account_btn_link_google), maxLines = 1, softWrap = false)
                                    }
                                }
                            }

                            HorizontalDivider()

                            // 5. Daily Community Launch Digest (6:00 PM local)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(Res.string.account_community_launches_title),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(Res.string.account_community_launches_sub),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = profile.notifyCommunityLaunches,
                                    onCheckedChange = { viewModel.updateCommunityLaunchAlerts(it) }
                                )
                            }

                            HorizontalDivider()

                            // 6. Daily New Apps Looking for Testers Digest (11:00 AM local)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(Res.string.account_new_apps_digest_title),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(Res.string.account_new_apps_digest_sub),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = profile.notifyNewAppsDigest,
                                    onCheckedChange = { viewModel.updateNewAppsDigestAlerts(it) }
                                )
                            }
                            }
                        }
                    }
                }

                item {
                    KarmaLedgerCard(
                        karmaLedger = karmaLedger,
                        onOpenKarmaInfo = { showKarmaSheet = true }
                    )
                }
            } else {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilterChip(
                                    selected = !isCreateAccountMode,
                                    onClick = { isCreateAccountMode = false },
                                    label = { Text(stringResource(Res.string.account_tab_sign_in)) }
                                )
                                FilterChip(
                                    selected = isCreateAccountMode,
                                    onClick = { isCreateAccountMode = true },
                                    label = { Text(stringResource(Res.string.account_tab_create)) }
                                )
                            }

                            Text(
                                text = if (isCreateAccountMode) stringResource(Res.string.account_header_create) else stringResource(Res.string.account_header_signin),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(Res.string.account_google_email_tip),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Button(
                                onClick = { viewModel.signInWithGoogle() },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(stringResource(Res.string.account_btn_continue_google))
                            }

                            HorizontalDivider()

                            if (isCreateAccountMode) {
                                OutlinedTextField(
                                    value = usernameInput,
                                    onValueChange = { viewModel.onUsernameChanged(it) },
                                    label = { Text(stringResource(Res.string.account_field_display_name)) },
                                    placeholder = { Text(stringResource(Res.string.account_field_display_name_hint)) },
                                    singleLine = true,
                                    isError = displayNameStatus != null && !displayNameStatus!!.isAvailable,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )

                                if (isCheckingDisplayName) {
                                    Text(
                                        text = stringResource(Res.string.account_checking_name),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    displayNameStatus?.let { status ->
                                        if (status.isAvailable) {
                                            Text(
                                                text = stringResource(Res.string.account_name_available, status.query),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.tertiary
                                            )
                                        } else {
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = status.errorMessage
                                                        ?: stringResource(Res.string.account_name_taken, status.query),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                                if (status.suggestions.isNotEmpty()) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .horizontalScroll(rememberScrollState()),
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        status.suggestions.forEach { suggestion ->
                                                            FilterChip(
                                                                selected = false,
                                                                onClick = { viewModel.selectSuggestedDisplayName(suggestion) },
                                                                label = { Text("✨ $suggestion") }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = emailInput,
                                onValueChange = { viewModel.onEmailChanged(it) },
                                label = { Text(stringResource(Res.string.account_field_email)) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { contentType = ContentType.EmailAddress },
                                shape = RoundedCornerShape(12.dp)
                            )

                            OutlinedTextField(
                                value = passwordInput,
                                onValueChange = { viewModel.onPasswordChanged(it) },
                                label = { Text(stringResource(Res.string.account_label_password)) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics {
                                        contentType = if (isCreateAccountMode) ContentType.NewPassword else ContentType.Password
                                    },
                                shape = RoundedCornerShape(12.dp)
                            )

                            if (!isCreateAccountMode) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = {
                                            forgotPasswordEmail = emailInput
                                            showForgotPasswordDialog = true
                                        },
                                        enabled = !isBusy
                                    ) {
                                        Text(stringResource(Res.string.account_btn_forgot_password))
                                    }
                                }
                            }

                            val canSubmitCreate = !isCreateAccountMode ||
                                (!isCheckingDisplayName && usernameInput.trim().length >= 2 && (displayNameStatus?.isAvailable != false))

                            Button(
                                onClick = {
                                    if (isCreateAccountMode) viewModel.signUpWithEmail()
                                    else viewModel.signInWithEmail()
                                },
                                enabled = !isBusy && canSubmitCreate,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    when {
                                        isBusy -> stringResource(Res.string.common_working)
                                        isCreateAccountMode -> stringResource(Res.string.account_tab_create)
                                        else -> stringResource(Res.string.account_tab_sign_in)
                                    }
                                )
                            }

                            TextButton(
                                onClick = { isCreateAccountMode = !isCreateAccountMode },
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Text(
                                    if (isCreateAccountMode) stringResource(Res.string.account_switch_to_signin)
                                    else stringResource(Res.string.account_switch_to_create)
                                )
                            }
                        }
                    }
                }
            }

            // Legal, Privacy Policy & Danger Zone (always accessible in Account tab)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.account_privacy_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(Res.string.account_privacy_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { platformVerifier.openExternalUrl("https://buildgatehub.com/privacy") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(Res.string.account_privacy_btn))
                        }

                        if (platformVerifier.supportsDeviceVerification) {
                            HorizontalDivider()
                            val usageGranted = platformVerifier.hasUsageStatsPermission()
                            val overlayGranted = platformVerifier.canDrawOverlays()
                            Text(
                                text = stringResource(Res.string.account_perms_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(Res.string.account_perms_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (usageGranted) stringResource(Res.string.account_perm_usage_on) else stringResource(Res.string.account_perm_usage_off),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (usageGranted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(
                                    onClick = {
                                        if (usageGranted) platformVerifier.requestUsageStatsPermission()
                                        else showUsageDisclosure = true
                                    }
                                ) {
                                    Text(if (usageGranted) stringResource(Res.string.account_perm_manage) else stringResource(Res.string.checkin_btn_enable))
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (overlayGranted) stringResource(Res.string.account_perm_overlay_on) else stringResource(Res.string.account_perm_overlay_off),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (overlayGranted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(onClick = { platformVerifier.requestOverlayPermission() }) {
                                    Text(if (overlayGranted) stringResource(Res.string.account_perm_manage) else stringResource(Res.string.checkin_btn_enable))
                                }
                            }
                        }

                        if (session.isLoggedIn) {
                            HorizontalDivider()
                            Text(
                                text = stringResource(Res.string.account_danger_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = stringResource(Res.string.account_danger_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = { deleteDialogStep = 1 },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text(stringResource(Res.string.account_danger_btn))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatPill(
    label: String,
    value: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                )
            }
        }
    }
}

private enum class KarmaSourceGroup(val icon: String, val title: String) {
    DAILY_CHECKINS("🧪", "Daily Check-Ins"),
    DEEPLINK_PROOF("🔗", "Deep-Link Proof Bonuses"),
    BUG_BOUNTIES("🐞", "Bug Bounties & Early Upgrades"),
    CAMPAIGN_FINISHES("🏁", "Campaign Finishes"),
    BOOSTS_SPENT("🚀", "Boosts & Grace Shields"),
    WELCOME_BONUSES("🎁", "Welcome & Account Bonuses"),
    PENALTIES("⚠️", "Penalties & Adjustments");

    companion object {
        fun fromReason(reason: KarmaReason): KarmaSourceGroup = when (reason) {
            KarmaReason.DAILY_VERIFICATION -> DAILY_CHECKINS
            KarmaReason.DEEPLINK_VERIFIED_BONUS -> DEEPLINK_PROOF
            KarmaReason.TRIAGED_BUG_BOUNTY,
            KarmaReason.EARLY_UPGRADER_BONUS -> BUG_BOUNTIES
            KarmaReason.DAY_14_COMPLETION_BONUS,
            KarmaReason.GRADUATION_COMPLETION_BONUS -> CAMPAIGN_FINISHES
            KarmaReason.FEATURED_SPOTLIGHT_SPEND,
            KarmaReason.PRIORITY_BOUNTY_POOL_SPEND,
            KarmaReason.BUILD_RETEST_PING_SPEND,
            KarmaReason.VETERAN_WAVE_SPEND,
            KarmaReason.EXTRA_GRACE_SHIELD_SPEND -> BOOSTS_SPENT
            KarmaReason.SIGNUP_WELCOME -> WELCOME_BONUSES
            KarmaReason.EARLY_UNINSTALL_PENALTY,
            KarmaReason.SPAM_REPORT_PENALTY,
            KarmaReason.GHOST_ENROLLMENT_TIMEOUT,
            KarmaReason.EARLY_UNENROLL_PENALTY,
            KarmaReason.INACTIVE_DROPOUT_PENALTY -> PENALTIES
        }
    }
}

@Composable
private fun KarmaLedgerCard(
    karmaLedger: List<KarmaEntry>,
    onOpenKarmaInfo: () -> Unit
) {
    var isExpanded by remember { mutableStateOf(false) }
    var groupBySource by remember { mutableStateOf(true) }
    var expandedSources by remember { mutableStateOf<Set<KarmaSourceGroup>>(emptySet()) }
    var expandedFullGroups by remember { mutableStateOf<Set<KarmaSourceGroup>>(emptySet()) }
    var recentVisibleCount by remember { mutableStateOf(10) }

    val totalEarned = remember(karmaLedger) { karmaLedger.filter { it.delta > 0 }.sumOf { it.delta } }
    val totalSpent = remember(karmaLedger) { karmaLedger.filter { it.delta < 0 }.sumOf { -it.delta } }
    val grouped = remember(karmaLedger) {
        val map = karmaLedger.groupBy { KarmaSourceGroup.fromReason(it.reason) }
        KarmaSourceGroup.entries.mapNotNull { source ->
            val items = map[source]
            if (items.isNullOrEmpty()) null else source to items
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isExpanded = !isExpanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(Res.string.ledger_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val entryWord = if (karmaLedger.size == 1) stringResource(Res.string.ledger_entry_singular) else stringResource(Res.string.ledger_entry_plural)
                    val spentSuffix = if (totalSpent > 0) stringResource(Res.string.ledger_summary_spent, totalSpent) else ""
                    Text(
                        text = if (karmaLedger.isEmpty()) {
                            stringResource(Res.string.ledger_empty_summary)
                        } else {
                            stringResource(Res.string.ledger_summary_earned, karmaLedger.size, entryWord, totalEarned) + spentSuffix
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = { isExpanded = !isExpanded },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = if (isExpanded) stringResource(Res.string.ledger_btn_hide) else stringResource(Res.string.ledger_btn_show),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (isExpanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = groupBySource,
                            onClick = { groupBySource = true },
                            label = { Text(stringResource(Res.string.ledger_tab_by_source), maxLines = 1, softWrap = false) }
                        )
                        FilterChip(
                            selected = !groupBySource,
                            onClick = { groupBySource = false },
                            label = { Text(stringResource(Res.string.ledger_tab_recent), maxLines = 1, softWrap = false) }
                        )
                    }
                    TextButton(onClick = onOpenKarmaInfo) {
                        Text(stringResource(Res.string.common_how_it_works), maxLines = 1, softWrap = false)
                    }
                }

                if (karmaLedger.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.ledger_empty_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (groupBySource) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        grouped.forEach { (source, entries) ->
                            val netDelta = entries.sumOf { it.delta }
                            val isGroupOpen = source in expandedSources
                            val showAllInGroup = source in expandedFullGroups
                            val displayedEntries = if (showAllInGroup) entries else entries.take(10)
                            val sourceTitle = when (source) {
                                KarmaSourceGroup.DAILY_CHECKINS -> stringResource(Res.string.ledger_source_daily)
                                KarmaSourceGroup.DEEPLINK_PROOF -> stringResource(Res.string.ledger_source_deeplink)
                                KarmaSourceGroup.BUG_BOUNTIES -> stringResource(Res.string.ledger_source_bounties)
                                KarmaSourceGroup.CAMPAIGN_FINISHES -> stringResource(Res.string.ledger_source_finishes)
                                KarmaSourceGroup.BOOSTS_SPENT -> stringResource(Res.string.ledger_source_boosts)
                                KarmaSourceGroup.WELCOME_BONUSES -> stringResource(Res.string.ledger_source_welcome)
                                KarmaSourceGroup.PENALTIES -> stringResource(Res.string.ledger_source_penalties)
                            }
                            val groupEntryWord = if (entries.size == 1) stringResource(Res.string.ledger_entry_singular) else stringResource(Res.string.ledger_entry_plural)
                            val groupTapHint = if (isGroupOpen) stringResource(Res.string.ledger_tap_collapse) else stringResource(Res.string.ledger_tap_view)

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            expandedSources = if (isGroupOpen) {
                                                expandedSources - source
                                            } else {
                                                expandedSources + source
                                            }
                                        },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${source.icon} $sourceTitle",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = stringResource(Res.string.ledger_group_sub, entries.size, groupEntryWord, groupTapHint),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = if (netDelta >= 0) "+$netDelta ⚡" else "$netDelta ⚡",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (netDelta >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }

                                if (isGroupOpen) {
                                    HorizontalDivider()
                                    displayedEntries.forEach { entry ->
                                        KarmaLedgerRow(entry = entry)
                                    }
                                    if (!showAllInGroup && entries.size > 10) {
                                        TextButton(
                                            onClick = { expandedFullGroups = expandedFullGroups + source },
                                            modifier = Modifier.align(Alignment.CenterHorizontally)
                                        ) {
                                            Text(stringResource(Res.string.ledger_show_all, entries.size))
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        karmaLedger.take(recentVisibleCount).forEach { entry ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                KarmaLedgerRow(entry = entry)
                            }
                        }
                        if (karmaLedger.size > recentVisibleCount) {
                            OutlinedButton(
                                onClick = { recentVisibleCount += 10 },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(stringResource(Res.string.ledger_show_more, karmaLedger.size - recentVisibleCount))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KarmaLedgerRow(entry: KarmaEntry) {
    val dateLabel = entry.createdAtIso.take(10).takeIf { it.length == 10 }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.note.ifBlank { entry.reason.name.replace("_", " ") },
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
            if (dateLabel != null) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = if (entry.delta >= 0) "+${entry.delta} ⚡" else "${entry.delta} ⚡",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = if (entry.delta >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            maxLines = 1,
            softWrap = false
        )
    }
}
