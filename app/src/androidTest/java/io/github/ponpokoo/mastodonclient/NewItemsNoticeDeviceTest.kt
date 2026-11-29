package io.github.ponpokoo.mastodonclient

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import io.github.ponpokoo.mastodonclient.feature.common.NewItemsNoticeEffect
import io.github.ponpokoo.mastodonclient.feature.common.NotificationNoticeEffect
import io.github.ponpokoo.mastodonclient.feature.common.NewItemsNoticeState
import io.github.ponpokoo.mastodonclient.feature.common.TimelineNoticeStack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import androidx.test.platform.app.InstrumentationRegistry
import android.graphics.Bitmap
import java.io.File

class NewItemsNoticeDeviceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun notificationTimerExpiresWhileItsTabIsHiddenAndDoesNotReappear() {
        val state = NewItemsNoticeState { compose.mainClock.currentTime }
        val visible = mutableStateOf(true)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme {
                NotificationNoticeEffect(state, visible.value)
                if (visible.value) TimelineNoticeStack(state.notice, SnackbarHostState(), {})
            }
        }
        compose.runOnIdle { state.updateNotificationCount(setOf("new")) }
        compose.mainClock.advanceTimeBy(300)
        val new1 = appQuantityString(R.plurals.timeline_new_items_notice, 1, 1)
        compose.onNodeWithText(new1).assertExists()
        compose.runOnIdle {
            state.updateNotificationCount(emptySet())
            visible.value = false
        }
        compose.mainClock.advanceTimeBy(1_800)
        compose.runOnIdle { assertNull(state.notice); visible.value = true }
        compose.mainClock.advanceTimeBy(240)
        compose.onNodeWithText(new1).assertDoesNotExist()
    }

    @Test fun recreatedNotificationReceiptKeepsItsOriginalExpiryAfterAcknowledgement() {
        val restoration = StateRestorationTester(compose)
        val pending = mutableStateOf(setOf("new"))
        val clock = { compose.mainClock.currentTime }
        compose.mainClock.autoAdvance = false
        restoration.setContent {
            val state = rememberSaveable(saver = NewItemsNoticeState.saver(clock)) { NewItemsNoticeState(clock) }
            LaunchedEffect(pending.value) { state.updateNotificationCount(pending.value) }
            MaterialTheme {
                NotificationNoticeEffect(state, true)
                TimelineNoticeStack(state.notice, SnackbarHostState(), {})
            }
        }
        compose.mainClock.advanceTimeBy(850)
        val new1 = appQuantityString(R.plurals.timeline_new_items_notice, 1, 1)
        compose.onNodeWithText(new1).assertExists()
        compose.runOnIdle { pending.value = emptySet() }
        restoration.emulateSavedInstanceStateRestore()
        compose.mainClock.advanceTimeBy(1_300)
        compose.onNodeWithText(new1).assertDoesNotExist()
    }

    @Test fun pendingCountStaysFixedAndDisappearsOnlyAfterArrival() {
        val state = NewItemsNoticeState()
        var clicks = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme {
                NewItemsNoticeEffect(state, true)
                TimelineNoticeStack(state.notice, SnackbarHostState(), { clicks++ })
            }
        }
        compose.runOnIdle { state.update(6, false) }
        compose.mainClock.advanceTimeBy(240)
        val above6 = appQuantityString(R.plurals.timeline_new_items_above_notice, 6, 6)
        compose.onNodeWithText(above6).assertHasClickAction().performClick()
        compose.runOnIdle { assertEquals(1, clicks); state.update(9, false) }
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithText(above6).assertExists()
        compose.runOnIdle { state.update(0, true) }
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText(above6).assertExists()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText(above6).assertDoesNotExist()
    }

    @Test fun atTopNoticeLastsForItsOwnTimerWhenAnotherResultArrives() {
        val state = NewItemsNoticeState()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme {
                NewItemsNoticeEffect(state, true)
                TimelineNoticeStack(state.notice, SnackbarHostState(), {})
            }
        }
        compose.runOnIdle { state.update(0, true, resultKey = 1, resultCount = 2) }
        compose.mainClock.advanceTimeBy(1_600)
        compose.onNodeWithText(appQuantityString(R.plurals.timeline_new_items_notice, 2, 2)).assertExists()
        compose.runOnIdle { state.update(0, true, resultKey = 2, resultCount = 3) }
        compose.mainClock.advanceTimeBy(1_600)
        val new3 = appQuantityString(R.plurals.timeline_new_items_notice, 3, 3)
        compose.onNodeWithText(new3).assertExists()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText(new3).assertDoesNotExist()
    }

    @Test fun errorAndPendingNoticeAreBothVisibleAndNoticeRemainsActionable() {
        errorScenario(dark = false)
    }

    @Test fun darkErrorAndPendingNoticeAreBothVisibleAndNoticeRemainsActionable() {
        errorScenario(dark = true)
    }

    @Test fun recreatedContentRetainsFrozenCountWhileActualPendingCountHasGrown() {
        val restoration = StateRestorationTester(compose)
        val pending = mutableStateOf(6)
        restoration.setContent {
            val state = rememberSaveable(saver = NewItemsNoticeState.Saver) { NewItemsNoticeState() }
            LaunchedEffect(pending.value) { state.update(pending.value, false) }
            MaterialTheme { TimelineNoticeStack(state.notice, SnackbarHostState(), {}) }
        }
        val above6 = appQuantityString(R.plurals.timeline_new_items_above_notice, 6, 6)
        compose.onNodeWithText(above6).assertExists()
        compose.runOnIdle { pending.value = 9 }
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText(above6).assertExists()
        compose.onNodeWithText(appQuantityString(R.plurals.timeline_new_items_above_notice, 9, 9)).assertDoesNotExist()
    }

    private fun errorScenario(dark: Boolean) {
        val state = NewItemsNoticeState().apply { update(3, false) }
        val snackbar = SnackbarHostState()
        var clicked = false
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                LaunchedEffect(Unit) { snackbar.showSnackbar("更新に失敗しました", duration = SnackbarDuration.Indefinite) }
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize()) { TimelineNoticeStack(state.notice, snackbar, { clicked = true }) }
                }
            }
        }
        val error = compose.onNodeWithText("更新に失敗しました").fetchSemanticsNode().boundsInRoot
        val above3 = appQuantityString(R.plurals.timeline_new_items_above_notice, 3, 3)
        val notice = compose.onNodeWithText(above3).fetchSemanticsNode().boundsInRoot
        assertTrue(error.bottom < notice.top)
        val screenshot = compose.onRoot().captureToImage().asAndroidBitmap()
        val output = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
            "new-items-notice-${if (dark) "dark" else "light"}.png")
        output.outputStream().use { screenshot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        compose.onNodeWithText(above3).performClick()
        compose.runOnIdle { assertTrue(clicked) }
    }
}
