package com.example.ui.components

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.WeakHashMap

private val activeToastJobs = WeakHashMap<SnackbarHostState, Job>()

/**
 * Displays a crisp, non-blocking toast that immediately replaces any currently visible
 * snackbar (preventing stale queue buildup on rapid consecutive triggers) and auto-dismisses
 * after [durationMs] without any race condition between overlapping timers.
 */
fun SnackbarHostState.showQuickToast(
    scope: CoroutineScope,
    message: String,
    durationMs: Long = 1500L
) {
    val host = this
    val previousJob = synchronized(activeToastJobs) {
        activeToastJobs.remove(host)
    }
    previousJob?.cancel()
    host.currentSnackbarData?.dismiss()

    val job = scope.launch {
        previousJob?.join()
        withTimeoutOrNull(durationMs) {
            host.showSnackbar(
                message = message,
                duration = SnackbarDuration.Indefinite
            )
        }
    }
    synchronized(activeToastJobs) {
        activeToastJobs[host] = job
    }
}
