package io.github.ponpokoo.mastodonclient.feature.notifications

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.feature.common.ContentWarning
import io.github.ponpokoo.mastodonclient.feature.common.CustomEmojiText
import io.github.ponpokoo.mastodonclient.feature.common.FilterWarning
import io.github.ponpokoo.mastodonclient.feature.common.toShape
import io.github.ponpokoo.mastodonclient.feature.status.lineHeightSp
import io.github.ponpokoo.mastodonclient.feature.status.spValue

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NotificationStatusQuote(
    status: TimelineStatus,
    onStatusClick: (String) -> Unit,
    onMoreClick: (TimelineStatus, Boolean) -> Unit,
    preferences: io.github.ponpokoo.mastodonclient.core.preferences.TimelineDisplayPreferences,
) {
    if (status.filterDisplay.hidden) return
    var filterRevealed by androidx.compose.runtime.saveable.rememberSaveable(status.filterScope, status.statusId, status.filterDisplay.warnings) { androidx.compose.runtime.mutableStateOf(false) }
    val reading = io.github.ponpokoo.mastodonclient.feature.common.LocalReadingSettings.current
    var cwOverride by androidx.compose.runtime.saveable.rememberSaveable(reading.accountKey, status.filterScope, status.statusId, status.spoilerText) { androidx.compose.runtime.mutableStateOf<Boolean?>(null) }
    val cwRevealed = cwOverride ?: reading.preferences.expandSpoilers
    val visible = status.filterDisplay.warnings.isEmpty() || filterRevealed
    val plainContent = remember(status.contentHtml) {
        androidx.core.text.HtmlCompat.fromHtml(
            status.contentHtml,
            androidx.core.text.HtmlCompat.FROM_HTML_MODE_LEGACY,
        ).toString().trim()
    }
    Surface(
        onClick = { if (visible) onStatusClick(status.statusId) },
        modifier = Modifier.fillMaxWidth()
            .padding(start = NotificationAvatarStart, end = NotificationMargin, bottom = 10.dp)
            .testTag("notification_status_quote"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel(status.author.avatarUrl),
                    contentDescription = stringResource(R.string.account_profile_image, status.author.displayName),
                    modifier = Modifier.size(28.dp).clip(preferences.avatarIconShape.toShape())
                        .testTag("notification_status_author_avatar"),
                    contentScale = ContentScale.Crop,
                )
                Spacer(Modifier.width(8.dp))
                CustomEmojiText(
                    text = status.author.displayName,
                    emojis = status.author.customEmojis,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                IconButton(
                    onClick = { onMoreClick(status, false) },
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        Icons.Outlined.MoreVert,
                        contentDescription = stringResource(R.string.post_menu_title),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.height(3.dp))
            if (status.filterDisplay.warnings.isNotEmpty()) FilterWarning(
                status.filterDisplay.warnings, filterRevealed, { filterRevealed = !filterRevealed },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = preferences.fontSize.spValue(),
                    lineHeight = preferences.lineHeightSp().sp,
                ),
                nested = true,
            )
            if (!visible) return@Column
            val quoteBody: @Composable () -> Unit = {
                CustomEmojiText(
                    text = plainContent,
                    emojis = status.customEmojis,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = preferences.fontSize.spValue(),
                        lineHeight = preferences.lineHeightSp().sp,
                    ),
                )
                if (status.mediaAttachments.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.padding(top = 6.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Image,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                pluralStringResource(R.plurals.notifications_attachment_count, status.mediaAttachments.size, status.mediaAttachments.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (status.spoilerText.isNotBlank()) {
                ContentWarning(
                    expanded = cwRevealed,
                    onToggle = { cwOverride = !cwRevealed },
                    nested = true,
                ) {
                    CustomEmojiText(
                        text = status.spoilerText,
                        emojis = status.customEmojis,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = preferences.fontSize.spValue(),
                            lineHeight = preferences.lineHeightSp().sp,
                        ),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                val motionScheme = MaterialTheme.motionScheme
                AnimatedVisibility(
                    visible = cwRevealed,
                    enter = expandVertically(
                        animationSpec = motionScheme.fastSpatialSpec(),
                        expandFrom = Alignment.Top,
                    ) + fadeIn(animationSpec = motionScheme.fastEffectsSpec()),
                    exit = shrinkVertically(
                        animationSpec = motionScheme.fastSpatialSpec(),
                        shrinkTowards = Alignment.Top,
                    ) + fadeOut(animationSpec = motionScheme.fastEffectsSpec()),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        quoteBody()
                    }
                }
            } else {
                quoteBody()
            }
        }
    }
}
