package io.github.ponpokoo.mastodonclient

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.ComposerConfiguration
import io.github.ponpokoo.mastodonclient.domain.model.DraftAttachment
import io.github.ponpokoo.mastodonclient.domain.model.MediaImportResult
import io.github.ponpokoo.mastodonclient.domain.model.MediaUpload
import io.github.ponpokoo.mastodonclient.domain.model.TimelinePage
import io.github.ponpokoo.mastodonclient.domain.model.UploadedMedia
import io.github.ponpokoo.mastodonclient.domain.repository.AuthRepository
import io.github.ponpokoo.mastodonclient.domain.repository.DraftMediaRepository
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.feature.compose.ComposePostScreen
import io.github.ponpokoo.mastodonclient.feature.compose.ComposePostViewModel
import java.io.File
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ComposeAttachmentInteractionDeviceTest {
    @get:Rule val rule = createComposeRule()

    private fun createModel(
        attachments: List<DraftAttachment>,
        supportedMimeTypes: Set<String> = setOf("image/jpeg", "video/mp4", "audio/mpeg"),
    ): ComposePostViewModel {
        val session = AccountSession("test", "https://example.test", "me", "me", "Me", "", "test-token")
        val preferences = object : DataStore<Preferences> {
            override val data = MutableStateFlow(emptyPreferences())
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
                transform(data.value).also { data.value = it }
        }
        return ComposePostViewModel(
            initialReplyToId = null,
            editStatusId = null,
            timelineRepository = object : TimelineRepository {
                override suspend fun getHomeTimeline(session: AccountSession, maxId: String?, limit: Int) =
                    Result.success(TimelinePage(emptyList(), null, true))

                override suspend fun getComposerConfiguration(session: AccountSession) =
                    Result.success(ComposerConfiguration(supportedMimeTypes = supportedMimeTypes))

                override suspend fun uploadMedia(session: AccountSession, upload: MediaUpload): Result<UploadedMedia> {
                    val type = when {
                        upload.mimeType.startsWith("audio/") -> "audio"
                        upload.mimeType.startsWith("video/") -> "video"
                        else -> "image"
                    }
                    return Result.success(UploadedMedia("id-${upload.fileName}", type, null, upload.description))
                }
            },
            authRepository = object : AuthRepository {
                override suspend fun createAuthorizationUrl(instanceUrl: String) = Result.success("")
                override suspend fun completeAuthorization(callbackUrl: String) = Result.success(session)
                override suspend fun restoreSession() = session
                override suspend fun getSessions() = listOf(session)
                override suspend fun logout() = Unit
            },
            preferencesStore = UserPreferencesStore(preferences),
            deleteDraftFile = {},
            draftMediaRepository = object : DraftMediaRepository {
                override suspend fun importMedia(sessionId: String, uris: List<String>) =
                    Result.success(MediaImportResult(attachments))
            },
            initialSharedMediaUris = attachments.map(DraftAttachment::uri),
        )
    }

    @Test fun tappingSingleImageThumbnailOpensPreviewWithoutSaveAndKeepsInputOnClose() {
        lateinit var model: ComposePostViewModel
        rule.runOnIdle {
            model = createModel(listOf(DraftAttachment("file:///missing/one.jpg", "one.jpg", "image/jpeg")))
        }
        try {
            rule.setContent { MaterialTheme { ComposePostScreen(model, onClose = {}, onPosted = {}) } }
            rule.waitUntil(5_000) { !model.uiState.value.isLoading && model.uiState.value.attachments.size == 1 }
            rule.onNodeWithTag("compose_text").performTextInput("本文を保持")
            rule.runOnIdle { model.setAttachmentDescription("file:///missing/one.jpg", "画像ALT") }
            rule.onNodeWithTag("compose_attachment_thumb_0").performScrollTo().performClick()

            rule.onNodeWithTag("media_viewer").assertIsDisplayed()
            rule.onNodeWithContentDescription(appString(R.string.media_viewer_save)).assertDoesNotExist()
            rule.onNodeWithContentDescription(appString(R.string.media_viewer_open_overview)).assertDoesNotExist()

            rule.onNodeWithTag("media_viewer_close").performClick()
            rule.waitUntil(5_000) { rule.onAllNodes(androidx.compose.ui.test.hasTestTag("media_viewer")).fetchSemanticsNodes().isEmpty() }
            rule.runOnIdle {
                assertEquals("本文を保持", model.uiState.value.text)
                assertEquals("画像ALT", model.uiState.value.attachments.single().description)
            }
        } finally {
            rule.runOnIdle { model.viewModelScope.cancel() }
        }
    }

    @Test fun longPressDragReordersImagesInTwoColumnGridHorizontallyAndVertically() {
        lateinit var model: ComposePostViewModel
        rule.runOnIdle {
            model = createModel(
                listOf(
                    DraftAttachment("file:///missing/a.jpg", "a.jpg", "image/jpeg"),
                    DraftAttachment("file:///missing/b.jpg", "b.jpg", "image/jpeg"),
                    DraftAttachment("file:///missing/c.jpg", "c.jpg", "image/jpeg"),
                    DraftAttachment("file:///missing/d.jpg", "d.jpg", "image/jpeg"),
                ),
            )
        }
        try {
            rule.setContent { MaterialTheme { ComposePostScreen(model, onClose = {}, onPosted = {}) } }
            rule.waitUntil(5_000) { !model.uiState.value.isLoading && model.uiState.value.attachments.size == 4 }

            val thumb0 = rule.onNodeWithTag("compose_attachment_thumb_0").performScrollTo()
            val thumb1 = rule.onNodeWithTag("compose_attachment_thumb_1").performScrollTo()
            val bounds0 = thumb0.fetchSemanticsNode().boundsInRoot
            val bounds1 = thumb1.fetchSemanticsNode().boundsInRoot
            val dxRight = bounds1.center.x - bounds0.center.x

            // Drag tile 0 (a.jpg) horizontally to slot 1 -> [b, a, c, d]
            thumb0.performTouchInput {
                down(center)
                advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100L)
                moveBy(Offset(dxRight, 0f))
                up()
            }
            rule.waitForIdle()
            rule.runOnIdle {
                assertEquals(
                    listOf("file:///missing/b.jpg", "file:///missing/a.jpg", "file:///missing/c.jpg", "file:///missing/d.jpg"),
                    model.uiState.value.attachments.map(DraftAttachment::uri),
                )
            }

            // Drag tile 2 (c.jpg) vertically up to slot 0 -> [c, b, a, d]
            val thumb2 = rule.onNodeWithTag("compose_attachment_thumb_2").performScrollTo()
            val bounds0After = rule.onNodeWithTag("compose_attachment_thumb_0").fetchSemanticsNode().boundsInRoot
            val bounds2After = thumb2.fetchSemanticsNode().boundsInRoot
            val dyUp = bounds0After.center.y - bounds2After.center.y
            thumb2.performTouchInput {
                down(center)
                advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100L)
                moveBy(Offset(0f, dyUp))
                up()
            }
            rule.waitForIdle()
            rule.runOnIdle {
                assertEquals(
                    listOf("file:///missing/c.jpg", "file:///missing/b.jpg", "file:///missing/a.jpg", "file:///missing/d.jpg"),
                    model.uiState.value.attachments.map(DraftAttachment::uri),
                )
            }
            // Preview did not open during long-press drags.
            rule.onNodeWithTag("media_viewer").assertDoesNotExist()
        } finally {
            rule.runOnIdle { model.viewModelScope.cancel() }
        }
    }

    @Test fun videoThumbnailTapDoesNotOpenFullPreview() {
        lateinit var model: ComposePostViewModel
        rule.runOnIdle {
            model = createModel(listOf(DraftAttachment("file:///missing/clip.mp4", "clip.mp4", "video/mp4")))
        }
        try {
            rule.setContent { MaterialTheme { ComposePostScreen(model, onClose = {}, onPosted = {}) } }
            rule.waitUntil(5_000) { !model.uiState.value.isLoading && model.uiState.value.attachments.size == 1 }
            rule.onNodeWithTag("compose_attachment_thumb_0").performScrollTo().performClick()
            rule.waitForIdle()
            rule.onNodeWithTag("media_viewer").assertDoesNotExist()
            rule.waitUntil(5_000) {
                rule.onAllNodes(hasTestTag("compose_attachment_video_fallback_0")).fetchSemanticsNodes().isNotEmpty()
            }
        } finally {
            rule.runOnIdle { model.viewModelScope.cancel() }
        }
    }

    @Test fun localExtensionlessVideoRendersThumbnailFrame() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "compose-video-fixture-${System.nanoTime()}")
        encodeTinyMp4(file)
        lateinit var model: ComposePostViewModel
        rule.runOnIdle {
            model = createModel(listOf(DraftAttachment(file.toURI().toString(), "clip.mp4", "video/mp4")))
        }
        try {
            rule.setContent { MaterialTheme { ComposePostScreen(model, onClose = {}, onPosted = {}) } }
            rule.waitUntil(5_000) { !model.uiState.value.isLoading && model.uiState.value.attachments.size == 1 }
            rule.onNodeWithTag("compose_attachment_thumb_0").performScrollTo().assertIsDisplayed()
            rule.waitUntil(5_000) {
                rule.onAllNodes(hasTestTag("compose_attachment_video_badge_0")).fetchSemanticsNodes().isNotEmpty()
            }
            rule.waitForIdle()
            rule.onNodeWithTag("compose_attachment_video_fallback_0").assertDoesNotExist()
        } finally {
            rule.runOnIdle { model.viewModelScope.cancel() }
            file.delete()
        }
    }

    private fun encodeTinyMp4(file: File) {
        val codec = MediaCodec.createEncoderByType("video/avc")
        val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var started = false
        try {
            val format = MediaFormat.createVideoFormat("video/avc", 64, 64).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, 64_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, 30)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            var frame = 0
            var track = -1
            var done = false
            val info = MediaCodec.BufferInfo()
            val deadline = System.currentTimeMillis() + 10_000
            while (!done && System.currentTimeMillis() < deadline) {
                if (frame <= 15) {
                    val input = codec.dequeueInputBuffer(10_000)
                    if (input >= 0) {
                        val end = frame == 15
                        if (!end) codec.getInputBuffer(input)!!.put(ByteArray(64 * 64 * 3 / 2) { 128.toByte() })
                        codec.queueInputBuffer(
                            input,
                            0,
                            if (end) 0 else 64 * 64 * 3 / 2,
                            frame * 1_000_000L / 30,
                            if (end) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0,
                        )
                        frame++
                    }
                }
                val output = codec.dequeueOutputBuffer(info, 10_000)
                if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                    started = true
                } else if (output >= 0) {
                    if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        muxer.writeSampleData(track, codec.getOutputBuffer(output)!!, info)
                    }
                    done = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    codec.releaseOutputBuffer(output, false)
                }
            }
            check(done) { "Video fixture encoding timed out" }
        } finally {
            codec.release()
            if (started) muxer.stop()
            muxer.release()
        }
    }
}
