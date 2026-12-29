package dev.buildgate.app.pages.account

import dev.buildgate.app.features.refresh.PullToRefresh
import dev.buildgate.app.entities.applisting.repository.AppListingRepository
import dev.buildgate.app.entities.enrollment.domain.runningTests
import dev.buildgate.app.entities.enrollment.domain.checkInsDue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.auth.repository.AuthRepository
import dev.buildgate.app.entities.enrollment.repository.EnrollmentRepository
import dev.buildgate.app.entities.testerprofile.model.TesterProfile
import dev.buildgate.app.entities.testerprofile.model.TesterRecord
import dev.buildgate.app.features.auth.AuthUiEvent
import dev.buildgate.app.features.auth.AuthViewModel
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.appicon.AppIconPreferences
import dev.buildgate.app.shared.appicon.hasLauncherIcon
import dev.buildgate.app.shared.designsystem.BgAvatar
import dev.buildgate.app.shared.designsystem.BgButton
import dev.buildgate.app.shared.designsystem.BgButtonStyle
import dev.buildgate.app.shared.designsystem.BgHero
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.BgRow
import dev.buildgate.app.shared.designsystem.BgSection
import dev.buildgate.app.shared.designsystem.BgSwitchRow
import dev.buildgate.app.shared.designsystem.BgTab
import dev.buildgate.app.shared.designsystem.BgTopBar
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.designsystem.icon
import dev.buildgate.app.shared.i18n.BuildGateLanguage
import dev.buildgate.app.shared.i18n.BuildGateLanguagePreferences
import dev.buildgate.app.shared.notifications.DailyQueueReminderPreferences
import dev.buildgate.app.shared.notifications.sendTestDailyQueueReminder
import dev.buildgate.app.shared.notifications.supportsLocalReminders
import dev.buildgate.app.shared.platform.PlatformVerifier
import dev.buildgate.app.shared.theme.BuildGateThemeMode
import dev.buildgate.app.shared.theme.BuildGateThemePreferences
import dev.buildgate.app.shared.theme.brightness
import dev.buildgate.app.shared.time.BuildGateClock
import dev.buildgate.app.widgets.devicetable.DeviceMetadataTable
import dev.buildgate.app.widgets.karma.KarmaExplainerSheet
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

private enum class AccountDialog { FORGOT_PASSWORD, HANDLE, EMAIL, PASSWORD, USAGE_ACCESS, DELETE }

private const val WEB_HUB_URL = "https://buildgatehub.com/hub"
private const val PRIVACY_URL = "https://buildgatehub.com/privacy"
private val AccountMaxWidth = 720.dp

@Composable
fun AccountPage(
    viewModel: AuthViewModel,
    onOpenDeveloperProfile: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val session by viewModel.sessionState.collectAsState()
    val karmaLedger by viewModel.karmaLedger.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()
    val emailInput by viewModel.emailInput.collectAsState()
    val remindersEnabled by DailyQueueReminderPreferences.enabled.collectAsState()
    val scope = rememberCoroutineScope()
    val enrollmentRepo: EnrollmentRepository = koinInject()
    val authRepo: AuthRepository = koinInject()
    val platformVerifier: PlatformVerifier = koinInject()
    val activeUserId = session.user?.id ?: if (session.isDemoMode) "tester_1" else ""
    val enrollmentsFlow = remember(activeUserId) { enrollmentRepo.getEnrollmentsForTester(activeUserId) }
    val enrollments by enrollmentsFlow.collectAsState(initial = emptyList())
    val appListingRepo: AppListingRepository = koinInject()
    val listings by remember(appListingRepo) { appListingRepo.getListings() }.collectAsState(initial = emptyList())
    val activeTests = runningTests(enrollments, listings)
    val todayUtc = BuildGateClock.todayUtcDate()
    val dueTodayCount = checkInsDue(enrollments, listings, todayUtc).size
    // The same record the public profile shows, so the two pages always agree.
    val recordHandle = session.profile?.let { it.username.ifBlank { it.id } }.orEmpty()
    var testerRecord by remember(activeUserId) { mutableStateOf<TesterRecord?>(null) }
    LaunchedEffect(activeUserId, recordHandle, enrollments, listings) {
        if (recordHandle.isNotBlank()) appListingRepo.getTesterRecord(recordHandle)?.let { testerRecord = it }
    }
    var dialog by remember { mutableStateOf<AccountDialog?>(null) }
    var showKarmaSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(session.isPasswordRecoveryPending) {
        if (session.isPasswordRecoveryPending) dialog = AccountDialog.PASSWORD
    }
    LaunchedEffect(Unit) {
        viewModel.eventFlow.collect { event ->
            when (event) {
                is AuthUiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    val closeDialog = { dialog = null }
    when (dialog) {
        AccountDialog.FORGOT_PASSWORD -> ForgotPasswordDialog(
            initialEmail = emailInput,
            isBusy = isBusy,
            onSend = {
                viewModel.sendPasswordResetEmail(email = it, isAndroid = platformVerifier.supportsDeviceVerification)
                closeDialog()
            },
            onDismiss = closeDialog
        )
        AccountDialog.HANDLE -> EditHandleDialog(viewModel, session.profile?.username.orEmpty(), isBusy, closeDialog)
        AccountDialog.EMAIL -> ChangeEmailDialog(
            currentEmail = session.user?.email.orEmpty(),
            isBusy = isBusy,
            onSave = { viewModel.updateEmail(it) { closeDialog() } },
            onDismiss = closeDialog
        )
        AccountDialog.PASSWORD -> ChangePasswordDialog(
            isRecovery = session.isPasswordRecoveryPending,
            isBusy = isBusy,
            onSave = { viewModel.updatePassword(it) { closeDialog() } },
            onDismiss = {
                closeDialog()
                viewModel.dismissPasswordRecoveryPrompt()
            }
        )
        AccountDialog.USAGE_ACCESS -> UsageAccessDialog(
            onContinue = {
                closeDialog()
                platformVerifier.requestUsageStatsPermission()
            },
            onDismiss = closeDialog
        )
        AccountDialog.DELETE -> DeleteAccountDialog(
            email = session.user?.email.orEmpty(),
            isBusy = isBusy,
            onDelete = {
                closeDialog()
                viewModel.deleteAccount()
            },
            onDismiss = closeDialog
        )
        null -> Unit
    }
    if (showKarmaSheet) {
        KarmaExplainerSheet(currentKarma = session.profile?.karmaPoints ?: 50, onDismiss = { showKarmaSheet = false })
    }

    Scaffold(
        topBar = { BgTopBar(stringResource(Res.string.nav_account), contentMaxWidth = AccountMaxWidth + 32.dp) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
    ) { innerPadding ->
        val section = Modifier.widthIn(max = AccountMaxWidth)
        PullToRefresh(Modifier.fillMaxSize().padding(innerPadding)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val profile = session.profile.takeIf { session.isLoggedIn }
                if (profile != null) {
                    item(key = "identity") {
                        Identity(
                            profile = profile,
                            // The demo has no server behind it, so say that nothing leaves the device.
                            email = if (session.isDemoMode) stringResource(Res.string.account_sub_demo) else session.user?.email.orEmpty(),
                            onOpenProfile = { onOpenDeveloperProfile(profile.username) },
                            modifier = section
                        )
                    }
                    item(key = "karma") {
                        KarmaHero(
                            profile = profile,
                            activeTestsCount = activeTests.size,
                            record = testerRecord,
                            onExplain = { showKarmaSheet = true },
                            modifier = section
                        )
                    }
                    item(key = "history") { KarmaHistory(karmaLedger, section) }
                    item(key = "signin-settings") {
                        BgSection(stringResource(Res.string.account_security_title), section) {
                            EditRow(
                                BgIcons.Person,
                                stringResource(Res.string.account_label_public_handle),
                                "@${profile.username}",
                                stringResource(Res.string.common_change)
                            ) { dialog = AccountDialog.HANDLE }
                            EditRow(
                                BgIcons.Mail,
                                stringResource(Res.string.account_label_login_email),
                                session.user?.email.orEmpty().ifBlank { profile.googleEmail },
                                stringResource(Res.string.common_change)
                            ) { dialog = AccountDialog.EMAIL }
                            val hasPassword = session.user?.hasEmailProvider == true
                            EditRow(
                                BgIcons.Lock,
                                stringResource(Res.string.account_label_password),
                                stringResource(if (hasPassword) Res.string.account_password_enabled else Res.string.account_password_add),
                                stringResource(if (hasPassword) Res.string.common_change else Res.string.common_set)
                            ) { dialog = AccountDialog.PASSWORD }
                            val isGoogleLinked = session.user?.isGoogleLinked == true
                            EditRow(
                                BgIcons.Key,
                                stringResource(Res.string.account_label_google_signin),
                                stringResource(if (isGoogleLinked) Res.string.account_google_connected else Res.string.account_google_not_linked),
                                stringResource(Res.string.account_btn_link_google).takeIf { !isGoogleLinked },
                                isEnabled = !isBusy,
                                isLast = true
                            ) { viewModel.linkGoogleAccount() }
                        }
                    }
                } else {
                    item(key = "signin") { SignInPanel(viewModel, { dialog = AccountDialog.FORGOT_PASSWORD }, section) }
                }

                if (supportsLocalReminders || profile != null) {
                    item(key = "notifications") {
                        BgSection(stringResource(Res.string.notifications_title), section) {
                            if (supportsLocalReminders) {
                                BgSwitchRow(
                                    title = stringResource(Res.string.account_reminders_title),
                                    supporting = stringResource(Res.string.account_reminders_body, dueTodayCount),
                                    isOn = remindersEnabled,
                                    onChange = { DailyQueueReminderPreferences.setEnabled(it) },
                                    showDivider = false
                                )
                                BgButton(
                                    text = stringResource(Res.string.account_reminders_btn_test),
                                    onClick = {
                                        val wasSent = sendTestDailyQueueReminder(dueTodayCount, emptyList())
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                getString(
                                                    if (wasSent) Res.string.account_reminders_test_sent
                                                    else Res.string.account_reminders_enable_hint
                                                )
                                            )
                                        }
                                    },
                                    style = BgButtonStyle.SECONDARY,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                            }
                            if (profile != null) {
                                BgSwitchRow(
                                    title = stringResource(Res.string.account_new_apps_digest_title),
                                    supporting = stringResource(Res.string.account_new_apps_digest_sub),
                                    isOn = profile.notifyNewAppsDigest,
                                    onChange = { viewModel.updateNewAppsDigestAlerts(it) }
                                )
                                BgSwitchRow(
                                    title = stringResource(Res.string.account_community_launches_title),
                                    supporting = stringResource(Res.string.account_community_launches_sub),
                                    isOn = profile.notifyCommunityLaunches,
                                    onChange = { viewModel.updateCommunityLaunchAlerts(it) },
                                    showDivider = false
                                )
                            }
                        }
                    }
                }

                item(key = "appearance") { AppearanceSection(section) }

                if (platformVerifier.supportsDeviceVerification) {
                    item(key = "permissions") {
                        val hasUsageAccess = platformVerifier.hasUsageStatsPermission()
                        val hasOverlay = platformVerifier.canDrawOverlays()
                        val manage = stringResource(Res.string.account_perm_manage)
                        val enable = stringResource(Res.string.checkin_btn_enable)
                        BgSection(
                            stringResource(Res.string.account_perms_title),
                            section,
                            supporting = stringResource(Res.string.account_perms_body)
                        ) {
                            EditRow(
                                BgIcons.Clock,
                                stringResource(if (hasUsageAccess) Res.string.account_perm_usage_on else Res.string.account_perm_usage_off),
                                null,
                                if (hasUsageAccess) manage else enable
                            ) {
                                if (hasUsageAccess) platformVerifier.requestUsageStatsPermission() else dialog = AccountDialog.USAGE_ACCESS
                            }
                            EditRow(
                                BgIcons.Layers,
                                stringResource(if (hasOverlay) Res.string.account_perm_overlay_on else Res.string.account_perm_overlay_off),
                                null,
                                if (hasOverlay) manage else enable,
                                isLast = true
                            ) { platformVerifier.requestOverlayPermission() }
                        }
                    }
                    item(key = "web-hub") {
                        BgSection(
                            stringResource(Res.string.account_web_hub_title),
                            section,
                            supporting = stringResource(Res.string.account_web_hub_body)
                        ) {
                            LinkRow(BgIcons.OpenInNew, stringResource(Res.string.common_open_hub)) {
                                scope.launch { platformVerifier.openExternalUrl(authRepo.createWebHubHandoffUrl(WEB_HUB_URL)) }
                            }
                            LinkRow(BgIcons.Copy, stringResource(Res.string.common_copy_link), isLast = true) {
                                platformVerifier.copyToClipboard("Web Dev Hub URL", WEB_HUB_URL)
                                scope.launch { snackbarHostState.showSnackbar(getString(Res.string.packet_copied_hub_url)) }
                            }
                        }
                    }
                }

                profile?.registeredDevices?.firstOrNull()?.let { device ->
                    item(key = "device") { DeviceMetadataTable(metadata = device, modifier = section) }
                }

                item(key = "privacy") {
                    BgSection(stringResource(Res.string.account_privacy_title), section) {
                        LinkRow(BgIcons.Shield, stringResource(Res.string.account_privacy_btn), isLast = profile == null) {
                            platformVerifier.openExternalUrl(PRIVACY_URL)
                        }
                        if (profile != null) {
                            LinkRow(BgIcons.Leave, stringResource(Res.string.account_btn_sign_out), isLast = true) { viewModel.signOut() }
                        }
                    }
                }

                if (profile != null) {
                    item(key = "delete") {
                        BgSection(
                            stringResource(Res.string.account_danger_title),
                            section,
                            supporting = stringResource(Res.string.account_danger_body)
                        ) {
                            BgButton(
                                text = stringResource(Res.string.account_danger_btn),
                                icon = BgIcons.Delete,
                                onClick = { dialog = AccountDialog.DELETE },
                                style = BgButtonStyle.DESTRUCTIVE,
                                enabled = !isBusy
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Identity(profile: TesterProfile, email: String, onOpenProfile: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            BgAvatar(handle = profile.username, avatarUrl = profile.avatarUrl, size = 72.dp, onClick = onOpenProfile)
            Column(Modifier.weight(1f)) {
                Text(
                    "@${profile.username}",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        BgButton(
            stringResource(Res.string.account_btn_view_profile),
            onOpenProfile,
            Modifier.fillMaxWidth(),
            BgButtonStyle.SECONDARY,
            BgIcons.Person
        )
    }
}

@Composable
private fun KarmaHero(
    profile: TesterProfile,
    activeTestsCount: Int,
    record: TesterRecord?,
    onExplain: () -> Unit,
    modifier: Modifier = Modifier
) {
    BgHero(LocalBgColors.current.today, modifier) {
        Text(stringResource(Res.string.shell_karma_points, profile.karmaPoints), style = MaterialTheme.typography.displayMedium)
        Row(Modifier.widthIn(max = 520.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Fact(profile.trustedScore.toString(), stringResource(Res.string.account_stat_trust), Modifier.weight(1f))
            Fact(activeTestsCount.toString(), stringResource(Res.string.account_stat_active_tests), Modifier.weight(1f))
            Fact(record?.testDays?.toString() ?: "–", stringResource(Res.string.account_stat_verified_days), Modifier.weight(1f))
            Fact(record?.testsFinished?.toString() ?: "–", stringResource(Res.string.account_stat_finishes), Modifier.weight(1f))
        }
        BgButton(stringResource(Res.string.common_how_it_works), onExplain, Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Fact(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppearanceSection(modifier: Modifier = Modifier) {
    val themeMode by BuildGateThemePreferences.themeMode.collectAsState()
    val colorTheme by BuildGateThemePreferences.colorTheme.collectAsState()
    val appIcon by AppIconPreferences.icon.collectAsState()
    val language by BuildGateLanguagePreferences.selectedLanguage.collectAsState()
    var isLanguageMenuOpen by remember { mutableStateOf(false) }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BgSection(stringResource(Res.string.account_appearance_title)) {
            ChoiceTitle(stringResource(Res.string.account_color_theme_title))
            ThemePicker(colorTheme, themeMode.brightness(), BuildGateThemePreferences::setColorTheme)
            ChoiceTitle(stringResource(Res.string.account_brightness_title))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BuildGateThemeMode.entries.forEach { mode ->
                    BgTab(
                        mode.label,
                        themeMode == mode,
                        { BuildGateThemePreferences.setThemeMode(mode) },
                        icon = mode.icon,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
            ChoiceTitle(stringResource(Res.string.account_app_icon_title))
            AppIconPicker(appIcon, AppIconPreferences::setIcon)
            if (hasLauncherIcon) {
                Text(
                    text = stringResource(Res.string.account_app_icon_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            Box(Modifier.padding(top = 8.dp)) {
                BgRow(
                    title = stringResource(Res.string.account_language_title),
                    supporting = stringResource(Res.string.account_language_sub),
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(language.nativeLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                            Icon(BgIcons.ChevronDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    onClick = { isLanguageMenuOpen = true },
                    showDivider = false
                )
                Box(Modifier.align(Alignment.BottomEnd)) {
                    DropdownMenu(
                        expanded = isLanguageMenuOpen,
                        onDismissRequest = { isLanguageMenuOpen = false },
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        BuildGateLanguage.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.nativeLabel, style = MaterialTheme.typography.bodyLarge) },
                                trailingIcon = if (option == language) {
                                    { Icon(BgIcons.Check, contentDescription = null, modifier = Modifier.size(20.dp)) }
                                } else null,
                                onClick = {
                                    isLanguageMenuOpen = false
                                    BuildGateLanguagePreferences.setLanguage(option)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoiceTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
}

/** A setting, its current value, and a button to change it. */
@Composable
private fun EditRow(
    icon: ImageVector,
    label: String,
    value: String?,
    action: String?,
    isEnabled: Boolean = true,
    isLast: Boolean = false,
    onAction: () -> Unit
) {
    BgRow(
        title = label,
        supporting = value,
        leading = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp)) },
        trailing = action?.let { { BgButton(it, onAction, style = BgButtonStyle.SECONDARY, enabled = isEnabled) } },
        showDivider = !isLast
    )
}

@Composable
private fun LinkRow(icon: ImageVector, label: String, isLast: Boolean = false, onClick: () -> Unit) {
    BgRow(
        title = label,
        leading = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp)) },
        trailing = { Icon(BgIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        onClick = onClick,
        showDivider = !isLast
    )
}
