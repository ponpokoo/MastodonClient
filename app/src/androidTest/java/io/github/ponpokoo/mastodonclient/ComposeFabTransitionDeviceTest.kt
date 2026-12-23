package io.github.ponpokoo.mastodonclient

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import io.github.ponpokoo.mastodonclient.core.preferences.FabPosition
import io.github.ponpokoo.mastodonclient.core.preferences.FabPositionStore
import io.github.ponpokoo.mastodonclient.feature.common.ComposeOverlayBoundsKey
import io.github.ponpokoo.mastodonclient.feature.common.ComposeOverlayHost
import io.github.ponpokoo.mastodonclient.feature.common.ComposeOverlayPhase
import io.github.ponpokoo.mastodonclient.feature.common.ComposeOverlayPhaseKey
import io.github.ponpokoo.mastodonclient.feature.common.ComposeOverlayProgressKey
import io.github.ponpokoo.mastodonclient.feature.common.ComposeOverlayState
import io.github.ponpokoo.mastodonclient.feature.common.rememberComposeOverlayState
import io.github.ponpokoo.mastodonclient.feature.timeline.components.DraggableComposeFab
import io.github.ponpokoo.mastodonclient.ui.theme.MastodonClientTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ComposeFabTransitionDeviceTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private class MemoryFabPositionStore(initial: FabPosition?) : FabPositionStore {
        override val fabPosition = MutableStateFlow(initial)
        override suspend fun setFabPosition(position: FabPosition) {
            fabPosition.value = position
        }
        override suspend fun resetFabPosition() {
            fabPosition.value = null
        }
    }

    private lateinit var overlayState: ComposeOverlayState
    private val fabVisible = mutableStateOf(true)
    private val closedInstances = mutableListOf<String>()
    private var backgroundClicks = 0
    private val savedPosition = FabPosition(0.15f, 0.25f)

    private fun showHost(initialFabPosition: FabPosition? = savedPosition) {
        val store = MemoryFabPositionStore(initialFabPosition)
        closedInstances.clear()
        backgroundClicks = 0
        fabVisible.value = true
        rule.setContent {
            MastodonClientTheme {
                overlayState = rememberComposeOverlayState()
                ComposeOverlayHost(
                    state = overlayState,
                    sessionKey = "session-1",
                    routeId = "timeline-1",
                    onClosed = { closedInstances += it },
                    overlayContent = {
                        BackHandler { overlayState.close() }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                                .testTag("composer_screen"),
                            contentAlignment = Alignment.Center,
                        ) {
                            TextButton(
                                onClick = { overlayState.close() },
                                modifier = Modifier.align(Alignment.TopStart).testTag("composer_close"),
                            ) { Text("Close") }
                        }
                    },
                ) {
                    Box(Modifier.fillMaxSize().testTag("home_screen")) {
                        TextButton(
                            onClick = { backgroundClicks++ },
                            modifier = Modifier.align(Alignment.Center).testTag("home_background_button"),
                        ) { Text("Behind") }
                        DraggableComposeFab(
                            store = store,
                            onCompose = { overlayState.openFromFab("session-1", "timeline-1") },
                            visible = fabVisible.value,
                            initialPosition = initialFabPosition,
                            hasInitialPosition = true,
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun openExpandsFromSavedFabAndCloseSlidesDownWithoutShrinking() {
        showHost()
        val fab = rule.onNodeWithContentDescription(appString(R.string.compose_new_post))
        val viewport = rule.onNodeWithTag("home_screen").fetchSemanticsNode().boundsInRoot
        val initialFabBounds = fab.fetchSemanticsNode().boundsInRoot
        assertTrue(initialFabBounds.center.x < viewport.center.x)
        assertTrue(initialFabBounds.center.y < viewport.center.y)

        // Opening starts from the saved FAB bounds and expands toward full screen.
        rule.mainClock.autoAdvance = false
        fab.performClick()
        rule.mainClock.advanceTimeBy(80)
        val openingNode = rule.onNodeWithTag("compose_overlay").fetchSemanticsNode()
        val openingBounds = openingNode.config[ComposeOverlayBoundsKey]
        val openingProgress = openingNode.config[ComposeOverlayProgressKey]
        assertEquals(ComposeOverlayPhase.Opening.name, openingNode.config[ComposeOverlayPhaseKey])
        assertTrue("Expected partial opening progress: $openingProgress", openingProgress in 0.05f..0.95f)
        assertTrue("Expected opening bounds smaller than viewport: $openingBounds", openingBounds.width < viewport.width)

        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onNodeWithTag("composer_screen").assertIsDisplayed()
        assertEquals(ComposeOverlayPhase.Open, overlayState.phase)
        // Background controls must be hidden from accessibility while overlay is active.
        rule.onNodeWithTag("home_background_button").assertDoesNotExist()

        // Closing slides gently downward without shrinking width and reveals the home FAB.
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("composer_close").performClick()
        rule.mainClock.advanceTimeBy(64)
        val closingNode = rule.onNodeWithTag("compose_overlay").fetchSemanticsNode()
        val closingBounds = closingNode.config[ComposeOverlayBoundsKey]
        assertEquals(ComposeOverlayPhase.Closing.name, closingNode.config[ComposeOverlayPhaseKey])
        assertEquals("Expected closing motion not to shrink width", viewport.width, closingBounds.width, 1f)
        assertTrue("Expected closing motion to slide downward: $closingBounds vs $viewport", closingBounds.top > viewport.top)

        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onNodeWithTag("compose_overlay").assertDoesNotExist()
        assertFalse(overlayState.active)
        assertEquals(1, closedInstances.size)
        assertEquals(0, backgroundClicks)
        assertEquals(initialFabBounds, fab.fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun systemBackUsesSameDownwardCloseMotionAsCloseButton() {
        showHost()
        val fab = rule.onNodeWithContentDescription(appString(R.string.compose_new_post))
        val viewport = rule.onNodeWithTag("home_screen").fetchSemanticsNode().boundsInRoot
        val initialFabBounds = fab.fetchSemanticsNode().boundsInRoot

        fab.performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("composer_screen").assertIsDisplayed()

        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.mainClock.advanceTimeBy(64)
        val closingNode = rule.onNodeWithTag("compose_overlay").fetchSemanticsNode()
        val closingBounds = closingNode.config[ComposeOverlayBoundsKey]
        assertEquals(ComposeOverlayPhase.Closing.name, closingNode.config[ComposeOverlayPhaseKey])
        assertEquals(viewport.width, closingBounds.width, 1f)
        assertTrue(closingBounds.top > viewport.top)

        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onNodeWithTag("compose_overlay").assertDoesNotExist()
        assertEquals(initialFabBounds, fab.fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun missingFabClosesCleanlyWithDownwardSlide() {
        showHost()
        val fab = rule.onNodeWithContentDescription(appString(R.string.compose_new_post))
        val viewport = rule.onNodeWithTag("home_screen").fetchSemanticsNode().boundsInRoot

        fab.performClick()
        rule.waitForIdle()
        rule.runOnIdle { fabVisible.value = false }
        rule.waitForIdle()

        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("composer_close").performClick()
        rule.mainClock.advanceTimeBy(64)
        val closingNode = rule.onNodeWithTag("compose_overlay").fetchSemanticsNode()
        val closingBounds = closingNode.config[ComposeOverlayBoundsKey]
        assertEquals(viewport.width, closingBounds.width, 1f)
        assertTrue(closingBounds.top > viewport.top)

        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onNodeWithTag("compose_overlay").assertDoesNotExist()
        assertFalse(overlayState.active)
    }
}
