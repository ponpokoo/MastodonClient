package io.github.ponpokoo.mastodonclient.feature.settings

import androidx.annotation.StringRes
import io.github.ponpokoo.mastodonclient.R
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ponpokoo.mastodonclient.core.common.runCatchingCancellable
import io.github.ponpokoo.mastodonclient.domain.repository.AppMaintenanceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CacheSettingsState(val isClearing: Boolean = false, @StringRes val messageRes: Int? = null)

class SettingsMaintenanceViewModel(private val repository: AppMaintenanceRepository) : ViewModel() {
    val versionName get() = repository.versionName
    val versionCode get() = repository.versionCode
    private val state = MutableStateFlow(CacheSettingsState())
    val cacheState = state.asStateFlow()

    fun clearCache() {
        if (state.value.isClearing) return
        state.value = CacheSettingsState(isClearing = true)
        viewModelScope.launch {
            try {
                val result = runCatchingCancellable { repository.clearImageCache() }
                state.value = CacheSettingsState(messageRes = if (result.isSuccess) {
                    R.string.settings_storage_cache_cleared
                } else {
                    R.string.settings_storage_cache_clear_failed
                })
            } finally {
                state.update { it.copy(isClearing = false) }
            }
        }
    }

    fun consumeMessage() {
        state.update { it.copy(messageRes = null) }
    }
}
