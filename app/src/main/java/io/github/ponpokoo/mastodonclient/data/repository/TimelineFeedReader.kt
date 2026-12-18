package io.github.ponpokoo.mastodonclient.data.repository

import io.github.ponpokoo.mastodonclient.core.common.runCatchingCancellable as runCatching
import io.github.ponpokoo.mastodonclient.core.network.ApiClientFactory
import io.github.ponpokoo.mastodonclient.data.remote.MastodonStreamingDataSource
import io.github.ponpokoo.mastodonclient.data.remote.dto.AccountDto
import io.github.ponpokoo.mastodonclient.data.remote.dto.NotificationDto
import io.github.ponpokoo.mastodonclient.data.remote.dto.StatusDto
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.ExploreFeed
import io.github.ponpokoo.mastodonclient.domain.model.ExplorePage
import io.github.ponpokoo.mastodonclient.domain.model.HomeTimelineLoadException
import io.github.ponpokoo.mastodonclient.domain.model.HomeTimelineLoadFailure
import io.github.ponpokoo.mastodonclient.domain.model.SavedTimelineKind
import io.github.ponpokoo.mastodonclient.domain.model.SearchPage
import io.github.ponpokoo.mastodonclient.domain.model.SearchTag
import io.github.ponpokoo.mastodonclient.domain.model.SearchTarget
import io.github.ponpokoo.mastodonclient.domain.model.ServerAnnouncement
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.TimelineFeed
import io.github.ponpokoo.mastodonclient.domain.model.TimelineOperationFailure
import io.github.ponpokoo.mastodonclient.domain.model.TimelinePage
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStreamEvent
import io.github.ponpokoo.mastodonclient.domain.model.UnsupportedTimelineOperation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.serialization.json.Json

internal class TimelineFeedReader(
    private val apiClientFactory: ApiClientFactory,
    private val statusCache: TimelineStatusCache,
    private val capabilitiesRepository: ServerCapabilitiesRepository,
    private val moderation: kotlinx.coroutines.flow.StateFlow<io.github.ponpokoo.mastodonclient.domain.model.AccountModerationState>,
    private val json: Json,
    private val streamingDataSource: MastodonStreamingDataSource,
) {
    suspend fun getAnnouncements(session: AccountSession): Result<List<ServerAnnouncement>> = runCatching {
        apiClientFactory.create(session.instanceUrl, session.accessToken)
            .getAnnouncements()
            .map {
                ServerAnnouncement(
                    id = it.id,
                    contentHtml = it.content,
                    publishedAt = it.publishedAt,
                    updatedAt = it.updatedAt,
                    read = it.read,
                )
            }
    }

    suspend fun dismissAnnouncement(session: AccountSession, announcementId: String): Result<Unit> = runCatching {
        apiClientFactory.create(session.instanceUrl, session.accessToken).dismissAnnouncement(announcementId)
    }

    suspend fun getSavedTimeline(
        session: AccountSession,
        kind: SavedTimelineKind,
        listId: String?,
        maxId: String?,
    ) = runCatching {
        val readVersion = statusCache.nextReadVersion()
        if (kind == SavedTimelineKind.Reactions && !capabilitiesRepository.get(session.instanceUrl).supportsReactionHistory) {
            throw UnsupportedTimelineOperation(TimelineOperationFailure.ReactionHistoryUnsupported)
        }
        val api = apiClientFactory.create(session.instanceUrl, session.accessToken)
        val response: List<StatusDto>
        val nextMaxId: String?
        val endReached: Boolean
        if (kind == SavedTimelineKind.List) {
            response = api.getListTimeline(requireNotNull(listId), maxId)
            nextMaxId = response.lastOrNull()?.id
            endReached = response.size < 20
        } else {
            val page = when (kind) {
                SavedTimelineKind.Bookmarks -> api.getBookmarks(maxId)
                SavedTimelineKind.Favourites -> api.getFavourites(maxId)
                SavedTimelineKind.Reactions -> api.getReactedStatuses(maxId)
                SavedTimelineKind.List -> error("List timeline is handled separately")
            }
            if (!page.isSuccessful) throw retrofit2.HttpException(page)
            response = page.body().orEmpty()
            // Bookmark/favourite/reaction relationship IDs differ from status IDs.
            nextMaxId = nextAccountListCursor(page.headers()["Link"])
            endReached = nextMaxId == null || response.isEmpty()
        }
        val statuses = response.map { statusCache.cacheStatus(session, it.toDomain(), readVersion) }
        TimelinePage(statuses, nextMaxId, endReached)
    }

    suspend fun search(
        session: AccountSession, query: String, target: SearchTarget, offset: Int, limit: Int,
    ): Result<SearchPage> {
        val readVersion = statusCache.nextReadVersion()
        return loadSearchPage(apiClientFactory, { statusCache.cacheStatus(session, it, readVersion) }, session, query, target, offset, limit)
    }

    suspend fun searchAccounts(
        session: AccountSession,
        query: String,
        limit: Int,
        following: Boolean,
    ): Result<List<StatusAuthor>> = requestResult {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@requestResult emptyList()
        apiClientFactory.createForSearch(session.instanceUrl, session.accessToken)
            .searchAccounts(trimmed, limit = limit.coerceIn(1, 40), following = following)
            .map(AccountDto::toDomain)
    }

    suspend fun resolveStatusUrl(session: AccountSession, url: String): Result<String?> = requestResult {
        val status = apiClientFactory.createForSearch(session.instanceUrl, session.accessToken)
            .search(url, type = "statuses", resolve = true)
            .statuses.singleOrNull()?.takeIf { it.id.isNotBlank() }
        currentCoroutineContext().ensureActive()
        status?.let {
            statusCache.cacheStatus(session, it.toDomain())
            it.id
        }
    }

    suspend fun getExplore(session: AccountSession, feed: ExploreFeed, cursor: String?, limit: Int): Result<ExplorePage> {
        val readVersion = statusCache.nextReadVersion()
        return loadExplorePage(apiClientFactory, { statusCache.cacheStatus(session, it, readVersion) }, session, feed, cursor, limit)
    }

    suspend fun getTag(session: AccountSession, name: String): Result<SearchTag> =
        loadExploreTag(apiClientFactory, session, name)

    suspend fun setTagFollowing(session: AccountSession, name: String, following: Boolean): Result<SearchTag> =
        updateExploreTagFollowing(apiClientFactory, session, name, following)

    fun observeUserStream(session: AccountSession): Flow<TimelineStreamEvent> = flow<Result<TimelineStreamEvent>> {
        val api = apiClientFactory.create(session.instanceUrl, session.accessToken)
        val streamingUrl = runCatching {
            api.getInstance().let { it.configuration?.urls?.streaming ?: it.urls?.streaming }
        }.getOrNull()
            ?: session.instanceUrl
        emitAll(
            streamingDataSource.observeUser(streamingUrl, session.accessToken).mapNotNull { message ->
                currentCoroutineContext().ensureActive()
                when (message.event) {
                    "filters_changed" -> TimelineStreamEvent.FiltersChanged
                    "connected" -> TimelineStreamEvent.Connected
                    "update", "status.update" -> runCatching {
                        TimelineStreamEvent.StatusAdded(statusCache.cacheStatus(session, json.decodeFromString<StatusDto>(message.payload).toDomain()), isEdit = message.event == "status.update")
                            .takeUnless { moderation.value.hides(session, it.status) }
                    }.getOrNull()
                    "delete" -> TimelineStreamEvent.StatusDeleted(message.payload.trim('"')).also {
                        statusCache.invalidateCachedStatus(session, it.statusId)
                    }
                    "notification" -> runCatching {
                        TimelineStreamEvent.NotificationReceived(
                            statusCache.mergeNotification(session, json.decodeFromString<NotificationDto>(message.payload).toDomain(), readVersion = 0),
                        ).takeUnless { moderation.value.hides(session, it.notification) }
                    }.getOrNull()
                    else -> null
                }
            }.map { Result.success(it) },
        )
    }.catch { error ->
        if (error is kotlinx.coroutines.CancellationException) throw error
        // Deliver the end of the connection after all decoded events, even across dispatchers.
        emit(Result.failure(error))
    }.flowOn(Dispatchers.Default).buffer(32).map { it.getOrThrow() }

    suspend fun getHomeTimeline(
        session: AccountSession,
        maxId: String?,
        limit: Int,
    ): Result<TimelinePage> = requestResult {
        require(limit in 1..40) { "タイムラインの取得件数が範囲外です" }
        val readVersion = statusCache.nextReadVersion()
        val response = apiClientFactory
            .create(session.instanceUrl, session.accessToken)
            .getHomeTimeline(maxId = maxId, limit = limit)
        if (!response.isSuccessful) throw retrofit2.HttpException(response)
        if (response.code() == 206) throw HomeTimelineLoadException(HomeTimelineLoadFailure.Preparing)
        val body = response.body() ?: throw HomeTimelineLoadException(HomeTimelineLoadFailure.EmptyResponse)
        currentCoroutineContext().ensureActive()
        val statuses = body.map { statusCache.cacheStatus(session, it.toDomain(), readVersion) }
        TimelinePage(
            statuses = statuses.filterNot { moderation.value.hides(session, it) },
            nextMaxId = body.lastOrNull()?.id,
            // Instances may return fewer than the requested limit before the history ends.
            endReached = body.isEmpty(),
            homeIndex = io.github.ponpokoo.mastodonclient.domain.model.HomeTimelineIndex(body.map { it.id }),
        )
    }

    suspend fun getTimeline(
        session: AccountSession,
        feed: TimelineFeed,
        maxId: String?,
        limit: Int,
    ): Result<TimelinePage> = if (feed == TimelineFeed.Home) {
        getHomeTimeline(session, maxId, limit)
    } else requestResult {
        require(limit in 1..40) { "タイムラインの取得件数が範囲外です" }
        val readVersion = statusCache.nextReadVersion()
        val response = apiClientFactory.create(session.instanceUrl, session.accessToken)
            .getPublicTimeline(
                local = feed == TimelineFeed.Local,
                remote = false,
                maxId = maxId,
                limit = limit,
            )
        val statuses = response.map { statusCache.cacheStatus(session, it.toDomain(), readVersion) }
        TimelinePage(
            statuses = statuses,
            nextMaxId = response.lastOrNull()?.id,
            endReached = response.isEmpty(),
        )
    }

    suspend fun getHashtagTimeline(
        session: AccountSession,
        hashtag: String,
        maxId: String?,
        limit: Int,
    ): Result<TimelinePage> = runCatching {
        require(hashtag.isNotBlank()) { "ハッシュタグが空です" }
        require(limit in 1..40) { "タイムラインの取得件数が範囲外です" }
        val readVersion = statusCache.nextReadVersion()
        val response = apiClientFactory.create(session.instanceUrl, session.accessToken)
            .getHashtagTimeline(hashtag = hashtag, maxId = maxId, limit = limit)
        val statuses = response.map { statusCache.cacheStatus(session, it.toDomain(), readVersion) }
        TimelinePage(
            statuses = statuses,
            nextMaxId = response.lastOrNull()?.id,
            endReached = response.size < limit,
        )
    }
}
