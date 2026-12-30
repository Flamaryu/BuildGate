package dev.buildgate.app

import dev.buildgate.app.app.navigation.BuildGateRoute
import dev.buildgate.app.app.navigation.notificationRoute
import dev.buildgate.app.entities.notification.model.AppNotification
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NotificationRouteTest {
    private fun note(type: String, appId: String? = null) = AppNotification("1", "u", type, "t", "b", targetAppId = appId)

    @Test fun aboutAnAppOpensItsBugs() =
        assertEquals(BuildGateRoute.TriageBoard("7"), notificationRoute(note("NEW_FEEDBACK", "7"), "ada"))

    @Test fun aboutYourProfileOpensIt() =
        assertEquals(BuildGateRoute.DeveloperProfile("ada"), notificationRoute(note("PROFILE"), "ada"))

    @Test fun anythingElseStaysInTheInbox() {
        assertNull(notificationRoute(note("SYSTEM"), "ada"))
        assertNull(notificationRoute(note("SYSTEM", " "), "ada"))
        assertNull(notificationRoute(note("PROFILE"), null))
    }
}
