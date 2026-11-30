package io.github.ponpokoo.mastodonclient.feature.compose

import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession

import io.github.ponpokoo.mastodonclient.domain.model.DraftMediaFailure
import io.github.ponpokoo.mastodonclient.feature.common.messageOrResource
import io.github.ponpokoo.mastodonclient.domain.model.PollValidationError
import androidx.annotation.StringRes
import io.github.ponpokoo.mastodonclient.feature.common.messageResource
import io.github.ponpokoo.mastodonclient.feature.common.UiMessage
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.requiresAuthentication
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.ponpokoo.mastodonclient.feature.emoji.EmojiPickerConnection
import io.github.ponpokoo.mastodonclient.feature.emoji.EmojiPickerDataSource
import io.github.ponpokoo.mastodonclient.feature.emoji.EmojiPickerEmojis
import io.github.ponpokoo.mastodonclient.feature.emoji.EmojiPickerState
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.ComposeDraft
import io.github.ponpokoo.mastodonclient.core.preferences.PostVisibility
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.hasSameCredentials
import io.github.ponpokoo.mastodonclient.domain.model.validationError
import io.github.ponpokoo.mastodonclient.domain.model.ComposerConfiguration
import io.github.ponpokoo.mastodonclient.domain.model.CreateStatusRequest
import io.github.ponpokoo.mastodonclient.domain.model.CustomEmoji
import io.github.ponpokoo.mastodonclient.domain.model.EditableStatus
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.repository.AuthRepository
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.domain.model.DraftAttachment
import io.github.ponpokoo.mastodonclient.domain.model.MediaImportResult
import io.github.ponpokoo.mastodonclient.domain.model.MediaValidator
import io.github.ponpokoo.mastodonclient.domain.model.MediaRejectionReason
import io.github.ponpokoo.mastodonclient.domain.model.RejectedMedia
import io.github.ponpokoo.mastodonclient.domain.repository.DraftMediaRepository
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import io.github.ponpokoo.mastodonclient.domain.model.MediaTransferState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext

data class ComposePostUiState(
    val sessions: List<AccountSession> = emptyList(),
    val selectedSession: AccountSession? = null,
    val text: String = "",
    val spoilerText: String = "",
    val visibility: PostVisibility = PostVisibility.Public,
    val isVisibilityInitialized: Boolean = false,
    val sensitive: Boolean = false,
    val language: String? = null,
    val quotePolicy: String? = null,
    val quotePolicySupported: Boolean = false,
    val attachments: List<DraftAttachment> = emptyList(),
    val pollOptions: List<String> = emptyList(),
    val pollExpiresInSeconds: Long = 86_400,
    val pollMultiple: Boolean = false,
    val pollHideTotals: Boolean = false,
    val configuration: ComposerConfiguration = ComposerConfiguration(),
    val customEmojis: List<CustomEmoji> = emptyList(),
    val drafts: List<ComposeDraft> = emptyList(),
    val replyToStatus: TimelineStatus? = null,
    val replyToId: String? = null,
    val replyTargetFailed: Boolean = false,
    val needsInitialReplyMentions: Boolean = false,
    val quoteToStatus: TimelineStatus? = null,
    val quoteStatusId: String? = null,
    val quotingNative: Boolean = false,
    val mentionCandidates: List<StatusAuthor> = emptyList(),
    val isLoadingMentions: Boolean = false,
    val mentionSearchQuery: String = "",
    val mentionSearchResults: List<StatusAuthor> = emptyList(),
    val isSearchingMentions: Boolean = false,
    val preferences: AppPreferences = AppPreferences(),
    val isLoading: Boolean = true,
    val isPosting: Boolean = false,
    val isSavingDraft: Boolean = false,
    val isImportingMedia: Boolean = false,
    val pendingSharedMediaCount: Int = 0,
    val posted: Boolean = false,
    val errorMessage: UiMessage? = null,
    val altReminderVisible: Boolean = false,
    val actionMessage: UiMessage.Resource? = null,
) {
    val canClose: Boolean get() = !isPosting && !isSavingDraft && !posted

    internal val canSubmit: Boolean get() = selectedSession != null &&
        !isLoading && !isPosting && !isSavingDraft && !isImportingMedia && !posted &&
        (replyToId == null || replyToStatus != null) &&
        text.length <= configuration.maxCharacters &&
        (text.isNotBlank() || attachments.isNotEmpty())

    internal fun acceptsTextLength(length: Int): Boolean =
        length <= configuration.maxCharacters || length <= text.length
}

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
    private var mentionJob: Job? = null
    private var mentionGeneration = 0
    private var mentionSearchJob: Job? = null
    private var mentionSearchGeneration = 0

    private fun resetSubmission() {
        idempotencyKey = UUID.randomUUID().toString()
        submittedRequest = null
    }

    private fun cancelMentions() {
        mentionGeneration++
        mentionJob?.cancel()
        mentionJob = null
        mentionSearchGeneration++
        mentionSearchJob?.cancel()
        mentionSearchJob = null
    }
    private var activeReplyToId: String? = initialReplyToId
    private enum class ReferenceKind { Reply, Quote }
    private val targetJobs = mutableMapOf<ReferenceKind, Job>()
    private val targetGenerations = mutableMapOf<ReferenceKind, Int>()
    private var activeQuoteStatusId: String? = initialQuoteStatusId
    private var activeQuoteStatusUrl: String? = initialQuoteStatusUrl
    private var activeNativeQuote: Boolean = nativeQuote
    private var initialShareApplied = false
    private var pendingSharedMedia: MediaImportResult? = null
    private val mediaTransfer = ComposeMediaTransfer(timelineRepository, viewModelScope,
        selectedSession = { _uiState.value.selectedSession },
        attachment = { uri -> _uiState.value.attachments.find { it.uri == uri } },
        validationError = { uri -> attachmentValidationErrors()[uri] },
        updateAttachment = { uri, transform -> _uiState.update { state -> state.copy(
            attachments = state.attachments.map { if (it.uri == uri) transform(it) else it }) } },
        posting = _uiState.map { it.isPosting }, logMediaFailure = logMediaFailure)
    private var restoredDraftKey: String? = null
    private var postingJob: Job? = null
    private var emojiLoadJob: Job? = null
    private var emojiLoadGeneration = 0
    private var pickerConnection: EmojiPickerConnection? = null

    private fun stopMedia() = mediaTransfer.stop()

    private fun scheduleAttachments() {
        val errors = attachmentValidationErrors()
        _uiState.value.attachments.forEach { item ->
            val error = errors[item.uri]
            if (error != null) {
                mediaTransfer.cancel(item.uri)
                _uiState.update { state -> state.copy(attachments = state.attachments.map {
                    if (it.uri == item.uri) it.copy(transferState = MediaTransferState.Failed,
                        progress = null, failure = error, errorDetail = null, validationError = true) else it
                }) }
            } else {
                if (item.validationError) _uiState.update { state -> state.copy(
                    attachments = state.attachments.map {
                        if (it.uri == item.uri) it.copy(transferState = MediaTransferState.Waiting,
                            failure = null, errorDetail = null, validationError = false) else it
                    },
                ) }
                scheduleMedia(item.uri)
            }
        }
    }

    private fun attachmentValidationErrors(): Map<String, DraftMediaFailure> {
        val state = _uiState.value
        val accepted = mutableListOf<DraftAttachment>()
        return buildMap {
            state.attachments.forEach { item ->
                val result = MediaValidator.validate(listOf(item), accepted, state.configuration)
                val error = when {
                    state.quotingNative -> DraftMediaFailure.Conflict.Quote
                    state.pollOptions.isNotEmpty() -> DraftMediaFailure.Conflict.Poll
                    else -> result.rejected.firstOrNull()?.failure()
                }
                if (error == null) accepted += result.attachments else put(item.uri, error)
            }
        }
    }

    fun retryMedia(uri: String) {
        if (_uiState.value.isSavingDraft || _uiState.value.isPosting) return
        if (_uiState.value.configuration.supportedMimeTypes == null) {
            retryMediaConfiguration()
            return
        }
        scheduleMedia(uri, retry = true)
    }

    private fun scheduleMedia(uri: String, retry: Boolean = false) = mediaTransfer.schedule(uri, retry)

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
                    quotingNative = activeQuoteStatusId != null && activeNativeQuote,
                    quoteStatusId = activeQuoteStatusId,
                ).withFreshDefaults(selected, preferences)
            }
            selected?.let { session ->
                observeAccountDisplay()
                loadAccountData(session, restoreBuffer = editStatusId == null, sharedMediaUris = initialSharedMediaUris)
                if (_uiState.value.selectedSession?.hasSameCredentials(session) != true) return@launch
                applyInitialShare()
                consumePendingShare()
                loadQuoteTarget(session)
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
        val author = state.replyToStatus?.author
        if (author != null && containsMention(state.text, author.accountName) && !containsMention(text, author.accountName)) {
            clearReply()
        }
        activeQuoteStatusUrl?.takeIf { !activeNativeQuote }?.let { url ->
            if (containsQuoteUrl(state.text, url) && !containsQuoteUrl(text, url)) clearQuote()
        }
        change { it.copy(text = text) }
    }

    private fun observeAccountDisplay() {
        viewModelScope.launch {
            authRepository.observeSessions().collect { sessions ->
                val selected = _uiState.value.selectedSession
                if (selected != null && sessions.none { it.hasSameCredentials(selected) }) {
                    postingJob?.cancel()
                    cancelMentions()
                    cancelEmojiLoad()
                    stopMedia()
                    clearPendingShare()
                    ReferenceKind.entries.forEach(::cancelTargetLoad)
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

    private fun containsMention(text: String, accountName: String): Boolean =
        Regex("(?<![\\p{L}\\p{N}_@])@${Regex.escape(accountName)}(?![\\p{L}\\p{N}_@]|\\.[\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
            .containsMatchIn(text)

    private fun containsQuoteUrl(text: String, url: String): Boolean = url.isNotBlank() &&
        Regex("(?<![A-Za-z0-9_:/?=&%+~@.-])${Regex.escape(url)}(?![A-Za-z0-9_/?#=&%+~@-]|\\.[A-Za-z0-9])")
            .containsMatchIn(text)

    fun clearReply() = clearReference(ReferenceKind.Reply)

    fun clearQuote() = clearReference(ReferenceKind.Quote)

    private fun clearReference(kind: ReferenceKind) {
        if (_uiState.value.isSavingDraft || _uiState.value.isPosting || targetId(kind) == null) return
        _uiState.value.selectedSession?.let { preferencesStore.removeComposeBuffer(draftKey(it.sessionId)) }
        cancelTargetLoad(kind)
        when (kind) {
            ReferenceKind.Reply -> {
                activeReplyToId = null
                _uiState.update { it.copy(replyToId = null, replyToStatus = null,
                    replyTargetFailed = false, needsInitialReplyMentions = false,
                    isVisibilityInitialized = it.selectedSession != null, errorMessage = null) }
            }
            ReferenceKind.Quote -> {
                activeQuoteStatusId = null
                activeQuoteStatusUrl = null
                activeNativeQuote = false
                _uiState.update { it.copy(quoteStatusId = null, quoteToStatus = null, quotingNative = false, errorMessage = null) }
            }
        }
    }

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

    fun importMedia(uris: List<String>) {
        val state = _uiState.value
        if (state.isSavingDraft || state.isImportingMedia || state.isPosting || state.isLoading || state.selectedSession == null) return
        if (uris.isEmpty()) return
        if (state.configuration.supportedMimeTypes == null) {
            _uiState.update { it.copy(errorMessage = messageResource(R.string.compose_media_configuration_unavailable)) }
            return
        }
        if (state.pollOptions.isNotEmpty() || state.quotingNative) {
            _uiState.update { it.copy(errorMessage = if (state.quotingNative)
                messageResource(R.string.compose_quote_media_conflict) else messageResource(R.string.compose_poll_media_conflict)) }
            return
        }
        val sessionId = state.selectedSession.sessionId
        val generation = mediaTransfer.generation
        _uiState.update { it.copy(isImportingMedia = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val imported = stageMedia(uris)
                if (generation != mediaTransfer.generation || _uiState.value.selectedSession?.sessionId != sessionId) {
                    imported.attachments.forEach { deleteDraftFile(it.uri) }
                    return@launch
                }
                addImportedMedia(imported)
            } finally {
                _uiState.update { it.copy(isImportingMedia = false) }
            }
        }
    }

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

    private suspend fun stageMedia(uris: List<String>): MediaImportResult {
        val session = _uiState.value.selectedSession ?: return MediaImportResult()
        val result = draftMediaRepository.importMedia(session.sessionId, uris.distinct()).getOrElse { error ->
            if (error is CancellationException) throw error
            MediaImportResult(rejected = uris.distinct().map {
                RejectedMedia("attachment", null, MediaRejectionReason.Unreadable)
            })
        }
        try { currentCoroutineContext().ensureActive() } catch (error: CancellationException) {
            result.attachments.forEach { deleteDraftFile(it.uri) }
            throw error
        }
        return result
    }

    private fun consumePendingShare() {
        val imported = pendingSharedMedia ?: return
        if (_uiState.value.configuration.supportedMimeTypes == null && imported.attachments.isNotEmpty()) {
            _uiState.update { it.copy(pendingSharedMediaCount = imported.attachments.size,
                errorMessage = messageResource(R.string.compose_shared_files_need_configuration)) }
            return
        }
        pendingSharedMedia = null
        _uiState.update { it.copy(pendingSharedMediaCount = 0) }
        addImportedMedia(imported)
    }

    private fun clearPendingShare() {
        pendingSharedMedia?.attachments?.forEach { deleteDraftFile(it.uri) }
        pendingSharedMedia = null
        _uiState.update { it.copy(pendingSharedMediaCount = 0) }
    }

    fun discardPendingSharedMedia() {
        if (_uiState.value.isSavingDraft || _uiState.value.isPosting || _uiState.value.isLoading || _uiState.value.isImportingMedia) return
        clearPendingShare()
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun retryMediaConfiguration() {
        val state = _uiState.value
        val session = state.selectedSession ?: return
        if (state.isSavingDraft || state.isPosting || state.isLoading || state.isImportingMedia) return
        val generation = mediaTransfer.generation
        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            val configuration = timelineRepository.getComposerConfiguration(session).getOrDefault(ComposerConfiguration())
            currentCoroutineContext().ensureActive()
            if (generation != mediaTransfer.generation || _uiState.value.selectedSession?.sessionId != session.sessionId) return@launch
            _uiState.update { it.copy(configuration = configuration, isLoading = false,
                errorMessage = if (configuration.supportedMimeTypes == null)
                    messageResource(R.string.compose_unknown_media_not_sent) else null) }
            consumePendingShare()
            scheduleAttachments()
        }
    }

    private fun waitForMediaImport(): Boolean {
        if (!_uiState.value.isImportingMedia) return false
        _uiState.update { it.copy(actionMessage = messageResource(R.string.compose_attachments_importing)) }
        return true
    }

    private fun addImportedMedia(imported: MediaImportResult) {
        val state = _uiState.value
        if (state.pollOptions.isNotEmpty() || state.quotingNative) {
            imported.attachments.forEach { deleteDraftFile(it.uri) }
            _uiState.update { it.copy(errorMessage = if (state.quotingNative)
                messageResource(R.string.compose_quote_media_conflict) else messageResource(R.string.compose_poll_media_conflict)) }
            return
        }
        val result = MediaValidator.validate(imported.attachments, state.attachments, state.configuration)
        val acceptedUris = result.attachments.map(DraftAttachment::uri).toSet()
        imported.attachments.filterNot { it.uri in acceptedUris }.forEach { deleteDraftFile(it.uri) }
        val rejected = imported.rejected + result.rejected
        val message = if (rejected.isEmpty()) null else UiMessage.Lines(buildList {
            add(messageResource(
                R.string.compose_media_import_count,
                imported.attachments.size + imported.rejected.size,
                result.attachments.size,
            ))
            rejected.groupBy { it.failure().displayMessage() }.forEach { (reason, items) ->
                add(messageResource(R.string.compose_media_import_rejection, items.size, reason, items.joinToString { it.fileName.take(80) }))
            }
        })
        _uiState.update { it.copy(attachments = (it.attachments + result.attachments).distinctBy(DraftAttachment::uri),
            errorMessage = message, actionMessage = if (rejected.isNotEmpty() && result.attachments.isNotEmpty()) {
                messageResource(R.string.compose_media_import_result, result.attachments.size, rejected.size)
            } else it.actionMessage) }
        scheduleAttachments()
    }

    private fun RejectedMedia.failure() = DraftMediaFailure.Rejected(reason, mimeType)

    fun removeAttachment(uri: String) {
        if (_uiState.value.isSavingDraft || _uiState.value.isPosting) return
        mediaTransfer.cancel(uri)
        deleteDraftFile(uri)
        change {
            it.copy(attachments = it.attachments.filterNot { attachment -> attachment.uri == uri })
        }
        scheduleAttachments()
    }

    fun setAttachmentDescription(uri: String, description: String) {
        if (_uiState.value.isSavingDraft || _uiState.value.isPosting) return
        change { state ->
        state.copy(attachments = state.attachments.map {
            if (it.uri == uri) it.copy(description = description.take(state.configuration.mediaDescriptionLimit)) else it
        })
        }
        val attachment = _uiState.value.attachments.find { it.uri == uri }
        if (attachment?.transferState == MediaTransferState.Ready) scheduleMedia(uri, retry = true)
    }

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

    internal fun emojiPickerConnection(): EmojiPickerConnection? {
        val account = _uiState.value.selectedSession ?: return null
        val generation = mediaTransfer.generation
        val key = "${account.sessionId}|$generation"
        fun isCurrent() = generation == mediaTransfer.generation &&
            _uiState.value.selectedSession?.hasSameCredentials(account) == true
        return pickerConnection?.takeIf { it.sessionKey == key } ?: EmojiPickerConnection(key) {
            EmojiPickerState(viewModelScope, EmojiPickerDataSource(
                customEmojis = _uiState.map { EmojiPickerEmojis(it.customEmojis) }.distinctUntilChanged(),
                loadHistory = { preferencesStore.composerEmojiHistory.first()[account.sessionId].orEmpty() },
                saveHistory = { preferencesStore.setComposerEmojiHistory(account.sessionId, it) },
                loadFavorites = { loadEmojiFavorites(account.sessionId) },
                updateFavorite = { name, favorite -> setEmojiFavorite(account.sessionId, name, favorite) },
            ), checkSession = {
                if (!isCurrent()) throw CancellationException("Posting account changed")
            }, sessionValid = _uiState.map { isCurrent() })
        }.also { pickerConnection = it }
    }

    fun recordUsedEmoji(emoji: String) {
        val sessionId = _uiState.value.selectedSession?.sessionId ?: return
        viewModelScope.launch { preferencesStore.recordComposerEmoji(sessionId, emoji) }
    }

    suspend fun loadEmojiFavorites(sessionId: String): List<String> = withEmojiFavoriteSession(sessionId) {
        preferencesStore.emojiFavorites.first()[sessionId].orEmpty()
    }

    suspend fun setEmojiFavorite(sessionId: String, emoji: String, favorite: Boolean): List<String> =
        withEmojiFavoriteSession(sessionId) { preferencesStore.setEmojiFavorite(sessionId, emoji, favorite) }

    private suspend fun <T> withEmojiFavoriteSession(sessionId: String, action: suspend () -> T): T {
        val generation = mediaTransfer.generation
        fun checkSession() {
            if (_uiState.value.selectedSession?.sessionId != sessionId || generation != mediaTransfer.generation)
                throw CancellationException("Account changed")
        }
        currentCoroutineContext().ensureActive()
        checkSession()
        val result = action()
        currentCoroutineContext().ensureActive()
        checkSession()
        return result
    }
    fun insertMention(account: StatusAuthor) {
        val mention = "@${account.accountName}"
        val current = _uiState.value.text
        if (!Regex("(^|\\s)${Regex.escape(mention)}(?=\\s|$)").containsMatchIn(current)) {
            onTextChanged(current.trimEnd() + current.takeIf(String::isNotBlank)?.let { " " }.orEmpty() + "$mention ")
        }
    }

    fun loadMentionCandidates() {
        val current = _uiState.value.selectedSession ?: return
        if (_uiState.value.isLoadingMentions || _uiState.value.mentionCandidates.isNotEmpty()) return
        _uiState.update { it.copy(isLoadingMentions = true) }
        val generation = mentionGeneration
        mentionJob = viewModelScope.launch {
            val result = timelineRepository.getAccountList(current, current.accountId, followers = false)
            currentCoroutineContext().ensureActive()
            if (generation != mentionGeneration || _uiState.value.selectedSession?.hasSameCredentials(current) != true) return@launch
            result.fold(
                onSuccess = { accounts -> _uiState.update { it.copy(mentionCandidates = accounts, isLoadingMentions = false) } },
                onFailure = { error -> _uiState.update { it.copy(isLoadingMentions = false, errorMessage = error.messageOrResource(messageResource(R.string.compose_mention_load_failed))) } },
            )
        }
    }

    fun updateMentionSearchQuery(query: String) {
        val current = _uiState.value.selectedSession ?: return
        mentionSearchGeneration++
        mentionSearchJob?.cancel()
        mentionSearchJob = null
        val trimmed = query.trim().removePrefix("@")
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(mentionSearchQuery = query, mentionSearchResults = emptyList(), isSearchingMentions = false) }
            return
        }
        _uiState.update { it.copy(mentionSearchQuery = query, isSearchingMentions = true) }
        val generation = mentionSearchGeneration
        mentionSearchJob = viewModelScope.launch {
            delay(250)
            val result = timelineRepository.searchAccounts(current, trimmed, limit = 20, following = false)
            currentCoroutineContext().ensureActive()
            if (generation != mentionSearchGeneration || _uiState.value.selectedSession?.hasSameCredentials(current) != true) return@launch
            result.fold(
                onSuccess = { accounts -> _uiState.update { it.copy(mentionSearchResults = accounts, isSearchingMentions = false) } },
                onFailure = { _uiState.update { it.copy(isSearchingMentions = false) } },
            )
        }
    }

    fun clearMentionSearch() {
        mentionSearchGeneration++
        mentionSearchJob?.cancel()
        mentionSearchJob = null
        _uiState.update { it.copy(mentionSearchQuery = "", mentionSearchResults = emptyList(), isSearchingMentions = false) }
    }

    fun restoreDraft(draft: ComposeDraft) {
        if (_uiState.value.isSavingDraft || _uiState.value.isPosting) return
        if (waitForMediaImport()) return
        val session = _uiState.value.selectedSession ?: return
        if (draft.sessionId != session.sessionId || editStatusId != null || _uiState.value.isLoading) return
        resetSubmission()
        stopMedia()
        ReferenceKind.entries.forEach(::cancelTargetLoad)
        restoredDraftKey = draft.key
        activeReplyToId = draft.replyToId
        activeQuoteStatusId = draft.quotedStatusId
        activeQuoteStatusUrl = draft.quotedStatusUrl
        activeNativeQuote = draft.nativeQuote
        _uiState.update { state -> state.withDraft(draft).copy(
            replyToId = activeReplyToId,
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
        loadReplyTarget(session)
        loadQuoteTarget(session)
        scheduleAttachments()
    }

    fun deleteDraft(draft: ComposeDraft) {
        if (_uiState.value.isSavingDraft) return
        if (waitForMediaImport()) return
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
        if (activeQuoteStatusId != null) {
            _uiState.update { it.copy(actionMessage = messageResource(R.string.compose_quote_account_locked)) }
            return
        }
        if (_uiState.value.isSavingDraft || editStatusId != null || _uiState.value.isImportingMedia || _uiState.value.isPosting || _uiState.value.isLoading) return
        val current = _uiState.value.selectedSession
        if (current?.sessionId == sessionId) return
        if (_uiState.value.sessions.none { it.sessionId == sessionId }) return
        cancelMentions()
        resetSubmission()
        cancelEmojiLoad()
        ReferenceKind.entries.forEach(::cancelTargetLoad)
        val replyText = _uiState.value.text.takeIf { activeReplyToId != null }
        if (replyText != null) clearReply()
        stopMedia()
        clearPendingShare()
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
        if (attachmentValidationErrors().isNotEmpty() || pendingSharedMedia != null) {
            scheduleAttachments()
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
            scheduleAttachments()
            mediaTransfer.await(state.attachments.map { it.uri })
            if (_uiState.value.selectedSession?.hasSameCredentials(session) != true ||
                authRepository.getSessions().none { it.hasSameCredentials(session) }) {
                _uiState.update { it.copy(isPosting = false) }
                return@launch
            }
            val attachments = _uiState.value.attachments
            if (attachmentValidationErrors().isNotEmpty()) {
                scheduleAttachments()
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
                replyToId = activeReplyToId,
                quotedStatusId = activeQuoteStatusId.takeIf { state.quotingNative },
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
        if (waitForMediaImport() || state.isLoading || state.isPosting || state.isSavingDraft || state.posted) return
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
                stopMedia()
                ReferenceKind.entries.forEach(::cancelTargetLoad)
                preferencesStore.removeComposeBuffer(bufferKey)
                activeReplyToId = null
                activeQuoteStatusId = null
                activeQuoteStatusUrl = null
                activeNativeQuote = false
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
        stopMedia()
        retainInput()
        onRetained()
        return true
    }
    fun discardDraft() {
        if (_uiState.value.isSavingDraft) return
        if (waitForMediaImport()) return
        stopMedia()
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
        if (waitForMediaImport()) return
        stopMedia()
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
        val generation = mediaTransfer.generation
        val draft = if (restoreBuffer) preferencesStore.getComposeBuffer(draftKey(session.sessionId)) else null
        if (draft != null) {
            activeReplyToId = draft.replyToId
            _uiState.update { it.withDraft(draft).copy(replyToId = activeReplyToId) }
        } else if (activeReplyToId == null) {
            _uiState.update { it.copy(isVisibilityInitialized = true) }
        }
        // Restore existing input first, then copy shared files before any network waits.
        if (sharedMediaUris.isNotEmpty()) {
            _uiState.update { it.copy(isImportingMedia = true) }
            try { pendingSharedMedia = stageMedia(sharedMediaUris) }
            finally { _uiState.update { it.copy(isImportingMedia = false) } }
        }
        loadReplyTarget(session)
        loadCustomEmojis(session)
        val configuration = timelineRepository.getComposerConfiguration(session).getOrDefault(ComposerConfiguration())
        currentCoroutineContext().ensureActive()
        if (generation != mediaTransfer.generation || _uiState.value.selectedSession?.sessionId != session.sessionId) return
        _uiState.update { current ->
            if (current.selectedSession?.sessionId != session.sessionId) current else current.copy(
                text = current.text,
                spoilerText = draft?.spoilerText ?: current.spoilerText,
                sensitive = draft?.sensitive ?: current.sensitive,
                attachments = draft?.attachmentUris.orEmpty().map { uri ->
                    DraftAttachment(
                        uri = uri,
                        fileName = draft?.attachmentFileNames?.get(uri)
                            ?: uri.substringAfterLast('/').ifBlank { "attachment" },
                        mimeType = draft?.attachmentMimeTypes?.get(uri) ?: "application/octet-stream",
                        description = draft?.attachmentDescriptions?.get(uri).orEmpty(),
                        mediaId = draft?.attachmentMediaIds?.get(uri),
                    )
                },
                pollOptions = draft?.pollOptions ?: current.pollOptions,
                pollExpiresInSeconds = draft?.pollExpiresInSeconds ?: current.pollExpiresInSeconds,
                pollMultiple = draft?.pollMultiple ?: current.pollMultiple,
                pollHideTotals = draft?.pollHideTotals ?: current.pollHideTotals,
                configuration = configuration,
                errorMessage = if (configuration.supportedMimeTypes == null && (current.attachments.isNotEmpty() || pendingSharedMedia != null))
                    messageResource(R.string.compose_required_media_configuration) else current.errorMessage,
                isLoading = false,
            )
        }
        scheduleAttachments()
    }

    private fun cancelEmojiLoad(): Int {
        emojiLoadGeneration++
        emojiLoadJob?.cancel()
        emojiLoadJob = null
        return emojiLoadGeneration
    }

    private fun loadCustomEmojis(session: AccountSession) {
        val generation = cancelEmojiLoad()
        emojiLoadJob = viewModelScope.launch {
            val result = timelineRepository.getCustomEmojis(session)
            currentCoroutineContext().ensureActive()
            if (generation != emojiLoadGeneration || _uiState.value.selectedSession?.hasSameCredentials(session) != true) return@launch
            result.onSuccess { emojis -> _uiState.update { it.copy(customEmojis = emojis) } }
        }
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

    private fun ComposePostUiState.toDraft(sessionId: String) = ComposeDraft(
        key = draftKey(sessionId),
        sessionId = sessionId,
        replyToId = activeReplyToId,
        quotedStatusId = activeQuoteStatusId,
        quotedStatusUrl = activeQuoteStatusUrl,
        nativeQuote = activeNativeQuote,
        text = text,
        spoilerText = spoilerText,
        visibility = visibility,
        sensitive = sensitive,
        language = language,
        quotePolicy = quotePolicy,
        attachmentUris = attachments.map(DraftAttachment::uri),
        attachmentFileNames = attachments.associate { it.uri to it.fileName },
        attachmentMimeTypes = attachments.associate { it.uri to it.mimeType },
        attachmentDescriptions = attachments.associate { it.uri to it.description },
        attachmentMediaIds = attachments.mapNotNull { item -> item.mediaId?.let { item.uri to it } }.toMap(),
        pollOptions = pollOptions,
        pollExpiresInSeconds = pollExpiresInSeconds,
        pollMultiple = pollMultiple,
        pollHideTotals = pollHideTotals,
        updatedAtEpochMillis = System.currentTimeMillis(),
        isVisibilityInitialized = isVisibilityInitialized,
        needsInitialReplyMentions = needsInitialReplyMentions,
    )

    private fun draftKey(sessionId: String): String {
        val base = "$sessionId:${activeReplyToId ?: "new"}:${editStatusId.orEmpty()}"
        return activeQuoteStatusId?.let {
            "$base:quote-$it:${if (activeNativeQuote) "native" else "link"}"
        } ?: base
    }

    private fun loadQuoteTarget(session: AccountSession) {
        if (activeQuoteStatusId == null) return
        if (!activeNativeQuote && _uiState.value.text.isBlank()) {
            _uiState.update { it.copy(text = activeQuoteStatusUrl.orEmpty()) }
        }
        loadTarget(session, ReferenceKind.Quote) { status ->
            _uiState.update { it.copy(quoteToStatus = status) }
        }
    }

    private fun loadReplyTarget(session: AccountSession) {
        val originalText = _uiState.value.text
        loadTarget(session, ReferenceKind.Reply) { status ->
            val author = status.author.accountName
            if (containsMention(originalText, author) && !containsMention(_uiState.value.text, author)) {
                clearReply()
            } else {
                _uiState.update { state -> state.copy(
                    replyToId = activeReplyToId,
                    replyToStatus = status,
                    replyTargetFailed = false,
                    text = if (state.needsInitialReplyMentions)
                        missingReplyMentions(status, session.accountId, state.text) + state.text else state.text,
                    needsInitialReplyMentions = false,
                    visibility = if (!state.isVisibilityInitialized && status.visibility == "direct")
                        PostVisibility.Direct else state.visibility,
                    isVisibilityInitialized = true,
                ) }
            }
        }
    }

    private fun missingReplyMentions(status: TimelineStatus, ownAccountId: String, text: String): String =
        (listOf(status.author.id to status.author.accountName) + status.mentions.map { it.accountId to it.accountName })
            .asSequence()
            .filter { (id, name) -> id != ownAccountId && name.isNotBlank() }
            .distinctBy { it.first }
            .distinctBy { it.second.lowercase() }
            .filterNot { (_, name) -> containsMention(text, name) }
            .joinToString("") { (_, name) -> "@$name " }

    private fun cancelTargetLoad(kind: ReferenceKind): Int {
        val generation = (targetGenerations[kind] ?: 0) + 1
        targetGenerations[kind] = generation
        targetJobs.remove(kind)?.cancel()
        return generation
    }

    private fun targetId(kind: ReferenceKind): String? = when (kind) {
        ReferenceKind.Reply -> activeReplyToId
        ReferenceKind.Quote -> activeQuoteStatusId
    }

    private fun loadTarget(session: AccountSession, kind: ReferenceKind, apply: (TimelineStatus) -> Unit) {
        val generation = cancelTargetLoad(kind)
        val statusId = targetId(kind) ?: return
        fun isCurrent() = generation == targetGenerations[kind] && targetId(kind) == statusId &&
            _uiState.value.selectedSession?.hasSameCredentials(session) == true
        timelineRepository.getCachedStatus(session, statusId)?.let {
            if (isCurrent()) apply(it)
            return
        }
        targetJobs[kind] = viewModelScope.launch {
            // Both previews need only the target post, not its conversation.
            val result = timelineRepository.getTimelineStatus(session, statusId)
            currentCoroutineContext().ensureActive()
            if (!isCurrent()) return@launch
            result.onSuccess(apply).onFailure { error ->
                if (error is CancellationException) throw error
                _uiState.update {
                    when (kind) {
                        ReferenceKind.Reply -> it.copy(replyTargetFailed = true)
                        ReferenceKind.Quote -> it.copy(errorMessage = error.messageOrResource(messageResource(R.string.compose_quote_load_failed)))
                    }
                }
            }
        }
    }

    private fun ComposePostUiState.withDraft(draft: ComposeDraft) = copy(
        text = draft.text,
        spoilerText = draft.spoilerText,
        visibility = if (draft.isVisibilityInitialized || draft.replyToId == null) draft.visibility
            else withFreshDefaults(selectedSession, preferences).visibility,
        isVisibilityInitialized = draft.isVisibilityInitialized || draft.replyToId == null,
        replyTargetFailed = false,
        needsInitialReplyMentions = draft.replyToId != null && draft.needsInitialReplyMentions,
        sensitive = draft.sensitive,
        language = draft.language,
        quotePolicy = draft.quotePolicy,
        attachments = draft.attachmentUris.map { uri ->
            DraftAttachment(
                uri = uri,
                fileName = draft.attachmentFileNames[uri] ?: uri.substringAfterLast('/').ifBlank { "attachment" },
                mimeType = draft.attachmentMimeTypes[uri] ?: "application/octet-stream",
                description = draft.attachmentDescriptions[uri].orEmpty(),
                mediaId = draft.attachmentMediaIds[uri],
            )
        },
        pollOptions = draft.pollOptions,
        pollExpiresInSeconds = draft.pollExpiresInSeconds,
        pollMultiple = draft.pollMultiple,
        pollHideTotals = draft.pollHideTotals,
    )

    private fun showPostError(error: Throwable, @StringRes fallback: Int) {
        val message = if (error.requiresAuthentication) {
            messageResource(R.string.authentication_required)
        } else error.messageOrResource(messageResource(fallback))
        _uiState.update { it.copy(isPosting = false, errorMessage = message) }
    }

    override fun onCleared() {
        cancelMentions()
        cancelEmojiLoad()
        stopMedia()
        clearPendingShare()
        ReferenceKind.entries.forEach(::cancelTargetLoad)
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
