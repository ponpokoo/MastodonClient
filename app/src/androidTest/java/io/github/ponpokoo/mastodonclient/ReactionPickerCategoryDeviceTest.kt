package io.github.ponpokoo.mastodonclient

import android.content.res.Configuration
import android.os.SystemClock
import android.view.View
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Velocity
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.RootMatchers.isDialog as isAndroidDialog
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.Uri
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import io.github.ponpokoo.mastodonclient.domain.model.CustomEmoji
import io.github.ponpokoo.mastodonclient.feature.emoji.EmojiPickerSheet
import io.github.ponpokoo.mastodonclient.feature.emoji.EmojiPickerDataState
import io.github.ponpokoo.mastodonclient.feature.emoji.PICKER_GRID_HORIZONTAL_PADDING
import io.github.ponpokoo.mastodonclient.feature.emoji.emojiPickerGrid
import io.github.ponpokoo.mastodonclient.ui.theme.MastodonClientTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlinx.coroutines.CompletableDeferred
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

class ReactionPickerCategoryDeviceTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun emojiRowsFitTheSheetWhenConfigurationReportsAWiderScreen() {
        var selection: String? = null
        composeRule.setContent {
            val configuration = Configuration(LocalConfiguration.current).apply { screenWidthDp = 1200 }
            CompositionLocalProvider(LocalConfiguration provides configuration) {
                MastodonClientTheme {
                    EmojiPickerSheet(canUndo = false, onDismiss = {}, onSelected = { selection = it },
                        data = EmojiPickerDataState(customEmojis = emptyList()))
                }
            }
        }
        chooseCategory(appString(R.string.emoji_category_faces))
        val list = composeRule.onNodeWithTag("reaction_emoji_list").fetchSemanticsNode().boundsInWindow
        val lastEmojiInRow = composeRule.onNodeWithText("😅")
        lastEmojiInRow.assertIsDisplayed()
        val bounds = lastEmojiInRow.fetchSemanticsNode().boundsInWindow
        assertTrue("The last emoji must fit inside the sheet: $bounds vs $list",
            bounds.width > 0f && bounds.left >= list.left && bounds.right <= list.right + 1f)
        lastEmojiInRow.performClick()
        composeRule.runOnIdle { assertEquals("😅", selection) }
    }

    @Test fun scrollingAndPullingAtTheListStartNeverMovesOrDismissesTheSheet() {
        var dismissed = false
        composeRule.setContent {
            MastodonClientTheme {
                EmojiPickerSheet(canUndo = false, onDismiss = { dismissed = true }, onSelected = {},
                    data = EmojiPickerDataState(customEmojis = (0 until 160).map { emoji("custom_$it", "多数") }))
            }
        }
        chooseCategory(appString(R.string.emoji_category_custom, "多数"))
        val sheet = composeRule.onNodeWithTag("reaction_picker_sheet").fetchSemanticsNode().boundsInWindow
        val list = composeRule.onNodeWithTag("reaction_emoji_list")
        fun assertSheetFixed() {
            val current = composeRule.onNodeWithTag("reaction_picker_sheet").fetchSemanticsNode().boundsInWindow
            assertEquals(sheet.top, current.top, 1f)
            assertEquals(sheet.height, current.height, 1f)
            composeRule.runOnIdle { assertEquals(false, dismissed) }
        }
        list.performTouchInput { swipeDown() }
        assertSheetFixed()
        list.performTouchInput { swipeUp() }
        assertTrue("Emoji list should scroll", list.fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange].value() > 0f)
        assertSheetFixed()
        list.performScrollToNode(androidx.compose.ui.test.hasContentDescription(":custom_0:"))
        list.performTouchInput { swipeDown() }
        assertSheetFixed()
    }

    @Test fun onlyDownwardHeaderDragDismissesAndShortDragReturnsToItsPosition() {
        val visible = mutableStateOf(true)
        composeRule.setContent {
            MastodonClientTheme {
                if (visible.value) EmojiPickerSheet(canUndo = false, onDismiss = { visible.value = false },
                    onSelected = {}, data = EmojiPickerDataState(customEmojis = emptyList()))
            }
        }
        val sheet = composeRule.onNodeWithTag("reaction_picker_sheet")
        val header = composeRule.onNodeWithTag("reaction_picker_header")
        val originalTop = sheet.fetchSemanticsNode().boundsInWindow.top
        header.performTouchInput { click(center) }
        header.performTouchInput {
            swipe(start = center, end = Offset(centerX, centerY - height * 2), durationMillis = 350)
        }
        assertEquals(originalTop, sheet.fetchSemanticsNode().boundsInWindow.top, 1f)
        header.performTouchInput {
            down(center)
            moveTo(Offset(centerX, centerY + height), delayMillis = 150)
        }
        assertTrue("Sheet should follow a drag that started on its header",
            sheet.fetchSemanticsNode().boundsInWindow.top > originalTop)
        header.performTouchInput { up() }
        assertEquals(originalTop, sheet.fetchSemanticsNode().boundsInWindow.top, 1f)
        composeRule.runOnIdle { assertEquals(true, visible.value) }
        header.performTouchInput {
            swipeDown(startY = centerY, endY = centerY + height * 4, durationMillis = 350)
        }
        sheet.assertDoesNotExist()
    }

    @Test fun sheetClosesWithAccessibilityActionOutsideTapAndBack() {
        val visible = mutableStateOf(true)
        composeRule.setContent {
            MastodonClientTheme {
                if (visible.value) EmojiPickerSheet(canUndo = false, onDismiss = { visible.value = false },
                    onSelected = {}, data = EmojiPickerDataState(customEmojis = emptyList()))
            }
        }
        composeRule.onNodeWithTag("reaction_picker_header").performSemanticsAction(SemanticsActions.Dismiss) { it() }
        composeRule.onNodeWithTag("reaction_picker_sheet").assertDoesNotExist()
        composeRule.runOnIdle { visible.value = true }
        val sheetTop = composeRule.onNodeWithTag("reaction_picker_sheet").fetchSemanticsNode().boundsInWindow.top
        val dialogTop = composeRule.onNode(isDialog()).fetchSemanticsNode().boundsInWindow.top
        composeRule.onNode(isDialog()).performTouchInput { click(Offset(centerX, (sheetTop - dialogTop) / 2f)) }
        composeRule.onNodeWithTag("reaction_picker_sheet").assertDoesNotExist()
        composeRule.runOnIdle { visible.value = true }
        composeRule.onNodeWithTag("reaction_picker_header").assertIsDisplayed()
        androidx.test.espresso.Espresso.pressBackUnconditionally()
        composeRule.onNodeWithTag("reaction_picker_sheet").assertDoesNotExist()
    }

    @Test fun clearingSearchRestoresOnlyTheSelectedCategoryAndAllowsMoreInput() {
        var dismissed = false
        var selection: String? = null
        composeRule.setContent {
            MastodonClientTheme {
                EmojiPickerSheet(canUndo = false, onDismiss = { dismissed = true }, onSelected = { selection = it },
                    data = EmojiPickerDataState(customEmojis = listOf(emoji("first", "選択中"), emoji("second", "選択中"), emoji("other", "別カテゴリ"))))
            }
        }
        chooseCategory(appString(R.string.emoji_category_custom, "選択中"))
        composeRule.onNodeWithTag("reaction_search_clear").assertDoesNotExist()
        composeRule.onNodeWithTag("reaction_search").performTextInput("missing")
        composeRule.onNodeWithText(appString(R.string.emoji_search_empty)).assertIsDisplayed()
        waitForPickerKeyboardAndLayout()
        val sheet = composeRule.onNodeWithTag("reaction_picker_sheet").fetchSemanticsNode().boundsInWindow
        composeRule.onNodeWithTag("reaction_search_clear").performClick()
        composeRule.onNodeWithTag("reaction_search_clear").assertDoesNotExist()
        composeRule.onNodeWithTag("reaction_search").assertIsFocused()
        composeRule.onNodeWithContentDescription(appString(R.string.emoji_category_description, appString(R.string.emoji_category_custom, "選択中"))).assertIsSelected()
        composeRule.onNodeWithContentDescription(":first:").assertIsDisplayed()
        composeRule.onNodeWithContentDescription(":second:").assertIsDisplayed()
        composeRule.onNodeWithContentDescription(":other:").assertDoesNotExist()
        val clearedSheet = composeRule.onNodeWithTag("reaction_picker_sheet").fetchSemanticsNode().boundsInWindow
        assertEquals(sheet.height, clearedSheet.height, 1f)
        assertEquals(sheet.top, clearedSheet.top, 1f)
        composeRule.onNodeWithTag("reaction_search").performTextInput("second")
        composeRule.onNodeWithContentDescription(":first:").assertDoesNotExist()
        composeRule.onNodeWithContentDescription(":second:").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(false, dismissed); assertEquals(null, selection) }
    }

    @Test fun switchingBetweenDenseAndEmptyCategoriesKeepsSheetAndSearchInPlace() {
        composeRule.setContent {
            MastodonClientTheme {
                EmojiPickerSheet(canUndo = false, onDismiss = {}, onSelected = {},
                    data = EmojiPickerDataState(customEmojis = (0 until 80).map { emoji("custom_$it", "Dense") }))
            }
        }
        val sheet = composeRule.onNodeWithTag("reaction_picker_sheet").fetchSemanticsNode().boundsInWindow
        val search = composeRule.onNodeWithTag("reaction_search").fetchSemanticsNode().boundsInWindow
        for (category in listOf(
            appString(R.string.emoji_category_history),
            appString(R.string.emoji_category_favourites),
            appString(R.string.emoji_category_standard),
            appString(R.string.emoji_category_faces),
            appString(R.string.emoji_category_custom, "Dense"),
            appString(R.string.emoji_category_all),
        )) {
            chooseCategory(category)
            val updatedSheet = composeRule.onNodeWithTag("reaction_picker_sheet").fetchSemanticsNode().boundsInWindow
            val updatedSearch = composeRule.onNodeWithTag("reaction_search").fetchSemanticsNode().boundsInWindow
            assertEquals("Sheet height changed for $category", sheet.height, updatedSheet.height, 1f)
            assertEquals("Sheet position changed for $category", sheet.top, updatedSheet.top, 1f)
            assertEquals("Search position changed for $category", search.top, updatedSearch.top, 1f)
        }
    }

    @Test fun standardCategoryFiltersWithoutSelectingAnEmoji() {
        var selection: String? = null
        composeRule.setContent {
            MastodonClientTheme {
                EmojiPickerSheet(canUndo = false, onDismiss = {}, onSelected = { selection = it },
                    data = EmojiPickerDataState(customEmojis = emptyList()))
            }
        }
        savePreview("all")
        composeRule.onNodeWithContentDescription(appString(R.string.emoji_category_description, appString(R.string.emoji_category_faces))).performClick().assertIsSelected()
        composeRule.onNodeWithText("😊").assertIsDisplayed()
        composeRule.onNodeWithText("👍").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(null, selection) }
        savePreview("feelings")
        composeRule.onNodeWithText("😊").performClick()
        composeRule.runOnIdle { assertEquals("😊", selection) }
    }

    @Test fun searchAndCustomCategoryIntersectAndAllRestoresOtherMatches() {
        var selection: String? = null
        composeRule.setContent {
            MastodonClientTheme {
                EmojiPickerSheet(canUndo = false, onDismiss = {}, onSelected = { selection = it },
                    data = EmojiPickerDataState(customEmojis = listOf(emoji("shared_first", "気持ち"), emoji("shared_second", "別カテゴリ"))))
            }
        }
        chooseCategory(appString(R.string.emoji_category_custom, "気持ち"))
        composeRule.onNodeWithTag("reaction_search").performTextInput("shared")
        composeRule.onNodeWithContentDescription(":shared_first:").assertIsDisplayed()
        composeRule.onNodeWithContentDescription(":shared_second:").assertDoesNotExist()
        composeRule.onNodeWithText("😊").assertDoesNotExist()
        composeRule.onNodeWithTag("reaction_search").performTextReplacement("missing")
        composeRule.onNodeWithText(appString(R.string.emoji_search_empty)).assertIsDisplayed()
        composeRule.onNodeWithTag("reaction_search").performTextReplacement("shared")
        chooseCategory(appString(R.string.emoji_category_all))
        composeRule.onNodeWithContentDescription(":shared_second:").performClick()
        composeRule.runOnIdle { assertEquals("shared_second", selection) }
    }

    @Test fun historySearchPreservesEntriesNoLongerInTheServerEmojiList() {
        var selection: String? = null
        composeRule.setContent {
            MastodonClientTheme {
                EmojiPickerSheet(canUndo = false, onDismiss = {}, onSelected = { selection = it },
                    data = EmojiPickerDataState(history = listOf("👍", "old_custom")))
            }
        }
        composeRule.onNodeWithContentDescription(appString(R.string.emoji_category_description, appString(R.string.emoji_category_history))).performClick()
        composeRule.onNodeWithText("👍").assertIsDisplayed()
        composeRule.onNodeWithText("😊").assertDoesNotExist()
        composeRule.onNodeWithTag("reaction_search").performTextInput("old")
        composeRule.onNodeWithText("👍").assertDoesNotExist()
        composeRule.onNodeWithText("old_custom").performClick()
        composeRule.runOnIdle { assertEquals("old_custom", selection) }
    }

    @Test fun missingCategoryMetadataSharesOtherAndRemovedCategoryFallsBackToAll() {
        val emojis = mutableStateOf(listOf(emoji("uncategorized", null), emoji("blank_category", " ")))
        composeRule.setContent {
            MastodonClientTheme {
                EmojiPickerSheet(canUndo = false, onDismiss = {}, onSelected = {}, data = EmojiPickerDataState(customEmojis = emojis.value))
            }
        }
        chooseCategory(appString(R.string.emoji_category_custom, appString(R.string.emoji_category_misc)))
        composeRule.onNodeWithContentDescription(":uncategorized:").assertIsDisplayed()
        composeRule.onNodeWithContentDescription(":blank_category:").assertIsDisplayed()
        composeRule.runOnIdle { emojis.value = emptyList() }
        composeRule.onNodeWithTag("reaction_selected_category").assertIsDisplayed()
        composeRule.onNodeWithContentDescription(appString(R.string.emoji_category_description, appString(R.string.emoji_category_all))).assertIsSelected()
        composeRule.onNodeWithText("👍").assertIsDisplayed()
    }

    @Test fun categoryListReachesCategoriesOutsideTheIconStripAndEmptyHistoryCanBeLeft() {
        val emojis = (0 until 20).map { emoji("custom_$it", "group_$it") }
        composeRule.setContent {
            MastodonClientTheme {
                EmojiPickerSheet(canUndo = false, onDismiss = {}, onSelected = {}, data = EmojiPickerDataState(customEmojis = emojis))
            }
        }
        composeRule.onNodeWithContentDescription(appString(R.string.emoji_category_description, appString(R.string.emoji_category_history))).performClick()
        composeRule.onNodeWithText(appString(R.string.emoji_history_empty)).assertIsDisplayed()
        val group19Label = appString(R.string.emoji_category_custom, "group_19")
        chooseCategory(group19Label)
        composeRule.onNodeWithContentDescription(":custom_19:").assertIsDisplayed()
        composeRule.onNodeWithContentDescription(":custom_0:").assertDoesNotExist()
        composeRule.onNodeWithContentDescription(appString(R.string.emoji_category_description, group19Label)).assertIsSelected()
    }

    @Test fun horizontalSwipeSwitchesBetweenCategoriesAndSyncsStrip() {
        composeRule.setContent {
            MastodonClientTheme {
                EmojiPickerSheet(
                    canUndo = false,
                    onDismiss = {},
                    onSelected = {},
                    data = EmojiPickerDataState(
                        customEmojis = listOf(emoji("custom_a", "カスタムA")),
                        history = listOf("👍"),
                    ),
                )
            }
        }
        val allDescription = appString(R.string.emoji_category_description, appString(R.string.emoji_category_all))
        val historyDescription = appString(R.string.emoji_category_description, appString(R.string.emoji_category_history))
        val favoritesDescription = appString(R.string.emoji_category_description, appString(R.string.emoji_category_favourites))
        val inActiveList = hasAnyAncestor(hasTestTag("reaction_emoji_list"))
        composeRule.onNodeWithContentDescription(allDescription).assertIsSelected()

        composeRule.onNodeWithTag("reaction_emoji_list").performTouchInput { swipeLeft() }
        composeRule.onNodeWithContentDescription(historyDescription).assertIsSelected()
        composeRule.onNode(hasText("👍") and inActiveList).assertIsDisplayed()
        composeRule.onNode(hasText("😊") and inActiveList).assertDoesNotExist()

        composeRule.onNodeWithTag("reaction_emoji_list").performTouchInput { swipeLeft() }
        composeRule.onNodeWithContentDescription(favoritesDescription).assertIsSelected()
        composeRule.onNode(hasText(appString(R.string.emoji_favourites_empty)) and inActiveList).assertIsDisplayed()

        composeRule.onNodeWithTag("reaction_emoji_list").performTouchInput { swipeRight() }
        composeRule.onNodeWithContentDescription(historyDescription).assertIsSelected()
        composeRule.onNode(hasText("👍") and inActiveList).assertIsDisplayed()
    }

    @Test fun categoryStripScrollsWithoutAnOverscrollEffectAtItsEdge() {
        var horizontalOverscroll = false
        var verticalOverscroll = false
        val factory = object : OverscrollFactory {
            override fun equals(other: Any?): Boolean = this === other

            override fun hashCode(): Int = System.identityHashCode(this)

            override fun createOverscrollEffect(): OverscrollEffect = object : OverscrollEffect {
                override val isInProgress = false

                override fun applyToScroll(delta: Offset, source: NestedScrollSource, performScroll: (Offset) -> Offset): Offset {
                    val consumed = performScroll(delta)
                    val remaining = delta - consumed
                    if (abs(remaining.x) > 1f) horizontalOverscroll = true
                    if (abs(remaining.y) > 1f) verticalOverscroll = true
                    return consumed
                }

                override suspend fun applyToFling(velocity: Velocity, performFling: suspend (Velocity) -> Velocity) {
                    performFling(velocity)
                }
            }
        }
        val emojis = (0 until 20).map { emoji("custom_$it", "group_$it") }
        composeRule.setContent {
            MastodonClientTheme {
                CompositionLocalProvider(LocalOverscrollFactory provides factory) {
                    EmojiPickerSheet(canUndo = false, onDismiss = {}, onSelected = {}, data = EmojiPickerDataState(customEmojis = emojis))
                }
            }
        }
        val allDescription = appString(R.string.emoji_category_description, appString(R.string.emoji_category_all))
        val strip = composeRule.onNode(hasScrollAction() and hasAnyDescendant(hasContentDescription(allDescription)))
        strip.performTouchInput { swipeRight() }
        composeRule.onNodeWithContentDescription(allDescription).assertIsDisplayed()
        strip.performTouchInput { swipeLeft() }
        composeRule.onNodeWithContentDescription(allDescription).assertIsNotDisplayed()

        composeRule.onNodeWithTag("reaction_emoji_list").performTouchInput { swipeRight() }
        composeRule.onNodeWithTag("reaction_emoji_list").performTouchInput { swipeDown() }
        composeRule.runOnIdle {
            assertTrue("The emoji list should still receive vertical overscroll", verticalOverscroll)
            assertEquals(false, horizontalOverscroll)
        }
    }

    @Test fun wideCategoryRepresentativeKeepsItsHeightAndOriginalAspectRatio() {
        val wide = imageEmoji("wide_representative_6_to_1", "横長", 240, 40)
        val square = imageEmoji("square_representative", "正方形", 40, 40)
        composeRule.setContent {
            MastodonClientTheme {
                EmojiPickerSheet(canUndo = false, onDismiss = {}, onSelected = {},
                    data = EmojiPickerDataState(customEmojis = listOf(wide, square)))
            }
        }
        val wideLabel = appString(R.string.emoji_category_custom, "横長")
        chooseCategory(wideLabel)
        val wideImage = composeRule.onNodeWithTag("reaction_category_image:custom:横長", useUnmergedTree = true)
        val squareImage = composeRule.onNodeWithTag("reaction_category_image:custom:正方形", useUnmergedTree = true)
        composeRule.waitUntil(5_000) {
            val bounds = wideImage.fetchSemanticsNode().boundsInRoot
            bounds.width > bounds.height * 5
        }
        val wideBounds = wideImage.fetchSemanticsNode().boundsInRoot
        val squareBounds = squareImage.fetchSemanticsNode().boundsInRoot
        assertEquals(6f, wideBounds.width / wideBounds.height, 0.1f)
        assertEquals(squareBounds.height, wideBounds.height, 1f)
        val categoryBounds = composeRule.onNodeWithContentDescription(appString(R.string.emoji_category_description, wideLabel))
            .fetchSemanticsNode().boundsInRoot
        assertTrue(categoryBounds.width >= wideBounds.width)
        composeRule.onNodeWithContentDescription(appString(R.string.emoji_category_list)).assertIsDisplayed()
        savePreview("wide-representative")
        // Scrolling back to standard categories and returning must retain the resolved width.
        chooseCategory(appString(R.string.emoji_category_standard))
        chooseCategory(wideLabel)
        assertEquals(wideBounds.width, wideImage.fetchSemanticsNode().boundsInRoot.width, 1f)
        composeRule.onNodeWithContentDescription(appString(R.string.emoji_category_description, wideLabel)).assertIsSelected()
    }

    @Test fun extraWideCategoryRepresentativeLeavesRoomForTheNextTab() {
        val wide = imageEmoji("extra_wide_representative", "横長", 720, 40)
        val next = emoji("next", "次")
        composeRule.setContent {
            MastodonClientTheme {
                EmojiPickerSheet(canUndo = false, onDismiss = {}, onSelected = {},
                    data = EmojiPickerDataState(customEmojis = listOf(wide, next)))
            }
        }
        val wideLabel = appString(R.string.emoji_category_custom, "横長")
        chooseCategory(wideLabel)
        val wideImage = composeRule.onNodeWithTag("reaction_category_image:custom:横長", useUnmergedTree = true)
        val nextTab = composeRule.onNodeWithContentDescription(
            appString(R.string.emoji_category_description, appString(R.string.emoji_category_custom, "次")),
        )
        composeRule.waitUntil(5_000) {
            runCatching {
                val bounds = wideImage.fetchSemanticsNode().boundsInRoot
                bounds.height > 0f && abs(bounds.width / bounds.height - 18f) < 1f
            }.getOrDefault(false)
        }
        val nextBounds = nextTab.fetchSemanticsNode().boundsInRoot
        assertEquals(nextBounds.height, nextBounds.width, 1f)
        composeRule.onNodeWithContentDescription(appString(R.string.emoji_category_list)).assertIsDisplayed()
        nextTab.performClick().assertIsSelected()
    }

    @Test fun wideCustomEmojiExpandsInPickerGridAndRetainsWidthAcrossCategorySwitches() {
        val wide = imageEmoji("wide_tile", "横長一覧", 240, 40)
        val square = imageEmoji("square_tile", "横長一覧", 40, 40)
        val extraWide = imageEmoji("extra_wide_tile", "横長一覧", 720, 40)
        composeRule.setContent {
            MastodonClientTheme {
                EmojiPickerSheet(
                    canUndo = false,
                    onDismiss = {},
                    onSelected = {},
                    data = EmojiPickerDataState(customEmojis = listOf(square, wide, extraWide)),
                )
            }
        }
        val categoryLabel = appString(R.string.emoji_category_custom, "横長一覧")
        chooseCategory(categoryLabel)
        val listBounds = composeRule.onNodeWithTag("reaction_emoji_list").fetchSemanticsNode().boundsInRoot
        val squareNode = composeRule.onNodeWithContentDescription(":square_tile:", useUnmergedTree = true)
        val wideNode = composeRule.onNodeWithContentDescription(":wide_tile:", useUnmergedTree = true)
        val extraWideNode = composeRule.onNodeWithContentDescription(":extra_wide_tile:", useUnmergedTree = true)
        composeRule.waitUntil(5_000) {
            runCatching {
                val sq = squareNode.fetchSemanticsNode().boundsInRoot
                val wd = wideNode.fetchSemanticsNode().boundsInRoot
                wd.height > 0f && wd.height < sq.height && abs(wd.width / wd.height - 6f) < 0.2f
            }.getOrDefault(false)
        }
        val squareBounds = squareNode.fetchSemanticsNode().boundsInRoot
        val wideBounds = wideNode.fetchSemanticsNode().boundsInRoot
        val extraWideBounds = extraWideNode.fetchSemanticsNode().boundsInRoot
        assertTrue("Wide emoji should render at timeline height, shorter than square cell: $wideBounds vs $squareBounds",
            wideBounds.height < squareBounds.height)
        assertEquals(6f, wideBounds.width / wideBounds.height, 0.2f)
        assertTrue("Wide emoji should fit inside list: $wideBounds vs $listBounds",
            wideBounds.right <= listBounds.right + 1f)
        assertTrue("Extra-wide emoji should clamp to row width: $extraWideBounds vs $listBounds",
            extraWideBounds.width >= wideBounds.width && extraWideBounds.right <= listBounds.right + 1f)
        savePreview("wide-grid-tiles")
        chooseCategory(appString(R.string.emoji_category_standard))
        chooseCategory(categoryLabel)
        assertEquals(wideBounds.width, wideNode.fetchSemanticsNode().boundsInRoot.width, 1f)
    }

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Test fun delayedWideFavoritesStaySelectableAndKeepTheVisibleRowWhenTheyRepack() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefix = "https://emoji.test/picker/${UUID.randomUUID()}/"
        val gate = CompletableDeferred<Unit>()
        val previousLoader = SingletonImageLoader.get(context)
        val loader = ImageLoader.Builder(context).components {
            add(Fetcher.Factory<Uri> { data, _, _ ->
                if (!data.toString().startsWith(prefix)) return@Factory null
                Fetcher {
                    gate.await()
                    val bitmap = android.graphics.Bitmap.createBitmap(2048, 32, android.graphics.Bitmap.Config.ARGB_8888)
                    ImageFetchResult(bitmap.asImage(), false, DataSource.MEMORY)
                }
            })
        }.build()
        SingletonImageLoader.setUnsafe(loader)
        try {
            val wide = (0..1).map { CustomEmoji("wide_$it", "$prefix$it", "$prefix$it", "バナー") }
            val favorites = wide.map { it.shortcode } + "👍" + (3 until 80).map { "saved_$it" }
            var selection: String? = null
            composeRule.setContent {
                MastodonClientTheme {
                    EmojiPickerSheet(canUndo = false, onDismiss = {}, onSelected = { selection = it },
                        data = EmojiPickerDataState(customEmojis = wide, favorites = favorites))
                }
            }
            chooseCategory(appString(R.string.emoji_category_favourites))
            composeRule.onNodeWithText("👍").performClick()
            composeRule.runOnIdle { assertEquals("👍", selection) }
            val list = composeRule.onNodeWithTag("reaction_emoji_list")
            val listWidth = list.fetchSemanticsNode().boundsInRoot.width.roundToInt()
            val columns = with(composeRule.density) {
                emojiPickerGrid(listWidth + 2 * PICKER_GRID_HORIZONTAL_PADDING.roundToPx()).columns
            }
            list.performScrollToIndex(2)
            val anchor = composeRule.onNodeWithText("saved_${2 * columns}")
            val newRowStart = composeRule.onNodeWithText("saved_${columns + 2}")
            val before = anchor.fetchSemanticsNode().boundsInRoot
            val listBefore = list.fetchSemanticsNode().boundsInRoot
            gate.complete(Unit)
            composeRule.waitUntil(5_000) {
                runCatching {
                    val after = anchor.fetchSemanticsNode().boundsInRoot
                    val newStart = newRowStart.fetchSemanticsNode().boundsInRoot
                    after.left > before.left + 1f && abs(newStart.top - after.top) <= 1f
                }.getOrDefault(false)
            }
            val after = anchor.fetchSemanticsNode().boundsInRoot
            val listAfter = list.fetchSemanticsNode().boundsInRoot
            assertEquals("Anchor $before → $after, viewport $listBefore → $listAfter",
                before.top - listBefore.top, after.top - listAfter.top, 1f)
        } finally {
            gate.complete(Unit)
            SingletonImageLoader.setUnsafe(previousLoader)
            loader.shutdown()
        }
    }

    private fun imageEmoji(shortcode: String, category: String, width: Int, height: Int): CustomEmoji {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "$shortcode.png")
        val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.WHITE)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            textSize = 28f
        }
        android.graphics.Canvas(bitmap).drawText("WIDE REACTION", 6f, 30f, paint)
        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        val url = android.net.Uri.fromFile(file).toString()
        return CustomEmoji(shortcode, url, url, category)
    }

    private fun waitForPickerKeyboardAndLayout() {
        lateinit var pickerRoot: View
        onView(isRoot()).inRoot(isAndroidDialog()).check { view, error ->
            if (error != null) throw error
            pickerRoot = view
        }
        var previousBounds = composeRule.onNodeWithTag("reaction_picker_sheet").fetchSemanticsNode().boundsInWindow
        var stableSince = SystemClock.uptimeMillis()
        composeRule.waitUntil(5_000) {
            var keyboardVisible = false
            composeRule.runOnUiThread {
                keyboardVisible = ViewCompat.getRootWindowInsets(pickerRoot)
                    ?.isVisible(WindowInsetsCompat.Type.ime()) == true
            }
            val bounds = composeRule.onNodeWithTag("reaction_picker_sheet").fetchSemanticsNode().boundsInWindow
            val now = SystemClock.uptimeMillis()
            if (!keyboardVisible || bounds != previousBounds) stableSince = now
            previousBounds = bounds
            keyboardVisible && now - stableSince >= 250
        }
    }

    private fun chooseCategory(label: String) {
        composeRule.onNodeWithContentDescription(appString(R.string.emoji_category_list)).performClick()
        composeRule.onNodeWithTag("reaction_category_menu").performScrollToNode(hasText(label))
        composeRule.onNode(hasText(label) and hasAnyAncestor(hasTestTag("reaction_category_menu"))).performClick()
    }

    private fun savePreview(name: String) {
        val bitmap = composeRule.onNodeWithTag("reaction_picker_sheet").captureToImage().asAndroidBitmap()
        val directory = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "reaction-picker-previews")
            .apply { mkdirs() }
        File(directory, "$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun emoji(shortcode: String, category: String?) = CustomEmoji(shortcode, "", "", category)
}
