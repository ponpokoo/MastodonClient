package io.github.ponpokoo.mastodonclient

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ponpokoo.mastodonclient.core.preferences.AvatarIconShape
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.domain.repository.AppMaintenanceRepository
import io.github.ponpokoo.mastodonclient.feature.settings.SettingsMaintenanceViewModel
import io.github.ponpokoo.mastodonclient.feature.settings.SettingsPage
import io.github.ponpokoo.mastodonclient.feature.settings.SettingsPageContent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test

class AvatarShapeSettingsDeviceTest {
    @get:Rule val rule = createComposeRule()

    @Test fun shapeChoiceUpdatesPreviewAndResetRestoresSquare() {
        val dataStore = object : DataStore<Preferences> {
            override val data = MutableStateFlow(emptyPreferences())
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
                transform(data.value).also { data.value = it }
        }
        val store = UserPreferencesStore(dataStore)
        val maintenance = SettingsMaintenanceViewModel(object : AppMaintenanceRepository {
            override val versionName = "test"
            override val versionCode = 1L
            override suspend fun clearImageCache() = Unit
        })
        rule.setContent {
            MaterialTheme(colorScheme = lightColorScheme(surface = Color.Red, background = Color.White)) {
                SettingsPageContent(SettingsPage.Timeline, {}, maintenance, store, null, emptyList(), {}, {}, {},
                    preferences = store.preferences.collectAsStateWithLifecycle(initialValue = AppPreferences()).value,
                )
            }
        }
        assertAvatarCorner(isSquare = true)
        rule.onNodeWithText(appString(R.string.settings_timeline_avatar_shape)).performScrollTo().performClick()
        rule.onNodeWithText(appString(R.string.settings_timeline_avatar_shape_circle)).performClick()
        rule.runOnIdle {
            assertEquals(AvatarIconShape.Circle, runBlocking {
                UserPreferencesStore(dataStore).preferences.first().timelineDisplay.avatarIconShape
            })
        }
        assertAvatarCorner(isSquare = false)
        rule.onNodeWithTag("settings_screen").performScrollToNode(hasText(appString(R.string.settings_timeline_reset_display)))
        rule.onNodeWithText(appString(R.string.settings_timeline_reset_display)).performClick()
        rule.runOnIdle {
            assertEquals(AvatarIconShape.Square, runBlocking { store.preferences.first().timelineDisplay.avatarIconShape })
        }
        assertAvatarCorner(isSquare = true)
    }

    private fun assertAvatarCorner(isSquare: Boolean) {
        rule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("status_author_avatar"))
        val pixels = rule.onNodeWithTag("status_author_avatar").captureToImage().toPixelMap()
        val corner = pixels[0, 0]
        assertNotEquals(pixels[pixels.width / 2, pixels.height / 2], corner)
        val shoulder = pixels[pixels.width * 3 / 20, pixels.height / 10]
        if (isSquare) assertNotEquals(corner, shoulder) else assertEquals(corner, shoulder)
    }
}
