package io.github.ponpokoo.mastodonclient

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ponpokoo.mastodonclient.core.preferences.ThemeMode
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.StatusTranslation
import io.github.ponpokoo.mastodonclient.domain.model.TimelinePage
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession
import io.github.ponpokoo.mastodonclient.feature.status.LocalStatusTranslation
import io.github.ponpokoo.mastodonclient.feature.status.StatusCard
import io.github.ponpokoo.mastodonclient.feature.status.StatusMenuDialog
import io.github.ponpokoo.mastodonclient.feature.status.StatusTranslationUi
import io.github.ponpokoo.mastodonclient.feature.status.StatusTranslationViewModel
import io.github.ponpokoo.mastodonclient.feature.status.TranslationTarget
import io.github.ponpokoo.mastodonclient.ui.theme.MastodonClientTheme
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class StatusTranslationDeviceTest {
    @get:Rule val rule = createComposeRule()

    @Test fun menuTranslatesAndBothOriginalActionsRestoreTheSourceLocale() {
        val original = "汉字的字形：骨　直　令"
        val translated = "漢字の字形：骨　直　令"
        val post = TimelineStatus(
            timelineId = "boost-id", statusId = "original-id", createdAt = "2026-11-30T00:00:00Z",
            author = StatusAuthor("author", "Translation sample", "author@example.test", ""),
            boostedBy = null, contentHtml = "<p>$original</p>", spoilerText = "", sensitive = false,
            visibility = "public", url = null, repliesCount = 0, boostsCount = 0, favouritesCount = 0,
            mediaAttachments = emptyList(), language = "zh",
        )
        val session = AccountSession("translation", "https://example.test", "me", "me", "Me", "", "")
        val browsing = BrowsingSession().apply { activate(session) }
        val snapshot = browsing.snapshot.value
        val response = CompletableDeferred<Result<StatusTranslation>>()
        val calls = mutableListOf<Pair<String, String>>()
        val repository = object : TimelineRepository {
            override suspend fun getHomeTimeline(session: AccountSession, maxId: String?, limit: Int) =
                Result.success(TimelinePage(listOf(post), null, true))

            override suspend fun translateStatus(session: AccountSession, statusId: String, language: String): Result<StatusTranslation> {
                calls += statusId to language
                return response.await()
            }
        }
        val store = ViewModelStore()
        lateinit var model: StatusTranslationViewModel
        val target = TranslationTarget("ja", followsDevice = false)
        val pairs = mapOf("zh" to listOf("ja"))
        rule.runOnIdle { model = StatusTranslationViewModel(repository, browsing).also { store.put("translation", it) } }
        try {
            rule.setContent {
                val state by model.state.collectAsStateWithLifecycle()
                var bodyVisible by remember { mutableStateOf<Boolean?>(null) }
                val ui = StatusTranslationUi(target, pairs, state.entries,
                    translate = { model.translate(snapshot, it, target, pairs) },
                    showOriginal = { model.showOriginal(snapshot, it) },
                )
                CompositionLocalProvider(LocalStatusTranslation provides ui) {
                    MastodonClientTheme(themeMode = ThemeMode.Light) {
                        Column {
                            StatusCard(post, onStatusClick = null, onMoreClick = { _, visible -> bodyVisible = visible },
                                onUnavailableAction = {})
                        }
                        bodyVisible?.let { visible ->
                            StatusMenuDialog(post, isOwnStatus = false, onDismiss = { bodyVisible = null },
                                onOpenBrowser = {}, onPin = {}, onEdit = {}, onDelete = {}, onAddToList = {},
                                onFollow = {}, onUnfollow = {}, onMute = {}, onBlock = {}, onReport = {},
                                bodyVisible = visible)
                        }
                    }
                }
            }
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val chinese = Locale.CHINESE.getDisplayName(context.resources.configuration.locales[0])
            val translateLabel = appString(R.string.post_translate_from, chinese)
            val originalLabel = appString(R.string.post_show_original)
            val attribution = appString(R.string.post_translation_attribution, "LibreTranslate", chinese)
            assertBodyLocale(original, "zh")
            rule.onNodeWithText(translateLabel).assertDoesNotExist()
            openMenu()
            capture("menu", rule.onNode(isDialog()))
            rule.onNodeWithText(translateLabel).performClick()
            assertBodyLocale(original, "zh")
            rule.runOnIdle {
                assertEquals(listOf("original-id" to "ja"), calls)
                response.complete(Result.success(StatusTranslation("<p>$translated</p>", "ja", "zh", "LibreTranslate")))
            }
            rule.waitUntil(5_000) { rule.onAllNodes(hasText(attribution)).fetchSemanticsNodes().isNotEmpty() }
            assertBodyLocale(translated, "ja")
            capture("translated", rule.onNodeWithTag("timeline_status"))
            rule.onNodeWithText(originalLabel).performClick()
            assertBodyLocale(original, "zh")
            rule.onNodeWithText(attribution).assertDoesNotExist()
            openMenu()
            rule.onNodeWithText(translateLabel).performClick()
            assertBodyLocale(translated, "ja")
            openMenu()
            rule.onNode(hasText(originalLabel) and hasAnyAncestor(isDialog())).performClick()
            assertBodyLocale(original, "zh")
            rule.onNodeWithText(attribution).assertDoesNotExist()
            rule.runOnIdle { assertEquals(1, calls.size) }
        } finally {
            rule.runOnIdle { store.clear() }
        }
    }

    private fun openMenu() = rule.onNodeWithContentDescription(appString(R.string.post_menu_title)).performClick()

    private fun assertBodyLocale(body: String, tag: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(body, useUnmergedTree = true).assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(tag, layouts.single().layoutInput.style.localeList?.get(0)?.toLanguageTag())
    }

    private fun capture(name: String, node: SemanticsNodeInteraction) {
        val screenshotLabel = InstrumentationRegistry.getArguments().getString("translationScreenshots") ?: return
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bitmap = node.captureToImage().asAndroidBitmap()
        val file = File(requireNotNull(context.getExternalFilesDir(null)), "translation-$screenshotLabel-$name.png")
        file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }
}
