package io.github.ponpokoo.mastodonclient.feature.compose

import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.ComposerConfiguration
import io.github.ponpokoo.mastodonclient.domain.model.DraftAttachment
import io.github.ponpokoo.mastodonclient.domain.model.DraftMediaFailure
import io.github.ponpokoo.mastodonclient.domain.model.MediaImportResult
import io.github.ponpokoo.mastodonclient.domain.model.MediaRejectionReason
import io.github.ponpokoo.mastodonclient.domain.model.MediaTransferState
import io.github.ponpokoo.mastodonclient.domain.model.MediaValidator
import io.github.ponpokoo.mastodonclient.domain.model.RejectedMedia
import io.github.ponpokoo.mastodonclient.domain.repository.DraftMediaRepository
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.feature.common.UiMessage
import io.github.ponpokoo.mastodonclient.feature.common.messageResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class ComposePostMedia(
    private val _uiState: MutableStateFlow<ComposePostUiState>,
    private val timelineRepository: TimelineRepository,
    private val draftMediaRepository: DraftMediaRepository,
    private val deleteDraftFile: (String) -> Unit,
    private val scope: CoroutineScope,
    private val change: ((ComposePostUiState) -> ComposePostUiState) -> Unit,
    logMediaFailure: (String) -> Unit,
) {
    private var pendingSharedMedia: MediaImportResult? = null
    private val mediaTransfer = ComposeMediaTransfer(timelineRepository, scope,
        selectedSession = { _uiState.value.selectedSession },
        attachment = { uri -> _uiState.value.attachments.find { it.uri == uri } },
        validationError = { uri -> attachmentValidationErrors()[uri] },
        updateAttachment = { uri, transform -> _uiState.update { state -> state.copy(
            attachments = state.attachments.map { if (it.uri == uri) transform(it) else it }) } },
        posting = _uiState.map { it.isPosting }, logMediaFailure = logMediaFailure)

    val generation: Int get() = mediaTransfer.generation
    val hasPendingShare: Boolean get() = pendingSharedMedia != null

    suspend fun await(uris: List<String>) = mediaTransfer.await(uris)

    suspend fun stageSharedMedia(uris: List<String>) {
        _uiState.update { it.copy(isImportingMedia = true) }
        try { pendingSharedMedia = stageMedia(uris) }
        finally { _uiState.update { it.copy(isImportingMedia = false) } }
    }

    fun stopMedia() = mediaTransfer.stop()

    fun scheduleAttachments() {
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

    fun attachmentValidationErrors(): Map<String, DraftMediaFailure> {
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
        scope.launch {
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

    fun consumePendingShare() {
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

    fun clearPendingShare() {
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
        scope.launch {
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

    fun waitForMediaImport(): Boolean {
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

    fun moveAttachment(uri: String, toIndex: Int) {
        val state = _uiState.value
        if (state.isSavingDraft || state.isPosting || state.isLoading || state.isImportingMedia) return
        if (toIndex !in state.attachments.indices) return
        val fromIndex = state.attachments.indexOfFirst { it.uri == uri }
        if (fromIndex < 0 || fromIndex == toIndex) return
        change { current ->
            val currentFrom = current.attachments.indexOfFirst { it.uri == uri }
            if (currentFrom < 0 || toIndex !in current.attachments.indices || currentFrom == toIndex) {
                current
            } else {
                val reordered = current.attachments.toMutableList().apply {
                    add(toIndex, removeAt(currentFrom))
                }
                current.copy(attachments = reordered)
            }
        }
    }
}
