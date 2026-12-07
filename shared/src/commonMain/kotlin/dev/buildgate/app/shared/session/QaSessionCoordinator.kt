package dev.buildgate.app.shared.session

import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.testmission.model.TestMission
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class QaSessionPhase {
    IDLE,
    RUNNING_IN_TARGET_APP,
    PAUSED_FOR_FEEDBACK,
    PAUSED_TARGET_BACKGROUNDED,
    READY_TO_VERIFY,
    VERIFIED
}

data class ActiveQaSessionState(
    val phase: QaSessionPhase = QaSessionPhase.IDLE,
    val activeApp: AppListing? = null,
    val enrollmentId: String? = null,
    val testerId: String? = null,
    val sessionToken: String = "",
    val queueApps: List<AppListing> = emptyList(),
    val completedAppIdsToday: Set<String> = emptySet(),
    val missionsByAppId: Map<String, List<TestMission>> = emptyMap(),
    val testerTokensByAppId: Map<String, String> = emptyMap(),
    val currentQueueIndex: Int = 0,
    val targetDurationMs: Long = 60_000L,
    val accumulatedActiveMs: Long = 0L,
    val segmentStartedRealtimeMs: Long? = null,
    val sessionLaunchedRealtimeMs: Long = 0L,
    val isHostInBackground: Boolean = false,
    val pauseReason: String? = null,
    val verifiedViaDeepLink: Boolean = false
) {
    fun currentElapsedMs(nowRealtimeMs: Long): Long {
        val liveDelta = if (phase == QaSessionPhase.RUNNING_IN_TARGET_APP && segmentStartedRealtimeMs != null) {
            (nowRealtimeMs - segmentStartedRealtimeMs).coerceAtLeast(0L)
        } else {
            0L
        }
        return (accumulatedActiveMs + liveDelta).coerceAtMost(targetDurationMs)
    }

    fun secondsRemaining(nowRealtimeMs: Long): Int {
        val remMs = (targetDurationMs - currentElapsedMs(nowRealtimeMs)).coerceAtLeast(0L)
        return ((remMs + 999L) / 1000L).toInt()
    }

    val nextQueuedAppIndex: Int?
        get() {
            if (queueApps.isEmpty()) return null
            val activeId = activeApp?.id
            // Prefer the next uncompleted app after currentQueueIndex, then wrap once to catch skipped uncompleted apps
            for (offset in 1 until queueApps.size) {
                val idx = (currentQueueIndex + offset) % queueApps.size
                val candidate = queueApps[idx]
                if (candidate.id != activeId && candidate.id !in completedAppIdsToday) {
                    return idx
                }
            }
            return null
        }

    val hasNextQueuedApp: Boolean
        get() = nextQueuedAppIndex != null

    val nextQueuedApp: AppListing?
        get() = nextQueuedAppIndex?.let { queueApps.getOrNull(it) }

    val activeAppMissions: List<TestMission>
        get() = activeApp?.let { missionsByAppId[it.id] }.orEmpty()

    val pendingRequiredMissionsCount: Int
        get() = activeAppMissions.count { it.isRequired && !it.isCompleted }

    val isFullyReadyToVerify: Boolean
        get() = (phase == QaSessionPhase.READY_TO_VERIFY || phase == QaSessionPhase.VERIFIED) &&
            pendingRequiredMissionsCount == 0
}

interface QaOverlayController {
    fun onSessionUpdated(state: ActiveQaSessionState)
    fun onSessionStopped()
}

class QaSessionCoordinator(
    private val clockRealtimeMs: () -> Long
) {
    private val _state = MutableStateFlow(ActiveQaSessionState())
    val state: StateFlow<ActiveQaSessionState> = _state.asStateFlow()

    private var overlayController: QaOverlayController? = null

    fun attachOverlayController(controller: QaOverlayController?) {
        overlayController = controller
    }

    fun startQueue(
        apps: List<AppListing>,
        testerId: String,
        missionsByAppId: Map<String, List<TestMission>> = emptyMap(),
        alreadyVerifiedAppIds: Set<String> = emptySet(),
        testerTokensByAppId: Map<String, String> = emptyMap()
    ) {
        if (apps.isEmpty()) return
        _state.update { prev ->
            val mergedCompleted = prev.completedAppIdsToday + alreadyVerifiedAppIds
            val mergedTokens = prev.testerTokensByAppId + testerTokensByAppId
            val preservedIdx = prev.activeApp?.id
                ?.let { activeId -> apps.indexOfFirst { it.id == activeId } }
                ?.takeIf { it >= 0 }
                ?: apps.indexOfFirst { it.id !in mergedCompleted }.takeIf { it >= 0 }
                ?: 0
            val preservedApp = apps[preservedIdx]
            if (prev.phase != QaSessionPhase.IDLE && prev.activeApp?.id == preservedApp.id) {
                prev.copy(
                    testerId = testerId,
                    queueApps = apps,
                    completedAppIdsToday = mergedCompleted,
                    missionsByAppId = if (missionsByAppId.isNotEmpty()) missionsByAppId else prev.missionsByAppId,
                    testerTokensByAppId = mergedTokens,
                    currentQueueIndex = preservedIdx
                )
            } else {
                ActiveQaSessionState(
                    phase = QaSessionPhase.IDLE,
                    activeApp = preservedApp,
                    testerId = testerId,
                    queueApps = apps,
                    completedAppIdsToday = mergedCompleted,
                    missionsByAppId = missionsByAppId,
                    testerTokensByAppId = mergedTokens,
                    currentQueueIndex = preservedIdx
                )
            }
        }
    }

    fun setMissionsForApp(appId: String, missions: List<TestMission>) {
        _state.update { prev ->
            val updatedMap = prev.missionsByAppId.toMutableMap().apply { put(appId, missions) }
            val next = prev.copy(missionsByAppId = updatedMap)
            if (prev.phase != QaSessionPhase.IDLE && prev.activeApp?.id == appId) {
                overlayController?.onSessionUpdated(next)
            }
            next
        }
    }

    fun markMissionCompleted(missionId: String, completed: Boolean = true) {
        _state.update { prev ->
            val activeId = prev.activeApp?.id ?: return@update prev
            val currentList = prev.missionsByAppId[activeId] ?: return@update prev
            val updatedList = currentList.map { m ->
                if (m.id == missionId) m.copy(isCompleted = completed) else m
            }
            val updatedMap = prev.missionsByAppId.toMutableMap().apply { put(activeId, updatedList) }
            val next = prev.copy(missionsByAppId = updatedMap)
            overlayController?.onSessionUpdated(next)
            next
        }
    }

    fun startAppSession(
        app: AppListing,
        enrollmentId: String?,
        testerId: String,
        sessionToken: String,
        targetDurationMs: Long = 60_000L
    ) {
        val now = clockRealtimeMs()
        _state.update { prev ->
            val queueIdx = prev.queueApps.indexOfFirst { it.id == app.id }.takeIf { it >= 0 } ?: prev.currentQueueIndex
            val next = prev.copy(
                phase = QaSessionPhase.RUNNING_IN_TARGET_APP,
                activeApp = app,
                enrollmentId = enrollmentId,
                testerId = testerId,
                sessionToken = sessionToken,
                currentQueueIndex = queueIdx,
                targetDurationMs = targetDurationMs,
                accumulatedActiveMs = 0L,
                segmentStartedRealtimeMs = now,
                sessionLaunchedRealtimeMs = now,
                pauseReason = null,
                verifiedViaDeepLink = false
            )
            overlayController?.onSessionUpdated(next)
            next
        }
    }

    fun onTargetForegroundChanged(isForeground: Boolean) {
        val now = clockRealtimeMs()
        _state.update { prev ->
            if (prev.phase == QaSessionPhase.PAUSED_FOR_FEEDBACK) return@update prev
            if (!isForeground && prev.phase == QaSessionPhase.RUNNING_IN_TARGET_APP) {
                val banked = prev.currentElapsedMs(now)
                val next = prev.copy(
                    phase = QaSessionPhase.PAUSED_TARGET_BACKGROUNDED,
                    accumulatedActiveMs = banked,
                    segmentStartedRealtimeMs = null,
                    pauseReason = "Return to ${prev.activeApp?.title ?: "target app"} to resume timer"
                )
                overlayController?.onSessionUpdated(next)
                next
            } else if (isForeground && prev.phase == QaSessionPhase.PAUSED_TARGET_BACKGROUNDED) {
                val nextPhase = if (prev.accumulatedActiveMs >= prev.targetDurationMs) {
                    QaSessionPhase.READY_TO_VERIFY
                } else {
                    QaSessionPhase.RUNNING_IN_TARGET_APP
                }
                val next = prev.copy(
                    phase = nextPhase,
                    segmentStartedRealtimeMs = if (nextPhase == QaSessionPhase.RUNNING_IN_TARGET_APP) now else null,
                    pauseReason = null
                )
                overlayController?.onSessionUpdated(next)
                next
            } else {
                prev
            }
        }
    }

    fun pauseForFeedback(reason: String = "Logging QA Feedback") {
        val now = clockRealtimeMs()
        _state.update { prev ->
            if (prev.phase != QaSessionPhase.RUNNING_IN_TARGET_APP &&
                prev.phase != QaSessionPhase.PAUSED_TARGET_BACKGROUNDED
            ) return@update prev
            val banked = prev.currentElapsedMs(now)
            val next = prev.copy(
                phase = QaSessionPhase.PAUSED_FOR_FEEDBACK,
                accumulatedActiveMs = banked,
                segmentStartedRealtimeMs = null,
                pauseReason = reason
            )
            overlayController?.onSessionUpdated(next)
            next
        }
    }

    fun resumeFromFeedback() {
        val now = clockRealtimeMs()
        _state.update { prev ->
            if (prev.phase != QaSessionPhase.PAUSED_FOR_FEEDBACK) return@update prev
            val nextPhase = if (prev.accumulatedActiveMs >= prev.targetDurationMs) {
                QaSessionPhase.READY_TO_VERIFY
            } else {
                QaSessionPhase.RUNNING_IN_TARGET_APP
            }
            val next = prev.copy(
                phase = nextPhase,
                segmentStartedRealtimeMs = if (nextPhase == QaSessionPhase.RUNNING_IN_TARGET_APP) now else null,
                pauseReason = null
            )
            overlayController?.onSessionUpdated(next)
            next
        }
    }

    fun evaluateProgress(): ActiveQaSessionState {
        val now = clockRealtimeMs()
        var snapshot = _state.value
        if (snapshot.phase == QaSessionPhase.RUNNING_IN_TARGET_APP &&
            snapshot.currentElapsedMs(now) >= snapshot.targetDurationMs
        ) {
            _state.update { prev ->
                val next = prev.copy(
                    phase = QaSessionPhase.READY_TO_VERIFY,
                    accumulatedActiveMs = prev.targetDurationMs,
                    segmentStartedRealtimeMs = null
                )
                snapshot = next
                overlayController?.onSessionUpdated(next)
                next
            }
        }
        return snapshot
    }

    fun markVerified(viaDeepLink: Boolean = false) {
        val now = clockRealtimeMs()
        _state.update { prev ->
            val banked = prev.currentElapsedMs(now)
            val completedIds = prev.activeApp?.id?.let { prev.completedAppIdsToday + it } ?: prev.completedAppIdsToday
            val next = prev.copy(
                phase = QaSessionPhase.VERIFIED,
                completedAppIdsToday = completedIds,
                accumulatedActiveMs = banked.coerceAtLeast(prev.accumulatedActiveMs),
                segmentStartedRealtimeMs = null,
                pauseReason = null,
                verifiedViaDeepLink = viaDeepLink
            )
            overlayController?.onSessionUpdated(next)
            next
        }
    }

    fun selectQueueIndex(index: Int): AppListing? {
        var selected: AppListing? = null
        _state.update { prev ->
            if (index !in prev.queueApps.indices) return@update prev
            selected = prev.queueApps[index]
            val updated = prev.copy(
                phase = QaSessionPhase.IDLE,
                activeApp = selected,
                enrollmentId = null,
                currentQueueIndex = index,
                accumulatedActiveMs = 0L,
                segmentStartedRealtimeMs = null,
                pauseReason = null,
                verifiedViaDeepLink = false
            )
            overlayController?.onSessionUpdated(updated)
            updated
        }
        return selected
    }

    fun skipCurrentQueuedApp(): AppListing? {
        var nextApp: AppListing? = null
        _state.update { prev ->
            val nextIdx = prev.nextQueuedAppIndex ?: return@update prev
            nextApp = prev.queueApps[nextIdx]
            val updated = prev.copy(
                phase = QaSessionPhase.IDLE,
                activeApp = nextApp,
                enrollmentId = null,
                currentQueueIndex = nextIdx,
                accumulatedActiveMs = 0L,
                segmentStartedRealtimeMs = null,
                pauseReason = null,
                verifiedViaDeepLink = false
            )
            overlayController?.onSessionUpdated(updated)
            updated
        }
        return nextApp
    }

    fun advanceToNextQueuedApp(): AppListing? {
        var nextApp: AppListing? = null
        _state.update { prev ->
            if (prev.phase == QaSessionPhase.PAUSED_FOR_FEEDBACK) {
                return@update prev
            }
            val nextIdx = prev.nextQueuedAppIndex ?: return@update prev
            nextApp = prev.queueApps[nextIdx]
            val updated = prev.copy(
                phase = QaSessionPhase.IDLE,
                activeApp = nextApp,
                currentQueueIndex = nextIdx,
                accumulatedActiveMs = 0L,
                segmentStartedRealtimeMs = null,
                pauseReason = null,
                verifiedViaDeepLink = false
            )
            overlayController?.onSessionUpdated(updated)
            updated
        }
        return nextApp
    }

    fun advanceAndStartNextQueuedApp(
        sessionToken: String,
        targetDurationMs: Long = 60_000L
    ): AppListing? {
        val now = clockRealtimeMs()
        var nextApp: AppListing? = null
        _state.update { prev ->
            if (prev.phase == QaSessionPhase.PAUSED_FOR_FEEDBACK) {
                return@update prev
            }
            val nextIdx = prev.nextQueuedAppIndex ?: return@update prev
            nextApp = prev.queueApps[nextIdx]
            val updated = prev.copy(
                phase = QaSessionPhase.RUNNING_IN_TARGET_APP,
                activeApp = nextApp,
                enrollmentId = null,
                sessionToken = sessionToken,
                currentQueueIndex = nextIdx,
                targetDurationMs = targetDurationMs,
                accumulatedActiveMs = 0L,
                segmentStartedRealtimeMs = now,
                sessionLaunchedRealtimeMs = now,
                pauseReason = null,
                verifiedViaDeepLink = false
            )
            overlayController?.onSessionUpdated(updated)
            updated
        }
        return nextApp
    }

    fun onHostBackgroundStateChanged(inBackground: Boolean) {
        _state.update { prev ->
            val next = prev.copy(isHostInBackground = inBackground)
            if (next.phase != QaSessionPhase.IDLE) {
                overlayController?.onSessionUpdated(next)
            }
            next
        }
    }

    fun stopSession() {
        _state.value = ActiveQaSessionState()
        overlayController?.onSessionStopped()
    }
}
