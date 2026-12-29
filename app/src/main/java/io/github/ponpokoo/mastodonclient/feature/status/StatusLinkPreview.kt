package io.github.ponpokoo.mastodonclient.feature.status

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import io.github.ponpokoo.mastodonclient.ui.theme.AppCardBorderWidth
import io.github.ponpokoo.mastodonclient.ui.theme.appCardBorder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import coil3.compose.AsyncImage
import io.github.ponpokoo.mastodonclient.domain.model.PreviewCard
import io.github.ponpokoo.mastodonclient.feature.common.LinkActionsPopup
import io.github.ponpokoo.mastodonclient.core.preferences.ThumbnailSize

@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun StatusLinkPreview(
    card: PreviewCard,
    hasMediaAttachments: Boolean,
    thumbnailSize: ThumbnailSize = ThumbnailSize.Standard,
    onClick: () -> Unit,
) {
    var menuVisible by remember(card.url) { mutableStateOf(false) }
    val menuAnchor = remember { arrayOf(IntOffset.Zero) }
    val imageUrl = card.imageUrl?.takeIf { it.isNotBlank() }
    // Keep the image frame independent of decoding and load failures.
    val heroRatio = card.aspectRatio?.takeIf { it.isFinite() && it >= 1.25f }?.coerceAtMost(2.5f)

    val host = remember(card.url) { extractPreviewHost(card.url) }
    val byline = card.byline.trim()
    val distinctByline = byline.takeIf { it.isNotBlank() && !it.equals(host, ignoreCase = true) }
    val metaLabel = when {
        distinctByline != null && host.isNotBlank() -> "$distinctByline · $host"
        host.isNotBlank() -> host
        else -> byline
    }
    val pillLabel = host.ifBlank { byline }
    val isVideo = card.type == "video"
    val colors = MaterialTheme.colorScheme
    val dividerColor = colors.outlineVariant.copy(alpha = 0.65f)

    Surface(
        modifier = Modifier.fillMaxWidth().testTag("preview_card")
            .onGloballyPositioned {
                val origin = it.positionInWindow()
                menuAnchor[0] = IntOffset((origin.x + it.size.width / 2f).toInt(), (origin.y + it.size.height / 2f).toInt())
            }
            .combinedClickable(onClick = onClick, onLongClick = { menuVisible = true }),
        shape = RoundedCornerShape(16.dp),
        color = if (menuVisible) colors.primary.copy(alpha = .18f)
            .compositeOver(colors.surfaceContainer) else colors.surfaceContainer,
        border = appCardBorder(),
    ) {
        when {
            imageUrl != null && hasMediaAttachments -> {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PreviewCardThumbnail(
                        imageUrl = imageUrl,
                        modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)),
                        showPlayIcon = isVideo,
                    )
                    PreviewCardTextColumn(
                        card = card,
                        metaLabel = metaLabel,
                        isVideo = isVideo,
                        modifier = Modifier.weight(1f),
                        showDescription = false,
                    )
                }
            }

            imageUrl != null && thumbnailSize == ThumbnailSize.Standard && heroRatio != null -> {
                Column(Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(heroRatio),
                    ) {
                        PreviewCardThumbnail(imageUrl, Modifier.fillMaxSize())
                        if (pillLabel.isNotBlank()) {
                            Surface(
                                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                                shape = CircleShape,
                                color = Color(0xFF18181E).copy(alpha = 0.78f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isVideo) Icons.Outlined.PlayCircle else Icons.Outlined.Link,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = Color(0xFFF2F2F7),
                                    )
                                    Text(
                                        text = pillLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFF2F2F7),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(AppCardBorderWidth).background(dividerColor))
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        if (distinctByline != null) {
                            Text(
                                text = distinctByline,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = card.title.ifBlank { card.url },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (card.description.isNotBlank()) {
                            Text(
                                text = card.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            imageUrl != null -> {
                val thumbWidth = if (thumbnailSize == ThumbnailSize.Compact) 80.dp else 104.dp
                val minThumbHeight = if (thumbnailSize == ThumbnailSize.Compact) 76.dp else 96.dp
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                ) {
                    PreviewCardThumbnail(
                        imageUrl = imageUrl,
                        modifier = Modifier
                            .width(thumbWidth)
                            .fillMaxHeight()
                            .heightIn(min = minThumbHeight),
                        showPlayIcon = isVideo,
                    )
                    Box(Modifier.fillMaxHeight().width(AppCardBorderWidth).background(dividerColor))
                    PreviewCardTextColumn(
                        card = card,
                        metaLabel = metaLabel,
                        isVideo = isVideo,
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }

            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(colors.surfaceContainerHigh, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isVideo) Icons.Outlined.PlayCircle else Icons.Outlined.Link,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = colors.primary,
                        )
                    }
                    PreviewCardTextColumn(
                        card = card,
                        metaLabel = metaLabel,
                        isVideo = isVideo,
                        showLeadingIcon = false,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
    if (menuVisible) {
        LinkActionsPopup(
            url = card.url,
            positionInWindow = menuAnchor[0],
            onDismiss = { menuVisible = false },
            onOpen = { menuVisible = false; onClick() },
        )
    }
}

@Composable
private fun PreviewCardThumbnail(
    imageUrl: String,
    modifier: Modifier,
    showPlayIcon: Boolean = false,
) {
    var imageFailed by remember(imageUrl) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box(modifier.background(colors.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        AsyncImage(
            model = imageUrl,
            contentDescription = null,
            modifier = Modifier.fillMaxSize().testTag("preview_card_image"),
            contentScale = ContentScale.Crop,
            onLoading = { imageFailed = false },
            onError = { imageFailed = true },
        )
        if (showPlayIcon) {
            Box(
                modifier = Modifier.size(30.dp)
                    .background(Color(0xFF18181E).copy(alpha = 0.65f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayCircle,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = Color.White,
                )
            }
        } else if (imageFailed) {
            Icon(
                imageVector = Icons.Outlined.Link,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = colors.primary,
            )
        }
    }
}

@Composable
private fun PreviewCardTextColumn(
    card: PreviewCard,
    metaLabel: String,
    isVideo: Boolean,
    modifier: Modifier = Modifier,
    showLeadingIcon: Boolean = true,
    showDescription: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (metaLabel.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (showLeadingIcon) {
                    Icon(
                        imageVector = if (isVideo) Icons.Outlined.PlayCircle else Icons.Outlined.Link,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = colors.onSurfaceVariant,
                    )
                }
                Text(
                    text = metaLabel,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                    tint = colors.onSurfaceVariant.copy(alpha = 0.75f),
                )
            }
        }
        Text(
            text = card.title.ifBlank { card.url },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (showDescription && card.description.isNotBlank()) {
            Text(
                text = card.description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun extractPreviewHost(url: String): String =
    runCatching { Uri.parse(url).host?.removePrefix("www.").orEmpty() }.getOrDefault("")
