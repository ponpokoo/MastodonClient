package io.github.ponpokoo.mastodonclient.feature.emoji

import android.content.Context
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Scale
import io.github.ponpokoo.mastodonclient.core.image.EmojiRatioStore
import io.github.ponpokoo.mastodonclient.domain.model.CustomEmoji
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal const val PICKER_EMOJI_DECODE_MAX_WIDTH = 1024
internal const val PICKER_EMOJI_DECODE_MAX_HEIGHT = 128
internal val PICKER_WIDE_EMOJI_IMAGE_HEIGHT = 24.dp
internal val PICKER_WIDE_EMOJI_HORIZONTAL_PADDING = 8.dp
internal val PICKER_MIN_TILE_SIZE = 48.dp
internal val PICKER_GRID_HORIZONTAL_PADDING = 16.dp

internal data class PackedEmojiRow<T>(
    val startIndex: Int,
    val items: List<T>,
)

internal data class EmojiPickerGrid(val columns: Int, val cellSize: Dp, val rowWidth: Dp, val gap: Dp)

internal fun Density.emojiPickerGrid(sheetWidthPx: Int): EmojiPickerGrid {
    val rowWidth = (sheetWidthPx - 2 * PICKER_GRID_HORIZONTAL_PADDING.roundToPx()).coerceAtLeast(0)
    val gap = 2.dp.roundToPx()
    val columns = ((rowWidth + gap) / (PICKER_MIN_TILE_SIZE.roundToPx() + gap)).coerceAtLeast(1)
    val cellSize = (rowWidth - gap * (columns - 1)) / columns
    return EmojiPickerGrid(columns, cellSize.toDp(), rowWidth.toDp(), gap.toDp())
}

private const val SAVED_ROW_PREFIX = "saved-row:"
private const val CUSTOM_ROW_PREFIX = "custom-row:"

internal fun savedEmojiRowKey(startIndex: Int) = "$SAVED_ROW_PREFIX$startIndex"
internal fun customEmojiRowKey(category: String, startIndex: Int) = "$CUSTOM_ROW_PREFIX$category:$startIndex"
internal fun customEmojiHeaderKey(category: String) = "custom-header:$category"

private data class EmojiPickerRowKey(val category: String?, val startIndex: Int)

private fun emojiPickerRowKey(key: Any?): EmojiPickerRowKey? {
    val value = key as? String ?: return null
    if (value.startsWith(SAVED_ROW_PREFIX)) {
        val start = value.removePrefix(SAVED_ROW_PREFIX).toIntOrNull() ?: return null
        return EmojiPickerRowKey(null, start)
    }
    if (!value.startsWith(CUSTOM_ROW_PREFIX)) return null
    val separator = value.lastIndexOf(':')
    if (separator < CUSTOM_ROW_PREFIX.length) return null
    val start = value.substring(separator + 1).toIntOrNull() ?: return null
    return EmojiPickerRowKey(value.substring(CUSTOM_ROW_PREFIX.length, separator), start)
}

internal data class PackedEmojiPickerRows(
    val saved: List<PackedEmojiRow<String>>,
    val custom: Map<String, List<PackedEmojiRow<CustomEmoji>>>,
) {
    /** Index change for the row containing the previously visible row's first emoji. */
    fun positionAfterRepacking(rowKey: Any?, repacked: PackedEmojiPickerRows): RepackedEmojiRow? {
        val (category, startIndex) = emojiPickerRowKey(rowKey) ?: return null
        if (category == null) {
            val (oldIndex, newIndex) = saved.anchorRowIndices(repacked.saved, startIndex) { it } ?: return null
            return RepackedEmojiRow(newIndex - oldIndex, category, newIndex)
        }
        val before = custom[category] ?: return null
        val after = repacked.custom[category] ?: return null
        val (oldIndex, newIndex) = before.anchorRowIndices(after, startIndex) { it.shortcode } ?: return null
        val oldRowsAbove = saved.size + custom.entries.takeWhile { it.key != category }.sumOf { it.value.size }
        val newRowsAbove = repacked.saved.size + repacked.custom.entries.takeWhile { it.key != category }.sumOf { it.value.size }
        return RepackedEmojiRow(newRowsAbove - oldRowsAbove + newIndex - oldIndex, category, newIndex)
    }
}

internal data class RepackedEmojiRow(val indexDelta: Int, val category: String?, val rowIndex: Int)

private fun <T> List<PackedEmojiRow<T>>.anchorRowIndices(
    repacked: List<PackedEmojiRow<T>>,
    startIndex: Int,
    nameOf: (T) -> String,
): Pair<Int, Int>? {
    val oldIndex = binarySearchBy(startIndex) { it.startIndex }
    if (oldIndex < 0) return null
    val anchor = nameOf(this[oldIndex].items.first())
    // The source order stays the same during a ratio update. Prefer the row covering the old index.
    val insertion = repacked.binarySearchBy(startIndex) { it.startIndex }
    val newIndex = if (insertion >= 0) insertion else -insertion - 2
    val newRow = repacked.getOrNull(newIndex) ?: return null
    return (oldIndex to newIndex).takeIf { newRow.items.any { nameOf(it) == anchor } }
}

internal fun CustomEmoji.pickerImageUrl(): String = staticUrl.ifBlank { url }
internal fun CustomEmoji.previewImageUrl(): String = url.ifBlank { staticUrl }

internal fun buildPickerEmojiImageRequest(context: Context, url: String): ImageRequest =
    ImageRequest.Builder(context)
        .data(url)
        .size(PICKER_EMOJI_DECODE_MAX_WIDTH, PICKER_EMOJI_DECODE_MAX_HEIGHT)
        .scale(Scale.FIT)
        .build()

/**
 * Switch to timeline-height (24.dp) wide layout only once fitting inside the square cell
 * would shrink the image below 24.dp, keeping rendered size continuous across aspect ratios.
 */
internal fun isWideEmojiRatio(ratio: Float?, cellSize: Dp): Boolean {
    if (ratio == null || !ratio.isFinite() || ratio <= 0f) return false
    val squareImageSize = (cellSize - 4.dp).coerceAtLeast(0.dp)
    if (squareImageSize <= 0.dp) return false
    return PICKER_WIDE_EMOJI_IMAGE_HEIGHT * ratio > squareImageSize
}

/**
 * Square, nearly-square, and tall emojis keep the single-column width so touch targets stay large
 * and minor ratio differences do not churn row wrapping. Wide emojis render at timeline height
 * (24.dp) and expand up to the full row width.
 */
internal fun customEmojiTileWidth(
    ratio: Float?,
    cellSize: Dp,
    maxRowWidth: Dp,
): Dp {
    val safeCell = cellSize.coerceAtLeast(0.dp)
    val safeMax = maxRowWidth.coerceAtLeast(safeCell)
    if (!isWideEmojiRatio(ratio, safeCell)) return safeCell
    val naturalWidth = PICKER_WIDE_EMOJI_IMAGE_HEIGHT * ratio!! + PICKER_WIDE_EMOJI_HORIZONTAL_PADDING
    return naturalWidth.coerceIn(safeCell, safeMax)
}

internal fun <T> packEmojiRows(
    items: List<T>,
    maxRowWidth: Dp,
    gap: Dp,
    widthOf: (T) -> Dp,
): List<PackedEmojiRow<T>> {
    if (items.isEmpty()) return emptyList()
    val safeMaxWidth = maxRowWidth.coerceAtLeast(0.dp)
    val safeGap = gap.coerceAtLeast(0.dp)
    // Allow tiny floating-point rounding slack so N * cellSize + (N - 1) * gap fits in maxRowWidth.
    val limit = safeMaxWidth + 0.05.dp
    val rows = ArrayList<PackedEmojiRow<T>>()
    var currentItems = ArrayList<T>()
    var currentStart = 0
    var usedWidth = 0.dp

    items.forEachIndexed { index, item ->
        val itemWidth = widthOf(item).coerceAtLeast(0.dp)
        if (currentItems.isEmpty()) {
            currentStart = index
            currentItems.add(item)
            usedWidth = itemWidth
        } else if (usedWidth + safeGap + itemWidth <= limit) {
            currentItems.add(item)
            usedWidth += safeGap + itemWidth
        } else {
            rows.add(PackedEmojiRow(currentStart, currentItems))
            currentItems = ArrayList<T>().apply { add(item) }
            currentStart = index
            usedWidth = itemWidth
        }
    }
    if (currentItems.isNotEmpty()) {
        rows.add(PackedEmojiRow(currentStart, currentItems))
    }
    return rows
}

/**
 * Collect distinct uncached custom-emoji URLs from the start of the active section(s),
 * preserving visual order so initial prefetch resolves the viewport first.
 */
internal fun collectInitialUncachedUrls(
    savedEmojiNames: List<String>,
    customEmojisByShortcode: Map<String, CustomEmoji>,
    customGroups: Map<String, List<CustomEmoji>>,
    knownRatios: Map<String, Float>,
    limit: Int,
): List<String> {
    if (limit <= 0) return emptyList()
    val result = LinkedHashSet<String>(limit)
    fun offer(url: String): Boolean {
        if (url.isBlank() || url in knownRatios) return false
        result.add(url)
        return result.size >= limit
    }
    for (name in savedEmojiNames) {
        val url = customEmojisByShortcode[name]?.pickerImageUrl() ?: continue
        if (offer(url)) return result.toList()
    }
    for (group in customGroups.values) {
        for (emoji in group) {
            if (offer(emoji.pickerImageUrl())) return result.toList()
        }
    }
    return result.toList()
}

/**
 * Resolve upcoming uncached URLs directly from the visible LazyColumn row key without
 * pre-flattening thousands of emojis on the UI thread when the sheet opens.
 */
internal fun collectLookaheadFromRowKey(
    rowKey: Any?,
    savedRows: List<PackedEmojiRow<String>>,
    customEmojisByShortcode: Map<String, CustomEmoji>,
    customRowsByCategory: Map<String, List<PackedEmojiRow<CustomEmoji>>>,
    knownRatios: Map<String, Float>,
    limit: Int,
): List<String> {
    val (category, start) = emojiPickerRowKey(rowKey) ?: return emptyList()
    if (limit <= 0) return emptyList()
    val result = LinkedHashSet<String>(limit)
    fun offer(url: String): Boolean {
        if (url.isBlank() || url in knownRatios) return false
        result.add(url)
        return result.size >= limit
    }

    if (category == null) {
        val rowIndex = savedRows.binarySearchBy(start) { it.startIndex }
        if (rowIndex < 0) return emptyList()
        for (i in (rowIndex + 1) until savedRows.size) {
            for (name in savedRows[i].items) {
                val url = customEmojisByShortcode[name]?.pickerImageUrl() ?: continue
                if (offer(url)) return result.toList()
            }
        }
        for (rows in customRowsByCategory.values) {
            for (row in rows) {
                for (emoji in row.items) {
                    if (offer(emoji.pickerImageUrl())) return result.toList()
                }
            }
        }
        return result.toList()
    }

    var started = false
    for ((group, rows) in customRowsByCategory) {
        val firstNextRow = if (started) 0 else {
            if (group != category) continue
            val rowIndex = rows.binarySearchBy(start) { it.startIndex }
            if (rowIndex < 0) return emptyList()
            started = true
            rowIndex + 1
        }
        for (i in firstNextRow until rows.size) {
            for (emoji in rows[i].items) {
                if (offer(emoji.pickerImageUrl())) return result.toList()
            }
        }
    }
    return result.toList()
}

internal suspend fun prefetchEmojiRatios(
    context: Context,
    imageLoader: ImageLoader,
    urls: List<String>,
    ratioStore: EmojiRatioStore,
    concurrency: Int = 6,
): Map<String, Float> {
    if (urls.isEmpty()) return emptyMap()
    val semaphore = Semaphore(concurrency.coerceAtLeast(1))
    return coroutineScope {
        urls.map { url ->
            async {
                ratioStore.get(url)?.let { return@async url to it }
                semaphore.withPermit {
                    val result = runCatching {
                        imageLoader.execute(buildPickerEmojiImageRequest(context, url))
                    }.getOrNull() as? SuccessResult ?: return@withPermit null
                    val image = result.image
                    if (image.width > 0 && image.height > 0) {
                        val ratio = image.width.toFloat() / image.height
                        ratioStore.put(url, ratio)
                        url to ratio
                    } else {
                        null
                    }
                }
            }
        }.awaitAll().filterNotNull().toMap()
    }
}
