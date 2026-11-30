package io.github.ponpokoo.mastodonclient.feature.common

import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.RequestException
import io.github.ponpokoo.mastodonclient.domain.model.RequestFailure
import io.github.ponpokoo.mastodonclient.domain.model.StatusTranslation
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStreamEvent
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession
import io.github.ponpokoo.mastodonclient.feature.status.StatusTranslationViewModel
import io.github.ponpokoo.mastodonclient.feature.status.TranslationKey
import io.github.ponpokoo.mastodonclient.feature.status.TranslationTarget
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StatusTranslationViewModelTest : ScreenViewModelTestBase() {
    private val post = testStatus().copy(language = "zh", contentHtml = "<p>直</p>")
    private val target = TranslationTarget("ja-JP", followsDevice = true)
    private val pairs = mapOf("zh" to listOf("ja"), "und" to listOf("ja"))
    private val translated = StatusTranslation("<p>まっすぐ</p>", "ja", "zh", "LibreTranslate")

    @Test fun eligibilityRespectsVisibilityKnownPairsAndServerAutodetection() {
        assertEquals("ja", target.requestLanguageFor(post, pairs))
        assertEquals("ja", target.requestLanguageFor(post.copy(visibility = "unlisted"), null))
        assertNull(target.requestLanguageFor(post.copy(visibility = "private"), pairs))
        assertNull(target.requestLanguageFor(post.copy(visibility = "direct"), pairs))
        assertNull(target.requestLanguageFor(post.copy(language = "ja"), null))
        assertNull(target.requestLanguageFor(post, mapOf("zh" to listOf("en"))))
        assertNull(target.requestLanguageFor(post, emptyMap()))
        assertNull(target.requestLanguageFor(post.copy(language = null), null))
        assertEquals("ja", target.requestLanguageFor(post.copy(language = "und"), pairs))
        assertNull(TranslationTarget("ja-JP", followsDevice = false).requestLanguageFor(post, pairs))
    }

    @Test fun boostUsesOriginalIdAndTogglingReusesTranslationUntilEdited() = runTest(dispatcher) {
        val calls = mutableListOf<Pair<String, String>>()
        val response = CompletableDeferred<Result<StatusTranslation>>()
        val repository = object : ScreenRepositoryFake() {
            override suspend fun translateStatus(session: AccountSession, statusId: String, language: String): Result<StatusTranslation> {
                calls += statusId to language
                return response.await()
            }
        }
        val browsing = BrowsingSession().apply { activate(testAccount) }
        val model = own(StatusTranslationViewModel(repository, browsing))
        val snapshot = browsing.snapshot.value
        val boost = post.copy(timelineId = "boost")
        runCurrent()
        model.translate(snapshot, boost, target, pairs)
        model.translate(snapshot, post, target, pairs)
        runCurrent()
        assertEquals(listOf(post.statusId to "ja"), calls)
        assertNull(model.state.value.entries.getValue(post.statusId).result)
        response.complete(Result.success(translated))
        runCurrent()
        val key = TranslationKey(post, target)
        assertEquals(translated, model.state.value.entries.getValue(post.statusId).result)
        model.showOriginal(snapshot, key)
        assertFalse(model.state.value.entries.getValue(post.statusId).showingTranslation)
        model.translate(snapshot, post, target, pairs)
        runCurrent()
        assertTrue(model.state.value.entries.getValue(post.statusId).showingTranslation)
        assertEquals(1, calls.size)
        browsing.publish(snapshot, BrowsingSession.Change.Stream(
            TimelineStreamEvent.StatusAdded(post.copy(contentHtml = "edited"), isEdit = true),
        ))
        runCurrent()
        assertTrue(model.state.value.entries.isEmpty())
    }

    @Test fun oldResponsesAndCallbacksDoNotAffectNewAccountsOrTargets() = runTest(dispatcher) {
        val old = CompletableDeferred<Result<StatusTranslation>>()
        val new = CompletableDeferred<Result<StatusTranslation>>()
        var calls = 0
        val repository = object : ScreenRepositoryFake() {
            override suspend fun translateStatus(session: AccountSession, statusId: String, language: String) =
                withContext(NonCancellable) { (if (++calls == 1) old else new).await() }
        }
        val browsing = BrowsingSession().apply { activate(testAccount) }
        val model = own(StatusTranslationViewModel(repository, browsing))
        val previous = browsing.snapshot.value
        runCurrent()
        model.translate(previous, post, target, pairs)
        runCurrent()
        browsing.activate(secondAccount)
        runCurrent()
        model.translate(previous, post, target, pairs)
        model.translate(browsing.snapshot.value, post, target, pairs)
        runCurrent()
        assertEquals(2, calls)
        old.complete(Result.success(translated))
        runCurrent()
        assertNull(model.state.value.entries.getValue(post.statusId).result)

        model.setTarget(TranslationTarget("en", followsDevice = false))
        new.complete(Result.success(translated))
        advanceUntilIdle()
        assertTrue(model.state.value.entries.isEmpty())
    }

    @Test fun forbiddenTranslationKeepsOriginalAndCanBeRetried() = runTest(dispatcher) {
        var calls = 0
        val repository = object : ScreenRepositoryFake() {
            override suspend fun translateStatus(session: AccountSession, statusId: String, language: String) =
                if (++calls == 1) Result.failure(RequestException(RequestFailure.Forbidden, "403", Exception()))
                else Result.success(translated)
        }
        val browsing = BrowsingSession().apply { activate(testAccount) }
        val model = own(StatusTranslationViewModel(repository, browsing))
        val snapshot = browsing.snapshot.value
        var error: RequestFailure? = null
        launch { error = model.errors.first().second }
        runCurrent()
        model.translate(snapshot, post, target, pairs)
        runCurrent()
        assertEquals(RequestFailure.Forbidden, error)
        assertTrue(model.state.value.entries.isEmpty())
        model.translate(snapshot, post, target, pairs)
        runCurrent()
        assertEquals(translated, model.state.value.entries.getValue(post.statusId).result)
    }
}
