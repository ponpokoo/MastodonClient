package io.github.ponpokoo.mastodonclient.data.repository

import io.github.ponpokoo.mastodonclient.core.common.runCatchingCancellable as runCatching
import io.github.ponpokoo.mastodonclient.core.network.ApiClientFactory
import io.github.ponpokoo.mastodonclient.data.local.NotificationLocalDataSource
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.CachedNotifications
import io.github.ponpokoo.mastodonclient.domain.model.NotificationCategory
import io.github.ponpokoo.mastodonclient.domain.model.NotificationPage
import io.github.ponpokoo.mastodonclient.domain.model.NotificationReadState
import io.github.ponpokoo.mastodonclient.domain.model.TimelineNotification
import retrofit2.HttpException

internal class TimelineNotificationOperations(
    private val apiClientFactory: ApiClientFactory,
    private val statusCache: TimelineStatusCache,
    private val capabilitiesRepository: ServerCapabilitiesRepository,
    private val moderation: kotlinx.coroutines.flow.StateFlow<io.github.ponpokoo.mastodonclient.domain.model.AccountModerationState>,
    private val notificationLocalDataSource: NotificationLocalDataSource?,
) {
    suspend fun getNotifications(
        session: AccountSession,
        maxId: String?,
        limit: Int,
    ): Result<NotificationPage> = requestResult {
        require(limit in 1..80) { "通知の取得件数が範囲外です" }
        val readVersion = statusCache.nextReadVersion()
        val notifications = apiClientFactory.create(session.instanceUrl, session.accessToken)
            .getNotifications(maxId = maxId, limit = limit)
            .map { dto -> statusCache.mergeNotification(session, dto.toDomain(), readVersion) }
        NotificationPage(
            notifications = notifications.filterNot { moderation.value.hides(session, it) },
            nextMaxId = notifications.lastOrNull()?.id,
            // Instances can cap the page below the requested limit. Only an empty
            // response proves there are no older notifications to request.
            endReached = notifications.isEmpty(),
        )
    }

    suspend fun getCachedNotifications(session: AccountSession): Result<CachedNotifications> = runCatching {
        (notificationLocalDataSource?.read(session) ?: CachedNotifications()).let { cached ->
            cached.copy(notifications = statusCache.withLatestReplyCounts(session, cached.notifications).filterNot { moderation.value.hides(session, it) })
        }
    }

    suspend fun getNotificationPage(
        session: AccountSession, category: NotificationCategory, maxId: String?, limit: Int, supportsTypeFiltering: Boolean,
    ): Result<NotificationPage> = requestResult {
        require(limit in 1..40) { "通知の取得件数が範囲外です" }
        val readVersion = statusCache.nextReadVersion()
        val capabilities = if (category == NotificationCategory.Reactions) capabilitiesRepository.get(session.instanceUrl)
            else capabilitiesRepository.cached(session.instanceUrl)
        if (category == NotificationCategory.Reactions && capabilities?.supportsEmojiReactions != true) {
            return@requestResult NotificationPage(emptyList(), null, true)
        }
        val api = apiClientFactory.create(session.instanceUrl, session.accessToken)
        val types = if (!supportsTypeFiltering || capabilities?.supportsTypeFiltering == false) null else when (category) {
            NotificationCategory.All -> null
            NotificationCategory.Mentions -> listOf("mention")
            NotificationCategory.Reactions -> capabilities?.reactionNotificationTypes
        }
        var usedFilter = types != null
        val dtos = try {
            if (capabilities?.usesIncludeTypes == true) api.getNotifications(maxId, limit, includeTypes = types)
            else api.getNotifications(maxId, limit, types)
        } catch (error: HttpException) {
            // A query rejected by an older/forked API can use bounded local filtering.
            // Authentication, rate limiting and transport failures are not incompatibility.
            if (types == null || error.code() !in setOf(400, 422)) throw error
            usedFilter = false
            api.getNotifications(maxId, limit)
        }
        val raw = dtos.map { dto -> statusCache.mergeNotification(session, dto.toDomain(), readVersion) }
        NotificationPage(
            notifications = raw.filter(category::includes).filterNot { moderation.value.hides(session, it) },
            nextMaxId = raw.lastOrNull()?.id,
            endReached = raw.isEmpty(),
            serverFiltered = category == NotificationCategory.All || usedFilter && raw.all(category::includes),
        )
    }

    suspend fun getCachedNotificationCategory(session: AccountSession, category: NotificationCategory) = runCatching {
        val cached = notificationLocalDataSource?.readCategory(session, category) ?: CachedNotifications()
        cached.copy(notifications = statusCache.withLatestReplyCounts(session, cached.notifications).filterNot { moderation.value.hides(session, it) })
    }

    suspend fun cacheNotificationCategory(session: AccountSession, category: NotificationCategory, notifications: List<TimelineNotification>) =
        statusCache.cacheNotificationCategory(session, category, notifications)

    suspend fun deleteCachedFollowRequestNotifications(session: AccountSession, accountId: String): Result<Set<String>> =
        requestResult { notificationLocalDataSource?.deleteFollowRequestNotifications(session, accountId).orEmpty() }

    suspend fun saveNotificationReadState(session: AccountSession, state: NotificationReadState) = runCatching {
        notificationLocalDataSource?.writeReadState(session, state)
        Unit
    }

    suspend fun cacheNotifications(session: AccountSession, notifications: List<TimelineNotification>): Result<Unit> =
        statusCache.cacheNotifications(session, notifications)

    suspend fun saveNotificationMarker(
        session: AccountSession,
        lastReadId: String,
    ): Result<Unit> = runCatching {
        apiClientFactory.create(session.instanceUrl, session.accessToken)
            .saveNotificationMarker(lastReadId)
        // Cache failures must not turn a successful remote write into a failed read acknowledgement.
        runCatching { notificationLocalDataSource?.writeMarker(session, lastReadId) }
        Unit
    }

    suspend fun getNotificationMarker(session: AccountSession): Result<String?> = runCatching {
        apiClientFactory.create(session.instanceUrl, session.accessToken)
            .getNotificationMarker().notifications?.lastReadId
            .also { marker -> runCatching { notificationLocalDataSource?.writeMarker(session, marker) } }
    }
}
