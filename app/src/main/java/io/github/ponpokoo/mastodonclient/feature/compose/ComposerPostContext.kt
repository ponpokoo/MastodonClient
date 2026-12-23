package io.github.ponpokoo.mastodonclient.feature.compose

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.text.HtmlCompat
import coil3.compose.AsyncImage
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.PostVisibility
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownChevron
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenu
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenuItem
import io.github.ponpokoo.mastodonclient.feature.common.AppMenuDivider
import io.github.ponpokoo.mastodonclient.feature.common.toShape

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ComposerPostContext(
    state: ComposePostUiState,
    visibilityMenuOpen: Boolean,
    onClearReply: () -> Unit,
    onClearQuote: () -> Unit,
    onOpenAccountDialog: () -> Unit,
    onVisibilityMenuOpenChange: (Boolean) -> Unit,
    onVisibilitySelected: (PostVisibility) -> Unit,
) {
    val avatarShape = state.preferences.timelineDisplay.avatarIconShape.toShape()
    if (state.replyToId != null) {
        ComposeReferencePreview(
            status = state.replyToStatus,
            title = if (state.replyTargetFailed) {
                stringResource(R.string.compose_reference_fetch_failed)
            } else {
                state.replyToStatus?.author?.let { stringResource(R.string.compose_replying_to, it.displayName, it.accountName) }
                    ?: stringResource(R.string.compose_reply_source)
            },
            isError = state.replyTargetFailed,
            removeLabel = stringResource(R.string.compose_remove_reply),
            avatarShape = avatarShape,
            enabled = !state.isPosting && !state.isSavingDraft,
            onRemove = onClearReply,
        )
    }
    if (state.quoteStatusId != null) {
        ComposeReferencePreview(
            status = state.quoteToStatus,
            title = state.quoteToStatus?.author?.let {
                if (state.quotingNative) stringResource(R.string.compose_quoting_post, it.displayName) else stringResource(R.string.compose_quoting_post_url, it.displayName)
            } ?: stringResource(R.string.compose_quote_source),
            removeLabel = stringResource(R.string.compose_remove_quote),
            avatarShape = avatarShape,
            enabled = !state.isPosting && !state.isSavingDraft,
            onRemove = onClearQuote,
        )
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
    ) {
        val session = state.selectedSession
        Surface(
            onClick = onOpenAccountDialog,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("compose_account_switcher"),
            shape = RoundedCornerShape(12.dp),
            color = Color.Transparent,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel(session),
                    contentDescription = null,
                    modifier = Modifier.size(36.dp).clip(avatarShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentScale = ContentScale.Crop,
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = session?.displayName?.ifBlank { session.username }.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = session?.let { "@${it.username} · ${it.instanceUrl.removePrefix("https://")}" }.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(6.dp))
                Icon(
                    Icons.Outlined.ExpandMore,
                    contentDescription = stringResource(R.string.compose_change_account),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box {
            val visibilityMenuExpanded = state.isVisibilityInitialized && visibilityMenuOpen
            val restricted = state.visibility == PostVisibility.FollowersOnly || state.visibility == PostVisibility.Direct
            val visibilityInteractionSource = remember { MutableInteractionSource() }
            val visibilityPressed by visibilityInteractionSource.collectIsPressedAsState()
            val visibilityCorner by animateDpAsState(
                targetValue = if (visibilityPressed) 10.dp else 15.dp,
                animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                label = "composeVisibilityCorner",
            )
            val visibilityShape = RoundedCornerShape(visibilityCorner)
            val visibilityContentColor by animateColorAsState(
                targetValue = if (restricted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                label = "composeVisibilityContent",
            )
            val visibilityBorderColor by animateColorAsState(
                targetValue = if (restricted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                label = "composeVisibilityBorder",
            )
            val visibilityContainerColor by animateColorAsState(
                targetValue = if (restricted) MaterialTheme.colorScheme.primary.copy(alpha = 0.07f) else Color.Transparent,
                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                label = "composeVisibilityContainer",
            )
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(min = 48.dp)
                    .testTag("compose_visibility")
                    .alpha(if (state.isVisibilityInitialized) 1f else 0f)
                    .then(
                        if (state.isVisibilityInitialized) {
                            Modifier.clickable(
                                interactionSource = visibilityInteractionSource,
                                indication = null,
                                role = Role.Button,
                                onClick = { onVisibilityMenuOpenChange(true) },
                            )
                        } else {
                            Modifier.clearAndSetSemantics {}
                        },
                    ),
                contentAlignment = Alignment.CenterStart,
            ) {
                Surface(
                    shape = visibilityShape,
                    color = visibilityContainerColor,
                    contentColor = visibilityContentColor,
                    border = BorderStroke(1.dp, visibilityBorderColor),
                    modifier = Modifier
                        .heightIn(min = 30.dp)
                        .clip(visibilityShape)
                        .indication(visibilityInteractionSource, ripple()),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(state.visibility.icon(), contentDescription = null, modifier = Modifier.size(14.5.dp))
                        Spacer(Modifier.width(4.5.dp))
                        Text(
                            text = state.visibility.label(),
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp),
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(2.dp))
                        AppDropdownChevron(
                            expanded = visibilityMenuExpanded,
                            size = 14.5.dp,
                        )
                    }
                }
            }
            AppDropdownMenu(
                expanded = visibilityMenuExpanded,
                onDismissRequest = { onVisibilityMenuOpenChange(false) },
            ) {
                PostVisibility.entries.forEachIndexed { index, visibility ->
                    if (index > 0) AppMenuDivider()
                    AppDropdownMenuItem(
                        label = visibility.label(),
                        leadingIcon = { Icon(visibility.icon(), contentDescription = null, Modifier.size(18.dp)) },
                        isSelected = visibility == state.visibility,
                        onClick = { onVisibilitySelected(visibility) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ComposeReferencePreview(
    status: TimelineStatus?,
    title: String,
    removeLabel: String,
    avatarShape: androidx.compose.ui.graphics.Shape,
    enabled: Boolean,
    onRemove: () -> Unit,
    isError: Boolean = false,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            status?.let {
                AsyncImage(
                    model = io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel(it.author.avatarUrl),
                    contentDescription = stringResource(R.string.account_avatar_description, it.author.displayName),
                    modifier = Modifier.size(38.dp).clip(avatarShape),
                    contentScale = ContentScale.Crop,
                )
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f).then(if (status == null) Modifier.align(Alignment.CenterVertically) else Modifier)) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isError) MaterialTheme.colorScheme.error else Color.Unspecified,
                )
                status?.let {
                    val previewText = remember(it.contentHtml) {
                        HtmlCompat.fromHtml(it.contentHtml, HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim()
                    }
                    Text(
                        previewText,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onRemove, enabled = enabled) {
                Icon(Icons.Outlined.Close, contentDescription = removeLabel)
            }
        }
    }
}

@Composable
private fun PostVisibility.label() = when (this) {
    PostVisibility.Public -> stringResource(R.string.post_visibility_public)
    PostVisibility.Unlisted -> stringResource(R.string.post_visibility_unlisted)
    PostVisibility.FollowersOnly -> stringResource(R.string.post_visibility_followers_only)
    PostVisibility.Direct -> stringResource(R.string.post_visibility_direct)
}

private fun PostVisibility.icon(): ImageVector = when (this) {
    PostVisibility.Public -> Icons.Outlined.Public
    PostVisibility.Unlisted -> Icons.Outlined.Group
    PostVisibility.FollowersOnly -> Icons.Outlined.Lock
    PostVisibility.Direct -> Icons.Outlined.AlternateEmail
}
