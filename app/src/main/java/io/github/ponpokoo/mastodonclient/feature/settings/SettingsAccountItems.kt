package io.github.ponpokoo.mastodonclient.feature.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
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
        FilledTonalButton(
            onClick = onAddAccount,
            shapes = ButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(12.dp)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .heightIn(min = 48.dp),
        ) {
            Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.login_add_account))
        }
    }
    item {
        val busy = pushSettings?.busy?.collectAsStateWithLifecycle()?.value ?: false
        AccountRemovalButton(
            activeSession,
            onLogout,
            Modifier.fillMaxWidth().padding(top = 4.dp),
            enabled = !busy,
        )
    }
}
