package io.github.ponpokoo.mastodonclient.feature.media

import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.net.toUri

@Composable
internal fun InlineVideo(url: String, loop: Boolean, onDimensionsKnown: (Int, Int) -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val hostView = LocalView.current
    val dimensionsKnown by rememberUpdatedState(onDimensionsKnown)
    var videoView by remember(url) { mutableStateOf<VideoView?>(null) }
    var prepared by remember(url) { mutableStateOf(false) }
    var requested by remember(url) { mutableStateOf(false) }
    var completed by remember(url) { mutableStateOf(false) }
    var started by remember(url) { mutableStateOf(false) }
    var failed by rememberSaveable(url) { mutableStateOf(false) }
    var visible by remember(url) { mutableStateOf(false) }
    var resumed by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    val coveredByViewer = LocalMediaTransition.current?.active == true
    val playbackAllowed by rememberUpdatedState(visible && resumed && !coveredByViewer)
    val enabled = prepared && playbackAllowed
    DisposableEffect(lifecycle, url) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (!resumed) {
                videoView?.pause()
                requested = false
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(enabled, videoView) {
        if (!enabled) {
            videoView?.pause()
            requested = false
        } else if (!started) {
            started = true
            requested = true
            videoView?.start()
        }
    }
    val playbackDescription = stringResource(when {
        failed -> R.string.media_video_load_failed
        requested -> R.string.media_playing
        else -> R.string.media_paused
    })
    Box(Modifier.fillMaxSize().testTag("inline_video")
        .semantics { stateDescription = playbackDescription }
        .onGloballyPositioned { coordinates ->
            val bounds = coordinates.boundsInWindow()
            visible = bounds.width > 0 && bounds.height > 0 && bounds.bottom > 0 && bounds.right > 0 &&
                bounds.top < hostView.height && bounds.left < hostView.width
        }) {
        key(url) {
            AndroidView(factory = { context ->
                VideoView(context).also { view ->
                    videoView = view
                    view.setVideoURI(url.toUri())
                    view.setOnPreparedListener { player ->
                        dimensionsKnown(player.videoWidth, player.videoHeight)
                        player.isLooping = loop
                        player.setVolume(0f, 0f)
                        prepared = true
                        // Surface recreation must resume a requested playback, but not a manual pause.
                        if (requested && playbackAllowed) view.start()
                    }
                    view.setOnCompletionListener {
                        if (!loop) {
                            requested = false
                            completed = true
                        }
                    }
                    view.setOnErrorListener { _, _, _ ->
                        failed = true
                        prepared = false
                        requested = false
                        true
                    }
                    view.setOnInfoListener { _, what, _ ->
                        if (what == android.media.MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) failed = false
                        false
                    }
                }
            }, onRelease = { view ->
                view.setOnPreparedListener(null)
                view.setOnCompletionListener(null)
                view.setOnErrorListener(null)
                view.setOnInfoListener(null)
                view.stopPlayback()
            }, modifier = Modifier.fillMaxSize())
        }
        if (failed) {
            Text(stringResource(R.string.media_video_load_failed),
                modifier = Modifier.align(Alignment.Center).background(Color.Black.copy(alpha = 0.7f)).padding(8.dp),
                color = Color.White, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
        MediaPlaybackButton(
            playing = requested,
            label = stringResource(R.string.media_video),
            enabled = enabled,
            onClick = {
                if (requested) {
                    videoView?.pause()
                    requested = false
                } else {
                    if (completed) videoView?.seekTo(0)
                    completed = false
                    started = true
                    requested = true
                    videoView?.start()
                }
            },
            containerColor = InlineVideoPlayContainerColor,
            contentColor = Color.White,
            buttonSize = 48.dp,
            iconSize = 26.dp,
            playingCornerRadius = 12.dp,
            pressedCornerRadius = 10.dp,
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
        )
    }
}

private val InlineVideoPlayContainerColor = Color(0xFF1A1920).copy(alpha = 0.68f)
