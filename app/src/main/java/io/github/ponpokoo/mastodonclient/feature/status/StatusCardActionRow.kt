package io.github.ponpokoo.mastodonclient.feature.status

import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import io.github.ponpokoo.mastodonclient.domain.model.QuoteMode
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Bookmark
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenu
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.core.preferences.TimelineDisplayPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.ActionIconSize
import io.github.ponpokoo.mastodonclient.core.preferences.StatusAction
import java.util.Locale
import io.github.ponpokoo.mastodonclient.ui.theme.FavouriteIconColor

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StatusActionRow(
    status: TimelineStatus,
    onReply: (() -> Unit)?,
    onBoost: (() -> Unit)?,
    onQuote: ((QuoteMode) -> Unit)?,
    onFavourite: (() -> Unit)?,
    onFavouriteLongClick: (() -> Unit)? = null,
    onReaction: (() -> Unit)?,
    onShare: () -> Unit,
    onBookmark: (() -> Unit)?,
    preferences: TimelineDisplayPreferences = TimelineDisplayPreferences(),
) {
    var boostMenuExpanded by remember(status.statusId) { mutableStateOf(false) }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        preferences.actionOrder.filterNot { it in preferences.hiddenActions }.forEach { action ->
            when (action) {
                StatusAction.Reply -> StatusActionButton(Icons.AutoMirrored.Filled.Reply, stringResource(R.string.action_reply), status.repliesCount, preferences, onReply)
                StatusAction.Boost -> {
                    val canBoost = status.visibility.lowercase() !in setOf("private", "direct", "followers", "followers_only")
                    Box {
                        StatusActionButton(
                            icon = if (status.reblogged) BoldRepeatIcon else Icons.Outlined.Repeat,
                            label = when {
                                !canBoost -> stringResource(R.string.post_boost_visibility_blocked)
                                onQuote != null -> stringResource(R.string.post_boost_quote_hint)
                                else -> stringResource(R.string.post_boost)
                            },
                            count = status.boostsCount,
                            preferences = preferences,
                            onClick = onBoost,
                            onLongClick = onQuote?.let { { boostMenuExpanded = true } },
                            enabled = canBoost,
                            crossedOut = !canBoost,
                            active = status.reblogged,
                            activeTint = if (status.reblogged) MaterialTheme.colorScheme.primary else null,
                            activeContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            stateDescription = if (status.reblogged) stringResource(R.string.post_boost_active) else null,
                        )
                        AppDropdownMenu(
                            expanded = boostMenuExpanded && onQuote != null,
                            onDismissRequest = { boostMenuExpanded = false },
                        ) {
                            AppDropdownMenuItem(
                                label = stringResource(if (status.reblogged) R.string.post_boost_disable else R.string.post_boost),
                                enabled = onBoost != null,
                                onClick = {
                                    boostMenuExpanded = false
                                    onBoost?.invoke()
                                },
                            )
                            if (status.quoteApproval != null) {
                                AppDropdownMenuItem(
                                    label = stringResource(
                                        if (status.quoteApproval == "manual") R.string.post_quote_with_approval
                                        else R.string.action_quote,
                                    ),
                                    enabled = onQuote != null && status.quoteApproval in setOf("automatic", "manual"),
                                    onClick = {
                                        boostMenuExpanded = false
                                        onQuote?.invoke(QuoteMode.Native)
                                    },
                                )
                            }
                            AppDropdownMenuItem(
                                label = stringResource(R.string.post_quote_with_link),
                                enabled = onQuote != null && status.url != null,
                                onClick = {
                                    boostMenuExpanded = false
                                    onQuote?.invoke(QuoteMode.Link)
                                },
                            )
                        }
                    }
                }
                StatusAction.Favourite -> StatusActionButton(
                    if (status.favourited) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    if (onFavouriteLongClick == null) stringResource(R.string.post_favourite) else stringResource(R.string.post_favourite_list_hint),
                    status.favouritesCount,
                    preferences,
                    onFavourite,
                    onLongClick = onFavouriteLongClick,
                    active = status.favourited,
                    activeTint = if (status.favourited) FavouriteIconColor else null,
                    activeContainerColor = FavouriteIconColor.copy(alpha = 0.16f),
                    stateDescription = if (status.favourited) stringResource(R.string.post_favourite_active) else null,
                )
                StatusAction.Reaction -> if (onReaction != null && io.github.ponpokoo.mastodonclient.feature.common.LocalServerCapabilities.current.supportsReactionActions) {
                    StatusActionButton(Icons.Outlined.SentimentSatisfiedAlt, stringResource(R.string.post_reaction), null, preferences, onReaction)
                }
                StatusAction.Share -> StatusActionButton(Icons.Outlined.Share, stringResource(R.string.action_share), null, preferences, onShare)
                StatusAction.Bookmark -> StatusActionButton(
                    if (status.bookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    stringResource(R.string.post_bookmark), null, preferences, onBookmark,
                    active = status.bookmarked,
                    activeTint = if (status.bookmarked) MaterialTheme.colorScheme.primary else null,
                    activeContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    stateDescription = if (status.bookmarked) stringResource(R.string.post_bookmark_active) else null,
                )
            }
        }
    }
}

private val BoldRepeatIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "BoldRepeat",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(7f, 5f)
            horizontalLineTo(16.5f)
            verticalLineTo(2.25f)
            lineTo(21.75f, 6.75f)
            lineTo(16.5f, 11.25f)
            verticalLineTo(8.25f)
            horizontalLineTo(7f)
            curveTo(5.9f, 8.25f, 5.25f, 8.95f, 5.25f, 10f)
            verticalLineTo(12.5f)
            horizontalLineTo(2.25f)
            verticalLineTo(10f)
            curveTo(2.25f, 7.2f, 4.45f, 5f, 7f, 5f)
            close()

            moveTo(17f, 19f)
            horizontalLineTo(7.5f)
            verticalLineTo(21.75f)
            lineTo(2.25f, 17.25f)
            lineTo(7.5f, 12.75f)
            verticalLineTo(15.75f)
            horizontalLineTo(17f)
            curveTo(18.1f, 15.75f, 18.75f, 15.05f, 18.75f, 14f)
            verticalLineTo(11.5f)
            horizontalLineTo(21.75f)
            verticalLineTo(14f)
            curveTo(21.75f, 16.8f, 19.55f, 19f, 17f, 19f)
            close()
        }
    }.build()
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StatusActionButton(
    icon: ImageVector,
    label: String,
    count: Long?,
    preferences: TimelineDisplayPreferences,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    crossedOut: Boolean = false,
    active: Boolean = false,
    activeTint: Color? = null,
    activeContainerColor: Color? = null,
    stateDescription: String? = null,
) {
    val interactionEnabled = enabled && (onClick != null || onLongClick != null)
    val iconSize = when (preferences.actionIconSize) {
        ActionIconSize.Small -> 18.dp
        ActionIconSize.Standard -> 21.dp
        ActionIconSize.Large -> 24.dp
    }
    val (countFontSize, countLineHeight) = when (preferences.actionIconSize) {
        ActionIconSize.Small -> 12.sp to 16.sp
        ActionIconSize.Standard -> 13.sp to 18.sp
        ActionIconSize.Large -> 14.sp to 20.sp
    }
    val displayedCount = count?.takeIf { preferences.showCounts && it > 0 }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val motionScheme = MaterialTheme.motionScheme
    val pillCorner by animateDpAsState(
        targetValue = when {
            interactionEnabled && pressed -> 7.dp
            interactionEnabled && active -> 10.dp
            else -> 14.dp
        },
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "statusActionCorner",
    )
    val pillScale by animateFloatAsState(
        targetValue = if (interactionEnabled && pressed) 0.92f else 1f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "statusActionScale",
    )
    val baseActiveContainer = activeContainerColor ?: MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
    val pillColor by animateColorAsState(
        targetValue = when {
            interactionEnabled && active && pressed -> baseActiveContainer.copy(alpha = (baseActiveContainer.alpha + 0.16f).coerceAtMost(1f))
            interactionEnabled && active -> baseActiveContainer
            interactionEnabled && pressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
            else -> Color.Transparent
        },
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "statusActionContainer",
    )
    @OptIn(ExperimentalFoundationApi::class)
    Box(
        modifier = Modifier.widthIn(min = 48.dp).heightIn(min = 48.dp)
            .semantics { if (stateDescription != null) this.stateDescription = stateDescription }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = interactionEnabled,
                role = Role.Button,
                onClick = { onClick?.invoke() },
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        @Composable fun ButtonIcon() {
            val tint = if (interactionEnabled && activeTint != null) activeTint
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (interactionEnabled) 0.68f else 0.35f)
            Box(Modifier.size(iconSize), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, modifier = Modifier.matchParentSize(), tint = tint)
                if (crossedOut) {
                    Canvas(Modifier.matchParentSize()) {
                        drawLine(
                            color = tint,
                            start = androidx.compose.ui.geometry.Offset(size.width * 0.1f, size.height * 0.1f),
                            end = androidx.compose.ui.geometry.Offset(size.width * 0.9f, size.height * 0.9f),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = pillScale
                    scaleY = pillScale
                }
                .heightIn(min = iconSize + 6.dp)
                .background(color = pillColor, shape = RoundedCornerShape(pillCorner))
                .padding(horizontal = if (displayedCount != null) 6.dp else 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ButtonIcon()
            if (displayedCount != null) {
                Spacer(Modifier.width(3.dp))
                Text(
                    compactCount(displayedCount),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = countFontSize,
                        lineHeight = countLineHeight,
                        fontFeatureSettings = "tnum",
                    ),
                    fontWeight = if (interactionEnabled && active) FontWeight.SemiBold else MaterialTheme.typography.labelMedium.fontWeight,
                    color = if (interactionEnabled && active && activeTint != null) activeTint
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun compactCount(count: Long): String = when {
    count < 1_000 -> count.toString()
    count < 1_000_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0).replace(".0K", "K")
    else -> String.format(Locale.US, "%.1fM", count / 1_000_000.0).replace(".0M", "M")
}
