package dev.buildgate.app.app.navigation

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.toRoute

expect fun getInitialBrowserRouteHash(): String?

/**
 * Gives every page its own browser history entry, so swiping back or pressing the browser's Back
 * button returns to the previous page instead of leaving BuildGate. Runs until cancelled.
 */
expect suspend fun bindBrowserHistory(navController: NavController)

fun NavBackStackEntry.toBuildGateRoute(): BuildGateRoute? = when {
    destination.hasRoute<BuildGateRoute.Discovery>() -> BuildGateRoute.Discovery
    destination.hasRoute<BuildGateRoute.DailyQueue>() -> BuildGateRoute.DailyQueue
    destination.hasRoute<BuildGateRoute.PublishApp>() -> BuildGateRoute.PublishApp
    destination.hasRoute<BuildGateRoute.Account>() -> BuildGateRoute.Account
    destination.hasRoute<BuildGateRoute.AppCampaign>() -> toRoute<BuildGateRoute.AppCampaign>()
    destination.hasRoute<BuildGateRoute.TriageBoard>() -> toRoute<BuildGateRoute.TriageBoard>()
    destination.hasRoute<BuildGateRoute.ProductionPacket>() -> toRoute<BuildGateRoute.ProductionPacket>()
    destination.hasRoute<BuildGateRoute.EditApp>() -> toRoute<BuildGateRoute.EditApp>()
    destination.hasRoute<BuildGateRoute.DeveloperProfile>() -> toRoute<BuildGateRoute.DeveloperProfile>()
    else -> null
}
