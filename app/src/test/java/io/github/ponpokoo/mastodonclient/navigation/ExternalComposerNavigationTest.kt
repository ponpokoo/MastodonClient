package io.github.ponpokoo.mastodonclient.navigation

import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.feature.common.UiMessage
import io.github.ponpokoo.mastodonclient.feature.compose.ComposePostUiState
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalComposerNavigationTest {
    private val account = AccountSession("a", "https://example.org", "1", "alice", "Alice", "", "test")
    private val editing = ComposePostUiState(selectedSession = account, text = "unsent", isLoading = false)

    @Test
    fun editingCanLeaveImmediatelyButPostingWaitsForAcceptance() = runTest {
        val state = MutableStateFlow(editing)
        assertTrue(state.awaitExternalExit(state.value))
        state.value = editing.copy(isPosting = true)
        val exit = async(start = CoroutineStart.UNDISPATCHED) { state.awaitExternalExit(state.value) }
        assertFalse(exit.isCompleted)
        state.value = editing.copy(posted = true)
        assertTrue(exit.await())
    }

    @Test
    fun failedPostDuringAccountValidationDoesNotNavigateEvenWithoutAnErrorMessage() = runTest {
        val initial = editing.copy(isPosting = true)
        val state = MutableStateFlow(editing)
        assertFalse(state.awaitExternalExit(initial))
        assertTrue(state.awaitExternalExit(state.value))
    }

    @Test
    fun draftSaveWaitsAndOnlySucceedsForTheOriginalAccount() = runTest {
        val saving = editing.copy(isSavingDraft = true)
        val state = MutableStateFlow(saving)
        val exit = async(start = CoroutineStart.UNDISPATCHED) { state.awaitExternalExit(saving) }
        assertFalse(exit.isCompleted)
        state.value = editing.copy(text = "")
        assertTrue(exit.await())
        state.value = editing.copy(errorMessage = UiMessage.Raw("save failed"))
        assertFalse(state.awaitExternalExit(saving))
        state.value = editing.copy(selectedSession = null)
        assertFalse(state.awaitExternalExit(saving))
    }

    @Test
    fun supersededRequestCannotResumeOnCompletion() = runTest {
        val state = MutableStateFlow(editing.copy(isPosting = true))
        val first = async(start = CoroutineStart.UNDISPATCHED) { state.awaitExternalExit(state.value) }
        first.cancel()
        val latest = async(start = CoroutineStart.UNDISPATCHED) { state.awaitExternalExit(state.value) }
        state.value = editing.copy(posted = true)
        assertTrue(latest.await())
        assertTrue(first.isCancelled)
    }
}
