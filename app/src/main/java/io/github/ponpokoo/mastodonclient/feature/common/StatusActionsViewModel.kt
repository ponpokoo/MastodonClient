package io.github.ponpokoo.mastodonclient.feature.common

import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.requiresAuthentication
import io.github.ponpokoo.mastodonclient.domain.model.hasSameCredentials
import kotlinx.coroutines.CoroutineScope
import androidx.lifecycle.viewModelScope
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.MastodonList
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession
import io.github.ponpokoo.mastodonclient.domain.session.StatusActionField
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StatusActionsUiState(
    val lists: List<MastodonList> = emptyList(),
    val isLoadingLists: Boolean = false,
    val actionMessage: UiMessage? = null,
    val votingPollIds: Set<String> = emptySet(),
)

/** Common actions for all main tabs; results are broadcast to each tab's own state. */
class StatusActionsViewModel(
    private val timelineRepository: TimelineRepository,
    browsing: BrowsingSession,
    private val statusActionManager: StatusActionManager = StatusActionManager(timelineRepository),
) : SessionScopedViewModel(browsing) {
    private val _uiState = MutableStateFlow(StatusActionsUiState())
    val uiState = _uiState.asStateFlow()
    private val moderationMenu = AccountModerationMenu(timelineRepository, requestScope,
        session = { currentSnapshot()?.account }, context = { currentSnapshot() },
        message = { message -> _uiState.update { it.copy(actionMessage = message) } })
    val moderationMenuState = moderationMenu.state
    fun loadModerationMenu(accountId: String?) = moderationMenu.load(accountId)
    init {
        observeSession()
        viewModelScope.launch {
            statusActionManager.updates.collect { update ->
                val snapshot = currentSnapshot() ?: return@collect
                val account = snapshot.account ?: return@collect
                if (update.session.hasSameCredentials(account)) {
                    browsing.publish(snapshot, update.change)
                }
            }
        }
    }
    override fun onSessionChanged(snapshot: BrowsingSession.Snapshot) { moderationMenu.reset(); _uiState.value = StatusActionsUiState() }

    internal fun launchStatusAction(snapshot: BrowsingSession.Snapshot, block: suspend CoroutineScope.() -> Unit) {
        if (snapshot == currentSnapshot()) requestScope.launch(block = block)
    }

    fun toggleFavourite(status: TimelineStatus) =
        runOptimisticAction(status, statusActionManager::beginFavourite)

    fun toggleReblog(status: TimelineStatus) =
        runOptimisticAction(status, statusActionManager::beginReblog)

    fun toggleBookmark(status: TimelineStatus) = mutateStatus(StatusActionField.Bookmark) {
        timelineRepository.setBookmarked(it, status.statusId, !status.bookmarked)
    }

    fun setReaction(status: TimelineStatus, emoji: String?) = runOptimisticAction(status) { session, target ->
        statusActionManager.beginReaction(session, target, emoji)
    }

    fun votePoll(status: TimelineStatus, choices: Set<Int>) {
        val poll = status.poll ?: return
        val snapshot = currentSnapshot() ?: return
        if (poll.id in _uiState.value.votingPollIds || choices.isEmpty() || poll.expired || poll.voted == true) return
        _uiState.update { it.copy(votingPollIds = it.votingPollIds + poll.id) }
        requestScope.launch {
            try {
                timelineRepository.votePoll(snapshot.account!!, status.statusId, poll.id, choices)
                    .forSession(snapshot).fold(
                        onSuccess = { updated ->
                            browsing.publish(snapshot, BrowsingSession.Change.StatusUpdated(updated, StatusActionField.Poll))
                            _uiState.update { it.copy(actionMessage = messageResource(R.string.poll_vote_recorded)) }
                        },
                        onFailure = { error ->
                            if (error.requiresAuthentication) _uiState.update {
                                it.copy(actionMessage = messageResource(R.string.authentication_required))
                            } else showActionError(error, messageResource(R.string.poll_vote_failed))
                        },
                    )
            } finally {
                if (snapshot == currentSnapshot()) _uiState.update { it.copy(votingPollIds = it.votingPollIds - poll.id) }
            }
        }
    }

    fun setPinned(status: TimelineStatus) = mutateStatus(
        field = StatusActionField.Pin,
        successMessage = if (status.pinned) messageResource(R.string.post_unpinned_profile) else messageResource(R.string.post_pinned_profile),
    ) { timelineRepository.setPinned(it, status.statusId, !status.pinned) }

    fun deleteStatus(status: TimelineStatus) {
        val snapshot = currentSnapshot() ?: return
        val session = snapshot.account!!
        requestScope.launch {
            timelineRepository.deleteStatus(session, status.statusId).forSession(snapshot).fold(
                onSuccess = {
                    browsing.publish(snapshot, BrowsingSession.Change.StatusDeleted(status.statusId))
                    _uiState.update { it.copy(actionMessage = messageResource(R.string.post_deleted)) }
                },
                onFailure = { showActionError(it, messageResource(R.string.post_delete_failed)) },
            )
        }
    }

    fun follow(status: TimelineStatus) = moderationMenu.setFollowing(status.author.id, true)
    fun unfollow(status: TimelineStatus) = moderationMenu.setFollowing(status.author.id, false)

    fun mute(status: TimelineStatus, enabled: Boolean = true) = moderationMenu.mute(status.author.id, enabled)
    fun block(status: TimelineStatus, enabled: Boolean = true) = moderationMenu.block(status.author.id, enabled)

    fun report(status: TimelineStatus, comment: String) {
        val snapshot = currentSnapshot() ?: return
        val session = snapshot.account!!
        requestScope.launch {
            timelineRepository.reportStatus(session, status.author.id, status.statusId, comment).forSession(snapshot).fold(
                onSuccess = { _uiState.update { it.copy(actionMessage = messageResource(R.string.report_sent)) } },
                onFailure = { showActionError(it, messageResource(R.string.report_send_failed)) },
            )
        }
    }

    fun loadLists() {
        val snapshot = currentSnapshot() ?: return
        val session = snapshot.account!!
        if (_uiState.value.isLoadingLists) return
        _uiState.update { it.copy(isLoadingLists = true) }
        requestScope.launch {
            timelineRepository.getLists(session).forSession(snapshot).fold(
                onSuccess = { lists -> _uiState.update { it.copy(lists = lists, isLoadingLists = false) } },
                onFailure = { _uiState.update { it.copy(isLoadingLists = false) }; showActionError(it, messageResource(R.string.lists_load_failed)) },
            )
        }
    }

    fun addToList(status: TimelineStatus, listId: String) {
        val snapshot = currentSnapshot() ?: return
        val session = snapshot.account!!
        requestScope.launch {
            timelineRepository.addAccountToList(session, listId, status.author.id).forSession(snapshot).fold(
                onSuccess = { _uiState.update { it.copy(actionMessage = messageResource(R.string.list_added)) } },
                onFailure = { showActionError(it, messageResource(R.string.list_add_failed)) },
            )
        }
    }

    fun consumeActionMessage() = _uiState.update { it.copy(actionMessage = null) }

    private fun runOptimisticAction(
        status: TimelineStatus,
        begin: (AccountSession, TimelineStatus) -> PendingStatusAction?,
    ) {
        val snapshot = currentSnapshot() ?: return
        requestScope.launch {
            if (snapshot != currentSnapshot()) return@launch
            val pending = begin(snapshot.account!!, status) ?: return@launch
            statusActionManager.complete(pending) { snapshot == currentSnapshot() }.forSession(snapshot).onFailure { error ->
                val message = if (error.requiresAuthentication) {
                    messageResource(R.string.authentication_required)
                } else error.messageOrResource(messageResource(R.string.post_update_failed))
                _uiState.update { it.copy(actionMessage = message) }
            }
        }
    }

    private fun mutateStatus(
        field: StatusActionField,
        successMessage: UiMessage.Resource? = null,
        request: suspend (AccountSession) -> Result<TimelineStatus>,
    ) {
        val snapshot = currentSnapshot() ?: return
        val session = snapshot.account!!
        requestScope.launch {
            request(session)
                .forSession(snapshot).onSuccess { updated ->
                    browsing.publish(snapshot, BrowsingSession.Change.StatusUpdated(updated, field))
                    _uiState.update { it.copy(actionMessage = successMessage) }
                }
                .onFailure { error ->
                    val message = if (error.requiresAuthentication) {
                        messageResource(R.string.authentication_required)
                    } else error.messageOrResource(messageResource(R.string.post_update_failed))
                    _uiState.update { it.copy(actionMessage = message) }
                }
        }
    }

    private fun showActionError(error: Throwable, fallback: UiMessage.Resource) {
        _uiState.update { it.copy(actionMessage = error.messageOrResource(fallback)) }
    }

}
