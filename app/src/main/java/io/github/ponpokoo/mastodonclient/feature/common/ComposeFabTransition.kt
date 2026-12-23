package io.github.ponpokoo.mastodonclient.feature.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import java.util.UUID
import kotlin.math.roundToInt

internal enum class ComposeOverlayPhase { Closed, Opening, Open, Closing }

internal val ComposeOverlayPhaseKey = SemanticsPropertyKey<String>("ComposeOverlayPhase")
internal val ComposeOverlayProgressKey = SemanticsPropertyKey<Float>("ComposeOverlayProgress")
internal val ComposeOverlayBoundsKey = SemanticsPropertyKey<Rect>("ComposeOverlayBounds")

internal val LocalComposeOverlayState = staticCompositionLocalOf<ComposeOverlayState?> { null }

/**
 * Same-window overlay controller for expanding the home compose FAB into the composer screen
 * and collapsing it back along the exact inverse curve.
 */
@Stable
internal class ComposeOverlayState {
    var phase by mutableStateOf(ComposeOverlayPhase.Closed)
        internal set
    var sessionKey by mutableStateOf("")
        private set
    var routeId by mutableStateOf("")
        private set
    var instanceId by mutableStateOf("")
        private set
    val progress = Animatable(0f)

    var fabBoundsInRoot by mutableStateOf<Rect?>(null)
    var fabCornerRadiusDp by mutableFloatStateOf(20f)
    var fabContainerColor by mutableStateOf<Color?>(null)
    var originBounds by mutableStateOf<Rect?>(null)
        private set
    var originCornerRadiusDp by mutableFloatStateOf(20f)
        private set
    var originContainerColor by mutableStateOf<Color?>(null)
        private set
    var closingFallback by mutableStateOf(false)
        private set
    var viewportSize by mutableStateOf(IntSize.Zero)

    val active: Boolean get() = phase != ComposeOverlayPhase.Closed
    val isReadyForInput: Boolean
        get() = phase == ComposeOverlayPhase.Open ||
            (phase == ComposeOverlayPhase.Opening && progress.value >= 0.55f)
    val hidesSourceFab: Boolean get() = phase == ComposeOverlayPhase.Opening && !closingFallback &&
        (fabBoundsInRoot != null || originBounds != null)

    fun openFromFab(session: String, route: String) {
        if (active) return
        val anchor = fabBoundsInRoot?.takeUnless { it.isEmpty }
        originBounds = anchor
        originCornerRadiusDp = fabCornerRadiusDp
        originContainerColor = fabContainerColor
        closingFallback = anchor == null
        sessionKey = session
        routeId = route
        instanceId = UUID.randomUUID().toString()
        phase = ComposeOverlayPhase.Opening
    }

    fun close(byDrag: Boolean = false) {
        if (phase !in listOf(ComposeOverlayPhase.Opening, ComposeOverlayPhase.Open)) return
        if (byDrag) {
            clear()
            return
        }
        closingFallback = false
        phase = ComposeOverlayPhase.Closing
    }

    fun clear() {
        phase = ComposeOverlayPhase.Closed
        sessionKey = ""
        routeId = ""
        instanceId = ""
        originBounds = null
        closingFallback = false
    }

    fun validateScope(session: String?, route: String?, sessionReady: Boolean = true) {
        if (active && ((route != null && routeId != route) || (sessionReady && sessionKey != session))) {
            clear()
        }
    }

    companion object {
        val Saver: Saver<ComposeOverlayState, Any> = listSaver(
            save = {
                listOf(
                    it.phase in listOf(ComposeOverlayPhase.Opening, ComposeOverlayPhase.Open),
                    it.sessionKey,
                    it.routeId,
                    it.instanceId,
                )
            },
            restore = { saved ->
                ComposeOverlayState().apply {
                    val wasOpen = saved[0] as Boolean
                    val savedInstance = saved[3] as String
                    if (wasOpen && savedInstance.isNotEmpty()) {
                        sessionKey = saved[1] as String
                        routeId = saved[2] as String
                        instanceId = savedInstance
                        phase = ComposeOverlayPhase.Open
                    }
                }
            },
        )
    }
}

@Composable
internal fun rememberComposeOverlayState(): ComposeOverlayState =
    rememberSaveable(saver = ComposeOverlayState.Saver) { ComposeOverlayState() }

@Composable
internal fun Modifier.composeFabAnchor(
    cornerRadiusDp: Float,
    containerColor: Color? = null,
    visible: Boolean,
): Modifier {
    val overlay = LocalComposeOverlayState.current ?: return this
    SideEffect {
        if (visible) {
            overlay.fabCornerRadiusDp = cornerRadiusDp
            if (containerColor != null) overlay.fabContainerColor = containerColor
        }
    }
    DisposableEffect(overlay, visible) {
        if (!visible) overlay.fabBoundsInRoot = null
        onDispose { overlay.fabBoundsInRoot = null }
    }
    return this
        .onGloballyPositioned { coords ->
            overlay.fabBoundsInRoot = if (visible && coords.isAttached) coords.boundsInRoot() else null
        }
        .graphicsLayer {
            alpha = if (overlay.hidesSourceFab) 0f else 1f
        }
}

@Composable
internal fun ComposeOverlayHost(
    state: ComposeOverlayState,
    sessionKey: String? = "standalone",
    routeId: String? = "standalone",
    sessionReady: Boolean = true,
    onClosed: (String) -> Unit = {},
    overlayContent: @Composable (instanceId: String) -> Unit,
    content: @Composable () -> Unit,
) {
    SideEffect {
        state.validateScope(sessionKey, routeId, sessionReady)
    }
    val visible = state.active && state.sessionKey == sessionKey && state.routeId == routeId
    val openTweenSpec = remember { tween<Float>(durationMillis = 320, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)) }
    val closeTweenSpec = remember { tween<Float>(durationMillis = 220, easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)) }
    LaunchedEffect(state.phase, state.instanceId) {
        val activeInstance = state.instanceId
        when (state.phase) {
            ComposeOverlayPhase.Opening -> {
                state.progress.snapTo(0f)
                // Let the initial composer composition and layout finish at t=0 so the expansion does not skip early frames.
                withFrameNanos { }
                state.progress.animateTo(1f, animationSpec = openTweenSpec)
                if (state.phase == ComposeOverlayPhase.Opening && state.instanceId == activeInstance) {
                    state.progress.snapTo(1f)
                    state.phase = ComposeOverlayPhase.Open
                }
            }
            ComposeOverlayPhase.Open -> {
                state.progress.snapTo(1f)
            }
            ComposeOverlayPhase.Closing -> {
                state.progress.animateTo(0f, animationSpec = closeTweenSpec)
                if (state.phase == ComposeOverlayPhase.Closing && state.instanceId == activeInstance) {
                    state.clear()
                }
            }
            ComposeOverlayPhase.Closed -> {
                state.progress.snapTo(0f)
            }
        }
    }

    var lastActiveInstance by remember { mutableStateOf("") }
    LaunchedEffect(visible, state.instanceId) {
        if (visible) {
            lastActiveInstance = state.instanceId
        } else if (lastActiveInstance.isNotEmpty()) {
            val closedId = lastActiveInstance
            lastActiveInstance = ""
            onClosed(closedId)
        }
    }

    CompositionLocalProvider(LocalComposeOverlayState provides state) {
        Box(Modifier.fillMaxSize().onSizeChanged { state.viewportSize = it }) {
            val backgroundBlockModifier = if (visible) {
                Modifier
                    .clearAndSetSemantics { hideFromAccessibility() }
                    .focusProperties { canFocus = false }
            } else {
                Modifier
            }
            Box(Modifier.fillMaxSize().then(backgroundBlockModifier)) {
                content()
            }
            if (visible) {
                ComposeOverlayLayer(
                    state = state,
                    modifier = Modifier.fillMaxSize().zIndex(2f),
                ) {
                    overlayContent(state.instanceId)
                }
            }
        }
    }
}

@Composable
private fun ComposeOverlayLayer(
    state: ComposeOverlayState,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val t = state.progress.value.coerceIn(0f, 1f)
    val viewport = Rect(
        0f,
        0f,
        state.viewportSize.width.toFloat(),
        state.viewportSize.height.toFloat(),
    )
    val anchorRect = if (state.closingFallback) {
        null
    } else {
        (state.fabBoundsInRoot ?: state.originBounds)?.takeUnless { it.isEmpty }
    }
    val isExpandingMotion = state.phase == ComposeOverlayPhase.Opening && anchorRect != null && !viewport.isEmpty
    val isDismissingMotion = state.phase == ComposeOverlayPhase.Closing
    val dismissFraction = (1f - t).coerceIn(0f, 1f)
    val dismissTranslationY = if (isDismissingMotion && !viewport.isEmpty) {
        viewport.height * 0.12f * dismissFraction
    } else {
        0f
    }
    val currentRect = when {
        isExpandingMotion -> lerp(anchorRect, viewport, t)
        isDismissingMotion -> viewport.translate(0f, dismissTranslationY)
        else -> viewport
    }
    val isFullScreenSettled = state.phase == ComposeOverlayPhase.Open && t >= 0.999f
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val onPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer
    val screenBackground = MaterialTheme.colorScheme.background

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                    } while (event.changes.any { it.pressed })
                }
            }
            .testTag("compose_overlay")
            .semantics {
                this[ComposeOverlayPhaseKey] = state.phase.name
                this[ComposeOverlayProgressKey] = t
                this[ComposeOverlayBoundsKey] = currentRect
            },
    ) {
        if (isExpandingMotion) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.12f * t)))
        }

        val cornerRadiusDp = if (isExpandingMotion) (state.originCornerRadiusDp * (1f - t)).dp else 0.dp
        val elevationDp = if (isExpandingMotion) (6f * (1f - t)).dp else 0.dp
        val startContainerColor = state.originContainerColor ?: primaryContainer
        val colorFraction = (t / 0.28f).coerceIn(0f, 1f)
        val containerColor = lerp(startContainerColor, screenBackground, colorFraction)
        val dismissAlpha = (1f - ((dismissFraction - 0.08f) / 0.80f).coerceIn(0f, 1f))
        val contentAlpha = when {
            isFullScreenSettled -> 1f
            isExpandingMotion -> ((t - 0.16f) / 0.42f).coerceIn(0f, 1f)
            isDismissingMotion -> dismissAlpha
            else -> t
        }
        val iconAlpha = if (isExpandingMotion) (1f - (t / 0.22f)).coerceIn(0f, 1f) else 0f
        val contentScale = if (isExpandingMotion && viewport.width > 0f) {
            (currentRect.width / viewport.width).coerceIn(0.01f, 1f)
        } else {
            1f
        }

        val outerModifier = if (isExpandingMotion) {
            val widthDp = with(density) { currentRect.width.toDp() }
            val heightDp = with(density) { currentRect.height.toDp() }
            Modifier
                .offset { IntOffset(currentRect.left.roundToInt(), currentRect.top.roundToInt()) }
                .size(widthDp, heightDp)
                .shadow(elevation = elevationDp, shape = RoundedCornerShape(cornerRadiusDp), clip = false)
                .clip(RoundedCornerShape(cornerRadiusDp))
                .background(containerColor)
        } else {
            Modifier.fillMaxSize()
        }

        val innerModifier = when {
            isFullScreenSettled -> Modifier.fillMaxSize()
            isExpandingMotion -> Modifier
                .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                .requiredSize(
                    width = with(density) { viewport.width.toDp() },
                    height = with(density) { viewport.height.toDp() },
                )
                .graphicsLayer {
                    alpha = contentAlpha
                    scaleX = contentScale
                    scaleY = contentScale
                    transformOrigin = TransformOrigin(0f, 0f)
                }
            isDismissingMotion -> Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = contentAlpha
                    translationY = dismissTranslationY
                }
            else -> Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = contentAlpha
                }
        }

        // Keep a single stable composition slot across Opening / Open / Closing so composer state never resets.
        Box(modifier = outerModifier, contentAlignment = Alignment.TopStart) {
            Box(modifier = innerModifier) {
                content()
            }
            if (iconAlpha > 0.001f) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        tint = onPrimaryContainer.copy(alpha = iconAlpha),
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}
