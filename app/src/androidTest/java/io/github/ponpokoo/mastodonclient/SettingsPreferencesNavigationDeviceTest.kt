package io.github.ponpokoo.mastodonclient

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.AutoplayPolicy
import io.github.ponpokoo.mastodonclient.core.preferences.ThemeMode
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.repository.AppMaintenanceRepository
import io.github.ponpokoo.mastodonclient.feature.settings.SettingsMaintenanceViewModel
import io.github.ponpokoo.mastodonclient.feature.settings.SettingsScreen
import io.github.ponpokoo.mastodonclient.ui.theme.MastodonClientTheme
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SettingsPreferencesNavigationDeviceTest {
    @get:Rule val rule = createComposeRule()

    @Test fun loadedPreferencesSurvivePageNavigationAccountSwitchingAndSettingsReentry() {
        val subscriptions = AtomicInteger()
        val lateReaders = CompletableDeferred<Unit>()
        val data = object : DataStore<Preferences> {
            val saved = MutableStateFlow(emptyPreferences())
            override val data = flow {
                // The host already loaded settings. New page collectors must not be needed
                // to replace default values, even when their first emission is delayed.
                if (subscriptions.incrementAndGet() > 1) lateReaders.await()
                emitAll(saved)
            }
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
                transform(saved.value).also { saved.value = it }
        }
        val store = UserPreferencesStore(data)
        val account = AccountSession("a", "https://one.example", "me", "me", "Me", "", "unused")
        val second = AccountSession("b", "https://two.example", "other", "other", "Other", "", "unused")
        var cacheClears = 0
        val maintenance = SettingsMaintenanceViewModel(object : AppMaintenanceRepository {
            override val versionName = "test"
            override val versionCode = 1L
            override suspend fun clearImageCache() {
                cacheClears++
            }
        })
        runBlocking {
            store.setThemeMode(ThemeMode.Dark)
            store.setGifAutoplay(AutoplayPolicy.Never)
            store.setExpandSpoilers(account.sessionId, true)
            store.setExpandSpoilers(second.sessionId, false)
        }
        var settingsVisible by mutableStateOf(true)
        var browsingAccount by mutableStateOf(account)
        rule.setContent {
            val preferences by store.preferences.collectAsStateWithLifecycle(initialValue = AppPreferences())
            MastodonClientTheme(preferences.themeMode) {
                if (settingsVisible) {
                    SettingsScreen(
                        store = store,
                        preferences = preferences,
                        activeSession = browsingAccount,
                        sessions = listOf(account, second),
                        maintenance = maintenance,
                        onBack = { settingsVisible = false },
                        onLogout = {},
                        onAddAccount = {},
                    )
                } else {
                    TextButton(onClick = { settingsVisible = true }) { Text("設定を開く") }
                }
            }
        }

        openPage("Appearance")
        rule.onNodeWithText(appString(R.string.settings_appearance_theme_dark)).assertIsDisplayed()
        rule.onNodeWithText(appString(R.string.settings_appearance_theme)).performClick()
        rule.onNode(hasText(appString(R.string.settings_appearance_theme_light)) and hasAnyAncestor(isPopup())).performClick()
        rule.onNodeWithText(appString(R.string.settings_appearance_theme_light)).assertIsDisplayed()
        back()

        openPage("Browsing")
        rule.onNodeWithText(appString(R.string.settings_media_gif_autoplay)).assertIsDisplayed()
        rule.onAllNodesWithText(appString(R.string.settings_media_autoplay_never)).assertCountEquals(2)
        back()

        openPage("PostingAndReading")
        rule.onNodeWithTag("switch_expand_cw").assertIsOn()
        rule.onNodeWithText(appString(R.string.settings_media_expand_content_warning)).performClick()
        rule.onNodeWithTag("switch_expand_cw").assertIsOff()
        // External changes must also reach the currently displayed page.
        runBlocking { store.setExpandSpoilers(account.sessionId, true) }
        rule.onNodeWithTag("switch_expand_cw").assertIsOn()
        back()

        // Switching target account on Settings Root must not change the active browsing account.
        rule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_account_switcher"))
        rule.onNodeWithTag("settings_account_switcher").performClick()
        rule.onNode(hasText("Other") and hasAnyAncestor(hasTestTag("account_switch_dialog"))).performClick()
        assertEquals(account, browsingAccount)
        openPage("PostingAndReading")
        rule.onNodeWithText("@other · two.example").assertIsDisplayed()
        rule.onNodeWithTag("switch_expand_cw").assertIsOff()
        back()

        // Flattened image cache action confirms before clearing and reports via snackbar.
        rule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_clear_image_cache"))
        rule.onNodeWithTag("settings_clear_image_cache").performClick()
        rule.onNode(hasText(appString(R.string.action_delete)) and hasAnyAncestor(isDialog())).performClick()
        rule.onNodeWithText(appString(R.string.settings_storage_cache_cleared)).assertIsDisplayed()
        assertEquals(1, cacheClears)

        back()
        rule.onNodeWithText("設定を開く").performClick()
        openPage("Appearance")
        rule.onNodeWithText(appString(R.string.settings_appearance_theme_light)).assertIsDisplayed()
        back()
        openPage("PostingAndReading")
        rule.onNodeWithTag("switch_expand_cw").assertIsOn()
    }

    private fun openPage(name: String) {
        rule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_category_$name"))
        rule.onNodeWithTag("settings_category_$name").performScrollTo().performClick()
    }

    private fun back() { rule.onNodeWithContentDescription(appString(R.string.action_back)).performClick() }
}
