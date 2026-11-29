package io.github.ponpokoo.mastodonclient.feature.settings

import io.github.ponpokoo.mastodonclient.domain.repository.WordMuteFailure
import io.github.ponpokoo.mastodonclient.domain.repository.WordMuteException
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.ServerSettingWriteException
import io.github.ponpokoo.mastodonclient.domain.model.ServerSettingWriteFailure
import io.github.ponpokoo.mastodonclient.domain.model.SettingFetch
import io.github.ponpokoo.mastodonclient.domain.model.SettingFetchFailure
import io.github.ponpokoo.mastodonclient.feature.common.UiMessage
import io.github.ponpokoo.mastodonclient.feature.common.messageResource

internal fun SettingFetch.displayError(): UiMessage? {
    // Earlier versions stored rendered errors in the serialized settings.
    val reason = failure ?: when (error) {
        "このサーバーは未対応です" -> SettingFetchFailure.Unsupported
        "認証・読み取り権限を確認してください。必要なら再ログインしてください" -> SettingFetchFailure.PermissionDenied
        "取得できませんでした。取得済みの設定があれば引き続き使用します" -> SettingFetchFailure.FetchFailed
        "サーバー反映済みですが、端末への保存に失敗しました" -> SettingFetchFailure.LocalSaveFailed
        else -> return error?.let { UiMessage.Raw(it) }
    }
    return messageResource(when (reason) {
        SettingFetchFailure.Unsupported -> R.string.settings_server_unsupported
        SettingFetchFailure.PermissionDenied -> R.string.settings_server_permission_denied
        SettingFetchFailure.FetchFailed -> R.string.settings_server_fetch_failed
        SettingFetchFailure.LocalSaveFailed -> R.string.settings_server_local_save_failed
    })
}

internal fun IllegalArgumentException.settingsMessage(): UiMessage? = when (this) {
    is ServerSettingWriteException -> messageResource(when (failure) {
        ServerSettingWriteFailure.InvalidFilter -> R.string.settings_filter_invalid
        ServerSettingWriteFailure.InvalidVisibility -> R.string.settings_visibility_invalid
        ServerSettingWriteFailure.VisibilityNotConfirmed -> R.string.settings_visibility_not_confirmed
        ServerSettingWriteFailure.VisibilityPermissionDenied -> R.string.settings_visibility_permission_denied
        ServerSettingWriteFailure.VisibilityUnsupported -> R.string.settings_visibility_unsupported
        ServerSettingWriteFailure.FilterCreationNotConfirmed -> R.string.settings_filter_save_not_confirmed
    })
    is WordMuteException -> messageResource(when (failure) {
        WordMuteFailure.InvalidLength -> R.string.settings_moderation_word_invalid_length
        WordMuteFailure.AlreadyRegistered -> R.string.settings_moderation_word_already_registered
    })
    else -> message?.let { UiMessage.Raw(it) }
}
