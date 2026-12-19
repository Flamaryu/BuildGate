package dev.buildgate.app.shared.platform

data class InstalledPackageInfo(
    val isInstalled: Boolean,
    val versionName: String? = null,
    val versionCode: Long? = null
)

interface PlatformVerifier {
    val supportsDeviceVerification: Boolean
    val supportsFloatingOverlay: Boolean

    fun inspectInstalledApp(packageName: String): InstalledPackageInfo
    fun isAppInstalled(packageName: String): Boolean = inspectInstalledApp(packageName).isInstalled

    fun launchTargetApp(
        packageName: String,
        sessionToken: String,
        deepLinkScheme: String? = null,
        testerToken: String? = null
    ): Boolean

    fun openExternalUrl(url: String)
    fun copyToClipboard(label: String, text: String)

    /**
     * Triggers a browser file download on Web; returns false on platforms that should fall back to clipboard copy.
     */
    fun downloadTextFile(filename: String, mimeType: String, content: String): Boolean = false

    /**
     * Opens an inline media lightbox (HTML5 <video> / zoomable <img>) on Web; returns false on Android to fall back to external viewer.
     */
    fun showInlineMediaLightbox(url: String, isVideo: Boolean, title: String = "QA Evidence"): Boolean = false

    fun canDrawOverlays(): Boolean = false
    fun requestOverlayPermission() {}

    fun hasUsageStatsPermission(): Boolean = false
    fun requestUsageStatsPermission() {}
    /**
     * Returns true if [packageName] is currently the foreground app (when Usage Access is granted),
     * false if another app / home screen / lock screen is active, or null if unavailable.
     */
    fun isPackageInForeground(packageName: String): Boolean? = null

    fun monotonicElapsedMs(): Long
    fun captureDeviceMetadata(): DeviceMetadata
    /**
     * Local timezone offset from UTC in minutes (e.g., EST = -300, IST = +330).
     */
    fun getLocalTimezoneOffsetMinutes(): Int = 0
}

expect fun getPlatformVerifier(): PlatformVerifier
