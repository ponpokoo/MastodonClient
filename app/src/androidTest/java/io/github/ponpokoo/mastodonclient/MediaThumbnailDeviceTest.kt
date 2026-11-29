package io.github.ponpokoo.mastodonclient

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.intercept.Interceptor
import io.github.ponpokoo.mastodonclient.core.preferences.ThumbnailSize
import io.github.ponpokoo.mastodonclient.core.preferences.ThemeMode
import io.github.ponpokoo.mastodonclient.core.preferences.TimelineDisplayPreferences
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.domain.model.PreviewCard
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.feature.status.StatusCard
import io.github.ponpokoo.mastodonclient.feature.status.StatusActions
import io.github.ponpokoo.mastodonclient.feature.status.StatusDisplayPreferences
import io.github.ponpokoo.mastodonclient.feature.media.MediaViewerScreen
import io.github.ponpokoo.mastodonclient.ui.theme.MastodonClientTheme
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MediaThumbnailDeviceTest {
    @get:Rule val rule = createComposeRule()
    private val files = mutableListOf<File>()

    @After fun cleanup() { files.forEach { it.delete() } }

    @Test
    fun overflowOpensFirstHiddenImageAndPassesAllAttachments() {
        val url = image(400, 300)
        val media = (1..8).map { attachment(url).copy(id = "image-$it", aspectRatio = 4f / 3f) }
        val current = mutableStateOf(status(media.take(4)))
        val size = mutableStateOf(ThumbnailSize.Standard)
        val detail = mutableStateOf(false)
        val opened = AtomicReference<Pair<List<MediaAttachment>, Int>>()
        rule.setContent {
            MaterialTheme {
                Column(Modifier.width(360.dp).verticalScroll(rememberScrollState())) {
                    StatusCard(current.value, onStatusClick = null, onUnavailableAction = {},
                        onMediaClick = { items, index -> opened.set(items to index) },
                        fullWidthContent = detail.value,
                        preferences = StatusDisplayPreferences(timelineDisplay = TimelineDisplayPreferences(thumbnailSize = size.value)))
                }
            }
        }
        for (thumbnailSize in ThumbnailSize.entries) {
            for (isDetail in listOf(false, true)) {
                for (count in listOf(4, 5, 8)) {
                    rule.runOnIdle {
                        size.value = thumbnailSize
                        detail.value = isDetail
                        current.value = status(media.take(count))
                    }
                    val thumbnails = rule.onAllNodesWithTag("media_attachment")
                    assertEquals(4, thumbnails.fetchSemanticsNodes().size)
                    if (count > 4) rule.onNodeWithText(appQuantityString(R.plurals.post_remaining_images_badge, count - 4, count - 4)).assertExists()
                    else rule.onNodeWithText(appQuantityString(R.plurals.post_remaining_images_badge, 1, 1)).assertDoesNotExist()
                    for (index in 0..3) {
                        thumbnails[index].performScrollTo().performClick()
                        rule.runOnIdle {
                            assertEquals(media.take(count), opened.get().first)
                            assertEquals(if (index == 3 && count > 4) 4 else index, opened.get().second)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun sensitiveOverflowStaysHiddenAndViewerCanReachEveryImage() {
        val url = image(400, 300)
        val media = (1..8).map { attachment(url).copy(id = "image-$it", aspectRatio = 4f / 3f) }
        val opened = mutableStateOf<Pair<List<MediaAttachment>, Int>?>(null)
        rule.setContent {
            MaterialTheme {
                val selection = opened.value
                if (selection != null) {
                    MediaViewerScreen(selection.first, selection.second, { opened.value = null })
                } else {
                    Column(Modifier.width(360.dp).verticalScroll(rememberScrollState())) {
                        StatusCard(status(media).copy(sensitive = true), onStatusClick = null,
                            onUnavailableAction = {}, onMediaClick = { items, index -> opened.value = items to index })
                    }
                }
            }
        }
        val badge4 = appQuantityString(R.plurals.post_remaining_images_badge, 4, 4)
        val hideMedia = appString(R.string.post_hide_media)
        rule.onNodeWithText(badge4).assertDoesNotExist()
        rule.onNodeWithTag("media_attachment").assertDoesNotExist()
        rule.onNodeWithText(appString(R.string.post_reveal_sensitive_media)).performClick()
        rule.onNodeWithText(hideMedia).performClick()
        rule.onNodeWithText(badge4).assertDoesNotExist()
        rule.onNodeWithText(appString(R.string.post_reveal_sensitive_media)).performClick()
        rule.onNodeWithText(badge4).performScrollTo().performClick()
        rule.onNodeWithText("5 / 8").assertExists()
        repeat(3) { rule.onNodeWithTag("media_viewer").performTouchInput { swipeLeft() } }
        rule.onNodeWithText("8 / 8").assertExists()
        repeat(7) { rule.onNodeWithTag("media_viewer").performTouchInput { swipeRight() } }
        rule.onNodeWithText("1 / 8").assertExists()
        rule.onNodeWithContentDescription(appString(R.string.action_close)).performClick()
        rule.onNodeWithTag("media_viewer").assertDoesNotExist()
    }

    @Test
    fun hiddenMediaKeepsRevealedFootprintAcrossThumbnailSizesAndLayouts() {
        val portrait = attachment(image(120, 600)).copy(aspectRatio = .2f)
        val landscape = attachment(image(600, 120)).copy(aspectRatio = 5f)
        val square = attachment(image(200, 200)).copy(aspectRatio = 1f)
        val current = mutableStateOf(status(listOf(portrait)).copy(sensitive = true))
        val size = mutableStateOf(ThumbnailSize.Standard)
        val detail = mutableStateOf(false)
        rule.setContent {
            MaterialTheme {
                Column(Modifier.width(360.dp).verticalScroll(rememberScrollState())) {
                    StatusCard(current.value, onStatusClick = null, onUnavailableAction = {},
                        fullWidthContent = detail.value,
                        preferences = StatusDisplayPreferences(timelineDisplay = TimelineDisplayPreferences(thumbnailSize = size.value)))
                }
            }
        }
        for (thumbnailSize in ThumbnailSize.entries) {
            for (isDetail in listOf(false, true)) {
                for ((index, media) in listOf(listOf(portrait), listOf(landscape), listOf(portrait, landscape, square)).withIndex()) {
                    rule.runOnIdle {
                        size.value = thumbnailSize
                        detail.value = isDetail
                        current.value = status(media).copy(
                            sensitive = true, statusId = "$thumbnailSize-$isDetail-$index")
                    }
                    val reveal = rule.onNodeWithText(appString(R.string.post_reveal_sensitive_media))
                    val hidden = reveal.getUnclippedBoundsInRoot()
                    val hiddenWidth = (hidden.right - hidden.left).value
                    val hiddenHeight = (hidden.bottom - hidden.top).value
                    rule.onNodeWithTag("media_attachment").assertDoesNotExist()
                    reveal.performClick()
                    val frames = rule.onAllNodesWithTag("media_attachment").fetchSemanticsNodes()
                        .map { it.boundsInRoot }
                    val width = frames.maxOf { it.right } - frames.minOf { it.left }
                    val height = frames.maxOf { it.bottom } - frames.minOf { it.top }
                    assertEquals(hiddenWidth * rule.density.density, width, 2f)
                    assertEquals(hiddenHeight * rule.density.density, height, 2f)
                    rule.onNodeWithText(appString(R.string.post_hide_media)).performClick()
                    val refolded = reveal.getUnclippedBoundsInRoot()
                    assertEquals(hiddenWidth, (refolded.right - refolded.left).value, 1f)
                    assertEquals(hiddenHeight, (refolded.bottom - refolded.top).value, 1f)
                }
            }
        }
    }

    @Test
    fun refoldingMediaWithoutMetadataKeepsDecodedDimensions() {
        val mediaByMetadata = listOf(null, 0f, Float.NaN).map { ratio ->
            attachment(image(600, 120)).copy(aspectRatio = ratio)
        }
        val current = mutableStateOf(status(listOf(mediaByMetadata.first())).copy(sensitive = true))
        rule.setContent {
            MaterialTheme {
                Box(Modifier.width(360.dp)) {
                    StatusCard(current.value, onStatusClick = null, onUnavailableAction = {})
                }
            }
        }
        val reveal = rule.onNodeWithText(appString(R.string.post_reveal_sensitive_media))
        for ((index, media) in mediaByMetadata.withIndex()) {
            rule.runOnIdle { current.value = status(listOf(media)).copy(sensitive = true, statusId = "unknown-$index") }
            val initial = reveal.getUnclippedBoundsInRoot()
            // Missing or invalid dimensions retain the old full-width, 144 dp placeholder.
            assertEquals(144f, (initial.bottom - initial.top).value, 1f)
            reveal.performClick()
            val thumbnail = rule.onNodeWithTag("media_attachment")
            waitForRatio(thumbnail, 5f)
            val decoded = thumbnail.getUnclippedBoundsInRoot()
            assertEquals((initial.right - initial.left).value, (decoded.right - decoded.left).value, 1f)
            rule.onNodeWithText(appString(R.string.post_hide_media)).performClick()
            val refolded = reveal.getUnclippedBoundsInRoot()
            assertEquals((decoded.right - decoded.left).value, (refolded.right - refolded.left).value, 1f)
            assertEquals((decoded.bottom - decoded.top).value, (refolded.bottom - refolded.top).value, 1f)
        }
    }

    @Test
    fun sensitiveMediaOverlayHidesWithoutOpeningMediaOrPost() {
        val media = listOf(attachment(image(400, 300)), attachment(image(400, 300)).copy(id = "second"))
        val openedMedia = AtomicInteger()
        val openedPost = AtomicInteger()
        rule.setContent {
            MaterialTheme {
                Box(Modifier.width(360.dp)) {
                    StatusCard(
                        status(media).copy(sensitive = true),
                        onStatusClick = { openedPost.incrementAndGet() },
                        onMediaClick = { _, _ -> openedMedia.incrementAndGet() },
                        onUnavailableAction = {},
                    )
                }
            }
        }
        rule.onNodeWithText(appString(R.string.post_reveal_sensitive_media)).performClick()
        val thumbnails = rule.onAllNodesWithTag("media_attachment")
        val lastThumbnail = thumbnails[1]
        val hide = rule.onNodeWithText(appString(R.string.post_hide_media))
        val imageBounds = lastThumbnail.getUnclippedBoundsInRoot()
        val buttonBounds = hide.getUnclippedBoundsInRoot()
        assertTrue(imageBounds.top <= buttonBounds.top && imageBounds.bottom >= buttonBounds.bottom)
        assertTrue(imageBounds.left <= buttonBounds.left && imageBounds.right >= buttonBounds.right)
        // The transparent edge outside the compact background must still hide the
        // media rather than opening the clickable thumbnail underneath it.
        hide.performTouchInput { click(Offset(center.x, 1f)) }
        rule.onNodeWithText(appString(R.string.post_reveal_sensitive_media)).assertExists()
        assertEquals(0, openedMedia.get())
        assertEquals(0, openedPost.get())
        rule.onNodeWithText(appString(R.string.post_reveal_sensitive_media)).performClick()
        thumbnails[0].performTouchInput { click() }
        assertEquals(1, openedMedia.get())
        assertEquals(0, openedPost.get())
    }

    @Test
    fun standardSingleImageCropsPortraitAndFitsLandscapeWithoutMetadata() {
        val portrait = image(120, 600)
        val landscape = image(600, 120)
        val media = mutableStateOf(attachment(portrait))
        val size = mutableStateOf(ThumbnailSize.Compact)
        val opened = AtomicReference<Pair<List<MediaAttachment>, Int>>()
        rule.setContent {
            MaterialTheme {
                Box(Modifier.width(360.dp)) {
                    StatusCard(status(listOf(media.value)).copy(previewCard = PreviewCard(
                        "https://example.com", "Width reference", "", "link", "", null, null)),
                        onStatusClick = null, onUnavailableAction = {},
                        preferences = StatusDisplayPreferences(timelineDisplay = TimelineDisplayPreferences(thumbnailSize = size.value)),
                        onMediaClick = { items, index -> opened.set(items to index) })
                }
            }
        }
        val node = rule.onNodeWithTag("media_attachment")
        waitForRatio(node, 0.2f)
        assertEndsVisible(node)
        val compactHeight = node.fetchSemanticsNode().boundsInRoot.height
        rule.runOnIdle { size.value = ThumbnailSize.Standard }
        val standardBounds = node.fetchSemanticsNode().boundsInRoot
        assertTrue(standardBounds.height > compactHeight)
        val cardBounds = rule.onNodeWithText("Width reference").fetchSemanticsNode().boundsInRoot
        assertEquals(cardBounds.left, standardBounds.left, 1f)
        assertEquals(cardBounds.right, standardBounds.right, 1f)
        assertEquals(400 * rule.density.density, standardBounds.height, 1f)
        assertCenterCropped(node)
        node.performClick()
        assertEquals(listOf(media.value), opened.get().first)
        assertEquals(0, opened.get().second)

        rule.runOnIdle { media.value = attachment(landscape) }
        waitForRatio(node, 5f)
        assertEndsVisible(node)
        assertTrue(node.fetchSemanticsNode().boundsInRoot.height < standardBounds.height)
    }

    @Test
    fun standardSingleImageWidthFollowsPostWidthAndDetailLayout() {
        val portrait = attachment(image(120, 600))
        val width = mutableStateOf(360.dp)
        val detail = mutableStateOf(false)
        val opened = AtomicReference<Pair<List<MediaAttachment>, Int>>()
        rule.setContent {
            MaterialTheme {
                Column(Modifier.width(width.value).fillMaxHeight()
                    .verticalScroll(rememberScrollState())) {
                    StatusCard(
                        status(listOf(portrait)).copy(previewCard = PreviewCard(
                            "https://example.com", "Width reference", "", "link", "", null, null)),
                        onStatusClick = null,
                        onUnavailableAction = {},
                        preferences = StatusDisplayPreferences(timelineDisplay = TimelineDisplayPreferences(thumbnailSize = ThumbnailSize.Standard)),
                        fullWidthContent = detail.value,
                        onMediaClick = { items, index -> opened.set(items to index) },
                    )
                }
            }
        }
        val node = rule.onNodeWithTag("media_attachment")
        assertCenterCropped(node)
        fun assertMatchesCardWidth() {
            val mediaBounds = node.getUnclippedBoundsInRoot()
            val cardBounds = rule.onNodeWithText("Width reference").getUnclippedBoundsInRoot()
            assertEquals(cardBounds.left.value, mediaBounds.left.value, 1f)
            assertEquals(cardBounds.right.value, mediaBounds.right.value, 1f)
            assertEquals(400f, (mediaBounds.bottom - mediaBounds.top).value, 1f)
        }
        assertMatchesCardWidth()
        val originalBounds = node.getUnclippedBoundsInRoot()
        val originalWidth = originalBounds.right - originalBounds.left
        node.performClick()
        assertEquals(listOf(portrait), opened.get().first)
        assertEquals(0, opened.get().second)

        rule.runOnIdle { width.value = 240.dp }
        assertMatchesCardWidth()
        val narrowBounds = node.getUnclippedBoundsInRoot()
        assertTrue(narrowBounds.right - narrowBounds.left < originalWidth)
        rule.runOnIdle { detail.value = true }
        assertMatchesCardWidth()
    }

    @Test
    fun phoneScreenshotsStayTogetherAndFitANarrowerPost() {
        val media = listOf(attachment(image(180, 420)), attachment(image(180, 420)))
        val width = mutableStateOf(360.dp)
        val size = mutableStateOf(ThumbnailSize.Compact)
        rule.setContent {
            MaterialTheme {
                Box(Modifier.width(width.value)) {
                    StatusCard(status(media).copy(previewCard = PreviewCard(
                        "https://example.com", "Width reference", "", "link", "", null, null)),
                        onStatusClick = null, onUnavailableAction = {},
                        preferences = StatusDisplayPreferences(timelineDisplay = TimelineDisplayPreferences(thumbnailSize = size.value)))
                }
            }
        }
        val nodes = rule.onAllNodesWithTag("media_attachment")
        repeat(2) { index ->
            waitForRatio(nodes[index], 180f / 420)
            assertEndsVisible(nodes[index])
        }
        val compactHeight = nodes[0].fetchSemanticsNode().boundsInRoot.height
        rule.runOnIdle { size.value = ThumbnailSize.Standard }
        val standardBounds = nodes[0].fetchSemanticsNode().boundsInRoot
        val secondBounds = nodes[1].fetchSemanticsNode().boundsInRoot
        assertTrue(standardBounds.height > compactHeight)
        assertEquals(standardBounds.height, secondBounds.height, 1f)
        val gap = secondBounds.left - standardBounds.right
        assertTrue("Screenshots should be adjacent", gap > 0 && gap < standardBounds.width / 4)
        val cardBounds = rule.onNodeWithText("Width reference").fetchSemanticsNode().boundsInRoot
        assertEquals(cardBounds.left, standardBounds.left, 1f)
        assertEquals(cardBounds.right, secondBounds.right, 1f)

        rule.runOnIdle { width.value = 240.dp }
        val narrowFirst = nodes[0].fetchSemanticsNode().boundsInRoot
        val narrowSecond = nodes[1].fetchSemanticsNode().boundsInRoot
        val post = rule.onNodeWithTag("timeline_status").fetchSemanticsNode().boundsInRoot
        assertTrue(narrowFirst.height < standardBounds.height)
        assertEquals(narrowFirst.height, narrowSecond.height, 1f)
        assertTrue(narrowSecond.right <= post.right)
        repeat(2) { index ->
            waitForRatio(nodes[index], 180f / 420)
            assertEndsVisible(nodes[index])
        }
    }

    @Test
    fun standardTallImageRowsFillPostWidthAndKeepViewerOrder() {
        val originals = List(4) { attachment(image(120, 600)) }
        val media = mutableStateOf(originals)
        val opened = AtomicReference<Pair<List<MediaAttachment>, Int>>()
        rule.setContent {
            MaterialTheme {
                Column(Modifier.width(360.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    StatusCard(status(media.value).copy(previewCard = PreviewCard(
                        "https://example.com", "Width reference", "", "link", "", null, null)),
                        onStatusClick = null, onUnavailableAction = {},
                        preferences = StatusDisplayPreferences(timelineDisplay = TimelineDisplayPreferences(thumbnailSize = ThumbnailSize.Standard)),
                        onMediaClick = { items, index -> opened.set(items to index) })
                }
            }
        }
        val nodes = rule.onAllNodesWithTag("media_attachment")
        repeat(4) { index ->
            nodes[index].performScrollTo()
            assertCenterCropped(nodes[index])
        }
        val card = rule.onNodeWithText("Width reference").getUnclippedBoundsInRoot()
        repeat(2) { row ->
            val first = nodes[row * 2].getUnclippedBoundsInRoot()
            val second = nodes[row * 2 + 1].getUnclippedBoundsInRoot()
            assertEquals(card.left.value, first.left.value, 1f)
            assertEquals(card.right.value, second.right.value, 1f)
            assertEquals(first.top.value, second.top.value, 1f)
            assertEquals(first.bottom.value, second.bottom.value, 1f)
            assertEquals(400f, (first.bottom - first.top).value, 1f)
            assertTrue(second.left > first.right)
        }
        nodes[3].performClick()
        assertEquals(originals, opened.get().first)
        assertEquals(3, opened.get().second)

        rule.runOnIdle { media.value = originals.take(3) }
        nodes[2].performScrollTo()
        assertCenterCropped(nodes[2])
        val last = nodes[2].getUnclippedBoundsInRoot()
        assertEquals(card.left.value, last.left.value, 1f)
        assertEquals(card.right.value, last.right.value, 1f)
        nodes[2].performClick()
        assertEquals(originals.take(3), opened.get().first)
        assertEquals(2, opened.get().second)
    }

    @Test
    fun mixedAttachmentsKeepTheirRatiosAndOriginalViewerIndex() {
        val media = listOf(attachment(image(400, 200)), attachment(image(80, 400)), attachment(image(200, 200)))
        val opened = AtomicReference<Pair<List<MediaAttachment>, Int>>()
        rule.setContent {
            MaterialTheme {
                Box(Modifier.width(360.dp)) {
                    StatusCard(status(media), onStatusClick = null, onUnavailableAction = {},
                        onMediaClick = { items, index -> opened.set(items to index) })
                }
            }
        }
        val nodes = rule.onAllNodesWithTag("media_attachment")
        listOf(2f, 0.2f, 1f).forEachIndexed { index, ratio ->
            waitForRatio(nodes[index], ratio)
            assertEndsVisible(nodes[index])
        }
        val firstBounds = nodes[0].fetchSemanticsNode().boundsInRoot
        val secondBounds = nodes[1].fetchSemanticsNode().boundsInRoot
        assertEquals(firstBounds.height, secondBounds.height, 1f)
        nodes[2].performClick()
        assertEquals(media, opened.get().first)
        assertEquals(2, opened.get().second)
    }

    @Test
    fun urlPreviewSwitchesWithAttachmentsInTimelineAndDetail() {
        val thumbnail = image(320, 160)
        val preview = PreviewCard("https://example.com/article", "Preview", "Summary", "link", "Publisher",
            thumbnail, aspectRatio = 2f)
        val post = mutableStateOf(status().copy(previewCard = preview))
        val detail = mutableStateOf(false)
        val opened = AtomicReference<String>()
        val postClicks = AtomicInteger()
        rule.setContent {
            MaterialTheme {
                Column(Modifier.width(360.dp).verticalScroll(rememberScrollState())) {
                    StatusCard(post.value, onStatusClick = { postClicks.incrementAndGet() },
                        onUnavailableAction = {}, onOpenLink = opened::set,
                        fullWidthContent = detail.value, collapseLongContent = !detail.value)
                }
            }
        }
        val cardNode = rule.onNodeWithTag("preview_card")
        val imageNode = rule.onNodeWithTag("preview_card_image", useUnmergedTree = true)
        val title = rule.onNodeWithText(preview.title, useUnmergedTree = true)
        val summary = rule.onNodeWithText(preview.description, useUnmergedTree = true)
        val hero = cardNode.fetchSemanticsNode().boundsInRoot
        assertEquals(hero.width, imageNode.fetchSemanticsNode().boundsInRoot.width, 1f)
        summary.assertExists()

        rule.runOnIdle { post.value = post.value.copy(previewCard = preview.copy(aspectRatio = 1f)) }
        assertTrue(imageNode.fetchSemanticsNode().boundsInRoot.right <= title.fetchSemanticsNode().boundsInRoot.left)
        summary.assertExists()

        for (fullWidth in listOf(false, true)) {
            for (type in listOf("image", "video", "gifv", "audio")) {
                rule.runOnIdle {
                    detail.value = fullWidth
                    post.value = post.value.copy(
                        previewCard = preview,
                        mediaAttachments = listOf(attachment(thumbnail).copy(type = type, aspectRatio = 2f)),
                    )
                }
                cardNode.performScrollTo()
                val imageBounds = imageNode.fetchSemanticsNode().boundsInRoot
                assertTrue(imageBounds.right <= title.fetchSemanticsNode().boundsInRoot.left)
                assertEquals(imageBounds.width, imageBounds.height, 1f)
                assertTrue(cardNode.fetchSemanticsNode().boundsInRoot.height < hero.height)
                rule.onNodeWithText("Publisher · example.com", useUnmergedTree = true).assertExists()
                summary.assertDoesNotExist()
            }
        }

        imageNode.performTouchInput { click() }
        assertEquals(preview.url, opened.getAndSet(null))
        title.performTouchInput { click() }
        assertEquals(preview.url, opened.get())
        assertEquals(0, postClicks.get())

        rule.runOnIdle { post.value = post.value.copy(previewCard = preview.copy(imageUrl = null)) }
        imageNode.assertDoesNotExist()
        summary.assertExists()
    }

    @Test
    @OptIn(DelicateCoilApi::class)
    fun urlThumbnailKeepsItsFrameWhenDecodingSucceedsOrFails() {
        val thumbnail = image(320, 160)
        val missingThumbnail = "$thumbnail-missing"
        val startLoad = CompletableDeferred<Unit>()
        val startFailedLoad = CompletableDeferred<Unit>()
        val failedLoad = CompletableDeferred<Unit>()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val previousLoader = SingletonImageLoader.get(context)
        val loader = ImageLoader.Builder(context).components {
            add(Interceptor { chain ->
                when (chain.request.data) {
                    thumbnail -> startLoad.await()
                    missingThumbnail -> startFailedLoad.await()
                }
                chain.proceed().also {
                    if (chain.request.data == missingThumbnail) failedLoad.complete(Unit)
                }
            })
        }.build()
        val preview = mutableStateOf(PreviewCard("https://example.com", "Preview", "Summary", "link", "",
            thumbnail, aspectRatio = null))
        val compact = mutableStateOf(false)
        try {
            SingletonImageLoader.setUnsafe(loader)
            rule.setContent {
                MaterialTheme {
                    val attachments = if (compact.value) listOf(MediaAttachment(
                        "attached", "image", null, null, null, aspectRatio = 2f,
                    )) else emptyList()
                    StatusCard(status(attachments).copy(previewCard = preview.value), onStatusClick = null,
                        onUnavailableAction = {})
                }
            }
            val cardNode = rule.onNodeWithTag("preview_card")
            val imageNode = rule.onNodeWithTag("preview_card_image", useUnmergedTree = true)
            val pendingBounds = cardNode.getUnclippedBoundsInRoot()
            val pendingImageBounds = imageNode.getUnclippedBoundsInRoot()
            startLoad.complete(Unit)
            rule.waitUntil(10_000) {
                val pixels = imageNode.captureToImage().toPixelMap()
                pixels[pixels.width / 2, pixels.height / 2] == Color.Blue
            }
            assertEquals(pendingBounds, cardNode.getUnclippedBoundsInRoot())
            assertEquals(pendingImageBounds, imageNode.getUnclippedBoundsInRoot())

            rule.runOnIdle {
                compact.value = true
                preview.value = preview.value.copy(imageUrl = missingThumbnail, aspectRatio = 2f)
            }
            val failedBounds = cardNode.getUnclippedBoundsInRoot()
            val failedImageBounds = imageNode.getUnclippedBoundsInRoot()
            startFailedLoad.complete(Unit)
            rule.waitUntil(10_000) { failedLoad.isCompleted }
            assertEquals(failedBounds, cardNode.getUnclippedBoundsInRoot())
            assertEquals(failedImageBounds, imageNode.getUnclippedBoundsInRoot())
        } finally {
            SingletonImageLoader.setUnsafe(previousLoader)
            loader.shutdown()
        }
    }

    @Test
    fun postActionsRemainSeparateFromContentAcrossLayoutsAndLargeText() {
        val media = attachment(image(400, 200)).copy(aspectRatio = 2f)
        val body = "本文から操作ボタンを区別して押せることを確認します。"
        val textOnly = status().copy(contentHtml = "<p>$body</p>")
        val variants = listOf(
            textOnly.copy(statusId = "text"),
            textOnly.copy(statusId = "image", mediaAttachments = listOf(media)),
            textOnly.copy(statusId = "link", previewCard = PreviewCard(
                "https://example.test/article", "散歩の記事", "湖の景色を紹介します。", "link", "", media.url, 2f)),
            textOnly.copy(statusId = "sensitive", sensitive = true, mediaAttachments = listOf(media)),
        )
        val current = mutableStateOf(variants.first())
        val scale = mutableStateOf(1f)
        val theme = mutableStateOf(ThemeMode.Light)
        val detail = mutableStateOf(false)
        val favourites = AtomicInteger()
        val openedContent = AtomicInteger()
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale.value)) {
                MastodonClientTheme(themeMode = theme.value) {
                    Column(Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        StatusCard(
                            current.value,
                            onStatusClick = null,
                            onUnavailableAction = {},
                            fullWidthContent = detail.value,
                            actions = StatusActions(
                                onFavourite = { _ -> favourites.incrementAndGet() },
                            ),
                            onMediaClick = { _, _ -> openedContent.incrementAndGet() },
                            onOpenLink = { openedContent.incrementAndGet() },
                        )
                    }
                }
            }
        }
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            for (fontScale in listOf(1f, 2f)) {
                for (isDetail in listOf(false, true)) {
                    for (variant in variants) {
                        rule.runOnIdle {
                            theme.value = mode; scale.value = fontScale; detail.value = isDetail
                            current.value = variant; favourites.set(0); openedContent.set(0)
                        }
                        if (variant.sensitive) {
                            rule.onNodeWithTag("media_attachment").assertDoesNotExist()
                            rule.onNodeWithText(appString(R.string.post_reveal_sensitive_media)).performScrollTo().performClick()
                        }
                        val content = when {
                            variant.mediaAttachments.isNotEmpty() -> rule.onNodeWithTag("media_attachment")
                            variant.previewCard != null -> rule.onNodeWithTag("preview_card_image", useUnmergedTree = true)
                            else -> rule.onNodeWithText(body, useUnmergedTree = true)
                        }
                        val favourite = rule.onNodeWithContentDescription(appString(R.string.post_favourite))
                        favourite.performScrollTo()
                        assertTrue("Content overlaps actions: $mode / $fontScale / $isDetail / ${variant.statusId}",
                            content.getUnclippedBoundsInRoot().bottom <= favourite.getUnclippedBoundsInRoot().top)
                        favourite.performTouchInput { click(Offset(center.x, 1f)) }
                        rule.runOnIdle { assertEquals(1, favourites.get()); assertEquals(0, openedContent.get()) }
                        if (variant.mediaAttachments.isNotEmpty() || variant.previewCard != null) {
                            content.performScrollTo().performTouchInput { click(center) }
                            rule.runOnIdle { assertEquals(1, favourites.get()); assertEquals(1, openedContent.get()) }
                        }
                        if (variant.sensitive) {
                            rule.onNodeWithText(appString(R.string.post_hide_media)).performScrollTo().performClick()
                            rule.onNodeWithTag("media_attachment").assertDoesNotExist()
                        }
                    }
                }
            }
        }
    }

    private fun waitForRatio(node: SemanticsNodeInteraction, expected: Float) {
        try {
            rule.waitUntil(10_000) {
                val bounds = node.fetchSemanticsNode().boundsInRoot
                // Bitmap downsampling and layout rounding contribute independent errors.
                val tolerance = maxOf(2f, expected * bounds.height * 0.02f + 1f + expected)
                kotlin.math.abs(bounds.width - expected * bounds.height) <= tolerance
            }
        } catch (failure: Throwable) {
            throw AssertionError("Expected ratio $expected; actual bounds ${node.fetchSemanticsNode().boundsInRoot}", failure)
        }
    }

    private fun assertEndsVisible(node: SemanticsNodeInteraction) {
        rule.waitUntil(10_000) {
            val pixels = node.captureToImage().toPixelMap()
            val top = pixels[pixels.width / 2, pixels.height / 10]
            val bottom = pixels[pixels.width / 2, pixels.height * 9 / 10]
            top.red > 0.9f && top.green < 0.1f && bottom.green > 0.9f && bottom.red < 0.1f
        }
    }

    private fun assertCenterCropped(node: SemanticsNodeInteraction) {
        rule.waitUntil(10_000) {
            val pixels = node.captureToImage().toPixelMap()
            listOf(pixels[pixels.width / 2, pixels.height / 10],
                pixels[pixels.width / 2, pixels.height * 9 / 10]).all {
                it.blue > 0.9f && it.red < 0.1f && it.green < 0.1f
            }
        }
    }

    private fun image(width: Int, height: Int): String {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("thumbnail-", ".png", context.cacheDir).also(files::add)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.BLUE)
        val paint = Paint().apply { color = android.graphics.Color.RED }
        canvas.drawRect(0f, 0f, width.toFloat(), height * 0.25f, paint)
        paint.color = android.graphics.Color.GREEN
        canvas.drawRect(0f, height * 0.75f, width.toFloat(), height.toFloat(), paint)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file.toURI().toString()
    }

    private fun attachment(url: String) = MediaAttachment(url, "image", url, url, "thumbnail")

    private fun status(media: List<MediaAttachment> = emptyList()) = TimelineStatus(
        timelineId = "thumbnail", statusId = "thumbnail", createdAt = "2026-10-02T00:00:00Z",
        author = StatusAuthor("author", "Example", "example", ""), boostedBy = null,
        contentHtml = "", spoilerText = "", sensitive = false, visibility = "public", url = null,
        repliesCount = 0, boostsCount = 0, favouritesCount = 0, mediaAttachments = media,
    )
}
