package io.github.ponpokoo.mastodonclient.feature.status

import io.github.ponpokoo.mastodonclient.feature.common.resolve
import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import io.github.ponpokoo.mastodonclient.feature.common.StatusConfirmationAction
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.feature.common.CustomEmojiText
import io.github.ponpokoo.mastodonclient.feature.common.DestructiveConfirmButton



@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun StatusMenuDialog(
    status: TimelineStatus,
    isOwnStatus: Boolean,
    onDismiss: () -> Unit,
    onOpenBrowser: () -> Unit,
    onPin: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onAddToList: () -> Unit,
    onFollow: () -> Unit,
    onUnfollow: () -> Unit,
    onMute: () -> Unit,
    onBlock: () -> Unit,
    onReport: () -> Unit,
    moderation: io.github.ponpokoo.mastodonclient.feature.common.AccountModerationMenuState? = null,
    onRetryRelationship: () -> Unit = {},
    bodyVisible: Boolean = false,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val maxContentHeight = LocalWindowInfo.current.containerDpSize.height * 0.6f
    val relationship = moderation?.takeIf { it.accountId == status.author.id }?.relationship
    val relationshipReady = moderation != null && relationship != null && !moderation.loading && !moderation.busy
    val error = moderation?.takeIf { it.accountId == status.author.id && !it.loading && !it.busy }?.error
    val translationUi = LocalStatusTranslation.current
    val translation = translationUi.entryFor(status)
    val showOriginal = translation?.result != null && translation.showingTranslation
    val canTranslate = bodyVisible && translationUi.canTranslate(status)
    val showTranslationAction = canTranslate || bodyVisible && showOriginal
    if (!isOwnStatus && !relationshipReady && !showTranslationAction) {
        BackHandler { onDismiss() }
        if (error != null) {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(stringResource(R.string.post_menu_error)) },
                text = { Text(error.resolve()) },
                confirmButton = { TextButton(onClick = onRetryRelationship) { Text(stringResource(R.string.action_retry)) } },
                dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } },
            )
        }
        return
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .widthIn(max = 300.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = AlertDialogDefaults.containerColor,
            tonalElevation = AlertDialogDefaults.TonalElevation,
            shadowElevation = 6.dp,
        ) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CustomEmojiText(
                        status.author.displayName,
                        status.author.customEmojis,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.action_close),
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxContentHeight)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 6.dp),
                ) {
                    @Composable fun Action(
                        label: String,
                        icon: ImageVector,
                        destructive: Boolean = false,
                        enabled: Boolean = true,
                        action: () -> Unit,
                    ) {
                        val baseColor = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                        val color = if (enabled) baseColor else baseColor.copy(alpha = 0.38f)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = enabled, onClick = action)
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = color)
                            Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = color)
                        }
                    }
                    if (showTranslationAction) {
                        val source = translationLanguageName(status.language)
                        val translating = translation != null && translation.result == null
                        val label = when {
                            showOriginal -> stringResource(R.string.post_show_original)
                            translating -> stringResource(R.string.post_translating)
                            source != null -> stringResource(R.string.post_translate_from, source)
                            else -> stringResource(R.string.post_translate)
                        }
                        Action(label, Icons.Outlined.Language, enabled = !translating) {
                            if (showOriginal) translationUi.showOriginal(translation.key)
                            else translationUi.translate(status)
                            onDismiss()
                        }
                    }
                    Action(stringResource(R.string.post_copy_body), Icons.Outlined.ContentCopy) {
                        val plainText = androidx.core.text.HtmlCompat.fromHtml(
                            status.contentHtml,
                            androidx.core.text.HtmlCompat.FROM_HTML_MODE_LEGACY,
                        ).toString().trim()
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText(resources.getString(R.string.post_clipboard_label), plainText))
                        onDismiss()
                    }
                    if (isOwnStatus) {
                        Action(if (status.pinned) stringResource(R.string.post_unpin_profile) else stringResource(R.string.post_pin_profile), Icons.Outlined.PushPin, action = onPin)
                        Action(stringResource(R.string.action_open_in_browser), Icons.Outlined.Public, action = onOpenBrowser)
                        Action(stringResource(R.string.action_edit), Icons.Outlined.Edit, action = onEdit)
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        )
                        Action(stringResource(R.string.action_delete), Icons.Outlined.Delete, destructive = true, action = onDelete)
                    } else {
                        Action(stringResource(R.string.action_open_in_browser), Icons.Outlined.Public, action = onOpenBrowser)
                        Action(stringResource(R.string.post_add_to_list), Icons.Outlined.PlaylistAdd, action = onAddToList)
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        )
                        if (!relationshipReady && error != null) {
                            Text(
                                error.resolve(),
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            TextButton(
                                onClick = onRetryRelationship,
                                modifier = Modifier.padding(horizontal = 8.dp),
                            ) {
                                Text(stringResource(R.string.action_retry))
                            }
                        }
                        if (relationship != null) {
                            when {
                                relationship.following -> Action(stringResource(R.string.tag_unfollow_title), Icons.Outlined.PersonRemove,
                                    destructive = true, enabled = relationshipReady, action = onUnfollow)
                                relationship.requested -> Action(stringResource(R.string.account_follow_requested), Icons.Outlined.Schedule,
                                    enabled = false, action = {})
                                else -> Action(stringResource(R.string.account_follow), Icons.Outlined.PersonAdd,
                                    enabled = relationshipReady, action = onFollow)
                            }
                        }
                        Action(if (moderation?.relationship?.muting == true) stringResource(R.string.account_unmute) else stringResource(R.string.account_mute),
                            Icons.Outlined.VolumeOff, destructive = true,
                            enabled = moderation?.relationship != null && !moderation.loading && !moderation.busy, action = onMute)
                        Action(if (moderation?.relationship?.blocking == true) stringResource(R.string.account_unblock) else stringResource(R.string.account_block),
                            Icons.Outlined.Block, destructive = true,
                            enabled = moderation?.relationship != null && !moderation.loading && !moderation.busy, action = onBlock)
                        Action(stringResource(R.string.action_report), Icons.Outlined.Flag, destructive = true, action = onReport)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ConfirmStatusActionDialog(action: StatusConfirmationAction, status: TimelineStatus, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val (title, message) = when (action) {
        StatusConfirmationAction.Delete -> stringResource(R.string.post_delete_title) to stringResource(R.string.post_delete_confirmation)
        StatusConfirmationAction.Unfollow -> stringResource(R.string.tag_unfollow_title) to stringResource(R.string.account_unfollow_confirmation, status.author.displayName)
        StatusConfirmationAction.Unmute -> stringResource(R.string.account_unmute_title) to stringResource(R.string.account_unmute_confirmation, status.author.displayName)
        StatusConfirmationAction.Unblock -> stringResource(R.string.account_unblock_title) to stringResource(R.string.account_unblock_confirmation, status.author.displayName)
        StatusConfirmationAction.Mute -> stringResource(R.string.account_mute) to stringResource(R.string.account_mute_confirmation, status.author.displayName)
        StatusConfirmationAction.Block -> stringResource(R.string.account_block) to stringResource(R.string.account_block_confirmation, status.author.displayName)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            DestructiveConfirmButton(
                text = when (action) {
                    StatusConfirmationAction.Delete -> stringResource(R.string.action_delete)
                    StatusConfirmationAction.Unfollow -> stringResource(R.string.action_unset)
                    StatusConfirmationAction.Mute -> stringResource(R.string.account_mute_confirm)
                    StatusConfirmationAction.Unmute -> stringResource(R.string.action_unset)
                    StatusConfirmationAction.Block -> stringResource(R.string.account_block_confirm)
                    StatusConfirmationAction.Unblock -> stringResource(R.string.action_unset)
                },
                onClick = { onConfirm(); onDismiss() },
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
internal fun StatusReportDialog(status: TimelineStatus, onDismiss: () -> Unit, onSubmit: (String) -> Unit) {
    var comment by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.post_report_title, status.author.displayName)) },
        text = { OutlinedTextField(comment, { comment = it.take(1000) }, label = { Text(stringResource(R.string.report_reason)) }, minLines = 3) },
        confirmButton = { TextButton(enabled = comment.isNotBlank(), onClick = { onSubmit(comment) }) { Text(stringResource(R.string.action_send)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
