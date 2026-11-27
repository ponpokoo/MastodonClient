package io.github.ponpokoo.mastodonclient.feature.compose

import io.github.ponpokoo.mastodonclient.feature.emoji.EmojiPickerHost
import android.net.Uri
import android.text.format.Formatter
import java.io.File
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Poll
import androidx.compose.material.icons.outlined.SentimentSatisfiedAlt
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import io.github.ponpokoo.mastodonclient.feature.common.DestructiveConfirmButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.material.icons.outlined.Language
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.layout.onSizeChanged
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.ponpokoo.mastodonclient.core.preferences.PostVisibility
import io.github.ponpokoo.mastodonclient.core.preferences.ComposerAction
import io.github.ponpokoo.mastodonclient.feature.common.AccountSwitchDialog
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenu
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenuItem
import io.github.ponpokoo.mastodonclient.feature.common.AppLoadingIndicator
import io.github.ponpokoo.mastodonclient.feature.common.AppMenuDivider
import io.github.ponpokoo.mastodonclient.feature.common.CustomEmojiText
import io.github.ponpokoo.mastodonclient.feature.common.showTwoSecondSnackbar
import io.github.ponpokoo.mastodonclient.feature.common.toShape
import io.github.ponpokoo.mastodonclient.domain.model.DraftAttachment
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.model.MediaTransferState
import io.github.ponpokoo.mastodonclient.ui.theme.composeSubmitContainer
import io.github.ponpokoo.mastodonclient.ui.theme.composeSubmitPressedContainer
import io.github.ponpokoo.mastodonclient.ui.theme.onComposeSubmitContainer
import androidx.core.text.HtmlCompat
import androidx.core.net.toUri
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ComposePostScreen(
    viewModel: ComposePostViewModel,
    isEditing: Boolean = false,
    onClose: () -> Unit,
    onPosted: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isReply = state.replyToId != null
    val context = LocalContext.current
    var accountDialogOpen by remember { mutableStateOf(false) }
    var visibilityMenuOpen by remember { mutableStateOf(false) }
    var emojiSheetOpen by remember { mutableStateOf(false) }
    var focusAfterEmoji by remember { mutableStateOf(false) }
    var draftSheetOpen by remember { mutableStateOf(false) }
    var mentionSheetOpen by remember { mutableStateOf(false) }
    var languageDialogOpen by remember { mutableStateOf(false) }
    var altEditingUri by remember { mutableStateOf<String?>(null) }
    var altEditorText by remember { mutableStateOf("") }
    var draftToDelete by remember { mutableStateOf<io.github.ponpokoo.mastodonclient.core.preferences.ComposeDraft?>(null) }
    var cwEnabled by remember(state.spoilerText) { mutableStateOf(state.spoilerText.isNotBlank()) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val snackbarHostState = remember { SnackbarHostState() }
    val contentScrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val dismissOffset = remember { Animatable(0f) }
    var screenHeightPx by remember { mutableIntStateOf(0) }
    val dismissThresholdPx = with(LocalDensity.current) { 96.dp.toPx() }
    var textFieldValue by remember { mutableStateOf(TextFieldValue()) }
    var clearUndoJob by remember { mutableStateOf<Job?>(null) }
    fun applyToolbarEdit(value: TextFieldValue) {
        viewModel.onTextChanged(value.text)
        if (viewModel.uiState.value.text == value.text) textFieldValue = value
        focusRequester.requestFocus()
        keyboardController?.show()
    }
    val hasContent = state.text.isNotBlank() || state.spoilerText.isNotBlank() ||
        state.attachments.isNotEmpty() || state.pollOptions.any(String::isNotBlank)

    fun requestClose() {
        if (!viewModel.uiState.value.canClose) return
        keyboardController?.hide()
        viewModel.retainInputThen(onClose)
    }
    fun settleDismissGesture() {
        scope.launch {
            if (viewModel.uiState.value.canClose && dismissOffset.value >= dismissThresholdPx) {
                keyboardController?.hide()
                dismissOffset.animateTo(
                    screenHeightPx.toFloat().coerceAtLeast(dismissOffset.value),
                    animationSpec = tween(180),
                )
                if (!viewModel.retainInputThen(onClose)) {
                    dismissOffset.animateTo(0f, animationSpec = tween(140))
                }
            } else {
                dismissOffset.animateTo(0f, animationSpec = tween(140))
            }
        }
    }
    val dismissDragState = rememberDraggableState { delta ->
        if (viewModel.uiState.value.canClose && (delta > 0f || dismissOffset.value > 0f)) {
            scope.launch {
                if (viewModel.uiState.value.canClose) {
                    dismissOffset.snapTo((dismissOffset.value + delta).coerceAtLeast(0f))
                }
            }
        }
    }
    BackHandler(onBack = ::requestClose)
    LaunchedEffect(state.canClose) {
        if (!state.canClose) dismissOffset.snapTo(0f)
    }
    LaunchedEffect(state.posted) { if (state.posted) onPosted() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }
    LaunchedEffect(emojiSheetOpen, focusAfterEmoji) {
        if (!emojiSheetOpen && focusAfterEmoji) {
            delay(16)
            focusRequester.requestFocus()
            keyboardController?.show()
            focusAfterEmoji = false
        }
    }
    LaunchedEffect(state.actionMessage) {
        state.actionMessage?.let {
            if (it == "下書きに保存しました") {
                cwEnabled = false
                altEditingUri = null
                if (snackbarHostState.showTwoSecondSnackbar(it, "下書きを見る") == SnackbarResult.ActionPerformed) {
                    keyboardController?.hide()
                    draftSheetOpen = true
                }
            } else {
                snackbarHostState.showTwoSecondSnackbar(it)
            }
            viewModel.consumeActionMessage()
        }
    }
    LaunchedEffect(state.selectedSession?.sessionId) {
        if (clearUndoJob?.isActive == true) {
            clearUndoJob?.cancel()
            snackbarHostState.currentSnackbarData?.dismiss()
        }
    }
    LaunchedEffect(state.text) {
        if (state.text.isNotEmpty() && clearUndoJob?.isActive == true) {
            clearUndoJob?.cancel()
            snackbarHostState.currentSnackbarData?.dismiss()
        }
        if (textFieldValue.text != state.text) {
            textFieldValue = TextFieldValue(state.text, selection = TextRange(state.text.length))
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(4)) { uris ->
        viewModel.importMedia(uris.map(Uri::toString))
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().onSizeChanged { screenHeightPx = it.height }
            .graphicsLayer { translationY = dismissOffset.value },
        topBar = {
            TopAppBar(
                modifier = Modifier.testTag("compose_dismiss_handle").draggable(
                    state = dismissDragState,
                    orientation = Orientation.Vertical,
                    enabled = state.canClose,
                    onDragStopped = { settleDismissGesture() },
                ),
                title = { Text(if (isEditing) "投稿を編集" else if (isReply) "返信" else "新規投稿") },
                navigationIcon = {
                    FilledTonalIconButton(
                        onClick = ::requestClose,
                        enabled = state.canClose,
                        shapes = IconButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(12.dp)),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        modifier = Modifier.padding(start = 4.dp),
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "閉じる")
                    }
                },
                actions = {
                    if (!isEditing) {
                        FilledTonalButton(
                            onClick = {
                                keyboardController?.hide()
                                draftSheetOpen = true
                            },
                            shapes = ButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(10.dp)),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.padding(end = 8.dp).testTag("compose_drafts"),
                        ) {
                            Text(if (state.drafts.isEmpty()) "下書き" else "下書き ${state.drafts.size}")
                        }
                    }
                },
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier.fillMaxWidth().imePadding().navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .draggable(
                        state = dismissDragState,
                        orientation = Orientation.Vertical,
                        enabled = state.canClose,
                        onDragStopped = { settleDismissGesture() },
                    ),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shadowElevation = 3.dp,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState())
                                .testTag("compose_action_bar"),
                            horizontalArrangement = Arrangement.spacedBy(0.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            state.preferences.composerActionOrder
                                .filterNot { it in state.preferences.hiddenComposerActions }
                                .forEach { action ->
                                when (action) {
                                    ComposerAction.Media -> ComposerToolbarButton(
                                        icon = Icons.Outlined.AddPhotoAlternate,
                                        contentDescription = "画像または動画",
                                        active = state.attachments.isNotEmpty(),
                                        enabled = !state.isImportingMedia && !state.isPosting && !state.isSavingDraft && !state.isLoading && state.pollOptions.isEmpty() &&
                                            !state.quotingNative && state.attachments.size < state.configuration.maxMediaAttachments,
                                    ) { mediaPicker.launch(
                                        androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    ) }
                                    ComposerAction.Poll -> ComposerToolbarButton(
                                        icon = Icons.Outlined.Poll,
                                        contentDescription = if (state.pollOptions.isEmpty()) "アンケートを追加" else "アンケートを削除",
                                        active = state.pollOptions.isNotEmpty(),
                                        enabled = !isEditing && !state.quotingNative && state.attachments.isEmpty() && !state.isImportingMedia &&
                                            !state.isLoading && !state.isPosting && !state.isSavingDraft,
                                    ) {
                                        if (state.pollOptions.isEmpty()) viewModel.enablePoll() else viewModel.disablePoll()
                                    }
                                    ComposerAction.Emoji -> ComposerToolbarButton(
                                        Icons.Outlined.SentimentSatisfiedAlt,
                                        "絵文字",
                                    ) { emojiSheetOpen = true }
                                    ComposerAction.ContentWarning -> ComposerToolbarButton(
                                        icon = Icons.Outlined.WarningAmber,
                                        contentDescription = if (cwEnabled) "内容警告を解除" else "内容警告を追加",
                                        active = cwEnabled,
                                    ) {
                                        cwEnabled = !cwEnabled
                                        if (!cwEnabled) viewModel.onSpoilerChanged("")
                                    }
                                    ComposerAction.Mention -> ComposerToolbarButton(
                                        Icons.Outlined.AlternateEmail,
                                        "メンション",
                                    ) {
                                        viewModel.loadMentionCandidates()
                                        keyboardController?.hide()
                                        mentionSheetOpen = true
                                    }
                                    ComposerAction.SaveDraft -> ComposerToolbarButton(
                                        Icons.Outlined.Drafts,
                                        "下書きに保存",
                                        enabled = hasContent && !isEditing && !state.isImportingMedia && !state.isLoading &&
                                            !state.isPosting && !state.isSavingDraft,
                                    ) { viewModel.saveDraft() }
                                    ComposerAction.Language -> ComposerToolbarButton(
                                        icon = Icons.Outlined.Language,
                                        contentDescription = "投稿の言語：${state.language ?: "デフォルト"}",
                                        enabled = !state.isPosting && !state.isSavingDraft && !state.isLoading,
                                    ) {
                                        keyboardController?.hide()
                                        languageDialogOpen = true
                                    }
                                    ComposerAction.Hashtag -> IconButton(
                                        onClick = { applyToolbarEdit(insertHashtag(textFieldValue)) },
                                        enabled = !state.isPosting && !state.isSavingDraft && !state.isLoading &&
                                            state.text.length < state.configuration.maxCharacters,
                                        modifier = Modifier.size(42.dp).semantics {
                                            contentDescription = "ハッシュタグを挿入"
                                        },
                                    ) { Text("#", style = MaterialTheme.typography.titleLarge) }
                                    ComposerAction.DeleteDraft -> ComposerToolbarButton(
                                        Icons.Outlined.DeleteOutline,
                                        "本文をクリア",
                                        enabled = state.text.isNotEmpty() && !state.isPosting && !state.isSavingDraft && !state.isImportingMedia,
                                    ) {
                                        val clearedValue = textFieldValue
                                        val clearedSessionId = state.selectedSession?.sessionId
                                        viewModel.onTextChanged("")
                                        clearUndoJob?.cancel()
                                        clearUndoJob = scope.launch {
                                            val result = snackbarHostState.showTwoSecondSnackbar(
                                                message = "本文をクリアしました",
                                                actionLabel = "元に戻す",
                                            )
                                            if (result == SnackbarResult.ActionPerformed) {
                                                val current = viewModel.uiState.value
                                                if (
                                                    current.text.isEmpty() &&
                                                    current.selectedSession?.sessionId == clearedSessionId &&
                                                    !current.isPosting && !current.isSavingDraft && !current.isImportingMedia
                                                ) {
                                                    applyToolbarEdit(clearedValue)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        val submitEnabled = state.canSubmit
                        val submitInteractionSource = remember { MutableInteractionSource() }
                        val submitPressed by submitInteractionSource.collectIsPressedAsState()
                        val submitContainer by animateColorAsState(
                            targetValue = if (submitEnabled && submitPressed) {
                                MaterialTheme.colorScheme.composeSubmitPressedContainer
                            } else {
                                MaterialTheme.colorScheme.composeSubmitContainer
                            },
                            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                            label = "composeSubmitContainer",
                        )
                        Button(
                            onClick = viewModel::post,
                            enabled = submitEnabled,
                            shapes = ButtonDefaults.shapes(
                                shape = CircleShape,
                                pressedShape = RoundedCornerShape(10.dp),
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier.height(44.dp).padding(start = 6.dp).testTag("compose_submit"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = submitContainer,
                                contentColor = MaterialTheme.colorScheme.onComposeSubmitContainer,
                            ),
                            interactionSource = submitInteractionSource,
                        ) {
                            if (state.isPosting || state.isImportingMedia) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            else {
                                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isEditing) "更新" else if (isReply) "返信" else if (state.quoteStatusId != null) "引用" else "投稿")
                            }
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(contentScrollState)
                .padding(horizontal = 16.dp).testTag("compose_post"),
        ) {
            val avatarShape = state.preferences.timelineDisplay.avatarIconShape.toShape()
            if (state.replyToId != null) {
                ComposeReferencePreview(
                    status = state.replyToStatus,
                    title = if (state.replyTargetFailed) {
                        "取得失敗"
                    } else {
                        state.replyToStatus?.author?.let { "${it.displayName}  @${it.accountName} への返信" }
                            ?: "返信先の投稿"
                    },
                    isError = state.replyTargetFailed,
                    removeLabel = "返信を解除",
                    avatarShape = avatarShape,
                    enabled = !state.isPosting && !state.isSavingDraft,
                    onRemove = viewModel::clearReply,
                )
            }
            if (state.quoteStatusId != null) {
                ComposeReferencePreview(
                    status = state.quoteToStatus,
                    title = state.quoteToStatus?.author?.let {
                        if (state.quotingNative) "${it.displayName} の投稿を引用" else "${it.displayName} の投稿URLを引用"
                    } ?: "引用元の投稿",
                    removeLabel = "引用を解除",
                    avatarShape = avatarShape,
                    enabled = !state.isPosting && !state.isSavingDraft,
                    onRemove = viewModel::clearQuote,
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            ) {
                val session = state.selectedSession
                Surface(
                    onClick = {
                        keyboardController?.hide()
                        accountDialogOpen = true
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("compose_account_switcher"),
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Transparent,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel(session),
                            contentDescription = null,
                            modifier = Modifier.size(36.dp).clip(avatarShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentScale = ContentScale.Crop,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = session?.displayName?.ifBlank { session.username }.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = session?.let { "@${it.username} · ${it.instanceUrl.removePrefix("https://")}" }.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Outlined.ExpandMore,
                            contentDescription = "投稿元を切り替え",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Box {
                    val restricted = state.visibility == PostVisibility.FollowersOnly || state.visibility == PostVisibility.Direct
                    val visibilityInteractionSource = remember { MutableInteractionSource() }
                    val visibilityPressed by visibilityInteractionSource.collectIsPressedAsState()
                    val visibilityCorner by animateDpAsState(
                        targetValue = if (visibilityPressed) 10.dp else 15.dp,
                        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                        label = "composeVisibilityCorner",
                    )
                    val visibilityShape = RoundedCornerShape(visibilityCorner)
                    val visibilityContentColor by animateColorAsState(
                        targetValue = if (restricted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                        label = "composeVisibilityContent",
                    )
                    val visibilityBorderColor by animateColorAsState(
                        targetValue = if (restricted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                        label = "composeVisibilityBorder",
                    )
                    val visibilityContainerColor by animateColorAsState(
                        targetValue = if (restricted) MaterialTheme.colorScheme.primary.copy(alpha = 0.07f) else Color.Transparent,
                        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                        label = "composeVisibilityContainer",
                    )
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .widthIn(min = 48.dp)
                            .testTag("compose_visibility")
                            .alpha(if (state.isVisibilityInitialized) 1f else 0f)
                            .then(
                                if (state.isVisibilityInitialized) {
                                    Modifier.clickable(
                                        interactionSource = visibilityInteractionSource,
                                        indication = null,
                                        role = Role.Button,
                                        onClick = { visibilityMenuOpen = true },
                                    )
                                } else {
                                    Modifier.clearAndSetSemantics {}
                                },
                            ),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Surface(
                            shape = visibilityShape,
                            color = visibilityContainerColor,
                            contentColor = visibilityContentColor,
                            border = BorderStroke(1.dp, visibilityBorderColor),
                            modifier = Modifier
                                .heightIn(min = 30.dp)
                                .clip(visibilityShape)
                                .indication(visibilityInteractionSource, ripple()),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(state.visibility.icon(), contentDescription = null, modifier = Modifier.size(14.5.dp))
                                Spacer(Modifier.width(4.5.dp))
                                Text(
                                    text = state.visibility.label(),
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp),
                                    maxLines = 1,
                                )
                                Spacer(Modifier.width(2.dp))
                                Icon(Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.size(14.5.dp))
                            }
                        }
                    }
                    AppDropdownMenu(
                        expanded = state.isVisibilityInitialized && visibilityMenuOpen,
                        onDismissRequest = { visibilityMenuOpen = false },
                    ) {
                        PostVisibility.entries.forEachIndexed { index, visibility ->
                            if (index > 0) AppMenuDivider()
                            AppDropdownMenuItem(
                                label = visibility.label(),
                                leadingIcon = { Icon(visibility.icon(), contentDescription = null, Modifier.size(18.dp)) },
                                isSelected = visibility == state.visibility,
                                onClick = { visibilityMenuOpen = false; viewModel.setVisibility(visibility) },
                            )
                        }
                    }
                }
            }
            if (cwEnabled) {
                val cwInteractionSource = remember { MutableInteractionSource() }
                val cwFocused by cwInteractionSource.collectIsFocusedAsState()
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 48.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = if (cwFocused) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (cwFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(8.dp))
                        BasicTextField(
                            value = state.spoilerText,
                            onValueChange = viewModel::onSpoilerChanged,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            interactionSource = cwInteractionSource,
                            modifier = Modifier.weight(1f).semantics { contentDescription = "内容警告" },
                            decorationBox = { innerTextField ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (state.spoilerText.isEmpty()) {
                                        Text("内容警告", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    innerTextField()
                                }
                            },
                        )
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(top = if (cwEnabled) 14.dp else 8.dp)) {
                Box(Modifier.fillMaxWidth().heightIn(min = 112.dp)) {
                    if (textFieldValue.text.isEmpty()) {
                        Text(
                            if (isReply) "返信を入力" else "いまどうしてる？",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    BasicTextField(
                        value = textFieldValue,
                        onValueChange = { value ->
                            if (state.acceptsTextLength(value.text.length)) {
                                textFieldValue = value
                                viewModel.onTextChanged(value.text)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 112.dp)
                            .focusRequester(focusRequester).testTag("compose_text"),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    )
                }
                val maxCharacters = state.configuration.maxCharacters.coerceAtLeast(1)
                val remainingCharacters = state.configuration.maxCharacters - state.text.length
                val charProgress = (state.text.length.toFloat() / maxCharacters).coerceIn(0f, 1f)
                val remainingColor = when {
                    remainingCharacters <= 0 -> MaterialTheme.colorScheme.error
                    remainingCharacters <= 20 -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val ringColor = when {
                    remainingCharacters <= 0 -> MaterialTheme.colorScheme.error
                    remainingCharacters <= 20 -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                }
                Row(
                    modifier = Modifier.align(Alignment.End).padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CircularProgressIndicator(
                        progress = { charProgress },
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = ringColor,
                        trackColor = MaterialTheme.colorScheme.outlineVariant,
                    )
                    Text(
                        text = "${remainingCharacters}文字",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = if (remainingCharacters <= 20) FontWeight.SemiBold else FontWeight.Normal,
                        color = remainingColor,
                    )
                }
            }

            if (state.attachments.isNotEmpty()) {
                val mediaSensitive = state.sensitive || state.spoilerText.isNotBlank()
                val canChangeMediaSensitivity = state.spoilerText.isBlank() && !state.isLoading &&
                    !state.isPosting && !state.isSavingDraft && !state.isImportingMedia
                Text(
                    "添付メディア ${state.attachments.size}件",
                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.attachments.chunked(2).forEach { rowAttachments ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowAttachments.forEach { attachment ->
                            ComposerAttachmentTile(
                                attachment = attachment,
                                modifier = Modifier.weight(1f),
                                enabled = !state.isPosting && !state.isSavingDraft && !state.isLoading,
                                onRetry = { viewModel.retryMedia(attachment.uri) },
                                onRemove = { viewModel.removeAttachment(attachment.uri) },
                                onEditAlt = {
                                    altEditingUri = attachment.uri
                                    altEditorText = attachment.description
                                },
                            )
                        }
                        if (rowAttachments.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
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
                                onValueChange = viewModel::setSensitive,
                            )
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .testTag("compose_media_sensitive"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("メディアを閲覧注意にする")
                            if (state.spoilerText.isNotBlank()) {
                                Text(
                                    "内容警告により自動で設定されます",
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

            if (!isEditing && state.pollOptions.isNotEmpty()) {
                ComposerPollEditor(state, viewModel)
            }

            state.errorMessage?.let {
                Text(it, modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.error)
            }
            if (state.configuration.supportedMimeTypes == null &&
                (state.errorMessage != null || state.pendingSharedMediaCount > 0 || state.attachments.isNotEmpty())) {
                TextButton(onClick = viewModel::retryMediaConfiguration,
                    enabled = !state.isLoading && !state.isImportingMedia && !state.isPosting && !state.isSavingDraft) {
                    Text("サーバー設定を再取得")
                }
            }
            if (state.pendingSharedMediaCount > 0) {
                TextButton(onClick = viewModel::discardPendingSharedMedia,
                    enabled = !state.isLoading && !state.isImportingMedia && !state.isPosting && !state.isSavingDraft) {
                    Text("共有添付を取り消す（${state.pendingSharedMediaCount}件）")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (accountDialogOpen) {
        AccountSwitchDialog(
            title = "投稿元を切り替える",
            sessions = state.sessions,
            selectedSessionId = state.selectedSession?.sessionId,
            onSelected = { sessionId ->
                accountDialogOpen = false
                viewModel.switchPostingAccount(sessionId)
            },
            onDismiss = { accountDialogOpen = false },
        )
    }

    if (draftSheetOpen) {
        Dialog(onDismissRequest = { draftSheetOpen = false }) {
            Surface(
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp),
                shape = RoundedCornerShape(20.dp),
                tonalElevation = 6.dp,
            ) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("下書き（${state.drafts.size}件）", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        IconButton(onClick = { draftSheetOpen = false }) {
                            Icon(Icons.Outlined.Close, contentDescription = "閉じる")
                        }
                    }
                    if (state.drafts.isEmpty()) {
                        Text("保存された下書きはありません", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp)) {
                        items(state.drafts, key = { it.key }) { draft ->
                        DraftListItem(
                            draft = draft,
                            session = state.sessions.find { it.sessionId == draft.sessionId },
                            enabled = !state.isSavingDraft && !state.isLoading && !state.isPosting && !state.isImportingMedia,
                            onRestore = {
                                    draftSheetOpen = false
                                    cwEnabled = draft.spoilerText.isNotBlank()
                                    viewModel.restoreDraft(draft)
                                    focusRequester.requestFocus()
                                    keyboardController?.show()
                            },
                            onDelete = { draftToDelete = draft },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
    }

    if (languageDialogOpen) {
        PostLanguageDialog(
            selected = state.language,
            onSelect = {
                viewModel.setLanguage(it)
                languageDialogOpen = false
                focusRequester.requestFocus()
                keyboardController?.show()
            },
            onDismiss = { languageDialogOpen = false },
        )
    }

    if (mentionSheetOpen) {
        Dialog(onDismissRequest = { mentionSheetOpen = false }) {
            Surface(
                modifier = Modifier.fillMaxWidth().heightIn(max = 620.dp),
                shape = RoundedCornerShape(20.dp),
                tonalElevation = 6.dp,
            ) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("メンションするアカウント", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        IconButton(onClick = { mentionSheetOpen = false }) {
                            Icon(Icons.Outlined.Close, contentDescription = "閉じる")
                        }
                    }
                    when {
                        state.isLoadingMentions -> Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) {
                            AppLoadingIndicator()
                        }
                        state.mentionCandidates.isEmpty() -> Text(
                            "フォロー中のアカウントはありません",
                            Modifier.padding(20.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
                            items(state.mentionCandidates, key = { it.id }) { account ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                viewModel.insertMention(account)
                                mentionSheetOpen = false
                                focusRequester.requestFocus()
                                keyboardController?.show()
                            }.padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel(account.avatarUrl),
                                null,
                                Modifier.size(40.dp).clip(CircleShape),
                                contentScale = ContentScale.Crop,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                CustomEmojiText(account.displayName, account.customEmojis, fontWeight = FontWeight.SemiBold)
                                Text("@${account.accountName}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
    }
    }

    if (emojiSheetOpen) {
        viewModel.emojiPickerConnection()?.let { connection ->
            EmojiPickerHost(
                connection = connection,
                canUndo = false,
                title = "絵文字",
                selectionLabel = "この絵文字を挿入",
                onDismiss = { emojiSheetOpen = false },
                onSelected = { selected ->
                    emojiSheetOpen = false
                    if (selected != null) {
                        val insertion = if (state.customEmojis.any { it.shortcode == selected }) ":$selected:" else selected
                        val selection = textFieldValue.selection
                        val newText = textFieldValue.text.replaceRange(selection.min, selection.max, insertion)
                        if (newText.length <= state.configuration.maxCharacters) {
                            textFieldValue = TextFieldValue(newText, TextRange(selection.min + insertion.length))
                            viewModel.onTextChanged(newText)
                            viewModel.recordUsedEmoji(selected)
                        }
                        focusAfterEmoji = true
                    }
                }
            )
        }
    }

    if (state.altReminderVisible) {
        AlertDialog(
            onDismissRequest = viewModel::dismissAltReminder,
            title = { Text("代替テキストが未入力です") },
            text = { Text("説明のないメディアがあります。このまま投稿しますか？") },
            confirmButton = { TextButton(onClick = viewModel::postIgnoringMissingAlt) { Text("このまま投稿") } },
            dismissButton = { TextButton(onClick = viewModel::dismissAltReminder) { Text("編集に戻る") } },
        )
    }

    draftToDelete?.let { draft ->
        AlertDialog(
            onDismissRequest = { draftToDelete = null },
            title = { Text("下書きを削除") },
            text = { Text("この下書きを削除しますか？") },
            confirmButton = {
                DestructiveConfirmButton(
                    text = "削除",
                    onClick = {
                        viewModel.deleteDraft(draft)
                        draftToDelete = null
                    },
                )
            },
            dismissButton = { TextButton(onClick = { draftToDelete = null }) { Text("キャンセル") } },
        )
    }

    altEditingUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { altEditingUri = null },
            title = { Text("代替テキスト（ALT）") },
            text = {
                OutlinedTextField(
                    value = altEditorText,
                    onValueChange = { altEditorText = it.take(state.configuration.mediaDescriptionLimit) },
                    label = { Text("画像や動画の内容") },
                    minLines = 3,
                    maxLines = 6,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setAttachmentDescription(uri, altEditorText)
                    altEditingUri = null
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { altEditingUri = null }) { Text("キャンセル") } },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ComposerAttachmentTile(
    attachment: DraftAttachment,
    modifier: Modifier = Modifier,
    enabled: Boolean,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onEditAlt: () -> Unit,
) {
    var showDetails by remember(attachment.uri) { mutableStateOf(false) }
    if (showDetails) AlertDialog(
        onDismissRequest = { showDetails = false },
        title = { Text("メディアのエラー詳細") },
        text = { Text(attachment.errorDetail ?: attachment.errorMessage.orEmpty()) },
        confirmButton = { TextButton(onClick = { showDetails = false }) { Text("閉じる") } },
    )
    val context = LocalContext.current
    val bytes = remember(attachment.uri) { attachment.uri.toUri().path?.let(::File)?.length() ?: 0L }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(8.dp)) {
            Box {
                if (attachment.mimeType.startsWith("audio/")) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1.35f).clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.AudioFile, contentDescription = "音声ファイル", modifier = Modifier.size(48.dp))
                    }
                } else {
                    AsyncImage(
                        model = attachment.uri,
                        contentDescription = attachment.description.ifBlank { "添付メディア" },
                        modifier = Modifier.fillMaxWidth().aspectRatio(1.35f).clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop,
                    )
                }
                IconButton(
                    onClick = onRemove,
                    enabled = enabled,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
                        .background(Color.Black.copy(alpha = 0.65f), CircleShape),
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = "添付を削除", tint = Color.White)
                }
            }
            Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when (attachment.transferState) {
                    MediaTransferState.Waiting -> Text("送信待ち", style = MaterialTheme.typography.labelSmall)
                    MediaTransferState.Uploading -> {
                        val progress = attachment.progress
                        if (progress == null) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                        else LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        Text(if (progress != null && progress >= 1f) "送信済み・応答待ち…"
                            else "送信中 ${progress?.let { "${(it * 100).toInt()}%" }.orEmpty()}",
                            style = MaterialTheme.typography.labelSmall)
                    }
                    MediaTransferState.Processing, MediaTransferState.UpdatingAlt -> {
                        LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                        Text(if (attachment.transferState == MediaTransferState.UpdatingAlt) "ALTを反映中…" else "サーバーで処理中…",
                            style = MaterialTheme.typography.labelSmall)
                    }
                    MediaTransferState.Failed, MediaTransferState.CheckAgain -> {
                        Text("⚠ ${attachment.errorMessage.orEmpty()}", color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall)
                        Row {
                            TextButton(onClick = onRetry, enabled = enabled) {
                                Text(if (attachment.transferState == MediaTransferState.CheckAgain) "再確認" else "再試行")
                            }
                            if (attachment.errorDetail != null) TextButton(onClick = { showDetails = true }) { Text("詳細") }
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
                        attachment.description.takeIf(String::isNotBlank)?.let { "ALT: $it" } ?: "ALT未設定",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onEditAlt, enabled = enabled, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = if (attachment.description.isBlank()) "ALTを追加" else "ALTを編集",
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ComposerToolbarButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val containerColor by animateColorAsState(
        targetValue = if (active && enabled) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "composerToolbarContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (active && enabled) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "composerToolbarContent",
    )
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(42.dp).background(containerColor, CircleShape),
        colors = IconButtonDefaults.iconButtonColors(contentColor = contentColor),
    ) {
        Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun ComposeReferencePreview(
    status: TimelineStatus?,
    title: String,
    removeLabel: String,
    avatarShape: androidx.compose.ui.graphics.Shape,
    enabled: Boolean,
    onRemove: () -> Unit,
    isError: Boolean = false,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            status?.let {
                AsyncImage(
                    model = io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel(it.author.avatarUrl),
                    contentDescription = "${it.author.displayName}のアイコン",
                    modifier = Modifier.size(38.dp).clip(avatarShape),
                    contentScale = ContentScale.Crop,
                )
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f).then(if (status == null) Modifier.align(Alignment.CenterVertically) else Modifier)) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isError) MaterialTheme.colorScheme.error else Color.Unspecified,
                )
                status?.let {
                    val previewText = remember(it.contentHtml) {
                        HtmlCompat.fromHtml(it.contentHtml, HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim()
                    }
                    Text(
                        previewText,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onRemove, enabled = enabled) {
                Icon(Icons.Outlined.Close, contentDescription = removeLabel)
            }
        }
    }
}

private fun PostVisibility.label() = when (this) {
    PostVisibility.Public -> "公開"
    PostVisibility.Unlisted -> "ひかえめな公開"
    PostVisibility.FollowersOnly -> "フォロワー限定"
    PostVisibility.Direct -> "指定した相手のみ"
}

private fun PostVisibility.icon(): ImageVector = when (this) {
    PostVisibility.Public -> Icons.Outlined.Public
    PostVisibility.Unlisted -> Icons.Outlined.Group
    PostVisibility.FollowersOnly -> Icons.Outlined.Lock
    PostVisibility.Direct -> Icons.Outlined.AlternateEmail
}
