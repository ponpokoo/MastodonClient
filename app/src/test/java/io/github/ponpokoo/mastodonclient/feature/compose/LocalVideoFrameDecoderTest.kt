package io.github.ponpokoo.mastodonclient.feature.compose

import io.github.ponpokoo.mastodonclient.domain.model.DraftAttachment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalVideoFrameDecoderTest {
    @Test
    fun computeVideoThumbnailSizeScalesDownToFillBoundsWithoutUpscaling() {
        val fillLandscape = computeVideoThumbnailSize(
            srcWidth = 1920,
            srcHeight = 1080,
            dstWidth = 400,
            dstHeight = 300,
            fill = true,
        )
        assertEquals(VideoThumbnailSize(width = 533, height = 300, sampled = true), fillLandscape)

        val fillPortrait = computeVideoThumbnailSize(
            srcWidth = 1080,
            srcHeight = 1920,
            dstWidth = 400,
            dstHeight = 300,
            fill = true,
        )
        assertEquals(VideoThumbnailSize(width = 400, height = 711, sampled = true), fillPortrait)

        val noUpscale = computeVideoThumbnailSize(
            srcWidth = 120,
            srcHeight = 90,
            dstWidth = 400,
            dstHeight = 300,
            fill = true,
        )
        assertEquals(VideoThumbnailSize(width = 120, height = 90, sampled = false), noUpscale)
    }

    @Test
    fun computeVideoThumbnailSizeFitsWithinBounds() {
        assertEquals(
            VideoThumbnailSize(width = 400, height = 225, sampled = true),
            computeVideoThumbnailSize(
                srcWidth = 1920,
                srcHeight = 1080,
                dstWidth = 400,
                dstHeight = 300,
                fill = false,
            ),
        )
    }

    @Test
    fun computeVideoThumbnailSizeRejectsInvalidDimensions() {
        assertNull(computeVideoThumbnailSize(0, 1080, 400, 300, fill = true))
        assertNull(computeVideoThumbnailSize(1920, -1, 400, 300, fill = true))
    }

    @Test
    fun isVideoAttachmentMatchesVideoMimeAndServerTypesOnly() {
        assertTrue(DraftAttachment("file:///a", "clip.mp4", "video/mp4").isVideoAttachment())
        assertTrue(DraftAttachment("file:///b", "clip", "application/octet-stream", serverType = "video").isVideoAttachment())
        assertTrue(DraftAttachment("file:///c", "clip.gif", "image/gif", serverType = "gifv").isVideoAttachment())
        assertFalse(DraftAttachment("file:///d", "photo.jpg", "image/jpeg").isVideoAttachment())
        assertFalse(DraftAttachment("file:///e", "voice.mp3", "audio/mpeg").isVideoAttachment())
    }
}
