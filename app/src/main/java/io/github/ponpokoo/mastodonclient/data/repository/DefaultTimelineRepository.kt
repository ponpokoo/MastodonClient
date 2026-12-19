package io.github.ponpokoo.mastodonclient.data.repository

import io.github.ponpokoo.mastodonclient.core.common.runCatchingCancellable as runCatching
import io.github.ponpokoo.mastodonclient.core.network.ApiClientFactory
import io.github.ponpokoo.mastodonclient.data.local.NotificationLocalDataSource
import io.github.ponpokoo.mastodonclient.data.remote.MastodonStreamingDataSource
import io.github.ponpokoo.mastodonclient.domain.model.AccountListPage
import io.github.ponpokoo.mastodonclient.domain.model.AccountRelationship
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.CachedNotifications
import io.github.ponpokoo.mastodonclient.domain.model.ComposerConfiguration
import io.github.ponpokoo.mastodonclient.domain.model.CreateStatusRequest
import io.github.ponpokoo.mastodonclient.domain.model.CustomEmoji
import io.github.ponpokoo.mastodonclient.domain.model.EditableProfile
import io.github.ponpokoo.mastodonclient.domain.model.EditableStatus
import io.github.ponpokoo.mastodonclient.domain.model.ExploreFeed
import io.github.ponpokoo.mastodonclient.domain.model.ExplorePage
import io.github.ponpokoo.mastodonclient.domain.model.FollowRequestDecision
import io.github.ponpokoo.mastodonclient.domain.model.InvalidTimelineOperation
import io.github.ponpokoo.mastodonclient.domain.model.MediaUpload
import io.github.ponpokoo.mastodonclient.domain.model.NotificationCategory
import io.github.ponpokoo.mastodonclient.domain.model.NotificationPage
import io.github.ponpokoo.mastodonclient.domain.model.NotificationReadState
import io.github.ponpokoo.mastodonclient.domain.model.ProfileEditRequest
import io.github.ponpokoo.mastodonclient.domain.model.ProfileStatusTab
import io.github.ponpokoo.mastodonclient.domain.model.SavedTimelineKind
import io.github.ponpokoo.mastodonclient.domain.model.SearchPage
import io.github.ponpokoo.mastodonclient.domain.model.SearchTag
import io.github.ponpokoo.mastodonclient.domain.model.SearchTarget
import io.github.ponpokoo.mastodonclient.domain.model.ServerAnnouncement
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.StatusDetail
import io.github.ponpokoo.mastodonclient.domain.model.TimelineFeed
import io.github.ponpokoo.mastodonclient.domain.model.TimelineNotification
import io.github.ponpokoo.mastodonclient.domain.model.TimelineOperationFailure
import io.github.ponpokoo.mastodonclient.domain.model.TimelinePage
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStreamEvent
import io.github.ponpokoo.mastodonclient.domain.model.UploadedMedia
import io.github.ponpokoo.mastodonclient.domain.model.UserProfile
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import retrofit2.HttpException

class DefaultTimelineRepository(
    private val apiClientFactory: ApiClientFactory,
    private val streamingDataSource: MastodonStreamingDataSource = MastodonStreamingDataSource(),
    private val json: Json = Json { ignoreUnknownKeys = true; explicitNulls = false },
    private val onReactionSucceeded: suspend (AccountSession, String) -> Unit = { _, _ -> },
    private val notificationLocalDataSource: NotificationLocalDataSource? = null,
    private val homeTimelineLocalDataSource: io.github.ponpokoo.mastodonclient.data.local.HomeTimelineLocalDataSource? = null,
    private val networkAvailable: () -> Boolean = { true },
    private val networkChanges: Flow<Unit> = kotlinx.coroutines.flow.emptyFlow(),
    private val configurationClock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val accountDisplay: AccountDisplaySynchronizer? = null,
    private val settingsStore: io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore? = null,
    private val settingsScope: kotlinx.coroutines.CoroutineScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO),
    private val wordMuteRepository: io.github.ponpokoo.mastodonclient.domain.repository.WordMuteRepository? = null,
    private val capabilitiesRepository: ServerCapabilitiesRepository = ServerCapabilitiesRepository(apiClientFactory, settingsStore),
) : TimelineRepository {
    override val wordMutes get() = wordMuteRepository?.words ?: super.wordMutes
    private val settingsRepository by lazy { DefaultServerAccountSettingsRepository(apiClientFactory, settingsStore, settingsScope,
        accountDisplay, ::getModerationAccounts, ::applyModerationSnapshot, { session ->
            statusCache.invalidateSessionStatuses(session)
        }) }
    override val serverSettings get() = settingsRepository.serverSettings
    override suspend fun savePostingVisibility(session: AccountSession, visibility: String) = settingsRepository.savePostingVisibility(session, visibility)
    override suspend fun prepareServerSettings(session: AccountSession) = settingsRepository.prepareServerSettings(session)
    override suspend fun activateServerSettings(session: AccountSession) = settingsRepository.activateServerSettings(session)
    override suspend fun syncServerSettings(session: AccountSession, items: Set<io.github.ponpokoo.mastodonclient.domain.model.ServerSetting>) = settingsRepository.syncServerSettings(session, items)
    override suspend fun saveServerFilter(session: AccountSession, original: io.github.ponpokoo.mastodonclient.domain.model.ServerFilter?, edit: io.github.ponpokoo.mastodonclient.domain.model.FilterEdit) = settingsRepository.saveServerFilter(session, original, edit)
    override suspend fun deleteServerFilter(session: AccountSession, id: String) = settingsRepository.deleteServerFilter(session, id)
    override suspend fun updateFilterDisplay(session: AccountSession, screen: String, expectedFilters: List<io.github.ponpokoo.mastodonclient.domain.model.ServerFilter>, success: Boolean?) = settingsRepository.updateFilterDisplay(session, screen, expectedFilters, success)

    private suspend fun applyModerationSnapshot(session: AccountSession, kind: io.github.ponpokoo.mastodonclient.domain.model.ModerationListKind,
        accounts: List<io.github.ponpokoo.mastodonclient.domain.model.ModerationAccount>) {
        accounts.forEach { statusCache.rememberModerationAuthor(session, it.account) }
        mutableModeration.update { old ->
            val ids = accounts.associateBy { it.account.id }
            var result = old
            val affected = old.relationships.keys.filter { it.sessionId == session.sessionId && it.instanceUrl == session.instanceUrl.trimEnd('/') }.map { it.accountId }.toSet() + ids.keys
            affected.forEach { id ->
                val previous = result.relationship(session, id) ?: AccountRelationship()
                val row = ids[id]?.relationship
                val relationship = if (kind == io.github.ponpokoo.mastodonclient.domain.model.ModerationListKind.Mutes)
                    previous.copy(muting = row?.muting == true, mutingNotifications = row?.mutingNotifications, blocking = previous.blocking || row?.blocking == true)
                else previous.copy(blocking = row?.blocking == true, muting = previous.muting || row?.muting == true,
                    mutingNotifications = if (previous.muting) previous.mutingNotifications else row?.mutingNotifications)
                result = result.changed(session, id, relationship)
            }
            result
        }
        invalidateModerationCaches(session)
    }

    private suspend fun invalidateModerationCaches(session: AccountSession) {
        val state = mutableModeration.value
        statusCache.invalidateModerationStatuses(session, state)
        homeTimelineLocalDataSource?.applyModeration(session, state)
        notificationLocalDataSource?.applyModeration(session, state)
    }

    override suspend fun getModerationAccounts(session: AccountSession, kind: io.github.ponpokoo.mastodonclient.domain.model.ModerationListKind, maxId: String?) = runCatching {
        val api = apiClientFactory.create(session.instanceUrl, session.accessToken)
        val response = if (kind == io.github.ponpokoo.mastodonclient.domain.model.ModerationListKind.Mutes) api.getMutes(maxId) else api.getBlocks(maxId)
        if (!response.isSuccessful) throw HttpException(response)
        val accounts = response.body() ?: throw InvalidTimelineOperation(TimelineOperationFailure.EmptyAccountList)
        val relationships = if (accounts.isEmpty()) emptyMap() else api.getRelationships(accounts.map { it.id }).associateBy { it.id }
        io.github.ponpokoo.mastodonclient.domain.model.ModerationAccountsPage(accounts.map { account ->
            val relation = (relationships[account.id] ?: throw InvalidTimelineOperation(TimelineOperationFailure.MissingRelationship)).toDomain()
            io.github.ponpokoo.mastodonclient.domain.model.ModerationAccount(statusCache.rememberModerationAuthor(session, account.toDomain()), relation, account.muteExpiresAt)
        }, nextAccountListCursor(response.headers()["Link"]))
    }

    override suspend fun restoreMute(session: AccountSession, accountId: String, notifications: Boolean, durationSeconds: Long?) = runCatching {
        moderationMutex.withLock {
            apiClientFactory.create(session.instanceUrl, session.accessToken).mute(accountId, notifications, durationSeconds).toDomain()
                .also { applyModeration(session, accountId, it, updateMuteExpiry = true,
                    muteExpiresAt = durationSeconds?.let { seconds -> java.time.Instant.now().plusSeconds(seconds).toString() }) }
        }
    }

    private val mutableModeration = kotlinx.coroutines.flow.MutableStateFlow(io.github.ponpokoo.mastodonclient.domain.model.AccountModerationState())
    override val moderation = mutableModeration.asStateFlow()
    private val moderationMutex = Mutex()
    private val statusCache = TimelineStatusCache(homeTimelineLocalDataSource, notificationLocalDataSource, moderation)
    private val notificationOperations = TimelineNotificationOperations(apiClientFactory, statusCache, capabilitiesRepository, moderation, notificationLocalDataSource)
    private val statusOperations = TimelineStatusOperations(apiClientFactory, statusCache, capabilitiesRepository, json, onReactionSucceeded)
    private val accountOperations = TimelineAccountOperations(apiClientFactory, statusCache, accountDisplay)
    private val feedReader = TimelineFeedReader(apiClientFactory, statusCache, capabilitiesRepository, moderation, json, streamingDataSource)
    private val composerResources = TimelineComposerResources(apiClientFactory, json, configurationClock)

    override fun isNetworkAvailable() = networkAvailable()
    override fun observeNetworkChanges() = networkChanges

    override suspend fun protectHomeViewport(session: AccountSession, anchorId: String): Result<Unit> =
        statusCache.protectHomeViewport(session, anchorId)

    override suspend fun getCachedHomeWindow(session: AccountSession): Result<TimelinePage?> =
        statusCache.getCachedHomeWindow(session)

    override suspend fun saveHomeWindow(session: AccountSession, page: TimelinePage, anchorId: String?, changes: List<io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession.Change>): Result<Unit> =
        statusCache.saveHomeWindow(session, page, anchorId, changes)

    override suspend fun getCachedHomeTimeline(session: AccountSession, maxId: String?, limit: Int, anchorId: String?): Result<TimelinePage?> =
        statusCache.getCachedHomeTimeline(session, maxId, limit, anchorId)

    override suspend fun cacheHomeTimeline(session: AccountSession, maxId: String?, page: TimelinePage, changes: List<io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession.Change>): Result<Unit> =
        statusCache.cacheHomeTimeline(session, maxId, page, changes)

    override suspend fun updateHomeTimelineCache(session: AccountSession, change: io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession.Change): Result<Unit> =
        statusCache.updateHomeTimelineCache(session, change)

    override suspend fun getCachedHomeStatus(session: AccountSession, statusId: String): TimelineStatus? =
        statusCache.getCachedHomeStatus(session, statusId)

    override fun getCachedConversation(session: AccountSession, sourceStatusId: String, statusId: String): StatusDetail? =
        statusCache.getCachedConversation(session, sourceStatusId, statusId)

    override fun getCachedStatus(session: AccountSession, statusId: String): TimelineStatus? =
        statusCache.getCachedStatus(session, statusId)

    override suspend fun getAnnouncements(session: AccountSession): Result<List<ServerAnnouncement>> =
        feedReader.getAnnouncements(session)

    override suspend fun dismissAnnouncement(session: AccountSession, announcementId: String): Result<Unit> =
        feedReader.dismissAnnouncement(session, announcementId)

    override suspend fun getProfile(session: AccountSession, accountId: String): Result<UserProfile> =
        accountOperations.getProfile(session, accountId)

    override suspend fun getProfileHeader(session: AccountSession, accountId: String): Result<UserProfile> =
        accountOperations.getProfileHeader(session, accountId)

    override suspend fun getPinnedProfileStatuses(session: AccountSession, accountId: String): Result<List<TimelineStatus>> =
        accountOperations.getPinnedProfileStatuses(session, accountId)

    override suspend fun getFeaturedTags(session: AccountSession, accountId: String) =
        accountOperations.getFeaturedTags(session, accountId)

    override suspend fun getProfileStatuses(session: AccountSession, accountId: String, tab: ProfileStatusTab, maxId: String?) =
        accountOperations.getProfileStatuses(session, accountId, tab, maxId)

    override suspend fun getTaggedProfileStatuses(session: AccountSession, accountId: String, tab: ProfileStatusTab,
        hashtag: String, maxId: String?) =
        accountOperations.getTaggedProfileStatuses(session, accountId, tab, hashtag, maxId)

    override suspend fun getAccountList(session: AccountSession, accountId: String, followers: Boolean, maxId: String?) =
        accountOperations.getAccountList(session, accountId, followers, maxId)

    override suspend fun getAccountListPage(session: AccountSession, accountId: String, followers: Boolean, maxId: String?) =
        accountOperations.getAccountListPage(session, accountId, followers, maxId)

    override suspend fun getLists(session: AccountSession) =
        accountOperations.getLists(session)

    override suspend fun addAccountToList(session: AccountSession, listId: String, accountId: String) =
        accountOperations.addAccountToList(session, listId, accountId)

    override suspend fun getListAccounts(session: AccountSession, listId: String, maxId: String?) =
        accountOperations.getListAccounts(session, listId, maxId)

    override suspend fun removeAccountFromList(session: AccountSession, listId: String, accountId: String) =
        accountOperations.removeAccountFromList(session, listId, accountId)

    override suspend fun getSavedTimeline(
        session: AccountSession,
        kind: SavedTimelineKind,
        listId: String?,
        maxId: String?,
    ) =
        feedReader.getSavedTimeline(session, kind, listId, maxId)

    override suspend fun getFollowRequests(session: AccountSession, maxId: String?): Result<AccountListPage> =
        accountOperations.getFollowRequests(session, maxId)

    override suspend fun resolveFollowRequest(session: AccountSession, accountId: String, decision: FollowRequestDecision): Result<Unit> =
        accountOperations.resolveFollowRequest(session, accountId, decision)

    override suspend fun getRelationship(session: AccountSession, accountId: String) = runCatching {
        moderationMutex.withLock {
            accountOperations.getRelationship(session, accountId).also {
                if (it.muting || it.blocking || moderation.value.relationship(session, accountId) != null) applyModeration(session, accountId, it)
            }
        }
    }

    override suspend fun getRelationships(session: AccountSession, accountIds: List<String>) =
        accountOperations.getRelationships(session, accountIds)

    override suspend fun setFollowing(session: AccountSession, accountId: String, following: Boolean) = runCatching {
        moderationMutex.withLock {
            apiClientFactory.create(session.instanceUrl, session.accessToken).let { if (following) it.follow(accountId) else it.unfollow(accountId) }.toDomain().also {
                if (moderation.value.relationship(session, accountId) != null) applyModeration(session, accountId, it)
            }
        }
    }

    override suspend fun setMuted(session: AccountSession, accountId: String, muted: Boolean) = runCatching {
        moderationMutex.withLock {
            apiClientFactory.create(session.instanceUrl, session.accessToken)
                .let { if (muted) it.mute(accountId) else it.unmute(accountId) }.toDomain()
                .also { applyModeration(session, accountId, it, updateMuteExpiry = muted) }
        }
    }

    override suspend fun setBlocked(session: AccountSession, accountId: String, blocked: Boolean) = runCatching {
        moderationMutex.withLock {
            apiClientFactory.create(session.instanceUrl, session.accessToken)
                .let { if (blocked) it.block(accountId) else it.unblock(accountId) }.toDomain()
                .also { applyModeration(session, accountId, it) }
        }
    }

    private suspend fun applyModeration(session: AccountSession, accountId: String, relationship: AccountRelationship,
        updateMuteExpiry: Boolean = false, muteExpiresAt: String? = null) =
        kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
            // Once the server accepted a change, finish local invalidation even if its screen closes.
            val author = statusCache.findModerationAuthor(session, accountId)
            val settingsSaved = io.github.ponpokoo.mastodonclient.core.common.runCatchingCancellable { settingsRepository.recordRelationship(session, author, relationship, updateMuteExpiry, muteExpiresAt) }
            val updateLocal: suspend () -> Unit = {
            mutableModeration.value = mutableModeration.value.changed(session, accountId, relationship)
            val state = mutableModeration.value
            statusCache.invalidateModerationStatuses(session, state)
            val home = runCatching { homeTimelineLocalDataSource?.applyModeration(session, state) }
            val notifications = runCatching { notificationLocalDataSource?.applyModeration(session, state) }
            if (settingsSaved.isFailure || home.isFailure || notifications.isFailure) mutableModeration.value = state.cleanupFailed(session, accountId)
            }
            if (accountDisplay == null) updateLocal() else accountDisplay.withRegistration(session, block = updateLocal)
        }

    override suspend fun reportAccount(session: AccountSession, accountId: String, comment: String, forward: Boolean) =
        accountOperations.reportAccount(session, accountId, comment, forward)

    override suspend fun reportStatus(session: AccountSession, accountId: String, statusId: String, comment: String) =
        accountOperations.reportStatus(session, accountId, statusId, comment)

    override suspend fun getEditableProfile(session: AccountSession): Result<EditableProfile> =
        accountOperations.getEditableProfile(session)

    override suspend fun updateProfile(session: AccountSession, request: ProfileEditRequest): Result<UserProfile> =
        accountOperations.updateProfile(session, request)

    override suspend fun getNotifications(
        session: AccountSession,
        maxId: String?,
        limit: Int,
    ): Result<NotificationPage> =
        notificationOperations.getNotifications(session, maxId, limit)

    override suspend fun getCachedNotifications(session: AccountSession): Result<CachedNotifications> =
        notificationOperations.getCachedNotifications(session)

    override suspend fun getServerCapabilities(session: AccountSession) = runCatching {
        capabilitiesRepository.get(session.instanceUrl)
    }

    override fun observeServerCapabilities(session: AccountSession) = capabilitiesRepository.observe(session.instanceUrl)

    override suspend fun getTranslationLanguages(session: AccountSession): Map<String, List<String>>? =
        capabilitiesRepository.getTranslationLanguages(session.instanceUrl)

    override suspend fun translateStatus(session: AccountSession, statusId: String, language: String) =
        statusOperations.translateStatus(session, statusId, language)

    override suspend fun getNotificationPage(
        session: AccountSession, category: NotificationCategory, maxId: String?, limit: Int, supportsTypeFiltering: Boolean,
    ): Result<NotificationPage> =
        notificationOperations.getNotificationPage(session, category, maxId, limit, supportsTypeFiltering)

    override suspend fun getCachedNotificationCategory(session: AccountSession, category: NotificationCategory) =
        notificationOperations.getCachedNotificationCategory(session, category)

    override suspend fun cacheNotificationCategory(session: AccountSession, category: NotificationCategory, notifications: List<TimelineNotification>) =
        notificationOperations.cacheNotificationCategory(session, category, notifications)

    override suspend fun deleteCachedFollowRequestNotifications(session: AccountSession, accountId: String): Result<Set<String>> =
        notificationOperations.deleteCachedFollowRequestNotifications(session, accountId)

    override suspend fun saveNotificationReadState(session: AccountSession, state: NotificationReadState) =
        notificationOperations.saveNotificationReadState(session, state)

    override suspend fun cacheNotifications(session: AccountSession, notifications: List<TimelineNotification>): Result<Unit> =
        notificationOperations.cacheNotifications(session, notifications)

    override fun withLatestReplyCounts(session: AccountSession, notifications: List<TimelineNotification>): List<TimelineNotification> =
        statusCache.withLatestReplyCounts(session, notifications)

    override suspend fun saveNotificationMarker(
        session: AccountSession,
        lastReadId: String,
    ): Result<Unit> =
        notificationOperations.saveNotificationMarker(session, lastReadId)

    override suspend fun getNotificationMarker(session: AccountSession): Result<String?> =
        notificationOperations.getNotificationMarker(session)

    override suspend fun search(
        session: AccountSession, query: String, target: SearchTarget, offset: Int, limit: Int,
    ): Result<SearchPage> =
        feedReader.search(session, query, target, offset, limit)

    override suspend fun searchAccounts(
        session: AccountSession,
        query: String,
        limit: Int,
        following: Boolean,
    ): Result<List<StatusAuthor>> =
        feedReader.searchAccounts(session, query, limit, following)

    override suspend fun resolveStatusUrl(session: AccountSession, url: String): Result<String?> =
        feedReader.resolveStatusUrl(session, url)

    override suspend fun getExplore(session: AccountSession, feed: ExploreFeed, cursor: String?, limit: Int): Result<ExplorePage> =
        feedReader.getExplore(session, feed, cursor, limit)

    override suspend fun getTag(session: AccountSession, name: String): Result<SearchTag> =
        feedReader.getTag(session, name)

    override suspend fun setTagFollowing(session: AccountSession, name: String, following: Boolean): Result<SearchTag> =
        feedReader.setTagFollowing(session, name, following)

    override fun observeUserStream(session: AccountSession): Flow<TimelineStreamEvent> =
        feedReader.observeUserStream(session)

    override suspend fun getHomeTimeline(
        session: AccountSession,
        maxId: String?,
        limit: Int,
    ): Result<TimelinePage> =
        feedReader.getHomeTimeline(session, maxId, limit)

    override suspend fun getTimeline(
        session: AccountSession,
        feed: TimelineFeed,
        maxId: String?,
        limit: Int,
    ): Result<TimelinePage> =
        feedReader.getTimeline(session, feed, maxId, limit)

    override suspend fun getTimelineStatus(session: AccountSession, timelineId: String): Result<TimelineStatus> =
        statusOperations.getTimelineStatus(session, timelineId)

    override suspend fun refreshReplyCount(session: AccountSession, statusId: String): Result<TimelineStatus> =
        statusOperations.refreshReplyCount(session, statusId)

    override suspend fun getHashtagTimeline(
        session: AccountSession,
        hashtag: String,
        maxId: String?,
        limit: Int,
    ): Result<TimelinePage> =
        feedReader.getHashtagTimeline(session, hashtag, maxId, limit)

    override suspend fun getStatusDetail(
        session: AccountSession,
        statusId: String,
    ): Result<StatusDetail> =
        statusOperations.getStatusDetail(session, statusId)

    override suspend fun getStatusDetailAfterReply(
        session: AccountSession,
        statusId: String,
        replyToId: String,
    ): Result<StatusDetail> =
        statusOperations.getStatusDetailAfterReply(session, statusId, replyToId)

    override suspend fun getRebloggedBy(session: AccountSession, statusId: String, maxId: String?) =
        statusOperations.getRebloggedBy(session, statusId, maxId)

    override suspend fun getFavouritedBy(session: AccountSession, statusId: String, maxId: String?) =
        statusOperations.getFavouritedBy(session, statusId, maxId)

    override suspend fun getEmojiReactionedBy(session: AccountSession, statusId: String, reactionName: String,
        maxId: String?) =
        statusOperations.getEmojiReactionedBy(session, statusId, reactionName, maxId)

    override suspend fun setFavourite(session: AccountSession, statusId: String, favourite: Boolean) =
        statusOperations.setFavourite(session, statusId, favourite)

    override suspend fun setReblogged(session: AccountSession, statusId: String, reblogged: Boolean) =
        statusOperations.setReblogged(session, statusId, reblogged)

    override suspend fun setBookmarked(session: AccountSession, statusId: String, bookmarked: Boolean) =
        statusOperations.setBookmarked(session, statusId, bookmarked)

    override suspend fun votePoll(
        session: AccountSession,
        statusId: String,
        pollId: String,
        choices: Set<Int>,
    ) =
        statusOperations.votePoll(session, statusId, pollId, choices)

    override suspend fun setPinned(session: AccountSession, statusId: String, pinned: Boolean) =
        statusOperations.setPinned(session, statusId, pinned)

    override suspend fun deleteStatus(session: AccountSession, statusId: String) =
        statusOperations.deleteStatus(session, statusId)

    override suspend fun getEditableStatus(session: AccountSession, statusId: String) =
        statusOperations.getEditableStatus(session, statusId)

    override suspend fun updateStatus(session: AccountSession, status: EditableStatus) =
        statusOperations.updateStatus(session, status)

    override suspend fun createStatus(
        session: AccountSession,
        text: String,
        replyToId: String?,
        idempotencyKey: String,
    ) =
        statusOperations.createStatus(session, text, replyToId, idempotencyKey)

    override suspend fun createStatus(
        session: AccountSession,
        request: CreateStatusRequest,
        idempotencyKey: String,
    ) =
        statusOperations.createStatus(session, request, idempotencyKey)

    override suspend fun getComposerConfiguration(session: AccountSession): Result<ComposerConfiguration> =
        composerResources.getComposerConfiguration(session)

    override suspend fun getCustomEmojis(session: AccountSession): Result<List<CustomEmoji>> =
        composerResources.getCustomEmojis(session)

    override suspend fun uploadMedia(session: AccountSession, upload: MediaUpload): Result<UploadedMedia> =
        composerResources.uploadMedia(session, upload)

    override suspend fun checkMedia(session: AccountSession, id: String): Result<UploadedMedia> =
        composerResources.checkMedia(session, id)

    override suspend fun updateMediaDescription(session: AccountSession, id: String, description: String): Result<Unit> =
        composerResources.updateMediaDescription(session, id, description)

    override suspend fun setFedibirdReaction(
        session: AccountSession,
        statusId: String,
        emoji: String?,
    ): Result<TimelineStatus> =
        statusOperations.setFedibirdReaction(session, statusId, emoji)
}
