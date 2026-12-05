package io.github.ponpokoo.mastodonclient

import android.os.ParcelFileDescriptor
import android.os.PowerManager
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import dev.chrisbanes.haze.HazePerformanceMode
import io.github.ponpokoo.mastodonclient.ui.theme.rememberGlassPerformanceMode
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

@SdkSuppress(minSdkVersion = 33)
class GlassPowerSaveDeviceTest {
    @get:Rule val rule = createAndroidComposeRule<GlassPowerSaveTestActivity>()

    @Test fun readsInitialModeAndTracksBatterySaverWhileVisibleAndAfterReturning() {
        // This toggles a system-wide setting. Run explicitly on an unplugged test device.
        assumeTrue(InstrumentationRegistry.getArguments().getString("testGlassPowerSave") == "true")
        val powerManager = rule.activity.getSystemService(PowerManager::class.java)
        val originalMode = powerManager.isPowerSaveMode
        val firstMode = AtomicReference<HazePerformanceMode>()
        val currentMode = AtomicReference<HazePerformanceMode>()

        try {
            setPowerSaveMode(true)
            rule.waitUntil(5_000) { powerManager.isPowerSaveMode }
            rule.setContent {
                val mode = rememberGlassPerformanceMode()
                SideEffect {
                    firstMode.compareAndSet(null, mode)
                    currentMode.set(mode)
                }
            }
            rule.waitUntil(5_000) { currentMode.get() == HazePerformanceMode.Performance }
            assertEquals(HazePerformanceMode.Performance, firstMode.get())

            setPowerSaveMode(false)
            rule.waitUntil(5_000) { currentMode.get() == HazePerformanceMode.Balanced }
            setPowerSaveMode(true)
            rule.waitUntil(5_000) { currentMode.get() == HazePerformanceMode.Performance }

            val scenario = rule.activityRule.scenario
            scenario.moveToState(Lifecycle.State.CREATED)
            setPowerSaveMode(false)
            rule.waitUntil(5_000) { !powerManager.isPowerSaveMode }
            assertEquals(HazePerformanceMode.Performance, currentMode.get())
            scenario.moveToState(Lifecycle.State.RESUMED)
            rule.waitUntil(5_000) { currentMode.get() == HazePerformanceMode.Balanced }
        } finally {
            setPowerSaveMode(originalMode)
        }
    }

    private fun setPowerSaveMode(enabled: Boolean) {
        val mode = if (enabled) 1 else 0
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("cmd power set-mode $mode"))
            .use { it.readBytes() }
    }
}
