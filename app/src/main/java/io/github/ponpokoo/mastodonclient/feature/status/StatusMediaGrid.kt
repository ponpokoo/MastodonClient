package io.github.ponpokoo.mastodonclient.feature.status

import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.ponpokoo.mastodonclient.feature.media.mediaTransitionThumbnail
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.DpSize
import coil3.compose.AsyncImage
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.feature.media.AudioPlayer
import io.github.ponpokoo.mastodonclient.feature.media.InlineVideo
import io.github.ponpokoo.mastodonclient.core.preferences.ThumbnailSize
import io.github.ponpokoo.mastodonclient.core.preferences.AutoplayPolicy
import io.github.ponpokoo.mastodonclient.feature.common.LocalReadingSettings
import io.github.ponpokoo.mastodonclient.feature.timeline.croppedThumbnailRowSizes
import io.github.ponpokoo.mastodonclient.feature.timeline.fittedThumbnailRowSizes

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MediaGrid(
    attachments: List<MediaAttachment>,
    onMediaClick: ((List<MediaAttachment>, Int) -> Unit)?,
    thumbnailSize: ThumbnailSize = ThumbnailSize.Standard,
    gifAutoplay: AutoplayPolicy,
    videoAutoplay: AutoplayPolicy = AutoplayPolicy.Never,
    audioAuthorAvatarUrl: String? = null,
    useTimelineImagePreviews: Boolean = false,
    onHideMedia: (() -> Unit)? = null,
    onRevealMedia: (() -> Unit)? = null,
    revealMediaLabel: String = stringResource(R.string.filter_warning_show_media),
) {
    val mediaSourceGroup = io.github.ponpokoo.mastodonclient.feature.media.rememberMediaSourceGroup()
    val sessionKey = LocalReadingSettings.current.transientSessionKey
    val context = LocalContext.current
    val density = LocalDensity.current
    val thumbnailMaxHeight = when (thumbnailSize) {
        ThumbnailSize.Compact -> if (attachments.size == 1) 180.dp else 220.dp
        ThumbnailSize.Standard -> null
    }
    val displayedAttachments = attachments.take(4)
    val needsWifiCheck = displayedAttachments.any {
        (it.type == "gifv" && gifAutoplay == AutoplayPolicy.WifiOnly) ||
            (it.type == "video" && videoAutoplay == AutoplayPolicy.WifiOnly)
    }
    val onWifi = if (needsWifiCheck) isWifiConnected(context) else false
    val imageKeys = displayedAttachments.map { Triple(it.id, it.url, it.previewUrl) }
    var loadedAspectRatios by remember(imageKeys) { mutableStateOf<Map<String, Float>>(emptyMap()) }
    val rows = buildList {
        val visual = mutableListOf<MediaAttachment>()
        fun flush() { addAll(visual.chunked(2)); visual.clear() }
        displayedAttachments.forEach { media ->
            if (media.type == "audio") { flush(); add(listOf(media)) } else visual.add(media)
        }
        flush()
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val rowMaxWidth = maxWidth
        val rowFrames = rows.map { rowItems ->
            if (rowItems.singleOrNull()?.type == "audio") {
                listOf(DpSize(rowMaxWidth, (rowMaxWidth / 1.67f).coerceAtLeast(220.dp).coerceAtMost(maxHeight)))
            } else {
                val aspectRatios = rowItems.map { loadedAspectRatios[it.id] ?: it.aspectRatio }
                if (thumbnailSize == ThumbnailSize.Standard && rowItems.all { it.type == "image" }) {
                    croppedThumbnailRowSizes(aspectRatios, rowMaxWidth, 400.dp, 8.dp)
                } else {
                    fittedThumbnailRowSizes(aspectRatios, rowMaxWidth, thumbnailMaxHeight, 8.dp)
                }
            }
        }
        val motionScheme = MaterialTheme.motionScheme
        AnimatedContent(
            targetState = onRevealMedia != null,
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = if (attachments.size == 1) Alignment.TopCenter else Alignment.TopStart,
            transitionSpec = {
                fadeIn(animationSpec = motionScheme.fastEffectsSpec()) togetherWith
                    fadeOut(animationSpec = motionScheme.fastEffectsSpec())
            },
            label = "mediaSensitiveReveal",
        ) { hidden ->
            if (hidden) {
                // Share the revealed layout without loading hidden images or starting players.
                val hasUnknownDimensions = displayedAttachments.any { media ->
                    media.type != "audio" && (loadedAspectRatios[media.id] ?: media.aspectRatio)
                        ?.let { it.isFinite() && it > 0f } != true
                }
                // Keep the legacy placeholder until metadata or a revealed image supplies dimensions.
                val width = if (hasUnknownDimensions) rowMaxWidth else rowFrames.maxOf { frames ->
                    frames.fold(0.dp) { total, frame -> total + frame.width } + 8.dp * (frames.size - 1)
                }
                val height = if (hasUnknownDimensions) 144.dp else
                    rowFrames.fold(0.dp) { total, frames -> total + frames.maxOf { it.height } } +
                    8.dp * (rowFrames.size - 1)
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = if (attachments.size == 1) Alignment.TopCenter else Alignment.TopStart,
                ) {
                    SensitiveMediaPlaceholder(
                        label = revealMediaLabel,
                        onReveal = { onRevealMedia?.invoke() },
                        enabled = onRevealMedia != null,
                        modifier = Modifier.size(width, height),
                    )
                }
            } else {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEachIndexed { rowIndex, rowItems ->
                        if (rowItems.singleOrNull()?.type == "audio") {
                            val media = rowItems.single()
                            key(media.id, media.url) {
                                Box {
                                    AudioPlayer(media, authorAvatarUrl = audioAuthorAvatarUrl ?: media.authorAvatarUrl)
                                    if (rowIndex == 0 && onHideMedia != null) {
                                        MediaHideButton(onHideMedia, Modifier.align(Alignment.TopEnd))
                                    }
                                }
                            }
                        } else {
                            val cropImageRow = thumbnailSize == ThumbnailSize.Standard && rowItems.all { it.type == "image" }
                            val frames = rowFrames[rowIndex]
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (attachments.size == 1) Arrangement.Center else Arrangement.spacedBy(8.dp),
                            ) {
                                rowItems.forEachIndexed { index, media ->
                                    val mediaIndex = attachments.indexOf(media)
                                    val remainingCount = if (mediaIndex == 3) (attachments.size - 4).coerceAtLeast(0) else 0
                                    val viewerIndex = if (remainingCount > 0) 4 else mediaIndex
                                    val viewerTarget = attachments[viewerIndex]
                                    key(sessionKey, media.id, media.url, media.previewUrl) {
                                        var previewFailed by rememberSaveable { mutableStateOf(false) }
                                        val imageUrl = if (media.type == "image") {
                                            if (useTimelineImagePreviews && !previewFailed) with(density) {
                                                media.timelineImageUrl(frames[index].width.toPx(), frames[index].height.toPx(), cropImageRow)
                                            } else media.url ?: media.previewUrl
                                        } else {
                                            media.previewUrl ?: media.url
                                        }
                                        val usingPreview = media.type == "image" && useTimelineImagePreviews && media.url != null &&
                                            imageUrl != media.url && imageUrl == media.previewUrl
                                        var imageFailed by rememberSaveable { mutableStateOf(false) }
                                        var displayedPainter by remember(imageUrl) {
                                            mutableStateOf<androidx.compose.ui.graphics.painter.Painter?>(null)
                                        }
                                        androidx.compose.runtime.SideEffect {
                                            displayedPainter?.let { mediaSourceGroup.displayed(media, it) }
                                        }
                                        val onDimensionsKnown: (Int, Int) -> Unit = { width, height ->
                                            if (width > 0 && height > 0) {
                                                loadedAspectRatios = loadedAspectRatios + (media.id to width.toFloat() / height)
                                            }
                                        }
                                        Box(
                                            modifier = Modifier.size(frames[index])
                                                .mediaTransitionThumbnail(media, mediaSourceGroup, cropped = cropImageRow, cornerRadiusDp = 12f)
                                                .clip(RoundedCornerShape(12.dp))
                                                .testTag("media_attachment")
                                                .then(
                                                    if (onMediaClick == null || viewerTarget.url == null) Modifier else {
                                                        Modifier.clickable(onClickLabel = if (remainingCount > 0) pluralStringResource(R.plurals.post_show_remaining_images, remainingCount, remainingCount) else null) {
                                                            mediaSourceGroup.prepare(viewerTarget)
                                                            // Older cached posts have no avatar context on attachments.
                                                            val viewerMedia = attachments.map { item ->
                                                                if (item.type == "audio") item.copy(authorAvatarUrl = audioAuthorAvatarUrl ?: item.authorAvatarUrl)
                                                                else item
                                                            }
                                                            onMediaClick(viewerMedia, viewerIndex)
                                                        }
                                                    },
                                                )
                                                .background(MaterialTheme.colorScheme.surfaceVariant),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            val autoplay = when (media.type) {
                                                "gifv" -> shouldAutoplay(gifAutoplay, onWifi)
                                                "video" -> shouldAutoplay(videoAutoplay, onWifi)
                                                else -> false
                                            }
                                            if (autoplay && media.url != null) {
                                                // Keep a preview available for the full-screen transition even
                                                // while the inline player owns the visible thumbnail surface.
                                                AsyncImage(model = media.previewUrl, contentDescription = null,
                                                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit,
                                                    onSuccess = { displayedPainter = it.painter })
                                                InlineVideo(media.url, loop = media.type == "gifv", onDimensionsKnown = onDimensionsKnown)
                                            } else {
                                                AsyncImage(
                                                    model = imageUrl,
                                                    contentDescription = media.description ?: stringResource(R.string.compose_attachment_media),
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = if (cropImageRow) ContentScale.Crop else ContentScale.Fit,
                                                    onSuccess = {
                                                        imageFailed = false
                                                        // Preview rounding/cropping must not change the original thumbnail geometry.
                                                        if (!usingPreview || media.aspectRatio == null) {
                                                            onDimensionsKnown(it.result.image.width, it.result.image.height)
                                                        }
                                                        displayedPainter = it.painter
                                                    },
                                                    onError = {
                                                        if (media.type == "image" && usingPreview) {
                                                            previewFailed = true
                                                        } else {
                                                            imageFailed = true
                                                        }
                                                    },
                                                )
                                            }
                                            if (!autoplay && imageFailed) {
                                                Text(
                                                    if (media.type in setOf("video", "gifv")) stringResource(R.string.media_video_load_failed)
                                                    else stringResource(R.string.media_image_load_failed),
                                                    modifier = Modifier.padding(8.dp),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    textAlign = TextAlign.Center,
                                                )
                                            }
                                            if (!autoplay && !imageFailed && (media.type == "video" || media.type == "gifv")) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Box(
                                                        modifier = Modifier.size(40.dp)
                                                            .background(Color.Black.copy(alpha = 0.45f), CircleShape),
                                                    )
                                                    Icon(
                                                        Icons.Outlined.PlayCircle,
                                                        contentDescription = stringResource(R.string.media_video),
                                                        modifier = Modifier.size(48.dp),
                                                        tint = Color.White,
                                                    )
                                                }
                                            }
                                            if (remainingCount > 0) {
                                                Box(
                                                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = .5f)),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(pluralStringResource(R.plurals.post_remaining_images_badge, remainingCount, remainingCount), color = Color.White,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold)
                                                }
                                            }
                                            if (rowIndex == 0 && index == rowItems.lastIndex && onHideMedia != null) {
                                                MediaHideButton(onHideMedia, Modifier.align(Alignment.TopEnd))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SensitiveMediaPlaceholder(
    label: String,
    onReveal: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val cardCorner by animateDpAsState(
        targetValue = if (pressed) 12.dp else 16.dp,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "sensitiveMediaCardCorner",
    )
    val pillCorner by animateDpAsState(
        targetValue = if (pressed) 9.dp else 14.dp,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "sensitiveMediaPillCorner",
    )
    val cardShape = RoundedCornerShape(cardCorner)

    Surface(
        modifier = modifier
            .clip(cardShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = onReveal,
            ),
        shape = cardShape,
        color = colors.surfaceContainer,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            val narrow = maxWidth < 140.dp
            val outerPadding = if (narrow) 4.dp else 8.dp
            val horizontalPillPadding = when {
                maxWidth < 80.dp -> 4.dp
                narrow -> 8.dp
                else -> 14.dp
            }
            val verticalPillPadding = if (narrow || maxHeight < 64.dp) 4.dp else 7.dp
            Box(
                modifier = Modifier.fillMaxSize().padding(outerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(pillCorner),
                    color = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                ) {
                    Text(
                        text = label,
                        modifier = Modifier.padding(horizontal = horizontalPillPadding, vertical = verticalPillPadding),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MediaHideButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pillCorner by animateDpAsState(
        targetValue = if (pressed) 9.dp else 14.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "mediaHideCorner",
    )
    val pillShape = RoundedCornerShape(pillCorner)
    // Anchor the compact pill at the top-right of the 48 dp touch target so taps
    // on the transparent margin still hide media instead of opening the thumbnail.
    Box(
        modifier = modifier
            .padding(4.dp)
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.TopEnd,
    ) {
        Surface(
            shape = pillShape,
            color = Color(0xFF18181E).copy(alpha = 0.78f),
            contentColor = Color.White,
            modifier = Modifier
                .heightIn(min = 28.dp)
                .clip(pillShape)
                .indication(interactionSource, ripple()),
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.post_hide_media),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

private fun shouldAutoplay(policy: AutoplayPolicy, onWifi: Boolean): Boolean = when (policy) {
    AutoplayPolicy.Always -> true
    AutoplayPolicy.Never -> false
    AutoplayPolicy.WifiOnly -> onWifi
}

private fun isWifiConnected(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork)
    return capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
}
