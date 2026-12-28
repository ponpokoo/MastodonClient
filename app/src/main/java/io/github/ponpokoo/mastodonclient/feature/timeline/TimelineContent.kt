package io.github.ponpokoo.mastodonclient.feature.timeline

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.domain.model.QuoteMode
import io.github.ponpokoo.mastodonclient.domain.model.TimelineFeed
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.feature.common.AppPullToRefreshBox
import io.github.ponpokoo.mastodonclient.feature.common.ListLoadingContent
import io.github.ponpokoo.mastodonclient.feature.common.resolve
import io.github.ponpokoo.mastodonclient.feature.common.withoutBottomPadding
import io.github.ponpokoo.mastodonclient.feature.emoji.EmojiPickerSheetMotion
import io.github.ponpokoo.mastodonclient.feature.status.StatusActions
import io.github.ponpokoo.mastodonclient.feature.status.StatusCard
import io.github.ponpokoo.mastodonclient.feature.status.toStatusDisplayPreferences
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
internal fun TimelineContent(
    state: TimelineUiState,
    padding: PaddingValues,
    listState: LazyListState,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onStatusClick: (String) -> Unit,
    onAccountClick: (String) -> Unit,
    onMediaClick: (List<MediaAttachment>, Int) -> Unit,
    onOpenLink: (String) -> Unit,
    onReply: (TimelineStatus) -> Unit,
    onBoost: (TimelineStatus) -> Unit,
    onQuote: (TimelineStatus, QuoteMode) -> Unit,
    onFavourite: (TimelineStatus) -> Unit,
    onBookmark: (TimelineStatus) -> Unit,
    onReact: (TimelineStatus, String?) -> Unit,
    onVotePoll: (TimelineStatus, Set<Int>) -> Unit,
    onMoreClick: (TimelineStatus, Boolean) -> Unit,
    onUnavailableAction: (String) -> Unit,
    preferences: AppPreferences,
    modifier: Modifier = Modifier,
    onLoadGap: (String) -> Unit = {},
    drawBehindBottomBar: Boolean = false,
    topContentPadding: Dp = 0.dp,
    headerCollapseOffset: () -> Int = { 0 },
    onTimelineStatusClick: ((TimelineStatus) -> Unit)? = null,
) {
    val viewportPadding = if (drawBehindBottomBar) padding.withoutBottomPadding() else padding
    val contentDensity = LocalDensity.current
    val rows = remember(state.statuses, state.homeIndex, state.automaticGapCheck) { state.displayRows() }
    val rowKeys = remember(rows) { rows.map { it.key } }
    var previousKeys by remember(listState) { mutableStateOf<List<Any>>(emptyList()) }
    var previousStreamAutoScrollId by remember(listState) { mutableLongStateOf(state.streamAutoScrollId) }
    // Explicitly preserve the visible post, including index zero. Capture the viewport
    // at application time, not request time, so scrolling during HTTP is respected.
    SideEffect {
        val streamArrivalAtTop = state.streamAutoScrollId > 0L &&
            state.streamAutoScrollId != previousStreamAutoScrollId
        previousStreamAutoScrollId = state.streamAutoScrollId
        if (previousKeys != rowKeys) {
            val anchor = if ((preferences.keepPositionOnPullRefresh || streamArrivalAtTop) &&
                state.resumeAnchorId == null &&
                previousKeys.isNotEmpty() && !listState.isScrollInProgress) {
                listState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                    item.key is String && item.key in previousKeys && item.key in rowKeys
                }?.let { rowKeys.indexOf(it.key) to -it.offset }
            } else null
            if (anchor != null && !listState.isScrollInProgress) listState.requestScrollToItem(anchor.first, anchor.second)
            previousKeys = rowKeys
        }
    }
    LaunchedEffect(listState, rows.size, state.nextMaxId, state.resumeAnchorId, state.isHomeSyncing) {
        if (state.resumeAnchorId != null) return@LaunchedEffect
        if (state.isHomeSyncing) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .distinctUntilChanged()
            .collect { lastVisibleIndex ->
                val remaining = if (state.selectedFeed == TimelineFeed.Home) 5 else 3
                if (lastVisibleIndex != null && lastVisibleIndex >= rows.lastIndex - remaining) {
                    onLoadMore()
                }
            }
    }
    when {
        state.isInitialLoading -> ListLoadingContent(Modifier.padding(padding))
        rows.isEmpty() && state.errorMessage != null -> CenteredMessage(padding) {
            Text(state.errorMessage.resolve(), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
        }
        rows.isEmpty() -> CenteredMessage(padding) {
            Text(stringResource(R.string.timeline_home_empty), textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onRetry) { Text(stringResource(R.string.action_reload)) }
        }
        else -> AppPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = modifier.fillMaxSize().padding(viewportPadding),
            indicatorModifier = Modifier.offset {
                IntOffset(0, (with(contentDensity) { topContentPadding.roundToPx() } + headerCollapseOffset()).coerceAtLeast(0))
            },
        ) {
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
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().testTag("timeline_list"),
                contentPadding = PaddingValues(top = topContentPadding,
                    bottom = if (drawBehindBottomBar) padding.calculateBottomPadding() else 0.dp),
            ) {
                items(
                    items = rows,
                    key = { it.key },
                    contentType = { if (it is TimelineRow.Gap) "gap" else "post" },
                ) { row ->
                    if (row is TimelineRow.Gap) {
                        TimelineGapRow(
                            loading = state.loadingGapId == row.gap.beforeId,
                            unavailable = row.gap.unavailable,
                            error = state.gapErrors[row.gap.beforeId]?.resolve(),
                            enabled = !state.isRefreshing && !state.isHomeSyncing && state.loadingGapId == null,
                            onClick = { onLoadGap(row.gap.beforeId) },
                        )
                        HorizontalDivider()
                        return@items
                    }
                    val status = (row as TimelineRow.Post).status
                    StatusCard(
                        status = status,
                        onStatusClick = { id ->
                            if (id == status.statusId && onTimelineStatusClick != null) onTimelineStatusClick(status)
                            else onStatusClick(id)
                        },
                        onAuthorClick = onAccountClick,
                        onMediaClick = onMediaClick,
                        onOpenLink = onOpenLink,
                        actions = statusActions,
                        onMoreClick = onMoreClick,
                        onUnavailableAction = onUnavailableAction,
                        preferences = displayPreferences,
                        useTimelineImagePreviews = true,
                        reactionPickerMotion = EmojiPickerSheetMotion.Standard,
                    )
                    HorizontalDivider()
                }
                if (state.isLoadingMore) {
                    item(contentType = "loading_more") {
                        io.github.ponpokoo.mastodonclient.feature.common.ListLoadingMoreIndicator()
                    }
                } else if (state.errorMessage != null) {
                    item(contentType = "retry") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = onRetry) {
                                Text(stringResource(R.string.timeline_retry_pagination), textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
                if (state.isShowingSavedStatuses) {
                    item(key = "home_cache_notice", contentType = "cache_notice") {
                        Text(stringResource(R.string.timeline_showing_saved_feed),
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun CenteredMessage(
    padding: PaddingValues,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        content = content,
    )
}
