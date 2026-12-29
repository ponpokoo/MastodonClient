package io.github.ponpokoo.mastodonclient.feature.notifications

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.AvatarIconShape
import io.github.ponpokoo.mastodonclient.domain.model.TimelineNotification
import io.github.ponpokoo.mastodonclient.feature.common.CustomEmojiText
import io.github.ponpokoo.mastodonclient.feature.common.rememberEmojiInlineContent
import io.github.ponpokoo.mastodonclient.feature.common.replaceCustomEmojiShortcodes
import io.github.ponpokoo.mastodonclient.feature.common.toShape
import io.github.ponpokoo.mastodonclient.feature.timeline.relativeTime
import io.github.ponpokoo.mastodonclient.ui.theme.FavouriteIconColor

internal val NotificationMargin = 16.dp
internal val NotificationTypeStart = 11.dp
private val NotificationTypeSize = 22.dp
internal val NotificationTypeGap = 11.dp
private val NotificationAvatarSize = 34.dp
private val NotificationAvatarGap = 8.dp
internal val NotificationAvatarStart = NotificationTypeStart + NotificationTypeSize + NotificationTypeGap
internal val NotificationNameStart = NotificationAvatarStart + NotificationAvatarSize + NotificationAvatarGap

@Composable
internal fun GroupedNotificationHeader(
    row: NotificationDisplayRow,
    onAccountClick: (String) -> Unit,
    avatarIconShape: AvatarIconShape,
) {
    val notification = row.latest
    val representative = row.accounts.first()
    val (icon, action) = when {
        notification.isEmojiReaction -> Icons.Filled.AutoAwesome to stringResource(R.string.notifications_action_reacted)
        notification.type == "reblog" -> Icons.Filled.Repeat to stringResource(R.string.notifications_action_boosted)
        else -> Icons.Filled.Star to stringResource(R.string.notifications_action_favourited)
    }
    Row(
        Modifier.fillMaxWidth()
            .padding(start = NotificationTypeStart, end = NotificationMargin, top = 2.dp, bottom = 2.dp),
    ) {
        Box(
            modifier = Modifier.width(NotificationTypeSize).height(40.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (notification.isEmojiReaction) NotificationReactionIcon(notification)
            else NotificationTypeIcon(icon, action, notification.type)
        }
        Spacer(Modifier.width(NotificationTypeGap))
        Column(Modifier.weight(1f)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    row.accounts.take(5).forEach { account ->
                        Box(
                            modifier = Modifier
                                .width(NotificationAvatarSize + NotificationAvatarGap)
                                .height(40.dp)
                                .clickable(role = Role.Button) { onAccountClick(account.id) },
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            AsyncImage(
                                model = io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel(account.avatarUrl),
                                contentDescription = stringResource(R.string.account_open_profile, account.displayName),
                                modifier = Modifier.size(NotificationAvatarSize).clip(avatarIconShape.toShape())
                                    .testTag("notification_actor_avatar"),
                                contentScale = ContentScale.Crop,
                            )
                        }
                    }
                }
                Text(
                    relativeTime(notification.createdAt, calendarDates = false),
                    modifier = Modifier.padding(top = 10.dp).testTag("notification_group_time"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val otherCount = row.accounts.size - 1
            val otherAccounts = if (otherCount > 0) {
                pluralStringResource(R.plurals.notifications_group_other_accounts, otherCount, otherCount)
            } else ""
            val actionDescription = stringResource(R.string.notifications_group_action, action)
            val summary = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(representative.displayName) }
                append(otherAccounts)
                append(actionDescription)
            }
            Text(
                text = replaceCustomEmojiShortcodes(summary, representative.customEmojis),
                inlineContent = rememberEmojiInlineContent(summary.text, representative.customEmojis),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.testTag("notification_group_summary"),
            )
        }
    }
}

@Composable
internal fun NotificationHeader(
    notification: TimelineNotification,
    onAccountClick: (String) -> Unit,
    avatarIconShape: AvatarIconShape,
) {
    if (notification.type == "follow") {
        FollowNotificationHeader(notification, onAccountClick, avatarIconShape)
        return
    }
    val (icon, action) = when (notification.type) {
        "mention" -> Icons.AutoMirrored.Filled.Reply to stringResource(R.string.action_reply)
        "reply" -> Icons.AutoMirrored.Filled.Reply to stringResource(R.string.notifications_action_replied)
        "reblog" -> Icons.Filled.Repeat to stringResource(R.string.notifications_action_boosted)
        "favourite" -> Icons.Filled.Star to stringResource(R.string.notifications_action_favourited)
        "follow" -> Icons.Filled.PersonAdd to stringResource(R.string.notifications_action_followed)
        "follow_request" -> Icons.Filled.HowToReg to stringResource(R.string.notifications_action_requested_follow)
        "poll" -> Icons.Filled.Poll to stringResource(R.string.notification_title_poll)
        "status" -> Icons.Filled.Campaign to stringResource(R.string.notifications_action_new_post)
        "update" -> Icons.Filled.Edit to stringResource(R.string.notifications_action_edited)
        "emoji_reaction", "pleroma:emoji_reaction", "reaction" -> Icons.Filled.AutoAwesome to stringResource(R.string.notifications_action_reacted)
        else -> Icons.Filled.Notifications to stringResource(R.string.navigation_notifications)
    }
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onAccountClick(notification.account.id) }
            .padding(start = NotificationTypeStart, end = NotificationMargin, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (notification.isEmojiReaction) {
            NotificationReactionIcon(notification)
        } else {
            NotificationTypeIcon(icon, action, notification.type)
        }
        Spacer(Modifier.width(NotificationTypeGap))
        AsyncImage(
            model = io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel(notification.account.avatarUrl),
            contentDescription = null,
            modifier = Modifier.size(NotificationAvatarSize).clip(avatarIconShape.toShape())
                .testTag("notification_actor_avatar"),
            contentScale = ContentScale.Crop,
        )
        Spacer(Modifier.width(NotificationAvatarGap))
        Column {
            CustomEmojiText(
                notification.account.displayName,
                notification.account.customEmojis,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "@${notification.account.accountName} · $action",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val FOLLOW_NAME_PLACEHOLDER = "\u0000"

private fun followNotificationSummary(template: String, displayName: String) = buildAnnotatedString {
    val index = template.indexOf(FOLLOW_NAME_PLACEHOLDER)
    if (index < 0) {
        append(template)
        return@buildAnnotatedString
    }
    append(template.substring(0, index))
    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(displayName) }
    append(template.substring(index + FOLLOW_NAME_PLACEHOLDER.length))
}

@Composable
private fun FollowNotificationHeader(
    notification: TimelineNotification,
    onAccountClick: (String) -> Unit,
    avatarIconShape: AvatarIconShape,
) {
    val action = stringResource(R.string.notifications_action_followed)
    val summary = followNotificationSummary(
        template = stringResource(R.string.notification_title_follow, FOLLOW_NAME_PLACEHOLDER),
        displayName = notification.account.displayName,
    )
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onAccountClick(notification.account.id) }
            .padding(start = NotificationTypeStart, end = NotificationMargin, top = 16.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NotificationTypeIcon(Icons.Filled.PersonAdd, action, notification.type)
        Spacer(Modifier.width(NotificationTypeGap))
        AsyncImage(
            model = io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel(notification.account.avatarUrl),
            contentDescription = null,
            modifier = Modifier.size(NotificationAvatarSize).clip(avatarIconShape.toShape())
                .testTag("notification_actor_avatar"),
            contentScale = ContentScale.Crop,
        )
        Spacer(Modifier.width(NotificationAvatarGap))
        Column(Modifier.weight(1f)) {
            Text(
                text = replaceCustomEmojiShortcodes(summary, notification.account.customEmojis),
                inlineContent = rememberEmojiInlineContent(summary.text, notification.account.customEmojis),
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "@${notification.account.accountName}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun NotificationTypeIcon(icon: ImageVector, action: String, type: String) {
    val tint = when (type) {
        "mention", "reply" -> Color(0xFF2686C4)
        "favourite" -> FavouriteIconColor
        else -> MaterialTheme.colorScheme.primary
    }
    Icon(
        imageVector = icon,
        contentDescription = action,
        modifier = Modifier.size(NotificationTypeSize).testTag("notification_type_icon"),
        tint = tint,
    )
}

@Composable
private fun NotificationReactionIcon(notification: TimelineNotification) {
    val reaction = notification.matchingReaction
    val imageUrl = reaction?.imageUrl
    var imageLoadFailed by remember(imageUrl) { mutableStateOf(false) }
    when {
        reaction == null || imageLoadFailed || imageUrl == null && reaction.name.all { it.code < 128 } ->
            NotificationTypeIcon(Icons.Filled.AutoAwesome, stringResource(R.string.post_reaction), notification.type)
        imageUrl != null -> AsyncImage(
            model = imageUrl,
            contentDescription = stringResource(R.string.notifications_reaction_description, reaction.name),
            onError = { imageLoadFailed = true },
            modifier = Modifier.size(NotificationTypeSize).testTag("notification_type_icon"),
            contentScale = ContentScale.Fit,
        )
        else -> Box(
            Modifier.size(NotificationTypeSize).testTag("notification_type_icon"),
            contentAlignment = Alignment.Center,
        ) {
            Text(reaction.name, fontSize = 16.sp, lineHeight = 20.sp, maxLines = 1)
        }
    }
}
