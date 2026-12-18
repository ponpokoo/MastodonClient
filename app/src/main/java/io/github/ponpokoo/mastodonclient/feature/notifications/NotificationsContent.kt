package io.github.ponpokoo.mastodonclient.feature.notifications

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.domain.model.FollowRequestDecision
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.domain.model.NotificationCategory
import io.github.ponpokoo.mastodonclient.domain.model.QuoteMode
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.feature.common.AppPullToRefreshBox
import io.github.ponpokoo.mastodonclient.feature.common.AppTab
import io.github.ponpokoo.mastodonclient.feature.common.AppTabRow
import io.github.ponpokoo.mastodonclient.feature.common.AppTabText
import io.github.ponpokoo.mastodonclient.feature.common.CollapsingHeaderSpacer
import io.github.ponpokoo.mastodonclient.feature.common.LocalReadingSettings
import io.github.ponpokoo.mastodonclient.feature.common.OverlayHeaderColumn
import io.github.ponpokoo.mastodonclient.feature.common.TimelineNotice
import io.github.ponpokoo.mastodonclient.feature.common.rememberSwipeTabs
import io.github.ponpokoo.mastodonclient.feature.common.withoutBottomPadding
import io.github.ponpokoo.mastodonclient.feature.status.StatusActions
import io.github.ponpokoo.mastodonclient.feature.status.toStatusDisplayPreferences
import io.github.ponpokoo.mastodonclient.notification.NotificationOpenDrawTrace
import kotlinx.coroutines.flow.distinctUntilChanged

internal typealias NotificationFilter = io.github.ponpokoo.mastodonclient.domain.model.NotificationCategory

@Composable
internal fun NotificationsContent(
    state: NotificationsUiState,
    padding: PaddingValues,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onStatusClick: (String) -> Unit,
    onOpenLink: (String) -> Unit,
    onReply: (TimelineStatus) -> Unit,
    onBoost: (TimelineStatus) -> Unit,
    modifier: Modifier = Modifier,
    onQuote: ((TimelineStatus, QuoteMode) -> Unit)? = null,
    onFavourite: (TimelineStatus) -> Unit,
    onBookmark: (TimelineStatus) -> Unit,
    onReact: (TimelineStatus, String?) -> Unit,
    onVotePoll: ((TimelineStatus, Set<Int>) -> Unit)? = null,
    onMoreClick: (TimelineStatus, Boolean) -> Unit = { _, _ -> },
    onAccountClick: (String) -> Unit,
    onMediaClick: (List<MediaAttachment>, Int) -> Unit,
    preferences: AppPreferences,
    listStates: List<LazyListState>,
    selectedFilter: NotificationFilter,
    onSelectFilter: (NotificationFilter) -> Unit,
    newNoticeMessage: String?,
    onNewNoticeClick: (() -> Unit)?,
    onAutoLoadMore: () -> Unit = onLoadMore,
    noticeContent: (@Composable () -> Unit)? = null,
    allDisplayRows: List<NotificationDisplayRow>? = null,
    openDrawTrace: NotificationOpenDrawTrace? = null,
    drawBehindBottomBar: Boolean = false,
    topContentPadding: Dp = 0.dp,
    headerCollapseOffset: () -> Int = { 0 },
    tabRowContainerColor: Color = MaterialTheme.colorScheme.surface,
    onOpenFollowRequests: (() -> Unit)? = null,
    onFollowRequestDecision: ((Long, String, FollowRequestDecision, String) -> Unit)? = null,
) {
    val headerDensity = LocalDensity.current
    var filterRowHeightPx by remember { mutableIntStateOf(0) }
    val viewportPadding = if (drawBehindBottomBar) padding.withoutBottomPadding() else padding
    val bottomPadding = if (drawBehindBottomBar) padding.calculateBottomPadding() else 0.dp
    check(listStates.size == NotificationFilter.entries.size)
    val allRows = allDisplayRows ?: rememberNotificationDisplayRows(
        state.notifications, preferences.groupNotifications, LocalReadingSettings.current.transientSessionKey,
    )
    // Keep new rows close to the quoted post's surface instead of using a full accent fill.
    val highlightedBackground = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
        .compositeOver(MaterialTheme.colorScheme.surface)
    val filterTabs = rememberSwipeTabs(selectedFilter.ordinal, NotificationFilter.entries.size) {
        onSelectFilter(NotificationFilter.entries[it])
    }
    val filterPagerState = filterTabs.pagerState
    val selectedListState = listStates[selectedFilter.ordinal]
    val activeState = state.forCategory(selectedFilter)
    val canPullRefresh = activeState.isInitialPageLoaded || activeState.notifications.isNotEmpty()
    val isPullRefreshing = canPullRefresh && activeState.isPullRefreshingNotifications
    val activeList = state.list(selectedFilter)
    val groupedAll = preferences.groupNotifications && selectedFilter == NotificationFilter.All
    var lastGroupedAutoLoadViewport by remember(selectedListState, groupedAll, LocalReadingSettings.current.transientSessionKey) {
        mutableStateOf<Triple<List<Any>, Int, Int>?>(null)
    }
    LaunchedEffect(selectedListState, activeList, selectedFilter, groupedAll, state.capabilities, state.isCheckingCapabilities) {
        if (state.canExplore(selectedFilter) && activeList.canAutoLoad) {
            snapshotFlow {
                if (filterTabs.isMoving || filterPagerState.settledPage != selectedFilter.ordinal) null
                else selectedListState.layoutInfo.let { layout ->
                    layout.visibleItemsInfo.lastOrNull()?.index?.let { last ->
                        last to if (groupedAll) Triple(layout.visibleItemsInfo.map { it.key },
                            selectedListState.firstVisibleItemIndex, selectedListState.firstVisibleItemScrollOffset)
                        else Triple(emptyList<Any>(), 0, 0)
                    }
                }
            }
                .distinctUntilChanged().collect { viewport ->
                    if (viewport != null && viewport.first >= selectedListState.layoutInfo.totalItemsCount - 4) {
                        // More raw events may only enlarge existing groups. Do not drain history without another viewport change.
                        if (!groupedAll || viewport.second != lastGroupedAutoLoadViewport) {
                            if (groupedAll) lastGroupedAutoLoadViewport = viewport.second
                            onAutoLoadMore()
                        }
                    }
                }
        }
    }
    AppPullToRefreshBox(
            isRefreshing = isPullRefreshing,
            enabled = canPullRefresh,
            onRefresh = onRefresh,
            modifier = modifier.fillMaxSize().padding(viewportPadding).testTag("notifications_screen")
                .then(if (openDrawTrace == null) Modifier else Modifier.drawWithContent {
                    drawContent()
                    openDrawTrace.onTabDrawn()
                }),
            indicatorModifier = Modifier.offset {
                IntOffset(0, (with(headerDensity) { topContentPadding.roundToPx() } + headerCollapseOffset() + filterRowHeightPx)
                    .coerceAtLeast(0))
            },
        ) {
            OverlayHeaderColumn(Modifier.fillMaxSize(), collapseOffset = headerCollapseOffset, header = {
                Column {
                CollapsingHeaderSpacer(topContentPadding, headerCollapseOffset)
                AppTabRow(selectedTabIndex = filterTabs.selectedPage,
                    containerColor = tabRowContainerColor,
                    modifier = Modifier.onSizeChanged { filterRowHeightPx = it.height }) {
                    NotificationFilter.entries.forEach { filter ->
                        AppTab(
                            modifier = Modifier.testTag("notification_filter_${filter.name.lowercase()}"),
                            selected = filterTabs.selectedPage == filter.ordinal,
                            onClick = { filterTabs.selectPage(filter.ordinal) },
                            text = {
                                val label = stringResource(when (filter) {
                                    NotificationCategory.All -> R.string.notifications_filter_all
                                    NotificationCategory.Mentions -> R.string.notifications_filter_mentions
                                    NotificationCategory.Reactions -> R.string.notifications_filter_reactions
                                })
                                AppTabText(label, selected = filterTabs.selectedPage == filter.ordinal)
                            },
                        )
                    }
                }
                }
            }) { overlayPadding ->
                val density = LocalDensity.current
                Box(Modifier.fillMaxSize()) {
                HorizontalPager(
                    state = filterPagerState,
                    modifier = Modifier.fillMaxSize().testTag("notification_filter_pager"),
                    key = { NotificationFilter.entries[it] },
                ) { page ->
                    val filter = NotificationFilter.entries[page]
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
                    NotificationListPage(
                        filter = filter,
                        listState = listStates[page],
                        state = state,
                        preferences = preferences,
                        allRows = allRows,
                        overlayPadding = overlayPadding,
                        bottomPadding = bottomPadding,
                        highlightedBackground = highlightedBackground,
                        openDrawTrace = openDrawTrace,
                        isPullRefreshing = isPullRefreshing,
                        statusActions = statusActions,
                        displayPreferences = displayPreferences,
                        onStatusClick = onStatusClick,
                        onAccountClick = onAccountClick,
                        onMediaClick = onMediaClick,
                        onOpenLink = onOpenLink,
                        onMoreClick = onMoreClick,
                        onRefresh = onRefresh,
                        onLoadMore = onLoadMore,
                        onOpenFollowRequests = onOpenFollowRequests,
                        onFollowRequestDecision = onFollowRequestDecision,
                    )
                }
                if (noticeContent != null || newNoticeMessage != null) {
                    Box(Modifier.align(Alignment.TopCenter).offset {
                        IntOffset(0, (with(density) { overlayPadding.roundToPx() } + headerCollapseOffset()).coerceAtLeast(0))
                    }.padding(top = 8.dp)) {
                        if (noticeContent != null) noticeContent()
                        else newNoticeMessage?.let { TimelineNotice(it, onNewNoticeClick) }
                    }
                }
                }
            }
        }
}
