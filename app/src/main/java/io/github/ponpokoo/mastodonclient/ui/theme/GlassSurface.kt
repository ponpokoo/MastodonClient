package io.github.ponpokoo.mastodonclient.ui.theme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.OpticalSizeValue
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.hazeSource

internal fun Modifier.glassBackdrop(state: HazeState?): Modifier =
    if (state == null) this else hazeSource(state)

@Composable
internal fun Modifier.glassSurface(
    state: HazeState?,
    shape: RoundedCornerShape,
    surfaceColor: Color,
): Modifier {
    if (state == null) return this
    val performanceMode = rememberGlassPerformanceMode()
    val style = remember(shape, surfaceColor) {
        GlassStyle.regular.then {
            shape(shape)
            backgroundColor(surfaceColor)
            tint(surfaceColor.copy(alpha = 0.50f))
            optics {
                copy(
                    blurRadius = OpticalSizeValue.Fixed(10.dp),
                    refractionDisplacement = 16.dp,
                    refractionStrength = 0.65f,
                )
            }
            specularIntensity(0.50f)
            chromaticAberrationStrength(0f)
        }
    }
    return hazeGlass(input = HazeInput.Sources(state), style = style, performanceMode = performanceMode)
}

@Composable
internal fun rememberGlassPerformanceMode(): HazePerformanceMode {
    val context = LocalContext.current
    val powerManager = remember(context) { context.getSystemService(PowerManager::class.java) }
    var powerSaveMode by remember(powerManager) { mutableStateOf(powerManager.isPowerSaveMode) }

    LifecycleStartEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                powerSaveMode = powerManager.isPowerSaveMode
            }
        }
        // This filter contains only a protected system broadcast.
        context.registerReceiver(receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        powerSaveMode = powerManager.isPowerSaveMode
        onStopOrDispose { context.unregisterReceiver(receiver) }
    }

    return if (powerSaveMode) HazePerformanceMode.Performance else HazePerformanceMode.Balanced
}
