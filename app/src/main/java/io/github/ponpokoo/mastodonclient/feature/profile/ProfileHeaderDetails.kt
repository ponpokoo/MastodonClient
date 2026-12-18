package io.github.ponpokoo.mastodonclient.feature.profile

import io.github.ponpokoo.mastodonclient.feature.common.resolve
import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.domain.model.FeaturedTag
import io.github.ponpokoo.mastodonclient.domain.model.ProfileField
import io.github.ponpokoo.mastodonclient.feature.common.CustomEmojiText
import io.github.ponpokoo.mastodonclient.feature.common.StatusContentText
import io.github.ponpokoo.mastodonclient.ui.theme.onProfileVerifiedContainer
import io.github.ponpokoo.mastodonclient.ui.theme.onReactionSelectedContainer
import io.github.ponpokoo.mastodonclient.ui.theme.profileVerifiedContainer
import io.github.ponpokoo.mastodonclient.ui.theme.reactionSelectedOutline

private val FieldOuterCorner = 18.dp
private val FieldInnerCorner = 6.dp

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun ProfileFeaturedTags(
    state: ProfileUiState,
    hasBio: Boolean,
    onSelect: (String) -> Unit,
    onRetry: () -> Unit,
) {
    if (state.featuredTags.isEmpty() && state.featuredTagsError == null) return
    Column(Modifier.fillMaxWidth().padding(top = if (hasBio) 12.dp else 4.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.featuredTags.forEach { tag ->
                ProfileFeaturedTagChip(
                    tag = tag,
                    active = state.selectedHashtag == tag.name,
                    onClick = { onSelect(tag.name) },
                )
            }
        }
        if (state.featuredTagsError != null) {
            Text(
                state.featuredTagsError.resolve(),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProfileFeaturedTagChip(
    tag: FeaturedTag,
    active: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val motionScheme = MaterialTheme.motionScheme
    val cornerRadius by animateDpAsState(
        targetValue = if (active || pressed) 10.dp else 18.dp,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "featuredTagCorner",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "featuredTagScale",
    )
    val containerColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "featuredTagContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.onReactionSelectedContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "featuredTagContent",
    )
    val shape = RoundedCornerShape(cornerRadius)

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .heightIn(min = 36.dp)
            .semantics { selected = active },
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.reactionSelectedOutline) else null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (active) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = "#${tag.name}" + (tag.statusesCount?.let { " ($it)" } ?: ""),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
internal fun ProfileFieldsSection(
    fields: List<ProfileField>,
    customEmojis: Map<String, String>,
    hasPrecedingContent: Boolean,
    onOpenLink: (String) -> Unit,
) {
    if (fields.isEmpty()) return
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = if (hasPrecedingContent) 12.dp else 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        fields.forEachIndexed { index, field ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = profileFieldShape(index, fields.lastIndex),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        CustomEmojiText(
                            text = field.name,
                            emojis = customEmojis,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        StatusContentText(
                            field.valueHtml,
                            customEmojis = customEmojis,
                            onLinkClick = onOpenLink,
                        )
                    }
                    if (field.verifiedAt != null) {
                        Box(
                            modifier = Modifier.padding(start = 10.dp)
                                .size(24.dp)
                                .background(MaterialTheme.colorScheme.profileVerifiedContainer, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.Check,
                                contentDescription = stringResource(R.string.profile_link_verified),
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.onProfileVerifiedContainer,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun profileFieldShape(index: Int, lastIndex: Int): Shape = when {
    lastIndex <= 0 -> RoundedCornerShape(FieldOuterCorner)
    index == 0 -> RoundedCornerShape(
        topStart = FieldOuterCorner,
        topEnd = FieldOuterCorner,
        bottomStart = FieldInnerCorner,
        bottomEnd = FieldInnerCorner,
    )
    index == lastIndex -> RoundedCornerShape(
        topStart = FieldInnerCorner,
        topEnd = FieldInnerCorner,
        bottomStart = FieldOuterCorner,
        bottomEnd = FieldOuterCorner,
    )
    else -> RoundedCornerShape(FieldInnerCorner)
}
