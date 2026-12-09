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
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountPage(
    viewModel: AuthViewModel,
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
            title = { Text("🔑 Reset Password", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter the email address on your BuildGate account and we'll send you a password reset link.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = forgotPasswordEmail,
                        onValueChange = { forgotPasswordEmail = it },
                        label = { Text("Email Address") },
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
                    Text(if (isBusy) "Sending..." else "Send Reset Link")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showForgotPasswordDialog = false },
                    enabled = !isBusy
                ) { Text("Cancel") }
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
            title = { Text("✏️ Change Public Handle", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Your public handle is shown on Developer Rosters, bug reports, and replies (your email stays private).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = editHandleInput,
                        onValueChange = { editHandleInput = it.take(32) },
                        label = { Text("New Handle") },
                        prefix = { Text("@") },
                        singleLine = true,
                        isError = editHandleStatus != null && !editHandleStatus!!.isAvailable,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    if (isCheckingEditHandle) {
                        Text(
                            text = "⏳ Checking availability...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        editHandleStatus?.let { st ->
                            if (st.isAvailable) {
                                Text(
                                    text = "✅ @${st.query} is available!",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            } else {
                                Text(
                                    text = st.errorMessage ?: "❌ @${st.query} is already taken.",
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
                    Text(if (isBusy) "Saving..." else "Save Handle")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEditHandleDialog = false },
                    enabled = !isBusy
                ) { Text("Cancel") }
            }
        )
    }

    if (showChangeEmailDialog) {
        val currentEmail = session.user?.email.orEmpty()
        val trimmed = changeEmailInput.trim()
        val canSaveEmail = !isBusy && trimmed.contains("@") && !trimmed.equals(currentEmail, ignoreCase = true)
        AlertDialog(
            onDismissRequest = { if (!isBusy) showChangeEmailDialog = false },
            title = { Text("📧 Change Login Email", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "We'll send a confirmation link to your new email address. Click that link to finish switching your login email.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = changeEmailInput,
                        onValueChange = { changeEmailInput = it },
                        label = { Text("New Email Address") },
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
                    Text(if (isBusy) "Sending..." else "Send Confirmation")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showChangeEmailDialog = false },
                    enabled = !isBusy
                ) { Text("Cancel") }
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
                    text = if (session.isPasswordRecoveryPending) "🔑 Set New Password" else "🔐 Change / Set Password",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (session.isPasswordRecoveryPending) {
                            "Choose a new password (at least 6 characters) to finish resetting your account."
                        } else {
                            "Update your password, or set one if you signed up with Google so you can also sign in with email & password."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newPasswordInput,
                        onValueChange = { newPasswordInput = it },
                        label = { Text("New Password (6+ chars)") },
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
                        label = { Text("Confirm New Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        isError = confirmPasswordInput.isNotEmpty() && newPasswordInput != confirmPasswordInput,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    if (confirmPasswordInput.isNotEmpty() && newPasswordInput != confirmPasswordInput) {
                        Text(
                            text = "Passwords do not match.",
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
                    Text(if (isBusy) "Saving..." else "Save Password")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showChangePasswordDialog = false
                        viewModel.dismissPasswordRecoveryPrompt()
                    },
                    enabled = !isBusy
                ) { Text("Cancel") }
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
            title = { Text("🛡️ Usage Access Disclosure", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "BuildGate optionally uses Android Usage Access (PACKAGE_USAGE_STATS) ONLY while an active 60-second QA timer is running to confirm the tested app stays in the foreground.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "BuildGate never reads messages, browsing history, or uploads unrelated apps. You can turn it off anytime from here or Android Settings.",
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
                ) { Text("Continue to Settings") }
            },
            dismissButton = {
                TextButton(onClick = { showUsageDisclosure = false }) { Text("Not Now") }
            }
        )
    }

    if (deleteDialogStep == 1) {
        AlertDialog(
            onDismissRequest = { deleteDialogStep = 0 },
            title = {
                Text(
                    text = "⚠️ Delete Account? (Step 1 of 2)",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "This action is permanent and cannot be undone. Deleting your BuildGate account immediately erases:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "• Your login credentials, profile handle, and Karma ledger\n• Your published app campaigns & QA missions\n• Your active/completed 14-day enrollments & streak history\n• Your submitted bug reports",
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
                    Text("Continue to Final Confirmation")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteDialogStep = 0 }) {
                    Text("Cancel")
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
                    text = "Final Confirmation (Step 2 of 2)",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Type DELETE in all caps below to permanently erase your account (${session.user?.email.orEmpty()}).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = deleteConfirmInput,
                        onValueChange = { deleteConfirmInput = it },
                        label = { Text("Type DELETE to confirm") },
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
                    Text(if (isBusy) "Deleting..." else "Permanently Delete Account")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        deleteDialogStep = 0
                        deleteConfirmInput = ""
                    }
                ) {
                    Text("Cancel")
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
                            text = "Unified Developer & Tester Account",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (session.isDemoMode) {
                                "Offline Demo Mode • Set SUPABASE_URL in local.properties for Hosted Cloud"
                            } else {
                                "Connected to Hosted Supabase Cloud (PKCE + RLS Active)"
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
                                text = "💻 Web Dev Hub Companion",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Manage campaigns faster on your computer at buildgatehub.com/hub — watch 15s bug clips inline, copy bugs as GitHub Issues, and download .md/.csv Play Packets.",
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
                                            snackbarHostState.showSnackbar("Copied https://buildgatehub.com/hub")
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("🔗 Copy Link", maxLines = 1, softWrap = false)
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
                                    Text("↗ Open Hub", maxLines = 1, softWrap = false)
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
                            text = "Appearance",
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
                                        text = "🔔 Daily Streak Reminders",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Notify me 2h before UTC midnight if apps remain in my Daily Queue ($pendingTodayCount left today)",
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
                                            if (sent) "🔔 Test reminder sent! Check your notification shade."
                                            else "Enable Notifications for BuildGate in Android Settings to test."
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Send Test Queue Notification")
                            }
                        }
                    }
                }
            }

            if (session.isLoggedIn && session.profile != null) {
                val profile = session.profile!!
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile.username,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold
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
                                    Text("Sign Out")
                                }
                            }

                            HorizontalDivider()

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StatPill(
                                        label = "⚡ Karma",
                                        value = "${profile.karmaPoints}",
                                        subtitle = "Tap to learn ⓘ",
                                        onClick = { showKarmaSheet = true },
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatPill(
                                        label = "⭐ Trust Score",
                                        value = "${profile.trustedScore}",
                                        subtitle = "Tester reputation",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StatPill(
                                        label = "🧪 Active Tests",
                                        value = "$activeTestsCount",
                                        subtitle = if (totalVerifiedDays == 1) "1 verified day" else "$totalVerifiedDays verified days",
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatPill(
                                        label = "🏁 14-Day Finishes",
                                        value = "${profile.completedCampaignsCount}",
                                        subtitle = "Full 14d completed",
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

                // Account & Security Card: Change Handle, Email, Password, or Link Google Sign-In
                item {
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
                            Text(
                                text = "🔐 Account & Sign-In Settings",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Manage your public @handle, login email, password, or link Google Sign-In to this account.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            // 1. Public Handle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Public Handle",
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
                                    Text("Edit", maxLines = 1, softWrap = false)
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
                                        text = "Login Email",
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
                                    Text("Change", maxLines = 1, softWrap = false)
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
                                        text = "Password",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (session.user?.hasEmailProvider == true) "Email & Password enabled" else "Add a password for email sign-in",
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
                                        if (session.user?.hasEmailProvider == true) "Change" else "Set",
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
                                        text = "Google Sign-In",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (session.user?.isGoogleLinked == true) "✅ Connected to your Google account" else "Not linked yet",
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
                                        Text("Link Google", maxLines = 1, softWrap = false)
                                    }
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
                                    label = { Text("Sign In") }
                                )
                                FilterChip(
                                    selected = isCreateAccountMode,
                                    onClick = { isCreateAccountMode = true },
                                    label = { Text("Create Account (+50⚡)") }
                                )
                            }

                            Text(
                                text = if (isCreateAccountMode) "Create Your BuildGate Account" else "Welcome Back — Sign In",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Use the same Google email you use for Google Groups & Google Play Closed Testing so opt-in links work seamlessly.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Button(
                                onClick = { viewModel.signInWithGoogle() },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Continue with Google (Recommended)")
                            }

                            HorizontalDivider()

                            if (isCreateAccountMode) {
                                OutlinedTextField(
                                    value = usernameInput,
                                    onValueChange = { viewModel.onUsernameChanged(it) },
                                    label = { Text("Display Name (Unique)") },
                                    placeholder = { Text("e.g. MKD Interactive") },
                                    singleLine = true,
                                    isError = displayNameStatus != null && !displayNameStatus!!.isAvailable,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )

                                if (isCheckingDisplayName) {
                                    Text(
                                        text = "⏳ Checking display name availability...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    displayNameStatus?.let { status ->
                                        if (status.isAvailable) {
                                            Text(
                                                text = "✅ \"${status.query}\" is available!",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.tertiary
                                            )
                                        } else {
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = status.errorMessage
                                                        ?: "❌ \"${status.query}\" is already taken — tap a free suggestion:",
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
                                label = { Text("Email Address") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { contentType = ContentType.EmailAddress },
                                shape = RoundedCornerShape(12.dp)
                            )

                            OutlinedTextField(
                                value = passwordInput,
                                onValueChange = { viewModel.onPasswordChanged(it) },
                                label = { Text("Password") },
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
                                        Text("Forgot password?")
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
                                        isBusy -> "Working..."
                                        isCreateAccountMode -> "Create Account (+50⚡)"
                                        else -> "Sign In"
                                    }
                                )
                            }

                            TextButton(
                                onClick = { isCreateAccountMode = !isCreateAccountMode },
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Text(
                                    if (isCreateAccountMode) "Already have an account? Sign In"
                                    else "New to BuildGate? Create Account (+50⚡)"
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
                            text = "🔒 Privacy & Legal",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Review how BuildGate handles Usage Access, bug media on Cloudflare R2, and self-service data deletion.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { platformVerifier.openExternalUrl("https://buildgatehub.com/privacy") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Open Privacy Policy (buildgatehub.com/privacy) ↗")
                        }

                        if (platformVerifier.supportsDeviceVerification) {
                            HorizontalDivider()
                            val usageGranted = platformVerifier.hasUsageStatsPermission()
                            val overlayGranted = platformVerifier.canDrawOverlays()
                            Text(
                                text = "🛡️ Optional QA Permissions",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Both permissions are optional. Without Usage Access, timers use background elapsed time; without Floating Overlay, BuildGate uses a notification-shade fallback.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (usageGranted) "Usage Access: Active" else "Usage Access: Off",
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
                                    Text(if (usageGranted) "Turn Off / Manage" else "Enable")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (overlayGranted) "Floating QA Overlay: Active" else "Floating QA Overlay: Off",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (overlayGranted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(onClick = { platformVerifier.requestOverlayPermission() }) {
                                    Text(if (overlayGranted) "Turn Off / Manage" else "Enable")
                                }
                            }
                        }

                        if (session.isLoggedIn) {
                            HorizontalDivider()
                            Text(
                                text = "⚠️ Danger Zone",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = "Permanently delete your BuildGate account, profile, campaigns, enrollments, and bug reports (double-verified).",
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
                                Text("🗑️ Delete Account & All Data")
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
            KarmaReason.DAY_14_COMPLETION_BONUS -> CAMPAIGN_FINISHES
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
                        text = "⚡ Karma Reciprocity Ledger",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (karmaLedger.isEmpty()) {
                            "No Karma activity yet"
                        } else {
                            "${karmaLedger.size} ${if (karmaLedger.size == 1) "entry" else "entries"} • +$totalEarned earned" +
                                if (totalSpent > 0) " · -$totalSpent spent" else ""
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
                        text = if (isExpanded) "Hide ▴" else "Show ▾",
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
                            label = { Text("By Source", maxLines = 1, softWrap = false) }
                        )
                        FilterChip(
                            selected = !groupBySource,
                            onClick = { groupBySource = false },
                            label = { Text("Recent", maxLines = 1, softWrap = false) }
                        )
                    }
                    TextButton(onClick = onOpenKarmaInfo) {
                        Text("How it works ⓘ", maxLines = 1, softWrap = false)
                    }
                }

                if (karmaLedger.isEmpty()) {
                    Text(
                        text = "Complete daily 60s check-ins or log triaged bugs to start building your Karma ledger.",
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
                                            text = "${source.icon} ${source.title}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${entries.size} ${if (entries.size == 1) "entry" else "entries"} • ${if (isGroupOpen) "Tap to collapse ▴" else "Tap to view ▾"}",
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
                                            Text("Show all ${entries.size} entries")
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
                                Text("Show 10 more (${karmaLedger.size - recentVisibleCount} remaining)")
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
