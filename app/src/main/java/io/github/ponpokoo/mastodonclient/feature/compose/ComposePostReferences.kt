package io.github.ponpokoo.mastodonclient.feature.compose

import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.ComposeDraft
import io.github.ponpokoo.mastodonclient.core.preferences.PostVisibility
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.model.hasSameCredentials
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.feature.common.messageOrResource
import io.github.ponpokoo.mastodonclient.feature.common.messageResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class ComposePostReferences(
    private val _uiState: MutableStateFlow<ComposePostUiState>,
    private val timelineRepository: TimelineRepository,
    private val scope: CoroutineScope,
    initialReplyToId: String?,
    initialQuoteStatusId: String?,
    initialQuoteStatusUrl: String?,
    nativeQuote: Boolean,
    private val removeComposeBuffer: (AccountSession) -> Unit,
) {
    var activeReplyToId: String? = initialReplyToId
        private set
    private enum class ReferenceKind { Reply, Quote }
    private val targetJobs = mutableMapOf<ReferenceKind, Job>()
    private val targetGenerations = mutableMapOf<ReferenceKind, Int>()
    var activeQuoteStatusId: String? = initialQuoteStatusId
        private set
    var activeQuoteStatusUrl: String? = initialQuoteStatusUrl
        private set
    var activeNativeQuote: Boolean = nativeQuote
        private set

    fun restoreReply(replyToId: String?) {
        activeReplyToId = replyToId
    }

    fun restore(draft: ComposeDraft) {
        activeReplyToId = draft.replyToId
        activeQuoteStatusId = draft.quotedStatusId
        activeQuoteStatusUrl = draft.quotedStatusUrl
        activeNativeQuote = draft.nativeQuote
    }

    fun reset() {
        activeReplyToId = null
        activeQuoteStatusId = null
        activeQuoteStatusUrl = null
        activeNativeQuote = false
    }

    fun cancelTargetLoads() = ReferenceKind.entries.forEach(::cancelTargetLoad)

    fun onTextChanged(state: ComposePostUiState, text: String) {
        val author = state.replyToStatus?.author
        if (author != null && containsMention(state.text, author.accountName) && !containsMention(text, author.accountName)) {
            clearReply()
        }
        activeQuoteStatusUrl?.takeIf { !activeNativeQuote }?.let { url ->
            if (containsQuoteUrl(state.text, url) && !containsQuoteUrl(text, url)) clearQuote()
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
        _uiState.value.selectedSession?.let { removeComposeBuffer(it) }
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

    fun loadQuoteTarget(session: AccountSession) {
        if (activeQuoteStatusId == null) return
        if (!activeNativeQuote && _uiState.value.text.isBlank()) {
            _uiState.update { it.copy(text = activeQuoteStatusUrl.orEmpty()) }
        }
        loadTarget(session, ReferenceKind.Quote) { status ->
            _uiState.update { it.copy(quoteToStatus = status) }
        }
    }

    fun loadReplyTarget(session: AccountSession) {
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
        targetJobs[kind] = scope.launch {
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
}
