package io.github.ponpokoo.mastodonclient.feature.common

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.unit.dp

private val AppPullToRefreshThreshold = 56.dp
private val AppPullToRefreshIndicatorDistance = 48.dp
private const val AppPullToRefreshDragSpeed = 1.5f

/** Pull-to-refresh with separate app-wide trigger and indicator travel distances. */
@Composable
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
fun AppPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    indicatorModifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    Box(
        modifier = if (enabled) modifier.pullToRefresh(
            isRefreshing = isRefreshing,
            state = state,
            // Keep indicator travel unchanged, reaching it with less finger movement.
            threshold = AppPullToRefreshThreshold / AppPullToRefreshDragSpeed,
            onRefresh = onRefresh,
        ) else modifier,
    ) {
        content()
        if (enabled) {
            val containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            val borderColor = MaterialTheme.colorScheme.outlineVariant
            val indicatorColor = MaterialTheme.colorScheme.primary
            val trackColor = indicatorColor.copy(alpha = 0.22f)
            val strokePx = with(LocalDensity.current) { 2.5.dp.toPx() }
            val stroke = remember(strokePx) { Stroke(width = strokePx, cap = StrokeCap.Round) }
            val visualIndicator = Modifier.size(28.dp).clearAndSetSemantics {}
            PullToRefreshDefaults.IndicatorBox(
                state = state,
                isRefreshing = isRefreshing,
                maxDistance = AppPullToRefreshIndicatorDistance,
                shape = CircleShape,
                containerColor = containerColor,
                elevation = 6.dp,
                modifier = Modifier.align(Alignment.TopCenter).then(indicatorModifier).size(44.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxSize()
                        .clearAndSetSemantics {
                            if (isRefreshing) {
                                progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                            } else {
                                val progress = state.distanceFraction.coerceIn(0f, 1f)
                                if (progress > 0f) {
                                    progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
                                }
                            }
                        }
                        .background(containerColor, CircleShape)
                        .border(0.5.dp, borderColor, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Crossfade(targetState = isRefreshing, label = "pullToRefreshIndicator") { refreshing ->
                        if (refreshing) {
                            CircularWavyProgressIndicator(
                                modifier = visualIndicator,
                                color = indicatorColor,
                                trackColor = trackColor,
                                stroke = stroke,
                                trackStroke = stroke,
                                wavelength = 8.dp,
                            )
                        } else {
                            CircularWavyProgressIndicator(
                                progress = { state.distanceFraction.coerceIn(0f, 1f) },
                                modifier = visualIndicator.graphicsLayer {
                                    rotationZ = state.distanceFraction * 120f
                                },
                                color = indicatorColor,
                                trackColor = trackColor,
                                stroke = stroke,
                                trackStroke = stroke,
                                amplitude = { progress -> (progress / 0.15f).coerceIn(0f, 1f) },
                                wavelength = 8.dp,
                            )
                        }
                    }
                }
            }
        }
    }
}
