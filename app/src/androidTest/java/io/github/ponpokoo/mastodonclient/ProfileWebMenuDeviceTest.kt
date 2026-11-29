package io.github.ponpokoo.mastodonclient

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.UserProfile
import io.github.ponpokoo.mastodonclient.feature.profile.ProfileUiState
import io.github.ponpokoo.mastodonclient.feature.profile.ProfileContent
import io.github.ponpokoo.mastodonclient.core.preferences.ThemeMode
import io.github.ponpokoo.mastodonclient.ui.theme.MastodonClientTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ProfileWebMenuDeviceTest {
    @get:Rule val rule = createComposeRule()
    private val openedLinks = mutableListOf<String>()
    private var favouritesOpened = 0

    @Test fun ownProfileMenuOpensProfileSettingsAndServerAboutAndClosesAfterSelection() {
        showProfile(own = true, profileUrl = "https://fedibird.com/@alice")
        openMenu()
        rule.onNodeWithText(appString(R.string.profile_reacted_posts)).assertDoesNotExist()
        val settingsBounds = rule.onNodeWithText(appString(R.string.profile_server_preferences)).fetchSemanticsNode().boundsInRoot
        val aboutBounds = rule.onNodeWithText(appString(R.string.profile_about_server)).fetchSemanticsNode().boundsInRoot
        assertTrue(aboutBounds.top >= settingsBounds.bottom)
        select(appString(R.string.action_open_in_browser))
        openMenu()
        select(appString(R.string.profile_server_preferences))
        openMenu()
        select(appString(R.string.profile_about_server))
        rule.runOnIdle {
            assertEquals(listOf("https://fedibird.com/@alice", "https://fedibird.com/settings/profile",
                "https://fedibird.com/about"), openedLinks)
        }
    }

    @Test fun remoteProfileOpensItsCanonicalUrlAndItsOwnServerAbout() {
        showProfile(own = false, profileUrl = "https://remote.example/@alice", supportsReactionHistory = true)
        openMenu()
        rule.onNodeWithText(appString(R.string.profile_reacted_posts)).assertDoesNotExist()
        rule.onNodeWithText(appString(R.string.profile_server_preferences)).assertDoesNotExist()
        select(appString(R.string.action_open_in_browser))
        openMenu()
        select(appString(R.string.profile_about_server))
        rule.runOnIdle {
            assertEquals(listOf("https://remote.example/@alice", "https://remote.example/about"), openedLinks)
        }
    }

    @Test fun largeTextMenuCanScrollToActionsAndClosesAfterSelection() {
        showProfile(own = true, profileUrl = "https://remote.example/@alice",
            supportsReactionHistory = true, fontScale = 2f, themeMode = ThemeMode.Dark)
        openMenu()
        select(appString(R.string.post_favourite))
        rule.runOnIdle { assertEquals(1, favouritesOpened) }
        openMenu()
        select(appString(R.string.profile_about_server))
        rule.runOnIdle { assertEquals(listOf("https://remote.example/about"), openedLinks) }
    }

    private fun showProfile(
        own: Boolean,
        profileUrl: String,
        supportsReactionHistory: Boolean = false,
        fontScale: Float = 1f,
        themeMode: ThemeMode = ThemeMode.Light,
    ) {
        val profile = UserProfile(
            author = StatusAuthor("alice", "Alice", "alice", ""),
            headerUrl = "", noteHtml = "", followersCount = 0, followingCount = 0,
            statusesCount = 0, statuses = emptyList(), url = profileUrl, isOwnProfile = own,
            endReached = true,
        )
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                MastodonClientTheme(themeMode = themeMode) {
                    ProfileContent(
                        state = ProfileUiState(profile = profile, supportsReactionHistory = supportsReactionHistory),
                        instanceUrl = "https://fedibird.com/",
                        padding = PaddingValues(), onRetry = {}, onRefresh = {}, onStatusClick = {},
                        onOpenLink = { openedLinks += it }, onReply = {}, onBoost = {},
                        onQuote = { _, _ -> }, onFavourite = {}, onReact = { _, _ -> },
                        onAccountClick = {}, onMediaClick = { _, _ -> },
                        onOpenFavourites = { favouritesOpened++ },
                    )
                }
            }
        }
    }

    private fun openMenu() {
        rule.onNodeWithContentDescription(appString(R.string.profile_more_menu)).performClick()
    }

    private fun select(label: String) {
        rule.onNodeWithText(label).performScrollTo().performClick()
        rule.onNodeWithText(label).assertDoesNotExist()
    }
}
