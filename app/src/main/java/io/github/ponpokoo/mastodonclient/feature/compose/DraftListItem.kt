package io.github.ponpokoo.mastodonclient.feature.compose

import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.ponpokoo.mastodonclient.core.preferences.ComposeDraft
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenu
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenuItem
import io.github.ponpokoo.mastodonclient.feature.common.currentDisplayLocale
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal val DraftContentInset = 20.dp
private val DraftMenuInset = 12.dp

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun DraftListItem(
    draft: ComposeDraft,
    session: AccountSession?,
    enabled: Boolean,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember(draft.key) { mutableStateOf(false) }
    val accountId = session?.let {
        "@${it.username}@${java.net.URI(it.instanceUrl).host}"
    } ?: stringResource(R.string.compose_draft_account_unavailable)
    val attachments = draft.attachmentUris.groupingBy { uri ->
        when (draft.attachmentMimeTypes[uri]?.substringBefore('/')) {
            "image" -> R.plurals.compose_draft_image_count
            "video" -> R.plurals.compose_draft_video_count
            "audio" -> R.plurals.compose_draft_audio_count
            else -> R.plurals.compose_draft_file_count
        }
    }.eachCount().map { (countRes, count) -> pluralStringResource(countRes, count, count) }
    val details = attachments + if (draft.pollOptions.isNotEmpty()) listOf(stringResource(R.string.compose_draft_has_poll)) else emptyList()
    val savedAt = Instant.ofEpochMilli(draft.updatedAtEpochMillis).atZone(ZoneId.systemDefault())
    val pattern = stringResource(if (savedAt.year == java.time.Year.now().value) {
        R.string.compose_draft_date_current_year
    } else {
        R.string.compose_draft_date_previous_year
    })
    Column(
        Modifier.fillMaxWidth().combinedClickable(enabled = enabled, onClick = onRestore, onLongClick = onDelete)
            .padding(start = DraftContentInset, end = DraftMenuInset, top = 8.dp, bottom = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Person, contentDescription = null)
                AsyncImage(io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel(session), contentDescription = null,
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Spacer(Modifier.width(10.dp))
            Text(accountId, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            Box {
                IconButton(onClick = { menuOpen = true }, enabled = enabled) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.compose_draft_menu))
                }
                AppDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    AppDropdownMenuItem(
                        label = stringResource(R.string.action_delete),
                        enabled = enabled,
                        destructive = true,
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        }
        Text(
            draft.text.ifBlank { draft.spoilerText.ifBlank {
                stringResource(
                    R.string.compose_draft_summary,
                    details.joinToString(stringResource(R.string.compose_draft_summary_separator))
                        .ifBlank { stringResource(R.string.compose_draft_no_text) },
                )
            } },
            Modifier.padding(top = 4.dp, bottom = 10.dp, end = DraftContentInset - DraftMenuInset),
            style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
        FlowRow(Modifier.fillMaxWidth().padding(end = DraftContentInset - DraftMenuInset),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val displayLocale = currentDisplayLocale()
            val formatter = remember(pattern, displayLocale) { DateTimeFormatter.ofPattern(pattern, displayLocale) }
            Text(savedAt.format(formatter),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (details.isNotEmpty()) Text(details.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
