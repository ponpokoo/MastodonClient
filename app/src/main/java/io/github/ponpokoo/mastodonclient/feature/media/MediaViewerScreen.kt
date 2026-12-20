package io.github.ponpokoo.mastodonclient.feature.media

import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.CancellationSignal
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsAnimationControlListenerCompat
import androidx.core.view.WindowInsetsAnimationControllerCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MediaViewerScreen(media: List<MediaAttachment>, initialIndex: Int, onBack: () -> Unit) {
    if (media.isEmpty()) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val motion = remember(media, initialIndex) {
        MediaTransitionState().apply { open(media, initialIndex, "standalone", "standalone") }
    }
    Box(Modifier.fillMaxSize().onSizeChanged { motion.viewerSize = it }) {
        if (motion.active) MediaViewerContent(media, motion, onBack, drawBackdrop = true)
    }
}

private fun itemIsPlayback(media: MediaAttachment) = media.type in setOf("video", "gifv", "audio")
internal val MediaViewerPage = SemanticsPropertyKey<Int>("MediaViewerPage")
internal val MediaViewerScale = SemanticsPropertyKey<Float>("MediaViewerScale")
internal val MediaViewerOffset = SemanticsPropertyKey<Offset>("MediaViewerOffset")
internal val MediaViewerDismissOffset = SemanticsPropertyKey<Float>("MediaViewerDismissOffset")

internal val MediaViewerControlsFadeInSpec = tween<Float>(durationMillis = 220, easing = FastOutSlowInEasing)
internal val MediaViewerControlsFadeOutSpec = tween<Float>(durationMillis = 260, easing = FastOutSlowInEasing)

@Stable
private class ViewerZoomState {
    var scale by mutableFloatStateOf(1f)
    var offset by mutableStateOf(Offset.Zero)
    var viewport by mutableStateOf(IntSize.Zero)
}

// Production gesture values, integrated into the restored image transition.
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MediaViewerContent(
    media: List<MediaAttachment>,
    motion: MediaTransitionState,
    onBack: () -> Unit,
    drawBackdrop: Boolean = false,
    allowSave: Boolean = true,
    allowOverview: Boolean = true,
) {
    MediaTransitionAnimations(motion, onBack)
    val pager = rememberPagerState(initialPage = motion.page, pageCount = media::size)
    val canShowOverview = allowOverview && media.size > 1 && media.all { it.type == "image" }
    var overviewVisible by rememberSaveable(media) { mutableStateOf(false) }
    val zoomStates = media.map { image -> remember(image.id) { ViewerZoomState() } }
    val currentZoom = zoomStates[pager.currentPage]
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: context.findActivity()?.window
    val previousBarsAppearance = remember(window) { window?.let {
        WindowCompat.getInsetsController(it, it.decorView).let { controller ->
            controller.isAppearanceLightStatusBars to controller.isAppearanceLightNavigationBars
        }
    } }
    val active = remember(window) { AtomicBoolean(true) }
    var controlsVisible by remember { mutableStateOf(true) }
    var desiredVisible by remember { mutableStateOf(true) }
    var insetsAlpha by remember { mutableFloatStateOf(1f) }
    var barsRequestPending by remember { mutableStateOf(false) }
    var activeInsetsController by remember { mutableStateOf<WindowInsetsAnimationControllerCompat?>(null) }
    var activeUncontrolledTypes by remember { mutableIntStateOf(0) }
    var insetsAnimJob by remember { mutableStateOf<Job?>(null) }
    var barsCancellation by remember { mutableStateOf<CancellationSignal?>(null) }
    val barTypes = WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars()
    fun animateSystemBars(animController: WindowInsetsAnimationControllerCompat, targetVisible: Boolean) {
        insetsAnimJob?.cancel()
        val startAlpha = insetsAlpha
        val targetAlpha = if (targetVisible) 1f else 0f
        val spec = if (targetVisible) MediaViewerControlsFadeInSpec else MediaViewerControlsFadeOutSpec
        insetsAnimJob = scope.launch {
            if (startAlpha == targetAlpha) {
                if (animController.isReady) {
                    animController.setInsetsAndAlpha(animController.shownStateInsets, targetAlpha, 1f)
                    animController.finish(targetVisible)
                }
            } else {
                animate(
                    initialValue = startAlpha,
                    targetValue = targetAlpha,
                    animationSpec = spec,
                ) { value, _ ->
                    insetsAlpha = value
                    if (animController.isReady) {
                        val fraction = ((value - startAlpha) / (targetAlpha - startAlpha)).coerceIn(0f, 1f)
                        animController.setInsetsAndAlpha(animController.shownStateInsets, value, fraction)
                    }
                }
                if (animController.isReady) {
                    animController.finish(targetVisible)
                }
            }
            if (activeUncontrolledTypes != 0 && window != null) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                if (targetVisible) controller.show(activeUncontrolledTypes) else controller.hide(activeUncontrolledTypes)
            }
        }
    }
    fun setControlsVisible(visible: Boolean) {
        if (desiredVisible == visible) return
        desiredVisible = visible
        if (window == null) {
            controlsVisible = visible
            insetsAlpha = if (visible) 1f else 0f
            return
        }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (Build.VERSION.SDK_INT < 30) {
            controlsVisible = visible
            insetsAlpha = if (visible) 1f else 0f
            if (visible) controller.show(barTypes) else controller.hide(barTypes)
            return
        }
        val currentInsetsController = activeInsetsController
        if (currentInsetsController != null && currentInsetsController.isReady) {
            controlsVisible = visible
            animateSystemBars(currentInsetsController, visible)
            return
        }
        if (barsRequestPending) return
        barsRequestPending = true
        val cancellation = CancellationSignal()
        barsCancellation = cancellation
        controller.controlWindowInsetsAnimation(
            barTypes,
            -1L,
            null,
            cancellation,
            object : WindowInsetsAnimationControlListenerCompat {
                override fun onReady(animationController: WindowInsetsAnimationControllerCompat, types: Int) {
                    barsRequestPending = false
                    if (!active.get()) {
                        animationController.finish(true)
                        return
                    }
                    activeInsetsController = animationController
                    activeUncontrolledTypes = barTypes and types.inv()
                    val target = desiredVisible
                    controlsVisible = target
                    animateSystemBars(animationController, target)
                }
                override fun onFinished(animationController: WindowInsetsAnimationControllerCompat) {
                    if (activeInsetsController === animationController) activeInsetsController = null
                    barsRequestPending = false
                    barsCancellation = null
                    insetsAlpha = if (controlsVisible) 1f else 0f
                    if (active.get() && desiredVisible != controlsVisible) {
                        val pending = desiredVisible
                        desiredVisible = controlsVisible
                        setControlsVisible(pending)
                    }
                }
                override fun onCancelled(animationController: WindowInsetsAnimationControllerCompat?) {
                    insetsAnimJob?.cancel()
                    if (activeInsetsController === animationController) activeInsetsController = null
                    barsRequestPending = false
                    barsCancellation = null
                    if (!active.get()) return
                    controlsVisible = desiredVisible
                    insetsAlpha = if (desiredVisible) 1f else 0f
                    if (desiredVisible) controller.show(barTypes) else controller.hide(barTypes)
                }
            },
        )
    }
    LaunchedEffect(pager.currentPage) {
        if (media[pager.currentPage].type in setOf("video", "gifv")) {
            setControlsVisible(true)
        }
    }
    DisposableEffect(window) {
        window?.let { WindowCompat.getInsetsController(it, it.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        } }
        onDispose {
            active.set(false)
            insetsAnimJob?.cancel()
            barsCancellation?.cancel()
            activeInsetsController?.takeIf { it.isReady }?.finish(true)
            activeInsetsController = null
            window?.let {
                WindowCompat.getInsetsController(it, it.decorView).apply {
                    show(barTypes)
                    previousBarsAppearance?.let { saved ->
                        isAppearanceLightStatusBars = saved.first
                        isAppearanceLightNavigationBars = saved.second
                    }
                }
            }
        }
    }
    fun closeViewer(fromDrag: Boolean = false, velocityY: Float = 0f) {
        motion.close(pager.currentPage, fromDrag, currentZoom.scale,
            currentZoom.offset + Offset(-pager.currentPageOffsetFraction * motion.viewerSize.width, 0f), velocityY)
    }
    BackHandler(enabled = motion.active) {
        if (overviewVisible) overviewVisible = false else closeViewer()
    }
    LaunchedEffect(pager.settledPage, pager.isScrollInProgress) {
        if (!pager.isScrollInProgress && motion.phase == MediaPhase.Viewing) {
            motion.page = pager.settledPage
            motion.selectedKey = motion.imageKey(media[pager.settledPage])
            zoomStates.forEachIndexed { page, zoom ->
                if (page != pager.settledPage) { zoom.scale = 1f; zoom.offset = Offset.Zero }
            }
        }
    }
    LaunchedEffect(motion.phase) {
        if (motion.phase == MediaPhase.Closing) setControlsVisible(true)
    }
    var pendingSaveSource by remember { mutableStateOf<String?>(null) }
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { destination ->
        val source = pendingSaveSource
        pendingSaveSource = null
        if (destination != null && source != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        require(source.toUri().scheme == "https")
                        URL(source).openStream().use { input ->
                            context.contentResolver.openOutputStream(destination)?.use { output ->
                                input.copyTo(output)
                            } ?: error("保存先を開けません")
                        }
                    }.isSuccess
                }
                Toast.makeText(context, if (saved) R.string.media_viewer_saved else R.string.media_viewer_save_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }
    var returnJob by remember { mutableStateOf<Job?>(null) }
    val viewportHeight = motion.viewerSize.height.toFloat().coerceAtLeast(1f)
    val interactive = motion.phase == MediaPhase.Viewing && !overviewVisible
    val dismissEnabled = !overviewVisible && motion.phase in listOf(MediaPhase.Opening, MediaPhase.Viewing)
    val drawPager = drawBackdrop || motion.phase == MediaPhase.Viewing || motion.transitionPainter == null
    val controlsAlpha = motion.visibleBackdropAlpha
    DisposableEffect(interactive) {
        if (!interactive) returnJob?.cancel()
        onDispose { }
    }
    Box(Modifier.fillMaxSize().background(if (drawBackdrop) Color.Black.copy(alpha = motion.visibleBackdropAlpha) else Color.Transparent).testTag("media_viewer")
                // Observe in stationary window coordinates, outside the translated pager.
                // Keep the same detector as the picture finishes opening.
                .pointerInput(pager.currentPage, dismissEnabled, viewportHeight) {
                    if (!dismissEnabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(down.uptimeMillis, down.position)
                        returnJob?.cancel()
                        var eligible = currentZoom.scale <= MIN_DISMISS_SCALE
                        var dragging = false
                        var distance = Offset.Zero
                        motion.dragOffset = 0f
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.first()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val delta = change.position - change.previousPosition
                            // The image/pager get first refusal. After vertical slop, consume only
                            // one-finger movement; a second finger still takes over for pinch.
                            if (event.changes.size > 1 || currentZoom.scale > MIN_DISMISS_SCALE ||
                                (change.isConsumed && delta != Offset.Zero)) eligible = false
                            // Track an already-down finger, but only move the picture once
                            // it fills the screen, even while the original image is loading.
                            if (motion.progress.value < 1f) {
                                distance = Offset.Zero
                                continue
                            }
                            distance += delta
                            if (eligible && !dragging && distance.getDistance() > viewConfiguration.touchSlop) {
                                dragging = distance.y > abs(distance.x)
                                if (!dragging) eligible = false
                            }
                            motion.dragOffset = if (eligible && dragging) (distance.y - viewConfiguration.touchSlop).coerceAtLeast(0f) else 0f
                            if (eligible && dragging && delta != Offset.Zero) change.consume()
                        } while (event.changes.any { it.pressed })
                        if (eligible && dragging && motion.dragOffset >= viewportHeight * DISMISS_THRESHOLD) {
                            closeViewer(fromDrag = true, velocityY = velocityTracker.calculateVelocity().y)
                        }
                        else returnJob = scope.launch {
                            animate(motion.dragOffset, 0f, animationSpec = MediaReturnAnimation) {
                                value, _ -> motion.dragOffset = value
                            }
                        }
                    }
                }.semantics {
                    this[MediaViewerPage] = pager.currentPage
                    this[MediaViewerScale] = currentZoom.scale
                    this[MediaViewerOffset] = currentZoom.offset
                    this[MediaViewerDismissOffset] = motion.dragOffset
                }) {
        HorizontalPager(pager,
            Modifier.fillMaxSize().graphicsLayer { translationY = motion.dragOffset; alpha = if (!drawPager || overviewVisible) 0f else if (motion.phase == MediaPhase.Closing && (drawBackdrop || motion.transitionPainter == null)) motion.progress.value else 1f }
                .semantics { if (!drawPager || overviewVisible) hideFromAccessibility() },
            userScrollEnabled = interactive && currentZoom.scale <= MIN_DISMISS_SCALE, beyondViewportPageCount = 1,
        ) { page ->
            val item = media[page]
            when (item.type) {
                "audio" -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    AudioPlayer(item, active = page == pager.currentPage)
                }
                "video", "gifv" -> VideoPlayer(item.url, loop = item.type == "gifv",
                    active = page == pager.currentPage && motion.phase != MediaPhase.Closing,
                    controlsVisible = controlsVisible && page == pager.currentPage && interactive,
                    onTap = { setControlsVisible(!desiredVisible) },
                    fallbackPainter = motion.fallbackPainter(item), previewUrl = item.previewUrl)
                else -> ZoomableImage(item.url ?: item.previewUrl.orEmpty(), item.previewUrl, item.description,
                    item.cacheRevision, item.isAccountAvatar, zoomStates[page], enabled = interactive, fallbackPainter = motion.fallbackPainter(item),
                    onDisplayed = { painter -> motion.reportImageReady(item.id, painter) },
                    onTap = { setControlsVisible(!desiredVisible) })
            }
        }
        if (overviewVisible) {
            MediaImageOverview(media, pager.currentPage, Modifier.fillMaxSize().mediaOverlay(1.5f) { motion.active }) { index ->
                scope.launch {
                    zoomStates[index].scale = 1f
                    zoomStates[index].offset = Offset.Zero
                    pager.scrollToPage(index)
                    overviewVisible = false
                }
            }
        }
        AnimatedVisibility(
            visible = controlsVisible || overviewVisible,
            enter = fadeIn(animationSpec = MediaViewerControlsFadeInSpec),
            exit = fadeOut(animationSpec = MediaViewerControlsFadeOutSpec),
            modifier = Modifier.fillMaxSize().mediaOverlay(2f) { motion.active },
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .windowInsetsTopHeight(WindowInsets.statusBarsIgnoringVisibility)
                        .background(MediaViewerStatusBarScrim.copy(alpha = 0.55f * controlsAlpha)),
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.displayCutout
                                .union(WindowInsets.systemBarsIgnoringVisibility)
                                .only(WindowInsetsSides.Horizontal),
                        )
                        .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MediaViewerControlButton(
                        onClick = { if (overviewVisible) overviewVisible = false else closeViewer() },
                        enabled = motion.phase in listOf(MediaPhase.Opening, MediaPhase.Viewing),
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = if (overviewVisible) stringResource(R.string.media_viewer_back_to_image) else stringResource(R.string.action_close),
                        modifier = Modifier
                            .graphicsLayer { alpha = controlsAlpha }
                            .testTag("media_viewer_close"),
                    )
                    if (overviewVisible) {
                        Text(
                            stringResource(R.string.media_viewer_list_title),
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (!overviewVisible) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (canShowOverview) {
                                MediaViewerControlButton(
                                    onClick = {
                                        returnJob?.cancel()
                                        motion.dragOffset = 0f
                                        overviewVisible = true
                                    },
                                    enabled = interactive && !pager.isScrollInProgress,
                                    icon = Icons.Rounded.GridView,
                                    contentDescription = stringResource(R.string.media_viewer_open_overview),
                                    modifier = Modifier.graphicsLayer { alpha = controlsAlpha },
                                )
                            }
                            if (allowSave) {
                                MediaViewerControlButton(
                                    onClick = {
                                        val item = media[pager.currentPage]
                                        val source = item.url ?: item.previewUrl
                                        if (source != null) {
                                            pendingSaveSource = source
                                            val path = source.toUri().lastPathSegment.orEmpty().substringBefore('?')
                                            val extension = path.substringAfterLast('.', "").lowercase()
                                                .takeIf { it.isNotBlank() && it.length <= 5 }
                                                ?: if (item.type == "video" || item.type == "gifv") "mp4" else "jpg"
                                            val baseName = path.substringBeforeLast('.', "media-${item.id}")
                                                .takeIf { it.isNotBlank() } ?: "media-${item.id}"
                                            saveLauncher.launch("$baseName.$extension")
                                        }
                                    },
                                    enabled = interactive,
                                    icon = Icons.Rounded.Download,
                                    contentDescription = stringResource(R.string.media_viewer_save),
                                    modifier = Modifier.graphicsLayer { alpha = controlsAlpha },
                                )
                            }
                        }
                    }
                }
                if (!overviewVisible && media.size > 1) {
                    Surface(
                        modifier = (
                            if (itemIsPlayback(media[pager.currentPage])) {
                                Modifier.align(Alignment.TopCenter)
                                    .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                                    .padding(top = 18.dp)
                            } else {
                                Modifier.align(Alignment.BottomCenter)
                                    .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
                                    .padding(bottom = 24.dp)
                            }
                        ).graphicsLayer { alpha = controlsAlpha },
                        shape = CircleShape,
                        color = MediaViewerControlBackground,
                        contentColor = Color.White,
                        border = BorderStroke(0.5.dp, MediaViewerControlBorder),
                    ) {
                        Text(
                            "${pager.currentPage + 1} / ${media.size}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomableImage(
    url: String,
    previewUrl: String?,
    description: String?,
    cacheRevision: Long,
    isAccountAvatar: Boolean,
    zoom: ViewerZoomState,
    enabled: Boolean,
    fallbackPainter: Painter?,
    onDisplayed: (Painter?) -> Unit,
    onTap: () -> Unit,
) {
    var sourceSize by remember(url) { mutableStateOf(fallbackPainter?.intrinsicSize ?: Size.Unspecified) }
    var originalLoaded by remember(url) { mutableStateOf(false) }
    var imageFailed by rememberSaveable(url, cacheRevision) { mutableStateOf(false) }
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnDisplayed by rememberUpdatedState(onDisplayed)
    val fallback = fallbackPainter
    var displayedPainter by remember(url) { mutableStateOf<Painter?>(null) }
    LaunchedEffect(originalLoaded) {
        if (originalLoaded) {
            // Coil success can precede the first draw. Keep the transition cover for that frame.
            withFrameNanos { }
            currentOnDisplayed(displayedPainter)
        }
    }
    val scope = rememberCoroutineScope()
    var settleJob by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(enabled) {
        if (!enabled) settleJob?.cancel()
        onDispose { }
    }
    fun boundedOffset(candidate: Offset, newScale: Float): Offset {
        val viewportWidth = zoom.viewport.width.toFloat()
        val viewportHeight = zoom.viewport.height.toFloat()
        if (viewportWidth <= 0f || viewportHeight <= 0f ||
            !sourceSize.width.isFinite() || !sourceSize.height.isFinite() ||
            sourceSize.width <= 0f || sourceSize.height <= 0f
        ) return Offset.Zero
        val fit = minOf(viewportWidth / sourceSize.width, viewportHeight / sourceSize.height)
        val maxX = ((sourceSize.width * fit * newScale - viewportWidth) / 2f).coerceAtLeast(0f)
        val maxY = ((sourceSize.height * fit * newScale - viewportHeight) / 2f).coerceAtLeast(0f)
        return Offset(candidate.x.coerceIn(-maxX, maxX), candidate.y.coerceIn(-maxY, maxY))
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (!originalLoaded && fallback == null && previewUrl != null && previewUrl != url) {
            AsyncImage(
                model = if (isAccountAvatar) io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel(previewUrl)
                    else io.github.ponpokoo.mastodonclient.feature.common.profileHeaderModel(previewUrl, cacheRevision),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        }
        AsyncImage(
            model = if (isAccountAvatar) io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel(url)
                else io.github.ponpokoo.mastodonclient.feature.common.profileHeaderModel(url, cacheRevision),
            contentDescription = description ?: stringResource(R.string.media_image_attachment),
            placeholder = fallback,
            error = fallback,
            onSuccess = {
                imageFailed = false
                originalLoaded = true
                sourceSize = it.painter.intrinsicSize
                displayedPainter = it.painter
            },
            onError = {
                imageFailed = true
                sourceSize = fallback?.intrinsicSize ?: Size.Unspecified
                displayedPainter = fallback
                originalLoaded = true
            },
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { zoom.viewport = it }
                .graphicsLayer(
                    scaleX = zoom.scale,
                    scaleY = zoom.scale,
                    translationX = zoom.offset.x,
                    translationY = zoom.offset.y,
                )
                .pointerInput(url, enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onTap = { currentOnTap() },
                        onDoubleTap = { tapPosition ->
                            settleJob?.cancel()
                            if (zoom.scale > 1f) {
                                zoom.scale = 1f
                                zoom.offset = Offset.Zero
                            } else {
                                zoom.scale = DOUBLE_TAP_SCALE
                                zoom.offset = boundedOffset(Offset(
                                    x = (zoom.viewport.width / 2f - tapPosition.x) * (DOUBLE_TAP_SCALE - 1f),
                                    y = (zoom.viewport.height / 2f - tapPosition.y) * (DOUBLE_TAP_SCALE - 1f),
                                ), DOUBLE_TAP_SCALE)
                            }
                        },
                    )
                }
                .pointerInput(url, enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        settleJob?.cancel()
                        var panDistance = Offset.Zero
                        var panning = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressedPointers = event.changes.count { it.pressed }
                            val isPinching = pressedPointers >= 2
                            val isPanningZoomedImage = zoom.scale > 1f && pressedPointers > 0
                            var panChange = event.calculatePan()
                            if (isPinching) {
                                // Keep an established pinch active when one finger is lifted.
                                panning = true
                            } else if (isPanningZoomedImage && !panning) {
                                // Pointer coordinates are inside the scaled layer. Compare slop
                                // in screen pixels so zoom does not change the drag threshold.
                                panDistance += panChange * zoom.scale
                                val distance = panDistance.getDistance()
                                if (distance > viewConfiguration.touchSlop) {
                                    panning = true
                                    panChange = panDistance * (1f - viewConfiguration.touchSlop / distance) / zoom.scale
                                }
                            }
                            if (isPinching || (isPanningZoomedImage && panning)) {
                                val zoomChange = if (isPinching) event.calculateZoom() else 1f
                                val nextScale = (zoom.scale * zoomChange).coerceIn(MIN_SCALE, MAX_SCALE)
                                zoom.scale = nextScale
                                zoom.offset = if (nextScale <= 1f) {
                                    Offset.Zero
                                } else {
                                    boundedOffset(zoom.offset + panChange * PAN_SPEED_MULTIPLIER, nextScale)
                                }
                                if (isPinching || panChange != Offset.Zero) {
                                    event.changes.forEach { change -> change.consume() }
                                }
                            }
                            if (event.changes.none { it.pressed }) {
                                if (zoom.scale < 1f) {
                                    val start = zoom.scale
                                    settleJob = scope.launch {
                                        animate(start, 1f) { value, _ -> zoom.scale = value }
                                        zoom.offset = Offset.Zero
                                    }
                                }
                                break
                            }
                        }
                    }
                },
            contentScale = ContentScale.Fit,
        )
        if (imageFailed) {
            Text(
                stringResource(R.string.media_image_load_failed),
                modifier = Modifier.padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MediaViewerControlButton(
    onClick: () -> Unit,
    enabled: Boolean,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    OutlinedIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(40.dp),
        shapes = IconButtonDefaults.shapes(
            shape = CircleShape,
            pressedShape = RoundedCornerShape(12.dp),
        ),
        colors = IconButtonDefaults.outlinedIconButtonColors(
            containerColor = MediaViewerControlBackground,
            contentColor = Color.White,
            disabledContainerColor = MediaViewerControlBackground.copy(alpha = 0.45f),
            disabledContentColor = Color.White.copy(alpha = 0.45f),
        ),
        border = BorderStroke(0.5.dp, MediaViewerControlBorder),
    ) {
        Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(22.dp))
    }
}

private val MediaViewerControlBackground = Color(0xFF202027).copy(alpha = 0.78f)
private val MediaViewerControlBorder = Color.White.copy(alpha = 0.14f)
private val MediaViewerStatusBarScrim = Color(0xFF202027)

private const val PAN_SPEED_MULTIPLIER = 2.25f
private const val MAX_SCALE = 5f
private const val MIN_SCALE = 0.5f
private const val DOUBLE_TAP_SCALE = 2.5f
private const val MIN_DISMISS_SCALE = 1.01f
private const val DISMISS_THRESHOLD = 0.12f
internal const val BACKDROP_FADE_SPEED = 1.5f

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
