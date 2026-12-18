package io.github.ponpokoo.mastodonclient.feature.profile

import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ponpokoo.mastodonclient.feature.common.currentDisplayLocale
import java.text.NumberFormat

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProfileStatsGroup(
    statusesCount: Long,
    followingCount: Long,
    followersCount: Long,
    onFollowing: () -> Unit,
    onFollowers: () -> Unit,
) {
    val displayLocale = currentDisplayLocale()
    val postsText = remember(statusesCount, displayLocale) { NumberFormat.getIntegerInstance(displayLocale).format(statusesCount) }
    val followingText = remember(followingCount, displayLocale) { NumberFormat.getIntegerInstance(displayLocale).format(followingCount) }
    val followersText = remember(followersCount, displayLocale) { NumberFormat.getIntegerInstance(displayLocale).format(followersCount) }
    val countStyle = MaterialTheme.typography.titleMedium.copy(
        fontSize = 17.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
    )
    val labelStyle = MaterialTheme.typography.bodySmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
        val dividerWidth = 0.5.dp
        val columnWidthPx = with(density) { ((maxWidth - dividerWidth * 2) / 3).toPx() }
        val chevronPx = with(density) { 15.dp.toPx() }
        val itemPaddingPx = with(density) { 12.dp.toPx() }
        fun itemMinWidthPx(countText: String, label: String, interactive: Boolean): Float {
            val countWidth = measurer.measure(countText, countStyle, maxLines = 1).size.width.toFloat()
            val labelWidth = measurer.measure(label, labelStyle, maxLines = 1).size.width.toFloat() +
                if (interactive) chevronPx else 0f
            return maxOf(countWidth, labelWidth) + itemPaddingPx
        }
        val fitsThreeColumns =
            itemMinWidthPx(postsText, stringResource(R.string.profile_stats_posts), interactive = false) <= columnWidthPx &&
                itemMinWidthPx(followingText, stringResource(R.string.profile_stats_following), interactive = true) <= columnWidthPx &&
                itemMinWidthPx(followersText, stringResource(R.string.profile_stats_followers), interactive = true) <= columnWidthPx

        if (fitsThreeColumns) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProfileStatItem(
                    label = stringResource(R.string.profile_stats_posts),
                    formattedCount = postsText,
                    countStyle = countStyle,
                    labelStyle = labelStyle,
                    centered = true,
                    modifier = Modifier.weight(1f).testTag("profile_stat_posts"),
                    onClick = null,
                )
                Box(
                    Modifier
                        .width(dividerWidth)
                        .height(24.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
                ProfileStatItem(
                    label = stringResource(R.string.profile_stats_following),
                    formattedCount = followingText,
                    countStyle = countStyle,
                    labelStyle = labelStyle,
                    centered = true,
                    modifier = Modifier.weight(1f).testTag("profile_stat_following"),
                    onClick = onFollowing,
                )
                Box(
                    Modifier
                        .width(dividerWidth)
                        .height(24.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
                ProfileStatItem(
                    label = stringResource(R.string.profile_stats_followers),
                    formattedCount = followersText,
                    countStyle = countStyle,
                    labelStyle = labelStyle,
                    centered = true,
                    modifier = Modifier.weight(1f).testTag("profile_stat_followers"),
                    onClick = onFollowers,
                )
            }
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ProfileStatItem(
                    label = stringResource(R.string.profile_stats_posts),
                    formattedCount = postsText,
                    countStyle = countStyle,
                    labelStyle = labelStyle,
                    centered = false,
                    modifier = Modifier.testTag("profile_stat_posts"),
                    onClick = null,
                )
                ProfileStatItem(
                    label = stringResource(R.string.profile_stats_following),
                    formattedCount = followingText,
                    countStyle = countStyle,
                    labelStyle = labelStyle,
                    centered = false,
                    modifier = Modifier.testTag("profile_stat_following"),
                    onClick = onFollowing,
                )
                ProfileStatItem(
                    label = stringResource(R.string.profile_stats_followers),
                    formattedCount = followersText,
                    countStyle = countStyle,
                    labelStyle = labelStyle,
                    centered = false,
                    modifier = Modifier.testTag("profile_stat_followers"),
                    onClick = onFollowers,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProfileStatItem(
    label: String,
    formattedCount: String,
    countStyle: androidx.compose.ui.text.TextStyle,
    labelStyle: androidx.compose.ui.text.TextStyle,
    centered: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)?,
) {
    val interactive = onClick != null
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val motionScheme = MaterialTheme.motionScheme
    val scale by animateFloatAsState(
        targetValue = if (interactive && pressed) 0.96f else 1f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "profileStatScale",
    )
    val highlightColor by animateColorAsState(
        targetValue = if (interactive && pressed) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            Color.Transparent
        },
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "profileStatHighlight",
    )
    val pillShape = RoundedCornerShape(10.dp)

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .then(if (centered) Modifier.padding(horizontal = 4.dp) else Modifier)
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(pillShape)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = androidx.compose.material3.ripple(),
                            role = Role.Button,
                            onClick = onClick,
                        )
                } else {
                    Modifier
                },
            )
            .semantics(mergeDescendants = true) {},
        contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart,
    ) {
        Column(
            modifier = Modifier
                .then(if (centered) Modifier.fillMaxWidth() else Modifier)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .background(highlightColor, pillShape)
                .padding(horizontal = if (centered) 2.dp else if (interactive) 6.dp else 0.dp, vertical = 4.dp),
            horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = formattedCount,
                style = countStyle,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = label,
                    style = labelStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                if (interactive) {
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
