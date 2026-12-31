package dev.buildgate.app.entities.testerprofile.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What someone has done for other people's apps. Work on their own apps is not counted. */
@Serializable
data class TesterRecord(
    @SerialName("bugs_confirmed") val bugsConfirmed: Int = 0,
    @SerialName("bugs_fixed") val bugsFixed: Int = 0,
    /** Ideas and UX reports the developer accepted. Kept apart so the bug counts mean bugs. */
    @SerialName("suggestions_accepted") val suggestionsAccepted: Int = 0,
    @SerialName("tests_finished") val testsFinished: Int = 0,
    @SerialName("test_days") val testDays: Int = 0,
    @SerialName("apps_tested") val appsTested: Int = 0,
    val apps: List<TestedApp> = emptyList()
) {
    val isEmpty: Boolean get() = appsTested == 0 && bugsConfirmed == 0 && suggestionsAccepted == 0
}

@Serializable
data class TestedApp(
    @SerialName("app_id") val appId: String,
    val title: String,
    val category: String = "",
    @SerialName("icon_url") val iconUrl: String? = null,
    @SerialName("package_name") val packageName: String = "",
    @SerialName("is_live") val isLive: Boolean = false,
    val days: Int = 0,
    @SerialName("target_days") val targetDays: Int = 14,
    @SerialName("is_finished") val isFinished: Boolean = false,
    @SerialName("bugs_confirmed") val bugsConfirmed: Int = 0
)
