package io.github.ponpokoo.mastodonclient.feature.settings

import io.github.ponpokoo.mastodonclient.R
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.core.common.runCatchingCancellable
import io.github.ponpokoo.mastodonclient.domain.repository.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PushSettingsViewModel(private val push: PushControlRepository, private val auth: AuthRepository) : ViewModel() {
    val states = push.states
    private val mutableUrl = MutableStateFlow<String?>(null)
    val authorizationUrl = mutableUrl.asStateFlow()
    private val mutableError = MutableStateFlow<Int?>(null)
    val error = mutableError.asStateFlow()
    private val mutableAccountRemoved = MutableStateFlow(0)
    val accountRemoved = mutableAccountRemoved.asStateFlow()
    var requiresLogin: Boolean = false
        private set
    private val mutableBusy = MutableStateFlow(false)
    val busy = mutableBusy.asStateFlow()
    private var monitor: Job? = null

    fun setForeground(foreground: Boolean) {
        monitor?.cancel()
        monitor = if (foreground) viewModelScope.launch {
            refreshNow()
            while (true) {
                delay(30_000)
                if (states.value.values.any { it.status in setOf(PushControlStatus.ERROR, PushControlStatus.REMOVING, PushControlStatus.REGISTERING) }) refreshNow()
            }
        } else null
    }
    fun retry() { viewModelScope.launch { refreshNow() } }
    private suspend fun refreshNow() {
        runCatchingCancellable { auth.retryAccountCleanup() }
        runCatchingCancellable { push.refresh() }.onSuccess { mutableError.value = null }
            .onFailure { mutableError.value = R.string.settings_push_load_error }
    }
    fun setEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch {
            mutableError.value = null
            runCatchingCancellable { push.setEnabled(id, enabled) }.onFailure { mutableError.value = R.string.settings_push_change_error }
        }
    }
    fun authorize(id: String) {
        if (mutableBusy.value) return
        mutableBusy.value = true
        viewModelScope.launch {
            try {
                mutableError.value = null
                auth.createPushAuthorizationUrl(id).onSuccess { mutableUrl.value = it }
                    .onFailure { mutableError.value = R.string.settings_push_auth_start_error }
            } finally { mutableBusy.value = false }
        }
    }
    fun urlOpened() { mutableUrl.value = null }
    fun accountRemovalHandled() { mutableAccountRemoved.value = 0 }
    fun browserFailed() { mutableUrl.value = null; mutableError.value = R.string.settings_push_browser_error }
    fun notificationPermissionDenied() { mutableError.value = R.string.settings_push_permission_denied }
    suspend fun handlesCallback() = auth.pendingPushAuthorization()
    fun complete(callback: String) {
        if (mutableBusy.value) return
        mutableBusy.value = true
        viewModelScope.launch {
            try {
                mutableError.value = null
                auth.completeAuthorization(callback)
                    .onFailure { mutableError.value = R.string.settings_push_auth_finish_error }
                runCatchingCancellable { push.refresh() }
            } finally { mutableBusy.value = false }
        }
    }
    fun logout(expected: AccountSession) {
        if (mutableBusy.value) return
        mutableBusy.value = true
        viewModelScope.launch {
            try {
                mutableError.value = null
                runCatchingCancellable {
                    check(auth.logout(expected)) { "削除対象が変更されました" }
                    requiresLogin = auth.restoreSession() == null
                    mutableAccountRemoved.value++
                }.onFailure { mutableError.value = R.string.settings_account_remove_failed }
            } finally { mutableBusy.value = false }
        }
    }
}
