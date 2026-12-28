package io.github.ponpokoo.mastodonclient.feature.emoji

import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import io.github.ponpokoo.mastodonclient.core.image.EmojiRatioStore
import io.github.ponpokoo.mastodonclient.domain.model.CustomEmoji
import io.github.ponpokoo.mastodonclient.feature.common.AppLoadingIndicator
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun EmojiPickerCategoryPage(
    categoryKey: String,
    isActivePage: Boolean,
    query: String,
    searchText: String,
    data: EmojiPickerDataState,
    actions: EmojiPickerActions,
    standardCategories: List<PickerCategory>,
    matchingStandardGroups: Map<String, List<StandardReaction>>,
    matchingCustomGroups: Map<String, List<CustomEmoji>>,
    visibleHistory: List<String>,
    visibleFavorites: List<String>,
    customEmojisByShortcode: Map<String, CustomEmoji>,
    grid: EmojiPickerGrid,
    ratioStore: EmojiRatioStore,
    imageLoader: ImageLoader,
    ratioStoreReady: Boolean,
    ratioStoreVersion: Long,
    scrollbarColor: Color,
    onSelected: (String?) -> Unit,
    onOpenPreview: (String) -> Unit,
    onRequestDeleteHistory: (String) -> Unit,
    onRequestDeleteFavorite: (String) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val (columns, cellSize, rowWidth, tileGap) = grid
    val showHistory = categoryKey == "history" || (categoryKey == "all" && query.isBlank())
    val showFavorites = categoryKey == "favorites"
    val showCustomLoading = categoryKey == "all" || categoryKey == "history" ||
        showFavorites || categoryKey.startsWith("custom:")
    val savedEmojis = remember(showFavorites, visibleFavorites, showHistory, visibleHistory) {
        if (showFavorites) visibleFavorites else if (showHistory) visibleHistory else emptyList()
    }
    val standardGroups = remember(matchingStandardGroups, categoryKey) {
        matchingStandardGroups.filterKeys { categoryKey == "all" || categoryKey == "standard:$it" }
    }
    val customGroups = remember(matchingCustomGroups, categoryKey) {
        matchingCustomGroups.filterKeys { categoryKey == "all" || categoryKey == "custom:$it" }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(searchText) { listState.scrollToItem(0) }
    LaunchedEffect(isActivePage) {
        if (!isActivePage && (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0)) {
            listState.scrollToItem(0)
        }
    }

    var appliedRatios by remember(ratioStore) { mutableStateOf(ratioStore.snapshotAll()) }
    var appliedStoreVersion by remember(ratioStore) { mutableLongStateOf(ratioStoreVersion) }
    val pendingRatios = remember { LinkedHashMap<String, Float>() }
    var pendingRatioRevision by remember { mutableIntStateOf(0) }
    var classifiedCellSize by remember(ratioStore) { mutableStateOf(cellSize) }

    fun queueRatio(url: String, ratio: Float): Boolean {
        val current = pendingRatios[url] ?: appliedRatios[url]
        val isWide = isWideEmojiRatio(ratio, cellSize)
        if (isWide == isWideEmojiRatio(current, cellSize) &&
            (!isWide || (current != null && kotlin.math.abs(current - ratio) <= 0.02f))) return false
        pendingRatios[url] = ratio
        return true
    }

    fun recordResolvedRatio(url: String, ratio: Float) {
        if (url.isBlank() || !ratio.isFinite() || ratio <= 0f) return
        ratioStore.put(url, ratio)
        if (queueRatio(url, ratio)) pendingRatioRevision++
    }

    suspend fun prefetchRatios(urls: List<String>, concurrency: Int) {
        val resolved = prefetchEmojiRatios(context, imageLoader, urls, ratioStore, concurrency)
        var needsRelayout = false
        resolved.forEach { (url, ratio) ->
            if (queueRatio(url, ratio)) needsRelayout = true
        }
        if (needsRelayout) pendingRatioRevision++
    }

    LaunchedEffect(isActivePage, ratioStoreReady, categoryKey, searchText, savedEmojis, customGroups, customEmojisByShortcode, cellSize) {
        if (!isActivePage || !ratioStoreReady) return@LaunchedEffect
        val initialUrls = collectInitialUncachedUrls(
            savedEmojiNames = savedEmojis,
            customEmojisByShortcode = customEmojisByShortcode,
            customGroups = customGroups,
            knownRatios = ratioStore.snapshotAll(),
            limit = 24,
        )
        prefetchRatios(initialUrls, concurrency = 6)
    }

    val packedRows = remember(savedEmojis, customEmojisByShortcode, customGroups, cellSize, rowWidth, tileGap, density) {
        derivedStateOf {
            val ratios = appliedRatios
            fun tileWidth(emoji: CustomEmoji): Dp = with(density) {
                customEmojiTileWidth(ratios[emoji.pickerImageUrl()], cellSize, rowWidth).roundToPx().toDp()
            }
            PackedEmojiPickerRows(
                saved = packEmojiRows(savedEmojis, rowWidth, tileGap) { name ->
                    customEmojisByShortcode[name]?.let(::tileWidth) ?: cellSize
                },
                custom = customGroups.mapValues { (_, emojis) ->
                    packEmojiRows(emojis, rowWidth, tileGap, ::tileWidth)
                },
            )
        }
    }
    val (savedRows, customRowsByCategory) = packedRows.value
    var scrollAfterRepack by remember(packedRows, searchText, categoryKey) {
        mutableStateOf<Pair<Int, Int>?>(null)
    }

    LaunchedEffect(pendingRatioRevision, ratioStoreVersion, packedRows, searchText, categoryKey) {
        val refreshFromStore = appliedStoreVersion != ratioStoreVersion
        val gridChanged = classifiedCellSize != cellSize
        if (!refreshFromStore && !gridChanged && pendingRatios.isEmpty()) return@LaunchedEffect
        if (pendingRatios.isNotEmpty()) delay(120L)
        snapshotFlow { listState.isScrollInProgress }.first { !it }
        val previousRows = packedRows.value
        val firstIndex = listState.firstVisibleItemIndex
        val firstKey = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == firstIndex }?.key
        val scrollOffset = listState.firstVisibleItemScrollOffset
        val nextRatios = when {
            refreshFromStore -> ratioStore.snapshotAll()
            gridChanged -> appliedRatios + ratioStore.snapshotAll()
            else -> appliedRatios + pendingRatios
        }
        pendingRatios.clear()
        appliedStoreVersion = ratioStoreVersion
        classifiedCellSize = cellSize
        if (nextRatios == appliedRatios) return@LaunchedEffect
        appliedRatios = nextRatios
        val nextRows = packedRows.value
        val position = previousRows.positionAfterRepacking(firstKey, nextRows) ?: return@LaunchedEffect
        val names = if (position.category == null) nextRows.saved[position.rowIndex].items else null
        val custom = if (names != null) names.mapNotNull(customEmojisByShortcode::get)
            else nextRows.custom.getValue(checkNotNull(position.category))[position.rowIndex].items
        val rowMinHeight = when {
            custom.isEmpty() -> cellSize
            (names == null || custom.size == names.size) &&
                custom.all { isWideEmojiRatio(nextRatios[it.pickerImageUrl()], cellSize) } -> PICKER_MIN_TILE_SIZE
            else -> cellSize + 18.dp
        }
        // A previously taller row can shrink enough that the old offset would skip it.
        val maxOffset = with(density) { (rowMinHeight.roundToPx() - 1).coerceAtLeast(0) }
        scrollAfterRepack = (firstIndex + position.indexDelta) to scrollOffset.coerceAtMost(maxOffset)
    }

    LaunchedEffect(isActivePage, ratioStoreReady, savedRows, customRowsByCategory, customEmojisByShortcode, cellSize) {
        if (!isActivePage || !ratioStoreReady || (savedRows.isEmpty() && customRowsByCategory.isEmpty())) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.key }
            .distinctUntilChanged()
            .collectLatest { lastKey ->
                val known = ratioStore.snapshotAll()
                val nextUrls = collectLookaheadFromRowKey(
                    rowKey = lastKey,
                    savedRows = savedRows,
                    customEmojisByShortcode = customEmojisByShortcode,
                    customRowsByCategory = customRowsByCategory,
                    knownRatios = known,
                    limit = 24,
                )
                if (nextUrls.isEmpty()) return@collectLatest
                prefetchRatios(nextUrls, concurrency = 4)
            }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize()
            .let { if (isActivePage) it.testTag("reaction_emoji_list") else it }
            .drawWithContent {
                drawContent()
                val layout = listState.layoutInfo
                val visible = layout.visibleItemsInfo.size
                val total = layout.totalItemsCount
                if (visible > 0 && total > visible) {
                    val barWidth = 3.dp.toPx()
                    val barHeight = (size.height * visible / total).coerceAtLeast(24.dp.toPx())
                    val progress = listState.firstVisibleItemIndex.toFloat() / (total - visible).coerceAtLeast(1)
                    drawRoundRect(
                        color = scrollbarColor,
                        topLeft = Offset(size.width - barWidth, (size.height - barHeight) * progress.coerceIn(0f, 1f)),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2),
                    )
                }
            },
        state = listState,
    ) {
        if (savedRows.isNotEmpty()) {
            if (categoryKey == "all") item(key = "history-header") { ReactionCategory(stringResource(R.string.emoji_category_history)) }
            items(savedRows, key = { savedEmojiRowKey(it.startIndex) }) { row ->
                val wideOnlyRow = row.items.all { name ->
                    val emoji = customEmojisByShortcode[name]
                    emoji != null && isWideEmojiRatio(appliedRatios[emoji.pickerImageUrl()], cellSize)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(tileGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    row.items.forEach { name ->
                        standardReactions.firstOrNull { it.emoji == name }?.let { reaction ->
                            ReactionEmojiTile(reaction.emoji, cellSize,
                                onLongClick = { if (showFavorites) onRequestDeleteFavorite(name) else onRequestDeleteHistory(name) }) { onSelected(reaction.emoji) }
                        } ?: customEmojisByShortcode[name]?.let { emoji ->
                            val ratio = appliedRatios[emoji.pickerImageUrl()]
                            val isWide = isWideEmojiRatio(ratio, cellSize)
                            val tileWidth = customEmojiTileWidth(ratio, cellSize, rowWidth)
                            CustomReactionEmojiTile(emoji, tileWidth, cellSize, isWide, wideOnlyRow, ::recordResolvedRatio,
                                onLongClick = { if (showFavorites) onRequestDeleteFavorite(name) else onRequestDeleteHistory(name) }) { onSelected(emoji.shortcode) }
                        } ?: Box(Modifier.size(cellSize).combinedClickable(
                            onClick = { onSelected(name) },
                            onLongClick = { if (showFavorites) onRequestDeleteFavorite(name) else onRequestDeleteHistory(name) }),
                            contentAlignment = Alignment.Center) {
                            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        standardGroups.forEach { (category, emojis) ->
            if (categoryKey == "all") item(key = "standard-$category") { ReactionCategory(standardCategories.first { it.key == "standard:$category" }.label) }
            items(emojis.chunked(columns), key = { "standard-${it.first().emoji}" }) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(tileGap)) {
                    row.forEach { reaction ->
                        ReactionEmojiTile(reaction.emoji, cellSize,
                            onLongClick = { onOpenPreview(reaction.emoji) }) { onSelected(reaction.emoji) }
                    }
                }
            }
        }
        if (data.loading && showCustomLoading) item(key = "loading") {
            Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.Center) {
                AppLoadingIndicator(size = 28.dp, strokeWidth = 2.5.dp, wavelength = 10.dp)
            }
        }
        if (showCustomLoading) data.loadError?.let { message -> item(key = "error") { Text(stringResource(message), Modifier.padding(12.dp)) } }
        customRowsByCategory.forEach { (category, rows) ->
            if (categoryKey == "all") item(key = customEmojiHeaderKey(category)) { ReactionCategory(stringResource(R.string.emoji_category_custom, category)) }
            items(rows, key = { customEmojiRowKey(category, it.startIndex) }) { row ->
                val wideOnlyRow = row.items.all { emoji ->
                    isWideEmojiRatio(appliedRatios[emoji.pickerImageUrl()], cellSize)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(tileGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    row.items.forEach { emoji ->
                        val ratio = appliedRatios[emoji.pickerImageUrl()]
                        val isWide = isWideEmojiRatio(ratio, cellSize)
                        val tileWidth = customEmojiTileWidth(ratio, cellSize, rowWidth)
                        CustomReactionEmojiTile(emoji, tileWidth, cellSize, isWide, wideOnlyRow, ::recordResolvedRatio,
                            onLongClick = { onOpenPreview(emoji.shortcode) }) { onSelected(emoji.shortcode) }
                    }
                }
            }
        }
        if (showHistory && data.historyError != null) item(key = "history-error") {
            Column {
                Text(stringResource(data.historyError), Modifier.padding(12.dp))
                TextButton(onClick = actions.retryHistory, enabled = !data.historySaving) { Text(stringResource(R.string.action_retry)) }
            }
        }
        if (showHistory && !data.historyLoaded && data.historyError == null) item(key = "history-loading") {
            Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                AppLoadingIndicator(size = 28.dp, strokeWidth = 2.5.dp, wavelength = 10.dp)
            }
        }
        if (showFavorites && !data.favoritesLoaded && data.favoritesError == null) item(key = "favorites-loading") {
            Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                AppLoadingIndicator(size = 28.dp, strokeWidth = 2.5.dp, wavelength = 10.dp)
            }
        }
        if (showFavorites && data.favoritesError != null) item(key = "favorites-error") {
            Column {
                Text(stringResource(data.favoritesError), Modifier.padding(12.dp))
                TextButton(onClick = { actions.retryFavorites() }) { Text(stringResource(R.string.action_retry)) }
            }
        }
        if (!(data.loading && showCustomLoading) && (!showFavorites || data.favoritesLoaded) &&
            (!showHistory || (data.historyLoaded && data.historyError == null)) &&
            standardGroups.isEmpty() && customGroups.isEmpty() && savedEmojis.isEmpty() &&
            (!showFavorites || data.favoritesError == null)) {
            item(key = "empty") {
                Text(
                    text = stringResource(when {
                        categoryKey == "history" && query.isBlank() -> R.string.emoji_history_empty
                        showFavorites && query.isBlank() -> R.string.emoji_favourites_empty
                        else -> R.string.emoji_search_empty
                    }),
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
    scrollAfterRepack?.let { (index, offset) ->
        SideEffect {
            // This request applies to one measure, so issue it after the rows are applied.
            if (!listState.isScrollInProgress) listState.requestScrollToItem(index, offset)
            scrollAfterRepack = null
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun ReactionEmojiTile(emoji: String, cellSize: androidx.compose.ui.unit.Dp,
    onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    Box(Modifier.size(cellSize).combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center) {
        Text(emoji, fontSize = 24.sp)
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun CustomReactionEmojiTile(
    emoji: CustomEmoji,
    tileWidth: Dp,
    cellHeight: Dp,
    isWide: Boolean,
    wideOnlyRow: Boolean,
    onRatioResolved: (String, Float) -> Unit,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val url = emoji.pickerImageUrl()
    val request = remember(context, url) {
        if (url.isBlank()) null else buildPickerEmojiImageRequest(context, url)
    }
    val placeholderColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val placeholder = remember(placeholderColor) { ColorPainter(placeholderColor) }
    val horizontalPadding = if (isWide) PICKER_WIDE_EMOJI_HORIZONTAL_PADDING else 4.dp
    val imageHeight = if (isWide) PICKER_WIDE_EMOJI_IMAGE_HEIGHT else (cellHeight - 4.dp).coerceAtLeast(0.dp)
    val imageWidth = (tileWidth - horizontalPadding).coerceAtLeast(0.dp)
    val minHeight = if (wideOnlyRow) PICKER_MIN_TILE_SIZE else cellHeight + 18.dp
    Box(
        Modifier.width(tileWidth).heightIn(min = minHeight)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(vertical = if (wideOnlyRow) 4.dp else 0.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AsyncImage(
                model = request,
                contentDescription = ":${emoji.shortcode}:",
                placeholder = placeholder,
                onSuccess = { result ->
                    val image = result.result.image
                    if (url.isNotBlank() && image.width > 0 && image.height > 0) {
                        onRatioResolved(url, image.width.toFloat() / image.height)
                    }
                },
                modifier = Modifier.width(imageWidth).height(imageHeight),
                contentScale = ContentScale.Fit,
            )
            Text(
                emoji.shortcode,
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.widthIn(max = tileWidth),
            )
        }
    }
}

@Composable
private fun ReactionCategory(title: String) {
    Text(
        title,
        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
