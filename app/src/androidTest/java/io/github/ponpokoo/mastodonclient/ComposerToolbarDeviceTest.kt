package io.github.ponpokoo.mastodonclient

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.viewModelScope
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.*
import io.github.ponpokoo.mastodonclient.domain.repository.AuthRepository
import io.github.ponpokoo.mastodonclient.domain.repository.DraftMediaRepository
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.feature.compose.ComposePostScreen
import io.github.ponpokoo.mastodonclient.feature.compose.ComposePostViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class ComposerToolbarDeviceTest {
    @get:Rule val rule = createComposeRule()

    @Test fun languageSelectionAndToolbarInsertionsWorkInComposer() {
        val session = AccountSession("test", "https://example.test", "me", "me", "Me", "", "test-token")
        val preferences = object : DataStore<Preferences> {
            override val data = MutableStateFlow(emptyPreferences())
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
                transform(data.value).also { data.value = it }
        }
        lateinit var model: ComposePostViewModel
        rule.runOnIdle {
            model = ComposePostViewModel(null, null, object : TimelineRepository {
                override val serverSettings = MutableStateFlow(mapOf(session.sessionId to ServerAccountSettings(
                    session.instanceUrl, session.accountId, defaults = PostingDefaults(quotePolicy = "followers", quotePolicySupported = true),
                )))
                override suspend fun getHomeTimeline(session: AccountSession, maxId: String?, limit: Int) =
                    Result.success(TimelinePage(emptyList(), null, true))
            }, object : AuthRepository {
                override suspend fun createAuthorizationUrl(instanceUrl: String) = Result.success("")
                override suspend fun completeAuthorization(callbackUrl: String) = Result.success(session)
                override suspend fun restoreSession() = session
                override suspend fun getSessions() = listOf(session)
                override suspend fun logout() = Unit
            }, UserPreferencesStore(preferences), {}, object : DraftMediaRepository {
                override suspend fun importMedia(sessionId: String, uris: List<String>) = Result.success(io.github.ponpokoo.mastodonclient.domain.model.MediaImportResult())
            })
        }
        try {
            rule.setContent { MaterialTheme { ComposePostScreen(model, onClose = {}, onPosted = {}) } }
            rule.waitUntil(5_000) { !model.uiState.value.isLoading }
            val jaOptionLabel = "${Locale.forLanguageTag("ja").getDisplayLanguage(appDisplayLocale())} (ja)"
            rule.onNodeWithText("引用許可").assertDoesNotExist()
            rule.onNodeWithContentDescription(appString(R.string.compose_language_description, appString(R.string.compose_default_language))).performScrollTo().performClick()
            rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(jaOptionLabel))
            rule.onNodeWithText(jaOptionLabel).performClick()
            rule.runOnIdle { assertEquals("ja", model.uiState.value.language) }
            rule.onNodeWithContentDescription(appString(R.string.compose_language_description, "ja")).performScrollTo().performClick()
            rule.onNodeWithText(appString(R.string.compose_default_language)).performClick()
            rule.runOnIdle { assertNull(model.uiState.value.language) }

            rule.onNodeWithTag("compose_text").performTextInput("前後")
            rule.onNodeWithTag("compose_text").performTextInputSelection(TextRange(1))
            rule.onNodeWithContentDescription(appString(R.string.compose_insert_hashtag)).performScrollTo().performClick()
            rule.runOnIdle {
                assertEquals("前#後", model.uiState.value.text)
                assertEquals("followers", model.uiState.value.quotePolicy)
            }
            rule.onNodeWithContentDescription(appString(R.string.compose_emoji_picker_title)).performScrollTo().performClick()
            rule.onNodeWithContentDescription(appString(R.string.emoji_category_description, appString(R.string.emoji_category_faces))).performClick()
            rule.onNodeWithText("😊").performTouchInput { longClick() }
            rule.onNodeWithText(appString(R.string.compose_insert_emoji)).performClick()
            rule.onNodeWithTag("reaction_picker_sheet").assertDoesNotExist()
            rule.onNodeWithTag("compose_text").assertIsFocused()
            rule.runOnIdle { assertEquals("前#😊後", model.uiState.value.text) }
        } finally {
            rule.runOnIdle { model.viewModelScope.cancel() }
        }
    }
}
