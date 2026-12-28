package io.github.ponpokoo.mastodonclient.feature.detail

import io.github.ponpokoo.mastodonclient.feature.common.resolve
import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.ponpokoo.mastodonclient.feature.media.mediaContentInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only


import io.github.ponpokoo.mastodonclient.feature.common.StatusConfirmation
import io.github.ponpokoo.mastodonclient.feature.common.StatusConfirmationAction
import io.github.ponpokoo.mastodonclient.domain.model.QuoteMode
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Refresh
import io.github.ponpokoo.mastodonclient.feature.common.AppDialogCard
import io.github.ponpokoo.mastodonclient.feature.common.AppDialogHeader
import io.github.ponpokoo.mastodonclient.feature.common.AppDialogItemDivider
import io.github.ponpokoo.mastodonclient.feature.common.AppLoadingIndicator
import io.github.ponpokoo.mastodonclient.feature.common.AppModalDialog
import io.github.ponpokoo.mastodonclient.feature.common.showTwoSecondSnackbar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import coil3.compose.AsyncImage
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.EmojiReaction
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.feature.status.StatusCard
import io.github.ponpokoo.mastodonclient.feature.status.StatusActions
import io.github.ponpokoo.mastodonclient.feature.status.toStatusDisplayPreferences
import io.github.ponpokoo.mastodonclient.feature.status.StatusMenuDialog
import io.github.ponpokoo.mastodonclient.feature.status.ConfirmStatusActionDialog
import io.github.ponpokoo.mastodonclient.feature.status.StatusReportDialog
import io.github.ponpokoo.mastodonclient.feature.status.ListPickerDialog
import io.github.ponpokoo.mastodonclient.feature.common.CustomEmojiText
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarBackButton
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarHeight
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarIconButton
import io.github.ponpokoo.mastodonclient.feature.common.ListLoadingContent
import io.github.ponpokoo.mastodonclient.feature.common.appTopBarColors
import io.github.ponpokoo.mastodonclient.feature.common.currentDisplayLocale
import io.github.ponpokoo.mastodonclient.feature.common.rememberIsScrolled
import io.github.ponpokoo.mastodonclient.feature.common.withoutBottomPadding
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.ui.theme.MainTopBarTitleStyle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.core.net.toUri
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusDetailScreen(
    viewModel: StatusDetailViewModel,
    preferences: AppPreferences,
    onBack: () -> Unit,
    onReply: (String) -> Unit,
    onQuote: (TimelineStatus, QuoteMode) -> Unit,
    onEditStatus: (String) -> Unit,
    onOpenLink: (String) -> Unit,
    onAccountClick: (String) -> Unit,
    onMediaClick: (List<MediaAttachment>, Int) -> Unit,
    onStatusClick: (String) -> Unit,
    onShowBoosters: (String) -> Unit = {},
    onShowFavourites: (String) -> Unit = {},
    onShowReaction: (String, EmojiReaction) -> Unit = { _, _ -> },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val moderationMenu by viewModel.moderationMenuState.collectAsStateWithLifecycle()
    val status = state.detail?.status
    val actions = StatusActions(
        onReply = { onReply(it.statusId) },
        onBoost = viewModel::toggleReblog,
        onQuote = onQuote,
        onFavourite = viewModel::toggleFavourite,
        onBookmark = viewModel::toggleBookmark,
        onReact = viewModel::setReaction,
        onVotePoll = viewModel::votePoll,
    )
    val displayPreferences = preferences.toStatusDisplayPreferences()
    val conversationListState = androidx.compose.runtime.key(state.sessionKey) { rememberConversationListState(
        status?.statusId,
        state.detail?.ancestors?.size ?: 0,
    ) }
    val context = LocalContext.current
    val resources = LocalResources.current
    val refreshingConversation = stringResource(R.string.post_detail_refreshing)
    val snackbarHostState = remember { SnackbarHostState() }
    var menuStatus by remember(state.sessionKey) { mutableStateOf<Pair<TimelineStatus, Boolean>?>(null) }
    var confirmation by remember(state.sessionKey) { mutableStateOf<StatusConfirmation?>(null) }
    var reportStatus by remember(state.sessionKey) { mutableStateOf<TimelineStatus?>(null) }
    var listStatus by remember(state.sessionKey) { mutableStateOf<TimelineStatus?>(null) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateAsState()
    val focusManager = LocalFocusManager.current
    val closeDetail = {
        focusManager.clearFocus()
        onBack()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        // A committed system Back stops this entry before its exit animation ends.
        focusManager.clearFocus()
    }
    LaunchedEffect(state.isDeleted, lifecycle, lifecycleState) {
        // A deleted destination may be recomposed as an uncommitted back preview.
        if (state.isDeleted && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) closeDetail()
    }
    LaunchedEffect(state.actionMessage) {
        state.actionMessage?.let {
            snackbarHostState.showTwoSecondSnackbar(it.resolve(resources))
            viewModel.consumeActionMessage()
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(
        io.github.ponpokoo.mastodonclient.feature.status.LocalPollVoteState provides
            io.github.ponpokoo.mastodonclient.feature.status.PollVoteUiState(state.sessionKey, state.votingPollIds),
    ) {
        Scaffold(contentWindowInsets = mediaContentInsets(),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                val scrolled = status != null && rememberIsScrolled(conversationListState.listState)
                TopAppBar(
                    expandedHeight = AppTopBarHeight,
                    colors = appTopBarColors(scrolled = scrolled),
                    windowInsets = mediaContentInsets().only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
                    title = {
                        if (status == null) {
                            Text(stringResource(R.string.post_detail_title), style = MainTopBarTitleStyle)
                        } else {
                            CustomEmojiText(
                                text = stringResource(R.string.post_detail_author_title, status.author.displayName),
                                emojis = status.author.customEmojis,
                                style = MainTopBarTitleStyle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    navigationIcon = {
                        AppTopBarBackButton(onClick = closeDetail)
                    },
                    actions = {
                        if (status != null) AppTopBarIconButton(onClick = viewModel::refresh, enabled = !state.isLoading) {
                            if (state.isLoading) {
                                AppLoadingIndicator(
                                    modifier = Modifier.semantics { contentDescription = refreshingConversation },
                                    size = 22.dp,
                                    strokeWidth = 2.dp,
                                    wavelength = 8.dp,
                                )
                            } else {
                                Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.post_detail_refresh))
                            }
                        }
                    },
                )
            },
        ) { padding ->
            when {
                status == null && state.isLoading -> Box(Modifier.fillMaxSize().padding(padding)) {
                    if (state.showInitialLoadingIndicator) {
                        ListLoadingContent(Modifier.testTag("status_detail_loading"), label = null)
                    }
                }
                status == null -> Column(
                    Modifier.fillMaxSize().padding(padding).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        state.errorMessage?.resolve() ?: stringResource(R.string.post_detail_unavailable),
                        textAlign = TextAlign.Center,
                    )
                    TextButton(onClick = viewModel::retry) { Text(stringResource(R.string.action_retry)) }
                }
                else -> Box(Modifier.fillMaxSize().padding(padding.withoutBottomPadding())) {
                    LazyColumn(
                        state = conversationListState.listState,
                        contentPadding = PaddingValues(
                            bottom = conversationListState.bottomPadding + padding.calculateBottomPadding() + 8.dp,
                        ),
                        userScrollEnabled = conversationListState.isPositioned,
                        // Measure the initial rows before exposing the selected post.
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            alpha = if (conversationListState.isPositioned) 1f else 0f
                        }.then(if (conversationListState.isPositioned) Modifier else Modifier.clearAndSetSemantics {})
                            .testTag("status_detail"),
                    ) {
                        state.detail?.ancestors?.let { ancestors ->
                            if (ancestors.isNotEmpty()) {
                                item(key = "ancestors-heading", contentType = "heading") { Text(stringResource(R.string.post_detail_ancestors), Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium) }
                                items(ancestors, key = { "ancestor-${it.statusId}" }, contentType = { "status" }) { ancestor ->
                                    StatusCard(
                                        status = ancestor,
                                        collapseLongContent = false,
                                        showBoostAttribution = false,
                                        onStatusClick = onStatusClick,
                                        onAuthorClick = onAccountClick,
                                        onMediaClick = onMediaClick,
                                        onOpenLink = onOpenLink,
                                        actions = actions,
                                        onReactionLongPress = { onShowReaction(ancestor.statusId, it) },
                                        onUnavailableAction = {},
                                        preferences = displayPreferences,
                                    )
                                    HorizontalDivider()
                                }
                            }
                        }
                        item(key = "selected-${status.statusId}", contentType = "selected_status") {
                            StatusCard(
                                status = status,
                                collapseLongContent = false,
                                showBoostAttribution = false,
                                enableBodySelection = true,
                                onStatusClick = null,
                                onAuthorClick = onAccountClick,
                                onMediaClick = onMediaClick,
                                onOpenLink = onOpenLink,
                                actions = actions,
                                onMoreClick = { post, bodyVisible ->
                                    if (post.author.id != state.currentAccountId) viewModel.loadModerationMenu(post.author.id)
                                    menuStatus = post to bodyVisible
                                },
                                onReactionLongPress = { onShowReaction(status.statusId, it) },
                                onUnavailableAction = {},
                                preferences = displayPreferences,
                                fullWidthContent = true,
                                afterActions = {
                                    StatusDetailMetadata(
                                        status = status,
                                        onOpenLink = onOpenLink,
                                        onBoosters = { onShowBoosters(status.statusId) },
                                        onFavourites = { onShowFavourites(status.statusId) },
                                    )
                                },
                            )
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                        }
                        state.detail?.descendants?.let { replies ->
                            if (replies.isNotEmpty()) {
                                item(key = "replies-heading", contentType = "heading") { Text(stringResource(R.string.post_detail_replies), Modifier.padding(horizontal = 12.dp, vertical = 10.dp), style = MaterialTheme.typography.titleMedium) }
                                items(replies, key = { "reply-${it.statusId}" }, contentType = { "status" }) { reply ->
                                    StatusCard(
                                        reply,
                                        collapseLongContent = false,
                                        showBoostAttribution = false,
                                        onStatusClick = onStatusClick,
                                        onAuthorClick = onAccountClick,
                                        onMediaClick = onMediaClick,
                                        onOpenLink = onOpenLink,
                                        actions = actions,
                                        onReactionLongPress = { onShowReaction(reply.statusId, it) },
                                        onUnavailableAction = {},
                                        preferences = displayPreferences,
                                    )
                                    HorizontalDivider()
                                }
                            }
                        }
                    }
                    if (!conversationListState.isPositioned) {
                        Box(Modifier.fillMaxSize().pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                }
                            }
                        }) {
                            if (state.showInitialLoadingIndicator) {
                                ListLoadingContent(Modifier.testTag("status_detail_loading"), label = null)
                            }
                        }
                    }
                }
            }
        }

    }

    menuStatus?.let { (selected, bodyVisible) ->
        StatusMenuDialog(
            status = selected,
            bodyVisible = bodyVisible,
            moderation = moderationMenu.takeIf { it.accountId == selected.author.id },
            onRetryRelationship = { viewModel.loadModerationMenu(selected.author.id) },
            isOwnStatus = selected.author.id == state.currentAccountId,
            onDismiss = { menuStatus = null },
            onOpenBrowser = {
                menuStatus = null
                selected.url?.let { context.startActivity(Intent(Intent.ACTION_VIEW, it.toUri())) }
            },
            onPin = { menuStatus = null; viewModel.setPinned(selected) },
            onEdit = { menuStatus = null; onEditStatus(selected.statusId) },
            onDelete = { menuStatus = null; confirmation = StatusConfirmation(StatusConfirmationAction.Delete, selected) },
            onAddToList = { menuStatus = null; listStatus = selected; viewModel.loadLists() },
            onFollow = { menuStatus = null; viewModel.follow(selected) },
            onUnfollow = { menuStatus = null; confirmation = StatusConfirmation(StatusConfirmationAction.Unfollow, selected) },
            onMute = { menuStatus = null; confirmation = StatusConfirmation((if (moderationMenu.relationship?.muting == true) StatusConfirmationAction.Unmute else StatusConfirmationAction.Mute), selected) },
            onBlock = { menuStatus = null; confirmation = StatusConfirmation((if (moderationMenu.relationship?.blocking == true) StatusConfirmationAction.Unblock else StatusConfirmationAction.Block), selected) },
            onReport = { menuStatus = null; reportStatus = selected },
        )
    }
    confirmation?.let { (action, selected) ->
        ConfirmStatusActionDialog(
            action = action,
            status = selected,
            onDismiss = { confirmation = null },
            onConfirm = {
                when (action) {
                    StatusConfirmationAction.Delete -> viewModel.deleteStatus(selected)
                    StatusConfirmationAction.Unfollow -> viewModel.unfollow(selected)
                    StatusConfirmationAction.Mute -> viewModel.mute(selected)
                    StatusConfirmationAction.Unmute -> viewModel.mute(selected, false)
                    StatusConfirmationAction.Block -> viewModel.block(selected)
                    StatusConfirmationAction.Unblock -> viewModel.block(selected, false)
                }
            },
        )
    }
    reportStatus?.let { selected ->
        StatusReportDialog(
            status = selected,
            onDismiss = { reportStatus = null },
            onSubmit = { comment -> viewModel.report(selected, comment); reportStatus = null },
        )
    }
    listStatus?.let { selected ->
        ListPickerDialog(
            lists = state.lists,
            loading = state.isLoadingLists,
            onDismiss = { listStatus = null },
            onSelected = { listId -> viewModel.addToList(selected, listId); listStatus = null },
        )
    }

}

/** Position the selected post once and keep the visible offset when ancestors arrive. */
internal data class ConversationListState(val listState: LazyListState, val isPositioned: Boolean, val bottomPadding: Dp)

@Composable
internal fun rememberConversationListState(statusId: String?, ancestorCount: Int): ConversationListState {
    val listState = rememberLazyListState()
    var positionedStatusId by rememberSaveable { mutableStateOf<String?>(null) }
    var previousAncestorCount by remember(statusId) { mutableIntStateOf(ancestorCount) }
    var bottomPaddingPx by rememberSaveable { mutableIntStateOf(0) }
    var waitingForAncestors by remember { mutableStateOf(false) }
    val preserveAnchor = statusId != null && positionedStatusId == statusId &&
        previousAncestorCount == 0 && ancestorCount > 0
    val layout = if (preserveAnchor) listState.layoutInfo else null
    val anchor = layout?.visibleItemsInfo?.firstOrNull { it.key == "selected-$statusId" }
    // Reserve enough trailing space to keep the anchor even if there are no replies.
    val provisionalPadding = anchor?.let { (requireNotNull(layout).viewportEndOffset - it.offset - it.size).coerceAtLeast(0) }
    SideEffect {
        if (anchor != null) {
            bottomPaddingPx = provisionalPadding ?: 0
            waitingForAncestors = bottomPaddingPx > 0
            listState.requestScrollToItem(ancestorCount + 1, -anchor.offset)
        }
        previousAncestorCount = ancestorCount
    }
    LaunchedEffect(waitingForAncestors, ancestorCount) {
        if (!waitingForAncestors) return@LaunchedEffect
        val positioned = snapshotFlow { listState.layoutInfo }
            .first { info -> info.visibleItemsInfo.any { it.key == "selected-$statusId" && it.index == ancestorCount + 1 } }
        val last = positioned.visibleItemsInfo.last()
        bottomPaddingPx = if (last.index == positioned.totalItemsCount - 1) {
            (positioned.viewportEndOffset - last.offset - last.size).coerceAtLeast(0)
        } else 0
        waitingForAncestors = false
    }
    LaunchedEffect(listState, statusId) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) positionedStatusId = statusId
        }
    }
    LaunchedEffect(statusId, ancestorCount, positionedStatusId) {
        if (statusId == null || positionedStatusId == statusId) return@LaunchedEffect
        val index = ancestorCount + if (ancestorCount > 0) 1 else 0
        val key = "selected-$statusId"
        // First measure the selected row, including its media and metadata.
        listState.scrollToItem(index)
        val (item, layout) = snapshotFlow {
            val layout = listState.layoutInfo
            layout.visibleItemsInfo.firstOrNull { it.key == key }?.let { it to layout }
        }.first { it != null }!!
        val viewportHeight = layout.viewportEndOffset - layout.viewportStartOffset
        // A row taller than the viewport starts at the top so its beginning stays readable.
        val desiredTop = layout.viewportStartOffset + ((viewportHeight - item.size) / 2).coerceAtLeast(0)
        listState.scrollBy((item.offset - desiredTop).toFloat())
        positionedStatusId = statusId
    }
    val bottomPadding = with(LocalDensity.current) { (provisionalPadding ?: bottomPaddingPx).toDp() }
    return ConversationListState(listState, statusId != null && positionedStatusId == statusId, bottomPadding)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StatusDetailMetadata(
    status: io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus,
    onOpenLink: (String) -> Unit,
    onBoosters: () -> Unit,
    onFavourites: () -> Unit,
) {
    Text(
        buildAnnotatedString {
            append(exactDate(status.createdAt))
            status.applicationName?.let { name ->
                append("  ·  ")
                val website = status.applicationWebsite?.trim()?.toHttpUrlOrNull()?.toString()
                if (website == null) {
                    append(name)
                } else {
                    withLink(LinkAnnotation.Url(
                        url = website,
                        // A null style makes Material 3 apply its primary color and underline.
                        styles = TextLinkStyles(style = SpanStyle(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textDecoration = TextDecoration.None,
                        )),
                        linkInteractionListener = { onOpenLink(website) },
                    )) { append(name) }
                }
            }
        },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        TextButton(onClick = onBoosters, enabled = status.boostsCount > 0, modifier = Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 0.dp)) {
            Text(pluralStringResource(R.plurals.post_detail_boost_count, status.boostsCount.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(), status.boostsCount), style = MaterialTheme.typography.bodyMedium)
        }
        TextButton(onClick = onFavourites, enabled = status.favouritesCount > 0, modifier = Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 0.dp)) {
            Text(pluralStringResource(R.plurals.post_detail_favourite_count, status.favouritesCount.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(), status.favouritesCount), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun StatusAccountsDialog(
    title: String,
    accounts: List<StatusAuthor>,
    avatarShape: Shape,
    isLoading: Boolean,
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onAccountClick: (String) -> Unit,
    nextMaxId: String? = null,
    onLoadMore: () -> Unit = {},
    onRetry: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    val loadMore by androidx.compose.runtime.rememberUpdatedState(onLoadMore)
    LaunchedEffect(listState, accounts.size, nextMaxId, isLoading, errorMessage) {
        if (accounts.isNotEmpty() && nextMaxId != null && !isLoading && errorMessage == null) {
            snapshotFlow {
                listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index?.let { it >= accounts.lastIndex } == true
            }.first { it }
            loadMore()
        }
    }
    val maxHeight = LocalWindowInfo.current.containerDpSize.height * 0.8f
    val minHeight = minOf(129.dp, maxHeight)
    AppModalDialog(
        onDismiss = onDismiss,
        modifier = Modifier.testTag("status_accounts_dialog"),
        minHeight = minHeight,
        maxHeight = maxHeight,
    ) {
        AppDialogHeader(
            title = title,
            closeContentDescription = stringResource(R.string.post_detail_accounts_close),
            onDismiss = onDismiss,
            maxLines = 1,
        )
        AppDialogCard(modifier = Modifier.weight(1f, fill = false)) {
            when {
                isLoading && accounts.isEmpty() -> Spacer(Modifier.height(64.dp))
                errorMessage != null && accounts.isEmpty() -> Column(
                    Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(errorMessage, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
                }
                accounts.isEmpty() -> Box(
                    Modifier.fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.post_detail_accounts_empty),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> LazyColumn(
                    Modifier.fillMaxWidth().testTag("status_accounts_list"),
                    state = listState,
                ) {
                    itemsIndexed(accounts, key = { _, account -> account.id }) { index, account ->
                        AccountRow(account, avatarShape) { onAccountClick(account.id) }
                        if (index < accounts.lastIndex) {
                            AppDialogItemDivider(startIndent = 72.dp, endIndent = 16.dp)
                        }
                    }
                    if (isLoading) item {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(64.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            AppLoadingIndicator(
                                modifier = Modifier.testTag("status_accounts_load_more"),
                                size = 28.dp,
                                strokeWidth = 2.5.dp,
                                wavelength = 10.dp,
                            )
                        }
                    }
                    if (errorMessage != null) item {
                        Column(
                            Modifier.fillMaxWidth().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(errorMessage, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                            TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountRow(account: StatusAuthor, avatarShape: Shape, onClick: () -> Unit) {
    var avatarFailed by remember(account.id, account.avatarUrl) { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(44.dp).clip(avatarShape).background(MaterialTheme.colorScheme.surfaceVariant)
                .testTag("status_account_avatar_${account.id}"),
            contentAlignment = Alignment.Center,
        ) {
            if (account.avatarUrl.isBlank() || avatarFailed) {
                Icon(
                    Icons.Filled.Person,
                    contentDescription = null,
                    modifier = Modifier.size(26.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (account.avatarUrl.isNotBlank()) {
                AsyncImage(
                    model = io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel(account.avatarUrl),
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop,
                    onLoading = { avatarFailed = false },
                    onSuccess = { avatarFailed = false },
                    onError = { avatarFailed = true },
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column {
            CustomEmojiText(
                account.displayName,
                account.customEmojis,
                style = MaterialTheme.typography.titleSmall,
            )
            Text("@${account.accountName}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun exactDate(value: String): String {
    val pattern = stringResource(R.string.post_detail_date_pattern)
    val displayLocale = currentDisplayLocale()
    return runCatching {
        DateTimeFormatter.ofPattern(pattern, displayLocale)
            .withZone(ZoneId.systemDefault())
            .format(Instant.parse(value))
    }.getOrDefault(value)
}
