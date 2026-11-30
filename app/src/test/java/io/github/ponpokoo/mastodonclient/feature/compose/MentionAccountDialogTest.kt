package io.github.ponpokoo.mastodonclient.feature.compose

import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MentionAccountDialogTest {
    private fun author(id: String, name: String, acct: String) =
        StatusAuthor(id = id, displayName = name, accountName = acct, avatarUrl = "")

    @Test fun blankQueryReturnsFollowingAsIs() {
        val following = listOf(author("1", "Alice", "alice@a.example"), author("2", "Bob", "bob@b.example"))
        assertEquals(following, filterMentionAccounts("", following, listOf(author("3", "Cara", "cara@c.example"))))
        assertEquals(following, filterMentionAccounts("  @  ", following, listOf(author("3", "Cara", "cara@c.example"))))
    }

    @Test fun queryMatchesFollowingFirstAndDeduplicatesSearchResults() {
        val alice = author("1", "Alice", "alice@a.example")
        val bob = author("2", "Bob", "bob@b.example")
        val dupById = author("1", "Alice Updated", "alice@a.example")
        val dupByAcct = author("9", "Alice Case", "ALICE@a.example")
        val remoteAlice = author("3", "Alicia", "alicia@c.example")

        val result = filterMentionAccounts("@ali", listOf(alice, bob), listOf(dupById, dupByAcct, remoteAlice))
        assertEquals(listOf(alice, remoteAlice), result)
    }

    @Test fun isMentionInsertedChecksWordBoundaries() {
        assertTrue(isMentionInserted("@alice@a.example hello", "alice@a.example"))
        assertTrue(isMentionInserted("hello @alice@a.example ", "alice@a.example"))
        assertFalse(isMentionInserted("@alice@a.example.org hello", "alice@a.example"))
        assertFalse(isMentionInserted("email@alice@a.example", "alice@a.example"))
    }
}
