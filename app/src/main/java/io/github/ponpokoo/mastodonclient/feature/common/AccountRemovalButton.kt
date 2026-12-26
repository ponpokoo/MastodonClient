package io.github.ponpokoo.mastodonclient.feature.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession

/** Confirmation belongs to the exact credentials shown, never a later active account. */
@Composable
fun AccountRemovalButton(
    account: AccountSession?,
    onRemove: (AccountSession) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var confirming by remember(
        account?.sessionId,
        account?.instanceUrl,
        account?.accountId,
        account?.accessToken,
        account?.scopes,
    ) { mutableStateOf(false) }
    val actionEnabled = account != null && enabled
    val contentColor = if (actionEnabled) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        onClick = { confirming = true },
        enabled = actionEnabled,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .testTag("remove_account"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = contentColor,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.account_remove_current),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = contentColor,
            )
        }
    }
    if (confirming && account != null) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.account_remove_title)) },
            text = {
                Column {
                    val displayName = account.displayName.ifBlank { account.username }
                    val username = "@${account.username}"
                    Text(if (displayName == account.username) username else "$displayName ($username)")
                    Text(account.instanceUrl)
                    Text(stringResource(R.string.account_remove_confirmation))
                }
            },
            confirmButton = {
                DestructiveConfirmButton(
                    text = stringResource(R.string.action_delete),
                    onClick = { confirming = false; onRemove(account) },
                    enabled = enabled,
                    modifier = Modifier.testTag("confirm_account_removal"),
                )
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
