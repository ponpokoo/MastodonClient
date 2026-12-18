package io.github.ponpokoo.mastodonclient.data.repository

import io.github.ponpokoo.mastodonclient.core.common.runCatchingCancellable as runCatching
import io.github.ponpokoo.mastodonclient.core.network.ApiClientFactory
import io.github.ponpokoo.mastodonclient.data.remote.dto.AccountDto
import io.github.ponpokoo.mastodonclient.data.remote.dto.StatusDto
import io.github.ponpokoo.mastodonclient.domain.model.AccountListPage
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.CreateStatusRequest
import io.github.ponpokoo.mastodonclient.domain.model.EditableStatus
import io.github.ponpokoo.mastodonclient.domain.model.InvalidTimelineOperation
import io.github.ponpokoo.mastodonclient.domain.model.StatusDetail
import io.github.ponpokoo.mastodonclient.domain.model.TimelineOperationFailure
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.model.UnsupportedTimelineOperation
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession.Change.StatusUpdated
import io.github.ponpokoo.mastodonclient.domain.session.StatusActionField
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json

internal class TimelineStatusOperations(
    private val apiClientFactory: ApiClientFactory,
    private val statusCache: TimelineStatusCache,
    private val capabilitiesRepository: ServerCapabilitiesRepository,
    private val json: Json,
    private val onReactionSucceeded: suspend (AccountSession, String) -> Unit,
) {
    suspend fun translateStatus(session: AccountSession, statusId: String, language: String) = requestResult {
        val translated = apiClientFactory.create(session.instanceUrl, session.accessToken).translateStatus(statusId, language)
        require(translated.content.isNotBlank()) { "Empty translation" }
        io.github.ponpokoo.mastodonclient.domain.model.StatusTranslation(
            translated.content, translated.language, translated.detectedSourceLanguage, translated.provider,
        )
    }

    suspend fun getTimelineStatus(session: AccountSession, timelineId: String): Result<TimelineStatus> = requestResult {
        val readVersion = statusCache.nextReadVersion()
        val status = apiClientFactory.create(session.instanceUrl, session.accessToken).getStatus(timelineId).toDomain()
        currentCoroutineContext().ensureActive()
        statusCache.cacheStatus(session, status, readVersion)
    }

    suspend fun refreshReplyCount(session: AccountSession, statusId: String): Result<TimelineStatus> = requestResult {
        val readVersion = statusCache.nextReadVersion()
        val status = apiClientFactory.create(session.instanceUrl, session.accessToken).getStatus(statusId).toDomain()
        statusCache.commitReplyCount(session, status, readVersion)
    }

    suspend fun getStatusDetail(
        session: AccountSession,
        statusId: String,
    ): Result<StatusDetail> = loadStatusDetail(session, statusId)

    suspend fun getStatusDetailAfterReply(
        session: AccountSession,
        statusId: String,
        replyToId: String,
    ): Result<StatusDetail> = loadStatusDetail(session, statusId, replyToId)

    private suspend fun loadStatusDetail(
        session: AccountSession,
        statusId: String,
        replyToId: String? = null,
    ): Result<StatusDetail> = requestResult { coroutineScope {
        val api = apiClientFactory.create(session.instanceUrl, session.accessToken)
        val readVersion = statusCache.nextReadVersion()
        val statusRequest = async { api.getStatus(statusId) }
        val contextRequest = async { api.getStatusContext(statusId) }
        val status = statusRequest.await()
        val context = contextRequest.await()
        statusCache.commitConversation(session, statusId, status, context, replyToId, readVersion)
    } }

    suspend fun getRebloggedBy(session: AccountSession, statusId: String, maxId: String?) =
        loadAccounts(session) { getRebloggedBy(statusId, maxId) }

    suspend fun getFavouritedBy(session: AccountSession, statusId: String, maxId: String?) =
        loadAccounts(session) { getFavouritedBy(statusId, maxId) }

    suspend fun getEmojiReactionedBy(session: AccountSession, statusId: String, reactionName: String,
        maxId: String?) = runCatching {
        if (!capabilitiesRepository.get(session.instanceUrl).supportsReactionAccounts) {
            throw UnsupportedTimelineOperation(TimelineOperationFailure.ReactionAccountsUnsupported)
        }
        val response = apiClientFactory.create(session.instanceUrl, session.accessToken)
            .getEmojiReactionedBy(statusId, maxId)
        if (!response.isSuccessful) throw retrofit2.HttpException(response)
        val accounts = response.body()?.let { reactionAccountsFromResponse(it, reactionName, json) }
            .orEmpty().map(AccountDto::toDomain)
        val nextMaxId = nextAccountListCursor(response.headers()["Link"])
        AccountListPage(accounts, nextMaxId, nextMaxId == null)
    }

    suspend fun setFavourite(session: AccountSession, statusId: String, favourite: Boolean) =
        requestStatusUpdate(session, StatusActionField.Favourite) { if (favourite) favourite(statusId) else unfavourite(statusId) }

    suspend fun setReblogged(session: AccountSession, statusId: String, reblogged: Boolean) =
        requestStatusUpdate(session, StatusActionField.Reblog) { if (reblogged) reblog(statusId) else unreblog(statusId) }

    suspend fun setBookmarked(session: AccountSession, statusId: String, bookmarked: Boolean) =
        requestStatusUpdate(session, StatusActionField.Bookmark) { if (bookmarked) bookmark(statusId) else unbookmark(statusId) }

    suspend fun votePoll(
        session: AccountSession,
        statusId: String,
        pollId: String,
        choices: Set<Int>,
    ) = requestResult {
        if (choices.isEmpty()) throw InvalidTimelineOperation(TimelineOperationFailure.EmptyPollSelection)
        val api = apiClientFactory.create(session.instanceUrl, session.accessToken)
        val poll = api.votePoll(pollId, choices.sorted())
        val cached = statusCache.getStatusForVote(session, statusId) ?: api.getStatus(statusId).toDomain()
        currentCoroutineContext().ensureActive()
        statusCache.cacheStatusAction(session, StatusUpdated(cached.copy(poll = poll.toDomain()), StatusActionField.Poll))
    }

    suspend fun setPinned(session: AccountSession, statusId: String, pinned: Boolean) =
        requestStatusUpdate(session, StatusActionField.Pin) { if (pinned) pin(statusId) else unpin(statusId) }

    suspend fun deleteStatus(session: AccountSession, statusId: String) = requestResult {
        apiClientFactory.create(session.instanceUrl, session.accessToken).deleteStatus(statusId)
        statusCache.invalidateCachedStatus(session, statusId)
        Unit
    }

    suspend fun getEditableStatus(session: AccountSession, statusId: String) = requestResult {
        val api = apiClientFactory.create(session.instanceUrl, session.accessToken)
        val source = api.getStatusSource(statusId)
        val status = api.getStatus(statusId)
        EditableStatus(
            id = source.id,
            text = source.text,
            spoilerText = source.spoilerText,
            sensitive = status.sensitive,
            language = status.language,
        )
    }

    suspend fun updateStatus(session: AccountSession, status: EditableStatus) =
        requestStatusUpdate(session) {
            updateStatus(
                id = status.id,
                status = status.text,
                spoilerText = status.spoilerText.ifBlank { null },
                sensitive = status.sensitive,
                language = status.language?.ifBlank { null },
            )
        }

    suspend fun createStatus(
        session: AccountSession,
        text: String,
        replyToId: String?,
        idempotencyKey: String,
    ) = requestStatusUpdate(session) { createStatus(idempotencyKey, text, replyToId) }

    suspend fun createStatus(
        session: AccountSession,
        request: CreateStatusRequest,
        idempotencyKey: String,
    ) = requestStatusUpdate(session) {
        createStatus(
            idempotencyKey = idempotencyKey,
            status = request.text,
            inReplyToId = request.replyToId,
            quotedStatusId = request.quotedStatusId,
            mediaIds = request.mediaIds.ifEmpty { null },
            spoilerText = request.spoilerText.ifBlank { null },
            sensitive = request.sensitive,
            visibility = request.visibility,
            language = request.language?.ifBlank { null },
            quoteApprovalPolicy = request.quotePolicy,
            pollOptions = request.pollOptions.ifEmpty { null },
            pollExpiresInSeconds = request.pollExpiresInSeconds,
            pollMultiple = request.pollMultiple.takeIf { request.pollOptions.isNotEmpty() },
            pollHideTotals = request.pollHideTotals.takeIf { request.pollOptions.isNotEmpty() },
        )
    }

    suspend fun setFedibirdReaction(
        session: AccountSession,
        statusId: String,
        emoji: String?,
    ): Result<TimelineStatus> {
        val capabilities = runCatching { capabilitiesRepository.get(session.instanceUrl) }.getOrElse { return Result.failure(it) }
        if (!capabilities.supportsReactionActions) {
            return Result.failure(UnsupportedTimelineOperation(TimelineOperationFailure.ReactionUnsupported))
        }
        val result = requestStatusUpdate(session, StatusActionField.Reaction) {
            if (emoji == null) removeFedibirdReaction(statusId)
            else addFedibirdReaction(statusId, emoji)
        }
        if (emoji != null && result.isSuccess) {
            // History storage must not turn a successful server action into a failed one.
            runCatching { onReactionSucceeded(session, emoji) }
        }
        return result
    }

    private suspend fun requestStatusUpdate(
        session: AccountSession,
        field: StatusActionField? = null,
        request: suspend io.github.ponpokoo.mastodonclient.data.remote.MastodonApi.() -> StatusDto,
    ) = requestResult {
        val status = apiClientFactory.create(session.instanceUrl, session.accessToken).request().toDomain()
        statusCache.commitStatusUpdate(session, status, field)
    }

    private suspend fun loadAccounts(
        session: AccountSession,
        request: suspend io.github.ponpokoo.mastodonclient.data.remote.MastodonApi.() -> retrofit2.Response<List<AccountDto>>,
    ) = runCatching {
        val response = apiClientFactory.create(session.instanceUrl, session.accessToken).request()
        if (!response.isSuccessful) throw retrofit2.HttpException(response)
        val accounts = response.body().orEmpty().map(AccountDto::toDomain)
        val nextMaxId = nextAccountListCursor(response.headers()["Link"])
        AccountListPage(accounts, nextMaxId, nextMaxId == null)
    }
}
