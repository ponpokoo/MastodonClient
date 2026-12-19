package io.github.ponpokoo.mastodonclient.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.AccountPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.AutoplayPolicy
import io.github.ponpokoo.mastodonclient.core.preferences.StreamingPolicy
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.MediaDisplay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal fun LazyListScope.mediaItems(
    preferences: AppPreferences,
    store: UserPreferencesStore,
    scope: CoroutineScope,
    accountPreferences: AccountPreferences,
    activeSession: AccountSession?,
) {
    item { SectionTitle(stringResource(R.string.settings_media_title)) }
    item {
        ChoiceRow(stringResource(R.string.settings_media_visibility), accountPreferences.mediaDisplay, MediaDisplay.entries, activeSession == null) { value ->
            activeSession?.let { session -> scope.launch { store.setMediaDisplay(session.sessionId, value) } }
        }
    }
    item {
        SwitchRow(stringResource(R.string.settings_media_expand_content_warning), accountPreferences.expandSpoilers, disabled = activeSession == null) { enabled ->
            activeSession?.let { session -> scope.launch { store.setExpandSpoilers(session.sessionId, enabled) } }
        }
    }
    item {
        ChoiceRow(stringResource(R.string.settings_media_gif_autoplay), preferences.gifAutoplay, AutoplayPolicy.entries) {
            scope.launch { store.setGifAutoplay(it) }
        }
    }
    item {
        ChoiceRow(stringResource(R.string.settings_media_video_autoplay), preferences.videoAutoplay, AutoplayPolicy.entries) {
            scope.launch { store.setVideoAutoplay(it) }
        }
    }
}

internal fun LazyListScope.connectionItems(
    preferences: AppPreferences,
    store: UserPreferencesStore,
    scope: CoroutineScope,
    accountPreferences: AccountPreferences,
    activeSession: AccountSession?,
    updateAccount: (AccountPreferences) -> Job?,
) {
    item { SectionTitle(stringResource(R.string.settings_connection_title)) }
    item {
        ChoiceRow(stringResource(R.string.settings_connection_streaming), accountPreferences.streaming, StreamingPolicy.entries, activeSession == null) {
            updateAccount(accountPreferences.copy(streaming = it))
        }
    }
    item {
        SwitchRow(stringResource(R.string.settings_connection_pause_in_background), preferences.pauseStreamingInBackground) {
            scope.launch { store.setPauseStreamingInBackground(it) }
        }
    }
    item {
        SwitchRow(stringResource(R.string.settings_connection_keep_refresh_position), preferences.keepPositionOnPullRefresh) {
            scope.launch { store.setKeepPositionOnPullRefresh(it) }
        }
    }
}

internal fun LazyListScope.notificationItems(
    preferences: AppPreferences,
    store: UserPreferencesStore,
    scope: CoroutineScope,
    accountPreferences: AccountPreferences,
    activeSession: AccountSession?,
    pushSettings: PushSettingsViewModel?,
    sessions: List<AccountSession>,
    onPage: (SettingsPage) -> Unit,
) {
    item { SectionTitle(stringResource(R.string.settings_notifications_receive_title)) }
    item {
        androidx.compose.material3.ListItem(
            headlineContent = { Text(stringResource(R.string.settings_connection_streaming)) },
            supportingContent = {
                Column {
                    Text(
                        activeSession?.let { "@${it.username} · ${accountPreferences.streaming.displayLabel()}" }
                            ?: stringResource(R.string.settings_notifications_no_active_account),
                    )
                    Text(stringResource(R.string.settings_notifications_streaming_description))
                }
            },
            trailingContent = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null) },
            modifier = Modifier.clickable { onPage(SettingsPage.Connection) }.testTag("notification_streaming_link"),
        )
    }
    if (pushSettings != null) item { PushNotificationSettings(pushSettings, sessions) }
    item {
        SwitchRow(stringResource(R.string.settings_notifications_polling), preferences.simpleNotificationsEnabled) {
            scope.launch { store.setSimpleNotificationsEnabled(it) }
        }
    }
    item {
        Text(
            stringResource(R.string.settings_notifications_polling_description),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (preferences.simpleNotificationSetupFailed) {
        item {
            Text(
                stringResource(R.string.settings_notifications_polling_error),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
    item { SectionTitle(stringResource(R.string.settings_notifications_android_title)) }
    item {
        SwitchRow(stringResource(R.string.settings_notifications_foreground), preferences.foregroundNotificationsEnabled) {
            scope.launch { store.setForegroundNotificationsEnabled(it) }
        }
    }
    item {
        Text(
            stringResource(R.string.settings_notifications_foreground_description),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
