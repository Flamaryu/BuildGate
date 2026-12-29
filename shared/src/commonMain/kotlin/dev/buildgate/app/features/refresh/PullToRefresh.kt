package dev.buildgate.app.features.refresh

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * Wraps a page's scrolling content so pulling down from the top reloads the app's data.
 * The content must scroll (even if it is short), because the pull arrives through its scrolling.
 *
 * @param onRefresh loads anything only this page shows, alongside the shared data.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullToRefresh(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onRefresh: suspend () -> Unit = {},
    content: @Composable BoxScope.() -> Unit
) {
    val refresher: AppDataRefresher = koinInject()
    val scope = rememberCoroutineScope()
    val state = rememberPullToRefreshState()
    var isRefreshing by remember { mutableStateOf(false) }
    // A mouse wheel scrolls through the same path, and would refresh whenever it reached the top.
    var isTouch by remember { mutableStateOf(false) }

    Box(
        modifier
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press || event.type == PointerEventType.Scroll) {
                            isTouch = event.type == PointerEventType.Press &&
                                event.changes.any { it.type == PointerType.Touch }
                        }
                    }
                }
            }
            .pullToRefresh(
                isRefreshing = isRefreshing,
                state = state,
                enabled = enabled && isTouch,
                onRefresh = {
                    if (!isRefreshing) {
                        isRefreshing = true
                        scope.launch {
                            try {
                                refresher.refresh(onRefresh)
                            } finally {
                                isRefreshing = false
                            }
                        }
                    }
                }
            )
    ) {
        content()
        PullToRefreshDefaults.Indicator(
            state = state,
            isRefreshing = isRefreshing,
            modifier = Modifier.align(Alignment.TopCenter),
            containerColor = MaterialTheme.colorScheme.surface,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
