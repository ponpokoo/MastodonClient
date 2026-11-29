package io.github.ponpokoo.mastodonclient.feature.login

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.common.runCatchingCancellable
import io.github.ponpokoo.mastodonclient.core.network.InstanceUrlNormalizer
import io.github.ponpokoo.mastodonclient.domain.model.MastodonInstance
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.repository.AuthRepository
import io.github.ponpokoo.mastodonclient.domain.repository.InstanceRepository
import io.github.ponpokoo.mastodonclient.domain.repository.ServerSuggestionsRepository
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.catch
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive

enum class LoginOperation { Discover, PrepareAuthorization, CompleteAuthorization, Logout }

data class LoginUiState(
    val instanceInput: String = "",
    val isLoading: Boolean = false,
    val instance: MastodonInstance? = null,
    val session: AccountSession? = null,
    val authorizationUrl: String? = null,
    @StringRes val errorMessageRes: Int? = null,
    @StringRes val inputErrorMessageRes: Int? = null,
    val operation: LoginOperation? = null,
    val serverSuggestions: List<String> = emptyList(),
)

class LoginViewModel(
    private val instanceRepository: InstanceRepository,
    private val authRepository: AuthRepository,
    private val restoreExistingSession: Boolean = true,
    private val serverSuggestionsRepository: ServerSuggestionsRepository = ServerSuggestionsRepository { flowOf(emptyList()) },
) : ViewModel() {
    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()
    private var suggestionDomains: List<String> = emptyList()

    init {
        viewModelScope.launch {
            combine(
                serverSuggestionsRepository.observeDomains().onStart { emit(emptyList()) }.catch { emit(emptyList()) },
                authRepository.observeSessions().onStart { emit(emptyList()) }.catch { emit(emptyList()) },
            ) { catalog, sessions ->
                (sessions.map { it.instanceUrl } + catalog).mapNotNull {
                    InstanceUrlNormalizer.normalize(it).getOrNull()?.removePrefix("https://")
                }.distinct()
            }.collect { domains ->
                ensureActive()
                suggestionDomains = domains
                _uiState.update { it.copy(serverSuggestions = suggestions(it.instanceInput)) }
            }
        }
        if (restoreExistingSession) {
            viewModelScope.launch {
                authRepository.restoreSession()?.let { session ->
                    _uiState.update { it.copy(session = session) }
                }
            }
        }
    }

    fun onInstanceChanged(value: String) {
        if (_uiState.value.isLoading) return
        _uiState.update {
            it.copy(instanceInput = value, instance = null, authorizationUrl = null,
                errorMessageRes = null, inputErrorMessageRes = null, serverSuggestions = suggestions(value))
        }
    }

    private fun suggestions(input: String): List<String> {
        val query = input.trim().lowercase(Locale.ROOT).removePrefix("https://").removeSuffix("/")
        if (query.isBlank()) return emptyList()
        return suggestionDomains.filter { it.contains(query) }
            .sortedBy { if (it.startsWith(query)) 0 else 1 }
            .take(5)
    }

    fun discover() {
        if (_uiState.value.isLoading) return
        val input = _uiState.value.instanceInput
        if (InstanceUrlNormalizer.normalize(input).isFailure) {
            _uiState.update {
                it.copy(instance = null, authorizationUrl = null, errorMessageRes = null,
                    inputErrorMessageRes = R.string.login_error_invalid_domain)
            }
            return
        }
        beginOperation(LoginOperation.Discover)
        _uiState.update { it.copy(instance = null, authorizationUrl = null) }
        viewModelScope.launch {
            instanceRepository.discover(input)
                .onSuccess { instance ->
                    ensureActive()
                    _uiState.update { it.copy(isLoading = false, operation = null, instance = instance) }
                }
                .onFailure { error ->
                    ensureActive()
                    showError(error, R.string.login_error_connecting)
                }
        }
    }

    fun startAuthorization() {
        if (_uiState.value.isLoading || _uiState.value.authorizationUrl != null) return
        val instance = _uiState.value.instance ?: return
        beginOperation(LoginOperation.PrepareAuthorization)
        viewModelScope.launch {
            authRepository.createAuthorizationUrl(instance.baseUrl)
                .onSuccess { url ->
                    ensureActive()
                    _uiState.update { it.copy(isLoading = false, operation = null, authorizationUrl = url) }
                }
                .onFailure { error ->
                    ensureActive()
                    showError(error, R.string.login_error_preparing_authorization)
                }
        }
    }

    fun authorizationUrlOpened() {
        _uiState.update { it.copy(authorizationUrl = null) }
    }

    fun authorizationUrlOpenFailed() {
        _uiState.update {
            it.copy(authorizationUrl = null, errorMessageRes = R.string.login_error_opening_browser)
        }
    }

    fun completeAuthorization(callbackUrl: String) {
        if (_uiState.value.isLoading) return
        beginOperation(LoginOperation.CompleteAuthorization)
        viewModelScope.launch {
            authRepository.completeAuthorization(callbackUrl)
                .onSuccess { session ->
                    ensureActive()
                    _uiState.update {
                        it.copy(isLoading = false, operation = null, session = session, instance = null)
                    }
                }
                .onFailure { error ->
                    ensureActive()
                    showError(error, R.string.login_error_completing_authorization)
                }
        }
    }

    fun logout(expected: AccountSession) {
        if (_uiState.value.isLoading) return
        beginOperation(LoginOperation.Logout)
        viewModelScope.launch {
            runCatchingCancellable {
                if (!authRepository.logout(expected)) {
                    setError(R.string.login_error_removal_target_changed)
                    return@launch
                }
                _uiState.value = LoginUiState(session = authRepository.restoreSession())
            }.onFailure { showError(it, R.string.login_error_operation_failed) }
        }
    }

    private fun beginOperation(operation: LoginOperation) {
        _uiState.update {
            it.copy(isLoading = true, operation = operation, errorMessageRes = null, inputErrorMessageRes = null)
        }
    }

    private fun showError(error: Throwable, @StringRes messageRes: Int) {
        if (error is CancellationException) throw error
        setError(messageRes)
    }

    private fun setError(@StringRes messageRes: Int) {
        _uiState.update {
            it.copy(
                isLoading = false,
                operation = null,
                authorizationUrl = null,
                errorMessageRes = messageRes,
            )
        }
    }

    class Factory(
        private val instanceRepository: InstanceRepository,
        private val authRepository: AuthRepository,
        private val restoreExistingSession: Boolean = true,
        private val serverSuggestionsRepository: ServerSuggestionsRepository = ServerSuggestionsRepository { flowOf(emptyList()) },
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            LoginViewModel(instanceRepository, authRepository, restoreExistingSession, serverSuggestionsRepository) as T
    }
}
