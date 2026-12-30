package dev.buildgate.app.features.appupdate

enum class UpdateStep { NONE, ASK, INSTALL }

private const val ASK_AGAIN_AFTER_MS = 3 * 24 * 60 * 60 * 1000L

/**
 * What to do about a newer version when the app opens.
 *
 * [offeredVersion] is null when the app is up to date. [canInterrupt] is false during a check-in, or when a
 * link opened the app to do something else.
 */
fun updateStep(
    canInterrupt: Boolean,
    isDownloaded: Boolean,
    offeredVersion: Int?,
    lastAskedVersion: Int,
    lastAskedAtMs: Long,
    nowMs: Long
): UpdateStep = when {
    !canInterrupt -> UpdateStep.NONE
    isDownloaded -> UpdateStep.INSTALL
    offeredVersion == null -> UpdateStep.NONE
    offeredVersion == lastAskedVersion && nowMs - lastAskedAtMs in 0..<ASK_AGAIN_AFTER_MS -> UpdateStep.NONE
    else -> UpdateStep.ASK
}
