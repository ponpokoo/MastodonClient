package io.github.ponpokoo.mastodonclient.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.PostVisibility
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.ServerSetting
import io.github.ponpokoo.mastodonclient.domain.model.hasSameCredentials
import io.github.ponpokoo.mastodonclient.domain.repository.ServerAccountSettingsRepository
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession
import io.github.ponpokoo.mastodonclient.feature.common.UiMessage
import io.github.ponpokoo.mastodonclient.feature.common.messageResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PostingSettingsState(
    val account: AccountSession? = null,
    val visibility: PostVisibility? = null,
    val saving: Boolean = false,
    val error: UiMessage? = null,
)

class PostingSettingsViewModel(
    private val repository: ServerAccountSettingsRepository,
    browsing: BrowsingSession? = null,
) : ViewModel() {
    private val mutable = MutableStateFlow(PostingSettingsState())
    val state = mutable.asStateFlow()
    private var generation = 0L
    private var settingsTargetOverridden = false
    private val requests = SupervisorJob(viewModelScope.coroutineContext[Job])
    private val requestScope = CoroutineScope(viewModelScope.coroutineContext + requests)

    init {
        if (browsing != null) {
            viewModelScope.launch {
                browsing.snapshot.collect { snapshot ->
                    if (!settingsTargetOverridden) {
                        applySelectedAccount(snapshot.account, syncFromServer = false)
                    }
                }
            }
        }
        viewModelScope.launch { repository.serverSettings.collect { presentVisibility() } }
    }

    /** Selects the settings-local target account without altering the browsing session. */
    fun selectAccount(account: AccountSession?, syncFromServer: Boolean = true) {
        settingsTargetOverridden = true
        applySelectedAccount(account, syncFromServer = syncFromServer)
    }

    private fun applySelectedAccount(account: AccountSession?, syncFromServer: Boolean) {
        val current = mutable.value.account
        if (account == null && current == null) return
        if (account != null && account.hasSameCredentials(current)) {
            mutable.update { it.copy(account = account) }
            presentVisibility()
            return
        }
        val hadPrevious = current != null
        generation++
        requests.cancelChildren()
        mutable.value = PostingSettingsState(account = account)
        presentVisibility()
        if (account != null) {
            val expected = generation
            requestScope.launch {
                if (syncFromServer && hadPrevious) repository.activateServerSettings(account)
                repository.prepareServerSettings(account)
                ensureCurrent(account, expected)
                presentVisibility()
                if (syncFromServer && hadPrevious) {
                    repository.syncServerSettings(account, setOf(ServerSetting.Preferences))
                    ensureCurrent(account, expected)
                    presentVisibility()
                }
            }
        }
    }

    private fun presentVisibility() {
        val account = state.value.account ?: return
        val value = repository.serverSettings.value[account.sessionId]
            ?.takeIf { it.belongsTo(account) }?.defaults?.visibility
        mutable.update {
            it.copy(visibility = PostVisibility.entries.firstOrNull { option -> option.apiValue == value })
        }
    }

    fun setVisibility(visibility: PostVisibility) {
        val account = state.value.account ?: return
        if (state.value.saving || visibility == state.value.visibility || visibility == PostVisibility.Direct) return
        val expected = generation
        mutable.update { it.copy(saving = true, error = null) }
        requestScope.launch {
            try {
                val result = repository.savePostingVisibility(account, visibility.apiValue)
                ensureCurrent(account, expected)
                result
                    .onSuccess {
                        presentVisibility()
                        mutable.update {
                            it.copy(
                                error = repository.serverSettings.value[account.sessionId]
                                    ?.fetch?.get(ServerSetting.Preferences)?.displayError(),
                            )
                        }
                    }
                    .onFailure { error ->
                        mutable.update {
                            it.copy(
                                error = if (error is IllegalArgumentException) error.settingsMessage()
                                else messageResource(R.string.settings_visibility_verify_failed),
                            )
                        }
                    }
            } finally {
                if (expected == generation && account.hasSameCredentials(state.value.account)) {
                    mutable.update { it.copy(saving = false) }
                }
            }
        }
    }

    private suspend fun ensureCurrent(account: AccountSession, expectedGeneration: Long) {
        currentCoroutineContext().ensureActive()
        if (expectedGeneration != generation || !account.hasSameCredentials(state.value.account)) {
            throw CancellationException("Posting settings target account changed")
        }
    }
}
