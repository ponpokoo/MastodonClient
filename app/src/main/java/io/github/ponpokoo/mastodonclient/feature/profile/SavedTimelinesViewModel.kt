package io.github.ponpokoo.mastodonclient.feature.profile

import io.github.ponpokoo.mastodonclient.feature.common.messageResource
import io.github.ponpokoo.mastodonclient.feature.common.messageOrResource
import io.github.ponpokoo.mastodonclient.feature.common.UiMessage
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.feature.common.ModerationTextCache
import androidx.lifecycle.viewModelScope
import io.github.ponpokoo.mastodonclient.domain.model.*
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession
import io.github.ponpokoo.mastodonclient.feature.common.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ListAccountsUiState(
    val open: Boolean = false,
    val accounts: List<StatusAuthor> = emptyList(),
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val nextMaxId: String? = null,
    val error: UiMessage? = null,
    val removingId: String? = null,
    val actionError: UiMessage? = null,
    val message: UiMessage? = null,
)

data class SavedTimelinesUiState(
    val lists: List<MastodonList> = emptyList(),
    val statuses: List<TimelineStatus> = emptyList(),
    val loading: Boolean = true,
    val loaded: Boolean = false,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val nextMaxId: String? = null,
    val endReached: Boolean = false,
    val error: UiMessage? = null,
    val appendFailed: Boolean = false,
    val sessionKey: String? = null,
    val listAccounts: ListAccountsUiState = ListAccountsUiState(),
)

class SavedTimelinesViewModel(
    private val kind: SavedTimelineKind?,
    private val listId: String?,
    private val repository: TimelineRepository,
    browsing: BrowsingSession,
) : SessionScopedViewModel(browsing) {
    private val moderationTextCache = ModerationTextCache()
    private val mutableState = MutableStateFlow(SavedTimelinesUiState())
    val state = mutableState.moderated(viewModelScope, repository, { currentSnapshot()?.account }) { state, moderation, account ->
        state.withModeration(moderation, account, moderationTextCache, if (kind == SavedTimelineKind.List) "home" else null)
    }
    private var pageJob: Job? = null
    private var generation = 0L
    private var accountsJob: Job? = null
    private var accountsGeneration = 0L
    val canManageAccounts: Boolean get() = kind == SavedTimelineKind.List && listId != null
    private val updatesDuringRequest = mutableMapOf<String, MutableList<BrowsingSession.Change.StatusUpdated>>()
    private val deletedDuringRequest = mutableSetOf<String>()

    init {
        observeSession()
    }

    override fun onSessionChanged(snapshot: BrowsingSession.Snapshot) {
        generation++
        accountsGeneration++
        accountsJob = null
        pageJob = null
        updatesDuringRequest.clear()
        deletedDuringRequest.clear()
        mutableState.value = SavedTimelinesUiState(
            loading = snapshot.account != null,
            sessionKey = snapshot.account?.let { "${it.sessionId}:${snapshot.generation}" },
            error = if (snapshot.account == null) messageResource(R.string.auth_login_required) else null,
        )
        if (snapshot.account != null) {
            requestPage(append = false, pull = false)
            if (kind == SavedTimelineKind.List) observeServerFilterChanges(requestScope, repository,
                { currentSnapshot()?.account }, "list:$listId") {
                requestPage(append = false, pull = false)?.join()
                Result.success(Unit).forSession(snapshot)
                !mutableState.value.loading && mutableState.value.error == null
            }
        }
    }

    fun refresh() { requestPage(append = false, pull = true) }
    fun retry() { requestPage(append = mutableState.value.appendFailed, pull = false) }

    fun loadMore() {
        val state = mutableState.value
        if (kind != null && !state.loading && !state.loadingMore && state.error == null &&
            !state.endReached && state.nextMaxId != null) requestPage(append = true, pull = false)
    }

    fun openListAccounts() {
        if (!canManageAccounts || currentSnapshot() == null || mutableState.value.listAccounts.open) return
        updateListAccounts { ListAccountsUiState(open = true) }
        loadListAccounts()
    }

    fun dismissListAccounts() {
        accountsGeneration++
        accountsJob?.cancel()
        updateListAccounts { ListAccountsUiState() }
    }

    fun loadListAccounts() {
        val snapshot = currentSnapshot() ?: return
        val current = mutableState.value.listAccounts
        if (!canManageAccounts || !current.open || current.loading || current.removingId != null) return
        val cursor = if (current.loaded) current.nextMaxId ?: return else null
        val requestGeneration = ++accountsGeneration
        updateListAccounts { it.copy(loading = true, error = null) }
        accountsJob = requestScope.launch {
            val result = repository.getListAccounts(snapshot.account!!, listId!!, cursor).forSession(snapshot)
            if (requestGeneration != accountsGeneration) return@launch
            result.fold(
                onSuccess = { page -> updateListAccounts {
                    it.copy(accounts = (it.accounts + page.accounts).distinctBy(StatusAuthor::id),
                        loading = false, loaded = true,
                        nextMaxId = page.nextMaxId.takeUnless { page.endReached || it == cursor })
                } },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    updateListAccounts { it.copy(loading = false, error = messageResource(R.string.list_accounts_load_failed)) }
                },
            )
        }
    }

    fun removeListAccount(accountId: String) {
        val snapshot = currentSnapshot() ?: return
        val current = mutableState.value.listAccounts
        if (!canManageAccounts || !current.open || current.loading || current.removingId != null ||
            current.accounts.none { it.id == accountId }) return
        val requestGeneration = ++accountsGeneration
        updateListAccounts { it.copy(removingId = accountId, actionError = null, message = null) }
        accountsJob = requestScope.launch {
            val result = repository.removeAccountFromList(snapshot.account!!, listId!!, accountId).forSession(snapshot)
            if (requestGeneration != accountsGeneration) return@launch
            result.fold(
                onSuccess = {
                    updateListAccounts {
                        it.copy(accounts = it.accounts.filterNot { account -> account.id == accountId },
                            removingId = null, message = messageResource(R.string.list_account_removed))
                    }
                    requestPage(append = false, pull = false)
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    updateListAccounts { it.copy(removingId = null, actionError = messageResource(R.string.list_account_remove_failed)) }
                },
            )
        }
    }

    private fun updateListAccounts(update: (ListAccountsUiState) -> ListAccountsUiState) {
        mutableState.update { it.copy(listAccounts = update(it.listAccounts)) }
    }

    private fun requestPage(append: Boolean, pull: Boolean): Job? {
        val snapshot = currentSnapshot() ?: return null
        val cursor = if (append) mutableState.value.nextMaxId ?: return null else null
        pageJob?.cancel()
        val requestGeneration = ++generation
        updatesDuringRequest.clear()
        deletedDuringRequest.clear()
        mutableState.update { it.copy(loading = !append, refreshing = !append && pull && it.loaded,
            loadingMore = append, error = null, appendFailed = false) }
        return requestScope.launch {
            if (kind == null) {
                val response = repository.getLists(snapshot.account!!).forSession(snapshot)
                if (requestGeneration != generation) return@launch
                response.fold(
                    onSuccess = { lists -> mutableState.update { it.copy(lists = lists, loading = false,
                        loaded = true, refreshing = false) } },
                    onFailure = { fail(it, append = false) },
                )
            } else {
                val response = repository.getSavedTimeline(snapshot.account!!, kind, listId, cursor).forSession(snapshot)
                if (requestGeneration != generation) return@launch
                response.fold(onSuccess = { page ->
                    val statuses = page.statuses.filterNot { it.statusId in deletedDuringRequest }.map { status ->
                        updatesDuringRequest[status.statusId].orEmpty().fold(status) { displayed, change -> change.applyTo(displayed) }
                    }
                    mutableState.update { it.copy(
                        statuses = (if (append) it.statuses + statuses else statuses).distinctBy(TimelineStatus::timelineId),
                        nextMaxId = page.nextMaxId, endReached = page.endReached || (append && page.nextMaxId == cursor),
                        loading = false, loaded = true, refreshing = false, loadingMore = false,
                    ) }
                }, onFailure = { fail(it, append) })
            }
        }.also { pageJob = it }
    }

    private fun fail(error: Throwable, append: Boolean) {
        if (error is CancellationException) throw error
        mutableState.update { it.copy(loading = false, refreshing = false, loadingMore = false,
            appendFailed = append, error = error.messageOrResource(messageResource(if (kind == null) R.string.lists_load_failed else R.string.post_load_failed))) }
    }

    override fun onChange(change: BrowsingSession.Change) {
        if (kind == null) return
        val requesting = mutableState.value.loading || mutableState.value.loadingMore
        val deleted = when (change) {
            is BrowsingSession.Change.StatusDeleted -> change.statusId
            is BrowsingSession.Change.Stream -> (change.event as? TimelineStreamEvent.StatusDeleted)?.statusId
            else -> null
        }
        if (deleted != null) {
            if (requesting) deletedDuringRequest.add(deleted)
            mutableState.update { it.copy(statuses = it.statuses.filterNot { status -> status.statusId == deleted }) }
        }
        if (change is BrowsingSession.Change.StoredStatusUpdates) {
            if (requesting) change.byStatusId.forEach { (id, updates) ->
                updatesDuringRequest.getOrPut(id) { mutableListOf() }.addAll(updates)
            }
            mutableState.update { it.copy(statuses = it.statuses.map(change::applyTo)) }
        }
        if (change is BrowsingSession.Change.StatusUpdated) {
            if (requesting) updatesDuringRequest.getOrPut(change.status.statusId) { mutableListOf() }.add(change)
            mutableState.update { it.copy(statuses = it.statuses.map(change::applyTo)) }
        }
    }
}
