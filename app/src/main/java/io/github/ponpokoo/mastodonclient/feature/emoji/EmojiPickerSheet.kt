package io.github.ponpokoo.mastodonclient.feature.emoji

import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalConfiguration
import androidx.annotation.StringRes
import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.SentimentSatisfiedAlt
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.WavingHand
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import io.github.ponpokoo.mastodonclient.feature.common.DestructiveConfirmButton
import io.github.ponpokoo.mastodonclient.feature.common.showTwoSecondSnackbar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import io.github.ponpokoo.mastodonclient.core.image.EmojiRatioStore
import io.github.ponpokoo.mastodonclient.domain.model.CustomEmoji
import io.github.ponpokoo.mastodonclient.feature.common.AppLoadingIndicator
import io.github.ponpokoo.mastodonclient.feature.common.SearchInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private data class StandardReaction(val emoji: String, @StringRes val labelRes: Int, val category: String)
private data class PickerEmoji(val name: String, val label: String, val custom: CustomEmoji? = null)

private data class PickerCategory(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val representative: CustomEmoji? = null,
)

@Composable
private fun standardPickerCategories() = listOf(
    PickerCategory("all", stringResource(R.string.emoji_category_all), Icons.Outlined.Apps),
    PickerCategory("history", stringResource(R.string.emoji_category_history), Icons.Outlined.History),
    PickerCategory("favorites", stringResource(R.string.emoji_category_favourites), Icons.Outlined.StarBorder),
    PickerCategory("standard:標準", stringResource(R.string.emoji_category_standard), Icons.Outlined.Home),
    PickerCategory("standard:表情", stringResource(R.string.emoji_category_faces), Icons.Outlined.SentimentSatisfiedAlt),
    PickerCategory("standard:しぐさ・記号", stringResource(R.string.emoji_category_gestures), Icons.Outlined.WavingHand),
)

// Category strings here are saved selection keys. Display names come from standardPickerCategories.
private val standardReactions = listOf(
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

internal enum class EmojiPickerSheetMotion { HeaderOnly, Standard }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun EmojiPickerSheet(
    data: EmojiPickerDataState,
    actions: EmojiPickerActions = EmojiPickerActions(),
    canUndo: Boolean,
    onDismiss: () -> Unit,
    onSelected: (String?) -> Unit,
    title: String = stringResource(R.string.post_reaction),
    selectionLabel: String = stringResource(R.string.emoji_action_react),
    motion: EmojiPickerSheetMotion = EmojiPickerSheetMotion.HeaderOnly,
) {
    val customEmojis = data.customEmojis
    val history = data.history
    val favorites = data.favorites
    val favoritesLoaded = data.favoritesLoaded
    val favoritesError = data.favoritesError
    val favoriteSaving = data.favoriteSaving
    val scope = rememberCoroutineScope()
    val standardMotion = motion == EmojiPickerSheetMotion.Standard
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = !standardMotion)
    val headerDismissOffset = remember { Animatable(0f) }
    val dismissThresholdPx = with(LocalDensity.current) { 76.dp.toPx() }
    val headerDragState = rememberDraggableState { delta ->
        scope.launch { headerDismissOffset.snapTo((headerDismissOffset.value + delta).coerceAtLeast(0f)) }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    var previewEmoji by remember { mutableStateOf<PickerEmoji?>(null) }
    var pendingDeletion by remember { mutableStateOf<String?>(null) }
    var pendingFavoriteDeletion by remember { mutableStateOf<String?>(null) }
    var searchValue by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    val query = searchValue.text
    var selectedCategoryKey by rememberSaveable { mutableStateOf("all") }
    var categoryMenuOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val defaultCategory = stringResource(R.string.emoji_category_misc)
    val standardCategories = standardPickerCategories()
    val configuration = LocalConfiguration.current
    val resources = LocalResources.current
    val allCustomGroups = remember(customEmojis, defaultCategory) {
        customEmojis.groupBy { it.category?.takeIf(String::isNotBlank) ?: defaultCategory }
    }
    val categories = remember(allCustomGroups, standardCategories, configuration, resources) {
        standardCategories + allCustomGroups
            .map { (category, emojis) ->
                PickerCategory(
                    "custom:$category", resources.getString(R.string.emoji_category_custom, category),
                    Icons.Outlined.EmojiEmotions, emojis.first(),
                )
            }
    }
    val selectedIndex = categories.indexOfFirst { it.key == selectedCategoryKey }.coerceAtLeast(0)
    val selectedCategory = categories[selectedIndex]
    val pagerState = rememberPagerState(initialPage = selectedIndex) { categories.size }
    fun selectCategory(key: String) {
        selectedCategoryKey = key
        val target = categories.indexOfFirst { it.key == key }
        if (target >= 0 && target != pagerState.currentPage) {
            scope.launch { pagerState.scrollToPage(target) }
        }
    }
    LaunchedEffect(categories) {
        val target = categories.indexOfFirst { it.key == selectedCategoryKey }
        if (target < 0) {
            selectedCategoryKey = "all"
            if (pagerState.currentPage != 0) pagerState.scrollToPage(0)
        } else if (target != pagerState.currentPage && !pagerState.isScrollInProgress) {
            pagerState.scrollToPage(target)
        }
    }
    LaunchedEffect(pagerState, categories) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page ->
                val key = categories.getOrNull(page)?.key ?: return@collect
                if (key != selectedCategoryKey) {
                    selectedCategoryKey = key
                }
            }
    }
    val searchText = remember(query) { normalizeEmojiSearch(query.trim().trim(':')) }
    val standardLabels = remember(configuration, resources) {
        standardReactions.associate { it.emoji to resources.getString(it.labelRes) }
    }
    val matchingStandardGroups = remember(searchText, standardLabels) {
        standardReactions.filter {
            searchText.isBlank() || it.emoji.contains(searchText) || standardLabels.getValue(it.emoji).contains(searchText, ignoreCase = true)
        }.groupBy { it.category }
    }
    // Defer building the Japanese romaji/kana search index until the user actually types a query.
    val customSearchIndex = remember(customEmojis) {
        lazy(LazyThreadSafetyMode.NONE) { customEmojis.map { it to customEmojiSearchKey(it) } }
    }
    val customQuery = remember(query) { emojiSearchQuery(query) }
    val matchingCustomGroups = remember(customQuery, allCustomGroups, customSearchIndex, defaultCategory) {
        if (customQuery.direct.isEmpty()) allCustomGroups
        else customSearchIndex.value.filter { (_, key) -> key.matches(customQuery) }
            .map { it.first }
            .groupBy { it.category?.takeIf(String::isNotBlank) ?: defaultCategory }
    }
    val visibleHistory = remember(history, searchText, matchingStandardGroups, matchingCustomGroups) {
        if (searchText.isBlank()) history
        else {
            val matchingNames = matchingStandardGroups.values.flatten().map { it.emoji }.toSet() +
                matchingCustomGroups.values.flatten().map { it.shortcode }.toSet()
            history.filter { it in matchingNames || normalizeEmojiSearch(it).contains(searchText) }
        }
    }
    val visibleFavorites = remember(favorites, searchText, matchingStandardGroups, matchingCustomGroups) {
        if (searchText.isBlank()) favorites
        else {
            val matchingNames = matchingStandardGroups.values.flatten().map { it.emoji }.toSet() +
                matchingCustomGroups.values.flatten().map { it.shortcode }.toSet()
            favorites.filter { it in matchingNames || normalizeEmojiSearch(it).contains(searchText) }
        }
    }
    val showFavorites = selectedCategory.key == "favorites"
    val customEmojisByShortcode = remember(customEmojis) { customEmojis.associateBy { it.shortcode } }
    val ratioStore = remember(context) { EmojiRatioStore.get(context) }
    val imageLoader = remember(context) { SingletonImageLoader.get(context) }
    val ratioStoreVersion by ratioStore.version.collectAsStateWithLifecycle()
    var ratioStoreReady by remember(ratioStore) { mutableStateOf(ratioStore.isLoaded) }
    LaunchedEffect(ratioStore) {
        ratioStore.ensureLoaded()
        ratioStoreReady = true
    }

    // Capture the host window before opening the sheet or any nested dialogs.
    val windowHeight = LocalWindowInfo.current.containerDpSize.height
    val scrollbarColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
    val categoryHintStyle = MaterialTheme.typography.bodySmall.toSpanStyle()

    fun openPreview(name: String) {
        val custom = customEmojis.firstOrNull { it.shortcode == name }
        previewEmoji = PickerEmoji(name, custom?.let { ":${it.shortcode}:" } ?: standardLabels[name] ?: name, custom)
    }

    fun changeFavorite(name: String, favorite: Boolean) {
        if (!favoritesLoaded || favoriteSaving || !data.canEditFavorites) return
        scope.launch {
            val saved = actions.setFavorite(name, favorite)
            if (saved && previewEmoji?.name == name) previewEmoji = null
            if (!saved) {
                snackbarHostState.showTwoSecondSnackbar(resources.getString(R.string.emoji_favourite_save_failed))
            } else if (favorite) {
                snackbarHostState.showTwoSecondSnackbar(resources.getString(R.string.emoji_favourite_added))
            } else if (snackbarHostState.showTwoSecondSnackbar(resources.getString(R.string.emoji_favourite_removed), resources.getString(R.string.action_undo))
                    == SnackbarResult.ActionPerformed) {
                if (!actions.setFavorite(name, true))
                    snackbarHostState.showTwoSecondSnackbar(resources.getString(R.string.emoji_favourite_save_failed))
            }
        }
    }

    fun removeFromHistory(emoji: String) {
        scope.launch {
            val undo = actions.removeHistory(emoji) ?: return@launch
            if (snackbarHostState.showTwoSecondSnackbar(resources.getString(R.string.emoji_history_removed), resources.getString(R.string.action_undo))
                == SnackbarResult.ActionPerformed) undo.restore()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.graphicsLayer { translationY = if (standardMotion) 0f else headerDismissOffset.value },
        sheetState = sheetState,
        sheetGesturesEnabled = standardMotion,
        dragHandle = null,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
        var searchFocused by remember { mutableStateOf(false) }
        if (standardMotion) {
            val density = LocalDensity.current
            val ime = WindowInsets.ime
            val navigationBars = WindowInsets.navigationBars
            LaunchedEffect(sheetState, density, ime, navigationBars) {
                snapshotFlow { searchFocused && ime.getBottom(density) > navigationBars.getBottom(density) }
                    .collect { searchingWithDockedKeyboard ->
                        if (searchingWithDockedKeyboard && sheetState.targetValue == SheetValue.PartiallyExpanded) {
                            sheetState.expand()
                        }
                    }
            }
        }
        val density = LocalDensity.current
        val grid = density.emojiPickerGrid(constraints.maxWidth)
        // The parent has already removed the IME area. Keep background visible above the sheet.
        val statusBarHeight = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
        val heightReduction = 48.dp
        val maxSheetHeight = (minOf(
            windowHeight * 0.82f,
            (maxHeight - statusBarHeight - 48.dp).coerceAtLeast(0.dp),
        ) - heightReduction).coerceAtLeast(0.dp)
        val sheetReturnSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
        Column(Modifier.fillMaxWidth()
            .heightIn(max = maxSheetHeight)
            .testTag("reaction_picker_sheet")
            .padding(horizontal = PICKER_GRID_HORIZONTAL_PADDING).padding(top = 8.dp)) {
            Column(Modifier.fillMaxWidth().testTag("reaction_picker_header")
                .semantics(mergeDescendants = true) {
                    dismiss {
                        scope.launch {
                            sheetState.hide()
                            if (!sheetState.isVisible) onDismiss()
                        }
                        true
                    }
                }
                .draggable(
                    state = headerDragState,
                    orientation = Orientation.Vertical,
                    enabled = !standardMotion,
                    onDragStarted = { headerDismissOffset.stop() },
                    onDragStopped = {
                        if (headerDismissOffset.value >= dismissThresholdPx) {
                            sheetState.hide()
                            if (!sheetState.isVisible) onDismiss()
                        } else {
                            headerDismissOffset.animateTo(0f, animationSpec = sheetReturnSpec)
                        }
                    },
                )) {
                Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(32.dp).height(4.dp)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant, RoundedCornerShape(2.dp))
                        .testTag("reaction_picker_drag_handle"))
                }
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 4.dp),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                SearchInput(
                    value = searchValue,
                    onValueChange = { searchValue = it },
                    placeholder = stringResource(R.string.emoji_search_placeholder),
                    onClear = { searchValue = TextFieldValue("") },
                    modifier = Modifier.weight(1f),
                    inputModifier = Modifier.onFocusChanged { searchFocused = it.isFocused }
                        .padding(vertical = 12.dp).testTag("reaction_search"),
                    clearButtonModifier = Modifier.testTag("reaction_search_clear"),
                    textStyle = MaterialTheme.typography.bodyMedium,
                )
            }
            PickerCategoryStrip(categories, selectedCategory, { selectCategory(it.key) }, { categoryMenuOpen = true })
            val favouriteHint = stringResource(R.string.emoji_favourite_hint)
            Text(buildAnnotatedString {
                append(selectedCategory.label)
                if (showFavorites) withStyle(categoryHintStyle) { append(favouriteHint) }
            }, style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("reaction_selected_category"),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth()
                    .weight(1f, fill = false)
                    .height((windowHeight * 0.58f - heightReduction).coerceAtLeast(0.dp)),
                key = { page -> categories.getOrNull(page)?.key ?: page },
                verticalAlignment = Alignment.Top,
                overscrollEffect = null,
            ) { page ->
                val pageCategory = categories.getOrNull(page) ?: return@HorizontalPager
                EmojiPickerCategoryPage(
                    categoryKey = pageCategory.key,
                    isActivePage = page == pagerState.currentPage,
                    query = query,
                    searchText = searchText,
                    data = data,
                    actions = actions,
                    standardCategories = standardCategories,
                    matchingStandardGroups = matchingStandardGroups,
                    matchingCustomGroups = matchingCustomGroups,
                    visibleHistory = visibleHistory,
                    visibleFavorites = visibleFavorites,
                    customEmojisByShortcode = customEmojisByShortcode,
                    grid = grid,
                    ratioStore = ratioStore,
                    imageLoader = imageLoader,
                    ratioStoreReady = ratioStoreReady,
                    ratioStoreVersion = ratioStoreVersion,
                    scrollbarColor = scrollbarColor,
                    onSelected = onSelected,
                    onOpenPreview = ::openPreview,
                    onRequestDeleteHistory = { pendingDeletion = it },
                    onRequestDeleteFavorite = { pendingFavoriteDeletion = it },
                )
            }
            if (canUndo) {
                TextButton(onClick = { onSelected(null) }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                    Text(stringResource(R.string.emoji_action_cancel_reaction))
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp))
        }
    }
    if (categoryMenuOpen) {
        AlertDialog(
            onDismissRequest = { categoryMenuOpen = false },
            title = { Text(stringResource(R.string.emoji_category_title)) },
            text = {
                LazyColumn(Modifier.fillMaxWidth()
                    .heightIn(max = windowHeight * 0.5f)
                    .testTag("reaction_category_menu")
                    .selectableGroup()) {
                    items(categories, key = { it.key }) { category ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(selectedCategory.key == category.key, role = Role.RadioButton, onClick = {
                                selectCategory(category.key)
                                categoryMenuOpen = false
                            }).padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            PickerCategoryIcon(category)
                            Text(category.label, Modifier.weight(1f))
                            if (selectedCategory.key == category.key) Icon(Icons.Outlined.Check, contentDescription = null)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { categoryMenuOpen = false }) { Text(stringResource(R.string.action_close)) } },
        )
    }
    previewEmoji?.let { emoji ->
        AlertDialog(
            modifier = Modifier.testTag("reaction_emoji_preview"),
            onDismissRequest = { previewEmoji = null },
            title = { Text(emoji.label) },
            text = {
                Column {
                    Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                        if (emoji.custom != null) AsyncImage(
                            model = emoji.custom.previewImageUrl(),
                            contentDescription = emoji.label,
                            modifier = Modifier.fillMaxWidth().height(168.dp),
                            contentScale = ContentScale.Fit,
                        ) else Text(emoji.name, fontSize = 80.sp)
                    }
                    favoritesError?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { previewEmoji = null }) { Text(stringResource(R.string.action_close)) }
                        TextButton(onClick = { changeFavorite(emoji.name, true) },
                            enabled = favoritesLoaded && !favoriteSaving && data.canEditFavorites && emoji.name !in favorites) {
                            Text(if (emoji.name in favorites) stringResource(R.string.emoji_favourite_active) else stringResource(R.string.emoji_add_favourite))
                        }
                    }
                    TextButton(onClick = { previewEmoji = null; onSelected(emoji.name) },
                        modifier = Modifier.align(Alignment.End)) { Text(selectionLabel) }
                }
            },
        )
    }
    pendingDeletion?.let { emoji ->
        AlertDialog(
            onDismissRequest = { pendingDeletion = null },
            title = { Text(stringResource(R.string.emoji_remove_history_title)) },
            text = { Text(stringResource(R.string.emoji_remove_history_confirmation, emoji)) },
            confirmButton = {
                DestructiveConfirmButton(
                    text = stringResource(R.string.action_delete),
                    onClick = {
                        pendingDeletion = null
                        removeFromHistory(emoji)
                    },
                    enabled = !data.historySaving,
                )
            },
            dismissButton = { TextButton(onClick = { pendingDeletion = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    pendingFavoriteDeletion?.let { emoji ->
        AlertDialog(
            onDismissRequest = { pendingFavoriteDeletion = null },
            title = { Text(stringResource(R.string.emoji_remove_favourite_title)) },
            text = { Text(stringResource(R.string.emoji_remove_favourite_confirmation, emoji)) },
            confirmButton = {
                DestructiveConfirmButton(
                    text = stringResource(R.string.action_delete),
                    onClick = { pendingFavoriteDeletion = null; changeFavorite(emoji, false) },
                    enabled = !favoriteSaving,
                )
            },
            dismissButton = { TextButton(onClick = { pendingFavoriteDeletion = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EmojiPickerCategoryPage(
    categoryKey: String,
    isActivePage: Boolean,
    query: String,
    searchText: String,
    data: EmojiPickerDataState,
    actions: EmojiPickerActions,
    standardCategories: List<PickerCategory>,
    matchingStandardGroups: Map<String, List<StandardReaction>>,
    matchingCustomGroups: Map<String, List<CustomEmoji>>,
    visibleHistory: List<String>,
    visibleFavorites: List<String>,
    customEmojisByShortcode: Map<String, CustomEmoji>,
    grid: EmojiPickerGrid,
    ratioStore: EmojiRatioStore,
    imageLoader: ImageLoader,
    ratioStoreReady: Boolean,
    ratioStoreVersion: Long,
    scrollbarColor: Color,
    onSelected: (String?) -> Unit,
    onOpenPreview: (String) -> Unit,
    onRequestDeleteHistory: (String) -> Unit,
    onRequestDeleteFavorite: (String) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val (columns, cellSize, rowWidth, tileGap) = grid
    val showHistory = categoryKey == "history" || (categoryKey == "all" && query.isBlank())
    val showFavorites = categoryKey == "favorites"
    val showCustomLoading = categoryKey == "all" || categoryKey == "history" ||
        showFavorites || categoryKey.startsWith("custom:")
    val savedEmojis = remember(showFavorites, visibleFavorites, showHistory, visibleHistory) {
        if (showFavorites) visibleFavorites else if (showHistory) visibleHistory else emptyList()
    }
    val standardGroups = remember(matchingStandardGroups, categoryKey) {
        matchingStandardGroups.filterKeys { categoryKey == "all" || categoryKey == "standard:$it" }
    }
    val customGroups = remember(matchingCustomGroups, categoryKey) {
        matchingCustomGroups.filterKeys { categoryKey == "all" || categoryKey == "custom:$it" }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(searchText) { listState.scrollToItem(0) }
    LaunchedEffect(isActivePage) {
        if (!isActivePage && (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0)) {
            listState.scrollToItem(0)
        }
    }

    var appliedRatios by remember(ratioStore) { mutableStateOf(ratioStore.snapshotAll()) }
    var appliedStoreVersion by remember(ratioStore) { mutableLongStateOf(ratioStoreVersion) }
    val pendingRatios = remember { LinkedHashMap<String, Float>() }
    var pendingRatioRevision by remember { mutableIntStateOf(0) }
    var classifiedCellSize by remember(ratioStore) { mutableStateOf(cellSize) }

    fun queueRatio(url: String, ratio: Float): Boolean {
        val current = pendingRatios[url] ?: appliedRatios[url]
        val isWide = isWideEmojiRatio(ratio, cellSize)
        if (isWide == isWideEmojiRatio(current, cellSize) &&
            (!isWide || (current != null && kotlin.math.abs(current - ratio) <= 0.02f))) return false
        pendingRatios[url] = ratio
        return true
    }

    fun recordResolvedRatio(url: String, ratio: Float) {
        if (url.isBlank() || !ratio.isFinite() || ratio <= 0f) return
        ratioStore.put(url, ratio)
        if (queueRatio(url, ratio)) pendingRatioRevision++
    }

    suspend fun prefetchRatios(urls: List<String>, concurrency: Int) {
        val resolved = prefetchEmojiRatios(context, imageLoader, urls, ratioStore, concurrency)
        var needsRelayout = false
        resolved.forEach { (url, ratio) ->
            if (queueRatio(url, ratio)) needsRelayout = true
        }
        if (needsRelayout) pendingRatioRevision++
    }

    LaunchedEffect(isActivePage, ratioStoreReady, categoryKey, searchText, savedEmojis, customGroups, customEmojisByShortcode, cellSize) {
        if (!isActivePage || !ratioStoreReady) return@LaunchedEffect
        val initialUrls = collectInitialUncachedUrls(
            savedEmojiNames = savedEmojis,
            customEmojisByShortcode = customEmojisByShortcode,
            customGroups = customGroups,
            knownRatios = ratioStore.snapshotAll(),
            limit = 24,
        )
        prefetchRatios(initialUrls, concurrency = 6)
    }

    val packedRows = remember(savedEmojis, customEmojisByShortcode, customGroups, cellSize, rowWidth, tileGap, density) {
        derivedStateOf {
            val ratios = appliedRatios
            fun tileWidth(emoji: CustomEmoji): Dp = with(density) {
                customEmojiTileWidth(ratios[emoji.pickerImageUrl()], cellSize, rowWidth).roundToPx().toDp()
            }
            PackedEmojiPickerRows(
                saved = packEmojiRows(savedEmojis, rowWidth, tileGap) { name ->
                    customEmojisByShortcode[name]?.let(::tileWidth) ?: cellSize
                },
                custom = customGroups.mapValues { (_, emojis) ->
                    packEmojiRows(emojis, rowWidth, tileGap, ::tileWidth)
                },
            )
        }
    }
    val (savedRows, customRowsByCategory) = packedRows.value
    var scrollAfterRepack by remember(packedRows, searchText, categoryKey) {
        mutableStateOf<Pair<Int, Int>?>(null)
    }

    LaunchedEffect(pendingRatioRevision, ratioStoreVersion, packedRows, searchText, categoryKey) {
        val refreshFromStore = appliedStoreVersion != ratioStoreVersion
        val gridChanged = classifiedCellSize != cellSize
        if (!refreshFromStore && !gridChanged && pendingRatios.isEmpty()) return@LaunchedEffect
        if (pendingRatios.isNotEmpty()) delay(120L)
        snapshotFlow { listState.isScrollInProgress }.first { !it }
        val previousRows = packedRows.value
        val firstIndex = listState.firstVisibleItemIndex
        val firstKey = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == firstIndex }?.key
        val scrollOffset = listState.firstVisibleItemScrollOffset
        val nextRatios = when {
            refreshFromStore -> ratioStore.snapshotAll()
            gridChanged -> appliedRatios + ratioStore.snapshotAll()
            else -> appliedRatios + pendingRatios
        }
        pendingRatios.clear()
        appliedStoreVersion = ratioStoreVersion
        classifiedCellSize = cellSize
        if (nextRatios == appliedRatios) return@LaunchedEffect
        appliedRatios = nextRatios
        val nextRows = packedRows.value
        val position = previousRows.positionAfterRepacking(firstKey, nextRows) ?: return@LaunchedEffect
        val names = if (position.category == null) nextRows.saved[position.rowIndex].items else null
        val custom = if (names != null) names.mapNotNull(customEmojisByShortcode::get)
            else nextRows.custom.getValue(checkNotNull(position.category))[position.rowIndex].items
        val rowMinHeight = when {
            custom.isEmpty() -> cellSize
            (names == null || custom.size == names.size) &&
                custom.all { isWideEmojiRatio(nextRatios[it.pickerImageUrl()], cellSize) } -> PICKER_MIN_TILE_SIZE
            else -> cellSize + 18.dp
        }
        // A previously taller row can shrink enough that the old offset would skip it.
        val maxOffset = with(density) { (rowMinHeight.roundToPx() - 1).coerceAtLeast(0) }
        scrollAfterRepack = (firstIndex + position.indexDelta) to scrollOffset.coerceAtMost(maxOffset)
    }

    LaunchedEffect(isActivePage, ratioStoreReady, savedRows, customRowsByCategory, customEmojisByShortcode, cellSize) {
        if (!isActivePage || !ratioStoreReady || (savedRows.isEmpty() && customRowsByCategory.isEmpty())) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.key }
            .distinctUntilChanged()
            .collectLatest { lastKey ->
                val known = ratioStore.snapshotAll()
                val nextUrls = collectLookaheadFromRowKey(
                    rowKey = lastKey,
                    savedRows = savedRows,
                    customEmojisByShortcode = customEmojisByShortcode,
                    customRowsByCategory = customRowsByCategory,
                    knownRatios = known,
                    limit = 24,
                )
                if (nextUrls.isEmpty()) return@collectLatest
                prefetchRatios(nextUrls, concurrency = 4)
            }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize()
            .let { if (isActivePage) it.testTag("reaction_emoji_list") else it }
            .drawWithContent {
                drawContent()
                val layout = listState.layoutInfo
                val visible = layout.visibleItemsInfo.size
                val total = layout.totalItemsCount
                if (visible > 0 && total > visible) {
                    val barWidth = 3.dp.toPx()
                    val barHeight = (size.height * visible / total).coerceAtLeast(24.dp.toPx())
                    val progress = listState.firstVisibleItemIndex.toFloat() / (total - visible).coerceAtLeast(1)
                    drawRoundRect(
                        color = scrollbarColor,
                        topLeft = Offset(size.width - barWidth, (size.height - barHeight) * progress.coerceIn(0f, 1f)),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2),
                    )
                }
            },
        state = listState,
    ) {
        if (savedRows.isNotEmpty()) {
            if (categoryKey == "all") item(key = "history-header") { ReactionCategory(stringResource(R.string.emoji_category_history)) }
            items(savedRows, key = { savedEmojiRowKey(it.startIndex) }) { row ->
                val wideOnlyRow = row.items.all { name ->
                    val emoji = customEmojisByShortcode[name]
                    emoji != null && isWideEmojiRatio(appliedRatios[emoji.pickerImageUrl()], cellSize)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(tileGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    row.items.forEach { name ->
                        standardReactions.firstOrNull { it.emoji == name }?.let { reaction ->
                            ReactionEmojiTile(reaction.emoji, cellSize,
                                onLongClick = { if (showFavorites) onRequestDeleteFavorite(name) else onRequestDeleteHistory(name) }) { onSelected(reaction.emoji) }
                        } ?: customEmojisByShortcode[name]?.let { emoji ->
                            val ratio = appliedRatios[emoji.pickerImageUrl()]
                            val isWide = isWideEmojiRatio(ratio, cellSize)
                            val tileWidth = customEmojiTileWidth(ratio, cellSize, rowWidth)
                            CustomReactionEmojiTile(emoji, tileWidth, cellSize, isWide, wideOnlyRow, ::recordResolvedRatio,
                                onLongClick = { if (showFavorites) onRequestDeleteFavorite(name) else onRequestDeleteHistory(name) }) { onSelected(emoji.shortcode) }
                        } ?: Box(Modifier.size(cellSize).combinedClickable(
                            onClick = { onSelected(name) },
                            onLongClick = { if (showFavorites) onRequestDeleteFavorite(name) else onRequestDeleteHistory(name) }),
                            contentAlignment = Alignment.Center) {
                            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        standardGroups.forEach { (category, emojis) ->
            if (categoryKey == "all") item(key = "standard-$category") { ReactionCategory(standardCategories.first { it.key == "standard:$category" }.label) }
            items(emojis.chunked(columns), key = { "standard-${it.first().emoji}" }) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(tileGap)) {
                    row.forEach { reaction ->
                        ReactionEmojiTile(reaction.emoji, cellSize,
                            onLongClick = { onOpenPreview(reaction.emoji) }) { onSelected(reaction.emoji) }
                    }
                }
            }
        }
        if (data.loading && showCustomLoading) item(key = "loading") {
            Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.Center) {
                AppLoadingIndicator(size = 28.dp, strokeWidth = 2.5.dp, wavelength = 10.dp)
            }
        }
        if (showCustomLoading) data.loadError?.let { message -> item(key = "error") { Text(stringResource(message), Modifier.padding(12.dp)) } }
        customRowsByCategory.forEach { (category, rows) ->
            if (categoryKey == "all") item(key = customEmojiHeaderKey(category)) { ReactionCategory(stringResource(R.string.emoji_category_custom, category)) }
            items(rows, key = { customEmojiRowKey(category, it.startIndex) }) { row ->
                val wideOnlyRow = row.items.all { emoji ->
                    isWideEmojiRatio(appliedRatios[emoji.pickerImageUrl()], cellSize)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(tileGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    row.items.forEach { emoji ->
                        val ratio = appliedRatios[emoji.pickerImageUrl()]
                        val isWide = isWideEmojiRatio(ratio, cellSize)
                        val tileWidth = customEmojiTileWidth(ratio, cellSize, rowWidth)
                        CustomReactionEmojiTile(emoji, tileWidth, cellSize, isWide, wideOnlyRow, ::recordResolvedRatio,
                            onLongClick = { onOpenPreview(emoji.shortcode) }) { onSelected(emoji.shortcode) }
                    }
                }
            }
        }
        if (showHistory && data.historyError != null) item(key = "history-error") {
            Column {
                Text(stringResource(data.historyError), Modifier.padding(12.dp))
                TextButton(onClick = actions.retryHistory, enabled = !data.historySaving) { Text(stringResource(R.string.action_retry)) }
            }
        }
        if (showHistory && !data.historyLoaded && data.historyError == null) item(key = "history-loading") {
            Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                AppLoadingIndicator(size = 28.dp, strokeWidth = 2.5.dp, wavelength = 10.dp)
            }
        }
        if (showFavorites && !data.favoritesLoaded && data.favoritesError == null) item(key = "favorites-loading") {
            Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                AppLoadingIndicator(size = 28.dp, strokeWidth = 2.5.dp, wavelength = 10.dp)
            }
        }
        if (showFavorites && data.favoritesError != null) item(key = "favorites-error") {
            Column {
                Text(stringResource(data.favoritesError), Modifier.padding(12.dp))
                TextButton(onClick = { actions.retryFavorites() }) { Text(stringResource(R.string.action_retry)) }
            }
        }
        if (!(data.loading && showCustomLoading) && (!showFavorites || data.favoritesLoaded) &&
            (!showHistory || (data.historyLoaded && data.historyError == null)) &&
            standardGroups.isEmpty() && customGroups.isEmpty() && savedEmojis.isEmpty() &&
            (!showFavorites || data.favoritesError == null)) {
            item(key = "empty") {
                Text(if (categoryKey == "history" && query.isBlank()) stringResource(R.string.emoji_history_empty)
                    else if (showFavorites && query.isBlank()) stringResource(R.string.emoji_favourites_empty)
                    else stringResource(R.string.emoji_search_empty), Modifier.padding(12.dp))
            }
        }
    }
    scrollAfterRepack?.let { (index, offset) ->
        SideEffect {
            // This request applies to one measure, so issue it after the rows are applied.
            if (!listState.isScrollInProgress) listState.requestScrollToItem(index, offset)
            scrollAfterRepack = null
        }
    }
}

@Composable
private fun PickerCategoryStrip(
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
private fun PickerCategoryIcon(category: PickerCategory, maxImageWidth: Dp? = null) {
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

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun ReactionEmojiTile(emoji: String, cellSize: androidx.compose.ui.unit.Dp,
    onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    Box(Modifier.size(cellSize).combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center) {
        Text(emoji, fontSize = 24.sp)
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun CustomReactionEmojiTile(
    emoji: CustomEmoji,
    tileWidth: Dp,
    cellHeight: Dp,
    isWide: Boolean,
    wideOnlyRow: Boolean,
    onRatioResolved: (String, Float) -> Unit,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val url = emoji.pickerImageUrl()
    val request = remember(context, url) {
        if (url.isBlank()) null else buildPickerEmojiImageRequest(context, url)
    }
    val placeholderColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val placeholder = remember(placeholderColor) { ColorPainter(placeholderColor) }
    val horizontalPadding = if (isWide) PICKER_WIDE_EMOJI_HORIZONTAL_PADDING else 4.dp
    val imageHeight = if (isWide) PICKER_WIDE_EMOJI_IMAGE_HEIGHT else (cellHeight - 4.dp).coerceAtLeast(0.dp)
    val imageWidth = (tileWidth - horizontalPadding).coerceAtLeast(0.dp)
    val minHeight = if (wideOnlyRow) PICKER_MIN_TILE_SIZE else cellHeight + 18.dp
    Box(
        Modifier.width(tileWidth).heightIn(min = minHeight)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(vertical = if (wideOnlyRow) 4.dp else 0.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AsyncImage(
                model = request,
                contentDescription = ":${emoji.shortcode}:",
                placeholder = placeholder,
                onSuccess = { result ->
                    val image = result.result.image
                    if (url.isNotBlank() && image.width > 0 && image.height > 0) {
                        onRatioResolved(url, image.width.toFloat() / image.height)
                    }
                },
                modifier = Modifier.width(imageWidth).height(imageHeight),
                contentScale = ContentScale.Fit,
            )
            Text(
                emoji.shortcode,
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.widthIn(max = tileWidth),
            )
        }
    }
}

@Composable
private fun ReactionCategory(title: String) {
    Text(
        title,
        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
