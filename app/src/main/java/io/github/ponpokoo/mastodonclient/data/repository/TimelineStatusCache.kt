package io.github.ponpokoo.mastodonclient.data.repository

import io.github.ponpokoo.mastodonclient.core.common.runCatchingCancellable as runCatching
import io.github.ponpokoo.mastodonclient.data.local.NotificationLocalDataSource
import io.github.ponpokoo.mastodonclient.data.remote.dto.StatusDto
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.NotificationCategory
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.StatusDetail
import io.github.ponpokoo.mastodonclient.domain.model.TimelineNotification
import io.github.ponpokoo.mastodonclient.domain.model.TimelinePage
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.model.hasSameCredentials
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession.Change.StatusUpdated
import io.github.ponpokoo.mastodonclient.domain.session.StatusActionField
import java.util.Collections
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class TimelineStatusCache(
    private val homeTimelineLocalDataSource: io.github.ponpokoo.mastodonclient.data.local.HomeTimelineLocalDataSource?,
    private val notificationLocalDataSource: NotificationLocalDataSource?,
    private val moderation: kotlinx.coroutines.flow.StateFlow<io.github.ponpokoo.mastodonclient.domain.model.AccountModerationState>,
) {
    suspend fun protectHomeViewport(session: AccountSession, anchorId: String): Result<Unit> = runCatching {
        homeTimelineLocalDataSource?.protectViewport(session, anchorId)
        Unit
    }

    suspend fun getCachedHomeWindow(session: AccountSession): Result<TimelinePage?> = runCatching {
        homeTimelineLocalDataSource?.readWindow(session)?.let { page ->
            restoredHomePage(session, page)
        }
    }

    suspend fun saveHomeWindow(session: AccountSession, page: TimelinePage, anchorId: String?, changes: List<io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession.Change>): Result<Unit> = runCatching {
        statusWrites.withLock {
            homeTimelineLocalDataSource?.writeWindow(session, page.withRecentActions(session), anchorId, changes)
        }
        Unit
    }

    suspend fun getCachedHomeTimeline(session: AccountSession, maxId: String?, limit: Int, anchorId: String?): Result<TimelinePage?> = runCatching {
        homeTimelineLocalDataSource?.readPage(session, maxId, limit, anchorId)
            ?.let { restoredHomePage(session, it) }
    }

    suspend fun cacheHomeTimeline(session: AccountSession, maxId: String?, page: TimelinePage, changes: List<io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession.Change>): Result<Unit> = runCatching {
        statusWrites.withLock {
            homeTimelineLocalDataSource?.writePage(session, maxId, page.withRecentActions(session), changes)
        }
        Unit
    }

    suspend fun updateHomeTimelineCache(session: AccountSession, change: io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession.Change): Result<Unit> = runCatching {
        homeTimelineLocalDataSource?.applyChange(session, change)
        Unit
    }

    private data class StatusCacheKey(
        val instanceUrl: String,
        val sessionId: String,
        val accountId: String,
        val accessToken: String,
        val scopes: String,
        val statusId: String,
    )

    private fun cacheKey(session: AccountSession, statusId: String) =
        StatusCacheKey(session.instanceUrl.trimEnd('/'), session.sessionId, session.accountId, session.accessToken, session.scopes, statusId)

    private val statusCache = Collections.synchronizedMap(
        object : LinkedHashMap<StatusCacheKey, TimelineStatus>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<StatusCacheKey, TimelineStatus>?) = size > 500
        },
    )

    // Order network reads by request start and mutations by completion. Keep per-field updates
    // so an older response can still supply fields that the mutation did not change.
    private data class VersionedStatusUpdate(val version: Long, val change: StatusUpdated)
    private val recentStatusUpdates = object : LinkedHashMap<StatusCacheKey, List<VersionedStatusUpdate>>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<StatusCacheKey, List<VersionedStatusUpdate>>?) = size > 500
    }
    private val statusVersion = java.util.concurrent.atomic.AtomicLong()
    private val statusWrites = Mutex()
    private val completedReplyReads = object : LinkedHashMap<StatusCacheKey, Long>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<StatusCacheKey, Long>?) = size > 500
    }

    private fun applyRecentActions(key: StatusCacheKey, status: TimelineStatus, afterVersion: Long = 0): TimelineStatus =
        recentStatusUpdates[key].orEmpty().fold(status) { displayed, update ->
            if (update.version > afterVersion) update.change.applyTo(displayed) else displayed
        }

    private fun recordStatusUpdate(key: StatusCacheKey, change: StatusUpdated, version: Long) {
        val updates = recentStatusUpdates[key].orEmpty()
        if (updates.any { it.version > version && (it.change.field == null || it.change.field == change.field) }) return
        recentStatusUpdates[key] = (updates.filter {
            it.version > version || (change.field != null && it.change.field != change.field)
        } + VersionedStatusUpdate(version, change)).sortedBy { it.version }
    }

    suspend fun invalidateCachedStatus(session: AccountSession, statusId: String) {
        synchronized(statusCache) {
            val key = cacheKey(session, statusId)
            recentStatusUpdates.remove(key)
            completedReplyReads.remove(key)
            statusCache.remove(key)
        }
        // A failed cache write must not turn a successful deletion into a failed request.
        runCatching {
            statusWrites.withLock { notificationLocalDataSource?.deleteStatusNotifications(session, statusId) }
        }
    }

    private fun TimelinePage.withRecentActions(session: AccountSession): TimelinePage = synchronized(statusCache) {
        copy(statuses = statuses.map { applyRecentActions(cacheKey(session, it.statusId), it) })
    }

    private fun restoredHomePage(session: AccountSession, page: TimelinePage): TimelinePage = synchronized(statusCache) {
        page.withRecentActions(session).let { restored ->
            restored.copy(statuses = restored.statuses.filterNot { moderation.value.hides(session, it) }.onEach {
                statusCache.putIfAbsent(cacheKey(session, it.statusId), it)
            })
        }
    }

    suspend fun getCachedHomeStatus(session: AccountSession, statusId: String): TimelineStatus? {
        val restored = runCatching { homeTimelineLocalDataSource?.readStatus(session, statusId) }.getOrNull()
        currentCoroutineContext().ensureActive()
        return synchronized(statusCache) {
            getCachedStatus(session, statusId) ?: restored?.takeUnless { moderation.value.hides(session, it) }
                ?.let { cacheStatus(session, it) }
        }
    }

    private suspend fun storeStatusUpdates(session: AccountSession, updates: List<StatusUpdated>) {
        // A local cache error must not turn a successful server response into a failed operation.
        try {
            homeTimelineLocalDataSource?.applyStatusUpdates(session, updates)
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (_: Exception) {
            // The next Home cache write will include the updated values from memory.
        }
    }

    // Keep only membership/order here; post updates and invalidation use the existing status cache.
    private class CachedConversation(val session: AccountSession, val statusIds: List<String>)
    private val conversationCache = Collections.synchronizedMap(
        object : LinkedHashMap<StatusCacheKey, CachedConversation>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<StatusCacheKey, CachedConversation>?) = size > 16
        },
    )

    fun getCachedConversation(session: AccountSession, sourceStatusId: String, statusId: String): StatusDetail? {
        val cached = conversationCache[cacheKey(session, sourceStatusId)] ?: (
            if (sourceStatusId == statusId) synchronized(conversationCache) {
                conversationCache.values.lastOrNull { session.hasSameCredentials(it.session) && statusId in it.statusIds }
            } else null
        ) ?: return null
        if (!session.hasSameCredentials(cached.session)) return null
        val posts = cached.statusIds.map { getCachedStatus(session, it) ?: return null }
        val detail = posts.conversationAround(statusId) ?: return null
        conversationCache[cacheKey(session, statusId)] = cached
        return detail
    }

    private val moderationAuthors = Collections.synchronizedMap(
        object : LinkedHashMap<StatusCacheKey, StatusAuthor>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<StatusCacheKey, StatusAuthor>?) = size > 500
        },
    )
    fun rememberModerationAuthor(session: AccountSession, author: StatusAuthor): StatusAuthor = author.also {
        moderationAuthors[cacheKey(session, author.id)] = author
    }

    fun getCachedStatus(session: AccountSession, statusId: String): TimelineStatus? =
        statusCache[cacheKey(session, statusId)]?.takeUnless { moderation.value.hides(session, it) }

    fun cacheStatus(session: AccountSession, status: TimelineStatus, readVersion: Long = 0): TimelineStatus =
        synchronized(statusCache) {
            val key = cacheKey(session, status.statusId)
            val merged = applyRecentActions(key, status, readVersion)
            if (readVersion > 0 && key in recentStatusUpdates) recordStatusUpdate(key, StatusUpdated(status), readVersion)
            if (!moderation.value.hides(session, merged)) statusCache[key] = merged
            merged
        }

    fun nextReadVersion(): Long = statusVersion.incrementAndGet()

    fun invalidateSessionStatuses(session: AccountSession) {
        synchronized(statusCache) { statusCache.keys.removeAll { it.sessionId == session.sessionId && it.instanceUrl == session.instanceUrl.trimEnd('/') } }
    }

    fun invalidateModerationStatuses(session: AccountSession, state: io.github.ponpokoo.mastodonclient.domain.model.AccountModerationState) {
        synchronized(statusCache) { statusCache.entries.removeAll { (key, status) -> key.sessionId == session.sessionId && key.instanceUrl == session.instanceUrl.trimEnd('/') && state.hides(session, status) } }
    }

    fun findModerationAuthor(session: AccountSession, accountId: String): StatusAuthor =
        moderationAuthors[cacheKey(session, accountId)] ?: synchronized(statusCache) { statusCache.entries.firstOrNull { (key, status) -> key.sessionId == session.sessionId && key.instanceUrl == session.instanceUrl.trimEnd('/') && status.author.id == accountId }?.value?.author }
            ?: StatusAuthor(accountId, accountId, accountId, "")

    // Poll voting uses the raw cached post, including one hidden by moderation.
    fun getStatusForVote(session: AccountSession, statusId: String): TimelineStatus? =
        statusCache[cacheKey(session, statusId)]

    suspend fun cacheNotificationCategory(session: AccountSession, category: NotificationCategory, notifications: List<TimelineNotification>) = runCatching {
        statusWrites.withLock {
            notificationLocalDataSource?.writeCategory(session, category, withLatestReplyCounts(session, notifications))
            Unit
        }
    }

    suspend fun cacheNotifications(session: AccountSession, notifications: List<TimelineNotification>): Result<Unit> = runCatching {
        val local = notificationLocalDataSource ?: return@runCatching
        statusWrites.withLock {
            local.write(session, withLatestReplyCounts(session, notifications))
        }
    }

    fun mergeNotification(session: AccountSession, notification: TimelineNotification, readVersion: Long): TimelineNotification =
        notification.status?.let { notification.copy(status = cacheStatus(session, it, readVersion)) } ?: notification

    fun withLatestReplyCounts(session: AccountSession, notifications: List<TimelineNotification>): List<TimelineNotification> =
        synchronized(statusCache) {
            notifications.map { notification ->
                val status = notification.status ?: return@map notification
                val update = recentStatusUpdates[cacheKey(session, status.statusId)]?.lastOrNull {
                    it.change.field == StatusActionField.Replies || it.change.field == null
                } ?: return@map notification
                notification.copy(status = status.copy(repliesCount = update.change.status.repliesCount))
            }
        }

    suspend fun commitReplyCount(session: AccountSession, status: TimelineStatus, readVersion: Long): TimelineStatus =
        statusWrites.withLock {
            currentCoroutineContext().ensureActive()
            val refreshed = cacheReplyCount(session, status, readVersion)
            storeReplyCounts(session, refreshed)
            refreshed
        }

    private fun cacheReplyCount(session: AccountSession, status: TimelineStatus, readVersion: Long): TimelineStatus =
        synchronized(statusCache) {
            val key = cacheKey(session, status.statusId)
            if (readVersion >= (completedReplyReads[key] ?: 0)) {
                completedReplyReads[key] = readVersion
                // Protect the count from list reads already running when the refresh completes.
                recordStatusUpdate(key, StatusUpdated(status, StatusActionField.Replies), statusVersion.incrementAndGet())
            }
            val merged = applyRecentActions(key, status, readVersion)
            val cached = statusCache[key]?.copy(repliesCount = merged.repliesCount) ?: merged
            if (!moderation.value.hides(session, cached)) statusCache[key] = cached
            merged
        }

    private suspend fun storeReplyCounts(session: AccountSession, status: TimelineStatus) {
        val update = StatusUpdated(status, StatusActionField.Replies)
        storeStatusUpdates(session, listOf(update))
        runCatching { notificationLocalDataSource?.applyReplyCount(session, status.statusId, status.repliesCount) }
    }

    suspend fun commitConversation(
        session: AccountSession,
        statusId: String,
        status: StatusDto,
        context: io.github.ponpokoo.mastodonclient.data.remote.dto.StatusContextDto,
        replyToId: String?,
        readVersion: Long,
    ): StatusDetail =
        statusWrites.withLock {
            currentCoroutineContext().ensureActive()
            val detail = synchronized(statusCache) {
                fun remember(post: StatusDto): TimelineStatus {
                    val mapped = post.toDomain()
                    if (mapped.statusId == replyToId) return cacheReplyCount(session, mapped, readVersion)
                    recordStatusUpdate(cacheKey(session, mapped.statusId), StatusUpdated(mapped), readVersion)
                    return cacheStatus(session, mapped)
                }
                StatusDetail(remember(status), context.ancestors.map(::remember), context.descendants.map(::remember))
            }
            val posts = (listOf(detail.status) + detail.ancestors + detail.descendants).distinctBy { it.statusId }
            conversationCache[cacheKey(session, statusId)] = CachedConversation(session, posts.map { it.statusId })
            storeStatusUpdates(session, posts.filter { it.statusId != replyToId }.map { StatusUpdated(it) })
            posts.firstOrNull { it.statusId == replyToId }?.let { storeReplyCounts(session, it) }
            detail
        }

    suspend fun commitStatusUpdate(session: AccountSession, status: TimelineStatus, field: StatusActionField?): TimelineStatus =
        statusWrites.withLock {
            currentCoroutineContext().ensureActive()
            val change = StatusUpdated(status, field)
            val updated = if (field != null) cacheStatusAction(session, change) else cacheStatus(session, status)
            if (field == StatusActionField.Favourite || field == StatusActionField.Reblog || field == StatusActionField.Reaction) {
                storeStatusUpdates(session, listOf(change))
            }
            updated
        }

    fun cacheStatusAction(session: AccountSession, change: StatusUpdated): TimelineStatus = synchronized(statusCache) {
        recordStatusUpdate(cacheKey(session, change.status.statusId), change, statusVersion.incrementAndGet())
        cacheStatus(session, change.status)
    }
}
