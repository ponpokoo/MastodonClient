package io.github.ponpokoo.mastodonclient.feature.common

import io.github.ponpokoo.mastodonclient.domain.model.ServerCapabilities
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ServerCapabilitiesUiState(
    val snapshot: BrowsingSession.Snapshot? = null,
    val capabilities: ServerCapabilities = ServerCapabilities(),
    val translationLanguagePairs: Map<String, List<String>>? = null,
)

/** Projects the shared server cache into the active browsing session. */
class ServerCapabilitiesViewModel(
    private val repository: TimelineRepository,
    browsing: BrowsingSession,
) : SessionScopedViewModel(browsing) {
    private val mutableState = MutableStateFlow(ServerCapabilitiesUiState())
    val state = mutableState.asStateFlow()
    private var refreshJob: Job? = null
    private var languagesJob: Job? = null

    init { observeSession() }

    override fun onSessionChanged(snapshot: BrowsingSession.Snapshot) {
        refreshJob = null
        languagesJob = null
        mutableState.value = ServerCapabilitiesUiState(snapshot)
        val account = snapshot.account ?: return
        requestScope.launch {
            repository.observeServerCapabilities(account).collect { capabilities ->
                Result.success(capabilities).forSession(snapshot)
                publish(snapshot, capabilities)
            }
        }
        refresh()
    }

    fun refresh() {
        val snapshot = currentSnapshot() ?: return
        if (refreshJob?.isActive == true) return
        refreshJob = requestScope.launch {
            repository.getServerCapabilities(snapshot.account!!).forSession(snapshot).onSuccess { capabilities ->
                publish(snapshot, capabilities)
            }
        }
    }

    private fun publish(snapshot: BrowsingSession.Snapshot, capabilities: ServerCapabilities) {
        mutableState.value = mutableState.value.copy(snapshot = snapshot, capabilities = capabilities,
            translationLanguagePairs = mutableState.value.translationLanguagePairs.takeIf { capabilities.translationEnabled == true })
        if (capabilities.translationEnabled != true) {
            languagesJob?.cancel()
            languagesJob = null
        } else if (languagesJob?.isActive != true) {
            languagesJob = requestScope.launch {
                val pairs = repository.getTranslationLanguages(requireNotNull(snapshot.account))
                Result.success(pairs).forSession(snapshot)
                mutableState.value = mutableState.value.copy(translationLanguagePairs = pairs)
            }
        }
    }
}
