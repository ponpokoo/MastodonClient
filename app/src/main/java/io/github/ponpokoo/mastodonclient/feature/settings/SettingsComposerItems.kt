package io.github.ponpokoo.mastodonclient.feature.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.AccountPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.ComposerAction
import io.github.ponpokoo.mastodonclient.core.preferences.PostVisibility
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.MediaDisplay
import io.github.ponpokoo.mastodonclient.feature.common.AppLoadingIndicator
import io.github.ponpokoo.mastodonclient.feature.common.resolve
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableLazyListState

internal fun LazyListScope.postingAndReadingItems(
    store: UserPreferencesStore,
    scope: CoroutineScope,
    accountPreferences: AccountPreferences,
    targetSession: AccountSession?,
    avatarShape: Shape,
    postingState: PostingSettingsState?,
    savedVisibility: PostVisibility?,
    posting: PostingSettingsViewModel?,
) {
    item {
        SettingsAccountScopeCard(
            session = targetSession,
            avatarShape = avatarShape,
        ) {
            SettingsInCardSubheader(stringResource(R.string.settings_posting_section_defaults))
            key(targetSession?.sessionId) {
                ChoiceRow(
                    label = stringResource(R.string.settings_composer_visibility),
                    selected = postingState?.visibility ?: savedVisibility ?: accountPreferences.defaultVisibility,
                    choices = PostVisibility.entries.filterNot { it == PostVisibility.Direct },
                    disabled = postingState == null || postingState.saving,
                    description = stringResource(R.string.settings_composer_visibility_description),
                ) {
                    posting?.setVisibility(it)
                }
            }
            if (postingState?.saving == true) {
                Row(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppLoadingIndicator(size = 20.dp, strokeWidth = 2.dp, wavelength = 8.dp)
                    Spacer(Modifier.size(8.dp))
                    Text(
                        stringResource(R.string.status_saving),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            postingState?.error?.let { error ->
                Text(
                    text = error.resolve(),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            SettingsGroupDivider()
            SwitchRow(
                label = stringResource(R.string.settings_composer_default_sensitive),
                checked = accountPreferences.defaultSensitive,
                disabled = targetSession == null,
                switchModifier = Modifier.testTag("switch_default_sensitive"),
            ) { enabled ->
                targetSession?.let { session ->
                    scope.launch { store.setDefaultSensitive(session.sessionId, enabled) }
                }
            }
            SettingsScopeSectionDivider()
            SettingsInCardSubheader(stringResource(R.string.settings_posting_section_reading))
            ChoiceRow(
                label = stringResource(R.string.settings_media_visibility),
                selected = accountPreferences.mediaDisplay,
                choices = MediaDisplay.entries,
                disabled = targetSession == null,
            ) { value ->
                targetSession?.let { session ->
                    scope.launch { store.setMediaDisplay(session.sessionId, value) }
                }
            }
            SettingsGroupDivider()
            SwitchRow(
                label = stringResource(R.string.settings_media_expand_content_warning),
                checked = accountPreferences.expandSpoilers,
                disabled = targetSession == null,
                switchModifier = Modifier.testTag("switch_expand_cw"),
            ) { enabled ->
                targetSession?.let { session ->
                    scope.launch { store.setExpandSpoilers(session.sessionId, enabled) }
                }
            }
        }
    }
}

internal fun LazyListScope.composerItems(
    preferences: AppPreferences,
    store: UserPreferencesStore,
    scope: CoroutineScope,
    composerOrder: DragAndDropListState<ComposerAction, ComposerAction>,
    reorderableState: ReorderableLazyListState,
) {
    item {
        SettingsGroupCard {
            SwitchRow(
                label = stringResource(R.string.settings_composer_alt_reminder),
                checked = preferences.altTextReminder,
            ) {
                scope.launch { store.setAltTextReminder(it) }
            }
        }
        Spacer(Modifier.height(6.dp))
    }
    item {
        SettingsSectionHeader(stringResource(R.string.settings_composer_button_order))
    }
    reorderActionItems(
        state = composerOrder,
        reorderableState = reorderableState,
        label = { it.label() },
        icon = { it.settingsIcon() },
        leading = { action ->
            Checkbox(
                checked = action !in preferences.hiddenComposerActions,
                onCheckedChange = { visible ->
                    val hidden = preferences.hiddenComposerActions.toMutableSet().apply {
                        if (visible) remove(action) else add(action)
                    }
                    scope.launch { store.setHiddenComposerActions(hidden) }
                },
            )
        },
    )
}

@Composable
private fun ComposerAction.label() = when (this) {
    ComposerAction.Media -> stringResource(R.string.settings_composer_action_media)
    ComposerAction.Poll -> stringResource(R.string.settings_composer_action_poll)
    ComposerAction.Emoji -> stringResource(R.string.settings_composer_action_emoji)
    ComposerAction.ContentWarning -> stringResource(R.string.settings_composer_action_content_warning)
    ComposerAction.Mention -> stringResource(R.string.settings_composer_action_mention)
    ComposerAction.Language -> stringResource(R.string.settings_composer_action_language)
    ComposerAction.Hashtag -> stringResource(R.string.settings_composer_action_hashtag)
    ComposerAction.SaveDraft -> stringResource(R.string.settings_composer_action_save_draft)
    ComposerAction.DeleteDraft -> stringResource(R.string.settings_composer_action_clear_body)
}
