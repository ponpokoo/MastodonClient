package io.github.ponpokoo.mastodonclient.feature.common

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

private const val TwoSecondSnackbarDurationMs = 2_000L

private class TimedSnackbarVisuals(
    override val message: String,
    override val actionLabel: String?,
    override val withDismissAction: Boolean = false,
    override val duration: SnackbarDuration = SnackbarDuration.Indefinite,
) : SnackbarVisuals

/** App-wide two-second snackbar; starts timing once this message becomes visible. */
suspend fun SnackbarHostState.showTwoSecondSnackbar(message: String, actionLabel: String? = null): SnackbarResult = coroutineScope {
    val visuals = TimedSnackbarVisuals(message, actionLabel)
    if (currentSnackbarData != null) {
        currentSnackbarData?.dismiss()
        yield()
    }
    val dismissJob = launch {
        val data = snapshotFlow { currentSnackbarData }.first { it?.visuals === visuals }
        delay(TwoSecondSnackbarDurationMs)
        data?.dismiss()
    }
    try { showSnackbar(visuals) }
    finally { dismissJob.cancel() }
}
