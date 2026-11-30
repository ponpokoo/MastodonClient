package io.github.ponpokoo.mastodonclient.domain.repository

import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.AccountListPage
import io.github.ponpokoo.mastodonclient.domain.model.TimelinePage
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.StatusDetail
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.model.ServerAnnouncement
import io.github.ponpokoo.mastodonclient.domain.model.SearchPage
import io.github.ponpokoo.mastodonclient.domain.model.SearchTarget
import io.github.ponpokoo.mastodonclient.domain.model.TimelineNotification
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStreamEvent
import io.github.ponpokoo.mastodonclient.domain.model.UserProfile
import io.github.ponpokoo.mastodonclient.domain.model.NotificationPage
import io.github.ponpokoo.mastodonclient.domain.model.CachedNotifications
import io.github.ponpokoo.mastodonclient.domain.model.NotificationCategory
import io.github.ponpokoo.mastodonclient.domain.model.NotificationCapabilities
import io.github.ponpokoo.mastodonclient.domain.model.NotificationReadState
import io.github.ponpokoo.mastodonclient.domain.model.FollowRequestDecision
import io.github.ponpokoo.mastodonclient.domain.model.TimelineFeed
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import io.github.ponpokoo.mastodonclient.domain.model.ComposerConfiguration
import io.github.ponpokoo.mastodonclient.domain.model.CustomEmoji
import io.github.ponpokoo.mastodonclient.domain.model.MediaUpload
import io.github.ponpokoo.mastodonclient.domain.model.UploadedMedia
import io.github.ponpokoo.mastodonclient.domain.model.CreateStatusRequest
import io.github.ponpokoo.mastodonclient.domain.model.AccountRelationship
import io.github.ponpokoo.mastodonclient.domain.model.ProfileEditRequest
import io.github.ponpokoo.mastodonclient.domain.model.EditableProfile
import io.github.ponpokoo.mastodonclient.domain.model.ProfileStatusTab
import io.github.ponpokoo.mastodonclient.domain.model.MastodonList
import io.github.ponpokoo.mastodonclient.domain.model.SavedTimelineKind
import io.github.ponpokoo.mastodonclient.domain.model.EditableStatus

interface TimelineRepository : ServerAccountSettingsRepository {
    val wordMutes: kotlinx.coroutines.flow.StateFlow<Map<String, List<String>>>
        get() = EmptyWordMutes.state
    suspend fun getModerationAccounts(session: AccountSession, kind: io.github.ponpokoo.mastodonclient.domain.model.ModerationListKind, maxId: String? = null): Result<io.github.ponpokoo.mastodonclient.domain.model.ModerationAccountsPage> =
        Result.failure(UnsupportedOperationException("管理一覧は未対応です"))
    suspend fun restoreMute(session: AccountSession, accountId: String, notifications: Boolean, durationSeconds: Long?): Result<AccountRelationship> = setMuted(session, accountId, true)
    val moderation: kotlinx.coroutines.flow.StateFlow<io.github.ponpokoo.mastodonclient.domain.model.AccountModerationState>
        get() = EmptyModeration.state
    suspend fun getExplore(session: AccountSession, feed: io.github.ponpokoo.mastodonclient.domain.model.ExploreFeed,
        cursor: String? = null, limit: Int = 20): Result<io.github.ponpokoo.mastodonclient.domain.model.ExplorePage> =
        Result.failure(UnsupportedOperationException("探索は未対応です"))

    suspend fun getTag(session: AccountSession, name: String): Result<io.github.ponpokoo.mastodonclient.domain.model.SearchTag> =
        Result.failure(UnsupportedOperationException("ハッシュタグのフォローは未対応です"))

    suspend fun setTagFollowing(session: AccountSession, name: String, following: Boolean): Result<io.github.ponpokoo.mastodonclient.domain.model.SearchTag> =
        Result.failure(UnsupportedOperationException("ハッシュタグのフォローは未対応です"))

    fun isNetworkAvailable(): Boolean = true
    fun observeNetworkChanges(): Flow<Unit> = emptyFlow()
    suspend fun getCachedHomeWindow(session: AccountSession): Result<TimelinePage?> = Result.success(null)
    suspend fun protectHomeViewport(session: AccountSession, anchorId: String): Result<Unit> = Result.success(Unit)
    suspend fun saveHomeWindow(session: AccountSession, page: TimelinePage, anchorId: String?, changes: List<io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession.Change> = emptyList()): Result<Unit> = Result.success(Unit)
    suspend fun getCachedHomeTimeline(session: AccountSession, maxId: String? = null, limit: Int = 20, anchorId: String? = null): Result<TimelinePage?> = Result.success(null)
    suspend fun cacheHomeTimeline(session: AccountSession, maxId: String?, page: TimelinePage, changes: List<io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession.Change> = emptyList()): Result<Unit> = Result.success(Unit)
    suspend fun updateHomeTimelineCache(session: AccountSession, change: io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession.Change): Result<Unit> = Result.success(Unit)

    fun getCachedStatus(session: AccountSession, statusId: String): TimelineStatus? = null
    suspend fun getCachedHomeStatus(session: AccountSession, statusId: String): TimelineStatus? = null

    suspend fun refreshReplyCount(session: AccountSession, statusId: String): Result<TimelineStatus> =
        getTimelineStatus(session, statusId)

    fun withLatestReplyCounts(session: AccountSession, notifications: List<TimelineNotification>): List<TimelineNotification> =
        notifications

    suspend fun getTimelineStatus(session: AccountSession, timelineId: String): Result<TimelineStatus> =
        Result.failure(UnsupportedOperationException("投稿の取得は未対応です"))

    suspend fun getHomeTimeline(
        session: AccountSession,
        maxId: String? = null,
        limit: Int = 20,
    ): Result<TimelinePage>

    suspend fun getTimeline(
        session: AccountSession,
        feed: TimelineFeed,
        maxId: String? = null,
        limit: Int = 20,
    ): Result<TimelinePage> = if (feed == TimelineFeed.Home) {
        getHomeTimeline(session, maxId, limit)
    } else {
        Result.failure(UnsupportedOperationException("公開タイムラインは未対応です"))
    }

    suspend fun getHashtagTimeline(
        session: AccountSession,
        hashtag: String,
        maxId: String? = null,
        limit: Int = 20,
    ): Result<TimelinePage> = Result.failure(UnsupportedOperationException("ハッシュタグタイムラインは未対応です"))

    suspend fun getAnnouncements(session: AccountSession): Result<List<ServerAnnouncement>> =
        Result.failure(UnsupportedOperationException("サーバーからのお知らせは未対応です"))

    suspend fun dismissAnnouncement(session: AccountSession, announcementId: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("お知らせの既読処理は未対応です"))

    suspend fun getProfile(session: AccountSession, accountId: String = session.accountId): Result<UserProfile> =
        Result.failure(UnsupportedOperationException("プロフィールは未対応です"))

    suspend fun getProfileHeader(session: AccountSession, accountId: String = session.accountId): Result<UserProfile> =
        getProfile(session, accountId)

    suspend fun getPinnedProfileStatuses(session: AccountSession, accountId: String): Result<List<TimelineStatus>> =
        getProfile(session, accountId).map(UserProfile::pinnedStatuses)

    suspend fun getProfileStatuses(session: AccountSession, accountId: String, tab: ProfileStatusTab, maxId: String? = null): Result<TimelinePage> =
        Result.failure(UnsupportedOperationException("プロフィール投稿は未対応です"))

    suspend fun getFeaturedTags(session: AccountSession, accountId: String): Result<List<io.github.ponpokoo.mastodonclient.domain.model.FeaturedTag>> =
        Result.failure(UnsupportedOperationException("注目のハッシュタグは未対応です"))

    suspend fun getTaggedProfileStatuses(session: AccountSession, accountId: String, tab: ProfileStatusTab,
        hashtag: String, maxId: String? = null): Result<TimelinePage> =
        Result.failure(UnsupportedOperationException("プロフィールのタグ絞り込みは未対応です"))
    suspend fun getAccountList(session: AccountSession, accountId: String, followers: Boolean, maxId: String? = null): Result<List<StatusAuthor>> =
        Result.failure(UnsupportedOperationException("アカウント一覧は未対応です"))
    suspend fun getAccountListPage(session: AccountSession, accountId: String, followers: Boolean, maxId: String? = null): Result<AccountListPage> =
        getAccountList(session, accountId, followers, maxId).map { accounts ->
            AccountListPage(accounts, accounts.lastOrNull()?.id, accounts.isEmpty())
        }
    suspend fun getFollowRequests(session: AccountSession, maxId: String? = null): Result<AccountListPage> =
        Result.failure(UnsupportedOperationException("フォローリクエスト一覧は未対応です"))
    suspend fun resolveFollowRequest(session: AccountSession, accountId: String, decision: FollowRequestDecision): Result<Unit> =
        Result.failure(UnsupportedOperationException("フォローリクエスト操作は未対応です"))
    suspend fun getRelationship(session: AccountSession, accountId: String): Result<AccountRelationship> =
        Result.failure(UnsupportedOperationException("フォロー関係は未対応です"))
    suspend fun getRelationships(session: AccountSession, accountIds: List<String>): Result<Map<String, AccountRelationship>> =
        runCatching { accountIds.associateWith { getRelationship(session, it).getOrThrow() } }
    suspend fun setFollowing(session: AccountSession, accountId: String, following: Boolean): Result<AccountRelationship> =
        Result.failure(UnsupportedOperationException("フォロー操作は未対応です"))
    suspend fun setMuted(session: AccountSession, accountId: String, muted: Boolean): Result<AccountRelationship> =
        Result.failure(UnsupportedOperationException("ミュート操作は未対応です"))
    suspend fun setBlocked(session: AccountSession, accountId: String, blocked: Boolean): Result<AccountRelationship> =
        Result.failure(UnsupportedOperationException("ブロック操作は未対応です"))
    suspend fun reportAccount(session: AccountSession, accountId: String, comment: String, forward: Boolean): Result<Unit> =
        Result.failure(UnsupportedOperationException("報告は未対応です"))
    suspend fun getEditableProfile(session: AccountSession): Result<EditableProfile> =
        Result.failure(UnsupportedOperationException("プロフィールの編集用データを取得できません"))
    suspend fun updateProfile(session: AccountSession, request: ProfileEditRequest): Result<UserProfile> =
        Result.failure(UnsupportedOperationException("プロフィール編集は未対応です"))

    suspend fun getNotifications(
        session: AccountSession,
        maxId: String? = null,
        limit: Int = 40,
    ): Result<NotificationPage> =
        Result.failure(UnsupportedOperationException("通知は未対応です"))

    suspend fun getServerCapabilities(session: AccountSession): Result<NotificationCapabilities> =
        Result.success(NotificationCapabilities())

    fun observeServerCapabilities(session: AccountSession): Flow<NotificationCapabilities> = emptyFlow()

    suspend fun getTranslationLanguages(session: AccountSession): Map<String, List<String>>? = null

    suspend fun translateStatus(session: AccountSession, statusId: String, language: String):
        Result<io.github.ponpokoo.mastodonclient.domain.model.StatusTranslation> =
        Result.failure(UnsupportedOperationException())

    suspend fun getNotificationPage(
        session: AccountSession,
        category: NotificationCategory,
        maxId: String? = null,
        limit: Int = 40,
        supportsTypeFiltering: Boolean = false,
    ): Result<NotificationPage> = getNotifications(session, maxId, limit).map { page ->
        page.copy(notifications = page.notifications.filter(category::includes),
            serverFiltered = category == NotificationCategory.All)
    }

    suspend fun getCachedNotificationCategory(session: AccountSession, category: NotificationCategory): Result<CachedNotifications> =
        getCachedNotifications(session).map { it.copy(notifications = it.notifications.filter(category::includes)) }

    suspend fun cacheNotificationCategory(session: AccountSession, category: NotificationCategory, notifications: List<TimelineNotification>): Result<Unit> =
        if (category == NotificationCategory.All) cacheNotifications(session, notifications) else Result.success(Unit)

    suspend fun deleteCachedFollowRequestNotifications(session: AccountSession, accountId: String): Result<Set<String>> =
        Result.success(emptySet())

    suspend fun saveNotificationReadState(session: AccountSession, state: NotificationReadState): Result<Unit> = Result.success(Unit)

    suspend fun getCachedNotifications(session: AccountSession): Result<CachedNotifications> =
        Result.success(CachedNotifications())

    suspend fun cacheNotifications(session: AccountSession, notifications: List<TimelineNotification>): Result<Unit> =
        Result.success(Unit)

    suspend fun saveNotificationMarker(session: AccountSession, lastReadId: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("通知の既読保存は未対応です"))

    suspend fun getNotificationMarker(session: AccountSession): Result<String?> = Result.success(null)

    suspend fun search(
        session: AccountSession,
        query: String,
        target: SearchTarget = SearchTarget.Posts,
        offset: Int = 0,
        limit: Int = 20,
    ): Result<SearchPage> =
        Result.failure(UnsupportedOperationException("検索は未対応です"))

    suspend fun searchAccounts(
        session: AccountSession,
        query: String,
        limit: Int = 20,
        following: Boolean = false,
    ): Result<List<StatusAuthor>> =
        Result.failure(UnsupportedOperationException("アカウント検索は未対応です"))

    /** Resolves a post URL to its ID on the selected account's server. */
    suspend fun resolveStatusUrl(session: AccountSession, url: String): Result<String?> = Result.success(null)

    fun observeUserStream(session: AccountSession): Flow<TimelineStreamEvent> = emptyFlow()

    suspend fun getStatusDetailAfterReply(session: AccountSession, statusId: String, replyToId: String): Result<StatusDetail> =
        getStatusDetail(session, statusId)

    suspend fun getStatusDetail(session: AccountSession, statusId: String): Result<StatusDetail> =
        Result.failure(UnsupportedOperationException("投稿詳細は未対応です"))

    /** Reuse a fetched range; sourceStatusId equals statusId when opening from a timeline. */
    fun getCachedConversation(session: AccountSession, sourceStatusId: String, statusId: String): StatusDetail? = null

    suspend fun getRebloggedBy(session: AccountSession, statusId: String, maxId: String? = null): Result<AccountListPage> =
        Result.failure(UnsupportedOperationException("ブースト一覧は未対応です"))

    suspend fun getFavouritedBy(session: AccountSession, statusId: String, maxId: String? = null): Result<AccountListPage> =
        Result.failure(UnsupportedOperationException("お気に入り一覧は未対応です"))

    suspend fun getEmojiReactionedBy(session: AccountSession, statusId: String, reactionName: String,
        maxId: String? = null): Result<AccountListPage> =
        Result.failure(UnsupportedOperationException("リアクション一覧は未対応です"))

    suspend fun setFavourite(session: AccountSession, statusId: String, favourite: Boolean): Result<TimelineStatus> =
        Result.failure(UnsupportedOperationException("お気に入り操作は未対応です"))

    suspend fun setReblogged(session: AccountSession, statusId: String, reblogged: Boolean): Result<TimelineStatus> =
        Result.failure(UnsupportedOperationException("ブースト操作は未対応です"))

    suspend fun setBookmarked(session: AccountSession, statusId: String, bookmarked: Boolean): Result<TimelineStatus> =
        Result.failure(UnsupportedOperationException("ブックマーク操作は未対応です"))

    suspend fun votePoll(
        session: AccountSession,
        statusId: String,
        pollId: String,
        choices: Set<Int>,
    ): Result<TimelineStatus> = Result.failure(UnsupportedOperationException("アンケート投票は未対応です"))

    suspend fun createStatus(
        session: AccountSession,
        text: String,
        replyToId: String? = null,
        idempotencyKey: String,
    ): Result<TimelineStatus> = Result.failure(UnsupportedOperationException("投稿は未対応です"))

    suspend fun createStatus(
        session: AccountSession,
        request: CreateStatusRequest,
        idempotencyKey: String,
    ): Result<TimelineStatus> = createStatus(session, request.text, request.replyToId, idempotencyKey)

    suspend fun getComposerConfiguration(session: AccountSession): Result<ComposerConfiguration> =
        Result.success(ComposerConfiguration())

    suspend fun getCustomEmojis(session: AccountSession): Result<List<CustomEmoji>> =
        Result.success(emptyList())

    suspend fun uploadMedia(session: AccountSession, upload: MediaUpload): Result<UploadedMedia> =
        Result.failure(UnsupportedOperationException("メディアアップロードは未対応です"))

    suspend fun checkMedia(session: AccountSession, id: String): Result<UploadedMedia> =
        Result.failure(UnsupportedOperationException())

    suspend fun updateMediaDescription(session: AccountSession, id: String, description: String): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    suspend fun setFedibirdReaction(
        session: AccountSession,
        statusId: String,
        emoji: String?,
    ): Result<TimelineStatus> = Result.failure(UnsupportedOperationException("リアクション操作は未対応です"))

    suspend fun setPinned(session: AccountSession, statusId: String, pinned: Boolean): Result<TimelineStatus> =
        Result.failure(UnsupportedOperationException("固定操作は未対応です"))
    suspend fun deleteStatus(session: AccountSession, statusId: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("削除操作は未対応です"))
    suspend fun getEditableStatus(session: AccountSession, statusId: String): Result<EditableStatus> =
        Result.failure(UnsupportedOperationException("編集元の取得は未対応です"))
    suspend fun updateStatus(session: AccountSession, status: EditableStatus): Result<TimelineStatus> =
        Result.failure(UnsupportedOperationException("投稿編集は未対応です"))
    suspend fun getLists(session: AccountSession): Result<List<MastodonList>> =
        Result.failure(UnsupportedOperationException("リストは未対応です"))
    suspend fun addAccountToList(session: AccountSession, listId: String, accountId: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("リスト追加は未対応です"))
    suspend fun getListAccounts(session: AccountSession, listId: String, maxId: String? = null): Result<AccountListPage> =
        Result.failure(UnsupportedOperationException("リストのアカウント取得は未対応です"))
    suspend fun removeAccountFromList(session: AccountSession, listId: String, accountId: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("リストからの削除は未対応です"))
    suspend fun getSavedTimeline(
        session: AccountSession,
        kind: SavedTimelineKind,
        listId: String? = null,
        maxId: String? = null,
    ): Result<TimelinePage> = Result.failure(UnsupportedOperationException("保存済みタイムラインは未対応です"))
    suspend fun reportStatus(session: AccountSession, accountId: String, statusId: String, comment: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("投稿の報告は未対応です"))
}

private object EmptyWordMutes {
    val state = kotlinx.coroutines.flow.MutableStateFlow<Map<String, List<String>>>(emptyMap())
}

private object EmptyModeration {
    val state = kotlinx.coroutines.flow.MutableStateFlow(io.github.ponpokoo.mastodonclient.domain.model.AccountModerationState())
}
