package io.github.ponpokoo.mastodonclient.feature.profile

import io.github.ponpokoo.mastodonclient.feature.common.resolve
import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.ponpokoo.mastodonclient.feature.common.DestructiveConfirmButton
import androidx.lifecycle.compose.currentStateAsState
import coil3.compose.AsyncImage
import io.github.ponpokoo.mastodonclient.domain.model.AccountRelationship
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarBackButton
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarHeight
import io.github.ponpokoo.mastodonclient.feature.common.CustomEmojiText
import io.github.ponpokoo.mastodonclient.feature.common.ListLoadingContent
import io.github.ponpokoo.mastodonclient.feature.common.ListLoadingMoreIndicator
import io.github.ponpokoo.mastodonclient.feature.common.appTopBarColors
import io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel
import io.github.ponpokoo.mastodonclient.feature.common.rememberIsScrolled
import io.github.ponpokoo.mastodonclient.feature.common.showTwoSecondSnackbar
import io.github.ponpokoo.mastodonclient.feature.common.withoutBottomPadding
import io.github.ponpokoo.mastodonclient.ui.theme.MainTopBarTitleStyle
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
internal fun AccountListItem(
    account: StatusAuthor,
    avatarShape: Shape,
    relationship: AccountRelationship?,
    showFollowButton: Boolean,
    enabled: Boolean,
    onAccountClick: () -> Unit,
    onFollowClick: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val labelWidth = with(density) {
            measurer.measure(followActionLabel(relationship, account.locked), MaterialTheme.typography.labelLarge)
                .size.width.toDp()
        }
        // Preserve room for the account name when the action grows with font size.
        val buttonBelowName = showFollowButton && labelWidth + 80.dp > maxWidth - 208.dp
        val followButton: @Composable () -> Unit = {
            FollowActionButton(relationship, account.locked, onFollowClick, enabled = enabled)
        }
        ListItem(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onAccountClick),
            leadingContent = {
                AsyncImage(
                    model = accountAvatarModel(account.avatarUrl),
                    contentDescription = null,
                    modifier = Modifier.size(48.dp)
                        .clip(avatarShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, avatarShape)
                        .testTag("account_list_avatar_${account.id}"),
                    contentScale = ContentScale.Crop,
                )
            },
            headlineContent = {
                CustomEmojiText(account.displayName, account.customEmojis, fontWeight = FontWeight.SemiBold)
            },
            supportingContent = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("@${account.accountName}", maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false))
                        if (account.locked) Icon(Icons.Outlined.Lock, contentDescription = stringResource(R.string.account_locked),
                            modifier = Modifier.padding(start = 4.dp).size(15.dp))
                    }
                    if (buttonBelowName) followButton()
                }
            },
            trailingContent = if (showFollowButton && !buttonBelowName) followButton else null,
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
fun AccountListScreen(
    title: String,
    viewModel: AccountListViewModel,
    avatarShape: Shape,
    onBack: () -> Unit,
    onAccountClick: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val snackbarHostState = remember(viewModel) { SnackbarHostState() }
    val resources = LocalResources.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateAsState()
    val isResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    var pendingUnfollow by remember { mutableStateOf<io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor?>(null) }
    LaunchedEffect(viewModel, lifecycle, resources) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.messages.collect { snackbarHostState.showTwoSecondSnackbar(it.resolve(resources)) }
        }
    }
    LaunchedEffect(listState, state.accounts.size, state.endReached, state.errorMessage, isResumed) {
        if (isResumed && state.accounts.isNotEmpty() && !state.endReached && state.errorMessage == null) {
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
                .distinctUntilChanged().collect { lastVisible ->
                    if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                        lastVisible != null && lastVisible >= listState.layoutInfo.totalItemsCount - 4) viewModel.loadMore()
                }
        }
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                expandedHeight = AppTopBarHeight,
                colors = appTopBarColors(scrolled = !state.isLoading && rememberIsScrolled(listState)),
                title = { Text(title, style = MainTopBarTitleStyle) },
                navigationIcon = { AppTopBarBackButton(onClick = onBack) },
            )
        },
    ) { padding ->
        when {
            state.isLoading -> ListLoadingContent(Modifier.fillMaxSize().padding(padding))
            state.errorMessage != null && state.accounts.isEmpty() -> Column(
                Modifier.fillMaxSize().padding(padding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(state.errorMessage?.resolve().orEmpty(), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = viewModel::retry) { Text(stringResource(R.string.action_retry)) }
            }
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(padding.withoutBottomPadding()),
                state = listState,
                contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 8.dp),
            ) {
                if (state.relationshipError != null) item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(state.relationshipError?.resolve().orEmpty(), modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = viewModel::retryRelationships) { Text(stringResource(R.string.action_retry)) }
                    }
                }
                items(state.accounts, key = { it.id }) { account ->
                    val relationship = state.relationships[account.id]
                    AccountListItem(
                        account = account,
                        avatarShape = avatarShape,
                        relationship = relationship,
                        showFollowButton = account.id != state.viewerAccountId,
                        enabled = account.id !in state.mutatingAccountIds,
                        onAccountClick = { onAccountClick(account.id) },
                        onFollowClick = {
                            if (relationship?.following == true) pendingUnfollow = account
                            else viewModel.toggleFollow(account.id)
                        },
                    )
                    HorizontalDivider()
                }
                if (state.accounts.isEmpty()) item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { Text(stringResource(R.string.account_list_empty)) }
                } else if (state.isLoadingMore) item {
                    ListLoadingMoreIndicator()
                } else if (state.errorMessage != null) item {
                    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(state.errorMessage?.resolve().orEmpty(), color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = viewModel::loadMore) { Text(stringResource(R.string.action_retry)) }
                    }
                } else if (!state.endReached) item {
                    TextButton(onClick = viewModel::loadMore, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_load_more)) }
                }
            }
        }
    }
    pendingUnfollow?.let { account ->
        AlertDialog(
            onDismissRequest = { pendingUnfollow = null },
            title = { Text(stringResource(R.string.tag_unfollow_title)) },
            text = { Text(stringResource(R.string.account_unfollow_confirmation, account.displayName.ifBlank { account.accountName })) },
            confirmButton = {
                DestructiveConfirmButton(
                    text = stringResource(R.string.action_unset),
                    onClick = {
                        viewModel.toggleFollow(account.id)
                        pendingUnfollow = null
                    },
                )
            },
            dismissButton = { TextButton(onClick = { pendingUnfollow = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
