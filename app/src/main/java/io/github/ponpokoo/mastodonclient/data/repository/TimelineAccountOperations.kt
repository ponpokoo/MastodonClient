package io.github.ponpokoo.mastodonclient.data.repository

import io.github.ponpokoo.mastodonclient.core.common.runCatchingCancellable as runCatching
import io.github.ponpokoo.mastodonclient.core.network.ApiClientFactory
import io.github.ponpokoo.mastodonclient.data.remote.dto.AccountDto
import io.github.ponpokoo.mastodonclient.data.remote.dto.StatusDto
import io.github.ponpokoo.mastodonclient.domain.model.AccountListPage
import io.github.ponpokoo.mastodonclient.domain.model.AccountRelationship
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.EditableProfile
import io.github.ponpokoo.mastodonclient.domain.model.FollowRequestDecision
import io.github.ponpokoo.mastodonclient.domain.model.MastodonList
import io.github.ponpokoo.mastodonclient.domain.model.ProfileEditRequest
import io.github.ponpokoo.mastodonclient.domain.model.ProfileStatusTab
import io.github.ponpokoo.mastodonclient.domain.model.TimelineOperationConflict
import io.github.ponpokoo.mastodonclient.domain.model.TimelineOperationFailure
import io.github.ponpokoo.mastodonclient.domain.model.TimelinePage
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.model.UserProfile
import io.github.ponpokoo.mastodonclient.domain.model.withAccountDisplay
import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException

internal class TimelineAccountOperations(
    private val apiClientFactory: ApiClientFactory,
    private val statusCache: TimelineStatusCache,
    private val accountDisplay: AccountDisplaySynchronizer?,
) {
    suspend fun getProfile(session: AccountSession, accountId: String): Result<UserProfile> = runCatching { coroutineScope {
        val displayRequest = if (accountId == session.accountId) accountDisplay?.begin(session) else null
        val api = apiClientFactory.create(session.instanceUrl, session.accessToken)
        val readVersion = statusCache.nextReadVersion()
        val accountRequest = async { api.getAccount(accountId) }
        val statusesRequest = async { api.getAccountStatuses(accountId, excludeReplies = true) }
        val pinnedRequest = async {
            try {
                api.getAccountStatuses(accountId, pinned = true).map(StatusDto::toDomain)
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (_: Exception) {
                emptyList()
            }
        }
        val account = accountRequest.await()
        val statuses = statusesRequest.await().map { statusCache.cacheStatus(session, it.toDomain(), readVersion) }
        val pinned = pinnedRequest.await().map { statusCache.cacheStatus(session, it, readVersion) }
        val registered = accountDisplay?.commit(displayRequest, account.toDomain().copy(displayName = account.displayName))
        account.toProfile(
            author = statusCache.rememberModerationAuthor(session, account.toDomain().withAccountDisplay(registered)),
            statuses = statuses, pinnedStatuses = pinned,
            nextMaxId = statuses.lastOrNull()?.statusId, endReached = statuses.size < 20,
            isOwnProfile = account.id == session.accountId,
        )
    } }

    suspend fun getProfileHeader(session: AccountSession, accountId: String): Result<UserProfile> = runCatching {
        val displayRequest = if (accountId == session.accountId) accountDisplay?.begin(session) else null
        val account = apiClientFactory.create(session.instanceUrl, session.accessToken).getAccount(accountId)
        val registered = accountDisplay?.commit(displayRequest, account.toDomain().copy(displayName = account.displayName))
        account.toProfile(
            author = statusCache.rememberModerationAuthor(session, account.toDomain().withAccountDisplay(registered)),
            statuses = emptyList(), pinnedStatuses = emptyList(), nextMaxId = null,
            endReached = false, isOwnProfile = account.id == session.accountId,
        )
    }

    suspend fun getPinnedProfileStatuses(session: AccountSession, accountId: String): Result<List<TimelineStatus>> = runCatching {
        val readVersion = statusCache.nextReadVersion()
        apiClientFactory.create(session.instanceUrl, session.accessToken)
            .getAccountStatuses(accountId, pinned = true).map { statusCache.cacheStatus(session, it.toDomain(), readVersion) }
    }

    suspend fun getFeaturedTags(session: AccountSession, accountId: String) = runCatching {
        try {
            apiClientFactory.create(session.instanceUrl, session.accessToken).getFeaturedTags(accountId)
                .filter { it.name.isNotBlank() }.distinctBy { it.name.lowercase(java.util.Locale.ROOT) }
                .map { tag -> io.github.ponpokoo.mastodonclient.domain.model.FeaturedTag(tag.id, tag.name,
                    (tag.statusesCount as? JsonPrimitive)?.content?.toLongOrNull()?.takeIf { it >= 0 }) }
        } catch (error: HttpException) {
            if (error.code() == 404 || error.code() == 405 || error.code() == 501) emptyList() else throw error
        }
    }

    suspend fun getProfileStatuses(session: AccountSession, accountId: String, tab: ProfileStatusTab, maxId: String?) =
        getProfileStatusesPage(session, accountId, tab, maxId)

    suspend fun getTaggedProfileStatuses(session: AccountSession, accountId: String, tab: ProfileStatusTab,
        hashtag: String, maxId: String?) = getProfileStatusesPage(session, accountId, tab, maxId, hashtag)

    private suspend fun getProfileStatusesPage(session: AccountSession, accountId: String, tab: ProfileStatusTab,
        maxId: String?, hashtag: String? = null): Result<TimelinePage> = runCatching {
        val readVersion = statusCache.nextReadVersion()
        val api = if (hashtag == null) apiClientFactory.create(session.instanceUrl, session.accessToken)
            else apiClientFactory.createForProfileTags(session.instanceUrl, session.accessToken)
        val response = api.getAccountStatuses(
            id = accountId,
            excludeReplies = tab == ProfileStatusTab.Posts,
            onlyMedia = tab == ProfileStatusTab.Media,
            maxId = maxId,
            excludeReblogs = hashtag != null,
            tagged = hashtag,
        )
        val statuses = response.map { statusCache.cacheStatus(session, it.toDomain(), readVersion) }
        TimelinePage(statuses, response.lastOrNull()?.id, response.size < 20)
    }

    suspend fun getAccountList(session: AccountSession, accountId: String, followers: Boolean, maxId: String?) =
        getAccountListPage(session, accountId, followers, maxId).map(AccountListPage::accounts)

    suspend fun getAccountListPage(session: AccountSession, accountId: String, followers: Boolean, maxId: String?) = runCatching {
        val api = apiClientFactory.create(session.instanceUrl, session.accessToken)
        val response = if (followers) api.getFollowers(accountId, maxId) else api.getFollowing(accountId, maxId)
        if (!response.isSuccessful) throw retrofit2.HttpException(response)
        val accounts = response.body().orEmpty().map(AccountDto::toDomain)
        val nextMaxId = nextAccountListCursor(response.headers()["Link"])
        AccountListPage(accounts, nextMaxId, nextMaxId == null || accounts.isEmpty())
    }

    suspend fun getLists(session: AccountSession) = runCatching {
        apiClientFactory.create(session.instanceUrl, session.accessToken)
            .getLists()
            .map { MastodonList(it.id, it.title) }
    }

    suspend fun addAccountToList(session: AccountSession, listId: String, accountId: String) = runCatching {
        try {
            apiClientFactory.create(session.instanceUrl, session.accessToken)
                .addAccountsToList(listId, listOf(accountId))
        } catch (error: HttpException) {
            if (error.code() == 422) throw TimelineOperationConflict(TimelineOperationFailure.AlreadyInList, error)
            throw error
        }
        Unit
    }

    suspend fun getListAccounts(session: AccountSession, listId: String, maxId: String?) = try {
        val response = apiClientFactory.create(session.instanceUrl, session.accessToken).getListAccounts(listId, maxId)
        if (!response.isSuccessful) throw HttpException(response)
        val accounts = response.body().orEmpty().map(AccountDto::toDomain)
        val nextMaxId = nextAccountListCursor(response.headers()["Link"])
        Result.success(AccountListPage(accounts, nextMaxId, nextMaxId == null || accounts.isEmpty()))
    } catch (error: kotlinx.coroutines.CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error)
    }

    suspend fun removeAccountFromList(session: AccountSession, listId: String, accountId: String) = try {
        apiClientFactory.create(session.instanceUrl, session.accessToken).removeAccountsFromList(listId, listOf(accountId))
        Result.success(Unit)
    } catch (error: kotlinx.coroutines.CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error)
    }

    suspend fun getFollowRequests(session: AccountSession, maxId: String?): Result<AccountListPage> = requestResult {
        val response = apiClientFactory.create(session.instanceUrl, session.accessToken).getFollowRequests(maxId, limit = 40)
        if (!response.isSuccessful) throw HttpException(response)
        val accounts = response.body().orEmpty().map(AccountDto::toDomain)
        val next = nextAccountListCursor(response.headers()["Link"])
        AccountListPage(accounts, next, endReached = next == null)
    }

    suspend fun resolveFollowRequest(session: AccountSession, accountId: String, decision: FollowRequestDecision): Result<Unit> =
        requestResult {
            val api = apiClientFactory.create(session.instanceUrl, session.accessToken)
            val response = when (decision) {
                FollowRequestDecision.Approve -> api.authorizeFollowRequest(accountId)
                FollowRequestDecision.Reject -> api.rejectFollowRequest(accountId)
            }
            if (!response.isSuccessful) throw HttpException(response)
        }

    suspend fun getRelationships(session: AccountSession, accountIds: List<String>) = runCatching {
        if (accountIds.isEmpty()) emptyMap()
        else apiClientFactory.create(session.instanceUrl, session.accessToken)
            .getRelationships(accountIds).associate { it.id to it.toDomain() }
    }

    suspend fun reportAccount(session: AccountSession, accountId: String, comment: String, forward: Boolean) = runCatching {
        apiClientFactory.create(session.instanceUrl, session.accessToken).report(accountId, comment, forward)
        Unit
    }

    suspend fun reportStatus(session: AccountSession, accountId: String, statusId: String, comment: String) = runCatching {
        apiClientFactory.create(session.instanceUrl, session.accessToken)
            .report(accountId, comment, statusIds = listOf(statusId))
        Unit
    }

    suspend fun getEditableProfile(session: AccountSession): Result<EditableProfile> = requestResult {
        val account = apiClientFactory.create(session.instanceUrl, session.accessToken).verifyCredentials()
        check(account.id == session.accountId)
        val source = checkNotNull(account.source)
        val note = checkNotNull(source.note)
        val fields = checkNotNull(source.fields)
        EditableProfile(account.displayName, note, account.locked, fields.map { it.name to it.value })
    }

    suspend fun updateProfile(session: AccountSession, request: ProfileEditRequest): Result<UserProfile> = runCatching {
        val displayRequest = accountDisplay?.begin(session)
        val parts = linkedMapOf<String, okhttp3.RequestBody>()
        fun add(key: String, value: String) { parts[key] = value.toRequestBody("text/plain".toMediaType()) }
        request.displayName?.let { add("display_name", it) }
        request.note?.let { add("note", it) }
        request.locked?.let { add("locked", it.toString()) }
        request.discoverable?.let { add("discoverable", it.toString()) }
        request.fields?.let { fields ->
            // Mastodon discards blank rows. Send one to distinguish clearing all fields from omitting them.
            fields.ifEmpty { listOf("" to "") }.forEachIndexed { index, field ->
                add("fields_attributes[$index][name]", field.first)
                add("fields_attributes[$index][value]", field.second)
            }
        }
        fun imagePart(name: String, path: String?): MultipartBody.Part? = path?.let { filePath ->
            val file = File(filePath)
            val contentType = when (file.extension.lowercase()) {
                "png" -> "image/png"
                "gif" -> "image/gif"
                else -> "image/*"
            }
            MultipartBody.Part.createFormData(name, file.name, file.asRequestBody(contentType.toMediaType()))
        }
        val account = apiClientFactory.create(session.instanceUrl, session.accessToken).updateCredentials(
            parts, imagePart("avatar", request.avatarFilePath), imagePart("header", request.headerFilePath),
        )
        val registered = accountDisplay?.commit(displayRequest, account.toDomain().copy(displayName = account.displayName))
        account.toProfile(
            author = statusCache.rememberModerationAuthor(session, account.toDomain().withAccountDisplay(registered)),
            statuses = emptyList(), pinnedStatuses = emptyList(), nextMaxId = null,
            endReached = false, isOwnProfile = true,
        )
    }

    suspend fun getRelationship(session: AccountSession, accountId: String): AccountRelationship =
        apiClientFactory.create(session.instanceUrl, session.accessToken).getRelationships(listOf(accountId)).first().toDomain()
}
