package io.github.ponpokoo.mastodonclient

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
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
import io.github.ponpokoo.mastodonclient.domain.model.SearchResults
import io.github.ponpokoo.mastodonclient.domain.model.SearchTarget
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.repository.AppMaintenanceRepository
import io.github.ponpokoo.mastodonclient.feature.common.toShape
import io.github.ponpokoo.mastodonclient.feature.detail.StatusAccountsDialog
import io.github.ponpokoo.mastodonclient.feature.profile.AccountListItem
import io.github.ponpokoo.mastodonclient.feature.search.SearchTabState
import io.github.ponpokoo.mastodonclient.feature.search.SearchUiState
import io.github.ponpokoo.mastodonclient.feature.timeline.SearchContent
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
    private val account = StatusAuthor("alice", "Alice", "alice@example.test", "")

    @Test fun accountListClipsPlaceholderAndBorderWhenShapeChanges() {
        checkShapeChanges("account_list_avatar_alice") { preferences ->
            AccountListItem(
                account = account,
                avatarShape = preferences.timelineDisplay.avatarIconShape.toShape(),
                relationship = null,
                showFollowButton = false,
                enabled = true,
                onAccountClick = {},
                onFollowClick = {},
            )
        }
    }

    @Test fun accountSearchResultsChangeShapeWithoutRepeatingTheSearch() {
        val result = account.copy(avatarUrl = "android.resource://io.github.ponpokoo.mastodonclient/${R.drawable.nagisa_launcher_art}")
        val state = SearchUiState(
            searchQuery = "alice",
            isSearchActive = true,
            selectedTarget = SearchTarget.Accounts,
            tabs = mapOf(SearchTarget.Accounts to SearchTabState(
                results = SearchResults(listOf(result), emptyList(), emptyList()), endReached = true,
            )),
        )
        checkShapeChanges("search_account_avatar_alice") { preferences ->
            SearchContent(
                state, PaddingValues(), onQueryChanged = {}, onSearch = {}, onEnterSearch = {},
                onBack = {}, onClear = {}, onSelectTarget = {}, onLoadMore = {}, onRetry = {},
                onStatusClick = {}, onOpenLink = {}, onReply = {}, onBoost = {},
                onQuote = { _, _ -> }, onFavourite = {}, onReact = { _, _ -> },
                onAccountClick = {}, onMediaClick = { _, _ -> }, onMoreClick = { _, _ -> },
                preferences = preferences,
            )
        }
    }

    @Test fun openReactionListUpdatesItsAvatarShape() {
        checkShapeChanges("status_account_avatar_alice") { preferences ->
            StatusAccountsDialog(
                title = "リアクションした人",
                accounts = listOf(account),
                avatarShape = preferences.timelineDisplay.avatarIconShape.toShape(),
                isLoading = false,
                onDismiss = {},
                onAccountClick = {},
            )
        }
    }

    private fun checkShapeChanges(tag: String, content: @Composable (AppPreferences) -> Unit) {
        val preferences = mutableStateOf(AppPreferences())
        rule.setContent {
            MaterialTheme(colorScheme = lightColorScheme(surfaceVariant = Color.Red, outlineVariant = Color.Blue)) {
                content(preferences.value)
            }
        }
        // The search result image loads asynchronously.
        val avatar = rule.onNodeWithTag(tag, useUnmergedTree = true)
        rule.waitUntil(5_000) {
            val pixels = avatar.captureToImage().toPixelMap()
            pixels[pixels.width / 2, pixels.height / 2] != pixels[0, 0]
        }
        assertAvatarCorner(isSquare = true, tag)
        rule.runOnIdle {
            preferences.value = preferences.value.copy(
                timelineDisplay = preferences.value.timelineDisplay.copy(avatarIconShape = AvatarIconShape.Circle),
            )
        }
        assertAvatarCorner(isSquare = false, tag)
    }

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
        assertAvatarCorner(isSquare, "status_author_avatar")
    }

    private fun assertAvatarCorner(isSquare: Boolean, tag: String) {
        val pixels = rule.onNodeWithTag(tag, useUnmergedTree = true).captureToImage().toPixelMap()
        val corner = pixels[0, 0]
        assertNotEquals(pixels[pixels.width / 2, pixels.height / 2], corner)
        val shoulder = pixels[pixels.width * 3 / 20, pixels.height / 10]
        if (isSquare) assertNotEquals(corner, shoulder) else assertEquals(corner, shoulder)
    }
}
