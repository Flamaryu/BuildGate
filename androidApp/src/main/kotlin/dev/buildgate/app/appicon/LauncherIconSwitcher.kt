package dev.buildgate.app.appicon

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import dev.buildgate.app.shared.appicon.AppIcon

/**
 * Shows the chosen icon on the home screen by turning on the matching `<activity-alias>` in the manifest
 * and turning the others off. Exactly one stays on.
 *
 * Android may close the app when the entry that opened it is turned off, so call this only as the person leaves.
 */
class LauncherIconSwitcher(private val context: Context) {

    fun apply(icon: AppIcon) {
        // Turn the new one on first: with none on, the app would vanish from the home screen.
        setEnabled(icon, true)
        AppIcon.entries.filter { it != icon }.forEach { setEnabled(it, false) }
    }

    private fun setEnabled(icon: AppIcon, isEnabled: Boolean) {
        val component = ComponentName(context.packageName, "$CODE_PACKAGE.${aliasOf(icon)}")
        val packageManager = context.packageManager
        val isEnabledNow = when (packageManager.getComponentEnabledSetting(component)) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon == AppIcon.GATE
            else -> false
        }
        if (isEnabledNow == isEnabled) return
        packageManager.setComponentEnabledSetting(
            component,
            if (isEnabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        )
    }

    /** `MainActivity` was the app's only entry before icons could be chosen. Home screen shortcuts still point at it. */
    private fun aliasOf(icon: AppIcon): String = when (icon) {
        AppIcon.GATE -> "MainActivity"
        AppIcon.SUNNY -> "IconSunny"
        AppIcon.SKY -> "IconSky"
        AppIcon.PAPER -> "IconPaper"
        AppIcon.MINT -> "IconMint"
        AppIcon.BLACKOUT -> "IconBlackout"
    }

    private companion object {
        /** Aliases are named after the code's namespace, which differs from the application id. */
        const val CODE_PACKAGE = "dev.buildgate.app"
    }
}
