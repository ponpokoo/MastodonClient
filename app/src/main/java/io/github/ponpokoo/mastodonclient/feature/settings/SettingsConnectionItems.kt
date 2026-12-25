package io.github.ponpokoo.mastodonclient.feature.settings

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.AccountPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.AutoplayPolicy
import io.github.ponpokoo.mastodonclient.core.preferences.StreamingPolicy
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.feature.status.LocalStatusTranslation
import io.github.ponpokoo.mastodonclient.feature.status.translationLanguageName
import io.github.ponpokoo.mastodonclient.feature.status.translationLocale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal fun LazyListScope.notificationsAndConnectionItems(
    preferences: AppPreferences,
    store: UserPreferencesStore,
    scope: CoroutineScope,
    accountPreferences: AccountPreferences,
    targetSession: AccountSession?,
    avatarShape: Shape,
    pushSettings: PushSettingsViewModel?,
    sessions: List<AccountSession>,
    updateAccount: (AccountPreferences) -> Job?,
) {
    item {
        SettingsSectionHeader(stringResource(R.string.settings_notifications_account_section))
        SettingsAccountScopeCard(
            session = targetSession,
            avatarShape = avatarShape,
        ) {
            if (pushSettings != null) {
                PushNotificationSettings(pushSettings, targetSession, inGroupCard = true)
                SettingsGroupDivider()
            }
            ChoiceRow(
                label = stringResource(R.string.settings_connection_streaming),
                selected = accountPreferences.streaming,
                choices = StreamingPolicy.entries,
                disabled = targetSession == null,
                description = stringResource(R.string.settings_notifications_streaming_description),
            ) {
                updateAccount(accountPreferences.copy(streaming = it))
            }
        }
    }
    item {
        SettingsSectionHeader(stringResource(R.string.settings_section_all_accounts))
        SettingsGroupCard {
            SwitchRow(
                label = stringResource(R.string.settings_connection_pause_in_background),
                checked = preferences.pauseStreamingInBackground,
            ) {
                scope.launch { store.setPauseStreamingInBackground(it) }
            }
            SettingsGroupDivider()
            SwitchRow(
                label = stringResource(R.string.settings_notifications_polling),
                checked = preferences.simpleNotificationsEnabled,
                description = stringResource(R.string.settings_notifications_polling_description),
                errorText = if (preferences.simpleNotificationSetupFailed) {
                    stringResource(R.string.settings_notifications_polling_error)
                } else {
                    null
                },
            ) {
                scope.launch { store.setSimpleNotificationsEnabled(it) }
            }
            SettingsGroupDivider()
            SwitchRow(
                label = stringResource(R.string.settings_notifications_foreground),
                checked = preferences.foregroundNotificationsEnabled,
                description = stringResource(R.string.settings_notifications_foreground_description),
            ) {
                scope.launch { store.setForegroundNotificationsEnabled(it) }
            }
        }
    }
    if (pushSettings != null) {
        item {
            SignedOutPushCleanupSection(pushSettings, sessions)
        }
    }
}

internal fun LazyListScope.browsingItems(
    preferences: AppPreferences,
    store: UserPreferencesStore,
    scope: CoroutineScope,
) {
    item {
        SettingsSectionHeader(stringResource(R.string.settings_browsing_autoplay_section))
        SettingsGroupCard {
            ChoiceRow(
                label = stringResource(R.string.settings_media_gif_autoplay),
                selected = preferences.gifAutoplay,
                choices = AutoplayPolicy.entries,
            ) {
                scope.launch { store.setGifAutoplay(it) }
            }
            SettingsGroupDivider()
            ChoiceRow(
                label = stringResource(R.string.settings_media_video_autoplay),
                selected = preferences.videoAutoplay,
                choices = AutoplayPolicy.entries,
            ) {
                scope.launch { store.setVideoAutoplay(it) }
            }
        }
    }
    item {
        val pairs = LocalStatusTranslation.current.pairs
        val supported = pairs?.values?.flatten()
            ?.mapNotNull { translationLocale(it)?.toLanguageTag() }?.distinct()?.sorted()
        val selected = preferences.translationLanguage
        SettingsSectionHeader(stringResource(R.string.settings_browsing_timeline_links_section))
        SettingsGroupCard {
            SwitchRow(
                label = stringResource(R.string.settings_connection_keep_refresh_position),
                checked = preferences.keepPositionOnPullRefresh,
            ) {
                scope.launch { store.setKeepPositionOnPullRefresh(it) }
            }
            SettingsGroupDivider()
            SwitchRow(
                label = stringResource(R.string.settings_open_links_in_app),
                checked = preferences.openLinksInApp,
            ) {
                scope.launch { store.setOpenLinksInApp(it) }
            }
            SettingsGroupDivider()
            ChoiceRow(
                label = stringResource(R.string.settings_translation_language),
                selected = selected,
                choices = (listOf(null) + (supported ?: listOf("en", "ja")) + listOfNotNull(selected)).distinct(),
                choiceLabel = { tag -> translationLanguageName(tag) ?: stringResource(R.string.settings_translation_device) },
            ) { tag ->
                scope.launch { store.setTranslationLanguage(tag) }
            }
        }
    }
}
