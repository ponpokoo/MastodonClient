package io.github.ponpokoo.mastodonclient.feature.notifications

import io.github.ponpokoo.mastodonclient.domain.model.AccountListPage
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.CachedNotifications
import io.github.ponpokoo.mastodonclient.domain.model.FollowRequestDecision
import io.github.ponpokoo.mastodonclient.domain.model.NotificationCategory
import io.github.ponpokoo.mastodonclient.domain.model.NotificationPage
import io.github.ponpokoo.mastodonclient.domain.model.RequestException
import io.github.ponpokoo.mastodonclient.domain.model.RequestFailure
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.TimelineNotification
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStreamEvent
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession
import io.github.ponpokoo.mastodonclient.feature.common.ScreenRepositoryFake
import io.github.ponpokoo.mastodonclient.feature.common.ScreenViewModelTestBase
import io.github.ponpokoo.mastodonclient.feature.common.secondAccount
import io.github.ponpokoo.mastodonclient.feature.common.testAccount
import io.github.ponpokoo.mastodonclient.feature.common.testNotification
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FollowRequestsViewModelTest : ScreenViewModelTestBase() {
    private val alice = StatusAuthor("alice-id", "Alice", "alice", "")
    private val bob = StatusAuthor("bob-id", "Bob", "bob", "")
    private val aliceRequest = followRequest(alice, "request-alice")
    private val bobRequest = followRequest(bob, "request-bob")

    @Test fun approvalFromNotificationUpdatesBothListsAndRefreshesForTheFollowNotification() = runTest(dispatcher) {
        val completion = CompletableDeferred<Result<Unit>>()
        val follow = aliceRequest.copy(id = "follow-alice", type = "follow")
        val repository = FollowRequestRepository().apply {
            pending = listOf(alice, bob)
            notifications = listOf(aliceRequest, bobRequest)
            onResolve = { completion.await() }
        }
        val browsing = BrowsingSession().apply { activate(testAccount) }
        val model = own(NotificationsViewModel(repository, browsing))
        val generation = browsing.snapshot.value.generation
        advanceUntilIdle()
        model.onLatestNotificationsShown(setOf(aliceRequest.id), allNotificationsShown = true)
        model.loadFollowRequests(generation)
        advanceUntilIdle()
        assertEquals(listOf(alice, bob), model.uiState.value.followRequests.accounts)

        model.resolveFollowRequest(generation, alice.id, FollowRequestDecision.Approve, aliceRequest.id)
        runCurrent()
        model.resolveFollowRequest(generation, alice.id, FollowRequestDecision.Reject)
        assertEquals(setOf(alice.id), model.uiState.value.followRequests.processingAccountIds)
        repository.notifications = listOf(follow, bobRequest)
        completion.complete(Result.success(Unit))
        advanceUntilIdle()

        assertEquals(listOf(Triple(testAccount, alice.id, FollowRequestDecision.Approve)), repository.decisions)
        assertEquals(listOf(bob), model.uiState.value.followRequests.accounts)
        assertEquals(listOf(follow.id, bobRequest.id), model.uiState.value.notifications.map { it.id })
        assertEquals(listOf(follow.id, bobRequest.id), repository.cache.map { it.id })
        assertEquals(listOf(testAccount to alice.id), repository.cacheRemovals)
        assertTrue(model.uiState.value.followRequests.processingAccountIds.isEmpty())
        assertEquals(listOf(testAccount.sessionId to aliceRequest.id), repository.markers)
    }

    @Test fun rejectionFromPendingListRemovesRequestsFromDelayedCacheAndRestButAllowsANewRequest() = runTest(dispatcher) {
        val readCache = CompletableDeferred<CachedNotifications>()
        val refreshPending = CompletableDeferred<Result<AccountListPage>>()
        val olderAliceRequest = aliceRequest.copy(id = "older-alice-request")
        val ordinary = testNotification("mention-alice").copy(account = alice)
        val repository = FollowRequestRepository().apply {
            pending = listOf(alice, bob)
            notifications = listOf(aliceRequest, bobRequest, ordinary)
            cache = listOf(olderAliceRequest, bobRequest, ordinary)
            onReadCache = { readCache.await() }
        }
        val browsing = BrowsingSession().apply { activate(testAccount) }
        val model = own(NotificationsViewModel(repository, browsing))
        val generation = browsing.snapshot.value.generation
        runCurrent()
        model.loadFollowRequests(generation)
        runCurrent()
        repository.onLoad = { refreshPending.await() }
        model.loadFollowRequests(generation)
        runCurrent()
        model.resolveFollowRequest(generation, alice.id, FollowRequestDecision.Reject)
        runCurrent()
        assertEquals(listOf(bobRequest, ordinary), repository.cache)
        readCache.complete(CachedNotifications(listOf(olderAliceRequest, bobRequest, ordinary)))
        refreshPending.complete(Result.success(AccountListPage(listOf(alice, bob), null, true)))
        advanceUntilIdle()
        assertEquals(listOf(bobRequest.id, ordinary.id), model.uiState.value.notifications.map { it.id })
        assertEquals(listOf(bob), model.uiState.value.followRequests.accounts)

        val newRequest = aliceRequest.copy(id = "new-alice-request")
        for (notification in listOf(olderAliceRequest, newRequest)) {
            browsing.publish(browsing.snapshot.value, BrowsingSession.Change.Stream(TimelineStreamEvent.NotificationReceived(notification)))
        }
        repository.onLoad = { Result.success(AccountListPage(listOf(alice, bob), null, true)) }
        model.loadFollowRequests(generation)
        advanceUntilIdle()
        assertEquals(setOf(newRequest.id), model.uiState.value.pendingNewNotificationIds)
        assertEquals(setOf(newRequest.id, bobRequest.id, ordinary.id), repository.cache.map { it.id }.toSet())
        assertEquals(listOf(alice, bob), model.uiState.value.followRequests.accounts)
    }

    @Test fun aCancelledCacheWriteCannotRestoreAResolvedRequest() = runTest(dispatcher) {
        val release = CompletableDeferred<Unit>()
        val repository = FollowRequestRepository().apply {
            pending = listOf(alice)
            notifications = listOf(aliceRequest)
            beforeCacheWrite = { withContext(NonCancellable) { release.await() } }
        }
        val browsing = BrowsingSession().apply { activate(testAccount) }
        val model = own(NotificationsViewModel(repository, browsing))
        val generation = browsing.snapshot.value.generation
        runCurrent()
        model.loadFollowRequests(generation)
        runCurrent()
        try {
            model.resolveFollowRequest(generation, alice.id, FollowRequestDecision.Reject)
            runCurrent()
            assertTrue(model.uiState.value.notifications.isEmpty())
            assertTrue(repository.cacheRemovals.isEmpty())
        } finally {
            release.complete(Unit)
        }
        advanceUntilIdle()
        assertEquals(listOf(testAccount to alice.id), repository.cacheRemovals)
        assertTrue(repository.cache.isEmpty())
    }

    @Test fun failedDecisionsKeepTheRowButNotFoundRemovesItAndReloadsPendingRequests() = runTest(dispatcher) {
        val repository = FollowRequestRepository().apply {
            pending = listOf(alice)
            notifications = listOf(aliceRequest)
            onResolve = { Result.failure(IOException("offline")) }
        }
        val browsing = BrowsingSession().apply { activate(testAccount) }
        val model = own(NotificationsViewModel(repository, browsing))
        val generation = browsing.snapshot.value.generation
        advanceUntilIdle()
        model.loadFollowRequests(generation)
        advanceUntilIdle()
        model.resolveFollowRequest(generation, alice.id, FollowRequestDecision.Reject)
        advanceUntilIdle()
        assertEquals(listOf(aliceRequest), model.uiState.value.notifications)
        assertEquals(listOf(alice), model.uiState.value.followRequests.accounts)
        assertNotNull(model.uiState.value.followRequests.actionErrors[alice.id])
        assertTrue(repository.cacheRemovals.isEmpty())

        repository.pending = listOf(bob)
        repository.onResolve = { Result.failure(RequestException(RequestFailure.NotFound, "HTTP 404", IOException())) }
        model.resolveFollowRequest(generation, alice.id, FollowRequestDecision.Reject)
        advanceUntilIdle()
        assertEquals(listOf(null, null), repository.cursors)
        assertEquals(listOf(bob), model.uiState.value.followRequests.accounts)
        assertNull(model.uiState.value.followRequests.actionErrors[alice.id])
        assertTrue(model.uiState.value.notifications.isEmpty())
        assertTrue(repository.cache.isEmpty())
    }

    @Test fun accountSwitchDiscardsOldConfirmationAndLateDecisionEvenAfterSwitchingBack() = runTest(dispatcher) {
        val completion = CompletableDeferred<Result<Unit>>()
        val repository = FollowRequestRepository().apply {
            pending = listOf(alice)
            notifications = listOf(aliceRequest)
            onResolve = { withContext(NonCancellable) { completion.await() } }
        }
        val browsing = BrowsingSession().apply { activate(testAccount) }
        val model = own(NotificationsViewModel(repository, browsing))
        val oldGeneration = browsing.snapshot.value.generation
        advanceUntilIdle()
        model.resolveFollowRequest(oldGeneration, alice.id, FollowRequestDecision.Reject, aliceRequest.id)
        runCurrent()
        try {
            browsing.activate(secondAccount)
            runCurrent()
            browsing.activate(testAccount)
            runCurrent()
            model.resolveFollowRequest(oldGeneration, alice.id, FollowRequestDecision.Approve, aliceRequest.id)
        } finally {
            completion.complete(Result.success(Unit))
        }
        advanceUntilIdle()
        assertEquals(listOf(Triple(testAccount, alice.id, FollowRequestDecision.Reject)), repository.decisions)
        assertEquals(listOf(aliceRequest), model.uiState.value.notifications)
        assertTrue(model.uiState.value.followRequests.processingAccountIds.isEmpty())
        assertTrue(repository.cacheRemovals.isEmpty())
    }

    @Test fun pendingPaginationDeduplicatesAccountsAndStopsOnARepeatedCursor() = runTest(dispatcher) {
        val repository = FollowRequestRepository().apply {
            onLoad = { cursor ->
                Result.success(AccountListPage(if (cursor == null) listOf(alice) else listOf(alice, bob),
                    nextMaxId = "request-cursor", endReached = false))
            }
        }
        val browsing = BrowsingSession().apply { activate(testAccount) }
        val model = own(NotificationsViewModel(repository, browsing))
        val generation = browsing.snapshot.value.generation
        advanceUntilIdle()
        model.loadFollowRequests(generation)
        advanceUntilIdle()
        model.loadNextFollowRequests(generation)
        advanceUntilIdle()
        model.loadNextFollowRequests(generation)
        assertEquals(listOf(null, "request-cursor"), repository.cursors)
        assertEquals(listOf(alice, bob), model.uiState.value.followRequests.accounts)
        assertNull(model.uiState.value.followRequests.nextMaxId)
        assertFalse(model.uiState.value.followRequests.isLoadingMore)
    }

    private fun followRequest(account: StatusAuthor, id: String) =
        testNotification(id).copy(type = "follow_request", account = account, status = null)

    private class FollowRequestRepository : ScreenRepositoryFake() {
        var pending = emptyList<StatusAuthor>()
        var notifications = emptyList<TimelineNotification>()
        var cache = emptyList<TimelineNotification>()
        var onLoad: suspend (String?) -> Result<AccountListPage> = { Result.success(AccountListPage(pending, null, true)) }
        var onReadCache: suspend () -> CachedNotifications = { CachedNotifications(cache) }
        var onResolve: suspend () -> Result<Unit> = { Result.success(Unit) }
        var beforeCacheWrite: suspend () -> Unit = {}
        val cursors = mutableListOf<String?>()
        val decisions = mutableListOf<Triple<AccountSession, String, FollowRequestDecision>>()
        val cacheRemovals = mutableListOf<Pair<AccountSession, String>>()

        override suspend fun getFollowRequests(session: AccountSession, maxId: String?): Result<AccountListPage> {
            cursors += maxId
            return onLoad(maxId)
        }

        override suspend fun resolveFollowRequest(session: AccountSession, accountId: String, decision: FollowRequestDecision): Result<Unit> {
            decisions += Triple(session, accountId, decision)
            return onResolve()
        }

        override suspend fun getNotifications(session: AccountSession, maxId: String?, limit: Int) =
            Result.success(NotificationPage(notifications, null, true))

        override suspend fun getCachedNotifications(session: AccountSession) = Result.success(onReadCache())

        override suspend fun cacheNotificationCategory(session: AccountSession, category: NotificationCategory,
            notifications: List<TimelineNotification>): Result<Unit> {
            beforeCacheWrite()
            cache = notifications
            return Result.success(Unit)
        }

        override suspend fun deleteCachedFollowRequestNotifications(session: AccountSession, accountId: String): Result<Set<String>> {
            cacheRemovals += session to accountId
            val ids = cache.filter { it.type == "follow_request" && it.account.id == accountId }.map { it.id }.toSet()
            cache = cache.filterNot { it.id in ids }
            return Result.success(ids)
        }
    }
}
