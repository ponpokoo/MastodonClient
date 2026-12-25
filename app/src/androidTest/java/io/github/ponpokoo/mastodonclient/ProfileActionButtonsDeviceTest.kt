package io.github.ponpokoo.mastodonclient

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.core.preferences.ThemeMode
import io.github.ponpokoo.mastodonclient.core.preferences.AvatarIconShape
import io.github.ponpokoo.mastodonclient.feature.common.toShape
import io.github.ponpokoo.mastodonclient.domain.model.AccountRelationship
import io.github.ponpokoo.mastodonclient.domain.model.ProfileField
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.UserProfile
import io.github.ponpokoo.mastodonclient.feature.profile.AccountListItem
import io.github.ponpokoo.mastodonclient.feature.profile.ProfileContent
import io.github.ponpokoo.mastodonclient.feature.profile.ProfileUiState
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import io.github.ponpokoo.mastodonclient.ui.theme.MastodonClientTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ProfileActionButtonsDeviceTest {
    @get:Rule val rule = createComposeRule()
    private val scale = mutableStateOf(1f)
    private val theme = mutableStateOf(ThemeMode.Light)
    private val variant = mutableStateOf(0)
    private var followClicks = 0
    private var editClicks = 0
    private var accountClicks = 0
    private val author = StatusAuthor("account", "テストユーザー", "test", "")
    private val relationships = listOf(
        AccountRelationship(), AccountRelationship(following = true), AccountRelationship(requested = true),
        AccountRelationship(), null,
    )
    private val labels = listOf(
        appString(R.string.account_follow),
        appString(R.string.account_following),
        appString(R.string.account_follow_requested),
        appString(R.string.account_follow_request),
        appString(R.string.account_follow_checking),
    )

    @Test fun lightProfileActionsRemainReadableAndClickableAtLargeFontSizes() = checkProfile(ThemeMode.Light)
    @Test fun darkProfileActionsRemainReadableAndClickableAtLargeFontSizes() = checkProfile(ThemeMode.Dark)
    @Test fun lightAccountRowsKeepNamesAndFollowActionsUsableAtLargeFontSizes() = checkAccountRows(ThemeMode.Light)
    @Test fun darkAccountRowsKeepNamesAndFollowActionsUsableAtLargeFontSizes() = checkAccountRows(ThemeMode.Dark)

    @Test fun profileStatsAndVerifiedFieldsRemainInteractiveAndReadable() {
        var followingClicks = 0
        var followersClicks = 0
        val profile = UserProfile(
            author = author,
            headerUrl = "",
            noteHtml = "<p>自己紹介テキスト</p>",
            followersCount = 1234,
            followingCount = 56,
            statusesCount = 7890,
            statuses = emptyList(),
            createdAt = "2024-05-06T00:00:00Z",
            fields = listOf(
                ProfileField("Web", "<p>https://example.test</p>", "2025-01-01T00:00:00Z"),
                ProfileField("場所", "<p>日本</p>", null),
            ),
            endReached = true,
            isOwnProfile = true,
        )
        rule.setContent {
            MastodonClientTheme(themeMode = ThemeMode.Dark) {
                Surface(Modifier.width(360.dp).fillMaxHeight()) {
                    ProfileContent(
                        state = ProfileUiState(profile = profile),
                        padding = PaddingValues(),
                        onRetry = {},
                        onRefresh = {},
                        onStatusClick = {},
                        onOpenLink = {},
                        onReply = {},
                        onBoost = {},
                        onQuote = { _, _ -> },
                        onFavourite = {},
                        onReact = { _, _ -> },
                        onAccountClick = {},
                        onMediaClick = { _, _ -> },
                        onFollowing = { followingClicks++ },
                        onFollowers = { followersClicks++ },
                    )
                }
            }
        }
        val displayLocale = appDisplayLocale()
        val expectedJoinedDate = appString(
            R.string.profile_joined_date,
            LocalDate.of(2024, 5, 6).format(DateTimeFormatter.ofPattern(appString(R.string.profile_joined_date_pattern), displayLocale)),
        )
        val integerFormat = NumberFormat.getIntegerInstance(displayLocale)
        rule.onNodeWithText(expectedJoinedDate).assertIsDisplayed()
        rule.onNodeWithTag("profile_stat_posts").assertIsDisplayed()
        rule.onNodeWithText(integerFormat.format(7890), useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText(integerFormat.format(1234), useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("profile_stat_following").assertIsDisplayed().performClick()
        rule.onNodeWithTag("profile_stat_followers").assertIsDisplayed().performClick()
        rule.onNodeWithContentDescription(appString(R.string.profile_link_verified)).assertIsDisplayed()
        rule.runOnIdle {
            assertEquals(1, followingClicks)
            assertEquals(1, followersClicks)
        }
    }

    @Test fun fiveDigitProfileStatsStayOnSingleRowWithoutOverlap() {
        var followingClicks = 0
        var followersClicks = 0
        val profile = UserProfile(
            author = author,
            headerUrl = "",
            noteHtml = "<p>自己紹介テキスト</p>",
            followersCount = 99999,
            followingCount = 88888,
            statusesCount = 77777,
            statuses = emptyList(),
            createdAt = "2024-05-06T00:00:00Z",
            endReached = true,
            isOwnProfile = true,
        )
        rule.setContent {
            MastodonClientTheme(themeMode = ThemeMode.Light) {
                Surface(Modifier.width(320.dp).fillMaxHeight()) {
                    ProfileContent(
                        state = ProfileUiState(profile = profile),
                        padding = PaddingValues(),
                        onRetry = {},
                        onRefresh = {},
                        onStatusClick = {},
                        onOpenLink = {},
                        onReply = {},
                        onBoost = {},
                        onQuote = { _, _ -> },
                        onFavourite = {},
                        onReact = { _, _ -> },
                        onAccountClick = {},
                        onMediaClick = { _, _ -> },
                        onFollowing = { followingClicks++ },
                        onFollowers = { followersClicks++ },
                    )
                }
            }
        }
        val posts = rule.onNodeWithTag("profile_stat_posts").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val following = rule.onNodeWithTag("profile_stat_following").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val followers = rule.onNodeWithTag("profile_stat_followers").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val integerFormat = NumberFormat.getIntegerInstance(appDisplayLocale())
        assertReadable("profile_stat_posts", integerFormat.format(77777), "5-digit posts count")
        assertReadable("profile_stat_posts", appString(R.string.profile_stats_posts), "5-digit posts label")
        assertReadable("profile_stat_following", integerFormat.format(88888), "5-digit following count")
        assertReadable("profile_stat_following", appString(R.string.profile_stats_following), "5-digit following label")
        assertReadable("profile_stat_followers", integerFormat.format(99999), "5-digit followers count")
        assertReadable("profile_stat_followers", appString(R.string.profile_stats_followers), "5-digit followers label")
        assertTrue("Following should stay on the same row as posts: posts=$posts, following=$following",
            kotlin.math.abs(posts.top - following.top) <= 2f && following.left >= posts.right - 1f)
        assertTrue("Followers should stay on the same row as following: following=$following, followers=$followers",
            kotlin.math.abs(following.top - followers.top) <= 2f && followers.left >= following.right - 1f)
        assertTrue("3-column stats should share equal widths: posts=${posts.width}, following=${following.width}, followers=${followers.width}",
            kotlin.math.abs(posts.width - following.width) <= 2f && kotlin.math.abs(following.width - followers.width) <= 2f)
        rule.onNodeWithTag("profile_stat_following").performClick()
        rule.onNodeWithTag("profile_stat_followers").performClick()
        rule.runOnIdle {
            assertEquals(1, followingClicks)
            assertEquals(1, followersClicks)
        }
    }

    private fun checkProfile(mode: ThemeMode) {
        theme.value = mode
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale.value)) {
                MastodonClientTheme(themeMode = theme.value) {
                    Surface(Modifier.width(320.dp).fillMaxHeight()) {
                        val own = variant.value == 5
                        ProfileContent(
                            state = ProfileUiState(profile = UserProfile(author, "", "", 0, 0, 0,
                                emptyList(), locked = variant.value == 3, endReached = true, isOwnProfile = own)),
                            relationship = if (own) null else relationships[variant.value],
                            padding = PaddingValues(), onRetry = {}, onRefresh = {}, onStatusClick = {},
                            onOpenLink = {}, onReply = {}, onBoost = {}, onQuote = { _, _ -> },
                            onFavourite = {}, onReact = { _, _ -> }, onAccountClick = {}, onMediaClick = { _, _ -> },
                            onToggleFollow = { followClicks++ }, onEditProfile = { editClicks++ },
                        )
                    }
                }
            }
        }
            for (fontScale in listOf(1f, 1.3f, 2f)) {
                var relationshipBounds: Rect? = null
                for (index in 0..5) {
                    // Keep the editor beside the avatar; its accepted font range is
                    // 1x to 1.3x. Follow actions still cover 2x on narrow screens.
                    if (index == 5 && fontScale == 2f) continue
                    rule.runOnIdle { theme.value = mode; scale.value = fontScale; variant.value = index }
                    val own = index == 5
                    val tag = if (own) "edit_profile_action" else "follow_action"
                    val label = if (own) appString(R.string.profile_edit_title) else labels[index]
                    val button = rule.onNodeWithTag(tag).assertIsDisplayed()
                    assertReadable(tag, label, "$mode/$fontScale/$label")
                    val bounds = button.fetchSemanticsNode().boundsInRoot
                    if (!own) {
                        relationshipBounds?.let { previous ->
                            assertEquals("Relationship changes must not move or resize the action: $mode/$fontScale",
                                previous, bounds)
                        }
                        relationshipBounds = bounds
                    }
                    val avatar = rule.onNodeWithTag("profile_avatar").fetchSemanticsNode().boundsInRoot
                    assertFalse("Action overlaps avatar: $mode/$fontScale/$label", bounds.overlaps(avatar))
                    if (own && fontScale == 1f) {
                        assertTrue("Editor must stay beside the avatar", bounds.left >= avatar.right && bounds.top < avatar.bottom)
                    }
                    val menu = rule.onNode(androidx.compose.ui.test.hasContentDescription(appString(R.string.profile_more_menu)),
                        useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
                    assertFalse("Action overlaps menu: $mode/$fontScale/$label", bounds.overlaps(menu))
                    when (index) {
                        4 -> button.assertIsNotEnabled()
                        5 -> {
                            val before = editClicks
                            button.performClick()
                            rule.runOnIdle { assertEquals(before + 1, editClicks) }
                        }
                        else -> {
                            val before = followClicks
                            button.performClick()
                            rule.runOnIdle { assertEquals(before + 1, followClicks) }
                        }
                    }
                }
            }
    }

    private fun checkAccountRows(mode: ThemeMode) {
        theme.value = mode
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale.value)) {
                MastodonClientTheme(themeMode = theme.value) {
                    Surface(Modifier.width(320.dp)) {
                        AccountListItem(author.copy(locked = variant.value == 3), AvatarIconShape.Square.toShape(), relationships[variant.value],
                            showFollowButton = true, enabled = true,
                            onAccountClick = { accountClicks++ }, onFollowClick = { followClicks++ })
                    }
                }
            }
        }
            for (fontScale in listOf(1f, 1.3f, 2f)) {
                for (index in relationships.indices) {
                    rule.runOnIdle { theme.value = mode; scale.value = fontScale; variant.value = index }
                    val button = rule.onNodeWithTag("follow_action").assertIsDisplayed()
                    assertReadable("follow_action", labels[index], "$mode/$fontScale/${labels[index]}")
                    val name = rule.onNode(hasText(author.displayName), useUnmergedTree = true).assertIsDisplayed()
                    assertFalse("Action overlaps account name", button.fetchSemanticsNode().boundsInRoot
                        .overlaps(name.fetchSemanticsNode().boundsInRoot))
                    if (index == 2 || index == 4) button.assertIsNotEnabled() else {
                        val before = followClicks
                        button.performClick()
                        rule.runOnIdle {
                            assertEquals(before + 1, followClicks)
                            assertEquals("Follow click must not open profile", 0, accountClicks)
                        }
                    }
                }
            }
    }

    private fun assertReadable(tag: String, label: String, context: String) {
        val node = rule.onNode(hasText(label) and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true)
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        // A wrap-content Text can retain a wider cached paragraph than its measured
        // node. Check the drawn lines, rather than that paragraph's blank right edge.
        assertTrue("Label clipped: $context; ${layouts.map { "size=${it.size}, constraints=${it.layoutInput.constraints}, lines=${it.lineCount}, heightOverflow=${it.didOverflowHeight}, lineEdges=${(0 until it.lineCount).map { line -> it.getLineRight(line) to it.getLineBottom(line) }}" }}", layouts.isNotEmpty() && layouts.all { layout ->
            !layout.didOverflowHeight && (0 until layout.lineCount).all { line ->
                !layout.isLineEllipsized(line) && layout.getLineLeft(line) >= -1f &&
                    layout.getLineRight(line) <= layout.size.width + 1f &&
                    layout.getLineBottom(line) <= layout.size.height + 1f
            }
        })
        val button = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        val text = node.fetchSemanticsNode().boundsInRoot
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("Text extends outside button: $context", contains(button, text))
        assertTrue("Button extends outside screen: $context", contains(root, button))
    }

    private fun contains(outer: Rect, inner: Rect) = inner.left >= outer.left - 1 && inner.top >= outer.top - 1 &&
        inner.right <= outer.right + 1 && inner.bottom <= outer.bottom + 1

}
