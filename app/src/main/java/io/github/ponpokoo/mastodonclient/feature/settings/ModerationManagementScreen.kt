package io.github.ponpokoo.mastodonclient.feature.settings

import io.github.ponpokoo.mastodonclient.feature.common.resolve
import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.ponpokoo.mastodonclient.domain.model.*
import io.github.ponpokoo.mastodonclient.feature.common.*

@Composable
fun ModerationManagementScreen(viewModel: ModerationManagementViewModel, onBack: () -> Unit) {
    ModerationManagementScreen(viewModel = viewModel, onBack = onBack, avatarShape = CircleShape)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun ModerationManagementScreen(
    viewModel: ModerationManagementViewModel,
    onBack: () -> Unit,
    avatarShape: Shape,
) {
    val pillShapes = ButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(10.dp))
    val iconButtonShapes = IconButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(12.dp))
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = androidx.compose.ui.platform.LocalResources.current
    val listState = rememberLazyListState()
    var accountPicker by remember(state.page) { mutableStateOf(false) }
    var deleteFilter by remember(state.selected?.sessionId) { mutableStateOf<ServerFilter?>(null) }
    var input by rememberSaveable(state.selected?.sessionId) { mutableStateOf("") }
    var deleteWord by remember(state.selected?.sessionId, state.page) { mutableStateOf<String?>(null) }
    var release by remember(state.selected?.sessionId, state.page) { mutableStateOf<ModerationAccount?>(null) }
    val back = { if (state.page == ModerationPage.Overview) onBack() else viewModel.open(ModerationPage.Overview) }
    LaunchedEffect(state.selected?.sessionId, state.page) { snackbar.currentSnackbarData?.dismiss() }
    val undoLabel = stringResource(R.string.settings_moderation_undo)
    LaunchedEffect(state.notice?.id) {
        state.notice?.let { notice ->
            if (state.page == ModerationPage.Words && input.trim() in state.words) input = ""
            if (snackbar.showTwoSecondSnackbar(notice.message.resolve(resources), if (notice.canUndo) undoLabel else null) == SnackbarResult.ActionPerformed)
                viewModel.undoNotice(notice.id)
            viewModel.consumeNotice(notice.id)
        }
    }
    state.editor?.let {
        ServerFilterEditor(it, state.busy, state.error, viewModel::changeFilter, viewModel::saveFilter, viewModel::closeFilterEditor)
        return
    }
    // Only internal pages consume back; the overview belongs to the settings NavHost.
    BackHandler(enabled = state.page != ModerationPage.Overview, onBack = back)
    val enabled = state.selected != null && !state.busy && (state.page == ModerationPage.Words || state.lists.values.none { it.loading })
    val filtersEditable = enabled && state.filterListStatus != FilterListStatus.Unsupported && state.filterListStatus != FilterListStatus.Loading
    val isProcessing = state.busy || when (state.page) {
        ModerationPage.Mutes, ModerationPage.Blocks -> state.lists.values.any { it.loading }
        ModerationPage.Filters -> state.filterListStatus == FilterListStatus.Loading
        ModerationPage.Overview -> state.server?.fetch?.values?.any { it.loading } == true
        ModerationPage.Words -> false
    }
    Scaffold(topBar = {
        TopAppBar(
            title = {
                Text(
                    if (state.page == ModerationPage.Overview) stringResource(R.string.settings_moderation_heading) else state.page.label(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            navigationIcon = {
                IconButton(onClick = back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back)) }
            },
        )
    }, snackbarHost = { SnackbarHost(snackbar, Modifier.testTag("management_snackbar")) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding.withoutBottomPadding()).testTag("moderation_management_content")) {
        LazyColumn(
            Modifier.fillMaxSize().testTag("moderation_management"),
            state = listState,
            contentPadding = PaddingValues(
                start = 20.dp,
                top = 8.dp,
                end = 20.dp,
                bottom = 16.dp + padding.calculateBottomPadding(),
            ),
        ) {
            if (state.page == ModerationPage.Overview) {
                item {
                    AccountSwitcherRow(
                        state.selected,
                        { accountPicker = true },
                        Modifier.testTag("management_account_switcher"),
                        enabled = state.sessions.isNotEmpty(),
                        avatarShape = avatarShape,
                    )
                    Spacer(Modifier.height(4.dp))
                }
            }
            if (state.selected == null) item {
                Text(stringResource(R.string.settings_moderation_no_accounts), Modifier.padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (state.page == ModerationPage.Overview) {
                items(listOf(ModerationPage.Mutes, ModerationPage.Blocks, ModerationPage.Filters, ModerationPage.Words)) { page ->
                    Row(
                        Modifier.fillMaxWidth().clickable { viewModel.open(page) }.padding(vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(page.label(), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider()
                }
            } else if (state.page == ModerationPage.Words) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            input,
                            { if (it.length <= 100) input = it },
                            Modifier.weight(1f).testTag("word_mute_input"),
                            label = { Text(stringResource(R.string.settings_moderation_word_input)) },
                            singleLine = true,
                            enabled = enabled,
                            shape = RoundedCornerShape(14.dp),
                        )
                        Button(
                            onClick = { viewModel.addWord(input) },
                            enabled = enabled && input.isNotBlank(),
                            shapes = pillShapes,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        ) { Text(stringResource(R.string.action_add)) }
                    }
                    ModerationSectionHeader(
                        title = stringResource(R.string.settings_moderation_words_title),
                        countLabel = pluralStringResource(R.plurals.settings_moderation_item_count, state.words.size, state.words.size),
                    )
                }
                items(state.words, key = { it }) { word ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(word, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        IconButton(onClick = { deleteWord = word }, enabled = enabled) {
                            Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.settings_moderation_delete_word_description, word), tint = MaterialTheme.colorScheme.error)
                        }
                    }
                    HorizontalDivider()
                }
                if (state.words.isEmpty()) item {
                    Text(stringResource(R.string.settings_moderation_words_empty), Modifier.padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                item {
                    Text(
                        stringResource(R.string.settings_moderation_words_local),
                        Modifier.padding(top = 16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (state.page == ModerationPage.Filters) {
                item {
                    ModerationSectionHeader(
                        title = stringResource(R.string.settings_moderation_filters_title),
                        countLabel = if (state.filterListStatus == FilterListStatus.Ready) (state.server?.filters?.size ?: 0).let { pluralStringResource(R.plurals.settings_moderation_item_count, it, it) } else null,
                        onRefresh = viewModel::refresh,
                        refreshEnabled = enabled && state.server?.fetch?.get(ServerSetting.Filters)?.loading != true,
                        iconButtonShapes = iconButtonShapes,
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { viewModel.editFilter(null) },
                        enabled = filtersEditable && state.server?.pendingCreation == null,
                        shapes = ButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(12.dp)),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_filter_add_title))
                    }
                    val fetch = state.server?.fetch?.get(ServerSetting.Filters)
                    when (state.filterListStatus) {
                        FilterListStatus.Unsupported -> Text(
                            stringResource(R.string.settings_moderation_filters_unsupported),
                            Modifier.padding(top = 12.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilterListStatus.Failed -> Text(fetch?.displayError()?.resolve().orEmpty(), Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error)
                        FilterListStatus.NotFetched -> Text(
                            stringResource(R.string.settings_moderation_filters_not_loaded),
                            Modifier.padding(top = 12.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilterListStatus.Loading -> Unit
                        FilterListStatus.Ready -> Unit
                    }
                    if (state.filterListStatus == FilterListStatus.Unsupported) {
                        TextButton(onClick = { viewModel.open(ModerationPage.Words) }) { Text(stringResource(R.string.settings_moderation_words_page)) }
                    }
                    if (state.server?.pendingCreation != null) {
                        Text(
                            stringResource(R.string.settings_filter_creation_unconfirmed),
                            Modifier.padding(top = 8.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
                items(state.server?.filters.orEmpty(), key = { it.id }) { filter ->
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(filter.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (filter.context.isNotEmpty()) {
                            Text(
                                filter.context.map { key -> filterContexts[key]?.let { stringResource(it) } ?: key }
                                    .joinToString(stringResource(R.string.filter_warning_separator)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ModerationTagPill(
                                when (filter.action) {
                                    "hide" -> stringResource(R.string.settings_filter_action_hide)
                                    "blur" -> stringResource(R.string.filter_warning_hide_media)
                                    else -> stringResource(R.string.settings_composer_action_content_warning)
                                },
                            )
                            ModerationTagPill(stringResource(R.string.settings_moderation_filter_expiry, formatFilterExpiry(filter.expiresAt)))
                        }
                        Row(
                            modifier = Modifier.padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                onClick = { viewModel.editFilter(filter) },
                                enabled = filtersEditable,
                                shapes = pillShapes,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            ) { Text(stringResource(R.string.action_edit)) }
                            FilledTonalButton(
                                onClick = { deleteFilter = filter },
                                enabled = filtersEditable,
                                shapes = pillShapes,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            ) { Text(stringResource(R.string.action_delete)) }
                        }
                    }
                    HorizontalDivider()
                }
                if (state.filterListStatus == FilterListStatus.Ready && state.server?.filters?.isEmpty() == true) {
                    item { Text(stringResource(R.string.settings_moderation_filters_empty), Modifier.padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            } else {
                val kind = if (state.page == ModerationPage.Mutes) ModerationListKind.Mutes else ModerationListKind.Blocks
                val list = state.lists[kind] ?: ManagementList()
                item {
                    ModerationSectionHeader(
                        title = stringResource(R.string.settings_moderation_accounts_title),
                        countLabel = if (list.loaded) pluralStringResource(R.plurals.settings_moderation_item_count, list.accounts.size, list.accounts.size) else null,
                        onRefresh = viewModel::refresh,
                        refreshEnabled = enabled,
                        iconButtonShapes = iconButtonShapes,
                    )
                }
                items(list.accounts, key = { it.account.id }) { entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AsyncImage(
                            io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel(entry.account.avatarUrl),
                            null,
                            Modifier.size(44.dp).clip(avatarShape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentScale = ContentScale.Crop,
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                entry.account.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "@${entry.account.accountName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (kind == ModerationListKind.Mutes && entry.relationship.blocking || kind == ModerationListKind.Blocks && entry.relationship.muting) {
                                ModerationTagPill(
                                    if (kind == ModerationListKind.Mutes) stringResource(R.string.settings_moderation_also_blocked) else stringResource(R.string.settings_moderation_also_muted),
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = { release = entry },
                            enabled = enabled,
                            shapes = pillShapes,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp),
                        ) {
                            Text(stringResource(R.string.settings_moderation_unset))
                        }
                    }
                    HorizontalDivider()
                }
                if (!list.loaded && !isProcessing) item {
                    Text(stringResource(R.string.settings_moderation_accounts_not_loaded), Modifier.padding(vertical = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                state.server?.fetch?.get(if (kind == ModerationListKind.Mutes) ServerSetting.Mutes else ServerSetting.Blocks)?.displayError()?.let { error -> item { Text(error.resolve(), color = MaterialTheme.colorScheme.error) } }
                if (list.loaded && list.accounts.isEmpty() && !isProcessing) item {
                    Text(
                        stringResource(
                            if (kind == ModerationListKind.Mutes) R.string.settings_moderation_mutes_empty
                            else R.string.settings_moderation_blocks_empty,
                        ),
                        Modifier.padding(vertical = 24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (list.nextMaxId != null && !isProcessing) item {
                    FilledTonalButton(
                        onClick = viewModel::loadMore,
                        enabled = enabled,
                        shapes = pillShapes,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    ) { Text(stringResource(R.string.action_load_more)) }
                }
            }
            state.error?.let { error -> item { Text(error.resolve(), Modifier.padding(top = 16.dp), color = MaterialTheme.colorScheme.error); TextButton(viewModel::retry, enabled = !state.busy) { Text(stringResource(R.string.action_retry)) } } }
        }
        if (isProcessing) AppLoadingIndicator(Modifier.align(Alignment.Center).testTag("management_processing"))
        }
    }
    deleteFilter?.let { filter -> AlertDialog(onDismissRequest = { deleteFilter = null }, title = { Text(stringResource(R.string.settings_moderation_delete_filter)) },
        text = { Text(stringResource(R.string.settings_moderation_delete_confirmation, filter.title)) }, confirmButton = { DestructiveConfirmButton(stringResource(R.string.action_delete), { deleteFilter = null; viewModel.deleteFilter(filter) }) },
        dismissButton = { TextButton(onClick = { deleteFilter = null }) { Text(stringResource(R.string.action_cancel)) } }) }
    deleteWord?.let { word -> AlertDialog(onDismissRequest = { deleteWord = null }, title = { Text(stringResource(R.string.settings_moderation_delete_word)) },
        text = { Text(stringResource(R.string.settings_moderation_delete_confirmation, word)) }, confirmButton = { DestructiveConfirmButton(stringResource(R.string.action_delete), { deleteWord = null; viewModel.removeWord(word) }) },
        dismissButton = { TextButton(onClick = { deleteWord = null }) { Text(stringResource(R.string.action_cancel)) } }) }
    if (accountPicker) AccountSwitchDialog(stringResource(R.string.account_switch_title), state.sessions, state.selected?.sessionId,
        { accountPicker = false; viewModel.selectAccount(it) }, { accountPicker = false })
    release?.let { entry ->
        val mute = state.page == ModerationPage.Mutes
        AlertDialog(onDismissRequest = { release = null }, title = { Text(if (mute) stringResource(R.string.account_unmute_title) else stringResource(R.string.account_unblock_title)) },
            text = { Column {
                Text(stringResource(
                    if (mute) R.string.account_unmute_confirmation else R.string.account_unblock_confirmation,
                    entry.account.displayName,
                ))
                if (mute && entry.relationship.blocking || !mute && entry.relationship.muting)
                    Text(stringResource(if (mute) R.string.settings_moderation_block_remains_active else R.string.settings_moderation_mute_remains_active), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall)
            } }, confirmButton = { DestructiveConfirmButton(stringResource(R.string.action_unset), { release = null; viewModel.release(entry) }) },
            dismissButton = { TextButton({ release = null }) { Text(stringResource(R.string.action_cancel)) } })
    }
}

@Composable
private fun ModerationPage.label() = when (this) { ModerationPage.Mutes -> stringResource(R.string.settings_moderation_mutes_page); ModerationPage.Blocks -> stringResource(R.string.settings_moderation_blocks_page); ModerationPage.Filters -> stringResource(R.string.settings_moderation_filters_page); ModerationPage.Words -> stringResource(R.string.settings_moderation_words_page); ModerationPage.Overview -> stringResource(R.string.settings_moderation_title) }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ModerationSectionHeader(
    title: String,
    countLabel: String? = null,
    onRefresh: (() -> Unit)? = null,
    refreshEnabled: Boolean = true,
    iconButtonShapes: IconButtonShapes? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (countLabel != null) {
            ModerationTagPill(countLabel)
        }
        Spacer(Modifier.weight(1f))
        if (onRefresh != null) {
            FilledTonalIconButton(
                onClick = onRefresh,
                enabled = refreshEnabled,
                shapes = iconButtonShapes ?: IconButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(12.dp)),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Icon(Icons.Outlined.Refresh, stringResource(R.string.settings_moderation_refresh))
            }
        }
    }
}

@Composable
private fun ModerationTagPill(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
