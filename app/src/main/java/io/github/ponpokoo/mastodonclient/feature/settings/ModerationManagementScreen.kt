package io.github.ponpokoo.mastodonclient.feature.settings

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
    val listState = rememberLazyListState()
    var accountPicker by remember(state.page) { mutableStateOf(false) }
    var deleteFilter by remember(state.selected?.sessionId) { mutableStateOf<ServerFilter?>(null) }
    var input by rememberSaveable(state.selected?.sessionId) { mutableStateOf("") }
    var deleteWord by remember(state.selected?.sessionId, state.page) { mutableStateOf<String?>(null) }
    var release by remember(state.selected?.sessionId, state.page) { mutableStateOf<ModerationAccount?>(null) }
    val back = { if (state.page == ModerationPage.Overview) onBack() else viewModel.open(ModerationPage.Overview) }
    LaunchedEffect(state.selected?.sessionId, state.page) { snackbar.currentSnackbarData?.dismiss() }
    LaunchedEffect(state.notice?.id) {
        state.notice?.let { notice ->
            if (state.page == ModerationPage.Words && input.trim() in state.words) input = ""
            if (snackbar.showTwoSecondSnackbar(notice.message, if (notice.canUndo) "取り消し" else null) == SnackbarResult.ActionPerformed)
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
                    if (state.page == ModerationPage.Overview) "ミュート・ブロック・フィルター" else state.page.label(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            navigationIcon = {
                IconButton(onClick = back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "戻る") }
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
                Text("管理するアカウントがありません", Modifier.padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            label = { Text("追加するワード") },
                            singleLine = true,
                            enabled = enabled,
                            shape = RoundedCornerShape(14.dp),
                        )
                        Button(
                            onClick = { viewModel.addWord(input) },
                            enabled = enabled && input.isNotBlank(),
                            shapes = pillShapes,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        ) { Text("追加") }
                    }
                    ModerationSectionHeader(
                        title = "登録したワード",
                        countLabel = "${state.words.size}件",
                    )
                }
                items(state.words, key = { it }) { word ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(word, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        IconButton(onClick = { deleteWord = word }, enabled = enabled) {
                            Icon(Icons.Outlined.DeleteOutline, "$word を削除", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                    HorizontalDivider()
                }
                if (state.words.isEmpty()) item {
                    Text("登録したワードはありません", Modifier.padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                item {
                    Text(
                        "この端末でのみ適用されます。",
                        Modifier.padding(top = 16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (state.page == ModerationPage.Filters) {
                item {
                    ModerationSectionHeader(
                        title = "設定中のフィルター",
                        countLabel = if (state.filterListStatus == FilterListStatus.Ready) "${state.server?.filters?.size ?: 0}件" else null,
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
                        Text("フィルターを追加")
                    }
                    val fetch = state.server?.fetch?.get(ServerSetting.Filters)
                    when (state.filterListStatus) {
                        FilterListStatus.Unsupported -> Text(
                            "このサーバーは公式フィルターに対応していません。端末内のワードミュートをご利用ください。",
                            Modifier.padding(top = 12.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilterListStatus.Failed -> Text(fetch?.error.orEmpty(), Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error)
                        FilterListStatus.NotFetched -> Text(
                            "フィルターをまだ読み込んでいません。更新ボタンで読み込んでください。",
                            Modifier.padding(top = 12.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilterListStatus.Loading -> Unit
                        FilterListStatus.Ready -> Unit
                    }
                    if (state.filterListStatus == FilterListStatus.Unsupported) {
                        TextButton(onClick = { viewModel.open(ModerationPage.Words) }) { Text("端末内のワードミュート") }
                    }
                    if (state.server?.pendingCreation != null) {
                        Text(
                            "フィルターの作成結果を確認できていません。フィルターの一覧を更新してください。",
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
                                filter.context.joinToString("、") { filterContexts[it] ?: it },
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
                                    "hide" -> "非表示"
                                    "blur" -> "メディアを隠す"
                                    else -> "内容警告(CW)"
                                },
                            )
                            ModerationTagPill("期限：${formatFilterExpiry(filter.expiresAt)}")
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
                            ) { Text("編集") }
                            FilledTonalButton(
                                onClick = { deleteFilter = filter },
                                enabled = filtersEditable,
                                shapes = pillShapes,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            ) { Text("削除") }
                        }
                    }
                    HorizontalDivider()
                }
                if (state.filterListStatus == FilterListStatus.Ready && state.server?.filters?.isEmpty() == true) {
                    item { Text("登録したフィルターはありません", Modifier.padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            } else {
                val kind = if (state.page == ModerationPage.Mutes) ModerationListKind.Mutes else ModerationListKind.Blocks
                val list = state.lists[kind] ?: ManagementList()
                item {
                    ModerationSectionHeader(
                        title = "設定中のアカウント",
                        countLabel = if (list.loaded) "${list.accounts.size}件" else null,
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
                                    if (kind == ModerationListKind.Mutes) "ブロックも設定中" else "ミュートも設定中",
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
                            Text("解除")
                        }
                    }
                    HorizontalDivider()
                }
                if (!list.loaded && !isProcessing) item {
                    Text("一覧をまだ読み込んでいません。更新ボタンで読み込んでください。", Modifier.padding(vertical = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                state.server?.fetch?.get(if (kind == ModerationListKind.Mutes) ServerSetting.Mutes else ServerSetting.Blocks)?.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
                if (list.loaded && list.accounts.isEmpty() && !isProcessing) item {
                    Text("${state.page.label()}のアカウントはありません", Modifier.padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (list.nextMaxId != null && !isProcessing) item {
                    FilledTonalButton(
                        onClick = viewModel::loadMore,
                        enabled = enabled,
                        shapes = pillShapes,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    ) { Text("さらに読み込む") }
                }
            }
            state.error?.let { error -> item { Text(error, Modifier.padding(top = 16.dp), color = MaterialTheme.colorScheme.error); TextButton(viewModel::retry, enabled = !state.busy) { Text("再試行") } } }
        }
        if (isProcessing) AppLoadingIndicator(Modifier.align(Alignment.Center).testTag("management_processing"))
        }
    }
    val errorButtonColors = ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.error,
        contentColor = MaterialTheme.colorScheme.onError,
    )
    deleteFilter?.let { filter -> AlertDialog(onDismissRequest = { deleteFilter = null }, title = { Text("フィルターを削除") },
        text = { Text("「" + filter.title + "」を削除しますか？") }, confirmButton = { Button(onClick = { deleteFilter = null; viewModel.deleteFilter(filter) }, shapes = pillShapes, colors = errorButtonColors) { Text("削除") } },
        dismissButton = { TextButton(onClick = { deleteFilter = null }) { Text("キャンセル") } }) }
    deleteWord?.let { word -> AlertDialog(onDismissRequest = { deleteWord = null }, title = { Text("ワードを削除") },
        text = { Text("「$word」を削除しますか？") }, confirmButton = { Button(onClick = { deleteWord = null; viewModel.removeWord(word) }, shapes = pillShapes, colors = errorButtonColors) { Text("削除") } },
        dismissButton = { TextButton(onClick = { deleteWord = null }) { Text("キャンセル") } }) }
    if (accountPicker) AccountSwitchDialog("アカウントを切り替える", state.sessions, state.selected?.sessionId,
        { accountPicker = false; viewModel.selectAccount(it) }, { accountPicker = false })
    release?.let { entry ->
        val mute = state.page == ModerationPage.Mutes
        AlertDialog(onDismissRequest = { release = null }, title = { Text(if (mute) "ミュート解除" else "ブロック解除") },
            text = { Column {
                Text("${entry.account.displayName}さんの${if (mute) "ミュート" else "ブロック"}を解除しますか？")
                if (mute && entry.relationship.blocking || !mute && entry.relationship.muting)
                    Text("${if (mute) "ブロック" else "ミュート"}は引き続き有効です。投稿の非表示も続きます。", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall)
            } }, confirmButton = { Button(onClick = { release = null; viewModel.release(entry) }, shapes = pillShapes, colors = errorButtonColors) { Text("解除") } },
            dismissButton = { TextButton({ release = null }) { Text("キャンセル") } })
    }
}

private fun ModerationPage.label() = when (this) { ModerationPage.Mutes -> "ミュート中"; ModerationPage.Blocks -> "ブロック中"; ModerationPage.Filters -> "サーバーのフィルター"; ModerationPage.Words -> "端末内のワードミュート"; ModerationPage.Overview -> "ミュート・ブロックの管理" }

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
                Icon(Icons.Outlined.Refresh, "一覧を更新")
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
