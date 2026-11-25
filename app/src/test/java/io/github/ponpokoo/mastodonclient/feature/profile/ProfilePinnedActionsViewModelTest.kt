package io.github.ponpokoo.mastodonclient.feature.profile

import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.EmojiReaction
import io.github.ponpokoo.mastodonclient.domain.model.ProfileStatusTab
import io.github.ponpokoo.mastodonclient.domain.model.TimelinePage
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession
import io.github.ponpokoo.mastodonclient.domain.session.StatusUpdateKind
import io.github.ponpokoo.mastodonclient.feature.common.ScreenRepositoryFake
import io.github.ponpokoo.mastodonclient.feature.common.ScreenViewModelTestBase
import io.github.ponpokoo.mastodonclient.feature.common.StatusActionsViewModel
import io.github.ponpokoo.mastodonclient.feature.common.testAccount
import io.github.ponpokoo.mastodonclient.feature.common.testProfile
import io.github.ponpokoo.mastodonclient.feature.common.testStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfilePinnedActionsViewModelTest : ScreenViewModelTestBase() {
    @Test fun addingAndRemovingReactionKeepsAnotherProfilesPinnedOnlyPostVisible() = runTest(dispatcher) {
        val repository = ProfileRepository("other")
        val browsing = BrowsingSession().apply { activate(testAccount) }
        val model = own(ProfileViewModel(repository, browsing, accountId = "other"))
        advanceUntilIdle()
        val before = model.uiState.value.profile!!
        val pinned = before.pinnedStatuses.first()
        assertTrue(before.statuses.none { it.statusId == pinned.statusId })

        model.setReaction(pinned, "wave")
        advanceUntilIdle()
        val afterAdd = model.uiState.value.profile!!.pinnedStatuses
        assertEquals(before.pinnedStatuses.map { it.statusId }, afterAdd.map { it.statusId })
        assertEquals(listOf(repository.reaction), afterAdd.first().reactions)

        model.setReaction(afterAdd.first(), null)
        advanceUntilIdle()
        assertEquals(before.pinnedStatuses, model.uiState.value.profile!!.pinnedStatuses)
    }

    @Test fun reactingToOwnSecondPinnedPostKeepsOrderAndUpdatesBothCopies() = runTest(dispatcher) {
        val repository = ProfileRepository(testAccount.accountId)
        val browsing = BrowsingSession().apply { activate(testAccount) }
        val model = own(ProfileViewModel(repository, browsing))
        advanceUntilIdle()
        model.loadProfile()
        advanceUntilIdle()
        val before = model.uiState.value.profile!!

        model.setReaction(before.pinnedStatuses.last(), "wave")
        advanceUntilIdle()
        val updated = model.uiState.value.profile!!
        assertEquals(before.pinnedStatuses.map { it.statusId }, updated.pinnedStatuses.map { it.statusId })
        assertEquals(listOf(repository.reaction), updated.pinnedStatuses.last().reactions)
        assertEquals(listOf(repository.reaction), updated.statuses.last().reactions)
        assertTrue(updated.pinnedStatuses.last().bookmarked)
    }

    @Test fun bookmarkFromProfileAndMainTabsKeepsAnotherProfilesPostPinned() = runTest(dispatcher) {
        val repository = ProfileRepository("other")
        val browsing = BrowsingSession().apply { activate(testAccount) }
        val model = own(ProfileViewModel(repository, browsing, accountId = "other"))
        val actions = own(StatusActionsViewModel(repository, browsing))
        advanceUntilIdle()
        val pinned = model.uiState.value.profile!!.pinnedStatuses.first()

        model.toggleBookmark(pinned)
        advanceUntilIdle()
        val afterBookmark = model.uiState.value.profile!!.pinnedStatuses.first()
        assertEquals(pinned.copy(bookmarked = true), afterBookmark)

        actions.toggleBookmark(afterBookmark)
        advanceUntilIdle()
        assertEquals(pinned, model.uiState.value.profile!!.pinnedStatuses.first())
    }

    @Test fun explicitPinAndUnpinUpdateTheFixedListAndOrdinaryPost() = runTest(dispatcher) {
        val repository = ProfileRepository(testAccount.accountId)
        val browsing = BrowsingSession().apply { activate(testAccount) }
        val model = own(ProfileViewModel(repository, browsing))
        val actions = own(StatusActionsViewModel(repository, browsing))
        advanceUntilIdle()
        model.loadProfile()
        advanceUntilIdle()
        val before = model.uiState.value.profile!!
        val unpinned = before.statuses.first()

        model.setPinned(unpinned)
        advanceUntilIdle()
        val afterPin = model.uiState.value.profile!!
        assertEquals(listOf(unpinned.copy(pinned = true)) + before.pinnedStatuses, afterPin.pinnedStatuses)
        assertTrue(afterPin.statuses.first().pinned)

        actions.setPinned(afterPin.pinnedStatuses.first())
        advanceUntilIdle()
        val afterUnpin = model.uiState.value.profile!!
        assertEquals(before.pinnedStatuses, afterUnpin.pinnedStatuses)
        assertFalse(afterUnpin.statuses.first().pinned)
    }

    @Test fun conversationRefreshCanUpdateCountsWithoutChangingOwnPinFlag() = runTest(dispatcher) {
        val repository = ProfileRepository(testAccount.accountId)
        val browsing = BrowsingSession().apply { activate(testAccount) }
        val model = own(ProfileViewModel(repository, browsing))
        advanceUntilIdle()
        model.loadProfile()
        advanceUntilIdle()
        val pinned = model.uiState.value.profile!!.pinnedStatuses.last()

        val stalePin = pinned.copy(pinned = false, favouritesCount = 1)
        val update = BrowsingSession.Change.StatusUpdated(stalePin, kind = StatusUpdateKind.Stored)
        browsing.publish(browsing.snapshot.value, BrowsingSession.Change.StoredStatusUpdates(listOf(update)))
        advanceUntilIdle()

        val updated = model.uiState.value.profile!!
        assertEquals(pinned.copy(favouritesCount = 1), updated.pinnedStatuses.last())
        assertEquals(pinned.copy(favouritesCount = 1), updated.statuses.last())
    }

    private class ProfileRepository(accountId: String) : ScreenRepositoryFake() {
        private val author = testStatus().author.copy(id = accountId)
        private val ownProfile = accountId == testAccount.accountId
        private val pinned = listOf(
            testStatus("first-pin").copy(author = author, pinned = ownProfile),
            testStatus("second-pin").copy(author = author, pinned = ownProfile, bookmarked = true),
        )
        private val ordinary = testStatus("ordinary").copy(author = author)
        private val statuses = listOf(ordinary, pinned.last())
        val reaction = EmojiReaction("wave", 1, true, null, emptySet())

        override suspend fun getProfileHeader(session: AccountSession, accountId: String) =
            Result.success(testProfile().copy(author = author, statuses = emptyList(), isOwnProfile = ownProfile))

        override suspend fun getPinnedProfileStatuses(session: AccountSession, accountId: String) = Result.success(pinned)

        override suspend fun getProfileStatuses(session: AccountSession, accountId: String,
            tab: ProfileStatusTab, maxId: String?) = Result.success(TimelinePage(statuses, null, true))

        override suspend fun setFedibirdReaction(session: AccountSession, statusId: String, emoji: String?) =
            Result.success(pinned.single { it.statusId == statusId }.copy(
                bookmarked = false,
                reactions = if (emoji == null) emptyList() else listOf(reaction),
            ))

        override suspend fun setBookmarked(session: AccountSession, statusId: String, bookmarked: Boolean) =
            Result.success(pinned.single { it.statusId == statusId }.copy(bookmarked = bookmarked))

        override suspend fun setPinned(session: AccountSession, statusId: String, pinned: Boolean): Result<TimelineStatus> {
            return Result.success(listOf(ordinary).plus(this.pinned).single { it.statusId == statusId }.copy(pinned = pinned))
        }
    }
}
