package dev.buildgate.app.entities.notification.repository

import dev.buildgate.app.entities.notification.model.AppNotification
import dev.buildgate.app.shared.session.GlobalQaSession
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Process-wide bridge allowing Android's FirebaseMessagingService to publish FCM tokens
 * before or after Supabase Auth initializes; [SupabaseNotificationRepository] auto-registers
 * any received token once a user is authenticated.
 */
object PushTokenBridge {
    private val _token = MutableStateFlow<String?>(null)
    val tokenFlow: Flow<String?> = _token.asStateFlow()
    val currentToken: String? get() = _token.value

    fun onTokenReceived(token: String) {
        val cleaned = token.trim()
        if (cleaned.length >= 20) {
            _token.value = cleaned
        }
    }
}

interface NotificationRepository {
    fun getNotifications(): Flow<List<AppNotification>>
    suspend fun refresh()
    suspend fun markRead(notificationId: String)
    suspend fun markAllRead()
    suspend fun deleteNotification(notificationId: String)
    suspend fun registerPushToken(token: String, platform: String = "android"): Result<Unit>
}

class DemoNotificationRepository : NotificationRepository {
    private val state = MutableStateFlow(
        listOf(
            AppNotification(
                id = "notif_1",
                userId = "tester_1",
                type = "KARMA_BOUNTY",
                title = "Bug Bounty Earned! +25⚡ on Shatter Horde",
                body = "Developer accepted \"Frame dip during heavy enemy spawns\" (IN PROGRESS).",
                targetAppId = "app_1",
                targetFeedbackId = "fb_1",
                isRead = false,
                createdAtIso = "2026-11-27T18:00:00Z"
            ),
            AppNotification(
                id = "notif_2",
                userId = "tester_1",
                type = "FEEDBACK_REPLY",
                title = "MayaQA replied on \"Edge bento pieces feel tight\"",
                body = "Confirmed fixed on v1.3.2 — feels much smoother now!",
                targetAppId = "app_2",
                targetFeedbackId = "fb_2",
                isRead = true,
                createdAtIso = "2026-11-26T20:15:00Z"
            )
        )
    )

    override fun getNotifications(): Flow<List<AppNotification>> = state.asStateFlow()
    override suspend fun refresh() = Unit
    override suspend fun markRead(notificationId: String) {
        state.update { list -> list.map { if (it.id == notificationId) it.copy(isRead = true) else it } }
    }
    override suspend fun markAllRead() {
        state.update { list -> list.map { it.copy(isRead = true) } }
    }
    override suspend fun deleteNotification(notificationId: String) {
        state.update { list -> list.filterNot { it.id == notificationId } }
    }
    override suspend fun registerPushToken(token: String, platform: String): Result<Unit> = Result.success(Unit)
}

class SupabaseNotificationRepository(
    private val client: SupabaseClient
) : NotificationRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val state = MutableStateFlow<List<AppNotification>>(emptyList())
    private var pollJob: Job? = null

    init {
        scope.launch {
            client.auth.sessionStatus.collect { status ->
                when (status) {
                    is SessionStatus.Authenticated -> {
                        refresh()
                        startPolling()
                        PushTokenBridge.currentToken?.let { token ->
                            registerPushToken(token, "android")
                        }
                    }
                    is SessionStatus.NotAuthenticated -> {
                        pollJob?.cancel()
                        pollJob = null
                        state.value = emptyList()
                    }
                    else -> Unit
                }
            }
        }
        scope.launch {
            GlobalQaSession.resumeTick.collect {
                refresh()
                PushTokenBridge.currentToken?.let { token ->
                    registerPushToken(token, "android")
                }
            }
        }
        scope.launch {
            PushTokenBridge.tokenFlow.collect { token ->
                if (!token.isNullOrBlank()) {
                    registerPushToken(token, "android")
                }
            }
        }
    }

    private fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = scope.launch {
            while (isActive) {
                delay(15_000L)
                refresh()
            }
        }
    }

    override fun getNotifications(): Flow<List<AppNotification>> = state.asStateFlow()

    override suspend fun refresh() {
        runCatching { client.auth.awaitInitialization() }
        val uid = client.auth.currentUserOrNull()?.id ?: return
        runCatching {
            val rows = client.from("notifications").select {
                filter { eq("user_id", uid) }
                order("created_at", Order.DESCENDING)
                limit(50)
            }.decodeList<AppNotification>()
            state.value = rows
        }
    }

    override suspend fun markRead(notificationId: String) {
        val numericId = notificationId.toLongOrNull() ?: return
        state.update { list -> list.map { if (it.id == notificationId) it.copy(isRead = true) else it } }
        runCatching {
            client.from("notifications").update({
                set("is_read", true)
            }) {
                filter { eq("id", numericId) }
            }
        }
    }

    override suspend fun markAllRead() {
        val uid = client.auth.currentUserOrNull()?.id ?: return
        state.update { list -> list.map { it.copy(isRead = true) } }
        runCatching {
            client.from("notifications").update({
                set("is_read", true)
            }) {
                filter {
                    eq("user_id", uid)
                    eq("is_read", false)
                }
            }
        }
    }

    override suspend fun deleteNotification(notificationId: String) {
        val numericId = notificationId.toLongOrNull() ?: return
        state.update { list -> list.filterNot { it.id == notificationId } }
        runCatching {
            client.from("notifications").delete {
                filter { eq("id", numericId) }
            }
        }
    }

    override suspend fun registerPushToken(token: String, platform: String): Result<Unit> = runCatching {
        runCatching { client.auth.awaitInitialization() }
        if (client.auth.currentAccessTokenOrNull().isNullOrBlank()) {
            runCatching { client.auth.refreshCurrentSession() }
        }
        if (client.auth.currentUserOrNull() == null) {
            println("BuildGate FCM: skipping token registration (user not signed in yet)")
            return@runCatching
        }
        client.postgrest.rpc(
            "register_push_token",
            buildJsonObject {
                put("p_token", token.trim())
                put("p_platform", platform)
            }
        )
        println("BuildGate FCM: registered push token in Supabase ($platform)")
    }.onFailure { err ->
        println("BuildGate FCM: register_push_token failed: ${err.message}")
    }
}
