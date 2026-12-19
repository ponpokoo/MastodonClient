package io.github.ponpokoo.mastodonclient.feature.compose

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.DraftAttachment
import io.github.ponpokoo.mastodonclient.domain.model.MediaTransferState
import io.github.ponpokoo.mastodonclient.feature.common.resolve
import java.io.File

@Composable
internal fun ComposerAttachments(
    state: ComposePostUiState,
    onRetry: (String) -> Unit,
    onRemove: (String) -> Unit,
    onEditAlt: (DraftAttachment) -> Unit,
    onSensitiveChange: (Boolean) -> Unit,
) {
    val mediaSensitive = state.sensitive || state.spoilerText.isNotBlank()
    val canChangeMediaSensitivity = state.spoilerText.isBlank() && !state.isLoading &&
        !state.isPosting && !state.isSavingDraft && !state.isImportingMedia
    Text(
        pluralStringResource(R.plurals.compose_attachment_count, state.attachments.size, state.attachments.size),
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    state.attachments.chunked(2).forEach { rowAttachments ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            rowAttachments.forEach { attachment ->
                ComposerAttachmentTile(
                    attachment = attachment,
                    modifier = Modifier.weight(1f),
                    enabled = !state.isPosting && !state.isSavingDraft && !state.isLoading,
                    onRetry = { onRetry(attachment.uri) },
                    onRemove = { onRemove(attachment.uri) },
                    onEditAlt = { onEditAlt(attachment) },
                )
            }
            if (rowAttachments.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .toggleable(
                    value = mediaSensitive,
                    enabled = canChangeMediaSensitivity,
                    role = Role.Switch,
                    onValueChange = onSensitiveChange,
                )
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .testTag("compose_media_sensitive"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.compose_sensitive_media))
                if (state.spoilerText.isNotBlank()) {
                    Text(
                        stringResource(R.string.compose_sensitive_automatic),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Switch(
                checked = mediaSensitive,
                onCheckedChange = null,
                enabled = canChangeMediaSensitivity,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ComposerAttachmentTile(
    attachment: DraftAttachment,
    modifier: Modifier = Modifier,
    enabled: Boolean,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onEditAlt: () -> Unit,
) {
    var showDetails by remember(attachment.uri) { mutableStateOf(false) }
    if (showDetails) AlertDialog(
        onDismissRequest = { showDetails = false },
        title = { Text(stringResource(R.string.compose_media_error_details_title)) },
        text = { Text(attachment.errorDetail ?: attachment.failure?.displayMessage()?.resolve().orEmpty()) },
        confirmButton = { TextButton(onClick = { showDetails = false }) { Text(stringResource(R.string.action_close)) } },
    )
    val context = LocalContext.current
    val bytes = remember(attachment.uri) { attachment.uri.toUri().path?.let(::File)?.length() ?: 0L }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(8.dp)) {
            Box {
                if (attachment.mimeType.startsWith("audio/")) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1.35f).clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.AudioFile, contentDescription = stringResource(R.string.compose_attachment_audio), modifier = Modifier.size(48.dp))
                    }
                } else {
                    AsyncImage(
                        model = attachment.uri,
                        contentDescription = attachment.description.ifBlank { stringResource(R.string.compose_attachment_media) },
                        modifier = Modifier.fillMaxWidth().aspectRatio(1.35f).clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop,
                    )
                }
                IconButton(
                    onClick = onRemove,
                    enabled = enabled,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
                        .background(Color.Black.copy(alpha = 0.65f), CircleShape),
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.compose_remove_attachment), tint = Color.White)
                }
            }
            Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when (attachment.transferState) {
                    MediaTransferState.Waiting -> Text(stringResource(R.string.compose_media_waiting), style = MaterialTheme.typography.labelSmall)
                    MediaTransferState.Uploading -> {
                        val progress = attachment.progress
                        if (progress == null) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                        else LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        Text(if (progress != null && progress >= 1f) stringResource(R.string.compose_media_sent_waiting)
                            else stringResource(R.string.compose_media_sending, progress?.let { "${(it * 100).toInt()}%" }.orEmpty()),
                            style = MaterialTheme.typography.labelSmall)
                    }
                    MediaTransferState.Processing, MediaTransferState.UpdatingAlt -> {
                        LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                        Text(if (attachment.transferState == MediaTransferState.UpdatingAlt) stringResource(R.string.compose_media_updating_alt) else stringResource(R.string.compose_media_processing_on_server),
                            style = MaterialTheme.typography.labelSmall)
                    }
                    MediaTransferState.Failed, MediaTransferState.CheckAgain -> {
                        Text(stringResource(R.string.compose_media_problem_warning, attachment.failure?.displayMessage()?.resolve().orEmpty()), color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall)
                        Row {
                            TextButton(onClick = onRetry, enabled = enabled) {
                                Text(if (attachment.transferState == MediaTransferState.CheckAgain) stringResource(R.string.action_check_again) else stringResource(R.string.action_retry))
                            }
                            if (attachment.errorDetail != null) TextButton(onClick = { showDetails = true }) { Text(stringResource(R.string.action_details)) }
                        }
                    }
                    MediaTransferState.Ready -> Unit
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        attachment.fileName + if (bytes > 0L) " · ${Formatter.formatShortFileSize(context, bytes)}" else "",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Text(
                        attachment.description.takeIf(String::isNotBlank)?.let { stringResource(R.string.compose_media_alt_value, it) } ?: stringResource(R.string.compose_media_alt_empty),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onEditAlt, enabled = enabled, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = if (attachment.description.isBlank()) stringResource(R.string.compose_media_add_alt) else stringResource(R.string.compose_media_edit_alt),
                    )
                }
            }
        }
    }
}
