package io.github.ponpokoo.mastodonclient.feature.web

import io.github.ponpokoo.mastodonclient.core.common.runCatchingCancellable
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession
import io.github.ponpokoo.mastodonclient.feature.common.ScreenRepositoryFake
import io.github.ponpokoo.mastodonclient.feature.common.ScreenViewModelTestBase
import io.github.ponpokoo.mastodonclient.feature.common.secondAccount
import io.github.ponpokoo.mastodonclient.feature.common.testAccount
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PostLinkViewModelTest : ScreenViewModelTestBase() {
    private val browsing = BrowsingSession().apply { activate(testAccount) }
    private val mastodonUrl = "https://one.example/@alice/123?from=card#post"
    private val remoteUrl = "https://other.example/@bob/456"
    private val misskeyUrl = "https://notes.example/notes/abc123/"
    private val requests = mutableListOf<Pair<AccountSession, String>>()
    private val results = mutableListOf<String?>()

    @Test
    fun localAndRemotePostsResolveOnTheSelectedServerWithTheirOriginalUrls() = runTest(dispatcher) {
        val model = model { "local-id-${requests.size}" }
        runCurrent()
        for (url in listOf(mastodonUrl, remoteUrl, misskeyUrl)) {
            model.resolve(url, results::add)
            runCurrent()
        }
        assertEquals(listOf(mastodonUrl, remoteUrl, misskeyUrl).map { testAccount to it }, requests)
        assertEquals(listOf("local-id-1", "local-id-2", "local-id-3"), results)
    }

    @Test
    fun ordinaryLinksAndLinksWithoutASessionSkipTheSearch() = runTest(dispatcher) {
        val model = model { error("Unexpected search") }
        runCurrent()
        for (url in listOf("https://x.com/alice/status/123", "https://twitter.com/alice/status/123",
            "https://one.example/@alice", "https://notes.example/docs/notes/abc", "https://notes.example/notes/abc/edit",
            "https://notes.example/notes//abc", "https:///notes/abc", "file://local/notes/abc")) {
            model.resolve(url, results::add)
        }
        assertEquals(List<String?>(8) { null }, results)
        browsing.activate(null)
        runCurrent()
        model.resolve(mastodonUrl, results::add)
        assertEquals(9, results.size)
        assertEquals(null, results.last())
        assertTrue(requests.isEmpty())
    }

    @Test
    fun emptyResultsAndRequestFailuresFallBack() = runTest(dispatcher) {
        val model = model { url ->
            if (url == mastodonUrl) throw IOException("unavailable")
            null
        }
        runCurrent()
        model.resolve(mastodonUrl, results::add)
        runCurrent()
        model.resolve("https://regular.example/notes/about", results::add)
        runCurrent()
        assertEquals(listOf(null, null), results)
        assertEquals(2, requests.size)
    }

    @Test
    fun waitingForAFederatedPostIsBoundedAndCancelsTheRequest() = runTest(dispatcher) {
        var cancelled = false
        val model = model {
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }
        runCurrent()
        model.resolve(mastodonUrl, results::add)
        advanceTimeBy(2_999)
        assertTrue(results.isEmpty())
        advanceTimeBy(1)
        runCurrent()
        assertTrue(cancelled)
        assertEquals(listOf(null), results)
    }

    @Test
    fun switchingAccountsDiscardsEvenAnUncancellableLookup() = runTest(dispatcher) {
        val model = model { url ->
            withContext(NonCancellable) {
                delay(500)
                if (url == mastodonUrl) "old-account-id" else "new-account-id"
            }
        }
        runCurrent()
        model.resolve(mastodonUrl, results::add)
        runCurrent()
        browsing.activate(secondAccount)
        runCurrent()
        model.resolve(remoteUrl, results::add)
        advanceTimeBy(500)
        runCurrent()
        assertEquals(listOf(testAccount to mastodonUrl, secondAccount to remoteUrl), requests)
        assertEquals(listOf("new-account-id"), results)
    }

    @Test
    fun onlyTheLatestTapCanOpenALinkAndLeavingTheScreenCancelsIt() = runTest(dispatcher) {
        val model = model {
            withContext(NonCancellable) {
                delay(500)
                "stale-id"
            }
        }
        runCurrent()
        model.resolve(mastodonUrl, results::add)
        runCurrent()
        model.resolve("https://example.org/", results::add)
        model.resolve(misskeyUrl, results::add)
        runCurrent()
        model.cancelLookup()
        advanceTimeBy(500)
        runCurrent()
        assertEquals(listOf(null), results)
    }

    private fun model(resolve: suspend (String) -> String?) = own(PostLinkViewModel(
        object : ScreenRepositoryFake() {
            override suspend fun resolveStatusUrl(session: AccountSession, url: String): Result<String?> {
                requests += session to url
                return runCatchingCancellable { resolve(url) }
            }
        }, browsing,
    ))
}
