package io.github.ponpokoo.mastodonclient.feature.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.domain.model.FollowRequestDecision
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.domain.model.TimelineNotification
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.model.isFollowRequest
import io.github.ponpokoo.mastodonclient.feature.common.ListLoadingContent
import io.github.ponpokoo.mastodonclient.feature.common.ListLoadingMoreIndicator
import io.github.ponpokoo.mastodonclient.feature.common.MessageContent
import io.github.ponpokoo.mastodonclient.feature.common.resolve
import io.github.ponpokoo.mastodonclient.feature.status.StatusActions
import io.github.ponpokoo.mastodonclient.feature.status.StatusCard
import io.github.ponpokoo.mastodonclient.feature.status.StatusDisplayPreferences
import io.github.ponpokoo.mastodonclient.notification.NotificationOpenDrawTrace

@Composable
internal fun NotificationListPage(
    filter: NotificationFilter,
    listState: LazyListState,
    state: NotificationsUiState,
    preferences: AppPreferences,
    allRows: List<NotificationDisplayRow>,
    overlayPadding: Dp,
    bottomPadding: Dp,
    highlightedBackground: Color,
    openDrawTrace: NotificationOpenDrawTrace?,
    isPullRefreshing: Boolean,
    statusActions: StatusActions,
    displayPreferences: StatusDisplayPreferences,
    onStatusClick: (String) -> Unit,
    onAccountClick: (String) -> Unit,
    onMediaClick: (List<MediaAttachment>, Int) -> Unit,
    onOpenLink: (String) -> Unit,
    onMoreClick: (TimelineStatus, Boolean) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenFollowRequests: (() -> Unit)?,
    onFollowRequestDecision: ((Long, String, FollowRequestDecision, String) -> Unit)?,
) {
    val pageState = state.forCategory(filter)
    val filteredNotifications = pageState.notifications.filter(filter::includes)
    val displayRows = remember(filteredNotifications, filter, allRows) {
        notificationRowsForCategory(filteredNotifications, filter, allRows)
    }
    val supported = state.canExplore(filter)
    val checkingCapabilities = !supported && state.isCheckingCapabilities
    val initialLoading = supported && !pageState.isInitialPageLoaded &&
        filteredNotifications.isEmpty() && pageState.notificationsError == null
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().testTag("notifications_list_${filter.name.lowercase()}"),
            state = listState, contentPadding = PaddingValues(top = overlayPadding, bottom = bottomPadding)) {
            if (!supported && !checkingCapabilities) item(contentType = "message") {
                MessageContent(stringResource(R.string.notifications_type_unsupported))
            }
            else if (supported && !initialLoading && filteredNotifications.isEmpty() && pageState.notificationsError == null) item(contentType = "message") {
                MessageContent(when {
                    pageState.notificationsEndReached -> stringResource(R.string.notifications_type_empty)
                    else -> stringResource(R.string.notifications_type_page_empty)
                })
            }
            items(
                if (supported) displayRows else emptyList(),
                key = NotificationDisplayRow::key,
                contentType = { row ->
                    when {
                        row.latest.replyStatus() != null -> "reply_status"
                        row.grouped -> "grouped_notification"
                        else -> "notification"
                    }
                },
            ) { row ->
                val notification = row.latest
                val replyStatus = notification.replyStatus()
                val rowTrace = if (openDrawTrace != null && filter == NotificationFilter.All) {
                    val target = openDrawTrace.targetId in row.notificationIds
                    Modifier.drawWithContent {
                        drawContent()
                        if (listState.layoutInfo.visibleItemsInfo.any { it.key == row.key }) {
                            openDrawTrace.onRowDrawn(target, pageState.isInitialPageLoaded)
                        }
                    }
                } else Modifier
                Column(Modifier.fillMaxWidth().then(rowTrace).background(
                    if (row.notificationIds.any(state.highlightedNotificationIds::contains)) highlightedBackground
                    else MaterialTheme.colorScheme.surface,
                ).then(if (row.grouped) Modifier.testTag("notification_grouped_row") else Modifier)) {
                    if (replyStatus != null) {
                        Row(
                            Modifier.fillMaxWidth()
                                .padding(start = NotificationTypeStart, end = NotificationMargin, top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            NotificationTypeIcon(Icons.AutoMirrored.Filled.Reply, stringResource(R.string.action_reply), notification.type)
                            Spacer(Modifier.width(NotificationTypeGap))
                            Text(stringResource(R.string.action_reply), style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusCard(
                            status = replyStatus,
                            onStatusClick = onStatusClick,
                            onAuthorClick = onAccountClick,
                            onMediaClick = onMediaClick,
                            onOpenLink = onOpenLink,
                            actions = statusActions,
                            onMoreClick = onMoreClick,
                            onUnavailableAction = {},
                            preferences = displayPreferences,
                            topPadding = 6.dp,
                        )
                    } else {
                        if (row.grouped) GroupedNotificationHeader(row, onAccountClick, preferences.timelineDisplay.avatarIconShape)
                        else NotificationHeader(notification, onAccountClick, preferences.timelineDisplay.avatarIconShape)
                        if (notification.isFollowRequest && onFollowRequestDecision != null) {
                            FollowRequestActions(
                                account = notification.account,
                                sessionGeneration = state.sessionGeneration,
                                processing = notification.account.id in state.followRequests.processingAccountIds,
                                error = state.followRequests.actionErrors[notification.account.id],
                                onDecision = { decision ->
                                    onFollowRequestDecision(state.sessionGeneration, notification.account.id, decision, notification.id)
                                },
                                onOpenList = onOpenFollowRequests,
                                modifier = Modifier.padding(start = NotificationNameStart, end = NotificationMargin, bottom = 4.dp),
                            )
                        }
                        notification.status?.let {
                            NotificationStatusQuote(
                                status = it,
                                onStatusClick = onStatusClick,
                                onMoreClick = onMoreClick,
                                preferences = preferences.timelineDisplay,
                            )
                        }
                    }
                    HorizontalDivider()
                }
            }
            if (supported && pageState.isLoadingMoreNotifications && !initialLoading && !isPullRefreshing) {
                item(contentType = "loading_more") { ListLoadingMoreIndicator() }
            } else if (supported && pageState.notificationsError != null) {
                item(contentType = "error") {
                    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            pageState.notificationsError.resolve(),
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                        TextButton(onClick = if (pageState.notificationsErrorIsPagination) onLoadMore else onRefresh) {
                            Text(stringResource(R.string.action_retry))
                        }
                    }
                }
            } else if (supported && !pageState.isLoadingNotifications && !pageState.notificationsEndReached && pageState.notificationsNextMaxId != null) {
                item(contentType = "load_more") {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TextButton(onClick = onLoadMore) { Text(stringResource(R.string.action_load_more)) }
                    }
                }
            }
        }
        if ((checkingCapabilities && !isPullRefreshing) || initialLoading) {
            ListLoadingContent(label = if (checkingCapabilities) stringResource(R.string.notifications_capabilities_loading) else stringResource(R.string.status_loading))
        }
    }
}

private fun TimelineNotification.replyStatus(): TimelineStatus? =
    status?.takeIf { type.equals("mention", ignoreCase = true) || type.equals("reply", ignoreCase = true) }
