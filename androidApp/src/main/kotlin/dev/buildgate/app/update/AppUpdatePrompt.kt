package dev.buildgate.app.update

import android.content.Context
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import dev.buildgate.app.features.appupdate.UpdateStep
import dev.buildgate.app.features.appupdate.updateStep

/**
 * Shows Google Play's own "Update available" message, in the phone's language. The download runs while the app
 * is used, and is installed the next time the app starts. Does nothing in copies not installed from Google Play.
 *
 * Create it before the activity starts, because it registers for a result.
 */
class AppUpdatePrompt(private val activity: ComponentActivity) {
    private val manager = AppUpdateManagerFactory.create(activity)
    private val asked = activity.getSharedPreferences("app_update", Context.MODE_PRIVATE)
    private val launcher = activity.registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { /* "No thanks" is remembered when asking. */ }

    /** [canInterrupt] is read when Google Play answers, as a check-in may have started by then. */
    fun check(canInterrupt: () -> Boolean) {
        manager.appUpdateInfo
            .addOnSuccessListener { info -> if (isOnScreen()) act(info, canInterrupt()) }
            .addOnFailureListener { Log.d(TAG, "No update information: ${it.message}") }
    }

    private fun act(info: AppUpdateInfo, canInterrupt: Boolean) {
        val isOffered = info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
            info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)
        val now = System.currentTimeMillis()
        val step = updateStep(
            canInterrupt = canInterrupt,
            isDownloaded = info.installStatus() == InstallStatus.DOWNLOADED,
            offeredVersion = if (isOffered) info.availableVersionCode() else null,
            lastAskedVersion = asked.getInt(KEY_VERSION, 0),
            lastAskedAtMs = asked.getLong(KEY_TIME, 0),
            nowMs = now
        )
        when (step) {
            UpdateStep.NONE -> Unit
            UpdateStep.INSTALL -> manager.completeUpdate()
            UpdateStep.ASK -> {
                asked.edit {
                    putInt(KEY_VERSION, info.availableVersionCode())
                    putLong(KEY_TIME, now)
                }
                manager.startUpdateFlowForResult(
                    info, launcher, AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build()
                )
            }
        }
    }

    private fun isOnScreen() = activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    private companion object {
        const val TAG = "AppUpdatePrompt"
        const val KEY_VERSION = "asked_version"
        const val KEY_TIME = "asked_at"
    }
}
