package io.github.ponpokoo.mastodonclient.feature.common

import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ContentWarning(
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    toggleModifier: Modifier = Modifier,
    showLabel: String = stringResource(R.string.content_warning_show),
    hideLabel: String = stringResource(R.string.content_warning_hide),
    nested: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    val cardInteractionSource = remember { MutableInteractionSource() }
    val toggleInteractionSource = remember { MutableInteractionSource() }
    val cardPressed by cardInteractionSource.collectIsPressedAsState()
    val togglePressed by toggleInteractionSource.collectIsPressedAsState()
    val pressed = cardPressed || togglePressed

    val cardCorner by animateDpAsState(
        targetValue = if (pressed) 12.dp else 16.dp,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "cwCardCorner",
    )
    val toggleCorner by animateDpAsState(
        targetValue = if (pressed) 9.dp else 14.dp,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "cwToggleCorner",
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "cwChevronRotation",
    )

    val cardContainerColor by animateColorAsState(
        targetValue = when {
            expanded -> colors.surfaceContainerLow
            nested -> colors.surfaceContainerHigh
            else -> colors.surfaceContainer
        },
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "cwCardContainer",
    )
    val toggleContainerColor by animateColorAsState(
        targetValue = if (expanded) colors.surfaceVariant else colors.primaryContainer,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "cwToggleContainer",
    )
    val toggleContentColor by animateColorAsState(
        targetValue = if (expanded) colors.onSurface else colors.onPrimaryContainer,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "cwToggleContent",
    )

    val toggleShape = RoundedCornerShape(toggleCorner)
    val expansionState = stringResource(if (expanded) R.string.content_warning_expanded else R.string.content_warning_collapsed)

    Surface(
        onClick = onToggle,
        interactionSource = cardInteractionSource,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 4.dp)
            .heightIn(min = 48.dp)
            .semantics { stateDescription = expansionState },
        shape = RoundedCornerShape(cardCorner),
        color = cardContainerColor,
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterStart,
        ) {
            ContentWarningLayout(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                badge = {
                    Text(
                        "CW",
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(colors.primary.copy(alpha = 0.14f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary,
                    )
                },
                content = content,
                toggle = {
                    // Compact visual pill; the enclosing Surface provides the 48 dp+ touch target.
                    Surface(
                        shape = toggleShape,
                        color = toggleContainerColor,
                        contentColor = toggleContentColor,
                        modifier = toggleModifier
                            .heightIn(min = 28.dp)
                            .clip(toggleShape)
                            .clickable(
                                interactionSource = toggleInteractionSource,
                                indication = ripple(),
                                role = Role.Button,
                                onClick = onToggle,
                            ),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 7.dp, top = 3.dp, bottom = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (expanded) hideLabel else showLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                            Spacer(Modifier.width(2.dp))
                            Icon(
                                Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(16.dp)
                                    .graphicsLayer { rotationZ = chevronRotation },
                            )
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun ContentWarningLayout(
    modifier: Modifier = Modifier,
    badge: @Composable () -> Unit,
    content: @Composable () -> Unit,
    toggle: @Composable () -> Unit,
) {
    Layout(
        modifier = modifier,
        content = {
            Box { badge() }
            Box { content() }
            Box { toggle() }
        },
    ) { measurables, constraints ->
        val badgeMeasurable = measurables[0]
        val contentMeasurable = measurables[1]
        val toggleMeasurable = measurables[2]

        val badgeGap = 8.dp.roundToPx()
        val actionGap = 8.dp.roundToPx()
        val rowGap = 5.dp.roundToPx()
        val singleLineTolerance = 8.dp.roundToPx()

        if (!constraints.hasBoundedWidth) {
            val loose = Constraints()
            val badgePlaceable = badgeMeasurable.measure(loose)
            val contentPlaceable = contentMeasurable.measure(loose)
            val togglePlaceable = toggleMeasurable.measure(loose)
            val width = badgePlaceable.width + badgeGap + contentPlaceable.width + actionGap + togglePlaceable.width
            val height = maxOf(badgePlaceable.height, contentPlaceable.height, togglePlaceable.height)
            return@Layout layout(width, height) {
                badgePlaceable.placeRelative(0, (height - badgePlaceable.height) / 2)
                contentPlaceable.placeRelative(badgePlaceable.width + badgeGap, (height - contentPlaceable.height) / 2)
                togglePlaceable.placeRelative(width - togglePlaceable.width, (height - togglePlaceable.height) / 2)
            }
        }

        val maxWidth = constraints.maxWidth
        val looseConstraints = Constraints(maxWidth = maxWidth)
        val badgePlaceable = badgeMeasurable.measure(looseConstraints)
        val togglePlaceable = toggleMeasurable.measure(looseConstraints)

        val inlineContentMaxWidth = maxWidth - badgePlaceable.width - badgeGap - actionGap - togglePlaceable.width
        val fitsSingleRow = inlineContentMaxWidth > 0 &&
            contentMeasurable.maxIntrinsicWidth(Constraints.Infinity) <= inlineContentMaxWidth &&
            contentMeasurable.minIntrinsicHeight(inlineContentMaxWidth) <=
            maxOf(togglePlaceable.height, badgePlaceable.height) + singleLineTolerance

        if (fitsSingleRow) {
            val contentPlaceable = contentMeasurable.measure(Constraints(maxWidth = inlineContentMaxWidth))
            val totalHeight = maxOf(badgePlaceable.height, contentPlaceable.height, togglePlaceable.height)
            layout(maxWidth, totalHeight) {
                badgePlaceable.placeRelative(0, (totalHeight - badgePlaceable.height) / 2)
                contentPlaceable.placeRelative(
                    x = badgePlaceable.width + badgeGap,
                    y = (totalHeight - contentPlaceable.height) / 2,
                )
                togglePlaceable.placeRelative(
                    x = (maxWidth - togglePlaceable.width).coerceAtLeast(0),
                    y = (totalHeight - togglePlaceable.height) / 2,
                )
            }
        } else {
            val contentPlaceable = contentMeasurable.measure(Constraints(maxWidth = maxWidth))
            val headerFitsOneRow = badgePlaceable.width + actionGap + togglePlaceable.width <= maxWidth
            if (headerFitsOneRow) {
                val headerHeight = maxOf(badgePlaceable.height, togglePlaceable.height)
                val totalHeight = headerHeight + rowGap + contentPlaceable.height
                layout(maxWidth, totalHeight) {
                    badgePlaceable.placeRelative(0, (headerHeight - badgePlaceable.height) / 2)
                    togglePlaceable.placeRelative(
                        x = (maxWidth - togglePlaceable.width).coerceAtLeast(0),
                        y = (headerHeight - togglePlaceable.height) / 2,
                    )
                    contentPlaceable.placeRelative(0, headerHeight + rowGap)
                }
            } else {
                val totalHeight = badgePlaceable.height + rowGap + contentPlaceable.height + rowGap + togglePlaceable.height
                layout(maxWidth, totalHeight) {
                    badgePlaceable.placeRelative(0, 0)
                    contentPlaceable.placeRelative(0, badgePlaceable.height + rowGap)
                    togglePlaceable.placeRelative(
                        x = (maxWidth - togglePlaceable.width).coerceAtLeast(0),
                        y = badgePlaceable.height + rowGap + contentPlaceable.height + rowGap,
                    )
                }
            }
        }
    }
}
