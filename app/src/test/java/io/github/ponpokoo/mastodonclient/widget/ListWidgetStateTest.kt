package io.github.ponpokoo.mastodonclient.widget

import io.github.ponpokoo.mastodonclient.domain.model.ServerFilter
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.StatusFilterResult
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class ListWidgetStateTest {
    @Test
    fun excludesProtectedWarnedAndMutedContentAndKeepsUpToTwentyUniquePosts() {
        val valid = (1..25).map { index ->
            status("post-$index", avatarUrl = "https://example.social/avatars/$index.png")
        }
        val filter = ServerFilter("filter-1", "Server filter", setOf("home"), action = "warn")
        val statuses = listOf(
            status("private").copy(visibility = "private"),
            status("unlisted").copy(visibility = "unlisted"),
            status("cw").copy(spoilerText = "Warning"),
            status("media").copy(sensitive = true),
            status("muted").copy(contentHtml = "Hidden term"),
            status("filtered").copy(filtered = listOf(StatusFilterResult(filter))),
            status("blank").copy(contentHtml = " "),
            valid.first().copy(timelineId = "boost"),
        ) + valid

        val result = widgetPreviews(statuses, listOf("hidden")) { it }
        assertEquals(LIST_WIDGET_MAX_POSTS, result.size)
        assertEquals((1..LIST_WIDGET_MAX_POSTS).map { "post-$it" }, result.map { it.id })
        assertEquals("https://example.social/avatars/1.png", result.first().avatarUrl)
    }

    @Test
    fun formatsFixedPostTimestampsForTodaySameYearAndOlderYears() {
        val zone = ZoneId.of("Asia/Tokyo")
        val now = Instant.parse("2026-12-23T06:00:00Z") // 2026-12-23 15:00 JST

        assertEquals("12:30", formatWidgetPostTime("2026-12-23T03:30:00Z", now, zone))
        assertEquals("12/22", formatWidgetPostTime("2026-12-22T14:59:00Z", now, zone))
        assertEquals("2025/12/31", formatWidgetPostTime("2025-12-31T14:00:00Z", now, zone))
        assertEquals("", formatWidgetPostTime("not-a-timestamp", now, zone))
    }

    @Test
    fun resolvesComposerShortcutLayoutAcrossWidthsWithDraftsPriority() {
        assertEquals(
            ComposerWidgetLayout(
                showText = false,
                showAccount = false,
                showDrafts = false,
                showDraftsLabel = false,
                showNotifications = false,
                showNotificationsLabel = false,
            ),
            ComposerWidgetProvider.resolveLayout(minWidthDp = 60, signedIn = true, hasDrafts = true),
        )
        assertEquals(
            ComposerWidgetLayout(
                showText = true,
                showAccount = false,
                showDrafts = false,
                showDraftsLabel = false,
                showNotifications = false,
                showNotificationsLabel = false,
            ),
            ComposerWidgetProvider.resolveLayout(minWidthDp = 160, signedIn = false, hasDrafts = false),
        )
        // 2x1: icon-only equal split with drafts priority over notifications.
        assertEquals(
            ComposerWidgetLayout(
                showText = false,
                showAccount = false,
                showDrafts = true,
                showDraftsLabel = false,
                showNotifications = false,
                showNotificationsLabel = false,
            ),
            ComposerWidgetProvider.resolveLayout(minWidthDp = 140, signedIn = true, hasDrafts = true),
        )
        assertEquals(
            ComposerWidgetLayout(
                showText = false,
                showAccount = false,
                showDrafts = false,
                showDraftsLabel = false,
                showNotifications = true,
                showNotificationsLabel = false,
            ),
            ComposerWidgetProvider.resolveLayout(minWidthDp = 140, signedIn = true, hasDrafts = false),
        )
        // 3x1: icon-only 3-way split with drafts; text + notification icon without drafts.
        assertEquals(
            ComposerWidgetLayout(
                showText = false,
                showAccount = false,
                showDrafts = true,
                showDraftsLabel = false,
                showNotifications = true,
                showNotificationsLabel = false,
            ),
            ComposerWidgetProvider.resolveLayout(minWidthDp = 210, signedIn = true, hasDrafts = true),
        )
        assertEquals(
            ComposerWidgetLayout(
                showText = true,
                showAccount = true,
                showDrafts = false,
                showDraftsLabel = false,
                showNotifications = true,
                showNotificationsLabel = false,
            ),
            ComposerWidgetProvider.resolveLayout(minWidthDp = 210, signedIn = true, hasDrafts = false),
        )
        // 4x1: text + both icons with drafts; text + labeled notifications without drafts.
        assertEquals(
            ComposerWidgetLayout(
                showText = true,
                showAccount = true,
                showDrafts = true,
                showDraftsLabel = false,
                showNotifications = true,
                showNotificationsLabel = false,
            ),
            ComposerWidgetProvider.resolveLayout(minWidthDp = 270, signedIn = true, hasDrafts = true),
        )
        assertEquals(
            ComposerWidgetLayout(
                showText = true,
                showAccount = true,
                showDrafts = false,
                showDraftsLabel = false,
                showNotifications = true,
                showNotificationsLabel = true,
            ),
            ComposerWidgetProvider.resolveLayout(minWidthDp = 270, signedIn = true, hasDrafts = false),
        )
        // 5x1+: both shortcuts show labels when drafts exist.
        assertEquals(
            ComposerWidgetLayout(
                showText = true,
                showAccount = true,
                showDrafts = true,
                showDraftsLabel = true,
                showNotifications = true,
                showNotificationsLabel = true,
            ),
            ComposerWidgetProvider.resolveLayout(minWidthDp = 340, signedIn = true, hasDrafts = true),
        )
    }

    private fun status(id: String, avatarUrl: String = "") = TimelineStatus(
        timelineId = id,
        statusId = id,
        createdAt = "2026-04-01T10:00:00Z",
        author = StatusAuthor("author", "Author", "author", avatarUrl),
        boostedBy = null,
        contentHtml = "Body",
        spoilerText = "",
        sensitive = false,
        visibility = "public",
        url = null,
        repliesCount = 0,
        boostsCount = 0,
        favouritesCount = 0,
        mediaAttachments = emptyList(),
    )
}
