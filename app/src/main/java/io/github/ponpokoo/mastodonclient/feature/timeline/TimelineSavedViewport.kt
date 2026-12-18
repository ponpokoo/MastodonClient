package io.github.ponpokoo.mastodonclient.feature.timeline

import androidx.lifecycle.SavedStateHandle
import io.github.ponpokoo.mastodonclient.domain.model.TimelineFeed

internal data class SavedViewport(
    val feed: TimelineFeed,
    val anchorId: String,
    val beforeAnchorId: String?,
    val offset: Int,
)

internal fun SavedStateHandle.savedViewport(sessionId: String): SavedViewport? {
    if (get<String>(VIEWPORT_SESSION) != sessionId) return null
    val feed = TimelineFeed.entries.firstOrNull {
        it.name == get<String>(VIEWPORT_FEED)
    } ?: return null
    val anchorId = get<String>(VIEWPORT_ANCHOR)?.takeIf(String::isNotBlank) ?: return null
    return SavedViewport(
        feed = feed,
        anchorId = anchorId,
        beforeAnchorId = get<String>(VIEWPORT_BEFORE)?.takeIf(String::isNotBlank),
        offset = get<Int>(VIEWPORT_OFFSET) ?: 0,
    )
}

internal fun SavedStateHandle.savedAnchorId(): String? = get<String>(VIEWPORT_ANCHOR)

internal fun SavedStateHandle.saveViewport(
    sessionId: String,
    feed: TimelineFeed,
    anchorId: String,
    offset: Int,
    resolveBeforeId: () -> String?,
): String? {
    this[VIEWPORT_SESSION] = sessionId
    this[VIEWPORT_FEED] = feed.name
    this[VIEWPORT_ANCHOR] = anchorId
    val resolvedBeforeId = resolveBeforeId()
    this[VIEWPORT_BEFORE] = resolvedBeforeId.orEmpty()
    this[VIEWPORT_OFFSET] = offset
    return resolvedBeforeId
}

internal fun SavedStateHandle.clearSavedViewport() {
    remove<String>(VIEWPORT_SESSION)
    remove<String>(VIEWPORT_FEED)
    remove<String>(VIEWPORT_ANCHOR)
    remove<String>(VIEWPORT_BEFORE)
    remove<Int>(VIEWPORT_OFFSET)
}

private const val VIEWPORT_SESSION = "timeline_viewport_session"
private const val VIEWPORT_FEED = "timeline_viewport_feed"
private const val VIEWPORT_ANCHOR = "timeline_viewport_anchor"
private const val VIEWPORT_BEFORE = "timeline_viewport_before"
private const val VIEWPORT_OFFSET = "timeline_viewport_offset"
