package io.github.ponpokoo.mastodonclient.feature.common

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession

/** Confirmation belongs to the exact credentials shown, never a later active account. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AccountRemovalButton(account: AccountSession?, onRemove: (AccountSession) -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true) {
    var confirming by remember(account?.sessionId, account?.instanceUrl, account?.accountId,
        account?.accessToken, account?.scopes) { mutableStateOf(false) }
    val pillShapes = ButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(12.dp))
    FilledTonalButton(
        onClick = { confirming = true },
        enabled = account != null && enabled,
        shapes = pillShapes,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
        modifier = modifier.heightIn(min = 48.dp).testTag("remove_account"),
    ) {
        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("現在のアカウントをこのアプリから削除")
    }
    if (confirming && account != null) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("アカウントを削除しますか？") },
            text = {
                androidx.compose.foundation.layout.Column {
                    val displayName = account.displayName.ifBlank { account.username }
                    val username = "@${account.username}"
                    Text(if (displayName == account.username) username else "$displayName ($username)")
                    Text(account.instanceUrl)
                    Text("このアカウントの下書き・添付・設定・履歴・通知をアプリから削除します。アプリ共通設定とサーバー上のアカウント・投稿は残ります。")
                }
            },
            confirmButton = {
                Button(
                    onClick = { confirming = false; onRemove(account) },
                    enabled = enabled,
                    shapes = ButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(10.dp)),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_account_removal"),
                ) { Text("削除") }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("キャンセル") } },
        )
    }
}
