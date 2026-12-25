package io.github.ponpokoo.mastodonclient.feature.notifications

import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenu
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenuItem
import io.github.ponpokoo.mastodonclient.feature.common.AppMenuDivider
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarIconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable
internal fun NotificationDisplaySettings(
    grouped: Boolean,
    onMenuVisibilityChanged: (Boolean) -> Unit = {},
    onOpenFollowRequests: (() -> Unit)? = null,
    onGroupedChange: (Boolean) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(expanded) { onMenuVisibilityChanged(expanded) }
    DisposableEffect(Unit) { onDispose { onMenuVisibilityChanged(false) } }
    Box {
        AppTopBarIconButton(onClick = { expanded = true }, modifier = Modifier.testTag("notification_display_settings")) {
            Icon(Icons.Outlined.Tune, contentDescription = stringResource(R.string.notifications_menu))
        }
        AppDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            Row(
                Modifier.widthIn(min = 260.dp).fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = grouped, role = Role.Switch, onValueChange = onGroupedChange)
                    .testTag("notification_group_toggle")
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.notifications_grouping), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = grouped, onCheckedChange = null, modifier = Modifier.padding(start = 16.dp))
            }
            Text(
                stringResource(R.string.notifications_grouping_shared),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (onOpenFollowRequests != null) {
                AppMenuDivider()
                AppDropdownMenuItem(
                    label = stringResource(R.string.notifications_follow_requests_title),
                    onClick = {
                        expanded = false
                        onOpenFollowRequests()
                    },
                    modifier = Modifier.testTag("notification_follow_requests_menu"),
                )
            }
        }
    }
}
