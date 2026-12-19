package io.github.ponpokoo.mastodonclient.feature.compose

import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.hasSameCredentials
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.feature.common.messageOrResource
import io.github.ponpokoo.mastodonclient.feature.common.messageResource
import io.github.ponpokoo.mastodonclient.feature.emoji.EmojiPickerConnection
import io.github.ponpokoo.mastodonclient.feature.emoji.EmojiPickerDataSource
import io.github.ponpokoo.mastodonclient.feature.emoji.EmojiPickerEmojis
import io.github.ponpokoo.mastodonclient.feature.emoji.EmojiPickerState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class ComposePostSuggestions(
    private val _uiState: MutableStateFlow<ComposePostUiState>,
    private val timelineRepository: TimelineRepository,
    private val preferencesStore: UserPreferencesStore,
    private val scope: CoroutineScope,
    private val mediaGeneration: () -> Int,
) {
    private var mentionJob: Job? = null
    private var mentionGeneration = 0
    private var mentionSearchJob: Job? = null
    private var mentionSearchGeneration = 0
    private var emojiLoadJob: Job? = null
    private var emojiLoadGeneration = 0
    private var pickerConnection: EmojiPickerConnection? = null

    fun cancelMentions() {
        mentionGeneration++
        mentionJob?.cancel()
        mentionJob = null
        mentionSearchGeneration++
        mentionSearchJob?.cancel()
        mentionSearchJob = null
    }

    internal fun emojiPickerConnection(): EmojiPickerConnection? {
        val account = _uiState.value.selectedSession ?: return null
        val generation = mediaGeneration()
        val key = "${account.sessionId}|$generation"
        fun isCurrent() = generation == mediaGeneration() &&
            _uiState.value.selectedSession?.hasSameCredentials(account) == true
        return pickerConnection?.takeIf { it.sessionKey == key } ?: EmojiPickerConnection(key) {
            EmojiPickerState(scope, EmojiPickerDataSource(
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
        scope.launch { preferencesStore.recordComposerEmoji(sessionId, emoji) }
    }

    suspend fun loadEmojiFavorites(sessionId: String): List<String> = withEmojiFavoriteSession(sessionId) {
        preferencesStore.emojiFavorites.first()[sessionId].orEmpty()
    }

    suspend fun setEmojiFavorite(sessionId: String, emoji: String, favorite: Boolean): List<String> =
        withEmojiFavoriteSession(sessionId) { preferencesStore.setEmojiFavorite(sessionId, emoji, favorite) }

    private suspend fun <T> withEmojiFavoriteSession(sessionId: String, action: suspend () -> T): T {
        val generation = mediaGeneration()
        fun checkSession() {
            if (_uiState.value.selectedSession?.sessionId != sessionId || generation != mediaGeneration())
                throw CancellationException("Account changed")
        }
        currentCoroutineContext().ensureActive()
        checkSession()
        val result = action()
        currentCoroutineContext().ensureActive()
        checkSession()
        return result
    }

    fun loadMentionCandidates() {
        val current = _uiState.value.selectedSession ?: return
        if (_uiState.value.isLoadingMentions || _uiState.value.mentionCandidates.isNotEmpty()) return
        _uiState.update { it.copy(isLoadingMentions = true) }
        val generation = mentionGeneration
        mentionJob = scope.launch {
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
        mentionSearchJob = scope.launch {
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

    fun cancelEmojiLoad(): Int {
        emojiLoadGeneration++
        emojiLoadJob?.cancel()
        emojiLoadJob = null
        return emojiLoadGeneration
    }

    fun loadCustomEmojis(session: AccountSession) {
        val generation = cancelEmojiLoad()
        emojiLoadJob = scope.launch {
            val result = timelineRepository.getCustomEmojis(session)
            currentCoroutineContext().ensureActive()
            if (generation != emojiLoadGeneration || _uiState.value.selectedSession?.hasSameCredentials(session) != true) return@launch
            result.onSuccess { emojis -> _uiState.update { it.copy(customEmojis = emojis) } }
        }
    }
}
