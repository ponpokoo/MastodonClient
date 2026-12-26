package io.github.ponpokoo.mastodonclient.feature.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.feature.common.AccountRemovalButton
import io.github.ponpokoo.mastodonclient.feature.common.toShape
import sh.calvin.reorderable.ReorderableLazyListState

internal fun LazyListScope.accountItems(
    preferences: AppPreferences,
    activeSession: AccountSession?,
    pushSettings: PushSettingsViewModel?,
    accountOrder: DragAndDropListState<AccountSession, String>,
    reorderableState: ReorderableLazyListState,
    accountOrderError: String?,
    onAddAccount: () -> Unit,
    onLogout: (AccountSession) -> Unit,
) {
    item {
        Text(
            stringResource(R.string.settings_accounts_order_description),
            Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    accountOrderError?.let { message ->
        item {
            Text(
                message,
                Modifier.padding(horizontal = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
    if (pushSettings != null) {
        item {
            val error by pushSettings.error.collectAsStateWithLifecycle()
            error?.let {
                Text(
                    stringResource(it),
                    Modifier.padding(horizontal = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
    dragAndDropItems(
        state = accountOrder,
        reorderableState = reorderableState,
        label = { it.displayName.ifBlank { it.username } },
        rowModifier = { Modifier.testTag("registered_account_${it.sessionId}").padding(vertical = 10.dp) },
        cardStyle = true,
        isHighlighted = { it.sessionId == activeSession?.sessionId },
    ) { session ->
        RegisteredAccountRow(
            session,
            active = session.sessionId == activeSession?.sessionId,
            avatarShape = preferences.timelineDisplay.avatarIconShape.toShape(),
        )
    }
    item {
        SettingsGroupCard(modifier = Modifier.padding(top = 4.dp)) {
            SettingsActionRow(
                title = stringResource(R.string.login_add_account),
                leadingIcon = Icons.Outlined.PersonAdd,
                onClick = onAddAccount,
                modifier = Modifier.testTag("settings_add_account"),
            )
        }
    }
    item {
        val busy = pushSettings?.busy?.collectAsStateWithLifecycle()?.value ?: false
        AccountRemovalButton(
            activeSession,
            onLogout,
            Modifier.padding(top = 8.dp),
            enabled = !busy,
        )
    }
}
