package io.github.ponpokoo.mastodonclient

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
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
        } finally {
            rule.runOnIdle { model.viewModelScope.cancel() }
        }
    }
}
