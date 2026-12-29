package io.github.ponpokoo.mastodonclient.feature.status

import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.feature.common.CustomEmojiText
import io.github.ponpokoo.mastodonclient.core.preferences.TimelineDisplayPreferences
import io.github.ponpokoo.mastodonclient.feature.common.toShape
import io.github.ponpokoo.mastodonclient.feature.timeline.relativeTime

@Composable
internal fun StatusCardHeader(
    status: TimelineStatus,
    displayPreferences: TimelineDisplayPreferences,
    avatarSize: Dp,
    contentStart: Dp,
    headerEdgeShift: Dp,
    authorAvatarResource: Int?,
    showBoostAttribution: Boolean,
    onAuthorClick: ((String) -> Unit)?,
    onMore: (() -> Unit)?,
) {
    status.boostedBy?.takeIf { showBoostAttribution }?.let {
        Row(
            modifier = Modifier
                .padding(start = contentStart)
                .then(if (onAuthorClick == null) Modifier else Modifier.clickable { onAuthorClick(it.id) })
                .padding(bottom = 6.dp)
                .testTag("status_booster"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Outlined.Repeat,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(5.dp))
            CustomEmojiText(
                text = stringResource(R.string.post_boosted_by, it.displayName),
                emojis = it.customEmojis,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Row(verticalAlignment = Alignment.Top) {
        AsyncImage(
            model = authorAvatarResource ?: io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel(status.author.avatarUrl),
            contentDescription = stringResource(R.string.account_profile_image, status.author.displayName),
            modifier = Modifier.size(avatarSize).clip(displayPreferences.avatarIconShape.toShape())
                .testTag("status_author_avatar")
                .then(
                    if (onAuthorClick == null) Modifier else Modifier.clickable {
                        onAuthorClick(status.author.id)
                    },
                )
                .background(MaterialTheme.colorScheme.surface),
            contentScale = ContentScale.Crop,
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            CustomEmojiText(
                text = status.author.displayName,
                emojis = status.author.customEmojis,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "@${status.author.accountName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        val metaVisualHeight = 40.dp
        Row(
            modifier = Modifier.height(metaVisualHeight).offset(x = headerEdgeShift),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val (visibilityIcon, visibilityLabel) = statusVisibility(status.visibility)
            Icon(
                visibilityIcon,
                contentDescription = visibilityLabel,
                modifier = Modifier.size(14.4.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(3.dp))
            Text(
                relativeTime(status.createdAt),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        if (onMore != null) {
            // Keep the 48 dp touch target without pushing the header bottom past the name/avatar row.
            IconButton(
                onClick = onMore,
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val occupiedHeight = minOf(placeable.height, metaVisualHeight.roundToPx())
                        layout(placeable.width, occupiedHeight) {
                            placeable.placeRelative(0, (occupiedHeight - placeable.height) / 2)
                        }
                    }
                    .size(48.dp)
                    .offset(x = headerEdgeShift),
            ) {
                Icon(
                    Icons.Outlined.MoreVert,
                    contentDescription = stringResource(R.string.post_menu_title),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun statusVisibility(visibility: String): Pair<ImageVector, String> = when (visibility) {
    "unlisted" -> Icons.Outlined.Group to stringResource(R.string.post_visibility_unlisted)
    "private" -> Icons.Outlined.Lock to stringResource(R.string.post_visibility_followers_only)
    "direct" -> Icons.Outlined.AlternateEmail to stringResource(R.string.post_visibility_direct)
    else -> Icons.Outlined.Public to stringResource(R.string.post_visibility_public)
}
