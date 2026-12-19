package io.github.ponpokoo.mastodonclient.feature.media

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.ponpokoo.mastodonclient.R
import kotlin.math.roundToInt

@Composable
internal fun AudioSkipButton(seconds: Int, backwards: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val description = pluralStringResource(
        if (backwards) R.plurals.media_skip_back_seconds else R.plurals.media_skip_forward_seconds,
        seconds,
        seconds,
    )
    val icon = when {
        backwards && seconds == 10 -> Icons.Rounded.Replay10
        backwards -> Icons.Rounded.Replay5
        seconds == 5 -> Icons.Rounded.Forward5
        else -> Icons.Rounded.Forward10
    }
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(56.dp)) {
        Icon(icon, contentDescription = description, modifier = Modifier.size(32.dp))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MediaPlaybackButton(
    playing: Boolean,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    buffering: Boolean = false,
    buttonSize: Dp = 48.dp,
    iconSize: Dp = 26.dp,
    playingCornerRadius: Dp = 14.dp,
    pressedCornerRadius: Dp = 10.dp,
) {
    val description = stringResource(if (playing) R.string.media_action_pause else R.string.media_action_play, label)
    val indicatorSize = (iconSize - 2.dp).coerceAtLeast(18.dp)
    val indicatorStrokePx = with(LocalDensity.current) { 2.5.dp.toPx() }
    val indicatorStroke = remember(indicatorStrokePx) { Stroke(width = indicatorStrokePx, cap = StrokeCap.Round) }
    FilledIconToggleButton(
        checked = playing,
        onCheckedChange = { onClick() },
        enabled = enabled,
        modifier = modifier.size(buttonSize),
        shapes = IconButtonDefaults.toggleableShapes(
            shape = CircleShape,
            pressedShape = RoundedCornerShape(pressedCornerRadius),
            checkedShape = RoundedCornerShape(playingCornerRadius),
        ),
        colors = IconButtonDefaults.filledIconToggleButtonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            checkedContainerColor = containerColor,
            checkedContentColor = contentColor,
            disabledContainerColor = containerColor.copy(alpha = (containerColor.alpha * 0.45f).coerceAtLeast(0.24f)),
            disabledContentColor = contentColor.copy(alpha = 0.45f),
        ),
    ) {
        if (buffering) {
            CircularWavyProgressIndicator(
                modifier = Modifier
                    .size(indicatorSize)
                    .testTag("media_buffering_indicator")
                    .semantics { contentDescription = description },
                color = contentColor,
                trackColor = contentColor.copy(alpha = 0.24f),
                stroke = indicatorStroke,
                trackStroke = indicatorStroke,
            )
        } else {
            Icon(
                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = description,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
private fun MediaVolumeIcon(muted: Boolean, label: String) {
    val description = stringResource(R.string.media_action_adjust_volume, label)
    val volumeState = stringResource(if (muted) R.string.media_volume_muted else R.string.media_volume_unmuted)
    Icon(
        imageVector = if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
        contentDescription = description,
        modifier = Modifier
            .size(22.dp)
            .semantics { stateDescription = volumeState },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MediaSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    trackThickness: Dp = 4.dp,
    thumbDiameter: Dp = 10.dp,
    trackOffset: Dp = 0.dp,
    wavy: Boolean = false,
    pillThumb: Boolean = wavy,
    playing: Boolean = false,
) {
    val activeColor = Color.White.copy(alpha = if (enabled) 1f else 0.38f)
    val inactiveColor = Color.White.copy(alpha = 0.28f)
    val coercedValue = value.coerceIn(0f, 1f)
    val sliderState = remember { SliderState(value = coercedValue) }
    sliderState.value = coercedValue
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val dragged by interactionSource.collectIsDraggedAsState()
    val interacting = pressed || dragged
    val thumbWidth by animateDpAsState(
        targetValue = if (interacting) 3.dp else 4.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "mediaThumbWidth",
    )
    val thumbHeight by animateDpAsState(
        targetValue = if (interacting) 20.dp else 16.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "mediaThumbHeight",
    )
    val strokePx = with(LocalDensity.current) { 3.5.dp.toPx() }
    val wavyStroke = remember(strokePx) { Stroke(width = strokePx, cap = StrokeCap.Round) }
    Slider(
        state = sliderState,
        onValueChange = { newValue ->
            sliderState.value = newValue
            onValueChange(newValue)
        },
        onValueChangeFinished = onValueChangeFinished,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier,
        thumb = {
            if (pillThumb) {
                Box(Modifier.size(width = 4.dp, height = 48.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .size(width = thumbWidth, height = thumbHeight)
                            .graphicsLayer { translationY = trackOffset.toPx() }
                            .background(activeColor, CircleShape),
                    )
                }
            } else {
                Box(Modifier.size(width = thumbDiameter, height = 48.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .size(thumbDiameter)
                            .graphicsLayer { translationY = trackOffset.toPx() }
                            .background(activeColor, CircleShape),
                    )
                }
            }
        },
        track = { state ->
            if (wavy) {
                val wavyActive = playing && !interacting
                LinearWavyProgressIndicator(
                    progress = { state.coercedValueAsFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .graphicsLayer { translationY = trackOffset.toPx() },
                    color = activeColor,
                    trackColor = inactiveColor,
                    stroke = wavyStroke,
                    trackStroke = wavyStroke,
                    gapSize = 0.dp,
                    stopSize = 0.dp,
                    amplitude = { progress -> if (wavyActive && progress > 0.02f) 1f else 0f },
                    wavelength = 24.dp,
                    waveSpeed = if (wavyActive) 18.dp else 0.dp,
                )
            } else {
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .height(trackThickness)
                        .graphicsLayer { translationY = trackOffset.toPx() },
                ) {
                    val fraction = state.coercedValueAsFraction.coerceIn(0f, 1f)
                    val corner = CornerRadius(size.height / 2f, size.height / 2f)
                    if (pillThumb) {
                        val thumbCenter = size.width * fraction
                        val gapHalf = (thumbWidth / 2f + 4.dp).toPx()
                        val activeEnd = (thumbCenter - gapHalf).coerceIn(0f, size.width)
                        val inactiveStart = (thumbCenter + gapHalf).coerceIn(0f, size.width)
                        if (activeEnd > 0.5f) {
                            drawRoundRect(
                                color = activeColor,
                                topLeft = Offset.Zero,
                                size = Size(activeEnd, size.height),
                                cornerRadius = corner,
                            )
                        }
                        val inactiveWidth = size.width - inactiveStart
                        if (inactiveWidth > 0.5f) {
                            drawRoundRect(
                                color = inactiveColor,
                                topLeft = Offset(inactiveStart, 0f),
                                size = Size(inactiveWidth, size.height),
                                cornerRadius = corner,
                            )
                        }
                    } else {
                        val y = size.height / 2f
                        drawLine(inactiveColor, Offset(0f, y), Offset(size.width, y), size.height, StrokeCap.Round)
                        drawLine(activeColor, Offset(0f, y), Offset(size.width * fraction, y), size.height, StrokeCap.Round)
                    }
                }
            }
        },
    )
}

@Composable
private fun MediaVolumeButton(playback: MediaPlayback, label: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(48.dp),
        enabled = playback.url != null && playback.controlsEnabled,
    ) {
        MediaVolumeIcon(muted = playback.volume == 0f, label = label)
    }
}

@Composable
internal fun MediaVolumeControl(
    playback: MediaPlayback,
    background: Color,
    label: String,
    popupTag: String,
    muteOnRepeatedTap: Boolean = false,
    border: BorderStroke? = null,
) {
    val volumeDescription = stringResource(R.string.media_volume)
    var expanded by remember(playback) { mutableStateOf(false) }
    var sliderHeight by remember { mutableStateOf(124.dp) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(playback, lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) expanded = false
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(playback.controlsEnabled) { if (!playback.controlsEnabled) expanded = false }
    BackHandler(enabled = expanded) { expanded = false }
    val density = LocalDensity.current
    val statusBarTop = WindowInsets.statusBars.getTop(density)
    val popupOffset = if (muteOnRepeatedTap) IntOffset.Zero else with(density) { IntOffset(0, -56.dp.roundToPx()) }
    val onVolumeClick: () -> Unit = {
        if (expanded && muteOnRepeatedTap) playback.toggleMute() else expanded = !expanded
    }
    Box(
        Modifier
            .size(48.dp)
            .onGloballyPositioned { coordinates ->
                // Keep the popup above its button even when the audio card is near the screen top.
                sliderHeight = with(density) {
                    ((coordinates.boundsInWindow().top - statusBarTop).toDp() - 40.dp).coerceIn(48.dp, 124.dp)
                }
            },
    ) {
        if (expanded && muteOnRepeatedTap) Box(Modifier.size(48.dp))
        else MediaVolumeButton(playback, label, onVolumeClick)
        if (expanded) Popup(
            alignment = Alignment.BottomEnd,
            offset = popupOffset,
            onDismissRequest = { expanded = false },
            properties = PopupProperties(
                focusable = true,
                // Video's replacement footer button must stay at the anchor's screen position.
                // WindowManager clipping can shift the entire popup near landscape system bars.
                // The anchor is already inset and sliderHeight limits the bar above it.
                clippingEnabled = !muteOnRepeatedTap,
            ),
        ) {
            Column(horizontalAlignment = Alignment.End) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = background,
                    contentColor = Color.White,
                    border = border,
                    shadowElevation = 4.dp,
                    modifier = Modifier.testTag(popupTag),
                ) {
                    Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${(playback.volume * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
                        // Rotation includes hit testing, so an upward drag increases the volume.
                        // Lock LTR here even if the rest of the application uses an RTL locale.
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Layout(
                                content = {
                                    MediaSlider(
                                        value = playback.volume,
                                        onValueChange = playback::changeVolume,
                                        trackThickness = 3.dp,
                                        thumbDiameter = 8.dp,
                                        pillThumb = false,
                                        modifier = Modifier
                                            .graphicsLayer { rotationZ = -90f }
                                            .testTag("media_volume")
                                            .semantics { contentDescription = volumeDescription },
                                    )
                                },
                            ) { measurables, _ ->
                                val width = 48.dp.roundToPx()
                                val height = sliderHeight.roundToPx()
                                val slider = measurables.single().measure(Constraints.fixed(height, width))
                                layout(width, height) { slider.place((width - height) / 2, (height - width) / 2) }
                            }
                        }
                    }
                }
                if (muteOnRepeatedTap) {
                    // A focusable popup consumes taps outside its window. Keep the same footer button
                    // inside that window, at its original position, so a real second tap can mute.
                    Spacer(Modifier.height(8.dp))
                    MediaVolumeButton(playback, label, onVolumeClick)
                }
            }
        }
    }
}
