package io.github.ponpokoo.mastodonclient.feature.status

import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.model.EmojiReaction
import io.github.ponpokoo.mastodonclient.feature.common.rememberEmojiImages
import io.github.ponpokoo.mastodonclient.ui.theme.reactionSelectedOutline
import io.github.ponpokoo.mastodonclient.ui.theme.onReactionSelectedContainer

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun StatusCardReactions(
    status: TimelineStatus,
    supportsReactionActions: Boolean,
    onReact: ((String?) -> Unit)?,
    onReactionLongPress: ((EmojiReaction) -> Unit)?,
    reactionListOpener: ((String, EmojiReaction) -> Unit)?,
) {
    val imageUrls = remember(status.reactions) {
        status.reactions.mapNotNull { it.imageUrl }.distinct()
    }
    val reactionImages = rememberEmojiImages(imageUrls, status.reactions)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        val availableWidth = maxWidth
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            status.reactions.forEach { reaction ->
                val maxImageWidth = (availableWidth - (22 + reaction.count.toString().length * 10).dp)
                    .coerceAtLeast(48.dp)
                Surface(
                    modifier = Modifier.testTag("displayed_reaction")
                        .semantics { selected = reaction.reactedByMe }
                        .then(
                        if (!supportsReactionActions || onReact == null && onReactionLongPress == null && reactionListOpener == null) Modifier
                        else Modifier.combinedClickable(
                            onClick = {
                                onReact?.invoke(if (reaction.reactedByMe) null else reaction.apiName)
                            },
                            onLongClick = {
                                if (onReactionLongPress != null) onReactionLongPress(reaction)
                                else reactionListOpener?.invoke(status.statusId, reaction)
                            },
                        ),
                    ),
                    shape = RoundedCornerShape(16.dp),
                    color = if (reaction.reactedByMe) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = if (reaction.reactedByMe) {
                        MaterialTheme.colorScheme.onReactionSelectedContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    border = if (reaction.reactedByMe) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.reactionSelectedOutline)
                    } else null,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (reaction.imageUrl != null) {
                            val imageRatio = reactionImages.ratios.getValue(reaction.imageUrl)
                            val tall = imageRatio < 0.65f
                            Image(
                                painter = reactionImages.painters.getValue(reaction.imageUrl),
                                contentDescription = reaction.name,
                                modifier = Modifier.width((24f * imageRatio).dp.coerceIn(8.dp, maxImageWidth))
                                    .height(24.dp),
                                contentScale = ContentScale.Fit,
                            )
                            if (tall) {
                                Spacer(Modifier.width(4.dp))
                                Text(reaction.name, modifier = Modifier.widthIn(max = 80.dp),
                                    maxLines = 1, style = MaterialTheme.typography.labelSmall)
                            }
                        } else {
                            Text(reaction.name)
                        }
                        Spacer(Modifier.width(4.dp))
                        Text(
                            reaction.count.toString(),
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = if (reaction.reactedByMe) FontWeight.Bold
                                else MaterialTheme.typography.labelMedium.fontWeight,
                        )
                    }
                }
            }
        }
    }
}
