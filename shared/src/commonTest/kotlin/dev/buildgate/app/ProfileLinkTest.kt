package dev.buildgate.app

import dev.buildgate.app.app.navigation.BuildGateRoute
import dev.buildgate.app.app.navigation.DeepLinkRouter
import dev.buildgate.app.app.navigation.IncomingDeepLink
import kotlin.test.Test
import kotlin.test.assertEquals

/** Display names may hold spaces and accents, so links have to survive both. */
class ProfileLinkTest {
    private fun open(link: String) =
        ((DeepLinkRouter.parseUri(link) as IncomingDeepLink.Navigate).route as BuildGateRoute.DeveloperProfile).handle

    @Test fun sharedLinksHaveNoSpaces() =
        assertEquals("https://buildgatehub.com/dev/Ada%20Dev", DeepLinkRouter.buildShareableProfileUrl("@Ada Dev"))

    @Test fun linksOpenTheSameName() {
        listOf("ada", "Ada Dev", "Zoë", "50% off", "a/b?c#d", "a+b").forEach { name ->
            assertEquals(name, open(DeepLinkRouter.buildShareableProfileUrl(name)))
            assertEquals(name, open(DeepLinkRouter.toWebHash(BuildGateRoute.DeveloperProfile(name))))
        }
    }

    @Test fun aBadlyEncodedLinkDoesNotCrash() = assertEquals("50%", open("https://buildgatehub.com/dev/50%"))
}
