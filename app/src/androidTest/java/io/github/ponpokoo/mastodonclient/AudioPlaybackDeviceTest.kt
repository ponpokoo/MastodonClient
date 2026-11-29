package io.github.ponpokoo.mastodonclient

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.feature.media.MediaViewerScreen
import io.github.ponpokoo.mastodonclient.feature.status.StatusCard
import java.io.File
import org.junit.After
import org.junit.Rule
import org.junit.Test

class AudioPlaybackDeviceTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val files = mutableListOf<File>()
    @After fun cleanup() { files.forEach { it.delete() } }

    @Test fun mp3DisplaysDecodesPausesEndsAndReplays() = exercise("silence.mp3")
    @Test fun wavDisplaysDecodesPausesEndsAndReplays() = exercise("tone.wav")

    private fun exercise(name: String) {
        val media = audio(name)
        rule.setContent { MaterialTheme { Post("post", media) } }
        rule.onNodeWithTag("audio_attachment").assertIsDisplayed()
        play("post")
        waitState("post", appString(R.string.media_playing))
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("0:01 /", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasContentDescription(appString(R.string.media_action_pause, appString(R.string.media_audio)))).performClick()
        waitState("post", appString(R.string.media_paused))
        play("post")
        waitState("post", appString(R.string.media_playback_ended))
        play("post")
        waitState("post", appString(R.string.media_playing))
    }

    @Test fun selectingAnotherPostPausesPreviousAudioAndBackgroundDoesNotResumeIt() {
        val first = audio("tone.wav")
        val second = audio("silence.mp3")
        rule.setContent { MaterialTheme { Column { Post("first", first); Post("second", second) } } }
        play("first")
        waitState("first", appString(R.string.media_playing))
        play("second")
        waitState("first", appString(R.string.media_paused))
        waitState("second", appString(R.string.media_playing))
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitState("second", appString(R.string.media_paused))
    }

    @Test fun scrollingOffscreenPausesEvenWhenPostRemainsComposed() {
        val media = audio("tone.wav")
        rule.setContent {
            MaterialTheme {
                Column(Modifier.verticalScroll(rememberScrollState()).testTag("scroll")) {
                    Post("post", media)
                    Spacer(Modifier.height(1600.dp))
                    Box(Modifier.height(40.dp).testTag("bottom"))
                }
            }
        }
        play("post")
        waitState("post", appString(R.string.media_playing))
        rule.onNodeWithTag("bottom").performScrollTo()
        waitState("post", appString(R.string.media_paused))
        rule.onNodeWithTag("post").performScrollTo()
        waitState("post", appString(R.string.media_paused))
    }

    @Test fun missingOriginalUrlDoesNotPlayPreview() {
        val media = audio("tone.wav").copy(url = null)
        rule.setContent { MaterialTheme { Post("post", media) } }
        rule.onNodeWithContentDescription(appString(R.string.media_action_play, appString(R.string.media_audio))).assertIsNotEnabled()
        rule.onNodeWithText(appString(R.string.media_playback_no_url, appString(R.string.media_audio))).assertExists()
    }

    @Test fun fullScreenAudioAlsoUsesCommonPlayer() {
        val media = audio("tone.wav")
        rule.setContent { MaterialTheme { MediaViewerScreen(listOf(media), 0, {}) } }
        rule.onNodeWithTag("audio_attachment").assertIsDisplayed()
        rule.onNodeWithContentDescription(appString(R.string.media_action_play, appString(R.string.media_audio))).performClick()
        rule.waitUntil(10_000) {
            rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, appString(R.string.media_playing)))
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun sourceFailureShowsRetryAndCanBeDisposed() {
        val shown = mutableStateOf(true)
        val media = audio("tone.wav").copy(url = "file:///nonexistent/nagisa-audio.wav")
        rule.setContent { MaterialTheme { if (shown.value) Post("post", media) } }
        play("post")
        waitState("post", appString(R.string.media_playback_failed, appString(R.string.media_audio)))
        play("post")
        waitState("post", appString(R.string.media_playback_failed, appString(R.string.media_audio)))
        rule.runOnIdle { shown.value = false }
        rule.onNodeWithTag("audio_attachment").assertDoesNotExist()
    }

    @androidx.compose.runtime.Composable
    private fun Post(tag: String, attachment: MediaAttachment) {
        Box(Modifier.testTag(tag)) {
            StatusCard(TimelineStatus(
                timelineId = tag, statusId = tag, createdAt = "2026-10-03T00:00:00Z",
                author = StatusAuthor("author", "Example", "example", ""), boostedBy = null,
                contentHtml = "", spoilerText = "", sensitive = false, visibility = "public", url = null,
                repliesCount = 0, boostsCount = 0, favouritesCount = 0, mediaAttachments = listOf(attachment),
            ), onStatusClick = null, onUnavailableAction = {})
        }
    }

    private fun play(tag: String) = rule.onNode(hasContentDescription(appString(R.string.media_action_play, appString(R.string.media_audio))) and hasAnyAncestor(hasTestTag(tag))).performClick()
    private fun waitState(tag: String, state: String) = rule.waitUntil(15_000) {
        rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, state)
            and hasAnyAncestor(hasTestTag(tag))).fetchSemanticsNodes().isNotEmpty()
    }
    private fun audio(name: String): MediaAttachment {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val file = File.createTempFile("audio-test-", ".${name.substringAfterLast('.')}", instrumentation.targetContext.cacheDir)
        files.add(file)
        instrumentation.context.assets.open("audio/$name").use { input -> file.outputStream().use(input::copyTo) }
        return MediaAttachment(name, "audio", file.toURI().toString(), "file:///invalid-cover.png", name)
    }
}
