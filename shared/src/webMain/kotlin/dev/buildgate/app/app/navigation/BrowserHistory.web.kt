package dev.buildgate.app.app.navigation

import androidx.navigation.ExperimentalBrowserHistoryApi
import androidx.navigation.NavController
import androidx.navigation.bindToBrowserNavigation
import kotlinx.coroutines.delay

internal expect fun browserQuery(): String

@OptIn(ExperimentalBrowserHistoryApi::class)
actual suspend fun bindBrowserHistory(navController: NavController) {
    // Binding rewrites the address without its query. Google sign-in returns its code there, and the
    // sign-in library removes it once read, so wait for that.
    var waited = 0
    while (waited < 10_000 && browserQuery().let { "code=" in it || "error" in it }) {
        delay(100)
        waited += 100
    }
    navController.bindToBrowserNavigation { entry ->
        entry.toBuildGateRoute()?.let(DeepLinkRouter::toWebHash).orEmpty()
    }
}
