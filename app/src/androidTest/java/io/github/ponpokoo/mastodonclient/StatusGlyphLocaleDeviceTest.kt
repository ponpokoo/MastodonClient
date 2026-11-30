package io.github.ponpokoo.mastodonclient

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.core.app.LocaleManagerCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.FabPosition
import io.github.ponpokoo.mastodonclient.core.preferences.FabPositionStore
import io.github.ponpokoo.mastodonclient.core.preferences.ThemeMode
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.StatusDetail
import io.github.ponpokoo.mastodonclient.domain.model.TimelinePage
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.repository.AuthRepository
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.feature.common.StatusActionsViewModel
import io.github.ponpokoo.mastodonclient.feature.detail.StatusDetailScreen
import io.github.ponpokoo.mastodonclient.feature.detail.StatusDetailViewModel
import io.github.ponpokoo.mastodonclient.feature.main.MainSessionViewModel
import io.github.ponpokoo.mastodonclient.feature.notifications.NotificationsViewModel
import io.github.ponpokoo.mastodonclient.feature.profile.ProfileViewModel
import io.github.ponpokoo.mastodonclient.feature.search.SearchViewModel
import io.github.ponpokoo.mastodonclient.feature.timeline.HomeTimelineScreen
import io.github.ponpokoo.mastodonclient.feature.timeline.TimelineViewModel
import io.github.ponpokoo.mastodonclient.ui.theme.MastodonClientTheme
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class StatusGlyphLocaleDeviceTest {
    @get:Rule val rule = createComposeRule()

    private val body = "骨　直　令　返　曜"
    private val posts = listOf(
        post("ja", "Japanese (ja)", "ja"),
        post("zh", "Chinese (zh)", "zh"),
        post("zh-Hans", "Simplified Chinese (zh-Hans)", "zh-Hans"),
        post("zh-Hant", "Traditional Chinese (zh-Hant)", "zh-Hant"),
        post("missing", "No post language", null),
        post("unknown", "Undetermined language (und)", "und"),
    )

    @Test fun englishUiUsesPostLocalesInHomeAndDetail() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val englishConfiguration = Configuration(context.resources.configuration).apply { setLocale(Locale.US) }
        val englishResources = context.createConfigurationContext(englishConfiguration).resources
        val systemLocales = LocaleManagerCompat.getSystemLocales(context).toLanguageTags().split(",")
        InstrumentationRegistry.getArguments().getString("glyphSystemLanguage")?.let {
            assertEquals(it, Locale.forLanguageTag(systemLocales.first()).language)
            assertEquals("en", context.resources.configuration.locales[0].language)
        }
        val expected = posts.associate { post ->
            val language = post.language?.takeUnless { it == "und" }
            post.statusId to (listOfNotNull(language) + systemLocales).distinct()
        }
        val session = AccountSession("language", "https://example.test", "me", "me", "Me", "", "")
        val repository = object : TimelineRepository {
            override suspend fun getHomeTimeline(session: AccountSession, maxId: String?, limit: Int) =
                Result.success(TimelinePage(posts, null, true))

            override suspend fun getStatusDetail(session: AccountSession, statusId: String) =
                Result.success(StatusDetail(posts.single { it.statusId == statusId }, emptyList(), emptyList()))
        }
        val auth = object : AuthRepository {
            override suspend fun restoreSession() = session
            override suspend fun getSessions() = listOf(session)
            override suspend fun createAuthorizationUrl(instanceUrl: String) = Result.success("")
            override suspend fun completeAuthorization(callbackUrl: String) = Result.success(session)
            override suspend fun logout() = Unit
        }
        val store = ViewModelStore()
        val detail = mutableStateOf<StatusDetailViewModel?>(null)
        lateinit var main: MainSessionViewModel
        lateinit var home: TimelineViewModel
        lateinit var search: SearchViewModel
        lateinit var notifications: NotificationsViewModel
        lateinit var profile: ProfileViewModel
        lateinit var actions: StatusActionsViewModel
        rule.runOnIdle {
            main = MainSessionViewModel(auth, repository).also { store.put("main", it) }
            home = TimelineViewModel(repository, main.browsing, SavedStateHandle()).also { store.put("home", it) }
            search = SearchViewModel(repository, main.browsing).also { store.put("search", it) }
            notifications = NotificationsViewModel(repository, main.browsing).also { store.put("notifications", it) }
            profile = ProfileViewModel(repository, main.browsing).also { store.put("profile", it) }
            actions = StatusActionsViewModel(repository, main.browsing).also { store.put("actions", it) }
        }
        try {
            rule.setContent {
                CompositionLocalProvider(LocalResources provides englishResources) {
                    MastodonClientTheme(themeMode = ThemeMode.Light) {
                        val model = detail.value
                        if (model == null) {
                            HomeTimelineScreen(
                                home, main, search, notifications, profile, actions, NoFabPosition,
                                onLoggedOut = {},
                                onStatusClick = { id ->
                                    detail.value = StatusDetailViewModel(id, repository, auth, browsing = main.browsing)
                                        .also { store.put("detail", it) }
                                },
                                onCompose = {}, onQuote = { _, _ -> }, onOpenLink = {},
                                openLinksInApp = true, onOpenLinksInAppChange = {}, onAccountClick = {},
                                onMediaClick = { _, _ -> }, onSettings = {}, onFollowers = {}, onFollowing = {},
                                onEditStatus = {}, onOpenLists = {}, onOpenBookmarks = {}, onOpenFavourites = {},
                            )
                        } else {
                            StatusDetailScreen(
                                model, AppPreferences(), onBack = { detail.value = null },
                                onReply = {}, onQuote = { _, _ -> }, onEditStatus = {}, onOpenLink = {},
                                onAccountClick = {}, onMediaClick = { _, _ -> }, onStatusClick = {},
                            )
                        }
                    }
                }
            }
            rule.waitUntil(10_000) { rule.onAllNodes(cardFor(posts.first())).fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithTag("main_tab_home").assertIsDisplayed()
            capture("timeline")
            for ((index, post) in posts.withIndex()) {
                rule.onNodeWithTag("timeline_list").performScrollToIndex(index)
                assertBodyLocales(post, expected.getValue(post.statusId))
                rule.onNode(cardFor(post)).performClick()
                rule.waitUntil(5_000) {
                    rule.onAllNodes(hasTestTag("status_detail")).fetchSemanticsNodes().isNotEmpty()
                }
                rule.onNodeWithTag("status_detail").assertIsDisplayed()
                assertBodyLocales(post, expected.getValue(post.statusId))
                capture("detail-${post.statusId}")
                rule.runOnIdle { detail.value = null }
            }
        } finally {
            rule.runOnIdle { store.clear() }
        }
    }

    private fun assertBodyLocales(post: TimelineStatus, expected: List<String>) {
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNode(hasText(body) and hasAnyAncestor(cardFor(post)), useUnmergedTree = true)
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val input = layouts.single().layoutInput
        assertEquals(body, input.text.text)
        assertEquals(post.author.displayName, expected, input.style.localeList?.map { it.toLanguageTag() })
    }

    private fun cardFor(post: TimelineStatus) = hasTestTag("timeline_status") and
        (hasText(post.author.displayName) or hasAnyDescendant(hasText(post.author.displayName)))

    private fun capture(name: String) {
        val label = InstrumentationRegistry.getArguments().getString("glyphScreenshots") ?: return
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(requireNotNull(context.getExternalFilesDir(null)), "glyphs-$label-$name.png")
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    private fun post(id: String, label: String, language: String?) = TimelineStatus(
        timelineId = id, statusId = id, createdAt = "2026-11-30T00:00:00Z",
        author = StatusAuthor(id, label, "$id@example.test", ""), boostedBy = null, contentHtml = "<p>$body</p>",
        spoilerText = "", sensitive = false, visibility = "public", url = null,
        repliesCount = 0, boostsCount = 0, favouritesCount = 0, mediaAttachments = emptyList(), language = language,
    )

    private object NoFabPosition : FabPositionStore {
        override val fabPosition = flowOf<FabPosition?>(null)
        override suspend fun setFabPosition(position: FabPosition) = Unit
        override suspend fun resetFabPosition() = Unit
    }
}
