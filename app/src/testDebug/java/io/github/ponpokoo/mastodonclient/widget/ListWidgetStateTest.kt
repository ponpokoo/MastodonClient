package io.github.ponpokoo.mastodonclient.widget

import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ListWidgetStateTest {
    @Test
    fun cyclesCachedPostsAndKeepsTheSelectedIdAfterRefresh() {
        val first = preview("first")
        val second = preview("second")
        val third = preview("third")
        val state = ListWidgetState("List", ListWidgetSource("account", "list")).refreshed(listOf(first, second))
        assertEquals(second, state.next().selected)
        assertEquals(first, state.next().next().selected)
        assertEquals(second, state.next().refreshed(listOf(third, first, second)).selected)
        assertEquals(third, state.next().refreshed(listOf(third, first)).selected)
        assertNull(state.refreshed(emptyList()).next().selected)
    }

    @Test
    fun excludesProtectedWarnedAndMutedContentBeforeSelectingThreeUniquePosts() {
        val statuses = listOf(
            status("private").copy(visibility = "private"),
            status("unlisted").copy(visibility = "unlisted"),
            status("cw").copy(spoilerText = "Warning"),
            status("media").copy(sensitive = true),
            status("muted").copy(contentHtml = "Hidden term"),
            status("blank").copy(contentHtml = " "),
            status("one"),
            status("one").copy(timelineId = "boost"),
            status("two"),
            status("three"),
            status("four"),
        )
        assertEquals(listOf("one", "two", "three"), widgetPreviews(statuses, listOf("hidden")) { it }.map { it.id })
    }

    @Test
    fun scalesExcerptLineBudgetWithWidgetHeight() {
        assertEquals(3, ListWidgetProvider.excerptMaxLinesForHeight(0))
        assertEquals(2, ListWidgetProvider.excerptMaxLinesForHeight(145))
        assertEquals(3, ListWidgetProvider.excerptMaxLinesForHeight(180))
        assertEquals(5, ListWidgetProvider.excerptMaxLinesForHeight(230))
        assertEquals(7, ListWidgetProvider.excerptMaxLinesForHeight(280))
        assertEquals(10, ListWidgetProvider.excerptMaxLinesForHeight(360))
    }

    private fun preview(id: String) = ListWidgetPost(id, "Author", "Body", "2026-04-01T10:00:00Z")

    private fun status(id: String) = TimelineStatus(
        timelineId = id, statusId = id, createdAt = "2026-04-01T10:00:00Z",
        author = StatusAuthor("author", "Author", "author", ""), boostedBy = null,
        contentHtml = "Body", spoilerText = "", sensitive = false, visibility = "public",
        url = null, repliesCount = 0, boostsCount = 0, favouritesCount = 0, mediaAttachments = emptyList(),
    )
}
