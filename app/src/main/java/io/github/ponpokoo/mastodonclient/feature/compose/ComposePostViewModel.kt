package io.github.ponpokoo.mastodonclient.feature.compose

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.ComposeDraft
import io.github.ponpokoo.mastodonclient.core.preferences.PostVisibility
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.ComposerConfiguration
import io.github.ponpokoo.mastodonclient.domain.model.CreateStatusRequest
import io.github.ponpokoo.mastodonclient.domain.model.DraftAttachment
import io.github.ponpokoo.mastodonclient.domain.model.EditableStatus
import io.github.ponpokoo.mastodonclient.domain.model.MediaTransferState
import io.github.ponpokoo.mastodonclient.domain.model.PollValidationError
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.hasSameCredentials
import io.github.ponpokoo.mastodonclient.domain.model.requiresAuthentication
import io.github.ponpokoo.mastodonclient.domain.model.validationError
import io.github.ponpokoo.mastodonclient.domain.repository.AuthRepository
import io.github.ponpokoo.mastodonclient.domain.repository.DraftMediaRepository
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession
import io.github.ponpokoo.mastodonclient.feature.common.messageOrResource
import io.github.ponpokoo.mastodonclient.feature.common.messageResource
import io.github.ponpokoo.mastodonclient.feature.emoji.EmojiPickerConnection
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ComposePostViewModel(
    private val initialReplyToId: String?,
    private val editStatusId: String?,
    private val timelineRepository: TimelineRepository,
    private val authRepository: AuthRepository,
    private val preferencesStore: UserPreferencesStore,
    private val deleteDraftFile: (String) -> Unit,
    private val draftMediaRepository: DraftMediaRepository,
    private val initialQuoteStatusId: String? = null,
    private val initialQuoteStatusUrl: String? = null,
    private val nativeQuote: Boolean = false,
    private val initialSharedText: String? = null,
    private val initialSharedMediaUris: List<String> = emptyList(),
    private val logMediaFailure: (String) -> Unit = { android.util.Log.w("MediaUpload", it) },
    private val browsing: BrowsingSession? = null,
) : ViewModel() {
    data class PostedReply(
        val snapshot: BrowsingSession.Snapshot,
        val account: AccountSession,
        val statusId: String,
    )

    private var postedReply: PostedReply? = null

    fun consumePostedReply(): PostedReply? = postedReply.also { postedReply = null }

    private val _uiState = MutableStateFlow(ComposePostUiState(
        replyToId = initialReplyToId,
        needsInitialReplyMentions = initialReplyToId != null,
    ))
    val uiState: StateFlow<ComposePostUiState> = _uiState.asStateFlow()
    private var idempotencyKey = UUID.randomUUID().toString()
    private var submittedRequest: Pair<AccountSession, CreateStatusRequest>? = null

    private fun resetSubmission() {
        idempotencyKey = UUID.randomUUID().toString()
        submittedRequest = null
    }

    private val references: ComposePostReferences = ComposePostReferences(
        _uiState, timelineRepository, viewModelScope, initialReplyToId, initialQuoteStatusId,
        initialQuoteStatusUrl, nativeQuote,
        removeComposeBuffer = { preferencesStore.removeComposeBuffer(draftKey(it.sessionId)) },
    )
    private var initialShareApplied = false
    private val media = ComposePostMedia(
        _uiState, timelineRepository, draftMediaRepository, deleteDraftFile, viewModelScope, ::change, logMediaFailure,
    )
    private var restoredDraftKey: String? = null
    private var postingJob: Job? = null
    private val suggestions = ComposePostSuggestions(
        _uiState, timelineRepository, preferencesStore, viewModelScope, mediaGeneration = { media.generation },
    )

    fun retryMedia(uri: String) = media.retryMedia(uri)

    init {
        viewModelScope.launch {
            val sessions = authRepository.getSessions()
            val selected = authRepository.restoreSession() ?: sessions.firstOrNull()
            selected?.let { timelineRepository.prepareServerSettings(it) }
            val preferences = preferencesStore.preferences.first()
            _uiState.update {
                it.copy(
                    sessions = sessions,
                    selectedSession = selected,
                    preferences = preferences,
                    visibility = preferences.forAccount(selected?.sessionId).defaultVisibility,
                    drafts = preferencesStore.drafts.first().filter { draft -> draft.sessionId == selected?.sessionId }
                        .sortedByDescending(ComposeDraft::updatedAtEpochMillis),
                    isLoading = selected != null,
                    quotingNative = references.activeQuoteStatusId != null && references.activeNativeQuote,
                    quoteStatusId = references.activeQuoteStatusId,
                ).withFreshDefaults(selected, preferences)
            }
            selected?.let { session ->
                observeAccountDisplay()
                loadAccountData(session, restoreBuffer = editStatusId == null, sharedMediaUris = initialSharedMediaUris)
                if (_uiState.value.selectedSession?.hasSameCredentials(session) != true) return@launch
                applyInitialShare()
                media.consumePendingShare()
                references.loadQuoteTarget(session)
                editStatusId?.let { statusId ->
                    val result = timelineRepository.getEditableStatus(session, statusId)
                    currentCoroutineContext().ensureActive()
                    if (_uiState.value.selectedSession?.hasSameCredentials(session) != true) return@launch
                    result.fold(
                        onSuccess = { source -> _uiState.update { state -> state.copy(
                            text = source.text,
                            spoilerText = source.spoilerText,
                            sensitive = source.sensitive,
                            language = source.language,
                            isLoading = false,
                        ) } },
                        onFailure = { error -> _uiState.update { it.copy(
                            isLoading = false,
                            errorMessage = error.messageOrResource(messageResource(R.string.compose_edit_load_failed)),
                        ) } },
                    )
                }
            }
        }
    }

    fun onTextChanged(text: String) {
        val state = _uiState.value
        if (state.isSavingDraft || state.isPosting || !state.acceptsTextLength(text.length)) return
        references.onTextChanged(state, text)
        change { it.copy(text = text) }
    }

    private fun observeAccountDisplay() {
        viewModelScope.launch {
            authRepository.observeSessions().collect { sessions ->
                val selected = _uiState.value.selectedSession
                if (selected != null && sessions.none { it.hasSameCredentials(selected) }) {
                    postingJob?.cancel()
                    suggestions.cancelMentions()
                    suggestions.cancelEmojiLoad()
                    media.stopMedia()
                    media.clearPendingShare()
                    references.cancelTargetLoads()
                    _uiState.update { ComposePostUiState(sessions = sessions, preferences = it.preferences,
                        isLoading = false, errorMessage = messageResource(R.string.compose_account_changed)) }
                    return@collect
                }
                _uiState.update { state ->
                    val current = state.selectedSession
                    val updated = sessions.firstOrNull { it.sessionId == current?.sessionId }
                    state.copy(sessions = sessions,
                        selectedSession = if (current?.hasSameCredentials(updated) == true) updated else current)
                }
            }
        }
    }

    fun clearReply() = references.clearReply()
    fun clearQuote() = references.clearQuote()

    fun onSpoilerChanged(text: String) = change { it.copy(spoilerText = text) }

    private fun ComposePostUiState.withFreshDefaults(session: AccountSession?, preferences: AppPreferences): ComposePostUiState {
        val defaults = session?.let { timelineRepository.serverSettings.value[it.sessionId]?.takeIf { saved -> saved.belongsTo(it) }?.defaults }
        val local = preferences.forAccount(session?.sessionId)
        return copy(visibility = defaults?.visibility?.let(PostVisibility::fromApi) ?: local.defaultVisibility,
            sensitive = if (editStatusId == null) local.defaultSensitive else sensitive,
            language = defaults?.language, quotePolicy = defaults?.quotePolicy, quotePolicySupported = defaults?.quotePolicySupported == true)
    }

    fun setVisibility(value: PostVisibility) {
        if (_uiState.value.isSavingDraft) return
        change { it.copy(visibility = value, isVisibilityInitialized = true) }
    }
    fun setSensitive(value: Boolean) = change { it.copy(sensitive = value) }
    fun setLanguage(value: String?) {
        if (_uiState.value.isSavingDraft || _uiState.value.isPosting || _uiState.value.isLoading) return
        change { it.copy(language = value) }
    }

    fun importMedia(uris: List<String>) = media.importMedia(uris)

    private fun applyInitialShare() {
        if (initialShareApplied) return
        initialShareApplied = true
        initialSharedText?.trim()?.takeIf(String::isNotEmpty)?.let { sharedText ->
            _uiState.update { state ->
                val merged = when {
                    sharedText in state.text -> state.text
                    state.text.isBlank() -> sharedText
                    else -> "${state.text.trimEnd()}\n$sharedText"
                }
                state.copy(text = merged.take(state.configuration.maxCharacters))
            }
        }
    }

    fun discardPendingSharedMedia() = media.discardPendingSharedMedia()
    fun retryMediaConfiguration() = media.retryMediaConfiguration()
    fun removeAttachment(uri: String) = media.removeAttachment(uri)
    fun setAttachmentDescription(uri: String, description: String) = media.setAttachmentDescription(uri, description)
    fun moveAttachment(uri: String, toIndex: Int) = media.moveAttachment(uri, toIndex)

    fun enablePoll() = change { state ->
        if (state.isImportingMedia) state.copy(actionMessage = messageResource(R.string.compose_attachments_importing))
        else if (state.attachments.isNotEmpty()) state.copy(errorMessage = messageResource(R.string.compose_poll_media_conflict))
        else state.copy(pollOptions = listOf("", ""),
            pollExpiresInSeconds = state.pollExpiresInSeconds.coerceIn(state.configuration.polls.minExpiration, state.configuration.polls.maxExpiration))
    }

    fun disablePoll() = change { it.copy(pollOptions = emptyList()) }
    fun addPollOption() = change { if (it.pollOptions.size < it.configuration.polls.maxOptions) it.copy(pollOptions = it.pollOptions + "") else it }
    fun setPollOption(index: Int, value: String) = change { state ->
        state.copy(pollOptions = state.pollOptions.mapIndexed { i, current -> if (i == index) value else current })
    }
    fun setPollMultiple(value: Boolean) = change { it.copy(pollMultiple = value) }
    fun setPollHideTotals(value: Boolean) = change { it.copy(pollHideTotals = value) }
    fun setPollDuration(seconds: Long) = change { it.copy(pollExpiresInSeconds = seconds) }
    fun removePollOption(index: Int) = change { state ->
        if (state.pollOptions.size <= 2) state else state.copy(pollOptions = state.pollOptions.filterIndexed { i, _ -> i != index })
    }

    internal fun emojiPickerConnection(): EmojiPickerConnection? = suggestions.emojiPickerConnection()

    fun recordUsedEmoji(emoji: String) = suggestions.recordUsedEmoji(emoji)

    suspend fun loadEmojiFavorites(sessionId: String): List<String> = suggestions.loadEmojiFavorites(sessionId)

    suspend fun setEmojiFavorite(sessionId: String, emoji: String, favorite: Boolean): List<String> =
        suggestions.setEmojiFavorite(sessionId, emoji, favorite)

    fun insertMention(account: StatusAuthor) {
        val mention = "@${account.accountName}"
        val current = _uiState.value.text
        if (!Regex("(^|\\s)${Regex.escape(mention)}(?=\\s|$)").containsMatchIn(current)) {
            onTextChanged(current.trimEnd() + current.takeIf(String::isNotBlank)?.let { " " }.orEmpty() + "$mention ")
        }
    }

    fun loadMentionCandidates() = suggestions.loadMentionCandidates()
    fun updateMentionSearchQuery(query: String) = suggestions.updateMentionSearchQuery(query)
    fun clearMentionSearch() = suggestions.clearMentionSearch()

    fun restoreDraft(draft: ComposeDraft) {
        if (_uiState.value.isSavingDraft || _uiState.value.isPosting) return
        if (media.waitForMediaImport()) return
        val session = _uiState.value.selectedSession ?: return
        if (draft.sessionId != session.sessionId || editStatusId != null || _uiState.value.isLoading) return
        resetSubmission()
        media.stopMedia()
        references.cancelTargetLoads()
        restoredDraftKey = draft.key
        references.restore(draft)
        _uiState.update { state -> state.withDraft(draft).copy(
            replyToId = references.activeReplyToId,
            replyToStatus = null,
            drafts = state.drafts.filterNot { it.key == draft.key },
            quoteToStatus = null,
            quoteStatusId = draft.quotedStatusId,
            quotingNative = draft.quotedStatusId != null && draft.nativeQuote,
            isLoading = true,
        ) }
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                // The attachment files now belong to the active composer; deleting the
                // saved draft must not delete them.
                withContext(NonCancellable) { preferencesStore.deleteDraft(draft.key) }
                _uiState.update { it.copy(isLoading = false, actionMessage = messageResource(R.string.compose_draft_restored)) }
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                _uiState.update { it.copy(
                    isLoading = false,
                    drafts = (it.drafts + draft).sortedByDescending(ComposeDraft::updatedAtEpochMillis),
                    actionMessage = messageResource(R.string.compose_draft_remove_from_list_failed),
                ) }
            }
        }
        references.loadReplyTarget(session)
        references.loadQuoteTarget(session)
        media.scheduleAttachments()
    }

    fun deleteDraft(draft: ComposeDraft) {
        if (_uiState.value.isSavingDraft) return
        if (media.waitForMediaImport()) return
        val session = _uiState.value.selectedSession ?: return
        if (draft.sessionId != session.sessionId) return
        viewModelScope.launch {
            preferencesStore.deleteDraft(draft.key)
            val retainedUris = _uiState.value.attachments.map(DraftAttachment::uri).toSet() +
                preferencesStore.drafts.first().flatMap(ComposeDraft::attachmentUris)
            draft.attachmentUris.filterNot(retainedUris::contains).forEach(deleteDraftFile)
            _uiState.update { state ->
                state.copy(
                    drafts = state.drafts.filterNot { it.key == draft.key },
                    actionMessage = messageResource(R.string.compose_draft_deleted),
                )
            }
        }
    }

    fun consumeActionMessage() = _uiState.update { it.copy(actionMessage = null) }

    fun switchPostingAccount(sessionId: String) {
        if (references.activeQuoteStatusId != null) {
            _uiState.update { it.copy(actionMessage = messageResource(R.string.compose_quote_account_locked)) }
            return
        }
        if (_uiState.value.isSavingDraft || editStatusId != null || _uiState.value.isImportingMedia || _uiState.value.isPosting || _uiState.value.isLoading) return
        val current = _uiState.value.selectedSession
        if (current?.sessionId == sessionId) return
        if (_uiState.value.sessions.none { it.sessionId == sessionId }) return
        suggestions.cancelMentions()
        resetSubmission()
        suggestions.cancelEmojiLoad()
        references.cancelTargetLoads()
        val replyText = _uiState.value.text.takeIf { references.activeReplyToId != null }
        if (replyText != null) clearReply()
        media.stopMedia()
        media.clearPendingShare()
        _uiState.update { it.copy(isLoading = true, isVisibilityInitialized = false, customEmojis = emptyList()) }
        viewModelScope.launch {
            retainInput()
            restoredDraftKey = null
            val selected = _uiState.value.sessions.firstOrNull { it.sessionId == sessionId } ?: return@launch
            timelineRepository.activateServerSettings(selected)
            timelineRepository.prepareServerSettings(selected)
            val preferences = preferencesStore.preferences.first()
            _uiState.update {
                ComposePostUiState(
                    sessions = it.sessions,
                    selectedSession = selected,
                    text = replyText.orEmpty(),
                    preferences = preferences,
                    visibility = preferences.forAccount(selected.sessionId).defaultVisibility,
                    drafts = preferencesStore.drafts.first().filter { draft -> draft.sessionId == selected.sessionId }
                        .sortedByDescending(ComposeDraft::updatedAtEpochMillis),
                    isLoading = true,
                ).withFreshDefaults(selected, preferences)
            }
            viewModelScope.launch { timelineRepository.syncServerSettings(selected) }
            loadAccountData(selected, restoreBuffer = replyText == null)
        }
    }

    fun dismissAltReminder() = _uiState.update { it.copy(altReminderVisible = false) }
    fun postIgnoringMissingAlt() { dismissAltReminder(); post(skipAltReminder = true) }

    fun post(skipAltReminder: Boolean = false) {
        val state = _uiState.value
        val session = state.selectedSession ?: return
        if (!state.canSubmit) return
        if (media.attachmentValidationErrors().isNotEmpty() || media.hasPendingShare) {
            media.scheduleAttachments()
            _uiState.update { it.copy(errorMessage = messageResource(R.string.compose_attachments_require_attention)) }
            return
        }
        if (state.quotingNative && (state.attachments.isNotEmpty() || state.pollOptions.isNotEmpty())) {
            _uiState.update { it.copy(errorMessage = messageResource(R.string.compose_quote_poll_or_media_conflict)) }
            return
        }
        if (editStatusId == null) {
            val limits = state.configuration.polls
            val error = when (limits.validationError(state.pollOptions, state.pollExpiresInSeconds)) {
                PollValidationError.OptionCount -> messageResource(R.string.compose_poll_validation_count, limits.maxOptions)
                PollValidationError.BlankOption -> messageResource(R.string.compose_poll_validation_blank)
                PollValidationError.OptionTooLong -> messageResource(R.string.compose_poll_validation_length, limits.maxCharactersPerOption)
                PollValidationError.Duration -> messageResource(R.string.compose_poll_validation_duration)
                null -> null
            }
            if (error != null) {
                _uiState.update { it.copy(errorMessage = error) }
                return
            }
        }
        if (!skipAltReminder && state.preferences.altTextReminder &&
            state.attachments.any { it.description.isBlank() }
        ) {
            _uiState.update { it.copy(altReminderVisible = true) }
            return
        }
        val postingSnapshot = browsing?.snapshot?.value
        _uiState.update { it.copy(isPosting = true, errorMessage = null) }
        postingJob = viewModelScope.launch {
            media.scheduleAttachments()
            media.await(state.attachments.map { it.uri })
            if (_uiState.value.selectedSession?.hasSameCredentials(session) != true ||
                authRepository.getSessions().none { it.hasSameCredentials(session) }) {
                _uiState.update { it.copy(isPosting = false) }
                return@launch
            }
            val attachments = _uiState.value.attachments
            if (media.attachmentValidationErrors().isNotEmpty()) {
                media.scheduleAttachments()
                _uiState.update { it.copy(isPosting = false) }
                return@launch
            }
            if (attachments.any { it.transferState != MediaTransferState.Ready || it.mediaId == null }) {
                _uiState.update { it.copy(isPosting = false) }
                return@launch
            }
            val mediaIds = attachments.mapNotNull { it.mediaId }
            val request = CreateStatusRequest(
                text = state.text,
                replyToId = references.activeReplyToId,
                quotedStatusId = references.activeQuoteStatusId.takeIf { state.quotingNative },
                mediaIds = mediaIds,
                spoilerText = state.spoilerText,
                sensitive = state.sensitive || state.spoilerText.isNotBlank(),
                visibility = state.visibility.apiValue,
                language = state.language,
                quotePolicy = state.quotePolicy.takeIf { state.quotePolicySupported }?.let { if (state.visibility in setOf(PostVisibility.FollowersOnly, PostVisibility.Direct)) "nobody" else it },
                pollOptions = state.pollOptions.map(String::trim).filter(String::isNotEmpty),
                pollExpiresInSeconds = state.pollExpiresInSeconds.takeIf { state.pollOptions.isNotEmpty() },
                pollMultiple = state.pollMultiple,
                pollHideTotals = state.pollHideTotals,
            )
            val result = if (editStatusId == null) {
                val previous = submittedRequest
                if (previous != null && (!previous.first.hasSameCredentials(session) || previous.second != request)) resetSubmission()
                submittedRequest = session to request
                timelineRepository.createStatus(session, request, idempotencyKey)
            } else {
                timelineRepository.updateStatus(
                    session,
                    EditableStatus(
                        id = editStatusId,
                        text = request.text,
                        spoilerText = request.spoilerText,
                        sensitive = request.sensitive,
                        language = state.language,
                    ),
                )
            }
            currentCoroutineContext().ensureActive()
            result
                .onSuccess {
                    val replyToId = request.replyToId
                    if (editStatusId == null && postingSnapshot != null && replyToId != null) {
                        postedReply = PostedReply(postingSnapshot, session, replyToId)
                    }
                    resetSubmission()
                    preferencesStore.removeComposeBuffer(draftKey(session.sessionId))
                    val completedDraftKey = restoredDraftKey
                    restoredDraftKey = null
                    // Server acceptance is final even if local cleanup fails. Navigation may
                    // clear this ViewModel, so finish the bounded local cleanup independently.
                    _uiState.update { it.copy(isPosting = false, posted = true) }
                    withContext(NonCancellable) {
                        val removed = io.github.ponpokoo.mastodonclient.core.common.runCatchingCancellable {
                            completedDraftKey?.let { preferencesStore.deleteDraft(it) }
                        }.isSuccess
                        // Keep files if a saved draft may still refer to them.
                        if (removed) state.attachments.forEach { attachment ->
                            runCatching { deleteDraftFile(attachment.uri) }
                        }
                    }
                }
                .onFailure { showPostError(it, R.string.compose_post_failed) }
        }
    }

    fun saveDraft() {
        val state = _uiState.value
        val session = state.selectedSession ?: return
        if (media.waitForMediaImport() || state.isLoading || state.isPosting || state.isSavingDraft || state.posted) return
        if (state.pendingSharedMediaCount > 0) {
            _uiState.update { it.copy(errorMessage = messageResource(R.string.compose_shared_files_before_save)) }
            return
        }
        if (state.text.isBlank() && state.spoilerText.isBlank() && state.attachments.isEmpty() &&
            state.pollOptions.none(String::isNotBlank)) return
        val bufferKey = draftKey(session.sessionId)
        val draft = state.toDraft(session.sessionId).copy(key = restoredDraftKey ?: UUID.randomUUID().toString())
        _uiState.update { it.copy(isSavingDraft = true, errorMessage = null, actionMessage = null) }
        viewModelScope.launch {
            try {
                preferencesStore.saveDraft(draft)
                val preferences = preferencesStore.preferences.first()
                currentCoroutineContext().ensureActive()
                if (authRepository.getSessions().none { it.hasSameCredentials(session) }) return@launch
                media.stopMedia()
                references.cancelTargetLoads()
                preferencesStore.removeComposeBuffer(bufferKey)
                references.reset()
                restoredDraftKey = null
                resetSubmission()
                _uiState.update { current -> ComposePostUiState(
                    sessions = current.sessions,
                    selectedSession = session,
                    preferences = preferences,
                    visibility = preferences.forAccount(session.sessionId).defaultVisibility,
                    configuration = current.configuration,
                    customEmojis = current.customEmojis,
                    isVisibilityInitialized = true,
                    drafts = (current.drafts.filterNot { it.key == draft.key } + draft)
                        .sortedByDescending(ComposeDraft::updatedAtEpochMillis),
                    isLoading = false,
                    actionMessage = messageResource(R.string.compose_draft_saved),
                ).withFreshDefaults(session, preferences) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update { it.copy(errorMessage = messageResource(R.string.compose_draft_save_failed)) }
            } finally {
                _uiState.update { it.copy(isSavingDraft = false) }
            }
        }
    }

    fun retainInputThen(onRetained: () -> Unit): Boolean {
        if (!_uiState.value.canClose) return false
        media.stopMedia()
        retainInput()
        onRetained()
        return true
    }
    fun discardDraft() {
        if (_uiState.value.isSavingDraft) return
        if (media.waitForMediaImport()) return
        media.stopMedia()
        val session = _uiState.value.selectedSession ?: return
        val attachments = _uiState.value.attachments
        val key = draftKey(session.sessionId)
        viewModelScope.launch {
            restoredDraftKey?.let { preferencesStore.deleteDraft(it) }
            preferencesStore.removeComposeBuffer(key)
            attachments.forEach { deleteDraftFile(it.uri) }
        }
    }
    fun discardDraftThen(onDiscarded: () -> Unit) {
        if (_uiState.value.isSavingDraft) return
        if (media.waitForMediaImport()) return
        media.stopMedia()
        val session = _uiState.value.selectedSession ?: return onDiscarded()
        val attachments = _uiState.value.attachments
        val key = draftKey(session.sessionId)
        viewModelScope.launch {
            restoredDraftKey?.let { preferencesStore.deleteDraft(it) }
            preferencesStore.removeComposeBuffer(key)
            attachments.forEach { deleteDraftFile(it.uri) }
            onDiscarded()
        }
    }

    private suspend fun loadAccountData(session: AccountSession, restoreBuffer: Boolean, sharedMediaUris: List<String> = emptyList()) {
        val generation = media.generation
        val draft = if (restoreBuffer) preferencesStore.getComposeBuffer(draftKey(session.sessionId)) else null
        if (draft != null) {
            references.restoreReply(draft.replyToId)
            _uiState.update { it.withDraft(draft).copy(replyToId = references.activeReplyToId) }
        } else if (references.activeReplyToId == null) {
            _uiState.update { it.copy(isVisibilityInitialized = true) }
        }
        // Restore existing input first, then copy shared files before any network waits.
        if (sharedMediaUris.isNotEmpty()) media.stageSharedMedia(sharedMediaUris)
        references.loadReplyTarget(session)
        suggestions.loadCustomEmojis(session)
        val configuration = timelineRepository.getComposerConfiguration(session).getOrDefault(ComposerConfiguration())
        currentCoroutineContext().ensureActive()
        if (generation != media.generation || _uiState.value.selectedSession?.sessionId != session.sessionId) return
        _uiState.update { current ->
            if (current.selectedSession?.sessionId != session.sessionId) current else current.copy(
                text = current.text,
                spoilerText = draft?.spoilerText ?: current.spoilerText,
                sensitive = draft?.sensitive ?: current.sensitive,
                attachments = draft.toAttachments(),
                pollOptions = draft?.pollOptions ?: current.pollOptions,
                pollExpiresInSeconds = draft?.pollExpiresInSeconds ?: current.pollExpiresInSeconds,
                pollMultiple = draft?.pollMultiple ?: current.pollMultiple,
                pollHideTotals = draft?.pollHideTotals ?: current.pollHideTotals,
                configuration = configuration,
                errorMessage = if (configuration.supportedMimeTypes == null && (current.attachments.isNotEmpty() || media.hasPendingShare))
                    messageResource(R.string.compose_required_media_configuration) else current.errorMessage,
                isLoading = false,
            )
        }
        media.scheduleAttachments()
    }

    private fun change(transform: (ComposePostUiState) -> ComposePostUiState) {
        if (_uiState.value.isSavingDraft) return
        _uiState.update { transform(it).copy(errorMessage = null) }
    }

    private fun retainInput() {
        val state = _uiState.value
        val session = state.selectedSession ?: return
        val key = draftKey(session.sessionId)
        val hasContent = state.text.isNotBlank() || state.spoilerText.isNotBlank() ||
            state.attachments.isNotEmpty() || state.pollOptions.any(String::isNotBlank)
        if (hasContent && !state.posted) {
            preferencesStore.retainComposeBuffer(state.toDraft(session.sessionId))
        } else {
            preferencesStore.removeComposeBuffer(key)
        }
    }

    private fun ComposePostUiState.toDraft(sessionId: String) = toDraft(
        sessionId = sessionId,
        activeReplyToId = references.activeReplyToId,
        editStatusId = editStatusId,
        activeQuoteStatusId = references.activeQuoteStatusId,
        activeQuoteStatusUrl = references.activeQuoteStatusUrl,
        activeNativeQuote = references.activeNativeQuote,
    )

    private fun draftKey(sessionId: String): String = draftKey(
        sessionId, references.activeReplyToId, editStatusId, references.activeQuoteStatusId, references.activeNativeQuote,
    )

    private fun ComposePostUiState.withDraft(draft: ComposeDraft) = withDraft(
        draft,
        resolvedVisibility = if (draft.isVisibilityInitialized || draft.replyToId == null) draft.visibility
            else withFreshDefaults(selectedSession, preferences).visibility,
    )

    private fun showPostError(error: Throwable, @StringRes fallback: Int) {
        val message = if (error.requiresAuthentication) {
            messageResource(R.string.authentication_required)
        } else error.messageOrResource(messageResource(fallback))
        _uiState.update { it.copy(isPosting = false, errorMessage = message) }
    }

    override fun onCleared() {
        suggestions.cancelMentions()
        suggestions.cancelEmojiLoad()
        media.stopMedia()
        media.clearPendingShare()
        references.cancelTargetLoads()
        retainInput()
    }

    class Factory(
        private val replyToId: String?,
        private val editStatusId: String?,
        private val timelineRepository: TimelineRepository,
        private val authRepository: AuthRepository,
        private val preferencesStore: UserPreferencesStore,
        private val deleteDraftFile: (String) -> Unit,
        private val draftMediaRepository: DraftMediaRepository,
        private val quoteStatusId: String? = null,
        private val quoteStatusUrl: String? = null,
        private val nativeQuote: Boolean = false,
        private val initialSharedText: String? = null,
        private val initialSharedMediaUris: List<String> = emptyList(),
        private val browsing: BrowsingSession? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ComposePostViewModel(replyToId, editStatusId, timelineRepository, authRepository, preferencesStore,
                deleteDraftFile, draftMediaRepository, quoteStatusId, quoteStatusUrl, nativeQuote,
                initialSharedText, initialSharedMediaUris, browsing = browsing) as T
    }
}
