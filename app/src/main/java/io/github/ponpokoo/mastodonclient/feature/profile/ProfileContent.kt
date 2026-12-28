package io.github.ponpokoo.mastodonclient.feature.profile

import io.github.ponpokoo.mastodonclient.feature.common.resolve
import io.github.ponpokoo.mastodonclient.feature.common.UiMessage
import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import io.github.ponpokoo.mastodonclient.feature.status.SocialStatus
import io.github.ponpokoo.mastodonclient.feature.status.StatusActions
import io.github.ponpokoo.mastodonclient.feature.status.toStatusDisplayPreferences
import io.github.ponpokoo.mastodonclient.feature.common.ListLoadingContent
import io.github.ponpokoo.mastodonclient.feature.common.ListLoadingMoreIndicator
import io.github.ponpokoo.mastodonclient.domain.model.QuoteMode
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import io.github.ponpokoo.mastodonclient.feature.common.AppLoadingIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.verticalScrollAxisRange
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.feature.common.AppPullToRefreshBox
import io.github.ponpokoo.mastodonclient.feature.common.rememberSwipeTabs
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.domain.model.AccountRelationship
import io.github.ponpokoo.mastodonclient.domain.model.ProfileStatusTab
import io.github.ponpokoo.mastodonclient.feature.common.AppTab
import io.github.ponpokoo.mastodonclient.feature.common.AppTabRow
import io.github.ponpokoo.mastodonclient.feature.common.withoutBottomPadding
import io.github.ponpokoo.mastodonclient.feature.common.AppTabText
import kotlinx.coroutines.flow.distinctUntilChanged



@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun ProfileContent(
    state: ProfileUiState,
    padding: PaddingValues,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onStatusClick: (String) -> Unit,
    onOpenLink: (String) -> Unit,
    onReply: (TimelineStatus) -> Unit,
    onBoost: (TimelineStatus) -> Unit,
    onQuote: (TimelineStatus, QuoteMode) -> Unit,
    onFavourite: (TimelineStatus) -> Unit,
    modifier: Modifier = Modifier,
    onBookmark: ((TimelineStatus) -> Unit)? = null,
    onReact: (TimelineStatus, String?) -> Unit,
    onVotePoll: ((TimelineStatus, Set<Int>) -> Unit)? = null,
    onMoreClick: (TimelineStatus, Boolean) -> Unit = { _, _ -> },
    onAccountClick: (String) -> Unit,
    onMediaClick: (List<MediaAttachment>, Int) -> Unit,
    preferences: AppPreferences = AppPreferences(),
    relationship: AccountRelationship? = null,
    selectedTab: ProfileStatusTab = ProfileStatusTab.Posts,
    isLoadingMore: Boolean = false,
    onSelectTab: (ProfileStatusTab) -> Unit = {},
    onLoadMore: () -> Unit = {},
    onAutoLoadMore: () -> Unit = onLoadMore,
    onRetryPosts: () -> Unit = onRetry,
    onFollowers: () -> Unit = {},
    onFollowing: () -> Unit = {},
    onHeaderClick: () -> Unit = {},
    onAvatarClick: () -> Unit = {},
    onEditProfile: () -> Unit = {},
    onOpenLists: () -> Unit = {},
    onOpenBookmarks: () -> Unit = {},
    onOpenFavourites: () -> Unit = {},
    onOpenReactions: () -> Unit = {},
    onToggleFollow: () -> Unit = {},
    followActionInProgress: Boolean = false,
    onShareProfile: (() -> Unit)? = null,
    instanceUrl: String? = null,
    onAddProfileToList: (() -> Unit)? = null,
    onMuteProfile: (() -> Unit)? = null,
    onBlockProfile: (() -> Unit)? = null,
    onReportProfile: (() -> Unit)? = null,
    onProfileMenuOpen: () -> Unit = {},
    moderationReady: Boolean = true,
    moderationError: UiMessage? = null,
    onRetryModeration: () -> Unit = {},
    isProfileMuted: Boolean = false,
    isProfileBlocked: Boolean = false,
    listStates: List<LazyListState>? = null,
    headerListState: LazyListState? = null,
    onSelectHashtag: (String) -> Unit = {},
    onRetryFeaturedTags: () -> Unit = {},
    drawBehindBottomBar: Boolean = false,
    topContentPadding: androidx.compose.ui.unit.Dp = 0.dp,
    topBarVisibleHeight: () -> Float = { 0f },
) {
    val viewportPadding = if (drawBehindBottomBar) padding.withoutBottomPadding() else padding
    val bottomPadding = if (drawBehindBottomBar) padding.calculateBottomPadding() else 0.dp
    val profile = state.profile
    val mediaSourceGroup = io.github.ponpokoo.mastodonclient.feature.media.rememberMediaSourceGroup()
    val headerMedia = MediaAttachment("profile-header", "image", profile?.headerUrl, profile?.headerUrl,
        stringResource(R.string.profile_header_image), cacheRevision = state.headerRefreshRevision)
    val avatarMedia = MediaAttachment("profile-avatar", "image", profile?.author?.avatarUrl, profile?.author?.avatarUrl,
        stringResource(R.string.profile_avatar_image), isAccountAvatar = true)
    val webLinks = profile?.let { profileWebLinks(it.url, instanceUrl) }
    val resolvedListStates = listStates ?: List(ProfileStatusTab.entries.size) { rememberLazyListState() }
    check(resolvedListStates.size == ProfileStatusTab.entries.size)
    val resolvedListState = resolvedListStates[selectedTab.ordinal]
    val resolvedHeaderListState = headerListState ?: rememberLazyListState()
    var previousHashtag by remember { mutableStateOf(state.selectedHashtag) }
    LaunchedEffect(state.selectedHashtag) {
        if (previousHashtag != state.selectedHashtag) {
            // Reset only when changing the filter, preserving ordinary profile navigation.
            resolvedListStates.forEach { it.scrollToItem(0) }
            previousHashtag = state.selectedHashtag
        }
    }
    val density = LocalDensity.current
    var tabRowHeight by remember { mutableStateOf(44.dp) }
    val profileTabs = key(profile?.url, profile?.author?.id) {
        rememberSwipeTabs(selectedTab.ordinal, ProfileStatusTab.entries.size) {
            onSelectTab(ProfileStatusTab.entries[it])
        }
    }
    val tabPagerState = profileTabs.pagerState
    val postsScrollConnection = remember(resolvedHeaderListState, resolvedListState, profileTabs) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // The stationary outer list owns all vertical input and fling velocity.
                // Return posts before revealing the shared profile header.
                if (available.y <= 0f || resolvedListState.isScrollInProgress || profileTabs.isMoving) return Offset.Zero
                return Offset(0f, -resolvedListState.dispatchRawDelta(-available.y))
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // After the outer list hides the header, continue the same scrolling
                // session in posts. Touching either region interrupts that session.
                if (available.y >= 0f || !resolvedHeaderListState.isScrollInProgress ||
                    resolvedListState.isScrollInProgress || profileTabs.isMoving) return Offset.Zero
                return Offset(0f, -resolvedListState.dispatchRawDelta(-available.y))
            }
        }
    }
    val profileScrollRange = remember(resolvedHeaderListState, resolvedListState) {
        // Like LazyColumn's own semantics, this is an estimated position: services
        // need changing offsets and accurate start/end boundaries, not pixel totals.
        fun position(): Float = (
            resolvedHeaderListState.firstVisibleItemIndex * 500f + resolvedHeaderListState.firstVisibleItemScrollOffset +
                resolvedListState.firstVisibleItemIndex * 500f + resolvedListState.firstVisibleItemScrollOffset
            )
        ScrollAxisRange(
            value = { position() },
            maxValue = {
                position() + if (resolvedHeaderListState.canScrollForward || resolvedListState.canScrollForward) 100f else 0f
            },
        )
    }
    val selectedPageState = state.profileTabs[selectedTab]
    val selectedPageLoaded = selectedPageState?.isLoaded ?: (profile != null && !state.isLoadingProfile && !isLoadingMore)
    val isPullRefreshing = state.isRefreshingProfile && (selectedPageState?.isPullRefreshing ?: true) && selectedPageLoaded
    LaunchedEffect(resolvedListState, profile?.statuses?.size, profile?.nextMaxId, selectedTab,
        state.isLoadingProfile, state.isRefreshingProfile, isLoadingMore, selectedPageState?.canAutoLoadMore) {
        if (!state.isLoadingProfile && !state.isRefreshingProfile && !isLoadingMore &&
            profile?.nextMaxId != null && !profile.endReached &&
            (selectedPageState?.canAutoLoadMore ?: (state.profileError == null))) {
            snapshotFlow {
                if (profileTabs.isMoving || tabPagerState.settledPage != selectedTab.ordinal) null
                else resolvedListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index
            }
                .distinctUntilChanged().collect { lastVisible ->
                    if (lastVisible != null && lastVisible >= resolvedListState.layoutInfo.totalItemsCount - 4) onAutoLoadMore()
                }
        }
    }
    when {
        profile == null && state.profileError == null ->
            ListLoadingContent(Modifier.padding(padding), label = stringResource(R.string.profile_loading))
        profile == null -> Column(
            Modifier.fillMaxSize().padding(padding).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                state.profileError?.resolve() ?: stringResource(R.string.profile_display_failed),
                textAlign = TextAlign.Center,
            )
            TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
        }
        else -> AppPullToRefreshBox(
            isRefreshing = isPullRefreshing,
            enabled = selectedPageLoaded,
            onRefresh = onRefresh,
            modifier = modifier.fillMaxSize().padding(viewportPadding).testTag("profile_screen"),
            indicatorModifier = Modifier.offset { IntOffset(0, topBarVisibleHeight().toInt()) },
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
            val pagerHeight = (maxHeight - tabRowHeight).coerceAtLeast(0.dp)
            LazyColumn(
                modifier = Modifier.fillMaxSize().nestedScroll(postsScrollConnection)
                    // Accessibility scroll actions belong to this same outer list,
                    // including when only its nested posts can move further.
                    .semantics { verticalScrollAxisRange = profileScrollRange }
                    .testTag("profile_scroll"),
                state = resolvedHeaderListState,
                contentPadding = PaddingValues(top = topContentPadding),
            ) {
            item(key = "profile_header") {
                ProfileHeaderSection(
                    profile = profile,
                    state = state,
                    avatarIconShape = preferences.timelineDisplay.avatarIconShape,
                    relationship = relationship,
                    mediaSourceGroup = mediaSourceGroup,
                    headerMedia = headerMedia,
                    avatarMedia = avatarMedia,
                    webLinks = webLinks,
                    instanceUrl = instanceUrl,
                    followActionInProgress = followActionInProgress,
                    moderationReady = moderationReady,
                    moderationError = moderationError,
                    isProfileMuted = isProfileMuted,
                    isProfileBlocked = isProfileBlocked,
                    onHeaderClick = onHeaderClick,
                    onAvatarClick = onAvatarClick,
                    onEditProfile = onEditProfile,
                    onToggleFollow = onToggleFollow,
                    onProfileMenuOpen = onProfileMenuOpen,
                    onShareProfile = onShareProfile,
                    onOpenLink = onOpenLink,
                    onOpenLists = onOpenLists,
                    onOpenFavourites = onOpenFavourites,
                    onOpenBookmarks = onOpenBookmarks,
                    onOpenReactions = onOpenReactions,
                    onAddProfileToList = onAddProfileToList,
                    onMuteProfile = onMuteProfile,
                    onBlockProfile = onBlockProfile,
                    onReportProfile = onReportProfile,
                    onRetryModeration = onRetryModeration,
                    onFollowing = onFollowing,
                    onFollowers = onFollowers,
                    onSelectHashtag = onSelectHashtag,
                    onRetryFeaturedTags = onRetryFeaturedTags,
                )
            }
            stickyHeader(key = "profile_tabs") {
                AppTabRow(selectedTabIndex = profileTabs.selectedPage,
                    modifier = Modifier.onSizeChanged { tabRowHeight = with(density) { it.height.toDp() } }
                        .graphicsLayer {
                            val tabOffset = resolvedHeaderListState.layoutInfo.visibleItemsInfo
                                .firstOrNull { it.key == "profile_tabs" }?.offset ?: 0
                            // LazyColumn reports a pinned header at -beforeContentPadding.
                            // Its placed position already includes that padding.
                            val placedOffset = tabOffset + with(density) { topContentPadding.roundToPx() }
                            translationY = (topBarVisibleHeight() - placedOffset).coerceAtLeast(0f)
                        },
                    divider = {
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    }) {
                    listOf(stringResource(R.string.profile_tab_posts), stringResource(R.string.profile_tab_posts_and_replies), stringResource(R.string.profile_tab_media)).forEachIndexed { index, label ->
                        val isTabSelected = profileTabs.selectedPage == index
                        AppTab(modifier = Modifier.heightIn(min = 44.dp)
                            .testTag("profile_status_tab_${ProfileStatusTab.entries[index].name.lowercase()}"),
                            selected = isTabSelected,
                            onClick = { profileTabs.selectPage(index) }) {
                            AppTabText(label, selected = isTabSelected,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.titleSmall,
                                textAlign = TextAlign.Center)
                        }
                    }
                }
            }
            item(key = "profile_posts") {
            HorizontalPager(
                state = tabPagerState,
                modifier = Modifier.fillMaxWidth().height(pagerHeight)
                    .testTag("profile_status_pager"),
                key = { ProfileStatusTab.entries[it] },
            ) { page ->
            val pageTab = ProfileStatusTab.entries[page]
            val isSelectedPage = pageTab == selectedTab
            val pageState = state.profileTabs[pageTab]
            val pageProfile = if (pageState != null) profile.withTab(pageState) else if (isSelectedPage) profile else null
            val postListState = resolvedListStates[page]
            val pinnedStatusIds = if (state.selectedHashtag == null) pageProfile?.pinnedStatuses?.map { it.statusId }.orEmpty() else emptyList()
            if (pageTab == ProfileStatusTab.Posts) {
                // Capture the position before LazyColumn preserves the old first item's key.
                val wasAtTop = remember(postListState, pinnedStatusIds) {
                    postListState.firstVisibleItemIndex == 0 &&
                        postListState.firstVisibleItemScrollOffset == 0 && !postListState.isScrollInProgress &&
                        !resolvedHeaderListState.isScrollInProgress
                }
                LaunchedEffect(postListState, pinnedStatusIds) {
                    if (pinnedStatusIds.isNotEmpty() && wasAtTop) postListState.requestScrollToItem(0)
                }
            }
            val statuses = if (pageProfile == null) {
                emptyList()
            } else if (pageTab == ProfileStatusTab.Posts && state.selectedHashtag == null) {
                (pageProfile.pinnedStatuses + pageProfile.statuses).distinctBy { it.statusId }
            } else {
                pageProfile.statuses
            }
            val pageLoaded = pageState?.isLoaded ?: (pageProfile != null && !state.isLoadingProfile && !isLoadingMore)
            val initialLoading = pageProfile == null || (!pageLoaded && pageState?.error == null &&
                (pageState?.isLoading == true || pageState?.isLoadingMore == true || pageState?.isRefreshing == true ||
                    (pageState == null && isSelectedPage && (state.isLoadingProfile || isLoadingMore))))
            val loadingMore = pageLoaded && (pageState?.isLoadingMore ?: (isSelectedPage && isLoadingMore))
            val slowLoadingLabel = if (state.selectedHashtag != null && pageState?.isSlowLoading == true)
                stringResource(R.string.profile_posts_loading_slow) else null
            val statusActions = StatusActions(
                onReply = onReply,
                onBoost = onBoost,
                onQuote = onQuote,
                onFavourite = onFavourite,
                onBookmark = onBookmark,
                onReact = onReact,
                onVotePoll = onVotePoll,
            )
            val displayPreferences = preferences.toStatusDisplayPreferences()
            Box(Modifier.fillMaxSize().testTag("profile_posts_${pageTab.name.lowercase()}")) {
            LazyColumn(
                Modifier.fillMaxSize(), state = postListState,
                contentPadding = PaddingValues(bottom = bottomPadding),
                // A moving pager must not estimate its own vertical fling velocity.
                // Keep one input owner while retaining each tab's list state.
                userScrollEnabled = false,
            ) {
            if (initialLoading) {
                item(key = "profile_posts_loading", contentType = "loading") {
                    ProfilePostsLoadingIndicator(slowLoadingLabel ?: stringResource(R.string.profile_posts_loading))
                }
            }
            items(statuses, key = { it.timelineId }, contentType = { "status" }) { status ->
                SocialStatus(
                    status = status,
                    onStatusClick = onStatusClick,
                    onOpenLink = onOpenLink,
                    actions = statusActions,
                    onAccountClick = onAccountClick,
                    onMediaClick = onMediaClick,
                    preferences = displayPreferences,
                    onMoreClick = onMoreClick,
                    isPinned = pageTab == ProfileStatusTab.Posts && status.statusId in pinnedStatusIds,
                )
            }
                if (statuses.isEmpty() && relationship?.let { it.muting || it.blocking } == true) {
                    item(contentType = "message") {
                        Text(
                            stringResource(R.string.profile_posts_hidden),
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else if (statuses.isEmpty() && state.selectedHashtag != null && pageLoaded && pageState?.error == null) {
                    item(contentType = "message") {
                        Text(
                            stringResource(R.string.profile_hashtag_empty),
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (loadingMore && !isPullRefreshing) {
                    item(contentType = "loading_more") { ListLoadingMoreIndicator(label = slowLoadingLabel) }
                } else if (pageState?.error != null) {
                    item(contentType = "error") {
                        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                pageState.error.resolve(),
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center,
                            )
                            if (isSelectedPage) TextButton(onClick = onRetryPosts) { Text(stringResource(R.string.action_retry)) }
                        }
                    }
                } else if (isSelectedPage && !initialLoading && !isPullRefreshing && !profile.endReached) {
                    item(contentType = "load_more") { TextButton(onClick = onLoadMore, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_load_more)) } }
                }
            }
            }
            }
            }
            }
            }
        }
    }
}

@Composable
private fun ProfilePostsLoadingIndicator(label: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp)
            .testTag("profile_posts_loading").semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppLoadingIndicator(size = 30.dp, strokeWidth = 2.5.dp, wavelength = 10.dp)
        Spacer(Modifier.width(8.dp))
        Text(label, modifier = Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
