package io.github.ponpokoo.mastodonclient.feature.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession

@Composable
fun AccountSwitchDialog(
    title: String,
    sessions: List<AccountSession>,
    selectedSessionId: String?,
    onSelected: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val maxHeight = LocalWindowInfo.current.containerDpSize.height * 0.7f
    AppModalDialog(
        onDismiss = onDismiss,
        modifier = Modifier.testTag("account_switch_dialog"),
        maxHeight = maxHeight,
    ) {
        AppDialogHeader(
            title = title,
            closeContentDescription = stringResource(R.string.account_switch_close),
            onDismiss = onDismiss,
        )
        AppDialogCard(modifier = Modifier.weight(1f, fill = false)) {
            if (sessions.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.account_switch_empty),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    itemsIndexed(sessions, key = { _, session -> session.sessionId }) { index, session ->
                        val selected = session.sessionId == selectedSessionId
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clickable { onSelected(session.sessionId) }
                                .then(if (selected) Modifier.testTag("active_account_switch") else Modifier)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = accountAvatarModel(session),
                                contentDescription = null,
                                modifier = Modifier.size(42.dp).clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surface),
                                contentScale = ContentScale.Crop,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    session.displayName.ifBlank { session.username },
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "@${session.username} · ${session.instanceUrl.removePrefix("https://")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (selected) {
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = stringResource(R.string.account_switch_selected),
                                    modifier = Modifier.size(22.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        if (index < sessions.lastIndex) {
                            AppDialogItemDivider(startIndent = 70.dp, endIndent = 16.dp)
                        }
                    }
                }
            }
        }
    }
}
