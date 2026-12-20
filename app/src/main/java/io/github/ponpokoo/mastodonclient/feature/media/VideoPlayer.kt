package io.github.ponpokoo.mastodonclient.feature.media

import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil3.compose.AsyncImage
import io.github.ponpokoo.mastodonclient.R

internal val VideoControlsBackground = Color(0xFF202027).copy(alpha = 0.88f)
internal val VideoControlsBorder = Color.White.copy(alpha = 0.12f)
internal val VideoVolumePopupBackground = Color(0xFF25252D).copy(alpha = 0.96f)
internal val VideoPlayContainerColor = Color(0xFFB5C9E2)
internal val VideoPlayContentColor = Color(0xFF203247)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun VideoPlayer(
    url: String?,
    loop: Boolean,
    active: Boolean,
    controlsVisible: Boolean = true,
    onTap: () -> Unit = {},
    fallbackPainter: Painter? = null,
    previewUrl: String? = null,
) {
    val playback = rememberMediaPlayback(url, active = active, autoplay = true, loop = loop)
    var failed by rememberSaveable(url) { mutableStateOf(false) }
    LaunchedEffect(playback.failed, playback.videoFrameRendered) {
        if (playback.failed) failed = true
        else if (playback.videoFrameRendered) failed = false
    }
    val playbackDescription = mediaPlaybackStatus(playback, stringResource(R.string.media_video))
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("video_player")
            .then(playback.visibilityModifier)
            .semantics { stateDescription = playbackDescription },
    ) {
        val landscape = maxWidth > maxHeight
        val bottomPadding = if (landscape || maxHeight < 360.dp) 8.dp else 16.dp
        playback.player?.let { player ->
            key(player) {
                AndroidView(
                    factory = { context ->
                        TextureView(context).also {
                            player.setVideoTextureView(it)
                        }
                    },
                    onRelease = {
                        if (playback.player === player) player.clearVideoTextureView(it)
                    },
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(minOf(maxWidth, maxHeight * playback.videoAspectRatio))
                        .aspectRatio(playback.videoAspectRatio)
                        .testTag("video_surface"),
                )
            }
        }
        if (!playback.videoFrameRendered) {
            if (fallbackPainter != null) Image(
                fallbackPainter,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().testTag("video_preview"),
                contentScale = ContentScale.Fit,
            )
            else if (previewUrl != null) AsyncImage(
                previewUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().testTag("video_preview"),
                contentScale = ContentScale.Fit,
            )
        }
        // Keep this above the video and below the controls. Drags still reach the pager.
        Box(
            Modifier
                .matchParentSize()
                .testTag("video_tap_target")
                .pointerInput(active, onTap) {
                    detectTapGestures { if (active) onTap() }
                },
        )
        if (failed) {
            Text(
                stringResource(R.string.media_video_load_failed),
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
        }
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(animationSpec = MediaViewerControlsFadeInSpec),
            exit = fadeOut(animationSpec = MediaViewerControlsFadeOutSpec),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                // Keep both the fixed buttons and their upward popups inside camera/cutout insets.
                .windowInsetsPadding(
                    WindowInsets.displayCutout
                        .union(WindowInsets.systemBarsIgnoringVisibility)
                        .only(WindowInsetsSides.Horizontal),
                )
                .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
                .padding(horizontal = if (landscape) 12.dp else 16.dp)
                .padding(bottom = bottomPadding),
        ) {
            Surface(
                modifier = Modifier
                    .testTag("video_controls")
                    .pointerInput(Unit) {
                        // Empty space and disabled buttons inside the control band must not hide it.
                        detectTapGestures { }
                    },
                shape = if (landscape) CircleShape else RoundedCornerShape(24.dp),
                color = VideoControlsBackground,
                contentColor = Color.White,
                border = BorderStroke(0.5.dp, VideoControlsBorder),
                shadowElevation = 4.dp,
            ) {
                Box(
                    Modifier.padding(
                        start = if (landscape) 6.dp else 14.dp,
                        end = if (landscape) 6.dp else 10.dp,
                        top = 4.dp,
                        bottom = if (landscape) 4.dp else 10.dp,
                    ),
                ) {
                    MediaPlaybackControls(
                        playback = playback,
                        label = stringResource(R.string.media_video),
                        compact = landscape,
                    )
                }
            }
        }
    }
}
