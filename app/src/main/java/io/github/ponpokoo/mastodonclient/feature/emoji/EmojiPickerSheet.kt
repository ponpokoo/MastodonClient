package io.github.ponpokoo.mastodonclient.feature.emoji

import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalConfiguration
import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.border
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import io.github.ponpokoo.mastodonclient.core.image.EmojiRatioStore
import io.github.ponpokoo.mastodonclient.domain.model.CustomEmoji
import io.github.ponpokoo.mastodonclient.feature.common.SearchInput
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private data class PickerEmoji(val name: String, val label: String, val custom: CustomEmoji? = null)

internal enum class EmojiPickerSheetMotion { HeaderOnly, Standard }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun EmojiPickerSheet(
    data: EmojiPickerDataState,
    actions: EmojiPickerActions = EmojiPickerActions(),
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
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        BoxWithConstraints(
            Modifier.fillMaxWidth()
                // The sheet's IME padding consumes any overlapping bottom inset.
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
        ) {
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
