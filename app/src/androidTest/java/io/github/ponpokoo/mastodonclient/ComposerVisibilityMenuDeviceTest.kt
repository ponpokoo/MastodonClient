package io.github.ponpokoo.mastodonclient

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso
import io.github.ponpokoo.mastodonclient.core.preferences.PostVisibility
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.feature.compose.ComposePostUiState
import io.github.ponpokoo.mastodonclient.feature.compose.ComposerPostContext
import io.github.ponpokoo.mastodonclient.ui.theme.MastodonClientTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class ComposerVisibilityMenuDeviceTest {
    @get:Rule val rule = createComposeRule()

    @Test fun visibilityMenuRespectsInitializationAndUpdatesSelection() {
        val account = AccountSession("vis-fixture", "https://fixture.example", "me", "me", "Me", "", "unused")
        var state by mutableStateOf(
            ComposePostUiState(
                selectedSession = account,
                visibility = PostVisibility.Public,
                isVisibilityInitialized = false,
            ),
        )
        var menuOpen by mutableStateOf(false)

        rule.setContent {
            MastodonClientTheme {
                ComposerPostContext(
                    state = state,
                    visibilityMenuOpen = menuOpen,
                    onClearReply = {},
                    onClearQuote = {},
                    onOpenAccountDialog = {},
                    onVisibilityMenuOpenChange = { menuOpen = it },
                    onVisibilitySelected = { selected ->
                        menuOpen = false
                        state = state.copy(visibility = selected)
                    },
                )
            }
        }

        // Before initialization completes, the visibility selector is hidden and non-interactive.
        rule.onNode(hasClickAction() and hasText(appString(R.string.post_visibility_public))).assertDoesNotExist()
        rule.runOnIdle { assertFalse(menuOpen) }

        // After initialization, opening the menu shows the current selection and updates on click.
        rule.runOnIdle { state = state.copy(isVisibilityInitialized = true) }
        rule.onNodeWithTag("compose_visibility").performClick()
        rule.onNode(hasText(appString(R.string.post_visibility_public)) and isSelected()).assertIsDisplayed()
        rule.onNodeWithText(appString(R.string.post_visibility_followers_only)).performClick()
        rule.runOnIdle {
            assertEquals(PostVisibility.FollowersOnly, state.visibility)
            assertFalse(menuOpen)
        }

        // Re-opening reflects the updated selection, and back navigation closes without changing it.
        rule.onNodeWithTag("compose_visibility").performClick()
        rule.onNode(hasText(appString(R.string.post_visibility_followers_only)) and isSelected()).assertIsDisplayed()
        Espresso.pressBack()
        rule.waitForIdle()
        rule.runOnIdle {
            assertFalse(menuOpen)
            assertEquals(PostVisibility.FollowersOnly, state.visibility)
        }
        rule.onNode(hasText(appString(R.string.post_visibility_followers_only)) and isSelected()).assertDoesNotExist()
    }
}
