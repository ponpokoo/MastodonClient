package io.github.ponpokoo.mastodonclient.feature.profile

import io.github.ponpokoo.mastodonclient.feature.common.UiMessage
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession

import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.ProfileStatusTab
import io.github.ponpokoo.mastodonclient.domain.model.TimelinePage
import io.github.ponpokoo.mastodonclient.domain.model.AccountRelationship
import io.github.ponpokoo.mastodonclient.domain.model.AccountModerationState
import io.github.ponpokoo.mastodonclient.domain.model.ServerAccountSettings
import io.github.ponpokoo.mastodonclient.domain.model.ServerFilter
import io.github.ponpokoo.mastodonclient.domain.repository.AuthRepository
import io.github.ponpokoo.mastodonclient.feature.common.ScreenRepositoryFake
import io.github.ponpokoo.mastodonclient.feature.common.ScreenViewModelTestBase
import io.github.ponpokoo.mastodonclient.feature.common.testAccount
import io.github.ponpokoo.mastodonclient.feature.common.testStatus
import io.github.ponpokoo.mastodonclient.feature.common.testProfile
import io.github.ponpokoo.mastodonclient.feature.common.secondAccount
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountProfileViewModelTest : ScreenViewModelTestBase() {
    private val auth = object : AuthRepository {
        override suspend fun restoreSession() = testAccount
        override suspend fun createAuthorizationUrl(instanceUrl: String) = Result.success("")
        override suspend fun completeAuthorization(callbackUrl: String) = Result.success(testAccount)
        override suspend fun logout() = Unit
    }

    @Test fun headerFollowAndPostMenuUnfollowShareTheUpdatedRelationship() = runTest(dispatcher) {
        var lookups = 0
        val calls = mutableListOf<Pair<String, Boolean>>()
        val repository = object : ScreenRepositoryFake() {
            override suspend fun getProfile(session: AccountSession, accountId: String) =
                Result.success(testProfile().copy(author = testStatus().author.copy(id = accountId), isOwnProfile = false))
            override suspend fun getRelationship(session: AccountSession, accountId: String): Result<AccountRelationship> {
                lookups++
                return Result.success(AccountRelationship())
            }
            override suspend fun setFollowing(session: AccountSession, accountId: String, following: Boolean): Result<AccountRelationship> {
                calls += accountId to following
                return Result.success(AccountRelationship(following = following))
            }
        }
        val viewModel = own(ProfileViewModel(repository, BrowsingSession().apply { activate(testAccount) }, auth, accountId = "author"))
        advanceUntilIdle()
        viewModel.toggleFollow(); advanceUntilIdle()
        assertEquals(UiMessage.Resource(R.string.account_followed), viewModel.uiState.value.message)
        viewModel.loadModerationMenu(); advanceUntilIdle()
        assertTrue(viewModel.uiState.value.relationship!!.following)
        assertTrue(viewModel.moderationMenuState.value.relationship!!.following)
        viewModel.unfollowStatus(testStatus().copy(author = testStatus().author.copy(id = "author")))
        advanceUntilIdle()
        assertEquals(UiMessage.Resource(R.string.account_unfollowed), viewModel.uiState.value.message)
        viewModel.loadModerationMenu(); advanceUntilIdle()
        assertFalse(viewModel.uiState.value.relationship!!.following)
        assertFalse(viewModel.moderationMenuState.value.relationship!!.following)
        assertEquals(listOf("author" to true, "author" to false), calls)
        assertEquals(1, lookups)
    }

    @Test fun headerFollowShowsTheServerResultAfterSuccessAndKeepsErrorsOnFailure() = runTest(dispatcher) {
        var response = CompletableDeferred<Result<AccountRelationship>>()
        val repository = object : ScreenRepositoryFake() {
            override suspend fun getProfileHeader(session: AccountSession, accountId: String) =
                Result.success(testProfile().copy(author = testStatus().author.copy(id = accountId), isOwnProfile = false))
            override suspend fun getRelationship(session: AccountSession, accountId: String) =
                Result.success(AccountRelationship())
            override suspend fun setFollowing(session: AccountSession, accountId: String, following: Boolean) =
                response.await()
        }
        val model = own(ProfileViewModel(repository, BrowsingSession().apply { activate(testAccount) }, auth, accountId = "author"))
        advanceUntilIdle()
        model.clearMessage()
        model.toggleFollow()
        runCurrent()
        assertNull(model.uiState.value.message)
        response.complete(Result.failure(IllegalStateException("offline")))
        advanceUntilIdle()
        assertEquals(UiMessage.Raw("offline"), model.uiState.value.message)
        assertEquals(AccountRelationship(), model.uiState.value.relationship)

        response = CompletableDeferred()
        model.clearMessage()
        model.toggleFollow()
        runCurrent()
        assertNull(model.uiState.value.message)
        response.complete(Result.success(AccountRelationship(requested = true)))
        advanceUntilIdle()
        assertEquals(UiMessage.Resource(R.string.account_follow_request_sent), model.uiState.value.message)
        assertTrue(model.uiState.value.relationship!!.requested)
    }

    @Test fun duplicateProfileListAdditionReplacesSuccessWithAnErrorAndCanBeRetried() = runTest(dispatcher) {
        val calls = mutableListOf<Pair<String, String>>()
        var result = Result.success(Unit)
        val repository = object : ScreenRepositoryFake() {
            override suspend fun getProfileHeader(session: AccountSession, accountId: String) =
                Result.success(testProfile().copy(author = testStatus().author.copy(id = accountId), isOwnProfile = false))
            override suspend fun addAccountToList(session: AccountSession, listId: String, accountId: String): Result<Unit> {
                assertEquals(testAccount, session)
                calls += listId to accountId
                return result
            }
        }
        val model = own(ProfileViewModel(repository, BrowsingSession().apply { activate(testAccount) }, auth, accountId = "author"))
        advanceUntilIdle()
        model.clearMessage()
        model.addProfileToList("friends"); advanceUntilIdle()
        assertEquals(UiMessage.Resource(R.string.list_added), model.uiState.value.message)

        result = Result.failure(IllegalStateException("このリストには追加済みです"))
        model.addProfileToList("friends"); advanceUntilIdle()
        assertEquals(UiMessage.Raw("このリストには追加済みです"), model.uiState.value.message)

        result = Result.success(Unit)
        model.addProfileToList("work"); advanceUntilIdle()
        assertNull(model.uiState.value.profileError)
        assertEquals(UiMessage.Resource(R.string.list_added), model.uiState.value.message)
        assertEquals(listOf("friends" to "author", "friends" to "author", "work" to "author"), calls)
    }

    @Test fun outgoingRequestCancellationRechecksTheRelationshipAndOnlyUnfollowsIfStillPending() = runTest(dispatcher) {
        val pending = AccountRelationship(requested = true)
        val following = AccountRelationship(following = true)
        val neither = AccountRelationship()
        val checks = listOf(Result.success(pending), Result.success(following), Result.success(neither),
            Result.failure(IllegalStateException("関係を取得できませんでした")))
        for (latest in checks) {
            var lookups = 0
            val calls = mutableListOf<Triple<AccountSession, String, Boolean>>()
            val repository = object : ScreenRepositoryFake() {
                override suspend fun getProfileHeader(session: AccountSession, accountId: String) =
                    Result.success(testProfile().copy(author = testStatus().author.copy(id = accountId), isOwnProfile = false))
                override suspend fun getRelationship(session: AccountSession, accountId: String) =
                    if (++lookups == 1) Result.success(pending) else latest
                override suspend fun setFollowing(session: AccountSession, accountId: String, following: Boolean): Result<AccountRelationship> {
                    calls += Triple(session, accountId, following)
                    return Result.success(neither)
                }
            }
            val browsing = BrowsingSession().apply { activate(testAccount) }
            val model = own(ProfileViewModel(repository, browsing, auth, accountId = "author"))
            advanceUntilIdle()
            val key = requireNotNull(model.uiState.value.imageSessionKey)
            model.cancelFollowRequest(key, "author")
            model.cancelFollowRequest(key, "author")
            advanceUntilIdle()

            assertEquals(2, lookups)
            assertEquals(if (latest.getOrNull() == pending) listOf(Triple(testAccount, "author", false)) else emptyList(), calls)
            assertEquals(when (latest.getOrNull()) {
                pending -> neither
                null -> pending
                else -> latest.getOrNull()
            }, model.uiState.value.relationship)
            assertEquals(latest.exceptionOrNull()?.message?.let { UiMessage.Raw(it) }, model.uiState.value.message)
            assertFalse(model.uiState.value.isMutating)
        }
    }

    @Test fun outgoingRequestCancellationDoesNotUnfollowAfterAnAccountSwitch() = runTest(dispatcher) {
        val relationshipCheck = CompletableDeferred<AccountRelationship>()
        val calls = mutableListOf<AccountSession>()
        var readsForFirstAccount = 0
        val pending = AccountRelationship(requested = true)
        val repository = object : ScreenRepositoryFake() {
            override suspend fun getProfileHeader(session: AccountSession, accountId: String) =
                Result.success(testProfile().copy(author = testStatus().author.copy(id = accountId), isOwnProfile = false))
            override suspend fun getRelationship(session: AccountSession, accountId: String) =
                Result.success(if (session == testAccount && ++readsForFirstAccount == 2) {
                    withContext(NonCancellable) { relationshipCheck.await() }
                } else pending)
            override suspend fun setFollowing(session: AccountSession, accountId: String, following: Boolean): Result<AccountRelationship> {
                calls += session
                return Result.success(AccountRelationship())
            }
        }
        val browsing = BrowsingSession().apply { activate(testAccount) }
        val model = own(ProfileViewModel(repository, browsing, auth, accountId = "author"))
        advanceUntilIdle()
        val key = requireNotNull(model.uiState.value.imageSessionKey)
        model.cancelFollowRequest(key, "author")
        runCurrent()
        try {
            browsing.activate(secondAccount.copy(instanceUrl = testAccount.instanceUrl))
            runCurrent()
            model.cancelFollowRequest(key, "author")
        } finally {
            relationshipCheck.complete(pending)
        }
        advanceUntilIdle()
        assertTrue(calls.isEmpty())
        assertEquals(pending, model.uiState.value.relationship)
        assertFalse(model.uiState.value.isMutating)
    }

    @Test fun filterRefreshStaysQuietAndManualRefreshIndicatorStopsOnFailure() = runTest(dispatcher) {
        var finish = CompletableDeferred<Result<TimelinePage>>()
        var calls = 0
        val page = TimelinePage(listOf(testStatus()), null, true)
        val repository = object : ScreenRepositoryFake() {
            override val serverSettings = MutableStateFlow(mapOf(testAccount.sessionId to ServerAccountSettings(
                testAccount.instanceUrl, testAccount.accountId, filters = emptyList())))
            override suspend fun getProfileStatuses(session: AccountSession, accountId: String,
                tab: ProfileStatusTab, maxId: String?) = if (++calls == 1) Result.success(page) else finish.await()
        }
        val model = own(ProfileViewModel(repository, BrowsingSession().apply { activate(testAccount) }, auth, accountId = "author")); advanceUntilIdle()
        repository.serverSettings.value = repository.serverSettings.value.mapValues { (_, saved) ->
            saved.copy(filters = listOf(ServerFilter("filter", "新しいフィルター")))
        }
        runCurrent()
        assertEquals(2, calls)
        assertTrue(model.uiState.value.isRefreshingProfile)
        assertFalse(model.uiState.value.profileTabs.getValue(ProfileStatusTab.Posts).isPullRefreshing)
        finish.complete(Result.success(page)); advanceUntilIdle()
        val preservedPosts = model.uiState.value.profile!!.statuses
        finish = CompletableDeferred()
        model.refreshProfile(); runCurrent()
        assertTrue(model.uiState.value.profileTabs.getValue(ProfileStatusTab.Posts).isPullRefreshing)
        finish.complete(Result.failure(IllegalStateException("offline"))); advanceUntilIdle()
        assertFalse(model.uiState.value.isRefreshingProfile)
        assertFalse(model.uiState.value.profileTabs.getValue(ProfileStatusTab.Posts).isPullRefreshing)
        assertEquals(preservedPosts, model.uiState.value.profile!!.statuses)
    }

    @Test fun paginationFailureSurvivesSnackbarDismissalAndRetriesTheSamePageManually() = runTest(dispatcher) {
        val cursors = mutableListOf<String?>()
        val repository = object : ScreenRepositoryFake() {
            override suspend fun getProfileStatuses(session: AccountSession, accountId: String,
                tab: ProfileStatusTab, maxId: String?): Result<TimelinePage> {
                cursors += maxId
                return when (cursors.size) {
                    1 -> Result.success(TimelinePage(listOf(testStatus("first")), "next", false))
                    2 -> Result.failure(IllegalStateException("offline"))
                    else -> Result.success(TimelinePage(listOf(testStatus("second")), null, true))
                }
            }
        }
        val model = own(ProfileViewModel(repository, BrowsingSession().apply { activate(testAccount) }, auth, accountId = "author"))
        advanceUntilIdle(); model.loadMoreProfileAutomatically(); advanceUntilIdle()
        model.clearMessage()
        model.loadMoreProfileAutomatically(); advanceUntilIdle()
        assertEquals(listOf(null, "next"), cursors)
        assertFalse(model.uiState.value.isLoadingMoreProfile)
        model.retryProfile(); advanceUntilIdle()
        assertEquals(listOf(null, "next", "next"), cursors)
        assertEquals(listOf("first", "second"), model.uiState.value.profile?.statuses?.map { it.statusId })
        assertNull(model.uiState.value.profileTabs[ProfileStatusTab.Posts]?.error)
    }

    @Test fun postsAndPinsAppearTogetherRegardlessOfWhichRequestFinishesFirst() = runTest(dispatcher) {
        for (pinsFirst in listOf(false, true)) {
            val repository = ProfileLoadingRepositoryFake()
            val viewModel = own(ProfileViewModel(repository, BrowsingSession().apply { activate(testAccount) }, auth, accountId = "author"))
            advanceUntilIdle()
            assertTrue(repository.postsRequested && repository.pinsRequested)
            val page = Result.success(TimelinePage(listOf(testStatus("normal")), "next", false))
            val pins = Result.success(listOf(testStatus("pinned")))
            if (pinsFirst) repository.pinned.complete(pins) else repository.posts.complete(page)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.profile!!.statuses.isEmpty())
            assertTrue(viewModel.uiState.value.profile!!.pinnedStatuses.isEmpty())
            assertTrue(viewModel.uiState.value.isLoadingMoreProfile)
            viewModel.loadMoreProfile()
            if (pinsFirst) repository.posts.complete(page) else repository.pinned.complete(pins)
            advanceUntilIdle()
            assertEquals(listOf("normal"), viewModel.uiState.value.profile!!.statuses.map { it.statusId })
            assertEquals(listOf("pinned"), viewModel.uiState.value.profile!!.pinnedStatuses.map { it.statusId })
            assertFalse(viewModel.uiState.value.isLoadingMoreProfile)
        }
    }

    @Test fun pinFailureShowsPostsAndKeepsPreviousPinsOnRefresh() = runTest(dispatcher) {
        val repository = ProfileLoadingRepositoryFake().apply {
            posts.complete(Result.success(TimelinePage(listOf(testStatus()), null, true)))
            pinned.complete(Result.failure(IllegalStateException("pins unavailable")))
        }
        val viewModel = own(ProfileViewModel(repository, BrowsingSession().apply { activate(testAccount) }, auth, accountId = "author"))
        advanceUntilIdle()
        assertEquals(listOf("post"), viewModel.uiState.value.profile!!.statuses.map { it.statusId })
        assertTrue(viewModel.uiState.value.profile!!.pinnedStatuses.isEmpty())
        assertFalse(viewModel.uiState.value.isLoadingMoreProfile)
        repository.pinned = CompletableDeferred(Result.success(listOf(testStatus("pinned"))))
        viewModel.refreshProfile()
        advanceUntilIdle()
        repository.posts = CompletableDeferred(Result.success(TimelinePage(listOf(testStatus("fresh")), null, true)))
        repository.pinned = CompletableDeferred(Result.failure(IllegalStateException("pins unavailable")))
        viewModel.refreshProfile()
        advanceUntilIdle()
        assertEquals(listOf("fresh"), viewModel.uiState.value.profile!!.statuses.map { it.statusId })
        assertEquals(listOf("pinned"), viewModel.uiState.value.profile!!.pinnedStatuses.map { it.statusId })
        assertFalse(viewModel.uiState.value.isRefreshingProfile)
    }

    @Test fun refreshRejectsPostsWaitingForAnOlderPinRequest() = runTest(dispatcher) {
        val repository = object : ProfileLoadingRepositoryFake() {
            override suspend fun getPinnedProfileStatuses(session: AccountSession, accountId: String) =
                withContext(NonCancellable) { super.getPinnedProfileStatuses(session, accountId) }
        }
        repository.posts.complete(Result.success(TimelinePage(listOf(testStatus("old post")), null, true)))
        val oldPins = repository.pinned
        val viewModel = own(ProfileViewModel(repository, BrowsingSession().apply { activate(testAccount) }, auth, accountId = "author"))
        advanceUntilIdle()
        repository.posts = CompletableDeferred(Result.success(TimelinePage(listOf(testStatus("fresh post")), null, true)))
        repository.pinned = CompletableDeferred(Result.success(listOf(testStatus("fresh pin"))))
        viewModel.refreshProfile()
        advanceUntilIdle()
        oldPins.complete(Result.success(listOf(testStatus("old pin"))))
        advanceUntilIdle()
        assertEquals(listOf("fresh post"), viewModel.uiState.value.profile!!.statuses.map { it.statusId })
        assertEquals(listOf("fresh pin"), viewModel.uiState.value.profile!!.pinnedStatuses.map { it.statusId })
    }

    @Test fun muteStopsPendingPaginationAndTabsUntilUnmuteAndRefresh() = runTest(dispatcher) {
        val older = CompletableDeferred<Result<TimelinePage>>()
        val calls = mutableListOf<Pair<ProfileStatusTab, String?>>()
        var lookups = 0
        val repository = object : ScreenRepositoryFake() {
            override val moderation = MutableStateFlow(AccountModerationState())
            override suspend fun getProfile(session: AccountSession, accountId: String) =
                Result.success(testProfile().copy(author = testStatus().author.copy(id = accountId), isOwnProfile = false))
            override suspend fun getRelationship(session: AccountSession, accountId: String): Result<AccountRelationship> {
                lookups++
                return Result.success(moderation.value.relationship(session, accountId) ?: AccountRelationship())
            }
            override suspend fun getProfileStatuses(session: AccountSession, accountId: String, tab: ProfileStatusTab,
                maxId: String?): Result<TimelinePage> {
                calls += tab to maxId
                return if (maxId != null) older.await() else Result.success(TimelinePage(
                    listOf(testStatus().copy(author = testStatus().author.copy(id = accountId))), "older", false))
            }
            override suspend fun setMuted(session: AccountSession, accountId: String, muted: Boolean): Result<AccountRelationship> {
                val relationship = AccountRelationship(muting = muted)
                moderation.value = moderation.value.changed(session, accountId, relationship)
                return Result.success(relationship)
            }
        }
        val viewModel = own(ProfileViewModel(repository, BrowsingSession().apply { activate(testAccount) }, auth, accountId = "author"))
        advanceUntilIdle()
        viewModel.loadModerationMenu(); advanceUntilIdle()
        assertEquals(1, lookups)
        viewModel.loadMoreProfile(); runCurrent()
        assertTrue(viewModel.uiState.value.isLoadingMoreProfile)
        viewModel.setProfileMuted(true); advanceUntilIdle()
        assertTrue(viewModel.uiState.value.profile!!.statuses.isEmpty())
        assertNull(viewModel.uiState.value.profile!!.nextMaxId)
        assertTrue(viewModel.uiState.value.profile!!.endReached)
        assertTrue(viewModel.uiState.value.profileTabs.values.all { it.isLoaded && !it.isLoading && !it.isLoadingMore && !it.isRefreshing })
        assertFalse(viewModel.uiState.value.isLoadingMoreProfile)
        viewModel.loadMoreProfile()
        viewModel.selectProfileTab(ProfileStatusTab.Replies)
        viewModel.refreshProfile(); advanceUntilIdle()
        assertEquals(2, calls.size)
        older.complete(Result.success(TimelinePage(listOf(testStatus("late")), "next", false)))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.profile!!.statuses.isEmpty())
        viewModel.loadModerationMenu(); advanceUntilIdle()
        viewModel.setProfileMuted(false); advanceUntilIdle()
        assertTrue(viewModel.uiState.value.profile!!.statuses.isEmpty())
        viewModel.refreshProfile(); advanceUntilIdle()
        assertEquals(3, calls.size)
        assertEquals(1, viewModel.uiState.value.profile!!.statuses.size)
        assertFalse(viewModel.uiState.value.isRefreshingProfile)
    }

    @Test fun cachedTabsReflectFavouriteAndDeletion() = runTest(dispatcher) {
        val repository = object : ScreenRepositoryFake() {
            override suspend fun getProfileStatuses(session: AccountSession, accountId: String, tab: ProfileStatusTab,
                maxId: String?) = Result.success(TimelinePage(listOf(testStatus()), null, true))
        }
        val viewModel = own(ProfileViewModel(repository, BrowsingSession().apply { activate(testAccount) }, auth, accountId = "author"))
        advanceUntilIdle()
        viewModel.prepareProfileTab(ProfileStatusTab.Replies)
        advanceUntilIdle()
        viewModel.toggleFavourite(testStatus())
        advanceUntilIdle()
        viewModel.selectProfileTab(ProfileStatusTab.Replies)
        assertTrue(viewModel.uiState.value.profile!!.statuses.single().favourited)
        viewModel.deleteStatus(testStatus())
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.profileTabs.values.all { it.statuses.isEmpty() })
    }

    @Test fun preparingTabAndReturningToItKeepsItsPostsAndCursor() = runTest(dispatcher) {
        val calls = mutableListOf<Pair<ProfileStatusTab, String?>>()
        var failRefresh = false
        val repository = object : ScreenRepositoryFake() {
            override suspend fun getProfileStatuses(session: AccountSession, accountId: String, tab: ProfileStatusTab,
                maxId: String?): Result<TimelinePage> {
                calls += tab to maxId
                if (failRefresh && tab == ProfileStatusTab.Replies) return Result.failure(IllegalStateException("refresh failed"))
                return Result.success(TimelinePage(listOf(testStatus(if (maxId == null) tab.name else "older")),
                    if (maxId == null) "next" else "older-cursor", false))
            }
        }
        val viewModel = own(ProfileViewModel(repository, BrowsingSession().apply { activate(testAccount) }, auth, accountId = "author"))
        advanceUntilIdle()
        viewModel.prepareProfileTab(ProfileStatusTab.Replies)
        advanceUntilIdle()
        assertEquals(ProfileStatusTab.Posts, viewModel.uiState.value.profileSelectedTab)
        viewModel.selectProfileTab(ProfileStatusTab.Replies)
        viewModel.loadMoreProfile()
        advanceUntilIdle()
        viewModel.selectProfileTab(ProfileStatusTab.Posts)
        viewModel.selectProfileTab(ProfileStatusTab.Replies)
        advanceUntilIdle()
        assertEquals(3, calls.size)
        assertEquals(listOf("Replies", "older"), viewModel.uiState.value.profile!!.statuses.map { it.statusId })
        assertEquals("older-cursor", viewModel.uiState.value.profile!!.nextMaxId)
        viewModel.refreshProfile()
        advanceUntilIdle()
        assertEquals(4, calls.size)
        assertEquals(listOf("Replies"), viewModel.uiState.value.profile!!.statuses.map { it.statusId })
        assertTrue(viewModel.uiState.value.profileTabs.getValue(ProfileStatusTab.Posts).isLoaded)
        failRefresh = true
        viewModel.refreshProfile()
        advanceUntilIdle()
        viewModel.selectProfileTab(ProfileStatusTab.Posts)
        viewModel.selectProfileTab(ProfileStatusTab.Replies)
        advanceUntilIdle()
        assertEquals(5, calls.size)
        assertEquals(listOf("Replies"), viewModel.uiState.value.profile!!.statuses.map { it.statusId })
        assertFalse(viewModel.uiState.value.isRefreshingProfile)
    }

    @Test fun failedTabLoadDoesNotDisplayThePreviousTabsPostsOrCursor() = runTest(dispatcher) {
        val replies = CompletableDeferred<Result<TimelinePage>>()
        val repository = object : ScreenRepositoryFake() {
            override suspend fun getProfileStatuses(session: AccountSession, accountId: String,
                tab: ProfileStatusTab, maxId: String?): Result<TimelinePage> =
                if (tab == ProfileStatusTab.Replies) replies.await()
                else super.getProfileStatuses(session, accountId, tab, maxId)
        }
        val viewModel = own(ProfileViewModel(repository, BrowsingSession().apply { activate(testAccount) }, auth, accountId = "author"))
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.profile!!.statuses.isEmpty())
        viewModel.selectProfileTab(ProfileStatusTab.Replies)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isLoadingProfile)
        assertTrue(viewModel.uiState.value.profile!!.statuses.isEmpty())
        assertNull(viewModel.uiState.value.profile!!.nextMaxId)
        replies.complete(Result.failure(IllegalStateException("cannot load replies")))
        advanceUntilIdle()
        assertEquals(ProfileStatusTab.Replies, viewModel.uiState.value.profileSelectedTab)
        assertFalse(viewModel.uiState.value.isLoadingProfile)
        assertTrue(viewModel.uiState.value.profile!!.statuses.isEmpty())
    }
}
