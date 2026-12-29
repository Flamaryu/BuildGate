package dev.buildgate.app.features.refresh

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Reloads everything the screens show, for when someone pulls down to refresh. */
class AppDataRefresher(private val sources: List<suspend () -> Unit>) {

    /** [pageData] is anything only the open page loads. A source that fails leaves its old data in place. */
    suspend fun refresh(pageData: suspend () -> Unit = {}) {
        coroutineScope {
            launch { delay(MIN_VISIBLE_MS) }
            withTimeoutOrNull(TIMEOUT_MS) {
                (sources + pageData).forEach { load ->
                    launch {
                        try {
                            load()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // The page keeps what it already shows.
                        }
                    }
                }
            }
        }
    }

    companion object {
        /** Material's pull indicator can stay stuck on screen if a refresh starts and ends within one frame. */
        const val MIN_VISIBLE_MS = 500L
        const val TIMEOUT_MS = 15_000L
    }
}
