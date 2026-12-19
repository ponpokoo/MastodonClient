package io.github.ponpokoo.mastodonclient.feature.emoji

import androidx.annotation.StringRes
import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.SentimentSatisfiedAlt
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.WavingHand
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import io.github.ponpokoo.mastodonclient.core.image.EmojiRatioStore
import io.github.ponpokoo.mastodonclient.domain.model.CustomEmoji
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull

internal data class StandardReaction(val emoji: String, @StringRes val labelRes: Int, val category: String)

internal data class PickerCategory(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val representative: CustomEmoji? = null,
)

@Composable
internal fun standardPickerCategories() = listOf(
    PickerCategory("all", stringResource(R.string.emoji_category_all), Icons.Outlined.Apps),
    PickerCategory("history", stringResource(R.string.emoji_category_history), Icons.Outlined.History),
    PickerCategory("favorites", stringResource(R.string.emoji_category_favourites), Icons.Outlined.StarBorder),
    PickerCategory("standard:標準", stringResource(R.string.emoji_category_standard), Icons.Outlined.Home),
    PickerCategory("standard:表情", stringResource(R.string.emoji_category_faces), Icons.Outlined.SentimentSatisfiedAlt),
    PickerCategory("standard:しぐさ・記号", stringResource(R.string.emoji_category_gestures), Icons.Outlined.WavingHand),
)

// Category strings here are saved selection keys. Display names come from standardPickerCategories.
internal val standardReactions = listOf(
    StandardReaction("👍", R.string.emoji_name_thumbs_up, "標準"), StandardReaction("❤️", R.string.emoji_name_heart, "標準"),
    StandardReaction("🎉", R.string.emoji_name_celebration, "標準"), StandardReaction("😂", R.string.emoji_name_laugh, "標準"),
    StandardReaction("😮", R.string.emoji_name_surprised, "標準"), StandardReaction("🙏", R.string.emoji_name_please, "標準"),
    StandardReaction("👏", R.string.emoji_name_clap, "表情"), StandardReaction("😊", R.string.emoji_name_smile, "表情"),
    StandardReaction("🥰", R.string.emoji_name_love, "表情"), StandardReaction("😍", R.string.emoji_name_heart_eyes, "表情"),
    StandardReaction("😢", R.string.emoji_name_sad, "表情"), StandardReaction("😭", R.string.emoji_name_cry, "表情"),
    StandardReaction("😆", R.string.emoji_name_happy, "表情"), StandardReaction("😅", R.string.emoji_name_nervous_laugh, "表情"),
    StandardReaction("🤔", R.string.emoji_name_thinking, "表情"), StandardReaction("😎", R.string.emoji_name_cool, "表情"),
    StandardReaction("🥳", R.string.emoji_name_party, "表情"), StandardReaction("😇", R.string.emoji_name_angel, "表情"),
    StandardReaction("😤", R.string.emoji_name_angry, "表情"), StandardReaction("😱", R.string.emoji_name_scared, "表情"),
    StandardReaction("🥺", R.string.emoji_name_pleading, "表情"), StandardReaction("🤗", R.string.emoji_name_hug, "表情"),
    StandardReaction("🔥", R.string.emoji_name_fire, "しぐさ・記号"), StandardReaction("💯", R.string.emoji_name_perfect_score, "しぐさ・記号"),
    StandardReaction("✨", R.string.emoji_name_sparkles, "しぐさ・記号"), StandardReaction("💖", R.string.emoji_name_sparkling_heart, "しぐさ・記号"),
    StandardReaction("💕", R.string.emoji_name_two_hearts, "しぐさ・記号"), StandardReaction("💪", R.string.emoji_name_muscle, "しぐさ・記号"),
    StandardReaction("🤝", R.string.emoji_name_handshake, "しぐさ・記号"), StandardReaction("👀", R.string.emoji_name_eyes, "しぐさ・記号"),
    StandardReaction("🙌", R.string.emoji_name_raised_hands, "しぐさ・記号"), StandardReaction("🍀", R.string.emoji_name_clover, "しぐさ・記号"),
    StandardReaction("🌸", R.string.emoji_name_cherry_blossom, "しぐさ・記号"), StandardReaction("⭐", R.string.emoji_name_star, "しぐさ・記号"),
    StandardReaction("🎂", R.string.emoji_name_cake, "しぐさ・記号"), StandardReaction("✅", R.string.emoji_name_check, "しぐさ・記号"),
)

@Composable
internal fun PickerCategoryStrip(
    categories: List<PickerCategory>,
    selected: PickerCategory,
    onSelected: (PickerCategory) -> Unit,
    onOpenList: () -> Unit,
) {
    val state = rememberLazyListState()
    LaunchedEffect(selected.key, categories) {
        val index = categories.indexOfFirst { it.key == selected.key }
        if (index < 0) return@LaunchedEffect
        suspend fun revealSelection() {
            val layout = state.layoutInfo
            if (layout.visibleItemsInfo.none {
                it.index == index && it.offset >= layout.viewportStartOffset && it.offset + it.size <= layout.viewportEndOffset
            }) state.animateScrollToItem(index)
        }
        revealSelection()
        if (selected.representative != null) {
            snapshotFlow { state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }?.size }
                .filterNotNull().distinctUntilChanged().collect {
                    if (!state.isScrollInProgress) revealSelection()
                }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        BoxWithConstraints(Modifier.weight(1f)) {
            val tabPadding = 12.dp
            // Leave space for one neighboring tab after the representative image and its padding.
            val maxImageWidth = (maxWidth - PICKER_MIN_TILE_SIZE - tabPadding * 2).coerceAtLeast(24.dp)
            LazyRow(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                state = state,
                overscrollEffect = null,
            ) {
                items(categories, key = { it.key }) { category ->
                    val categoryDescription = stringResource(R.string.emoji_category_description, category.label)
                    val isSelected = selected.key == category.key
                    val underline = MaterialTheme.colorScheme.primary
                    Box(Modifier.height(PICKER_MIN_TILE_SIZE).widthIn(min = PICKER_MIN_TILE_SIZE).clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                        .selectable(isSelected, role = Role.Tab, onClick = { onSelected(category) })
                        .semantics { contentDescription = categoryDescription }
                        .drawWithContent {
                            drawContent()
                            if (isSelected) drawRoundRect(underline,
                                topLeft = Offset((size.width - 20.dp.toPx()) / 2, size.height - 4.dp.toPx()),
                                size = Size(20.dp.toPx(), 2.dp.toPx()), cornerRadius = CornerRadius(1.dp.toPx()))
                        }.padding(horizontal = tabPadding), contentAlignment = Alignment.Center) {
                        PickerCategoryIcon(category, maxImageWidth = maxImageWidth)
                    }
                }
            }
        }
        IconButton(onClick = onOpenList) { Icon(Icons.AutoMirrored.Outlined.List, contentDescription = stringResource(R.string.emoji_category_list)) }
    }
}

@Composable
internal fun PickerCategoryIcon(category: PickerCategory, maxImageWidth: Dp? = null) {
    val emoji = category.representative
    if (emoji == null) Icon(category.icon, contentDescription = null, modifier = Modifier.size(24.dp))
    else {
        val fallback = rememberVectorPainter(category.icon)
        val url = emoji.pickerImageUrl()
        val context = LocalContext.current
        val ratioStore = remember(context) { EmojiRatioStore.get(context) }
        var ratio by rememberSaveable(url) { mutableFloatStateOf(ratioStore.get(url) ?: 1f) }
        val preserveImageWidth = maxImageWidth != null
        val request = remember(context, url, preserveImageWidth) {
            if (preserveImageWidth) buildPickerEmojiImageRequest(context, url)
            else ImageRequest.Builder(context).data(url).build()
        }
        val imageWidth = if (maxImageWidth != null) (24.dp * ratio).coerceAtMost(maxImageWidth) else 24.dp
        val imageHeight = if (preserveImageWidth) (imageWidth / ratio).coerceAtMost(24.dp) else 24.dp
        AsyncImage(model = request, contentDescription = null,
            placeholder = fallback, error = fallback, fallback = fallback,
            onSuccess = {
                val image = it.result.image
                if (image.width > 0 && image.height > 0) {
                    val resolved = image.width.toFloat() / image.height
                    ratio = resolved
                    if (url.isNotBlank()) ratioStore.put(url, resolved)
                }
            },
            modifier = Modifier.size(imageWidth, imageHeight)
                .testTag("reaction_category_image:${category.key}"),
            contentScale = ContentScale.Fit)
    }
}
