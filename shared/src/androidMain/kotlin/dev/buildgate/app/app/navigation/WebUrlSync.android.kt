package dev.buildgate.app.app.navigation

import androidx.navigation.NavController

actual fun getInitialBrowserRouteHash(): String? = null

/** Android's own back gesture already follows the navigation stack. */
actual suspend fun bindBrowserHistory(navController: NavController) = Unit
