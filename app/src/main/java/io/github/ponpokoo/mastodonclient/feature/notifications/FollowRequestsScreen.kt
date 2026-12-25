package io.github.ponpokoo.mastodonclient.feature.notifications

import io.github.ponpokoo.mastodonclient.feature.common.resolve
import io.github.ponpokoo.mastodonclient.feature.common.UiMessage
import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import io.github.ponpokoo.mastodonclient.feature.common.DestructiveConfirmButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ponpokoo.mastodonclient.domain.model.FollowRequestDecision
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.feature.common.AppPullToRefreshBox
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarBackButton
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarHeight
import io.github.ponpokoo.mastodonclient.feature.common.ListLoadingContent
import io.github.ponpokoo.mastodonclient.feature.common.ListLoadingMoreIndicator
import io.github.ponpokoo.mastodonclient.feature.common.MessageContent
import io.github.ponpokoo.mastodonclient.feature.common.appTopBarColors
import io.github.ponpokoo.mastodonclient.feature.common.rememberIsScrolled
import io.github.ponpokoo.mastodonclient.feature.common.withoutBottomPadding
import io.github.ponpokoo.mastodonclient.feature.media.mediaContentInsets
import io.github.ponpokoo.mastodonclient.feature.profile.AccountListItem
import io.github.ponpokoo.mastodonclient.ui.theme.MainTopBarTitleStyle

@Composable
internal fun FollowRequestsScreen(
    viewModel: NotificationsViewModel,
    avatarShape: Shape,
    onBack: () -> Unit,
    onAccountClick: (String) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val generation = uiState.sessionGeneration
    LaunchedEffect(viewModel, generation) { viewModel.loadFollowRequests(generation) }
    FollowRequestsContent(
        state = uiState.followRequests,
        avatarShape = avatarShape,
        sessionGeneration = generation,
        onBack = onBack,
        onAccountClick = onAccountClick,
        onRefresh = { viewModel.loadFollowRequests(generation, refreshing = true) },
        onLoadNext = { viewModel.loadNextFollowRequests(generation) },
        onDecision = { accountId, decision -> viewModel.resolveFollowRequest(generation, accountId, decision) },
    )
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun FollowRequestsContent(
    state: FollowRequestsUiState,
    sessionGeneration: Long,
    avatarShape: Shape,
    onBack: () -> Unit,
    onAccountClick: (String) -> Unit,
    onRefresh: () -> Unit,
    onLoadNext: () -> Unit,
    onDecision: (String, FollowRequestDecision) -> Unit,
) {
    val listState = key(sessionGeneration) { rememberLazyListState() }
    val initialLoading = !state.isLoaded && state.error == null
    val reloadingEmptyList = state.accounts.isEmpty() && state.isLoading && !state.isRefreshing
    val scrolled = !(initialLoading || reloadingEmptyList) && rememberIsScrolled(listState)
    Scaffold(
        contentWindowInsets = mediaContentInsets(),
        topBar = {
            TopAppBar(
                expandedHeight = AppTopBarHeight,
                colors = appTopBarColors(scrolled = scrolled),
                title = { Text(stringResource(R.string.notifications_follow_requests_title), style = MainTopBarTitleStyle) },
                windowInsets = mediaContentInsets().only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
                navigationIcon = { AppTopBarBackButton(onClick = onBack) },
            )
        },
    ) { padding ->
        key(sessionGeneration) {
            AppPullToRefreshBox(
                isRefreshing = state.isRefreshing,
                enabled = state.isLoaded && (!state.isLoading || state.isRefreshing),
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize().padding(padding.withoutBottomPadding()).testTag("follow_requests_screen"),
            ) {
                if (initialLoading || reloadingEmptyList) {
                    ListLoadingContent()
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(state.accounts, key = StatusAuthor::id) { account ->
                            AccountListItem(
                                account = account,
                                avatarShape = avatarShape,
                                relationship = null,
                                showFollowButton = false,
                                enabled = true,
                                onAccountClick = { onAccountClick(account.id) },
                                onFollowClick = {},
                            )
                            FollowRequestActions(
                                account = account,
                                sessionGeneration = sessionGeneration,
                                processing = account.id in state.processingAccountIds,
                                error = state.actionErrors[account.id],
                                onDecision = { onDecision(account.id, it) },
                                modifier = Modifier.padding(start = 72.dp, end = 16.dp, bottom = 4.dp),
                            )
                            HorizontalDivider()
                        }
                        val error = state.error
                        when {
                            state.isLoadingMore -> item { ListLoadingMoreIndicator() }
                            error != null -> item {
                                Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(error.resolve(), color = MaterialTheme.colorScheme.error)
                                    TextButton(onClick = if (state.errorIsPagination) onLoadNext else onRefresh) { Text(stringResource(R.string.action_retry)) }
                                }
                            }
                            !state.isLoading && state.nextMaxId != null -> item {
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    TextButton(onClick = onLoadNext) { Text(stringResource(R.string.action_load_more)) }
                                }
                            }
                            !state.isLoading && state.accounts.isEmpty() -> item {
                                MessageContent(stringResource(R.string.notifications_follow_requests_empty))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun FollowRequestActions(
    account: StatusAuthor,
    sessionGeneration: Long,
    processing: Boolean,
    error: UiMessage?,
    onDecision: (FollowRequestDecision) -> Unit,
    modifier: Modifier = Modifier,
    onOpenList: (() -> Unit)? = null,
) {
    var confirmReject by remember(sessionGeneration, account.id) { mutableStateOf(false) }
    val buttonShapes = ButtonDefaults.shapes(
        shape = CircleShape,
        pressedShape = RoundedCornerShape(10.dp),
    )
    Column(modifier.fillMaxWidth()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onDecision(FollowRequestDecision.Approve) },
                enabled = !processing,
                shapes = buttonShapes,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = Modifier.testTag("follow_request_approve"),
            ) {
                Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.notifications_follow_request_approve))
            }
            FilledTonalButton(
                onClick = { confirmReject = true },
                enabled = !processing,
                shapes = buttonShapes,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = Modifier.testTag("follow_request_reject"),
            ) { Text(stringResource(R.string.notifications_follow_request_reject)) }
        }
        if (error != null) Text(error.resolve(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        if (onOpenList != null) {
            TextButton(
                onClick = onOpenList,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                modifier = Modifier.testTag("notification_follow_requests_link"),
            ) {
                Text(stringResource(R.string.notifications_follow_requests_list))
                Spacer(Modifier.width(2.dp))
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
    if (confirmReject) {
        AlertDialog(
            onDismissRequest = { confirmReject = false },
            title = { Text(stringResource(R.string.notifications_follow_request_reject_title)) },
            text = { Text(stringResource(R.string.notifications_follow_request_reject_confirmation, account.displayName.ifBlank { account.accountName })) },
            confirmButton = {
                DestructiveConfirmButton(
                    text = stringResource(R.string.notifications_follow_request_confirm_reject),
                    onClick = {
                        confirmReject = false
                        onDecision(FollowRequestDecision.Reject)
                    },
                    enabled = !processing,
                    modifier = Modifier.testTag("follow_request_confirm_reject"),
                )
            },
            dismissButton = { TextButton(onClick = { confirmReject = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
