package io.github.ponpokoo.mastodonclient

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.feature.common.toShape
import io.github.ponpokoo.mastodonclient.domain.model.AccountRelationship
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.FollowRequestDecision
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.TimelineNotification
import io.github.ponpokoo.mastodonclient.domain.model.TimelinePage
import io.github.ponpokoo.mastodonclient.domain.model.UserProfile
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession
import io.github.ponpokoo.mastodonclient.feature.common.ScreenViewModelFactory
import io.github.ponpokoo.mastodonclient.feature.notifications.FollowRequestsContent
import io.github.ponpokoo.mastodonclient.feature.notifications.FollowRequestsUiState
import io.github.ponpokoo.mastodonclient.feature.notifications.NotificationDisplaySettings
import io.github.ponpokoo.mastodonclient.feature.notifications.NotificationFilter
import io.github.ponpokoo.mastodonclient.feature.notifications.NotificationsContent
import io.github.ponpokoo.mastodonclient.feature.notifications.NotificationsUiState
import io.github.ponpokoo.mastodonclient.feature.profile.AccountProfileScreen
import io.github.ponpokoo.mastodonclient.feature.profile.ProfileViewModel
import io.github.ponpokoo.mastodonclient.ui.theme.MastodonClientTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FollowRequestsDeviceTest {
    @get:Rule val rule = createComposeRule()
    private val account = StatusAuthor("alice", "申請した人", "alice@example.test", "")
    private val request = TimelineNotification("request", "follow_request", "2026-11-24T00:00:00Z", account, null)

    @Test fun requestRowProvidesApprovalRejectionAndListShortcutWhileMenuWorksWithNoRequestRows() {
        val notifications = mutableStateOf(listOf(request))
        val decisions = mutableListOf<FollowRequestDecision>()
        var openedList = 0
        var openedProfile: String? = null
        rule.setContent {
            MastodonClientTheme {
                Column {
                    NotificationDisplaySettings(grouped = false, onOpenFollowRequests = { openedList++ }, onGroupedChange = {})
                    NotificationsContent(
                        state = NotificationsUiState(notifications = notifications.value, sessionGeneration = 4,
                            isInitialPageLoaded = true, notificationsEndReached = true),
                        padding = PaddingValues(), onRefresh = {}, onLoadMore = {}, onStatusClick = {},
                        onOpenLink = {}, onReply = {}, onBoost = {}, onFavourite = {}, onBookmark = {}, onReact = { _, _ -> },
                        onAccountClick = { openedProfile = it }, onMediaClick = { _, _ -> }, preferences = AppPreferences(),
                        listStates = List(3) { rememberLazyListState() }, selectedFilter = NotificationFilter.All,
                        onSelectFilter = {}, newNoticeMessage = null, onNewNoticeClick = null,
                        onOpenFollowRequests = { openedList++ },
                        onFollowRequestDecision = { generation, accountId, decision, notificationId ->
                            assertEquals(4L, generation)
                            assertEquals(account.id, accountId)
                            assertEquals(request.id, notificationId)
                            decisions += decision
                        },
                    )
                }
            }
        }
        val nameStart = rule.onNodeWithText(account.displayName, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.left
        for (tag in listOf("follow_request_approve", "notification_follow_requests_link")) {
            assertEquals(nameStart, rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.left, 2f)
        }
        rule.onNodeWithText(account.displayName).performClick()
        rule.onNodeWithTag("notification_follow_requests_link").performClick()
        rule.runOnIdle {
            assertEquals(1, openedList)
            assertEquals(account.id, openedProfile)
        }
        rule.onNodeWithTag("follow_request_reject").performClick()
        rule.onNodeWithText(appString(R.string.action_cancel)).performClick()
        rule.runOnIdle { assertEquals(emptyList<FollowRequestDecision>(), decisions) }
        rule.onNodeWithTag("follow_request_reject").performClick()
        rule.onNodeWithTag("follow_request_confirm_reject").performClick()
        rule.onNodeWithTag("follow_request_approve").performClick()
        rule.runOnIdle {
            assertEquals(listOf(FollowRequestDecision.Reject, FollowRequestDecision.Approve), decisions)
            notifications.value = emptyList()
        }
        rule.onNodeWithTag("notification_follow_requests_link").assertDoesNotExist()
        rule.onNodeWithTag("notification_display_settings").performClick()
        rule.onNodeWithTag("notification_follow_requests_menu").performClick()
        rule.runOnIdle { assertEquals(2, openedList) }
    }

    @Test fun pendingListUsesTheSameConfirmationAndDisablesTheBusyApplicantsActions() {
        val state = mutableStateOf(FollowRequestsUiState(accounts = listOf(account), isLoaded = true))
        val decisions = mutableListOf<Pair<String, FollowRequestDecision>>()
        rule.setContent {
            MastodonClientTheme {
                FollowRequestsContent(state.value, 1, AppPreferences().timelineDisplay.avatarIconShape.toShape(),
                    onBack = {}, onAccountClick = {}, onRefresh = {}, onLoadNext = {},
                    onDecision = { accountId, decision -> decisions += accountId to decision })
            }
        }
        rule.onNodeWithTag("follow_request_reject").performClick()
        rule.onNodeWithTag("follow_request_confirm_reject").performClick()
        rule.onNodeWithTag("follow_request_approve").performClick()
        rule.runOnIdle {
            assertEquals(listOf(account.id to FollowRequestDecision.Reject, account.id to FollowRequestDecision.Approve), decisions)
            state.value = state.value.copy(processingAccountIds = setOf(account.id))
        }
        rule.onNodeWithTag("follow_request_reject").assertIsNotEnabled()
        rule.onNodeWithTag("follow_request_approve").assertIsNotEnabled()
        rule.runOnIdle { state.value = state.value.copy(accounts = emptyList(), processingAccountIds = emptySet()) }
        rule.onNodeWithText(appString(R.string.notifications_follow_requests_empty)).assertExists()
    }

    @Test fun profileCancellationOnlyChangesTheOutgoingRelationshipAfterConfirmation() {
        val session = AccountSession("session", "https://example.test", "me", "me", "Me", "", "fake-token")
        val browsing = BrowsingSession().apply { activate(session) }
        var unfollows = 0
        val repository = object : TimelineRepository {
            override suspend fun getHomeTimeline(session: AccountSession, maxId: String?, limit: Int) =
                Result.success(TimelinePage(emptyList(), null, true))
            override suspend fun getProfileHeader(session: AccountSession, accountId: String) =
                Result.success(UserProfile(account, "", "", 0, 0, 0, emptyList(), locked = true, endReached = true))
            override suspend fun getRelationship(session: AccountSession, accountId: String) =
                Result.success(AccountRelationship(requested = true))
            override suspend fun setFollowing(session: AccountSession, accountId: String, following: Boolean): Result<AccountRelationship> {
                assertEquals(false, following)
                assertEquals(account.id, accountId)
                unfollows++
                return Result.success(AccountRelationship())
            }
        }
        rule.setContent {
            MastodonClientTheme {
                val model: ProfileViewModel = viewModel(factory = ScreenViewModelFactory {
                    ProfileViewModel(repository, browsing, accountId = account.id)
                })
                AccountProfileScreen(model, openEditor = false, preferences = AppPreferences(),
                    onBack = {}, onStatusClick = {}, onReply = {}, onQuote = { _, _ -> }, onOpenLink = {},
                    onAccountClick = {}, onMediaClick = { _, _ -> }, onFollowers = {}, onFollowing = {},
                    onOpenLists = {}, onOpenBookmarks = {}, onOpenFavourites = {}, onEditStatus = {})
            }
        }
        rule.onNodeWithText(appString(R.string.account_follow_requested)).performClick()
        rule.onNodeWithText(appString(R.string.action_cancel)).performClick()
        rule.runOnIdle { assertEquals(0, unfollows) }
        rule.onNodeWithText(appString(R.string.account_follow_requested)).performClick()
        rule.onNodeWithText(appString(R.string.action_retract)).performClick()
        rule.onNodeWithText(appString(R.string.account_follow_request)).assertExists()
        rule.runOnIdle { assertEquals(1, unfollows) }
    }
}
