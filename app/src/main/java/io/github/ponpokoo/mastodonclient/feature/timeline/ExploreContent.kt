package io.github.ponpokoo.mastodonclient.feature.timeline

import io.github.ponpokoo.mastodonclient.feature.common.currentDisplayLocale
import io.github.ponpokoo.mastodonclient.feature.common.resolve
import io.github.ponpokoo.mastodonclient.R
import java.text.NumberFormat
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.ponpokoo.mastodonclient.feature.common.DestructiveConfirmButton
import io.github.ponpokoo.mastodonclient.feature.common.ListLoadingContent
import io.github.ponpokoo.mastodonclient.feature.common.ListLoadingMoreIndicator
import io.github.ponpokoo.mastodonclient.feature.common.MessageContent
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import io.github.ponpokoo.mastodonclient.domain.model.*
import io.github.ponpokoo.mastodonclient.feature.common.AppPullToRefreshBox
import io.github.ponpokoo.mastodonclient.feature.common.rememberSwipeTabs
import io.github.ponpokoo.mastodonclient.feature.common.AppTab
import io.github.ponpokoo.mastodonclient.feature.common.AppTabRow
import io.github.ponpokoo.mastodonclient.feature.common.AppTabText
import io.github.ponpokoo.mastodonclient.feature.common.OverlayHeaderColumn
import io.github.ponpokoo.mastodonclient.feature.common.CollapsingHeaderSpacer
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import io.github.ponpokoo.mastodonclient.feature.search.ExploreUiState
import io.github.ponpokoo.mastodonclient.feature.search.ExploreTabState
import io.github.ponpokoo.mastodonclient.feature.tag.TagSubscriptionButton

@Composable
internal fun ExploreContent(state: ExploreUiState, onSelect: (ExploreFeed) -> Unit,
    onRefresh: () -> Unit, onLoadMore: () -> Unit, onRetry: () -> Unit,
    onOpenTag: (String, Boolean) -> Unit, onOpenLink: (String) -> Unit,
    onUnfollow: (SearchTag) -> Unit, post: @Composable (TimelineStatus) -> Unit,
    modifier: Modifier = Modifier,
    onFindTags: () -> Unit = {},
    scrollToTopRequest: Long = 0L,
    bottomContentPadding: Dp = 0.dp,
    topHeaderPadding: Dp = 0.dp,
    headerCollapseOffset: () -> Int = { 0 },
) {
    val tabs = key(state.sessionKey) {
        rememberSwipeTabs(state.selectedFeed.ordinal, ExploreFeed.entries.size) { onSelect(ExploreFeed.entries[it]) }
    }
    val pager = tabs.pagerState
    val lists = ExploreFeed.entries.map { key(state.sessionKey, it) { rememberLazyListState() } }
    var handledScrollRequest by remember(state.sessionKey) { mutableLongStateOf(scrollToTopRequest) }
    LaunchedEffect(scrollToTopRequest) {
        if (handledScrollRequest != scrollToTopRequest) {
            handledScrollRequest = scrollToTopRequest
            lists[state.selectedFeed.ordinal].animateToTimelineTop()
        }
    }
    var confirm by remember(state.sessionKey) { mutableStateOf<SearchTag?>(null) }
    OverlayHeaderColumn(modifier, collapseOffset = headerCollapseOffset, header = {
        Column {
        CollapsingHeaderSpacer(topHeaderPadding, headerCollapseOffset)
        AppTabRow(selectedTabIndex = tabs.selectedPage) {
            ExploreFeed.entries.forEach { feed ->
                AppTab(selected = feed.ordinal == tabs.selectedPage, onClick = { tabs.selectPage(feed.ordinal) },
                    modifier = Modifier.testTag("explore_tab_${feed.name.lowercase()}")) {
                    AppTabText(feed.label(), selected = feed.ordinal == tabs.selectedPage,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 14.dp),
                        style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
        }
    }) { overlayPadding ->
        val density = LocalDensity.current
        val displayLocale = currentDisplayLocale()
        HorizontalPager(pager, key = { ExploreFeed.entries[it] }, modifier = Modifier.fillMaxSize().testTag("explore_pager")) { index ->
            val feed = ExploreFeed.entries[index]
            val tab = state.tabs[feed] ?: ExploreTabState()
            AppPullToRefreshBox(isRefreshing = tab.loading && tab.page != null, onRefresh = onRefresh,
                enabled = tab.page != null, modifier = Modifier.fillMaxSize(),
                indicatorModifier = Modifier.offset {
                    IntOffset(0, (with(density) { overlayPadding.roundToPx() } + headerCollapseOffset()).coerceAtLeast(0))
                }) {
                LazyColumn(Modifier.fillMaxSize().testTag("explore_list_${feed.name.lowercase()}"), state = lists[index],
                    contentPadding = PaddingValues(top = overlayPadding, bottom = bottomContentPadding)) {
                    tab.page?.let { page ->
                        items(page.statuses, key = { it.timelineId }) { post(it) }
                        items(page.tags, key = { it.name.lowercase(java.util.Locale.ROOT) }) { tag ->
                            Row(Modifier.fillMaxWidth().clickable { onOpenTag(tag.name, feed == ExploreFeed.Hashtags) }
                                .heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("#${tag.name}", color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    tag.postingAccounts?.let { Text(pluralStringResource(
                                        R.plurals.tag_posting_accounts,
                                        it.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
                                        NumberFormat.getIntegerInstance(displayLocale).format(it),
                                    ),
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                }
                                if (feed == ExploreFeed.Followed) TagSubscriptionButton(true,
                                    tag.name.lowercase(java.util.Locale.ROOT) !in state.busyTags, { confirm = tag },
                                    Modifier.testTag("unfollow_${tag.name}"))
                            }
                            HorizontalDivider()
                        }
                        items(page.news, key = { it.url }) { NewsRow(it, onOpenLink) }
                        if (page.count() == 0 && !tab.loading && tab.error == null) item {
                            MessageContent(stringResource(when (feed) {
                                ExploreFeed.Followed -> R.string.explore_followed_tags_empty
                                ExploreFeed.Posts -> R.string.explore_posts_empty
                                ExploreFeed.Hashtags -> R.string.explore_hashtags_empty
                                ExploreFeed.News -> R.string.explore_news_empty
                            }))
                            if (feed == ExploreFeed.Followed) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                TextButton(onClick = onFindTags) { Text(stringResource(R.string.explore_find_tags)) }
                            }
                        }
                    }
                    if (tab.error != null) item {
                        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                tab.error.resolve(),
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center,
                            )
                            TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
                        }
                    } else if (tab.loadingMore && !tab.loading) item { ListLoadingMoreIndicator() }
                    else if (!tab.loading && tab.page?.nextCursor != null) item {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TextButton(onClick = onLoadMore) { Text(stringResource(R.string.action_load_more)) } }
                    }
                }
                if (tab.page == null && tab.error == null) ListLoadingContent()
            }
        }
    }
    confirm?.let { tag -> AlertDialog(onDismissRequest = { confirm = null }, title = { Text(stringResource(R.string.tag_unfollow_title)) },
        text = { Text(stringResource(R.string.tag_unfollow_confirmation, tag.name)) }, confirmButton = { DestructiveConfirmButton(stringResource(R.string.tag_unfollow_confirm), { confirm = null; onUnfollow(tag) }) },
        dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.action_cancel)) } }) }
}

@Composable
private fun NewsRow(news: ExploreNews, onOpenLink: (String) -> Unit) {
    var imageFailed by remember(news.imageUrl) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { onOpenLink(news.url) }.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(news.provider.ifBlank { runCatching { java.net.URI(news.url).host }.getOrNull().orEmpty() },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(news.title.ifBlank { news.url }, style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (news.description.isNotBlank()) Text(news.description, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (news.imageUrl != null && !imageFailed) AsyncImage(news.imageUrl, contentDescription = null,
            modifier = Modifier.size(88.dp).clip(RoundedCornerShape(12.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop,
            onError = { imageFailed = true })
    }
    HorizontalDivider()
}

@Composable
private fun ExploreFeed.label() = when (this) {
    ExploreFeed.Posts -> stringResource(R.string.explore_posts)
    ExploreFeed.Hashtags -> stringResource(R.string.explore_hashtags)
    ExploreFeed.News -> stringResource(R.string.explore_news)
    ExploreFeed.Followed -> stringResource(R.string.explore_followed_tab)
}
