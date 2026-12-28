package io.github.ponpokoo.mastodonclient.feature.compose

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.ComposerAction
import io.github.ponpokoo.mastodonclient.domain.model.DraftAttachment
import io.github.ponpokoo.mastodonclient.feature.common.AccountSwitchDialog
import io.github.ponpokoo.mastodonclient.feature.common.AppDialogCard
import io.github.ponpokoo.mastodonclient.feature.common.AppDialogHeader
import io.github.ponpokoo.mastodonclient.feature.common.AppDialogItemDivider
import io.github.ponpokoo.mastodonclient.feature.common.AppModalDialog
import io.github.ponpokoo.mastodonclient.feature.common.DestructiveConfirmButton
import io.github.ponpokoo.mastodonclient.feature.common.LocalComposeOverlayState
import io.github.ponpokoo.mastodonclient.feature.common.resolve
import io.github.ponpokoo.mastodonclient.feature.common.showTwoSecondSnackbar
import io.github.ponpokoo.mastodonclient.feature.emoji.EmojiPickerHost
import io.github.ponpokoo.mastodonclient.feature.media.MediaTransitionHost
import io.github.ponpokoo.mastodonclient.feature.media.rememberMediaSourceGroup
import io.github.ponpokoo.mastodonclient.feature.media.rememberMediaTransitionState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ComposePostScreen(
    viewModel: ComposePostViewModel,
    isEditing: Boolean = false,
    onClose: () -> Unit,
    onPosted: () -> Unit,
    showDraftsInitially: Boolean = false,
    onCloseByDrag: (() -> Unit)? = null,
    hostedInOverlay: Boolean = false,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isReply = state.replyToId != null
    val context = LocalContext.current
    val resources = LocalResources.current
    var accountDialogOpen by remember { mutableStateOf(false) }
    var visibilityMenuOpen by remember { mutableStateOf(false) }
    var emojiSheetOpen by remember { mutableStateOf(false) }
    var focusAfterEmoji by remember { mutableStateOf(false) }
    var draftSheetOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(showDraftsInitially) }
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
                val closeAction = onCloseByDrag ?: onClose
                if (!viewModel.retainInputThen(closeAction)) {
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
    val previewMotion = rememberMediaTransitionState()
    val previewSessionKey = state.selectedSession?.sessionId ?: "compose"
    val overlayState = if (hostedInOverlay) LocalComposeOverlayState.current else null
    var initialFocusRequested by remember { mutableStateOf(false) }
    BackHandler(enabled = !previewMotion.active, onBack = ::requestClose)
    LaunchedEffect(state.canClose) {
        if (!state.canClose) {
            dismissOffset.snapTo(0f)
            previewMotion.clear()
        }
    }
    LaunchedEffect(state.posted) {
        if (state.posted) {
            keyboardController?.hide()
            onPosted()
        }
    }
    LaunchedEffect(overlayState) {
        if (!draftSheetOpen && !initialFocusRequested) {
            initialFocusRequested = true
            if (overlayState != null) {
                snapshotFlow { overlayState.isReadyForInput }.first { it }
            }
            focusRequester.requestFocus()
            keyboardController?.show()
        }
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
            if (it.id == R.string.compose_draft_saved) {
                cwEnabled = false
                altEditingUri = null
                if (snackbarHostState.showTwoSecondSnackbar(it.resolve(resources), resources.getString(R.string.compose_view_drafts)) == SnackbarResult.ActionPerformed) {
                    keyboardController?.hide()
                    draftSheetOpen = true
                }
            } else {
                snackbarHostState.showTwoSecondSnackbar(it.resolve(resources))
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

    MediaTransitionHost(
        motion = previewMotion,
        sessionKey = previewSessionKey,
        routeId = "compose",
        sessionReady = state.selectedSession != null,
        allowSave = false,
        allowOverview = false,
    ) {
        val mediaSourceGroup = rememberMediaSourceGroup()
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
                title = { Text(if (isEditing) stringResource(R.string.compose_edit_post) else if (isReply) stringResource(R.string.action_reply) else stringResource(R.string.compose_new_post)) },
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
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.action_close))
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
                            Text(if (state.drafts.isEmpty()) stringResource(R.string.compose_drafts_title) else pluralStringResource(R.plurals.compose_drafts_tab_count, state.drafts.size, state.drafts.size))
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
                ComposerBottomBar(
                    state = state,
                    isEditing = isEditing,
                    isReply = isReply,
                    cwEnabled = cwEnabled,
                    hasContent = hasContent,
                    onAction = { action ->
                        when (action) {
                            ComposerAction.Media -> mediaPicker.launch(
                                androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                            ComposerAction.Poll -> {
                                if (state.pollOptions.isEmpty()) viewModel.enablePoll() else viewModel.disablePoll()
                            }
                            ComposerAction.Emoji -> emojiSheetOpen = true
                            ComposerAction.ContentWarning -> {
                                cwEnabled = !cwEnabled
                                if (!cwEnabled) viewModel.onSpoilerChanged("")
                            }
                            ComposerAction.Mention -> {
                                viewModel.loadMentionCandidates()
                                keyboardController?.hide()
                                mentionSheetOpen = true
                            }
                            ComposerAction.SaveDraft -> viewModel.saveDraft()
                            ComposerAction.Language -> {
                                keyboardController?.hide()
                                languageDialogOpen = true
                            }
                            ComposerAction.Hashtag -> applyToolbarEdit(insertHashtag(textFieldValue))
                            ComposerAction.DeleteDraft -> {
                                val clearedValue = textFieldValue
                                val clearedSessionId = state.selectedSession?.sessionId
                                viewModel.onTextChanged("")
                                clearUndoJob?.cancel()
                                clearUndoJob = scope.launch {
                                    val result = snackbarHostState.showTwoSecondSnackbar(
                                        message = resources.getString(R.string.compose_body_cleared),
                                        actionLabel = resources.getString(R.string.action_undo),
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
                    },
                    onSubmit = viewModel::post,
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(contentScrollState)
                .padding(horizontal = 16.dp).testTag("compose_post"),
        ) {
            ComposerPostContext(
                state = state,
                visibilityMenuOpen = visibilityMenuOpen,
                onClearReply = viewModel::clearReply,
                onClearQuote = viewModel::clearQuote,
                onOpenAccountDialog = {
                    keyboardController?.hide()
                    accountDialogOpen = true
                },
                onVisibilityMenuOpenChange = { visibilityMenuOpen = it },
                onVisibilitySelected = { visibility ->
                    visibilityMenuOpen = false
                    viewModel.setVisibility(visibility)
                },
            )
            ComposerTextFields(
                state = state,
                isReply = isReply,
                cwEnabled = cwEnabled,
                textFieldValue = textFieldValue,
                focusRequester = focusRequester,
                onSpoilerChange = viewModel::onSpoilerChanged,
                onBodyChange = { value ->
                    if (state.acceptsTextLength(value.text.length)) {
                        textFieldValue = value
                        viewModel.onTextChanged(value.text)
                    }
                },
            )

            if (state.attachments.isNotEmpty()) {
                ComposerAttachments(
                    state = state,
                    mediaSourceGroup = mediaSourceGroup,
                    onPreviewImage = { attachment ->
                        val images = state.attachments.filter(DraftAttachment::isPreviewableImage)
                        val index = images.indexOfFirst { it.uri == attachment.uri }
                        if (index >= 0) {
                            keyboardController?.hide()
                            val mediaItems = images.map(DraftAttachment::toPreviewMediaAttachment)
                            mediaSourceGroup.prepare(mediaItems[index])
                            previewMotion.open(mediaItems, index, previewSessionKey, "compose")
                        }
                    },
                    onMoveAttachment = viewModel::moveAttachment,
                    onRetry = viewModel::retryMedia,
                    onRemove = viewModel::removeAttachment,
                    onEditAlt = { attachment ->
                        altEditingUri = attachment.uri
                        altEditorText = attachment.description
                    },
                    onSensitiveChange = viewModel::setSensitive,
                )
            }

            if (!isEditing && state.pollOptions.isNotEmpty()) {
                ComposerPollEditor(state, viewModel)
            }

            state.errorMessage?.let {
                Text(it.resolve(), modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.error)
            }
            if (state.configuration.supportedMimeTypes == null &&
                (state.errorMessage != null || state.pendingSharedMediaCount > 0 || state.attachments.isNotEmpty())) {
                TextButton(onClick = viewModel::retryMediaConfiguration,
                    enabled = !state.isLoading && !state.isImportingMedia && !state.isPosting && !state.isSavingDraft) {
                    Text(stringResource(R.string.compose_reload_server_config))
                }
            }
            if (state.pendingSharedMediaCount > 0) {
                TextButton(onClick = viewModel::discardPendingSharedMedia,
                    enabled = !state.isLoading && !state.isImportingMedia && !state.isPosting && !state.isSavingDraft) {
                    Text(pluralStringResource(R.plurals.compose_discard_shared_count, state.pendingSharedMediaCount, state.pendingSharedMediaCount))
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        }
    }

    if (accountDialogOpen) {
        AccountSwitchDialog(
            title = stringResource(R.string.compose_switch_account_title),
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
        AppModalDialog(
            onDismiss = { draftSheetOpen = false },
            maxHeight = 560.dp,
        ) {
            AppDialogHeader(
                title = pluralStringResource(R.plurals.compose_drafts_sheet_count, state.drafts.size, state.drafts.size),
                closeContentDescription = stringResource(R.string.action_close),
                onDismiss = { draftSheetOpen = false },
            )
            AppDialogCard(modifier = Modifier.weight(1f, fill = false)) {
                if (state.drafts.isEmpty()) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(R.string.compose_drafts_empty),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(Modifier.fillMaxWidth()) {
                        itemsIndexed(state.drafts, key = { _, it -> it.key }) { index, draft ->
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
                            if (index < state.drafts.lastIndex) {
                                AppDialogItemDivider(startIndent = DraftContentInset, endIndent = DraftContentInset)
                            }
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
        MentionAccountDialog(
            query = state.mentionSearchQuery,
            following = state.mentionCandidates,
            searchResults = state.mentionSearchResults,
            currentText = state.text,
            isLoadingFollowing = state.isLoadingMentions,
            isSearching = state.isSearchingMentions,
            onQueryChange = viewModel::updateMentionSearchQuery,
            onClearQuery = viewModel::clearMentionSearch,
            onSelect = { account ->
                viewModel.insertMention(account)
                viewModel.clearMentionSearch()
                mentionSheetOpen = false
                focusRequester.requestFocus()
                keyboardController?.show()
            },
            onDismiss = {
                viewModel.clearMentionSearch()
                mentionSheetOpen = false
            },
        )
    }

    if (emojiSheetOpen) {
        viewModel.emojiPickerConnection()?.let { connection ->
            EmojiPickerHost(
                connection = connection,
                title = stringResource(R.string.compose_emoji_picker_title),
                selectionLabel = stringResource(R.string.compose_insert_emoji),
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
            title = { Text(stringResource(R.string.compose_alt_reminder_title)) },
            text = { Text(stringResource(R.string.compose_alt_reminder_message)) },
            confirmButton = { TextButton(onClick = viewModel::postIgnoringMissingAlt) { Text(stringResource(R.string.compose_post_without_alt)) } },
            dismissButton = { TextButton(onClick = viewModel::dismissAltReminder) { Text(stringResource(R.string.compose_back_to_editing)) } },
        )
    }

    draftToDelete?.let { draft ->
        AlertDialog(
            onDismissRequest = { draftToDelete = null },
            title = { Text(stringResource(R.string.compose_delete_draft_title)) },
            text = { Text(stringResource(R.string.compose_delete_draft_confirmation)) },
            confirmButton = {
                DestructiveConfirmButton(
                    text = stringResource(R.string.action_delete),
                    onClick = {
                        viewModel.deleteDraft(draft)
                        draftToDelete = null
                    },
                )
            },
            dismissButton = { TextButton(onClick = { draftToDelete = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    altEditingUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { altEditingUri = null },
            title = { Text(stringResource(R.string.compose_alt_editor_title)) },
            text = {
                OutlinedTextField(
                    value = altEditorText,
                    onValueChange = { altEditorText = it.take(state.configuration.mediaDescriptionLimit) },
                    label = { Text(stringResource(R.string.compose_alt_editor_placeholder)) },
                    minLines = 3,
                    maxLines = 6,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setAttachmentDescription(uri, altEditorText)
                    altEditingUri = null
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = { TextButton(onClick = { altEditingUri = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
