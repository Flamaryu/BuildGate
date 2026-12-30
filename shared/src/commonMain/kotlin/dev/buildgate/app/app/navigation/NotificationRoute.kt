package dev.buildgate.app.app.navigation

import dev.buildgate.app.entities.notification.model.AppNotification

/** Where tapping a notification leads, or null to stay in the inbox. */
fun notificationRoute(notification: AppNotification, ownHandle: String?): BuildGateRoute? {
    val appId = notification.targetAppId
    return when {
        !appId.isNullOrBlank() -> BuildGateRoute.TriageBoard(appId)
        notification.type == "PROFILE" && !ownHandle.isNullOrBlank() -> BuildGateRoute.DeveloperProfile(ownHandle)
        else -> null
    }
}
