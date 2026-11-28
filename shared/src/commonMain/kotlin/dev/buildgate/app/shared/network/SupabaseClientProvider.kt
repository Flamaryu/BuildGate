package dev.buildgate.app.shared.network

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.serializer.KotlinXSerializer
import io.github.jan.supabase.storage.Storage
import kotlinx.serialization.json.Json

class BuildGateSupabaseClientHolder(val client: SupabaseClient?)

private var sharedSupabaseClient: SupabaseClient? = null

fun createBuildGateSupabaseClientOrNull(config: SupabaseConfig): SupabaseClient? {
    if (!config.isLiveConfigured) return null
    sharedSupabaseClient?.let { return it }
    val created = createSupabaseClient(
        supabaseUrl = config.supabaseUrl,
        supabaseKey = config.publishableKey
    ) {
        defaultSerializer = KotlinXSerializer(
            Json {
                ignoreUnknownKeys = true
                isLenient = true
                coerceInputValues = true
            }
        )
        install(Auth) {
            scheme = "buildgate"
            host = "auth"
            flowType = FlowType.PKCE
        }
        install(Postgrest)
        install(Storage)
        install(Realtime)
        install(Functions)
    }
    sharedSupabaseClient = created
    return created
}
