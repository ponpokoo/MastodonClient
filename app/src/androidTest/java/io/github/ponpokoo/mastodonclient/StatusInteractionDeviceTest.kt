package io.github.ponpokoo.mastodonclient

import io.github.ponpokoo.mastodonclient.feature.timeline.LocalReactionEmojiPickerConnection
import io.github.ponpokoo.mastodonclient.feature.emoji.EmojiPickerDataSource
import io.github.ponpokoo.mastodonclient.feature.emoji.EmojiPickerEmojis
import kotlinx.coroutines.flow.flowOf
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.click
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.EmojiReaction
import io.github.ponpokoo.mastodonclient.domain.model.PreviewCard
import io.github.ponpokoo.mastodonclient.domain.model.CustomEmoji
import io.github.ponpokoo.mastodonclient.domain.model.StatusMention
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.model.QuoteMode
import io.github.ponpokoo.mastodonclient.feature.status.StatusCard
import io.github.ponpokoo.mastodonclient.feature.status.StatusActions
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.ActionIconSize
import io.github.ponpokoo.mastodonclient.core.preferences.TimelineDisplayPreferences
import io.github.ponpokoo.mastodonclient.feature.status.toStatusDisplayPreferences
import io.github.ponpokoo.mastodonclient.feature.status.StatusDisplayPreferences
import io.github.ponpokoo.mastodonclient.feature.status.LocalFavouriteListOpener
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ponpokoo.mastodonclient.core.preferences.ThemeMode
import io.github.ponpokoo.mastodonclient.ui.theme.MastodonClientTheme
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class StatusInteractionDeviceTest {
    @get:Rule val composeRule = createComposeRule()

    private fun showContent(content: @androidx.compose.runtime.Composable () -> Unit) {
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                io.github.ponpokoo.mastodonclient.feature.common.LocalServerCapabilities provides
                    io.github.ponpokoo.mastodonclient.domain.model.ServerCapabilities(
                        reactionApi = io.github.ponpokoo.mastodonclient.domain.model.EmojiReactionApi.Fedibird),
            ) { content() }
        }
    }

    @Test fun sharedServerCapabilitiesControlActionsEvenWhenPostFieldsAreAbsent() {
        val capabilities = mutableStateOf(io.github.ponpokoo.mastodonclient.domain.model.ServerCapabilities())
        var reactions = 0
        showContent {
            MaterialTheme {
                androidx.compose.runtime.CompositionLocalProvider(
                    io.github.ponpokoo.mastodonclient.feature.common.LocalServerCapabilities provides capabilities.value,
                ) {
                    StatusCard(
                        status = status().copy(reactions = listOf(EmojiReaction("👍", 1, false, null, emptySet()))),
                        onStatusClick = null,
                        actions = StatusActions(
                            onReact = { _, it -> reactions++ },
                        ),
                        onUnavailableAction = {},
                    )
                }
            }
        }
        val reactionLabel = appString(R.string.post_reaction)
        composeRule.onNodeWithContentDescription(reactionLabel).assertDoesNotExist()
        composeRule.onNodeWithTag("displayed_reaction").assertHasNoClickAction()
        composeRule.runOnIdle {
            capabilities.value = io.github.ponpokoo.mastodonclient.domain.model.ServerCapabilities(
                supportsEmojiReactions = true, reactionApi = io.github.ponpokoo.mastodonclient.domain.model.EmojiReactionApi.Pleroma)
        }
        composeRule.onNodeWithContentDescription(reactionLabel).assertDoesNotExist()
        composeRule.runOnIdle {
            capabilities.value = io.github.ponpokoo.mastodonclient.domain.model.ServerCapabilities(
                reactionApi = io.github.ponpokoo.mastodonclient.domain.model.EmojiReactionApi.Fedibird)
        }
        composeRule.onNodeWithContentDescription(reactionLabel).assertExists()
        composeRule.onNodeWithTag("displayed_reaction").assertHasClickAction().performClick()
        composeRule.runOnIdle {
            assertEquals(1, reactions)
            capabilities.value = io.github.ponpokoo.mastodonclient.domain.model.ServerCapabilities(
                reactionApi = io.github.ponpokoo.mastodonclient.domain.model.EmojiReactionApi.Unsupported)
        }
        composeRule.onNodeWithContentDescription(reactionLabel).assertDoesNotExist()
        composeRule.onNodeWithTag("displayed_reaction").assertHasNoClickAction()
    }

    @Test fun visibilityHeaderKeepsMenuReachableWithLargeTextAndLongAuthorNames() {
        val scale = mutableStateOf(1f)
        val theme = mutableStateOf(ThemeMode.Light)
        val visibility = mutableStateOf("public")
        var menus = 0
        showContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale.value)) {
                MastodonClientTheme(themeMode = theme.value) {
                    Surface {
                        StatusCard(
                            status = status().copy(visibility = visibility.value,
                                author = status().author.copy(displayName = "長い表示名を持つテストユーザー", accountName = "long-account-name@example.test")),
                            onStatusClick = null,
                            onMoreClick = { _, _ -> menus++ },
                            onUnavailableAction = {},
                        )
                    }
                }
            }
        }
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            for (fontScale in listOf(1f, 1.3f, 2f)) {
                for ((value, label) in listOf(
                    "public" to appString(R.string.post_visibility_public),
                    "unlisted" to appString(R.string.post_visibility_unlisted),
                    "private" to appString(R.string.post_visibility_followers_only),
                    "direct" to appString(R.string.post_visibility_direct),
                )) {
                    composeRule.runOnIdle { theme.value = mode; scale.value = fontScale; visibility.value = value }
                    val icon = composeRule.onNodeWithContentDescription(label, useUnmergedTree = true)
                    icon.assertIsDisplayed()
                    val menu = composeRule.onNodeWithContentDescription(appString(R.string.post_menu_title))
                    menu.assertIsDisplayed()
                    assertTrue("Visibility overlaps menu at $mode / $fontScale / $value",
                        icon.fetchSemanticsNode().boundsInRoot.right <= menu.fetchSemanticsNode().boundsInRoot.left)
                    menu.performTouchInput { click(center) }
                    if (value == "public") {
                        val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
                        File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
                            "status-header-${mode.name.lowercase()}-$fontScale.png").outputStream().use {
                            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                        }
                    }
                }
            }
        }
        composeRule.runOnIdle { assertEquals(24, menus) }
    }

    @Test
    fun reactionVisibilityCanBeToggledWithoutHidingTheActionButton() {
        val preferences = mutableStateOf(AppPreferences())
        showContent {
            MaterialTheme {
                StatusCard(
                    status = status().copy(
                        reactions = listOf(EmojiReaction("👍", 2, false, null, emptySet()))),
                    onStatusClick = null,
                    actions = StatusActions(
                        onReact = { _, it ->  },
                    ),
                    onUnavailableAction = {},
                    preferences = preferences.value.toStatusDisplayPreferences(),
                )
            }
        }
        composeRule.onNodeWithTag("displayed_reaction").assertExists()
        composeRule.runOnIdle {
            preferences.value = preferences.value.copy(
                timelineDisplay = preferences.value.timelineDisplay.copy(showReactions = false),
            )
        }
        composeRule.onNodeWithTag("displayed_reaction").assertDoesNotExist()
        composeRule.onNodeWithContentDescription(appString(R.string.post_reaction)).assertExists()
        composeRule.runOnIdle {
            preferences.value = preferences.value.copy(
                timelineDisplay = preferences.value.timelineDisplay.copy(showReactions = true),
            )
        }
        composeRule.onNodeWithTag("displayed_reaction").assertExists()
    }

    @Test
    fun pressingActionCountHighlightsTheWholeButtonAndCancelClearsIt() {
        val theme = mutableStateOf(ThemeMode.Light)
        val iconSize = mutableStateOf(ActionIconSize.Small)
        val favourites = AtomicInteger()
        showContent {
            MastodonClientTheme(themeMode = theme.value) {
                Surface {
                    StatusCard(
                        status = status().copy(favouritesCount = 12),
                        onStatusClick = null,
                        actions = StatusActions(
                            onFavourite = { _ -> favourites.incrementAndGet() },
                        ),
                        onUnavailableAction = {},
                        preferences = StatusDisplayPreferences(
                            timelineDisplay = TimelineDisplayPreferences(
                                actionIconSize = iconSize.value,
                            ),
                        ),
                    )
                }
            }
        }

        val appearances = listOf(ThemeMode.Light, ThemeMode.Dark).flatMap { mode ->
            ActionIconSize.entries.map { mode to it }
        }
        for ((index, appearance) in appearances.withIndex()) {
            val (mode, size) = appearance
            composeRule.runOnIdle { theme.value = mode; iconSize.value = size }
            val action = composeRule.onNodeWithContentDescription(appString(R.string.post_favourite))
            val count = composeRule.onNodeWithText("12", useUnmergedTree = true)
            val before = action.captureToImage().toPixelMap()
            val countBefore = count.captureToImage().toPixelMap()
            composeRule.mainClock.autoAdvance = false
            try {
                count.performTouchInput { down(center) }
                composeRule.mainClock.advanceTimeBy(350)
                val image = action.captureToImage()
                val countPressed = count.captureToImage().toPixelMap()
                assertTrue(
                    "The count must receive press feedback in $mode / $size",
                    countBefore.width != countPressed.width || countBefore.height != countPressed.height ||
                        (0 until countBefore.width).any { x ->
                            (0 until countBefore.height).any { y -> countBefore[x, y] != countPressed[x, y] }
                        },
                )
                File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
                    "status-action-pressed-${mode.name.lowercase()}-${size.name.lowercase()}.png").outputStream().use {
                    image.asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                }
                count.performTouchInput { cancel() }
            } finally {
                composeRule.mainClock.autoAdvance = true
            }
            val canceled = action.captureToImage().toPixelMap()
            assertTrue("Cancel must clear the highlight in $mode / $size",
                (0 until before.width).all { x ->
                    (0 until before.height).all { y -> before[x, y] == canceled[x, y] }
                })
            composeRule.runOnIdle { assertEquals(index, favourites.get()) }
            count.performTouchInput { click() }
            composeRule.runOnIdle { assertEquals(index + 1, favourites.get()) }
        }
    }

    @Test
    fun narrowStatusWrapsActionsWithCountsAndKeepsEveryTargetReachable() {
        var shareRequests = 0
        val shareLabel = appString(R.string.action_share)
        showContent {
            MastodonClientTheme {
                Box(Modifier.width(320.dp)) {
                    StatusCard(
                        status = status().copy(url = null, repliesCount = 123, boostsCount = 456, favouritesCount = 789),
                        onStatusClick = null,
                        actions = StatusActions(
                            onReply = {},
                            onBoost = {},
                            onFavourite = {},
                            onBookmark = {},
                            onReact = { _, _ -> },
                        ),
                        onUnavailableAction = { if (it == shareLabel) shareRequests++ },
                        preferences = StatusDisplayPreferences(
                            timelineDisplay = TimelineDisplayPreferences(actionIconSize = ActionIconSize.Large),
                        ),
                    )
                }
            }
        }

        val labels = listOf(
            appString(R.string.action_reply),
            appString(R.string.post_boost),
            appString(R.string.post_favourite),
            appString(R.string.post_reaction),
            appString(R.string.post_bookmark),
            shareLabel,
        )
        val bounds = labels.map { label ->
            composeRule.onNodeWithContentDescription(label).assertIsDisplayed()
                .assertHasClickAction().getUnclippedBoundsInRoot()
        }
        assertTrue("The last action must wrap to a lower row", bounds.last().top > bounds.first().top)
        for ((previous, next) in bounds.zipWithNext()) {
            assertTrue("Actions must retain their order when wrapping",
                next.top > previous.top || (next.top == previous.top && next.left >= previous.right))
        }
        for (target in bounds) {
            // Layout bounds can round by a fraction of a dp when converted from pixels.
            val width = target.right - target.left
            val height = target.bottom - target.top
            assertTrue("Each action must retain its touch area", width >= 47.5.dp && height >= 47.5.dp)
        }
        composeRule.onNodeWithContentDescription(shareLabel).performTouchInput { click(center) }
        composeRule.runOnIdle { assertEquals(1, shareRequests) }
    }

    @Test
    fun longPressingFavouriteOpensFavouritedAccountsWithoutTogglingFavourite() {
        val favourites = AtomicInteger()
        val listedStatusId = AtomicReference<String?>(null)
        showContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFavouriteListOpener provides listedStatusId::set) {
                    StatusCard(
                        status = status().copy(favouritesCount = 1),
                        onStatusClick = null,
                        actions = StatusActions(
                            onFavourite = { _ -> favourites.incrementAndGet() },
                        ),
                        onUnavailableAction = {},
                    )
                }
            }
        }

        composeRule.onNodeWithContentDescription(appString(R.string.post_favourite_list_hint))
            .performTouchInput { longClick() }
        composeRule.runOnIdle {
            assertEquals(0, favourites.get())
            assertEquals("status-1", listedStatusId.get())
        }
    }

    @Test
    fun remoteCustomReactionTapSendsDomainAndLongPressOpensAccounts() {
        val sentReaction = AtomicReference<String?>(null)
        val listedReaction = AtomicReference<String?>(null)
        showContent {
            MaterialTheme {
                StatusCard(
                    status = status().copy(reactions = listOf(EmojiReaction("custom", 2, false,
                        "https://example.social/custom.png", emptySet(), domain = "misskey.example"))),
                    onStatusClick = null,
                    actions = StatusActions(
                        onReact = { _, value -> sentReaction.set(value) },
                    ),
                    onReactionLongPress = { listedReaction.set(it.name) },
                    onUnavailableAction = {},
                )
            }
        }

        composeRule.onNodeWithTag("displayed_reaction").performClick()
        composeRule.runOnIdle { assertEquals("custom@misskey.example", sentReaction.get()) }
        sentReaction.set(null)
        composeRule.onNodeWithTag("displayed_reaction").performTouchInput { longClick() }
        composeRule.runOnIdle {
            assertEquals(null, sentReaction.get())
            assertEquals("custom", listedReaction.get())
        }
    }

    @Test
    fun pickerShowsServerCustomEmojiAndSendsShortcode() {
        val sentReaction = AtomicReference<String?>(null)
        showContent {
            MaterialTheme {
                CompositionLocalProvider(
                    LocalReactionEmojiPickerConnection provides rememberTestEmojiPickerConnection(EmojiPickerDataSource(
                        customEmojis = flowOf(EmojiPickerEmojis(listOf(CustomEmoji("custom", "https://example.social/custom.png", "https://example.social/custom.png", "テスト")))),
                        loadHistory = { listOf("custom") },
                    )),
                ) {
                    StatusCard(
                        status = status(),
                        onStatusClick = null,
                        actions = StatusActions(
                            onReact = { _, value -> sentReaction.set(value) },
                        ),
                        onUnavailableAction = {},
                    )
                }
            }
        }

        composeRule.onNodeWithContentDescription(appString(R.string.post_reaction)).performClick()
        composeRule.onNodeWithText(appString(R.string.emoji_category_history)).assertExists()
        composeRule.onNodeWithTag("reaction_search").performTextInput(":custom:")
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription(":custom:").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription(":custom:").performClick()
        composeRule.runOnIdle { assertEquals("custom", sentReaction.get()) }
    }

    @Test
    fun longPressingEmojiHistoryRequiresConfirmationBeforeDeletion() {
        val saved = AtomicReference(listOf("👍"))
        showContent {
            MaterialTheme {
                CompositionLocalProvider(
                    LocalReactionEmojiPickerConnection provides rememberTestEmojiPickerConnection(EmojiPickerDataSource(
                        customEmojis = flowOf(EmojiPickerEmojis()),
                        loadHistory = { saved.get() }, saveHistory = { saved.set(it) },
                    )),
                ) {
                    StatusCard(
                        status = status(),
                        onStatusClick = null,
                        actions = StatusActions(
                            onReact = { _, it ->  },
                        ),
                        onUnavailableAction = {},
                    )
                }
            }
        }

        composeRule.onNodeWithContentDescription(appString(R.string.post_reaction)).performClick()
        composeRule.onAllNodesWithText("👍")[0].performTouchInput { longClick() }
        composeRule.onNodeWithText(appString(R.string.emoji_remove_history_title)).assertExists()
        composeRule.runOnIdle { assertEquals(listOf("👍"), saved.get()) }
        composeRule.onNodeWithText(appString(R.string.action_cancel)).performClick()
        composeRule.runOnIdle { assertEquals(listOf("👍"), saved.get()) }

        composeRule.onAllNodesWithText("👍")[0].performTouchInput { longClick() }
        composeRule.onNodeWithText(appString(R.string.action_delete)).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { saved.get().isEmpty() }
    }

    @Test
    fun contentWarningHidesBodyAndPreviewUntilExpanded() {
        showContent {
            MaterialTheme {
                StatusCard(
                    status = status().copy(
                        spoilerText = "映画の結末",
                        contentHtml = "<p>結末の本文</p>",
                        previewCard = PreviewCard("https://example.social/article", "記事の見出し", "説明",
                            "link", "", null, null),
                    ),
                    onStatusClick = null,
                    onUnavailableAction = {},
                )
            }
        }

        composeRule.onNodeWithText("CW").assertExists()
        composeRule.onNodeWithText("映画の結末").assertExists()
        composeRule.onNodeWithText("結末の本文").assertDoesNotExist()
        composeRule.onNodeWithText("記事の見出し").assertDoesNotExist()
        composeRule.onNodeWithText(appString(R.string.content_warning_show)).performClick()
        composeRule.onNodeWithText("結末の本文").assertExists()
        composeRule.onNodeWithText("記事の見出し").assertExists()
        composeRule.onNodeWithText(appString(R.string.content_warning_hide)).performClick()
        composeRule.onNodeWithText("結末の本文").assertDoesNotExist()
        composeRule.onNodeWithText("記事の見出し").assertDoesNotExist()
    }

    @Test
    fun contentWarningUsesCompactSingleRowForShortTextAndStacksLongText() {
        val spoiler = mutableStateOf("映画の結末")
        showContent {
            MaterialTheme {
                Box(Modifier.width(360.dp)) {
                    StatusCard(
                        status = status().copy(
                            spoilerText = spoiler.value,
                            contentHtml = "<p>本文</p>",
                        ),
                        onStatusClick = null,
                        onUnavailableAction = {},
                    )
                }
            }
        }

        val shortBadge = composeRule.onNodeWithText("CW", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val shortText = composeRule.onNodeWithText("映画の結末", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val shortToggle = composeRule.onNodeWithText(appString(R.string.content_warning_show), useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(shortText.left >= shortBadge.right)
        assertTrue(shortText.right <= shortToggle.left)
        assertTrue(shortText.top < shortToggle.bottom && shortText.bottom > shortToggle.top)

        val longWarning = "これは長めの内容警告テキストで二段レイアウトに切り替わります"
        composeRule.runOnIdle { spoiler.value = longWarning }
        val longBadge = composeRule.onNodeWithText("CW", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val longText = composeRule.onNodeWithText(longWarning, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val longToggle = composeRule.onNodeWithText(appString(R.string.content_warning_show), useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(longText.top >= longBadge.bottom)
        assertTrue(longText.top >= longToggle.bottom)

        composeRule.onNodeWithText(appString(R.string.content_warning_show)).performClick()
        composeRule.onNodeWithText("本文").assertExists()
    }

    @Test
    fun reactionsWrapOntoMultipleRows() {
        showContent {
            MaterialTheme {
                Box(Modifier.width(320.dp)) {
                    StatusCard(
                        status = status().copy(reactions = (1..6).map {
                            EmojiReaction("reaction$it", 1, false, null, emptySet())
                        }),
                        onStatusClick = null,
                        onUnavailableAction = {},
                    )
                }
            }
        }

        val positions = composeRule.onAllNodesWithTag("displayed_reaction").fetchSemanticsNodes()
            .map { it.boundsInRoot.top }
        assertEquals(6, positions.size)
        assertTrue(positions.distinct().size > 1)
    }

    @Test
    fun tappingBoostedByOpensBoosterNotStatus() {
        val openedAccount = AtomicReference<String?>(null)
        val openedStatus = AtomicReference<String?>(null)
        showContent {
            MaterialTheme {
                StatusCard(
                    status = status().copy(boostedBy = StatusAuthor("booster", "Alice", "alice@social.example", "")),
                    onStatusClick = openedStatus::set,
                    onAuthorClick = openedAccount::set,
                    onUnavailableAction = {},
                )
            }
        }

        composeRule.onNodeWithTag("status_booster").performClick()
        composeRule.runOnIdle {
            assertEquals("booster", openedAccount.get())
            assertEquals(null, openedStatus.get())
        }
    }

    @Test
    fun longPressingBoostOffersQuoteWithoutBoosting() {
        val boosts = AtomicInteger()
        val quoteMode = AtomicReference<QuoteMode?>(null)
        showContent {
            MaterialTheme {
                StatusCard(
                    status = status(),
                    onStatusClick = null,
                    actions = StatusActions(
                        onBoost = { _ -> boosts.incrementAndGet() },
                        onQuote = { _, value -> quoteMode.set(value) },
                    ),
                    onUnavailableAction = {},
                )
            }
        }

        composeRule.onNodeWithContentDescription(appString(R.string.post_boost_quote_hint))
            .performTouchInput { longClick() }
        composeRule.onNodeWithText(appString(R.string.action_quote)).performClick()

        composeRule.runOnIdle {
            assertEquals(0, boosts.get())
            assertEquals(QuoteMode.Native, quoteMode.get())
        }
        composeRule.onNodeWithContentDescription(appString(R.string.post_boost_quote_hint))
            .performTouchInput { longClick() }
        composeRule.onNodeWithText(appString(R.string.post_quote_with_link)).performClick()
        composeRule.runOnIdle {
            assertEquals(0, boosts.get())
            assertEquals(QuoteMode.Link, quoteMode.get())
        }
    }

    @Test
    fun legacyServerOffersOnlyLinkQuote() {
        val quoteMode = AtomicReference<QuoteMode?>(null)
        showContent {
            MaterialTheme {
                StatusCard(
                    status = status().copy(quoteApproval = null),
                    onStatusClick = null,
                    actions = StatusActions(
                        onQuote = { _, value -> quoteMode.set(value) },
                    ),
                    onUnavailableAction = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription(appString(R.string.post_boost_quote_hint))
            .performTouchInput { longClick() }
        composeRule.onNodeWithText(appString(R.string.action_quote)).assertDoesNotExist()
        composeRule.onNodeWithText(appString(R.string.post_quote_with_link)).performClick()
        composeRule.runOnIdle { assertEquals(QuoteMode.Link, quoteMode.get()) }
    }

    @Test
    fun nativeQuoteRespectsApprovalWhileLinkQuoteRemainsAvailable() {
        val approval = mutableStateOf("manual")
        val quoteMode = AtomicReference<QuoteMode?>(null)
        showContent {
            MaterialTheme {
                StatusCard(
                    status = status().copy(quoteApproval = approval.value),
                    onStatusClick = null,
                    actions = StatusActions(
                        onQuote = { _, value -> quoteMode.set(value) },
                    ),
                    onUnavailableAction = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription(appString(R.string.post_boost_quote_hint))
            .performTouchInput { longClick() }
        composeRule.onNodeWithText(appString(R.string.post_quote_with_approval)).performClick()
        composeRule.runOnIdle {
            assertEquals(QuoteMode.Native, quoteMode.get())
            approval.value = "denied"
            quoteMode.set(null)
        }
        composeRule.onNodeWithContentDescription(appString(R.string.post_boost_quote_hint))
            .performTouchInput { longClick() }
        composeRule.onNodeWithText(appString(R.string.action_quote)).assertIsNotEnabled()
        composeRule.onNodeWithText(appString(R.string.post_quote_with_link)).performClick()
        composeRule.runOnIdle { assertEquals(QuoteMode.Link, quoteMode.get()) }
    }

    @Test
    fun followersOnlyBoostIsUnavailableInTimelineAndPostDetail() {
        val boosts = AtomicInteger()
        val isDetail = mutableStateOf(false)
        showContent {
            MaterialTheme {
                StatusCard(
                    status = status().copy(visibility = "private"),
                    onStatusClick = null,
                    actions = StatusActions(
                        onBoost = { _ -> boosts.incrementAndGet() },
                    ),
                    onUnavailableAction = {},
                    fullWidthContent = isDetail.value,
                )
            }
        }
        composeRule.onNodeWithContentDescription(appString(R.string.post_boost_visibility_blocked)).assertIsNotEnabled()
        composeRule.runOnIdle { isDetail.value = true }
        composeRule.onNodeWithContentDescription(appString(R.string.post_boost_visibility_blocked)).assertIsNotEnabled()
        composeRule.runOnIdle { assertEquals(0, boosts.get()) }
    }

    @Test
    fun tappingMentionUsesItsAccountId() {
        val openedAccount = AtomicReference<String?>(null)
        val openedUrl = AtomicReference<String?>(null)
        showContent {
            MaterialTheme {
                StatusCard(
                    status = status().copy(
                        contentHtml = "<p>Hello <a href=\"https://social.example/@alice\">@alice</a></p>",
                        mentions = listOf(StatusMention("account-42", "alice@social.example", "https://social.example/@alice")),
                    ),
                    onStatusClick = null,
                    onAuthorClick = openedAccount::set,
                    onOpenLink = openedUrl::set,
                    onUnavailableAction = {},
                )
            }
        }

        composeRule.onNodeWithText("@alice", substring = true).performTouchInput { click() }
        composeRule.runOnIdle {
            assertEquals("account-42", openedAccount.get())
            assertEquals(null, openedUrl.get())
        }
    }

    @Test
    fun selfReplyShowsReplyTargetAndOpensItsAccount() {
        val openedAccount = AtomicReference<String?>(null)
        showContent {
            MaterialTheme {
                StatusCard(
                    status = status().copy(
                        inReplyToId = "parent-status",
                        inReplyToAccountId = "author",
                    ),
                    onStatusClick = null,
                    onAuthorClick = openedAccount::set,
                    onUnavailableAction = {},
                )
            }
        }

        composeRule.onNodeWithText(appString(R.string.post_replying_to, "bob@social.example")).performClick()
        composeRule.runOnIdle { assertEquals("author", openedAccount.get()) }
    }

    private fun status() = TimelineStatus(
        timelineId = "status-1",
        statusId = "status-1",
        createdAt = "2026-09-09T00:00:00Z",
        author = StatusAuthor("author", "Bob", "bob@social.example", ""),
        boostedBy = null,
        contentHtml = "<p>Hello</p>",
        spoilerText = "",
        sensitive = false,
        visibility = "public",
        url = "https://social.example/@bob/1",
        repliesCount = 0,
        boostsCount = 0,
        favouritesCount = 0,
        mediaAttachments = emptyList(),
        quoteApproval = "automatic",
    )
}
