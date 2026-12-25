package io.github.ponpokoo.mastodonclient.feature.tag

import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenu
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenuItem
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarBackButton
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarHeight
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarIconButton
import io.github.ponpokoo.mastodonclient.feature.common.DestructiveConfirmButton
import io.github.ponpokoo.mastodonclient.feature.common.appTopBarColors
import io.github.ponpokoo.mastodonclient.feature.media.mediaContentInsets
import io.github.ponpokoo.mastodonclient.ui.theme.MainTopBarTitleStyle

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun HashtagHeader(
    name: String,
    fromTrend: Boolean,
    following: Boolean?,
    busy: Boolean,
    onBack: () -> Unit,
    onToggle: () -> Unit,
    onRetry: () -> Unit,
    scrolled: Boolean = false,
) {
    var menu by remember(name) { mutableStateOf(false) }
    var confirm by remember(name) { mutableStateOf(false) }
    val toggle = { if (following == true) confirm = true else onToggle() }
    TopAppBar(
        title = { Text("#$name", style = MainTopBarTitleStyle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        expandedHeight = AppTopBarHeight,
        colors = appTopBarColors(scrolled = scrolled),
        windowInsets = mediaContentInsets().only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
        navigationIcon = { AppTopBarBackButton(onClick = onBack) },
        actions = {
            if (fromTrend) TagSubscriptionButton(following == true, following != null && !busy,
                toggle, Modifier.testTag("tag_subscription"))
            else {
                AppTopBarIconButton(onClick = { menu = true }, modifier = Modifier.testTag("tag_menu")) {
                    Icon(Icons.Outlined.MoreVert, stringResource(R.string.tag_menu))
                }
                AppDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    AppDropdownMenuItem(
                        label = stringResource(
                            when (following) {
                                null -> R.string.tag_check_follow_state
                                true -> R.string.tag_unfollow
                                false -> R.string.tag_follow
                            },
                        ),
                        enabled = !busy,
                        onClick = {
                            menu = false
                            if (following == null) onRetry() else toggle()
                        },
                    )
                }
            }
        },
    )
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text(stringResource(R.string.tag_unfollow_title)) },
        text = { Text(stringResource(R.string.tag_unfollow_confirmation, name)) }, confirmButton = { DestructiveConfirmButton(stringResource(R.string.tag_unfollow_confirm), { confirm = false; onToggle() }) },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.action_cancel)) } })
}
