package io.github.ponpokoo.mastodonclient.feature.profile

import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.AccountListPage
import io.github.ponpokoo.mastodonclient.domain.model.AccountRelationship
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.repository.AuthRepository
import io.github.ponpokoo.mastodonclient.feature.common.ScreenRepositoryFake
import io.github.ponpokoo.mastodonclient.feature.common.ScreenViewModelTestBase
import io.github.ponpokoo.mastodonclient.feature.common.UiMessage
import io.github.ponpokoo.mastodonclient.feature.common.testAccount
import io.github.ponpokoo.mastodonclient.feature.common.testStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountListViewModelTest : ScreenViewModelTestBase() {
    private val auth = object : AuthRepository {
        override suspend fun restoreSession() = testAccount
        override suspend fun createAuthorizationUrl(instanceUrl: String) = Result.success("")
        override suspend fun completeAuthorization(callbackUrl: String) = Result.success(testAccount)
        override suspend fun logout() = Unit
    }

    @Test fun followOperationsEmitConfirmedMessagesAndKeepTheExistingError() = runTest(dispatcher) {
        val account = testStatus().author.copy(id = "target")
        val following = AccountRelationship(following = true)
        val requested = AccountRelationship(requested = true)
        val neither = AccountRelationship()
        val calls = mutableListOf<Boolean>()
        var response = CompletableDeferred<Result<AccountRelationship>>()
        val repository = object : ScreenRepositoryFake() {
            override suspend fun getAccountListPage(session: AccountSession, accountId: String, followers: Boolean, maxId: String?) =
                Result.success(AccountListPage(listOf(account), null, true))
            override suspend fun getRelationships(session: AccountSession, accountIds: List<String>) =
                Result.success(mapOf(account.id to neither))
            override suspend fun setFollowing(session: AccountSession, accountId: String, following: Boolean): Result<AccountRelationship> {
                calls += following
                return response.await()
            }
        }
        val model = own(AccountListViewModel("profile", true, repository, auth))
        val messages = mutableListOf<UiMessage>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.messages.collect { messages += it } }
        advanceUntilIdle()
        model.toggleFollow(account.id)
        runCurrent()
        assertTrue(messages.isEmpty())
        response.complete(Result.failure(IllegalStateException("offline")))
        advanceUntilIdle()
        assertEquals(UiMessage.Raw("offline"), model.uiState.value.relationshipError)
        assertEquals(neither, model.uiState.value.relationships[account.id])
        assertTrue(messages.isEmpty())

        for (relationship in listOf(following, neither, requested)) {
            response = CompletableDeferred(Result.success(relationship))
            model.toggleFollow(account.id)
            advanceUntilIdle()
            assertEquals(relationship, model.uiState.value.relationships[account.id])
        }
        assertEquals(listOf(true, true, false, true), calls)
        assertEquals(listOf(UiMessage.Resource(R.string.account_followed),
            UiMessage.Resource(R.string.account_unfollowed), UiMessage.Resource(R.string.account_follow_request_sent)), messages)
    }
}
