package io.github.ponpokoo.mastodonclient

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.platform.app.InstrumentationRegistry
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.core.preferences.ThemeMode
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.ui.theme.MastodonClientTheme
import io.github.ponpokoo.mastodonclient.domain.model.*
import io.github.ponpokoo.mastodonclient.domain.repository.AppMaintenanceRepository
import io.github.ponpokoo.mastodonclient.feature.common.LocalReadingSettings
import io.github.ponpokoo.mastodonclient.feature.common.ReadingSettings
import io.github.ponpokoo.mastodonclient.feature.settings.*
import io.github.ponpokoo.mastodonclient.feature.status.StatusCard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ReadingSettingsDeviceTest {
    @get:Rule val rule = createComposeRule()

    @Test fun manualMediaChoiceSurvivesCwAndBodyFilterRefolding() {
        val current = mutableStateOf(post.copy(spoilerText = "注意文", sensitive = true))
        val reading = mutableStateOf(ReadingSettings("a", ReadingPreferences(MediaDisplay.ShowAll, true)))
        rule.setContent { MaterialTheme {
            CompositionLocalProvider(LocalReadingSettings provides reading.value) {
                StatusCard(current.value, onStatusClick = null, onUnavailableAction = {})
            }
        } }
        rule.onNodeWithText(appString(R.string.post_hide_media)).performClick()
        rule.onNodeWithText("注意文").performClick()
        rule.onNodeWithText("注意文").performClick()
        rule.onNodeWithTag("media_attachment").assertDoesNotExist()
        rule.onNodeWithText(appString(R.string.post_reveal_sensitive_media)).performClick()
        rule.runOnIdle {
            reading.value = reading.value.copy(preferences = ReadingPreferences(MediaDisplay.HideAll, true))
        }
        rule.onNodeWithText("注意文").performClick()
        rule.onNodeWithText("注意文").performClick()
        rule.onNodeWithTag("media_attachment").assertExists()
        rule.runOnIdle {
            current.value = current.value.copy(filterDisplay = FilterPresentation(
                warnings = listOf(ServerFilter("warning", "警告", setOf("home"))),
            ))
        }
        rule.onNodeWithTag("media_attachment").assertDoesNotExist()
        rule.onNodeWithTag("filter_reveal").performClick()
        rule.onNodeWithTag("media_attachment").assertExists()
        rule.onNodeWithTag("filter_reveal").performClick()
        rule.onNodeWithTag("media_attachment").assertDoesNotExist()
        rule.onNodeWithTag("filter_reveal").performClick()
        rule.onNodeWithTag("media_attachment").assertExists()
    }

    @Test fun mediaAndCwChoicesPersistPerAccountIndependentlyOfServerCacheUpdates() {
        val data = object : DataStore<Preferences> {
            override val data = MutableStateFlow(emptyPreferences())
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
                transform(data.value).also { data.value = it }
        }
        val store = UserPreferencesStore(data)
        val account = AccountSession("a", "https://a.example/", "account-a", "alice", "Alice", "", "token-a")
        val other = account.copy(sessionId = "b", accountId = "account-b")
        val active = mutableStateOf(account)
        val theme = mutableStateOf(ThemeMode.Light)
        val maintenance = SettingsMaintenanceViewModel(object : AppMaintenanceRepository {
            override val versionName = "test"
            override val versionCode = 1L
            override suspend fun clearImageCache() = Unit
        })
        rule.setContent {
            MastodonClientTheme(themeMode = theme.value) {
                SettingsPageContent(SettingsPage.PostingAndReading, {}, maintenance, store, active.value,
                    listOf(account, other), {}, {}, {},
                    preferences = store.preferences.collectAsStateWithLifecycle(initialValue = AppPreferences()).value,
                )
            }
        }
        val labels = listOf(
            appString(R.string.settings_media_visibility_default),
            appString(R.string.settings_media_visibility_show_all),
            appString(R.string.settings_media_visibility_hide_all),
        )
        var previous = MediaDisplay.Default
        for ((media, label) in MediaDisplay.entries.zip(labels)) {
            rule.onNodeWithText(appString(R.string.settings_media_visibility)).performClick()
            rule.onNode(hasText(labels[MediaDisplay.entries.indexOf(previous)]) and hasAnyAncestor(isPopup())).assertIsSelected()
            if (media != previous) rule.onNode(hasText(label) and hasAnyAncestor(isPopup())).assertIsNotSelected()
            captureMenu("settings-media-menu-${theme.value.name.lowercase()}")
            rule.onNode(hasText(label) and hasAnyAncestor(isPopup())).performClick()
            rule.onNode(isPopup()).assertDoesNotExist()
            rule.runOnIdle {
                assertEquals(media, runBlocking { UserPreferencesStore(data).preferences.first().forAccount("a").mediaDisplay })
                theme.value = ThemeMode.Dark
            }
            previous = media
        }
        rule.onNodeWithText(appString(R.string.settings_media_expand_content_warning)).performClick()
        rule.runOnIdle {
            assertEquals(true, runBlocking { UserPreferencesStore(data).preferences.first().forAccount("a").expandSpoilers })
            active.value = other
        }
        rule.onNodeWithText(labels[0]).assertExists()
        rule.runOnIdle {
            assertEquals(false, runBlocking { store.preferences.first().forAccount("b").expandSpoilers })
            active.value = account
        }
        rule.onNodeWithText(labels[2]).assertExists()
        rule.runOnIdle {
            runBlocking {
                store.saveServerSettings("a", ServerAccountSettings(account.instanceUrl, account.accountId, defaults = PostingDefaults(visibility = "private")))
            }
        }
        rule.onNodeWithText(labels[2]).assertExists()
        rule.onNodeWithTag("switch_expand_cw").assertIsOn()
        rule.onNodeWithText(appString(R.string.settings_media_expand_content_warning)).performClick()
        rule.runOnIdle {
            assertEquals(false, runBlocking { UserPreferencesStore(data).preferences.first().forAccount("a").expandSpoilers })
        }
    }

    private fun captureMenu(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        java.io.File(context.getExternalFilesDir(null), "$name.png").outputStream().use {
            rule.onNode(isPopup()).captureToImage().asAndroidBitmap()
                .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun mediaPoliciesApplyToSensitiveAndOrdinaryMediaWithManualRevealAndRefolding() {
        val current = mutableStateOf(post)
        val reading = mutableStateOf(ReadingSettings("a", ReadingPreferences(MediaDisplay.Default, false)))
        rule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalReadingSettings provides reading.value) {
                    StatusCard(current.value, null, onUnavailableAction = {})
                }
            }
        }
        rule.onNodeWithTag("media_attachment").assertDoesNotExist()
        rule.onNodeWithText(appString(R.string.post_reveal_sensitive_media)).performClick()
        rule.onNodeWithTag("media_attachment").assertExists()
        rule.onNodeWithText(appString(R.string.post_hide_media)).performClick()
        rule.onNodeWithTag("media_attachment").assertDoesNotExist()
        rule.runOnIdle { reading.value = reading.value.copy(preferences = ReadingPreferences(MediaDisplay.ShowAll, false)) }
        // The manual hide survives a changed preference on this card.
        rule.onNodeWithTag("media_attachment").assertDoesNotExist()
        rule.runOnIdle { current.value = post.copy(statusId = "new") }
        rule.onNodeWithTag("media_attachment").assertExists()
        rule.runOnIdle { reading.value = reading.value.copy(preferences = ReadingPreferences(MediaDisplay.HideAll, false)) }
        rule.onNodeWithTag("media_attachment").assertDoesNotExist()
        rule.runOnIdle { current.value = post.copy(statusId = "ordinary", sensitive = false) }
        rule.onNodeWithText(appString(R.string.filter_warning_show_media)).performClick()
        rule.onNodeWithTag("media_attachment").assertExists()
        rule.onNodeWithText(appString(R.string.post_hide_media)).performClick()
        rule.onNodeWithTag("media_attachment").assertDoesNotExist()
        rule.runOnIdle { reading.value = ReadingSettings("b", ReadingPreferences(MediaDisplay.Default, false)) }
        rule.onNodeWithTag("media_attachment").assertExists()
    }

    @Test fun cwAndMediaPreferencesRemainIndependentAndNeverBypassServerWarnings() {
        val current = mutableStateOf(post.copy(spoilerText = "注意文"))
        val reading = mutableStateOf(ReadingSettings("a", ReadingPreferences(MediaDisplay.ShowAll, false)))
        rule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalReadingSettings provides reading.value) {
                    StatusCard(current.value, null, onUnavailableAction = {})
                }
            }
        }
        rule.onNodeWithText("本文").assertDoesNotExist()
        rule.onNodeWithTag("media_attachment").assertDoesNotExist()
        rule.runOnIdle { reading.value = reading.value.copy(preferences = ReadingPreferences(MediaDisplay.Default, true)) }
        rule.onNodeWithText("本文").assertExists()
        rule.onNodeWithTag("media_attachment").assertDoesNotExist()
        rule.onNodeWithText("注意文").performClick()
        rule.onNodeWithText("本文").assertDoesNotExist()
        rule.runOnIdle { current.value = current.value.copy(favouritesCount = 1) }
        rule.onNodeWithText("本文").assertDoesNotExist()
        rule.runOnIdle {
            reading.value = ReadingSettings("b", ReadingPreferences(MediaDisplay.ShowAll, true))
            current.value = current.value.copy(filterDisplay = FilterPresentation(warnings = listOf(ServerFilter("warn", "警告", setOf("home")))))
        }
        rule.onNodeWithText("本文").assertDoesNotExist()
        rule.onNodeWithTag("filter_reveal").performClick()
        rule.onNodeWithText("本文").assertExists()
        rule.runOnIdle {
            current.value = current.value.copy(filterDisplay = FilterPresentation(mediaWarnings = listOf(ServerFilter("blur", "画像", setOf("home"), action = "blur"))))
        }
        rule.onNodeWithText("本文").assertExists()
        rule.onNodeWithTag("media_attachment").assertDoesNotExist()
        rule.onNodeWithTag("filter_reveal").performClick()
        rule.onNodeWithTag("media_attachment").assertExists()
    }

    private val post = TimelineStatus("row", "post", "2026-10-12T00:00:00Z",
        StatusAuthor("author", "投稿者", "author@example.org", ""), null,
        "<p>本文</p>", "", true, "public", null, 0, 0, 0,
        mediaAttachments = listOf(MediaAttachment("image", "image", null, null, "画像")))
}
