package dev.buildgate.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import dev.buildgate.app.app.navigation.DeepLinkRouter
import dev.buildgate.app.appicon.LauncherIconSwitcher
import dev.buildgate.app.notifications.BuildGateFirebaseMessagingService
import dev.buildgate.app.overlay.QaOverlayService
import dev.buildgate.app.shared.appicon.AppIconPreferences
import dev.buildgate.app.shared.appicon.canSwitchLauncherIcon
import dev.buildgate.app.shared.platform.initAndroidPlatformVerifier
import dev.buildgate.app.shared.session.FileOverlayReportStore
import dev.buildgate.app.shared.session.GlobalQaSession
import dev.buildgate.app.shared.session.QaMediaCaptureBus
import dev.buildgate.app.shared.session.QaSessionPhase
import dev.buildgate.app.shared.theme.BuildGateThemePreferences
import dev.buildgate.app.shared.theme.ThemeBrightness
import dev.buildgate.app.shared.theme.brightness
import dev.buildgate.app.update.AppUpdatePrompt
import java.io.File

/**
 * The app's one screen host. The launcher opens it through the aliases in the manifest, one per app icon;
 * the alias named `MainActivity` is the original entry, so keep that name.
 */
class BuildGateActivity : ComponentActivity() {

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Ongoing QA notification fallback enabled when granted */ }

    private val updatePrompt by lazy { AppUpdatePrompt(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Not enableEdgeToEdge(): it sets bar colors in a way Android 15 deprecates. Theme.BuildGate does that part.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        initAndroidPlatformVerifier(this)
        QaMediaCaptureBus.reportStore = FileOverlayReportStore(File(filesDir, "overlay_reports"))
        GlobalQaSession.coordinator.attachOverlayController(QaOverlayService.createBridge(this))
        requestPostNotificationsIfNeeded()
        BuildGateFirebaseMessagingService.syncFirebasePushTokenIfConfigured()
        handleIncomingIntent(intent)
        val isPlainStart = savedInstanceState == null && intent?.data == null
        updatePrompt.check { isPlainStart && GlobalQaSession.coordinator.state.value.phase == QaSessionPhase.IDLE }

        setContent {
            SystemBarIcons()
            App()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        GlobalQaSession.notifyHostResumed()
        BuildGateFirebaseMessagingService.syncFirebasePushTokenIfConfigured()
    }

    override fun onStop() {
        super.onStop()
        GlobalQaSession.notifyHostStopped()
        if (!isChangingConfigurations && canSwitchLauncherIcon(GlobalQaSession.coordinator.state.value.phase)) {
            LauncherIconSwitcher(this).apply(AppIconPreferences.icon.value)
        }
    }

    /** Dark icons on light pages, following BuildGate's own light and dark setting rather than the phone's. */
    @Composable
    private fun SystemBarIcons() {
        val mode by BuildGateThemePreferences.themeMode.collectAsState()
        val isLight = mode.brightness() == ThemeBrightness.LIGHT
        LaunchedEffect(isLight) {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = isLight
                isAppearanceLightNavigationBars = isLight
            }
        }
    }

    private fun requestPostNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val uriString = intent?.dataString
        if (!uriString.isNullOrBlank()) {
            DeepLinkRouter.dispatchUri(uriString)
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
