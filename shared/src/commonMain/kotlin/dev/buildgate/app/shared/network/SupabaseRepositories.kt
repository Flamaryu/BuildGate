package dev.buildgate.app.shared.network

import dev.buildgate.app.entities.applisting.model.AppBoostType
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.applisting.repository.AiGeneratedMissions
import dev.buildgate.app.entities.applisting.repository.AiMissionSuggestion
import dev.buildgate.app.entities.applisting.repository.AiPlayPacketContext
import dev.buildgate.app.entities.applisting.repository.AiPolishedPacket
import dev.buildgate.app.entities.applisting.repository.AppListingRepository
import dev.buildgate.app.entities.applisting.repository.GraduationResult
import dev.buildgate.app.entities.auth.model.AuthSession
import dev.buildgate.app.entities.auth.model.AuthUser
import dev.buildgate.app.entities.auth.repository.AuthRepository
import dev.buildgate.app.entities.auth.repository.DisplayNameAvailability
import dev.buildgate.app.entities.dailyverification.model.DailyVerification
import dev.buildgate.app.entities.dailyverification.model.VerificationMethod
import dev.buildgate.app.entities.enrollment.domain.VerificationOutcome
import dev.buildgate.app.entities.enrollment.model.Enrollment
import dev.buildgate.app.entities.enrollment.model.EnrollmentStatus
import dev.buildgate.app.entities.enrollment.model.ExternalTelemetrySummary
import dev.buildgate.app.entities.enrollment.model.TelemetryDeviceSpec
import dev.buildgate.app.entities.enrollment.model.TelemetryLabelCount
import dev.buildgate.app.entities.enrollment.repository.EnrollmentRepository
import dev.buildgate.app.entities.enrollment.repository.UnenrollOutcome
import dev.buildgate.app.entities.enrollment.repository.UnenrollReason
import dev.buildgate.app.entities.feedbackitem.model.FeedbackCategory
import dev.buildgate.app.entities.feedbackitem.model.FeedbackComment
import dev.buildgate.app.entities.feedbackitem.model.FeedbackItem
import dev.buildgate.app.entities.feedbackitem.model.FeedbackStatus
import dev.buildgate.app.entities.feedbackitem.repository.FeedbackRepository
import dev.buildgate.app.entities.feedbackitem.repository.StatusUpdateResult
import dev.buildgate.app.entities.testerprofile.model.DeveloperProfileLookupResult
import dev.buildgate.app.entities.testerprofile.model.DeveloperShowcaseItem
import dev.buildgate.app.entities.testerprofile.model.KarmaEntry
import dev.buildgate.app.entities.testerprofile.model.KarmaReason
import dev.buildgate.app.entities.testerprofile.model.PublicDeveloperProfile
import dev.buildgate.app.entities.testerprofile.model.SocialLinks
import dev.buildgate.app.entities.testerprofile.model.TesterRecord
import dev.buildgate.app.entities.testerprofile.model.TesterProfile
import dev.buildgate.app.entities.testmission.model.TestMission
import dev.buildgate.app.shared.platform.DeviceMetadata
import dev.buildgate.app.shared.time.BuildGateClock
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.storage
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.isSuccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

@Serializable
private data class InsertAppListingPayload(
    @SerialName("owner_id") val ownerId: String,
    @SerialName("package_name") val packageName: String,
    val title: String,
    @SerialName("short_summary") val shortSummary: String,
    @SerialName("play_store_opt_in_url") val playStoreOptInUrl: String,
    @SerialName("google_group_url") val googleGroupUrl: String,
    @SerialName("deep_link_scheme") val deepLinkScheme: String? = null,
    @SerialName("collect_device_specs") val collectDeviceSpecs: Boolean = false,
    @SerialName("current_build_version") val currentBuildVersion: String,
    @SerialName("min_version_code") val minVersionCode: Long,
    @SerialName("target_days") val targetDays: Int,
    @SerialName("target_testers") val targetTesters: Int,
    val category: String,
    @SerialName("icon_url") val iconUrl: String? = null
)

@Serializable
private data class InsertMissionPayload(
    @SerialName("app_id") val appId: Long,
    @SerialName("build_version") val buildVersion: String,
    val title: String,
    val instructions: String,
    @SerialName("is_required") val isRequired: Boolean
)

@Serializable
private data class InsertFeedbackPayload(
    @SerialName("app_id") val appId: Long,
    @SerialName("author_id") val authorId: String,
    @SerialName("build_version") val buildVersion: String,
    val category: String,
    val title: String,
    val description: String,
    @SerialName("device_metadata") val deviceMetadata: DeviceMetadata,
    @SerialName("screenshot_path") val screenshotPath: String? = null,
    @SerialName("video_clip_path") val videoClipPath: String? = null,
    @SerialName("media_duration_ms") val mediaDurationMs: Int? = null
)

private val lenientJson = Json { ignoreUnknownKeys = true }

/**
 * Named one by one because a signed-in app must keep working when the private columns
 * (email, devices) can no longer be read. Do not add a column here in the same release
 * as the migration that creates it: selecting a missing column fails sign-in.
 */
private val OwnProfileColumns = Columns.list(
    "id", "username", "karma_points", "trusted_score", "completed_campaigns_count",
    "notify_community_launches", "notify_new_apps_digest", "timezone_offset_minutes",
    "bio", "avatar_url", "website_url", "github_url", "x_url", "play_developer_url", "is_profile_public"
)

@Serializable
private data class OwnDevicesRow(@SerialName("registered_devices") val devices: List<DeviceMetadata> = emptyList())

class SupabaseAuthRepository(
    private val client: SupabaseClient
) : AuthRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sessionState = MutableStateFlow(AuthSession(isLoggedIn = false, isDemoMode = false))
    private val ledgerCache = MutableStateFlow<List<KarmaEntry>>(emptyList())

    init {
        scope.launch {
            client.auth.sessionStatus.collect { status ->
                when (status) {
                    is SessionStatus.Authenticated -> {
                        val user = status.session.user
                        if (user != null) {
                            val profile = fetchProfile(user.id)
                            refreshLedger(user.id)
                            val providers = user.identities?.map { it.provider.lowercase() }.orEmpty()
                            val hasGoogle = providers.contains("google")
                            val hasEmail = providers.contains("email") || providers.isEmpty()
                            sessionState.value = AuthSession(
                                accessToken = status.session.accessToken,
                                user = AuthUser(
                                    id = user.id,
                                    email = user.email ?: "",
                                    isGoogleLinked = hasGoogle,
                                    hasEmailProvider = hasEmail
                                ),
                                profile = profile,
                                isLoggedIn = true,
                                isDemoMode = false,
                                isPasswordRecoveryPending = sessionState.value.isPasswordRecoveryPending
                            )
                        }
                    }
                    is SessionStatus.NotAuthenticated -> {
                        sessionState.value = AuthSession(isLoggedIn = false, isDemoMode = false)
                    }
                    else -> {
                        // Keep last known session during Initializing / RefreshFailure so background
                        // overlay actions don't falsely treat an authenticated user as signed out.
                    }
                }
            }
        }
    }

    private suspend fun fetchProfile(uid: String): TesterProfile? = runCatching {
        client.from("profiles")
            .select(columns = OwnProfileColumns) { filter { eq("id", uid) } }
            .decodeSingleOrNull<TesterProfile>()
            ?.copy(registeredDevices = fetchOwnDevices(uid))
    }.getOrNull()

    /** The fallback reads the column directly, for servers without get_own_devices() yet. */
    private suspend fun fetchOwnDevices(uid: String): List<DeviceMetadata> = runCatching {
        val response = client.postgrest.rpc("get_own_devices")
        lenientJson.decodeFromString(ListSerializer(DeviceMetadata.serializer()), response.data)
    }.getOrElse {
        client.from("profiles")
            .select(columns = Columns.list("registered_devices")) { filter { eq("id", uid) } }
            .decodeSingleOrNull<OwnDevicesRow>()
            ?.devices.orEmpty()
    }

    private suspend fun refreshLedger(uid: String) {
        runCatching {
            val rows = client.from("karma_ledger")
                .select {
                    filter { eq("user_id", uid) }
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<KarmaEntry>()
            ledgerCache.value = rows
        }
    }

    override fun getAuthSession(): Flow<AuthSession> = sessionState.asStateFlow()

    override fun getKarmaLedger(userId: String): Flow<List<KarmaEntry>> =
        ledgerCache.map { list -> list.filter { it.userId == userId } }

    override suspend fun checkDisplayNameAvailability(displayName: String): DisplayNameAvailability {
        val clean = displayName.trim()
        if (clean.length < 2) {
            return DisplayNameAvailability(clean, isAvailable = false, errorMessage = "Display name must be at least 2 characters.")
        }
        return runCatching {
            val json = client.postgrest.rpc(
                "check_display_name_availability",
                buildJsonObject { put("p_display_name", clean) }
            ).decodeAs<JsonObject>()
            val available = json["available"]?.jsonPrimitive?.booleanOrNull ?: false
            val err = json["error"]?.jsonPrimitive?.content
            val suggestions = (json["suggestions"] as? kotlinx.serialization.json.JsonArray)
                ?.mapNotNull { it.jsonPrimitive.content.takeIf { s -> s.isNotBlank() } }
                ?: emptyList()
            DisplayNameAvailability(
                query = clean,
                isAvailable = available,
                suggestions = suggestions,
                errorMessage = err
            )
        }.getOrElse {
            DisplayNameAvailability(clean, isAvailable = true)
        }
    }

    override suspend fun signInWithGoogle(): Result<AuthSession> = runCatching {
        client.auth.signInWith(Google)
        sessionState.value
    }

    override suspend fun signInWithEmail(email: String, pass: String): Result<AuthSession> = runCatching {
        client.auth.signInWith(Email) {
            this.email = email.trim()
            this.password = pass
        }
        val currentSession = client.auth.currentSessionOrNull()
        val user = currentSession?.user ?: client.auth.currentUserOrNull()
        if (user != null) {
            val profile = fetchProfile(user.id)
            refreshLedger(user.id)
            val providers = user.identities?.map { it.provider.lowercase() }.orEmpty()
            val resolved = AuthSession(
                accessToken = currentSession?.accessToken,
                user = AuthUser(
                    id = user.id,
                    email = user.email ?: email.trim(),
                    isGoogleLinked = providers.contains("google"),
                    hasEmailProvider = providers.contains("email") || providers.isEmpty()
                ),
                profile = profile,
                isLoggedIn = true,
                isDemoMode = false
            )
            sessionState.value = resolved
            resolved
        } else {
            sessionState.value
        }
    }

    override suspend fun signUpWithEmail(email: String, pass: String, username: String): Result<AuthSession> = runCatching {
        client.auth.signUpWith(Email) {
            this.email = email.trim()
            this.password = pass
            this.data = buildJsonObject {
                put("username", username.trim())
            }
        }
        sessionState.value
    }

    override suspend fun sendPasswordResetEmail(email: String, redirectUrl: String?): Result<Unit> = runCatching {
        val clean = email.trim()
        require(clean.isNotBlank() && clean.contains("@")) { "Enter a valid email address." }
        client.auth.resetPasswordForEmail(email = clean, redirectUrl = redirectUrl)
    }

    override suspend fun updateDisplayName(newUsername: String): Result<String> = runCatching {
        val clean = newUsername.trim()
        require(clean.length in 2..32) { "Handle must be between 2 and 32 characters." }
        val updated = client.postgrest.rpc(
            "update_own_username",
            buildJsonObject { put("p_username", clean) }
        ).decodeAs<String>()
        refreshProfile()
        updated
    }

    override suspend fun updateEmail(newEmail: String): Result<Unit> = runCatching {
        val clean = newEmail.trim()
        require(clean.isNotBlank() && clean.contains("@")) { "Enter a valid email address." }
        client.auth.updateUser {
            this.email = clean
        }
        refreshProfile()
    }

    override suspend fun updatePassword(newPassword: String): Result<Unit> = runCatching {
        require(newPassword.length >= 6) { "Password must be at least 6 characters." }
        client.auth.updateUser {
            this.password = newPassword
        }
        sessionState.update { it.copy(isPasswordRecoveryPending = false) }
        refreshProfile()
    }

    override suspend fun linkGoogleIdentity(): Result<Unit> = runCatching {
        client.auth.linkIdentity(Google)
    }

    override suspend fun updateCommunityLaunchAlerts(enabled: Boolean): Result<Boolean> = runCatching {
        runCatching { client.auth.awaitInitialization() }
        client.postgrest.rpc(
            "update_notification_preferences",
            buildJsonObject {
                put("p_notify_community_launches", enabled)
                put("p_timezone_offset_minutes", dev.buildgate.app.shared.platform.getPlatformVerifier().getLocalTimezoneOffsetMinutes())
            }
        )
        sessionState.update { current ->
            val p = current.profile
            if (p != null) current.copy(profile = p.copy(notifyCommunityLaunches = enabled)) else current
        }
        enabled
    }

    override suspend fun updateNewAppsDigestAlerts(enabled: Boolean): Result<Boolean> = runCatching {
        runCatching { client.auth.awaitInitialization() }
        client.postgrest.rpc(
            "update_notification_preferences",
            buildJsonObject {
                put("p_notify_new_apps_digest", enabled)
                put("p_timezone_offset_minutes", dev.buildgate.app.shared.platform.getPlatformVerifier().getLocalTimezoneOffsetMinutes())
            }
        )
        sessionState.update { current ->
            val p = current.profile
            if (p != null) current.copy(profile = p.copy(notifyNewAppsDigest = enabled)) else current
        }
        enabled
    }

    override suspend fun syncTimezoneOffset(offsetMinutes: Int) {
        val current = sessionState.value
        val profile = current.profile ?: return
        val clamped = offsetMinutes.coerceIn(-720, 840)
        if (profile.timezoneOffsetMinutes == clamped) return
        runCatching {
            client.postgrest.rpc(
                "update_notification_preferences",
                buildJsonObject { put("p_timezone_offset_minutes", clamped) }
            )
            sessionState.update { cur ->
                val p = cur.profile
                if (p != null) cur.copy(profile = p.copy(timezoneOffsetMinutes = clamped)) else cur
            }
        }
    }

    override suspend fun createWebHubHandoffUrl(redirectTo: String): String {
        val fallback = redirectTo.ifBlank { "https://buildgatehub.com/hub" }
        return runCatching {
            runCatching { client.auth.awaitInitialization() }
            val token = client.auth.currentAccessTokenOrNull()
            if (token.isNullOrBlank()) return fallback
            val response = client.functions.invoke(
                function = "create-hub-handoff",
                body = buildJsonObject { put("redirect_to", fallback) }
            )
            val payload = response.body<JsonObject>()
            payload["url"]?.jsonPrimitive?.content?.takeIf { it.startsWith("https://") } ?: fallback
        }.getOrDefault(fallback)
    }

    override fun clearPasswordRecoveryPending() {
        sessionState.update { it.copy(isPasswordRecoveryPending = false) }
    }

    override suspend fun registerCurrentDevice(device: DeviceMetadata) {
        val current = sessionState.value
        val profile = current.profile ?: return
        // Quietly keep user's local timezone synced for 11 AM / 6 PM local daily digests
        runCatching {
            syncTimezoneOffset(dev.buildgate.app.shared.platform.getPlatformVerifier().getLocalTimezoneOffsetMinutes())
        }
        if (profile.registeredDevices.any { it.model == device.model && it.osVersion == device.osVersion }) return
        val updatedDevices = profile.registeredDevices + device
        runCatching {
            client.from("profiles").update(
                { set("registered_devices", updatedDevices) }
            ) {
                filter { eq("id", profile.id) }
            }
            sessionState.value = current.copy(profile = profile.copy(registeredDevices = updatedDevices))
        }
    }

    override suspend fun awardKarma(userId: String, delta: Int, reason: KarmaReason, appId: String?, note: String) {
        // In live mode, Karma is mutated server-side by complete_test_session / triage_feedback_with_bounty RPCs;
        // refresh profile & ledger from Postgres to stay strictly synchronized.
        val refreshed = fetchProfile(userId)
        refreshLedger(userId)
        if (refreshed != null && sessionState.value.user?.id == userId) {
            sessionState.value = sessionState.value.copy(profile = refreshed)
        }
    }

    override suspend fun refreshProfile() {
        val uid = sessionState.value.user?.id ?: client.auth.currentUserOrNull()?.id ?: return
        val refreshed = fetchProfile(uid)
        refreshLedger(uid)
        if (refreshed != null && sessionState.value.user?.id == uid) {
            sessionState.value = sessionState.value.copy(profile = refreshed)
        }
    }

    override suspend fun handleAuthCallbackUri(uri: String): Boolean = runCatching {
        val isRecovery = uri.contains("type=recovery", ignoreCase = true)
        val query = uri.substringAfter("?", "").substringBefore("#")
        val code = query.split("&").firstOrNull { it.startsWith("code=") }?.substringAfter("code=")
        if (!code.isNullOrBlank()) {
            if (isRecovery) {
                sessionState.update { it.copy(isPasswordRecoveryPending = true) }
            }
            client.auth.exchangeCodeForSession(code)
            return@runCatching true
        }
        val fragment = uri.substringAfter("#", "")
        if (fragment.contains("access_token=")) {
            val params = fragment.split("&").associate {
                it.substringBefore("=") to it.substringAfter("=", "")
            }
            val accessToken = params["access_token"].orEmpty()
            val refreshToken = params["refresh_token"].orEmpty()
            if (accessToken.isNotBlank()) {
                if (isRecovery || params["type"].equals("recovery", ignoreCase = true)) {
                    sessionState.update { it.copy(isPasswordRecoveryPending = true) }
                }
                client.auth.importAuthToken(
                    accessToken = accessToken,
                    refreshToken = refreshToken
                )
                return@runCatching true
            }
        }
        false
    }.getOrDefault(false)

    override suspend fun signOut() {
        runCatching { client.auth.signOut() }
        sessionState.value = AuthSession(isLoggedIn = false, isDemoMode = false)
    }

    override suspend fun deleteAccount(): Result<Unit> = runCatching {
        client.postgrest.rpc("delete_own_account")
        runCatching { client.auth.signOut() }
        ledgerCache.value = emptyList()
        sessionState.value = AuthSession(isLoggedIn = false, isDemoMode = false)
    }
}

class SupabaseAppListingRepository(
    private val client: SupabaseClient
) : AppListingRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val listingsState = MutableStateFlow<List<AppListing>>(emptyList())
    private val missionsState = MutableStateFlow<List<TestMission>>(emptyList())

    init {
        scope.launch { refreshAll() }
        scope.launch {
            client.auth.sessionStatus.collect { status ->
                if (status is SessionStatus.Authenticated || status is SessionStatus.NotAuthenticated) {
                    refreshAll()
                }
            }
        }
    }

    override suspend fun refresh() = refreshAll()

    private suspend fun refreshAll() {
        runCatching {
            listingsState.value = client.from("app_discovery_feed")
                .select()
                .decodeList<AppListing>()
                .sortedByDescending { it.discoveryScore }
        }
        runCatching {
            missionsState.value = client.from("test_missions")
                .select()
                .decodeList<TestMission>()
        }
    }

    override fun getListings(): Flow<List<AppListing>> = listingsState.asStateFlow()

    override fun observeListingByIdOrPackage(idOrPackage: String): Flow<AppListing?> =
        listingsState.map { list -> list.find { it.id == idOrPackage || it.packageName == idOrPackage } }

    override suspend fun getListingById(id: String): AppListing? {
        if (listingsState.value.isEmpty()) refreshAll()
        return listingsState.value.find { it.id == id || it.packageName == id }
    }

    override suspend fun getListingByPackage(packageName: String): AppListing? {
        if (listingsState.value.isEmpty()) refreshAll()
        return listingsState.value.find { it.packageName == packageName }
    }

    override suspend fun createListing(listing: AppListing): AppListing {
        val created = client.from("app_listings").insert(
            InsertAppListingPayload(
                ownerId = listing.ownerId,
                packageName = listing.packageName,
                title = listing.title,
                shortSummary = listing.shortSummary,
                playStoreOptInUrl = listing.playStoreOptInUrl,
                googleGroupUrl = listing.googleGroupUrl,
                deepLinkScheme = listing.deepLinkScheme,
                collectDeviceSpecs = listing.collectDeviceSpecs,
                currentBuildVersion = listing.currentBuildVersion,
                minVersionCode = listing.minVersionCode,
                targetDays = listing.targetDays,
                targetTesters = listing.targetTesters,
                category = listing.category,
                iconUrl = listing.iconUrl
            )
        ) {
            select()
        }.decodeSingle<AppListing>()
        refreshAll()
        return created
    }

    override suspend fun updateListing(listing: AppListing): AppListing {
        val numericId = listing.id.toLongOrNull()
            ?: error("Cannot update listing without a valid numeric ID")
        val updated = client.from("app_listings").update({
            set("title", listing.title)
            set("short_summary", listing.shortSummary)
            set("play_store_opt_in_url", listing.playStoreOptInUrl)
            set("google_group_url", listing.googleGroupUrl)
            set("deep_link_scheme", listing.deepLinkScheme)
            set("collect_device_specs", listing.collectDeviceSpecs)
            set("current_build_version", listing.currentBuildVersion)
            set("min_version_code", listing.minVersionCode)
            set("target_days", listing.targetDays)
            set("target_testers", listing.targetTesters)
            set("category", listing.category)
            set("icon_url", listing.iconUrl)
        }) {
            filter { eq("id", numericId) }
            select()
        }.decodeSingle<AppListing>()
        refreshAll()
        return updated
    }

    override suspend fun uploadAppIcon(
        packageName: String,
        bytes: ByteArray,
        fileName: String,
        mimeType: String
    ): Result<String> = runCatching {
        var accessToken = client.auth.currentAccessTokenOrNull()
        if (accessToken.isNullOrBlank()) {
            runCatching { client.auth.refreshCurrentSession() }
            accessToken = client.auth.currentAccessTokenOrNull()
        }
        val cleanPkg = packageName.trim().lowercase().replace(Regex("[^a-z0-9._-]"), "_").ifBlank { "app" }
        val r2Url = if (!accessToken.isNullOrBlank()) {
            runCatching {
                val http = HttpClient {
                    install(HttpTimeout) {
                        requestTimeoutMillis = 45_000L
                        connectTimeoutMillis = 15_000L
                        socketTimeoutMillis = 45_000L
                    }
                }
                try {
                    val response = http.post("https://buildgatehub.com/api/media/upload") {
                        parameter("appId", "icons_$cleanPkg")
                        parameter("fileName", fileName)
                        header("Authorization", "Bearer $accessToken")
                        setBody(ByteArrayContent(bytes, ContentType.parse(mimeType)))
                    }
                    if (response.status.isSuccess()) {
                        val rawJson = response.body<String>()
                        kotlinx.serialization.json.Json.parseToJsonElement(rawJson)
                            .let { it as? JsonObject }
                            ?.get("url")?.jsonPrimitive?.content
                    } else null
                } finally {
                    http.close()
                }
            }.getOrNull()
        } else null

        if (!r2Url.isNullOrBlank()) return@runCatching r2Url

        val uid = client.auth.currentUserOrNull()?.id ?: error("Please sign in to upload an app icon.")
        val bucket = client.storage.from("feedback-media")
        val path = "$uid/icons_${cleanPkg}/${BuildGateClock.nowEpochMs()}_$fileName"
        bucket.upload(path, bytes) { upsert = true }
        bucket.publicUrl(path)
    }

    override suspend fun startPlayCohortClock(appId: String, externalTestersCount: Int): Result<Unit> = runCatching {
        runCatching { client.auth.awaitInitialization() }
        val numericAppId = appId.toLongOrNull() ?: error("Invalid app ID")
        client.postgrest.rpc(
            "start_play_cohort_clock",
            buildJsonObject {
                put("p_app_id", numericAppId)
                put("p_external_testers", externalTestersCount.coerceIn(0, 50))
            }
        )
        refreshAll()
    }

    override suspend fun markAppGraduated(
        appId: String,
        productionPlayUrl: String?,
        graduationNote: String?
    ): Result<GraduationResult> = runCatching {
        runCatching { client.auth.awaitInitialization() }
        val numericAppId = appId.toLongOrNull() ?: error("Invalid app ID")
        val token = client.auth.currentAccessTokenOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: error("Please sign in again before graduating your app.")
        val rawBase = client.supabaseUrl.trim().trimEnd('/')
        val baseUrl = if (rawBase.startsWith("http://") || rawBase.startsWith("https://")) rawBase else "https://$rawBase"
        val bodyJson = buildJsonObject {
            put("app_id", numericAppId)
            productionPlayUrl?.takeIf { it.isNotBlank() }?.let { put("production_play_url", it.trim()) }
            graduationNote?.takeIf { it.isNotBlank() }?.let { put("graduation_note", it.trim()) }
        }.toString()

        val http = HttpClient {
            install(HttpTimeout) {
                requestTimeoutMillis = 20_000
                connectTimeoutMillis = 10_000
            }
        }
        val (statusOk, responseText) = try {
            val response = http.post("$baseUrl/functions/v1/verify-and-graduate-app") {
                header("Authorization", "Bearer $token")
                header("apikey", client.supabaseKey)
                setBody(ByteArrayContent(bodyJson.encodeToByteArray(), ContentType.Application.Json))
            }
            response.status.isSuccess() to response.bodyAsText()
        } finally {
            http.close()
        }

        val payload = runCatching { Json.parseToJsonElement(responseText).jsonObject }.getOrNull()
        val okFlag = payload?.get("ok")?.jsonPrimitive?.content == "true"
        if (!statusOk || !okFlag) {
            val errMsg = payload?.get("error")?.jsonPrimitive?.content
                ?.takeIf { it.isNotBlank() }
                ?: "Could not verify your app on Google Play Store right now."
            error(errMsg)
        }

        refreshAll()
        GraduationResult(
            verifiedPlayTitle = payload?.get("verified_play_title")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() },
            notifiedTesters = payload?.get("notified_testers")?.jsonPrimitive?.intOrNull ?: 0,
            notifiedCommunity = payload?.get("notified_community")?.jsonPrimitive?.intOrNull ?: 0,
            bonusesAwardedCount = payload?.get("bonuses_awarded_count")?.jsonPrimitive?.intOrNull ?: 0,
            totalBonusKarma = payload?.get("total_bonus_karma")?.jsonPrimitive?.intOrNull ?: 0
        )
    }

    override suspend fun updateGraduatedAppNote(
        appId: String,
        graduationNote: String?
    ): Result<Unit> = runCatching {
        runCatching { client.auth.awaitInitialization() }
        val numericAppId = appId.toLongOrNull() ?: error("Invalid app ID")
        client.postgrest.rpc(
            "update_graduated_app_note",
            buildJsonObject {
                put("p_app_id", numericAppId)
                graduationNote?.takeIf { it.isNotBlank() }?.let { put("p_graduation_note", it.trim()) }
            }
        )
        refreshAll()
    }

    override suspend fun closeAppTesting(appId: String): Result<Unit> = runCatching {
        runCatching { client.auth.awaitInitialization() }
        val numericAppId = appId.toLongOrNull() ?: error("Invalid app ID")
        client.postgrest.rpc("close_app_testing", buildJsonObject { put("p_app_id", numericAppId) })
        refreshAll()
    }

    override suspend fun reopenAppForBetaTesting(
        appId: String,
        newBuildVersion: String?,
        targetDays: Int?
    ): Result<Unit> = runCatching {
        runCatching { client.auth.awaitInitialization() }
        val numericAppId = appId.toLongOrNull() ?: error("Invalid app ID")
        client.postgrest.rpc(
            "reopen_app_for_beta_testing",
            buildJsonObject {
                put("p_app_id", numericAppId)
                newBuildVersion?.takeIf { it.isNotBlank() }?.let { put("p_new_build_version", it.trim()) }
                targetDays?.let { put("p_target_days", it.coerceIn(14, 30)) }
            }
        )
        refreshAll()
    }

    private suspend fun invokeAiQaAssistant(body: JsonObject): JsonObject {
        runCatching { client.auth.awaitInitialization() }
        val token = client.auth.currentAccessTokenOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: error("Please sign in to use Gemini AI features.")
        val rawBase = client.supabaseUrl.trim().trimEnd('/')
        val baseUrl = if (rawBase.startsWith("http://") || rawBase.startsWith("https://")) rawBase else "https://$rawBase"
        val http = HttpClient {
            install(HttpTimeout) {
                requestTimeoutMillis = 25_000
                connectTimeoutMillis = 10_000
            }
        }
        val (statusOk, responseText) = try {
            val response = http.post("$baseUrl/functions/v1/ai-qa-assistant") {
                header("Authorization", "Bearer $token")
                header("apikey", client.supabaseKey)
                setBody(ByteArrayContent(body.toString().encodeToByteArray(), ContentType.Application.Json))
            }
            response.status.isSuccess() to response.bodyAsText()
        } finally {
            http.close()
        }
        val payload = runCatching { Json.parseToJsonElement(responseText).jsonObject }.getOrNull()
        val okFlag = payload?.get("ok")?.jsonPrimitive?.content == "true"
        if (!statusOk || !okFlag || payload == null) {
            val errMsg = payload?.get("error")?.jsonPrimitive?.content
                ?.takeIf { it.isNotBlank() }
                ?: "AI assistant couldn't complete that request right now."
            error(errMsg)
        }
        return payload
    }

    override suspend fun polishPlayPacketWithAi(context: AiPlayPacketContext): Result<AiPolishedPacket> = runCatching {
        val body = buildJsonObject {
            put("action", "polish_play_packet")
            context.appId?.toLongOrNull()?.let { put("app_id", it) }
            put(
                "context",
                buildJsonObject {
                    put("app_title", context.appTitle)
                    put("category", context.category)
                    put("short_summary", context.shortSummary)
                    put("build_version", context.buildVersion)
                    put("target_days", context.targetDays)
                    put("buildgate_testers", context.buildGateTesters)
                    put("external_testers", context.externalTesters)
                    put("completed_testers", context.completedTesters)
                    put("total_verified_sessions", context.totalVerifiedSessions)
                    put("mission_titles", JsonArray(context.missionTitles.map { JsonPrimitive(it) }))
                    put("bug_count", context.bugCount)
                    put("ux_count", context.uxCount)
                    put("idea_count", context.ideaCount)
                    put("fixed_titles", JsonArray(context.fixedTitles.map { JsonPrimitive(it) }))
                    put("open_count", context.openCount)
                    put("distinct_devices", JsonArray(context.distinctDevices.map { JsonPrimitive(it) }))
                }
            )
        }
        val payload = invokeAiQaAssistant(body)
        val answersObj = payload["answers"]?.jsonObject ?: error("AI response missing answers.")
        val list = listOf("q1", "q2", "q3", "q4", "q5", "q6").map { key ->
            answersObj[key]?.jsonPrimitive?.content?.trim().orEmpty()
        }
        if (list.any { it.isBlank() }) error("AI returned incomplete answers. Please try again.")
        AiPolishedPacket(
            answers = list,
            remainingToday = payload["remaining_today"]?.jsonPrimitive?.intOrNull
        )
    }

    override suspend fun generateQaMissionsWithAi(
        appId: String?,
        appTitle: String,
        category: String,
        shortSummary: String,
        buildVersion: String,
        releaseNotes: String,
        existingMissionTitles: List<String>,
        count: Int
    ): Result<AiGeneratedMissions> = runCatching {
        val body = buildJsonObject {
            put("action", "generate_missions")
            appId?.toLongOrNull()?.let { put("app_id", it) }
            put("app_title", appTitle)
            put("category", category)
            put("short_summary", shortSummary)
            put("build_version", buildVersion)
            put("release_notes", releaseNotes)
            put("count", count.coerceIn(1, 5))
            put("existing_mission_titles", JsonArray(existingMissionTitles.map { JsonPrimitive(it) }))
        }
        val payload = invokeAiQaAssistant(body)
        val missionsArr = payload["missions"]?.jsonArray ?: error("AI response missing missions.")
        val parsed = missionsArr.mapNotNull { el ->
            val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val title = obj["title"]?.jsonPrimitive?.content?.trim().orEmpty()
            val instructions = obj["instructions"]?.jsonPrimitive?.content?.trim().orEmpty()
            val isRequired = obj["is_required"]?.jsonPrimitive?.booleanOrNull ?: false
            if (title.isBlank() || instructions.isBlank()) null
            else AiMissionSuggestion(title = title, instructions = instructions, isRequired = isRequired)
        }
        if (parsed.isEmpty()) error("AI returned no usable missions.")
        AiGeneratedMissions(
            missions = parsed,
            remainingToday = payload["remaining_today"]?.jsonPrimitive?.intOrNull
        )
    }

    private val localTranslationCache = mutableMapOf<String, String>()

    override suspend fun translateText(
        text: String,
        targetLang: String,
        appId: String?
    ): Result<String> = runCatching {
        val cleanText = text.trim()
        val cleanLang = targetLang.trim().lowercase().ifBlank { "en" }
        if (cleanText.isBlank()) return@runCatching cleanText
        val cacheKey = "$cleanLang::$cleanText"
        localTranslationCache[cacheKey]?.let { return@runCatching it }

        val body = buildJsonObject {
            put("action", "translate")
            put("text", cleanText.take(2000))
            put("target_lang", cleanLang)
            appId?.toLongOrNull()?.let { put("app_id", it) }
        }
        val payload = invokeAiQaAssistant(body)
        val translated = payload["translated_text"]?.jsonPrimitive?.content?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: error("Translation returned empty text.")
        localTranslationCache[cacheKey] = translated
        translated
    }

    private fun parseDeveloperProfileResult(payload: JsonObject): DeveloperProfileLookupResult {
        val found = payload["found"]?.jsonPrimitive?.booleanOrNull == true
        val isPrivate = payload["is_private"]?.jsonPrimitive?.booleanOrNull == true
        val isOwner = payload["is_owner"]?.jsonPrimitive?.booleanOrNull == true
        if (!found) {
            return DeveloperProfileLookupResult(found = false, isPrivate = isPrivate, isOwner = isOwner)
        }
        val profObj = payload["profile"]?.let { runCatching { it.jsonObject }.getOrNull() }
            ?: return DeveloperProfileLookupResult(found = false)

        fun JsonObject.optStr(key: String): String? =
            this[key]?.jsonPrimitive?.content?.takeIf { it != "null" && it.isNotBlank() }

        val profile = PublicDeveloperProfile(
            id = profObj.optStr("id").orEmpty(),
            username = profObj.optStr("username") ?: "Developer",
            bio = profObj["bio"]?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty(),
            avatarUrl = profObj.optStr("avatar_url"),
            websiteUrl = profObj.optStr("website_url"),
            githubUrl = profObj.optStr("github_url"),
            xUrl = profObj.optStr("x_url"),
            blueskyUrl = profObj.optStr("bluesky_url"),
            mastodonUrl = profObj.optStr("mastodon_url"),
            redditUrl = profObj.optStr("reddit_url"),
            playDeveloperUrl = profObj.optStr("play_developer_url"),
            isProfilePublic = profObj["is_profile_public"]?.jsonPrimitive?.booleanOrNull ?: true,
            karmaPoints = profObj["karma_points"]?.jsonPrimitive?.intOrNull ?: 50,
            trustedScore = profObj["trusted_score"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 5.0,
            completedCampaignsCount = profObj["completed_campaigns_count"]?.jsonPrimitive?.intOrNull ?: 0,
            memberSinceIso = profObj.optStr("member_since").orEmpty(),
            appsPublishedCount = profObj["apps_published_count"]?.jsonPrimitive?.intOrNull ?: 0,
            appsGraduatedCount = profObj["apps_graduated_count"]?.jsonPrimitive?.intOrNull ?: 0,
            playVerifiedCount = profObj["play_verified_count"]?.jsonPrimitive?.intOrNull ?: 0,
            bugsTriagedCount = profObj["bugs_triaged_count"]?.jsonPrimitive?.intOrNull ?: 0,
            reportsFiledCount = profObj["reports_filed_count"]?.jsonPrimitive?.intOrNull ?: 0,
            testersHelpedCount = profObj["testers_helped_count"]?.jsonPrimitive?.intOrNull ?: 0,
            featuredAppRef = profObj.optStr("featured_app_ref"),
            founderNumber = profObj["founder_number"]?.jsonPrimitive?.intOrNull
        )

        val showcaseItems = payload["showcase_items"]
            ?.let { runCatching { it.jsonArray }.getOrNull() }
            ?.mapNotNull { el ->
                val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                val title = obj.optStr("title") ?: return@mapNotNull null
                val playUrl = obj.optStr("play_store_url") ?: return@mapNotNull null
                val shots = obj["screenshot_urls"]
                    ?.let { runCatching { it.jsonArray }.getOrNull() }
                    ?.mapNotNull { s -> s.jsonPrimitive.content.takeIf { it != "null" && it.startsWith("https://") } }
                    .orEmpty()
                DeveloperShowcaseItem(
                    id = obj.optStr("id").orEmpty(),
                    ownerId = obj.optStr("owner_id").orEmpty(),
                    title = title,
                    packageName = obj.optStr("package_name"),
                    playStoreUrl = playUrl,
                    shortDescription = obj["short_description"]?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty(),
                    iconUrl = obj.optStr("icon_url"),
                    screenshotUrls = shots,
                    sortOrder = obj["sort_order"]?.jsonPrimitive?.intOrNull ?: 0,
                    createdAtIso = obj.optStr("created_at").orEmpty()
                )
            }
            .orEmpty()

        return DeveloperProfileLookupResult(
            found = true,
            isPrivate = false,
            isOwner = isOwner,
            profile = profile,
            showcaseItems = showcaseItems,
            supportsReddit = "reddit_url" in profObj
        )
    }

    override suspend fun getPublicDeveloperProfile(handleOrId: String): Result<DeveloperProfileLookupResult> = runCatching {
        runCatching { client.auth.awaitInitialization() }
        val response = client.postgrest.rpc(
            "get_public_developer_profile",
            buildJsonObject { put("p_handle_or_id", handleOrId.trim()) }
        )
        val payload = Json.parseToJsonElement(response.data).jsonObject
        parseDeveloperProfileResult(payload)
    }

    override suspend fun updateDeveloperProfile(
        bio: String,
        avatarUrl: String?,
        websiteUrl: String?,
        githubUrl: String?,
        xUrl: String?,
        playDeveloperUrl: String?,
        isProfilePublic: Boolean,
        socialLinks: SocialLinks
    ): Result<DeveloperProfileLookupResult> = runCatching {
        runCatching { client.auth.awaitInitialization() }
        val response = client.postgrest.rpc(
            "update_developer_profile",
            buildJsonObject {
                put("p_bio", bio.trim())
                avatarUrl?.takeIf { it.isNotBlank() }?.let { put("p_avatar_url", it.trim()) }
                websiteUrl?.takeIf { it.isNotBlank() }?.let { put("p_website_url", it.trim()) }
                githubUrl?.takeIf { it.isNotBlank() }?.let { put("p_github_url", it.trim()) }
                xUrl?.takeIf { it.isNotBlank() }?.let { put("p_x_url", it.trim()) }
                playDeveloperUrl?.takeIf { it.isNotBlank() }?.let { put("p_play_developer_url", it.trim()) }
                put("p_is_profile_public", isProfilePublic)
                // Sent even when empty: the server reads a missing link as "keep it".
                put("p_bluesky_url", socialLinks.bluesky)
                put("p_mastodon_url", socialLinks.mastodon)
                // Sending a name the server does not know would make the whole save fail.
                socialLinks.reddit?.let { put("p_reddit_url", it) }
            }
        )
        refreshAll()
        val payload = Json.parseToJsonElement(response.data).jsonObject
        parseDeveloperProfileResult(payload)
    }

    override suspend fun getTesterRecord(handleOrId: String): TesterRecord? = runCatching {
        runCatching { client.auth.awaitInitialization() }
        val response = client.postgrest.rpc(
            "get_public_tester_record",
            buildJsonObject { put("p_handle_or_id", handleOrId.trim()) }
        )
        val payload = Json.parseToJsonElement(response.data).jsonObject
        if (payload["found"]?.jsonPrimitive?.booleanOrNull != true) return@runCatching null
        lenientJson.decodeFromJsonElement(TesterRecord.serializer(), payload)
    }.getOrNull()

    override suspend fun upsertDeveloperShowcaseItem(
        itemId: String?,
        title: String,
        packageName: String?,
        playStoreUrl: String,
        shortDescription: String,
        iconUrl: String?,
        screenshotUrls: List<String>
    ): Result<String> = runCatching {
        runCatching { client.auth.awaitInitialization() }
        val response = client.postgrest.rpc(
            "upsert_developer_showcase_item",
            buildJsonObject {
                itemId?.toLongOrNull()?.let { put("p_item_id", it) }
                put("p_title", title.trim())
                packageName?.takeIf { it.isNotBlank() }?.let { put("p_package_name", it.trim()) }
                put("p_play_store_url", playStoreUrl.trim())
                put("p_short_description", shortDescription.trim())
                iconUrl?.takeIf { it.isNotBlank() }?.let { put("p_icon_url", it.trim()) }
                put("p_screenshot_urls", JsonArray(screenshotUrls.take(4).map { JsonPrimitive(it.trim()) }))
            }
        )
        val obj = Json.parseToJsonElement(response.data).jsonObject
        obj["id"]?.jsonPrimitive?.content.orEmpty()
    }

    override suspend fun deleteDeveloperShowcaseItem(itemId: String): Result<Unit> = runCatching {
        runCatching { client.auth.awaitInitialization() }
        val numericId = itemId.toLongOrNull() ?: error("Invalid showcase item ID")
        client.postgrest.rpc(
            "delete_developer_showcase_item",
            buildJsonObject { put("p_item_id", numericId) }
        )
    }

    override suspend fun reportDeveloperProfile(handle: String, reason: String): Result<Unit> = runCatching {
        runCatching { client.auth.awaitInitialization() }
        client.postgrest.rpc(
            "report_developer_profile",
            buildJsonObject {
                put("p_target_handle", handle.trim())
                put("p_reason", reason.trim())
            }
        )
    }

    override suspend fun setFeaturedPortfolioApp(ref: String?): Result<Unit> = runCatching {
        runCatching { client.auth.awaitInitialization() }
        client.postgrest.rpc(
            "set_featured_portfolio_app",
            buildJsonObject { put("p_ref", ref?.trim().orEmpty()) }
        )
    }

    override fun getMissionsForApp(appId: String): Flow<List<TestMission>> =
        missionsState.map { list -> list.filter { it.appId == appId } }

    override suspend fun createMission(mission: TestMission) {
        val numericAppId = mission.appId.toLongOrNull() ?: return
        client.from("test_missions").insert(
            InsertMissionPayload(
                appId = numericAppId,
                buildVersion = mission.buildVersion,
                title = mission.title,
                instructions = mission.instructions,
                isRequired = mission.isRequired
            )
        )
        refreshAll()
    }

    override suspend fun updateMission(mission: TestMission) {
        val numericId = mission.id.toLongOrNull() ?: return
        client.from("test_missions").update({
            set("title", mission.title)
            set("instructions", mission.instructions)
            set("build_version", mission.buildVersion)
            set("is_required", mission.isRequired)
        }) {
            filter { eq("id", numericId) }
        }
        refreshAll()
    }

    override suspend fun deleteMission(missionId: String) {
        val numericId = missionId.toLongOrNull() ?: return
        client.from("test_missions").delete {
            filter { eq("id", numericId) }
        }
        refreshAll()
    }

    override suspend fun toggleMissionCompletion(missionId: String) {
        var newCompleted = false
        missionsState.value = missionsState.value.map {
            if (it.id == missionId) {
                newCompleted = !it.isCompleted
                it.copy(isCompleted = newCompleted)
            } else it
        }
        val uid = client.auth.currentUserOrNull()?.id ?: return
        val numericMissionId = missionId.toLongOrNull() ?: return
        runCatching {
            if (newCompleted) {
                client.from("mission_completions").upsert(
                    buildJsonObject {
                        put("mission_id", numericMissionId)
                        put("tester_id", uid)
                    }
                )
            } else {
                client.from("mission_completions").delete {
                    filter {
                        eq("mission_id", numericMissionId)
                        eq("tester_id", uid)
                    }
                }
            }
        }
    }

    override suspend fun spendKarmaForBoost(appId: String, boostType: AppBoostType): Result<Int> = runCatching {
        val numericAppId = appId.toLongOrNull() ?: error("Invalid app ID")
        val json = client.postgrest.rpc(
            "spend_karma_for_app_boost",
            buildJsonObject {
                put("p_app_id", numericAppId)
                put("p_boost_type", boostType.name)
            }
        ).decodeAs<JsonObject>()
        refreshAll()
        json["remaining_karma"]?.jsonPrimitive?.intOrNull ?: 0
    }
}

@Serializable
private data class UsernameRow(val id: String, val username: String)

@Serializable
private data class RosterProfileRow(
    val id: String,
    val username: String = "",
    @SerialName("trusted_score") val trustedScore: Double = 5.0,
    @SerialName("completed_campaigns_count") val completedCampaignsCount: Int = 0
)

class SupabaseEnrollmentRepository(
    private val client: SupabaseClient
) : EnrollmentRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val enrollmentsState = MutableStateFlow<List<Enrollment>>(emptyList())
    private val verificationsState = MutableStateFlow<List<DailyVerification>>(emptyList())

    init {
        scope.launch { refresh() }
        scope.launch {
            client.auth.sessionStatus.collect { status ->
                if (status is SessionStatus.Authenticated) {
                    refresh()
                } else if (status is SessionStatus.NotAuthenticated) {
                    enrollmentsState.value = emptyList()
                    verificationsState.value = emptyList()
                }
            }
        }
    }

    override suspend fun refresh() {
        runCatching {
            val rawEnrollments = client.from("enrollments").select {
                order("id", Order.ASCENDING)
            }.decodeList<Enrollment>()

            val testerIds = rawEnrollments.map { it.testerId }.distinct().filter { it.isNotBlank() }
            val profileMap: Map<String, RosterProfileRow> = if (testerIds.isNotEmpty()) {
                runCatching {
                    client.from("profiles").select(
                        columns = Columns.list(
                            "id",
                            "username",
                            "trusted_score",
                            "completed_campaigns_count"
                        )
                    ) {
                        filter { isIn("id", testerIds) }
                    }.decodeList<RosterProfileRow>().associateBy { it.id.lowercase() }
                }.getOrDefault(emptyMap())
            } else {
                emptyMap()
            }

            enrollmentsState.value = rawEnrollments.map { enr ->
                val prof = profileMap[enr.testerId.lowercase()]
                if (prof != null) {
                    enr.copy(
                        testerUsername = prof.username,
                        testerTrustScore = prof.trustedScore,
                        testerCompletedCampaigns = prof.completedCampaignsCount
                    )
                } else {
                    enr
                }
            }
        }
        runCatching {
            verificationsState.value = client.from("daily_verifications").select {
                order("verified_utc_date", Order.DESCENDING)
            }.decodeList<DailyVerification>()
        }
    }

    override fun getEnrollmentsForTester(testerId: String): Flow<List<Enrollment>> {
        if (testerId.isNotBlank()) scope.launch { refresh() }
        return enrollmentsState.map { list -> list.filter { it.testerId.equals(testerId, ignoreCase = true) } }
    }

    override fun getEnrollmentsForApp(appId: String): Flow<List<Enrollment>> {
        if (appId.isNotBlank()) scope.launch { refresh() }
        return enrollmentsState.map { list -> list.filter { it.appId == appId } }
    }

    override fun observeEnrollment(appId: String, testerId: String): Flow<Enrollment?> {
        if (appId.isNotBlank() && testerId.isNotBlank()) scope.launch { refresh() }
        return enrollmentsState.map { list ->
            list.find { it.appId == appId && it.testerId.equals(testerId, ignoreCase = true) }
        }
    }

    override suspend fun getEnrollment(appId: String, testerId: String): Enrollment? {
        if (enrollmentsState.value.isEmpty()) refresh()
        return enrollmentsState.value.find { it.appId == appId && it.testerId.equals(testerId, ignoreCase = true) }
    }

    override suspend fun enrollInApp(appId: String, testerId: String): Enrollment {
        val signedInUid = client.auth.currentUserOrNull()?.id
        if (signedInUid.isNullOrBlank()) {
            return Enrollment(
                id = "signed_out",
                appId = appId,
                testerId = testerId,
                status = EnrollmentStatus.PENDING_INSTALL,
                enrolledAtIso = BuildGateClock.nowIso()
            )
        }
        val existing = getEnrollment(appId, signedInUid)
        if (existing != null) return existing
        val numericAppId = appId.toLongOrNull() ?: return Enrollment(
            id = "pending",
            appId = appId,
            testerId = signedInUid,
            status = EnrollmentStatus.PENDING_INSTALL,
            enrolledAtIso = BuildGateClock.nowIso()
        )
        runCatching {
            client.postgrest.rpc(
                "start_test_session",
                buildJsonObject { put("p_app_id", numericAppId) }
            )
        }
        refresh()
        return getEnrollment(appId, signedInUid) ?: Enrollment(
            id = "pending",
            appId = appId,
            testerId = signedInUid,
            enrolledAtIso = BuildGateClock.nowIso()
        )
    }

    override suspend fun markOnboardingStep(
        appId: String,
        testerId: String,
        joinedGoogleGroup: Boolean?,
        acceptedPlayOptIn: Boolean?
    ): Enrollment {
        val current = enrollInApp(appId, testerId)
        runCatching {
            client.from("enrollments").update({
                joinedGoogleGroup?.let { set("has_joined_google_group", it) }
                acceptedPlayOptIn?.let { set("has_accepted_play_opt_in", it) }
            }) {
                filter { eq("id", current.id.toLongOrNull() ?: -1L) }
            }
        }
        refresh()
        return getEnrollment(appId, testerId) ?: current
    }

    override suspend fun syncInstallStatus(
        appId: String,
        testerId: String,
        isInstalled: Boolean,
        versionCode: Long?
    ): Enrollment? {
        val existing = getEnrollment(appId, testerId) ?: return null
        if (!isInstalled && existing.status == EnrollmentStatus.ACTIVE && existing.verifiedDaysCount > 0) {
            existing.id.toLongOrNull()?.let { numericEnrollmentId ->
                runCatching {
                    client.postgrest.rpc(
                        "record_early_uninstall_penalty",
                        buildJsonObject { put("p_enrollment_id", numericEnrollmentId) }
                    )
                }
            }
        } else if (versionCode != null) {
            runCatching {
                client.from("enrollments").update({
                    set("last_seen_version_code", versionCode)
                }) {
                    filter { eq("id", existing.id.toLongOrNull() ?: -1L) }
                }
            }
        }
        refresh()
        return getEnrollment(appId, testerId)
    }

    override suspend fun recordDailyVerification(
        enrollmentId: String,
        sessionToken: String,
        activeDurationSeconds: Int,
        method: VerificationMethod,
        targetDays: Int,
        installedVersionCode: Long?
    ): VerificationOutcome {
        runCatching { client.auth.awaitInitialization() }
        if (client.auth.currentAccessTokenOrNull().isNullOrBlank()) {
            runCatching { client.auth.refreshCurrentSession() }
        }
        if (enrollmentsState.value.none { it.id == enrollmentId }) {
            refresh()
        }
        val enrollment = enrollmentsState.value.find { it.id == enrollmentId }
            ?: error("Enrollment not found — please reopen BuildGate and retry")
        val numericAppId = enrollment.appId.toLongOrNull() ?: 1L
        val startJson = client.postgrest.rpc(
            "start_test_session",
            buildJsonObject { put("p_app_id", numericAppId) }
        ).decodeAs<JsonObject>()
        val serverNonce = startJson["session_nonce"]?.jsonPrimitive?.content ?: sessionToken

        val completeJson = client.postgrest.rpc(
            "complete_test_session",
            buildJsonObject {
                put("p_session_nonce", serverNonce)
                put("p_active_seconds", activeDurationSeconds.coerceAtLeast(60))
                installedVersionCode?.let { put("p_version_code", it) }
            }
        ).decodeAs<JsonObject>()

        refresh()
        val updated = enrollmentsState.value.find { it.id == enrollmentId } ?: enrollment
        return VerificationOutcome(
            updatedEnrollment = updated,
            karmaEarned = completeJson["karma_earned"]?.jsonPrimitive?.intOrNull ?: 10,
            dayNumber = completeJson["day_number"]?.jsonPrimitive?.intOrNull ?: updated.currentStreak,
            usedGraceDay = false,
            streakResetOccurred = false,
            campaignJustCompleted = completeJson["campaign_completed"]?.jsonPrimitive?.booleanOrNull ?: false,
            alreadyVerifiedToday = completeJson["already_verified_today"]?.jsonPrimitive?.booleanOrNull ?: false
        )
    }

    override fun getVerificationsForEnrollment(enrollmentId: String): Flow<List<DailyVerification>> =
        verificationsState.map { list -> list.filter { it.enrollmentId == enrollmentId } }

    override suspend fun purchaseGraceShield(enrollmentId: String): Result<Int> = runCatching {
        val numericId = enrollmentId.toLongOrNull() ?: error("Invalid enrollment ID")
        val json = client.postgrest.rpc(
            "purchase_grace_shield",
            buildJsonObject { put("p_enrollment_id", numericId) }
        ).decodeAs<JsonObject>()
        refresh()
        json["extra_grace_days"]?.jsonPrimitive?.intOrNull ?: 1
    }

    override suspend fun unenrollFromApp(
        appId: String,
        testerId: String,
        reason: UnenrollReason
    ): Result<UnenrollOutcome> = runCatching {
        runCatching { client.auth.awaitInitialization() }
        val numericAppId = appId.toLongOrNull() ?: error("Invalid app ID")
        val json = client.postgrest.rpc(
            "unenroll_from_app",
            buildJsonObject {
                put("p_app_id", numericAppId)
                put("p_reason", reason.code)
            }
        ).decodeAs<JsonObject>()
        refresh()
        UnenrollOutcome(
            unenrolled = json["unenrolled"]?.jsonPrimitive?.booleanOrNull ?: true,
            penaltyApplied = json["penalty_applied"]?.jsonPrimitive?.booleanOrNull ?: false,
            karmaDelta = json["karma_delta"]?.jsonPrimitive?.intOrNull ?: 0,
            trustDelta = json["trust_delta"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0
        )
    }

    override suspend fun nudgePendingTesters(appId: String): Result<Int> = runCatching {
        runCatching { client.auth.awaitInitialization() }
        val numericAppId = appId.toLongOrNull() ?: error("Invalid app ID")
        val json = client.postgrest.rpc(
            "nudge_pending_testers",
            buildJsonObject { put("p_app_id", numericAppId) }
        ).decodeAs<JsonObject>()
        json["nudged_count"]?.jsonPrimitive?.intOrNull ?: 0
    }

    override suspend fun sweepInactiveEnrollments(appId: String?): Result<Int> = runCatching {
        runCatching { client.auth.awaitInitialization() }
        val json = client.postgrest.rpc(
            "sweep_inactive_enrollments",
            buildJsonObject {
                appId?.toLongOrNull()?.let { put("p_app_id", it) }
            }
        ).decodeAs<JsonObject>()
        val dropped = json["dropped_count"]?.jsonPrimitive?.intOrNull ?: 0
        if (dropped > 0) {
            refresh()
        }
        dropped
    }

    override suspend fun getExternalTelemetry(appId: String): ExternalTelemetrySummary {
        val numericAppId = appId.toLongOrNull() ?: return ExternalTelemetrySummary()
        return runCatching {
            runCatching { client.auth.awaitInitialization() }
            val json = client.postgrest.rpc(
                "get_external_telemetry_summary",
                buildJsonObject { put("p_app_id", numericAppId) }
            ).decodeAs<JsonObject>()
            val deviceTypesMap = (json["device_types"] as? JsonObject)
                ?.mapNotNull { (k, v) -> v.jsonPrimitive.intOrNull?.let { k to it } }
                ?.toMap()
                ?: emptyMap()
            val osCounts = (json["os_versions"] as? kotlinx.serialization.json.JsonArray)
                ?.mapNotNull { el ->
                    val obj = el as? JsonObject ?: return@mapNotNull null
                    val label = obj["label"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val cnt = obj["count"]?.jsonPrimitive?.intOrNull ?: 1
                    TelemetryLabelCount(label = label, count = cnt)
                }
                ?: emptyList()
            val modelSpecs = (json["models"] as? kotlinx.serialization.json.JsonArray)
                ?.mapNotNull { el ->
                    val obj = el as? JsonObject ?: return@mapNotNull null
                    val model = obj["model"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    TelemetryDeviceSpec(
                        model = model,
                        deviceType = obj["device_type"]?.jsonPrimitive?.content?.ifBlank { "Phone" } ?: "Phone",
                        osVersion = obj["os_version"]?.jsonPrimitive?.content.orEmpty(),
                        screenResolution = obj["screen_resolution"]?.jsonPrimitive?.content.orEmpty(),
                        screenDpi = obj["screen_dpi"]?.jsonPrimitive?.intOrNull,
                        count = obj["count"]?.jsonPrimitive?.intOrNull ?: 1
                    )
                }
                ?: emptyList()
            ExternalTelemetrySummary(
                openedToday = json["opened_today"]?.jsonPrimitive?.intOrNull ?: 0,
                active10sToday = json["active_10s_today"]?.jsonPrimitive?.intOrNull ?: 0,
                verified60sToday = json["verified_60s_today"]?.jsonPrimitive?.intOrNull ?: 0,
                unique14dInstalls = json["unique_14d_installs"]?.jsonPrimitive?.intOrNull ?: 0,
                deviceTypeCounts = deviceTypesMap,
                osVersionCounts = osCounts,
                deviceSpecs = modelSpecs
            )
        }.getOrDefault(ExternalTelemetrySummary())
    }
}

class SupabaseFeedbackRepository(
    private val client: SupabaseClient
) : FeedbackRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val feedbackState = MutableStateFlow<List<FeedbackItem>>(emptyList())

    init {
        scope.launch { refresh() }
        scope.launch {
            client.auth.sessionStatus.collect { status ->
                if (status is SessionStatus.Authenticated || status is SessionStatus.NotAuthenticated) {
                    refresh()
                }
            }
        }
    }

    override suspend fun refresh() {
        runCatching {
            val items = client.from("feedback_items")
                .select { order("created_at", Order.DESCENDING) }
                .decodeList<FeedbackItem>()
            val uid = client.auth.currentUserOrNull()?.id
            val upvotedIds = if (!uid.isNullOrBlank()) {
                runCatching {
                    client.from("feedback_upvotes").select {
                        filter { eq("user_id", uid) }
                    }.decodeList<JsonObject>()
                        .mapNotNull { it["feedback_id"]?.jsonPrimitive?.content }
                        .toSet()
                }.getOrDefault(emptySet())
            } else emptySet()

            val namesById = usernamesFor(items.map { it.authorId })
            val knownNames = feedbackState.value.associate { it.authorId to it.authorUsername }
            feedbackState.value = items.map { item ->
                item.copy(
                    hasUserUpvoted = item.id in upvotedIds,
                    // The table only holds the author's id. If the lookup failed, keep the name already shown.
                    authorUsername = namesById[item.authorId] ?: knownNames[item.authorId] ?: item.authorUsername
                )
            }
        }
    }

    private suspend fun usernamesFor(userIds: List<String>): Map<String, String> {
        val ids = userIds.distinct().ifEmpty { return emptyMap() }
        return runCatching {
            client.from("profiles").select(columns = Columns.list("id", "username")) {
                filter { isIn("id", ids) }
            }.decodeList<UsernameRow>().associate { it.id to it.username }
        }.getOrDefault(emptyMap())
    }

    override fun getFeedbackForApp(appId: String): Flow<List<FeedbackItem>> {
        scope.launch { refresh() }
        return feedbackState.map { list -> list.filter { it.appId == appId } }
    }

    private suspend fun uploadMediaToR2OrSupabase(
        appId: String,
        authorId: String,
        bytes: ByteArray,
        fileName: String,
        mimeType: String
    ): String? {
        runCatching { client.auth.awaitInitialization() }
        var accessToken = client.auth.currentAccessTokenOrNull()
        if (accessToken.isNullOrBlank()) {
            runCatching { client.auth.refreshCurrentSession() }
            accessToken = client.auth.currentAccessTokenOrNull()
        }
        if (!accessToken.isNullOrBlank()) {
            val r2Url = runCatching {
                val http = HttpClient {
                    install(HttpTimeout) {
                        requestTimeoutMillis = 60_000L
                        connectTimeoutMillis = 15_000L
                        socketTimeoutMillis = 60_000L
                    }
                }
                try {
                    val response = http.post("https://buildgatehub.com/api/media/upload") {
                        parameter("appId", appId)
                        parameter("fileName", fileName)
                        header("Authorization", "Bearer $accessToken")
                        setBody(ByteArrayContent(bytes, ContentType.parse(mimeType)))
                    }
                    if (response.status.isSuccess()) {
                        val rawJson = response.body<String>()
                        kotlinx.serialization.json.Json.parseToJsonElement(rawJson)
                            .let { it as? JsonObject }
                            ?.get("url")?.jsonPrimitive?.content
                    } else {
                        println("BuildGate R2 upload failed: HTTP ${response.status.value} ${runCatching { response.body<String>() }.getOrDefault("")}")
                        null
                    }
                } finally {
                    http.close()
                }
            }.onFailure { err ->
                println("BuildGate R2 upload exception: ${err.message}")
            }.getOrNull()
            if (!r2Url.isNullOrBlank()) return r2Url
        }

        // Fall back to Supabase Storage
        return runCatching {
            val bucket = client.storage.from("feedback-media")
            val path = "$authorId/$appId/${BuildGateClock.nowEpochMs()}_$fileName"
            bucket.upload(path, bytes) { upsert = true }
            bucket.publicUrl(path)
        }.onFailure { err ->
            println("BuildGate Supabase Storage fallback failed: ${err.message}")
        }.getOrNull()
    }

    override suspend fun submitFeedback(
        appId: String,
        authorId: String,
        authorUsername: String,
        sessionId: String?,
        buildVersion: String,
        category: FeedbackCategory,
        title: String,
        description: String,
        deviceMetadata: DeviceMetadata,
        screenshotBytes: ByteArray?,
        screenshotFileName: String?,
        videoClipBytes: ByteArray?,
        videoFileName: String?,
        mediaDurationMs: Int?,
        localPreviewUri: String?
    ): FeedbackItem {
        val numericAppId = appId.toLongOrNull() ?: error("This report has no valid app.")
        runCatching { client.auth.awaitInitialization() }
        if (client.auth.currentAccessTokenOrNull().isNullOrBlank()) {
            runCatching { client.auth.refreshCurrentSession() }
        }
        val effectiveAuthorId = client.auth.currentUserOrNull()?.id
            ?: error("Your session expired — please sign in again on the Account tab.")

        val uploadedScreenshotUrl = if (screenshotBytes != null) {
            val name = screenshotFileName ?: "screenshot.webp"
            val mime = if (name.endsWith(".png", ignoreCase = true)) "image/png" else "image/webp"
            // Sending the text alone would lose the picture for good. Failing lets the tester or the overlay retry.
            uploadMediaToR2OrSupabase(appId, effectiveAuthorId, screenshotBytes, name, mime)
                ?: error("The screenshot could not be uploaded. Please try again.")
        } else null

        val uploadedVideoUrl = if (videoClipBytes != null) {
            val name = videoFileName ?: "clip.mp4"
            val mime = if (name.endsWith(".webm", ignoreCase = true)) "video/webm" else "video/mp4"
            uploadMediaToR2OrSupabase(appId, effectiveAuthorId, videoClipBytes, name, mime)
                ?: error("The clip could not be uploaded. Please try again.")
        } else null

        val created = client.from("feedback_items").insert(
            InsertFeedbackPayload(
                appId = numericAppId,
                authorId = effectiveAuthorId,
                buildVersion = buildVersion,
                category = category.name,
                title = title.trim(),
                description = description.trim(),
                deviceMetadata = deviceMetadata,
                screenshotPath = uploadedScreenshotUrl,
                videoClipPath = uploadedVideoUrl,
                mediaDurationMs = mediaDurationMs
            )
        ) {
            select()
        }.decodeSingle<FeedbackItem>()

        scope.launch { refresh() }
        return created.copy(authorUsername = authorUsername)
    }

    override suspend fun updateFeedbackStatus(feedbackId: String, newStatus: FeedbackStatus): StatusUpdateResult {
        val numericId = feedbackId.toLongOrNull() ?: return StatusUpdateResult(null, null)
        val rawResult = client.postgrest.rpc(
            "triage_feedback_with_bounty",
            buildJsonObject {
                put("p_feedback_id", numericId)
                put("p_new_status", newStatus.name)
            }
        )
        val awarded = runCatching {
            rawResult.decodeAs<JsonObject>()["bounty_awarded"]?.jsonPrimitive?.booleanOrNull ?: false
        }.getOrDefault(false)
        refresh()
        val updated = feedbackState.value.find { it.id == feedbackId }
        return StatusUpdateResult(
            updatedItem = updated,
            newlyAwardedBountyToAuthorId = if (awarded) updated?.authorId else null
        )
    }

    private val commentsByFeedbackState = MutableStateFlow<Map<String, List<FeedbackComment>>>(emptyMap())

    override suspend fun upvoteFeedback(feedbackId: String) {
        runCatching { client.auth.awaitInitialization() }
        val numericId = feedbackId.toLongOrNull() ?: return
        val json = client.postgrest.rpc(
            "toggle_feedback_upvote",
            buildJsonObject { put("p_feedback_id", numericId) }
        ).decodeAs<JsonObject>()
        val upvoted = json["upvoted"]?.jsonPrimitive?.booleanOrNull ?: true
        val newCount = json["upvotes"]?.jsonPrimitive?.intOrNull
        feedbackState.update { list ->
            list.map { item ->
                if (item.id == feedbackId) {
                    item.copy(
                        upvotes = newCount ?: (item.upvotes + if (upvoted) 1 else -1).coerceAtLeast(0),
                        hasUserUpvoted = upvoted
                    )
                } else item
            }
        }
    }

    private suspend fun refreshComments(feedbackId: String) {
        val numericId = feedbackId.toLongOrNull() ?: return
        runCatching {
            val rawComments = client.from("feedback_comments").select {
                filter { eq("feedback_id", numericId) }
                order("created_at", Order.ASCENDING)
            }.decodeList<FeedbackComment>()

            val namesById = usernamesFor(rawComments.map { it.authorId } + rawComments.mapNotNull { it.replyToUserId })

            val enriched = rawComments
                .filterNot { it.isFlagged }
                .map { c ->
                    c.copy(
                        authorUsername = namesById[c.authorId] ?: "Tester",
                        replyToUsername = c.replyToUserId?.let { namesById[it] }
                    )
                }

            commentsByFeedbackState.update { prev ->
                prev.toMutableMap().apply { put(feedbackId, enriched) }
            }
        }
    }

    override fun getCommentsForFeedback(feedbackId: String): Flow<List<FeedbackComment>> {
        if (feedbackId.isNotBlank()) scope.launch { refreshComments(feedbackId) }
        return commentsByFeedbackState.map { it[feedbackId].orEmpty() }
    }

    override suspend fun addComment(
        feedbackId: String,
        body: String,
        replyToCommentId: String?,
        replyToUserId: String?
    ): Result<FeedbackComment> = runCatching {
        runCatching { client.auth.awaitInitialization() }
        val uid = client.auth.currentUserOrNull()?.id ?: error("Please sign in to reply.")
        val numericId = feedbackId.toLongOrNull() ?: error("Invalid feedback ID")
        val clean = body.trim()
        require(clean.isNotBlank()) { "Reply cannot be empty." }

        val created = client.from("feedback_comments").insert(
            buildJsonObject {
                put("feedback_id", numericId)
                put("author_id", uid)
                put("body", clean)
                replyToCommentId?.toLongOrNull()?.let { put("reply_to_comment_id", it) }
                replyToUserId?.takeIf { it.isNotBlank() }?.let { put("reply_to_user_id", it) }
            }
        ) {
            select()
        }.decodeSingle<FeedbackComment>()

        refreshComments(feedbackId)
        created
    }

    override suspend fun deleteComment(commentId: String): Result<Unit> = runCatching {
        val numericId = commentId.toLongOrNull() ?: error("Invalid comment ID")
        client.from("feedback_comments").delete {
            filter { eq("id", numericId) }
        }
        commentsByFeedbackState.update { prev ->
            prev.mapValues { (_, list) -> list.filterNot { it.id == commentId } }
        }
    }

    override suspend fun flagComment(commentId: String): Result<Unit> = runCatching {
        val numericId = commentId.toLongOrNull() ?: error("Invalid comment ID")
        client.postgrest.rpc(
            "flag_feedback_comment",
            buildJsonObject { put("p_comment_id", numericId) }
        )
        commentsByFeedbackState.update { prev ->
            prev.mapValues { (_, list) -> list.filterNot { it.id == commentId } }
        }
    }
}
