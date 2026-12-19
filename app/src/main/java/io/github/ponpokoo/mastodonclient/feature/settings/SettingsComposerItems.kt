package io.github.ponpokoo.mastodonclient.feature.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.AccountPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.ComposerAction
import io.github.ponpokoo.mastodonclient.core.preferences.PostVisibility
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.feature.common.resolve
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableLazyListState

internal fun LazyListScope.composerItems(
    preferences: AppPreferences,
    store: UserPreferencesStore,
    scope: CoroutineScope,
    accountPreferences: AccountPreferences,
    activeSession: AccountSession?,
    postingState: PostingSettingsState?,
    savedVisibility: PostVisibility?,
    posting: PostingSettingsViewModel?,
    composerOrder: DragAndDropListState<ComposerAction, ComposerAction>,
    reorderableState: ReorderableLazyListState,
) {
    item { SectionTitle(stringResource(R.string.settings_composer_title)) }
    activeSession?.let { session ->
        item {
            Text(
                "@${session.username} · ${session.instanceUrl}",
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    item {
        key(activeSession?.sessionId) {
            ChoiceRow(stringResource(R.string.settings_composer_visibility), postingState?.visibility ?: savedVisibility ?: accountPreferences.defaultVisibility,
                PostVisibility.entries.filterNot { it == PostVisibility.Direct }, postingState == null || postingState.saving) {
                posting?.setVisibility(it)
            }
        }
        if (postingState?.saving == true) Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.status_saving), style = MaterialTheme.typography.bodySmall)
        }
        postingState?.error?.let { Text(it.resolve(), Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
    item {
        SwitchRow(stringResource(R.string.settings_composer_alt_reminder), preferences.altTextReminder) {
            scope.launch { store.setAltTextReminder(it) }
        }
    }
    item {
        SwitchRow(stringResource(R.string.settings_composer_default_sensitive), accountPreferences.defaultSensitive, disabled = activeSession == null) { enabled ->
            activeSession?.let { session -> scope.launch { store.setDefaultSensitive(session.sessionId, enabled) } }
        }
    }
    item { Text(stringResource(R.string.settings_composer_button_order), modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) }
    reorderActionItems(
        state = composerOrder, reorderableState = reorderableState,
        label = { it.label() }, icon = { it.settingsIcon() },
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
    item {
        SwitchRow(stringResource(R.string.settings_open_links_in_app), preferences.openLinksInApp) {
            scope.launch { store.setOpenLinksInApp(it) }
        }
    }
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
