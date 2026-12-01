package io.github.ponpokoo.mastodonclient.feature.emoji

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.domain.model.CustomEmoji
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiPickerLayoutTest {
    @Test fun squareTallAndSlightlyWideEmojisKeepSingleColumnWidth() {
        val cell = 44.dp // squareImageSize = 40.dp; threshold ratio = 40 / 24 = 1.666...
        val rowWidth = 360.dp
        assertEquals(cell, customEmojiTileWidth(null, cell, rowWidth))
        assertEquals(cell, customEmojiTileWidth(Float.NaN, cell, rowWidth))
        assertEquals(cell, customEmojiTileWidth(0.4f, cell, rowWidth))
        assertEquals(cell, customEmojiTileWidth(1.0f, cell, rowWidth))
        assertEquals(cell, customEmojiTileWidth(1.6f, cell, rowWidth))
    }

    @Test fun wideEmojisExpandAtTimelineHeightAndClampToFullRowWidth() {
        val cell = 44.dp
        val rowWidth = 360.dp
        // 24 * 3 + 8 = 80.dp
        assertEquals(80f, customEmojiTileWidth(3.0f, cell, rowWidth).value, 0.01f)
        // Very wide ratio clamps to full row width.
        assertEquals(360f, customEmojiTileWidth(18.0f, cell, rowWidth).value, 0.01f)
    }

    @Test fun squareRowsUseTheMostColumnsThatFitWithoutOverlappingTouchTargets() {
        for (scale in listOf(1f, 1.5f, 2.625f, 3f)) with(Density(scale)) {
            for (sheetWidth in listOf(320, 359, 360, 392, 412, 480, 640)) {
                val (columns, cell, rowWidth, gap) = emojiPickerGrid(sheetWidth.dp.roundToPx())
                val minCell = PICKER_MIN_TILE_SIZE.roundToPx()
                val gapPx = gap.roundToPx()
                assertTrue(cell.roundToPx() >= minCell)
                assertTrue(columns * cell.roundToPx() + (columns - 1) * gapPx <= rowWidth.roundToPx())
                assertTrue((columns + 1) * minCell + columns * gapPx > rowWidth.roundToPx())
                val names = (0 until columns * 2).toList()
                assertEquals(names.chunked(columns), packEmojiRows(names, rowWidth, gap) { cell }.map { it.items })
            }
        }
    }

    @Test fun mixedSquareAndWideEmojisWrapWithoutOverflowingRowWidth() {
        val gap = 2.dp
        val rowWidth = 328.dp // 360dp sheet - 32dp padding
        val cellSize = ((rowWidth - gap * 7) / 8)
        val ratios = listOf(1.0f, 5.0f, 1.0f, 3.0f, 16.0f, 1.0f)
        val rows = packEmojiRows(ratios, rowWidth, gap) { ratio ->
            customEmojiTileWidth(ratio, cellSize, rowWidth)
        }
        assertTrue(rows.size >= 3)
        // Full-width emoji occupies its own row.
        assertTrue(rows.any { it.items == listOf(16.0f) })
        // Every row stays within rowWidth.
        rows.forEach { row ->
            val total = row.items.fold(0f) { acc, r ->
                acc + customEmojiTileWidth(r, cellSize, rowWidth).value
            } + gap.value * (row.items.size - 1)
            assertTrue("Row overflowed: $total > ${rowWidth.value}", total <= rowWidth.value + 0.05f)
        }
        // Flattening preserves original order and every element.
        assertEquals(ratios, rows.flatMap { it.items })
    }

    @Test fun pickerUsesStaticUrlAndPreviewUsesOriginalAnimatedUrl() {
        val animated = CustomEmoji("party", "https://e.test/party.gif", "https://e.test/party_static.png", "cat")
        val staticOnly = CustomEmoji("still", "", "https://e.test/still_static.png", "cat")
        val urlOnly = CustomEmoji("raw", "https://e.test/raw.gif", "", "cat")
        assertEquals("https://e.test/party_static.png", animated.pickerImageUrl())
        assertEquals("https://e.test/party.gif", animated.previewImageUrl())
        assertEquals("https://e.test/still_static.png", staticOnly.pickerImageUrl())
        assertEquals("https://e.test/still_static.png", staticOnly.previewImageUrl())
        assertEquals("https://e.test/raw.gif", urlOnly.pickerImageUrl())
        assertEquals("https://e.test/raw.gif", urlOnly.previewImageUrl())
    }

    @Test fun initialAndLookaheadPrefetchRespectOrderDeduplicationAndKnownCache() {
        val e1 = CustomEmoji("e1", "https://e.test/1.gif", "https://e.test/1s.png", "cat")
        val e2 = CustomEmoji("e2", "https://e.test/2.gif", "", "cat")
        val e3 = CustomEmoji("e3", "", "", "cat")
        val e4 = CustomEmoji("e4", "https://e.test/4.gif", "https://e.test/4s.png", "cat")
        val byCode = listOf(e1, e2, e3, e4).associateBy { it.shortcode }

        val initial = collectInitialUncachedUrls(
            savedEmojiNames = listOf("👍", "e2", "e1"),
            customEmojisByShortcode = byCode,
            customGroups = mapOf("cat" to listOf(e1, e2, e3, e4)),
            knownRatios = mapOf("https://e.test/1s.png" to 1.0f),
            limit = 10,
        )
        assertEquals(listOf("https://e.test/2.gif", "https://e.test/4s.png"), initial)

        val e5 = CustomEmoji("e5", "https://e.test/5.gif", "https://e.test/5s.png", "cat2")
        val lookahead = collectLookaheadFromRowKey(
            rowKey = customEmojiRowKey("cat", 0),
            savedRows = emptyList(),
            customEmojisByShortcode = byCode,
            customRowsByCategory = linkedMapOf(
                "cat" to listOf(
                    PackedEmojiRow(0, listOf(e1, e2)),
                    PackedEmojiRow(2, listOf(e3, e4)),
                ),
                "cat2" to listOf(
                    PackedEmojiRow(0, listOf(e5)),
                ),
            ),
            knownRatios = mapOf("https://e.test/4s.png" to 2.0f),
            limit = 2,
        )
        assertEquals(listOf("https://e.test/5s.png"), lookahead)
    }

    @Test fun categoryNamesCannotMakeHeadersShareKeysWithCustomRows() {
        assertTrue(customEmojiHeaderKey("foo-0") != customEmojiRowKey("header-foo", 0))
        assertTrue(customEmojiHeaderKey("custom-row:group:0") != customEmojiRowKey("group", 0))
    }

    @Test fun repackingFindsTheNewRowContainingTheVisibleEmojiAndCountsRowsAboveIt() {
        val width = 198.dp
        val gap = 2.dp
        val cell = 48.dp
        val saved = listOf("wide", "👍", "😊", "✨")
        val custom = (0 until 16).map { CustomEmoji("emoji_$it", "", "") }
        val category = "custom:emojis-2026"
        val previous = PackedEmojiPickerRows(
            saved = packEmojiRows(saved, width, gap) { cell },
            custom = mapOf(category to packEmojiRows(custom, width, gap) { cell }),
        )
        val repacked = PackedEmojiPickerRows(
            saved = packEmojiRows(saved, width, gap) { if (it == "wide") width else cell },
            custom = mapOf(category to packEmojiRows(custom, width, gap) {
                if (it.shortcode in listOf("emoji_0", "emoji_1")) width else cell
            }),
        )

        val anchor = checkNotNull(previous.positionAfterRepacking(customEmojiRowKey(category, 8), repacked))
        assertEquals(2, anchor.indexDelta)
        assertTrue(repacked.custom.getValue(category)[anchor.rowIndex].items.any { it.shortcode == "emoji_8" })
        assertEquals(null, previous.positionAfterRepacking(customEmojiHeaderKey(category), repacked))
    }
}
