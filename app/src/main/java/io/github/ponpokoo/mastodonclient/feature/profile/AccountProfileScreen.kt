package io.github.ponpokoo.mastodonclient.feature.profile

import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import io.github.ponpokoo.mastodonclient.feature.media.mediaContentInsets

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ponpokoo.mastodonclient.domain.model.*
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarBackButton
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarHeight
import io.github.ponpokoo.mastodonclient.feature.common.CustomEmojiText
import io.github.ponpokoo.mastodonclient.feature.common.appTopBarColors
import io.github.ponpokoo.mastodonclient.feature.common.rememberIsScrolled
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.ui.theme.MainTopBarTitleStyle

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun AccountProfileScreen(
    viewModel: ProfileViewModel,
    openEditor: Boolean,
    preferences: AppPreferences,
    onBack: () -> Unit,
    onStatusClick: (String) -> Unit,
    onReply: (TimelineStatus) -> Unit,
    onQuote: (TimelineStatus, QuoteMode) -> Unit,
    onOpenLink: (String) -> Unit,
    onAccountClick: (String) -> Unit,
    onMediaClick: (List<MediaAttachment>, Int) -> Unit,
    onFollowers: (String) -> Unit,
    onFollowing: (String) -> Unit,
    onOpenLists: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenFavourites: () -> Unit,
    onEditStatus: (String) -> Unit,
    onOpenReactions: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val (profileListStates, profileHeaderListState) = key(state.imageSessionKey) {
        List(ProfileStatusTab.entries.size) { rememberLazyListState() } to rememberLazyListState()
    }
    val profileListState = profileListStates[state.profileSelectedTab.ordinal]
    val scrolled = rememberIsScrolled(profileHeaderListState) || rememberIsScrolled(profileListState)
    Scaffold(contentWindowInsets = mediaContentInsets(), topBar = {
        TopAppBar(
            expandedHeight = AppTopBarHeight,
            colors = appTopBarColors(scrolled = scrolled),
            windowInsets = mediaContentInsets().only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
            title = {
                val author = state.profile?.author
                if (author == null) Text(stringResource(R.string.navigation_profile), style = MainTopBarTitleStyle) else CustomEmojiText(
                    text = author.displayName, emojis = author.customEmojis,
                    style = MainTopBarTitleStyle,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            },
            navigationIcon = { AppTopBarBackButton(onClick = onBack) },
        )
    }, snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
        ProfileScreen(viewModel, preferences, padding, snackbarHostState, onStatusClick, onReply, onQuote,
            onOpenLink, onAccountClick, onMediaClick, onFollowers, onFollowing, onOpenLists,
            onOpenBookmarks, onOpenFavourites, onEditStatus, openEditor = openEditor,
            profileListStates = profileListStates, profileHeaderListState = profileHeaderListState,
            onOpenReactions = onOpenReactions, drawBehindBottomBar = true)
    }
}
