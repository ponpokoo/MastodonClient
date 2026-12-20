package io.github.ponpokoo.mastodonclient.feature.compose

import android.text.format.Formatter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.DraftAttachment
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.domain.model.MediaTransferState
import io.github.ponpokoo.mastodonclient.feature.common.resolve
import io.github.ponpokoo.mastodonclient.feature.media.MediaSourceGroup
import io.github.ponpokoo.mastodonclient.feature.media.mediaTransitionThumbnail
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal fun DraftAttachment.isVideoAttachment(): Boolean =
    mimeType.startsWith("video/") || serverType in setOf("video", "gifv")

internal fun DraftAttachment.isPreviewableImage(): Boolean =
    mimeType.startsWith("image/") && serverType !in setOf("video", "audio")

internal fun DraftAttachment.toPreviewMediaAttachment(): MediaAttachment = MediaAttachment(
    id = uri,
    type = "image",
    url = uri,
    previewUrl = uri,
    description = description.ifBlank { null },
)

@Stable
private class TileOffsetAnimator(initial: IntOffset) {
    val offset: Animatable<IntOffset, AnimationVector2D> = Animatable(initial, IntOffset.VectorConverter)
    var target: IntOffset = initial
    var job: Job? = null
}

@Stable
private class AttachmentGridDragState {
    var draggingUri by mutableStateOf<String?>(null)
        private set
    var dragDelta by mutableStateOf(Offset.Zero)
        private set
    var projectedUris by mutableStateOf<List<String>?>(null)
        private set
    var dragStartSlotOffset by mutableStateOf(IntOffset.Zero)
        private set

    private var sourceUris: List<String> = emptyList()
    private var startUris: List<String>? = null
    private var dragStartSize: IntSize = IntSize.Zero
    private var slotRects: List<IntRect> = emptyList()
    private var gridSize: IntSize = IntSize.Zero

    fun updateLayout(rects: List<IntRect>, size: IntSize) {
        slotRects = rects
        gridSize = size
    }

    fun reconcile(newSourceUris: List<String>, canReorder: Boolean) {
        sourceUris = newSourceUris
        if (draggingUri != null && (!canReorder || startUris != newSourceUris)) {
            cancel()
        }
    }

    fun start(uri: String): Boolean {
        val index = sourceUris.indexOf(uri)
        val rect = slotRects.getOrNull(index) ?: return false
        startUris = sourceUris
        projectedUris = sourceUris
        draggingUri = uri
        dragStartSlotOffset = rect.topLeft
        dragStartSize = rect.size
        dragDelta = Offset.Zero
        return true
    }

    fun dragTo(totalDelta: Offset): Boolean {
        val uri = draggingUri ?: return false
        if (startUris != sourceUris) {
            cancel()
            return false
        }
        dragDelta = totalDelta
        val currentOrder = projectedUris ?: return false
        val currentIndex = currentOrder.indexOf(uri)
        if (currentIndex < 0 || slotRects.size != currentOrder.size) return false
        val maxX = (gridSize.width - 1).coerceAtLeast(0).toFloat()
        val maxY = (gridSize.height - 1).coerceAtLeast(0).toFloat()
        val centerX = (dragStartSlotOffset.x + dragDelta.x + dragStartSize.width / 2f).coerceIn(0f, maxX)
        val centerY = (dragStartSlotOffset.y + dragDelta.y + dragStartSize.height / 2f).coerceIn(0f, maxY)
        val targetIndex = slotRects.indexOfFirst { rect ->
            centerX >= rect.left && centerX <= rect.right && centerY >= rect.top && centerY <= rect.bottom
        }
        if (targetIndex < 0 || targetIndex == currentIndex || targetIndex >= currentOrder.size) return false
        projectedUris = currentOrder.toMutableList().apply {
            add(targetIndex, removeAt(currentIndex))
        }
        return true
    }

    fun finish(
        onSnapBeforeSettle: (uri: String, visualPosition: IntOffset) -> Unit,
        onCommit: (uri: String, targetIndex: Int) -> Unit,
    ) {
        val uri = draggingUri
        val order = projectedUris
        val initial = startUris
        val visualPosition = dragStartSlotOffset + dragDelta.round()
        clear()
        if (uri != null) {
            onSnapBeforeSettle(uri, visualPosition)
            if (order != null && initial == sourceUris && order != initial) {
                val targetIndex = order.indexOf(uri)
                if (targetIndex >= 0) onCommit(uri, targetIndex)
            }
        }
    }

    fun cancel(onSnapBeforeSettle: ((uri: String, visualPosition: IntOffset) -> Unit)? = null) {
        val uri = draggingUri
        val visualPosition = dragStartSlotOffset + dragDelta.round()
        clear()
        if (uri != null) onSnapBeforeSettle?.invoke(uri, visualPosition)
    }

    private fun clear() {
        draggingUri = null
        dragDelta = Offset.Zero
        projectedUris = null
        startUris = null
    }
}

@Composable
internal fun ComposerAttachments(
    state: ComposePostUiState,
    mediaSourceGroup: MediaSourceGroup,
    onPreviewImage: (DraftAttachment) -> Unit,
    onMoveAttachment: (String, Int) -> Unit,
    onRetry: (String) -> Unit,
    onRemove: (String) -> Unit,
    onEditAlt: (DraftAttachment) -> Unit,
    onSensitiveChange: (Boolean) -> Unit,
) {
    val mediaSensitive = state.sensitive || state.spoilerText.isNotBlank()
    val canChangeMediaSensitivity = state.spoilerText.isBlank() && !state.isLoading &&
        !state.isPosting && !state.isSavingDraft && !state.isImportingMedia
    val enabled = !state.isPosting && !state.isSavingDraft && !state.isLoading
    val canReorder = enabled && !state.isImportingMedia &&
        state.attachments.size > 1 && state.attachments.all(DraftAttachment::isPreviewableImage)
    Text(
        pluralStringResource(R.plurals.compose_attachment_count, state.attachments.size, state.attachments.size),
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    ComposerAttachmentGrid(
        attachments = state.attachments,
        mediaSourceGroup = mediaSourceGroup,
        enabled = enabled,
        canReorder = canReorder,
        onPreviewImage = onPreviewImage,
        onMoveAttachment = onMoveAttachment,
        onRetry = onRetry,
        onRemove = onRemove,
        onEditAlt = onEditAlt,
    )
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .toggleable(
                    value = mediaSensitive,
                    enabled = canChangeMediaSensitivity,
                    role = Role.Switch,
                    onValueChange = onSensitiveChange,
                )
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .testTag("compose_media_sensitive"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.compose_sensitive_media))
                if (state.spoilerText.isNotBlank()) {
                    Text(
                        stringResource(R.string.compose_sensitive_automatic),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Switch(
                checked = mediaSensitive,
                onCheckedChange = null,
                enabled = canChangeMediaSensitivity,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

@Composable
private fun ComposerAttachmentGrid(
    attachments: List<DraftAttachment>,
    mediaSourceGroup: MediaSourceGroup,
    enabled: Boolean,
    canReorder: Boolean,
    onPreviewImage: (DraftAttachment) -> Unit,
    onMoveAttachment: (String, Int) -> Unit,
    onRetry: (String) -> Unit,
    onRemove: (String) -> Unit,
    onEditAlt: (DraftAttachment) -> Unit,
) {
    val dragState = remember { AttachmentGridDragState() }
    val tileAnimators = remember { mutableMapOf<String, TileOffsetAnimator>() }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val spacingPx = with(density) { 8.dp.roundToPx() }
    val sourceUris = attachments.map(DraftAttachment::uri)
    val currentOnMove by rememberUpdatedState(onMoveAttachment)

    dragState.reconcile(sourceUris, canReorder)
    LaunchedEffect(sourceUris) {
        tileAnimators.keys.retainAll(sourceUris.toSet())
    }

    fun snapTileTo(uri: String, visualPosition: IntOffset) {
        val animator = tileAnimators[uri] ?: return
        animator.job?.cancel()
        animator.target = visualPosition
        animator.job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            animator.offset.snapTo(visualPosition)
        }
    }

    val tileShape = RoundedCornerShape(16.dp)
    val placeholderColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
    val placeholderBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)

    Layout(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("compose_attachment_grid"),
        content = {
            // Child 0: drop-target placeholder shown behind tiles while dragging.
            Box(
                Modifier
                    .clip(tileShape)
                    .background(placeholderColor)
                    .border(1.5.dp, placeholderBorder, tileShape),
            )
            attachments.forEachIndexed { index, attachment ->
                key(attachment.uri) {
                    val isDragging = dragState.draggingUri == attachment.uri
                    val isAnyDragging = dragState.draggingUri != null
                    ComposerAttachmentTile(
                        attachment = attachment,
                        index = index,
                        totalCount = attachments.size,
                        mediaSourceGroup = mediaSourceGroup,
                        enabled = enabled,
                        canReorder = canReorder,
                        isDragging = isDragging,
                        dragDelta = if (isDragging) dragState.dragDelta else Offset.Zero,
                        onPreview = {
                            if (!isAnyDragging) onPreviewImage(attachment)
                        },
                        onDragStart = {
                            if (canReorder && !isAnyDragging && dragState.start(attachment.uri)) {
                                tileAnimators[attachment.uri]?.job?.cancel()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                true
                            } else {
                                false
                            }
                        },
                        onDrag = { totalDelta ->
                            if (dragState.dragTo(totalDelta)) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDragEnd = {
                            dragState.finish(
                                onSnapBeforeSettle = ::snapTileTo,
                                onCommit = { uri, targetIndex -> currentOnMove(uri, targetIndex) },
                            )
                        },
                        onDragCancel = {
                            dragState.cancel(onSnapBeforeSettle = ::snapTileTo)
                        },
                        onMovePrevious = { currentOnMove(attachment.uri, index - 1) },
                        onMoveNext = { currentOnMove(attachment.uri, index + 1) },
                        onRetry = { onRetry(attachment.uri) },
                        onRemove = { onRemove(attachment.uri) },
                        onEditAlt = { onEditAlt(attachment) },
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val columnWidth = ((constraints.maxWidth - spacingPx) / 2).coerceAtLeast(0)
        val childConstraints = Constraints.fixedWidth(columnWidth)
        val placeablesByUri = HashMap<String, Placeable>(attachments.size)
        for (i in attachments.indices) {
            val uri = attachments[i].uri
            placeablesByUri[uri] = measurables[i + 1].measure(childConstraints)
        }
        val order = dragState.projectedUris
            ?.takeIf { it.size == attachments.size && it.toSet() == placeablesByUri.keys }
            ?: sourceUris
        val slotRects = MutableList(order.size) { IntRect.Zero }
        var currentY = 0
        var rowStart = 0
        while (rowStart < order.size) {
            val leftUri = order[rowStart]
            val rightUri = order.getOrNull(rowStart + 1)
            val leftHeight = placeablesByUri[leftUri]?.height ?: 0
            val rightHeight = rightUri?.let { placeablesByUri[it]?.height } ?: 0
            val rowHeight = maxOf(leftHeight, rightHeight)
            slotRects[rowStart] = IntRect(0, currentY, columnWidth, currentY + rowHeight)
            if (rightUri != null) {
                val rightLeft = columnWidth + spacingPx
                slotRects[rowStart + 1] = IntRect(rightLeft, currentY, rightLeft + columnWidth, currentY + rowHeight)
            }
            currentY += rowHeight + if (rowStart + 2 < order.size) spacingPx else 0
            rowStart += 2
        }
        val totalHeight = currentY
        dragState.updateLayout(slotRects, IntSize(constraints.maxWidth, totalHeight))

        val draggingUri = dragState.draggingUri
        val targetSlotRect = draggingUri?.let { uri ->
            order.indexOf(uri).takeIf { it >= 0 }?.let(slotRects::getOrNull)
        }
        val placeholderPlaceable = if (targetSlotRect != null) {
            measurables[0].measure(Constraints.fixed(targetSlotRect.width, targetSlotRect.height))
        } else {
            measurables[0].measure(Constraints.fixed(0, 0))
        }

        layout(constraints.maxWidth, totalHeight) {
            if (targetSlotRect != null) {
                placeholderPlaceable.placeRelative(targetSlotRect.left, targetSlotRect.top, zIndex = -1f)
            }
            for (attachment in attachments) {
                val uri = attachment.uri
                val placeable = placeablesByUri[uri] ?: continue
                if (uri == draggingUri) {
                    val startOffset = dragState.dragStartSlotOffset
                    placeable.placeRelative(startOffset.x, startOffset.y, zIndex = 1f)
                } else {
                    val slotIndex = order.indexOf(uri)
                    val targetOffset = slotRects.getOrNull(slotIndex)?.topLeft ?: IntOffset.Zero
                    val animator = tileAnimators.getOrPut(uri) { TileOffsetAnimator(targetOffset) }
                    if (animator.target != targetOffset) {
                        animator.target = targetOffset
                        animateTileOffset(scope, animator, targetOffset)
                    }
                    val currentOffset = animator.offset.value
                    placeable.placeRelative(currentOffset.x, currentOffset.y, zIndex = 0f)
                }
            }
        }
    }
}

private fun animateTileOffset(
    scope: CoroutineScope,
    animator: TileOffsetAnimator,
    targetOffset: IntOffset,
) {
    animator.job?.cancel()
    animator.job = scope.launch {
        animator.offset.animateTo(targetOffset, animationSpec = tween(150))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ComposerAttachmentTile(
    attachment: DraftAttachment,
    index: Int,
    totalCount: Int,
    mediaSourceGroup: MediaSourceGroup,
    enabled: Boolean,
    canReorder: Boolean,
    isDragging: Boolean,
    dragDelta: Offset,
    onPreview: () -> Unit,
    onDragStart: () -> Boolean,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    onMovePrevious: () -> Unit,
    onMoveNext: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onEditAlt: () -> Unit,
) {
    var showDetails by remember(attachment.uri) { mutableStateOf(false) }
    if (showDetails) AlertDialog(
        onDismissRequest = { showDetails = false },
        title = { Text(stringResource(R.string.compose_media_error_details_title)) },
        text = { Text(attachment.errorDetail ?: attachment.failure?.displayMessage()?.resolve().orEmpty()) },
        confirmButton = { TextButton(onClick = { showDetails = false }) { Text(stringResource(R.string.action_close)) } },
    )
    val context = LocalContext.current
    val density = LocalDensity.current
    val bytes = remember(attachment.uri) { attachment.uri.toUri().path?.let(::File)?.length() ?: 0L }
    val isVideo = attachment.isVideoAttachment()
    val isPreviewableImage = attachment.isPreviewableImage()
    val previewMedia = remember(attachment.uri, attachment.description, isPreviewableImage) {
        if (isPreviewableImage) attachment.toPreviewMediaAttachment() else null
    }
    val previewActionLabel = stringResource(R.string.compose_attachment_preview_action)
    val movePreviousLabel = stringResource(R.string.compose_attachment_move_previous)
    val moveNextLabel = stringResource(R.string.compose_attachment_move_next)
    val tileShape = RoundedCornerShape(16.dp)
    val dragElevationPx = with(density) { 10.dp.toPx() }
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)
    var thumbCoordinates by remember(attachment.uri) { mutableStateOf<LayoutCoordinates?>(null) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationX = dragDelta.x
                translationY = dragDelta.y
                if (isDragging) {
                    scaleX = 1.03f
                    scaleY = 1.03f
                    alpha = 0.96f
                    shadowElevation = dragElevationPx
                    shape = tileShape
                    clip = false
                }
            }
            .then(
                if (isDragging) {
                    Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), tileShape)
                } else {
                    Modifier
                },
            )
            .testTag("compose_attachment_tile_$index"),
        shape = tileShape,
        color = if (isDragging) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(8.dp)) {
            Box {
                if (attachment.mimeType.startsWith("audio/")) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(1.35f).clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.AudioFile,
                            contentDescription = stringResource(R.string.compose_attachment_audio),
                            modifier = Modifier.size(48.dp),
                        )
                    }
                } else {
                    val thumbModifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.35f)
                        .clip(RoundedCornerShape(12.dp))
                        .testTag("compose_attachment_thumb_$index")
                        .then(
                            if (previewMedia != null) {
                                Modifier.mediaTransitionThumbnail(
                                    media = previewMedia,
                                    group = mediaSourceGroup,
                                    cropped = true,
                                    cornerRadiusDp = 12f,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .then(
                            if (isPreviewableImage) {
                                Modifier.clickable(
                                    enabled = enabled,
                                    onClickLabel = previewActionLabel,
                                    onClick = onPreview,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .then(
                            if (canReorder) {
                                Modifier
                                    .onGloballyPositioned { thumbCoordinates = it }
                                    .pointerInput(attachment.uri, canReorder) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                                            val startCoords = thumbCoordinates?.takeIf(LayoutCoordinates::isAttached) ?: return@awaitEachGesture
                                            val startRootPosition = startCoords.localToRoot(longPress.position)
                                            if (!currentOnDragStart()) return@awaitEachGesture
                                            var completed = false
                                            try {
                                                var pointerId = longPress.id
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull { it.id == pointerId }
                                                        ?: event.changes.firstOrNull { it.pressed }
                                                        ?: break
                                                    pointerId = change.id
                                                    if (change.changedToUpIgnoreConsumed()) {
                                                        change.consume()
                                                        completed = true
                                                        break
                                                    }
                                                    val coords = thumbCoordinates?.takeIf(LayoutCoordinates::isAttached) ?: break
                                                    val currentRootPosition = coords.localToRoot(change.position)
                                                    change.consume()
                                                    currentOnDrag(currentRootPosition - startRootPosition)
                                                }
                                            } finally {
                                                if (completed) currentOnDragEnd() else currentOnDragCancel()
                                            }
                                        }
                                    }
                            } else {
                                Modifier
                            },
                        )
                        .semantics {
                            if (canReorder) {
                                customActions = buildList {
                                    if (index > 0) {
                                        add(CustomAccessibilityAction(movePreviousLabel) {
                                            onMovePrevious()
                                            true
                                        })
                                    }
                                    if (index < totalCount - 1) {
                                        add(CustomAccessibilityAction(moveNextLabel) {
                                            onMoveNext()
                                            true
                                        })
                                    }
                                }
                            }
                        }
                    var videoThumbnailLoaded by remember(attachment.uri) { mutableStateOf(false) }
                    var videoThumbnailFailed by remember(attachment.uri) { mutableStateOf(false) }
                    val imageModel = remember(context, attachment.uri, isVideo) {
                        if (isVideo) {
                            ImageRequest.Builder(context)
                                .data(attachment.uri)
                                .localVideoFrame()
                                .build()
                        } else {
                            attachment.uri
                        }
                    }
                    Box(
                        modifier = thumbModifier.background(MaterialTheme.colorScheme.surfaceContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = imageModel,
                            contentDescription = attachment.description.ifBlank {
                                stringResource(if (isVideo) R.string.media_video else R.string.compose_attachment_media)
                            },
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            onSuccess = { result ->
                                videoThumbnailLoaded = true
                                videoThumbnailFailed = false
                                if (previewMedia != null) mediaSourceGroup.displayed(previewMedia, result.painter)
                            },
                            onError = {
                                if (isVideo) {
                                    videoThumbnailLoaded = false
                                    videoThumbnailFailed = true
                                }
                            },
                        )
                        if (isVideo && videoThumbnailFailed) {
                            Icon(
                                Icons.Rounded.Videocam,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("compose_attachment_video_fallback_$index"),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else if (isVideo && videoThumbnailLoaded) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                                    .testTag("compose_attachment_video_badge_$index"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                }
                IconButton(
                    onClick = onRemove,
                    enabled = enabled,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
                        .background(Color.Black.copy(alpha = 0.65f), CircleShape),
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.compose_remove_attachment), tint = Color.White)
                }
            }
            Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when (attachment.transferState) {
                    MediaTransferState.Waiting -> Text(stringResource(R.string.compose_media_waiting), style = MaterialTheme.typography.labelSmall)
                    MediaTransferState.Uploading -> {
                        val progress = attachment.progress
                        if (progress == null) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                        else LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        Text(
                            if (progress != null && progress >= 1f) stringResource(R.string.compose_media_sent_waiting)
                            else stringResource(R.string.compose_media_sending, progress?.let { "${(it * 100).toInt()}%" }.orEmpty()),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    MediaTransferState.Processing, MediaTransferState.UpdatingAlt -> {
                        LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                        Text(
                            if (attachment.transferState == MediaTransferState.UpdatingAlt) stringResource(R.string.compose_media_updating_alt)
                            else stringResource(R.string.compose_media_processing_on_server),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    MediaTransferState.Failed, MediaTransferState.CheckAgain -> {
                        Text(
                            stringResource(R.string.compose_media_problem_warning, attachment.failure?.displayMessage()?.resolve().orEmpty()),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row {
                            TextButton(onClick = onRetry, enabled = enabled) {
                                Text(
                                    if (attachment.transferState == MediaTransferState.CheckAgain) stringResource(R.string.action_check_again)
                                    else stringResource(R.string.action_retry),
                                )
                            }
                            if (attachment.errorDetail != null) TextButton(onClick = { showDetails = true }) { Text(stringResource(R.string.action_details)) }
                        }
                    }
                    MediaTransferState.Ready -> Unit
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        attachment.fileName + if (bytes > 0L) " · ${Formatter.formatShortFileSize(context, bytes)}" else "",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Text(
                        attachment.description.takeIf(String::isNotBlank)?.let { stringResource(R.string.compose_media_alt_value, it) }
                            ?: stringResource(R.string.compose_media_alt_empty),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onEditAlt, enabled = enabled, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = if (attachment.description.isBlank()) stringResource(R.string.compose_media_add_alt) else stringResource(R.string.compose_media_edit_alt),
                    )
                }
            }
        }
    }
}
