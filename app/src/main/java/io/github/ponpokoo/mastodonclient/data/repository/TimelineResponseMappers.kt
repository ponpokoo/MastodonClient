package io.github.ponpokoo.mastodonclient.data.repository

import io.github.ponpokoo.mastodonclient.core.common.runCatchingCancellable as runCatching
import io.github.ponpokoo.mastodonclient.data.remote.dto.AccountDto
import io.github.ponpokoo.mastodonclient.data.remote.dto.NotificationDto
import io.github.ponpokoo.mastodonclient.data.remote.dto.StatusDto
import io.github.ponpokoo.mastodonclient.data.remote.dto.toDomain
import io.github.ponpokoo.mastodonclient.domain.model.AccountRelationship
import io.github.ponpokoo.mastodonclient.domain.model.EmojiReaction
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.domain.model.PreviewCard
import io.github.ponpokoo.mastodonclient.domain.model.ProfileField
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.TimelineNotification
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.model.UserProfile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement

/** Fedibird returns accounts directly; some compatible servers group them under a reaction. */
internal fun reactionAccountsFromResponse(response: JsonElement, reactionName: String, json: Json): List<AccountDto> {
    fun collect(value: JsonElement): List<AccountDto> = when (value) {
        is JsonArray -> value.flatMap(::collect)
        is JsonObject -> {
            if (listOf("id", "username", "acct").all(value::containsKey)) {
                listOf(json.decodeFromJsonElement<AccountDto>(value))
            } else {
                val name = ((value["name"] ?: value["emoji"] ?: value["reaction"]) as? JsonPrimitive)
                    ?.contentOrNull
                if (name != null && name.trim(':') != reactionName.trim(':')) {
                    emptyList()
                } else {
                    val nested = listOf("accounts", "account", "users", "reactors", "items", "data")
                        .mapNotNull(value::get)
                    val children = nested.ifEmpty {
                        listOfNotNull(value[reactionName], value[reactionName.trim(':')]).distinct()
                    }
                    children.flatMap(::collect)
                }
            }
        }
        else -> emptyList()
    }
    return collect(response).distinctBy(AccountDto::id)
}

internal fun StatusDto.toDomain(): TimelineStatus {
    val displayed = reblog ?: this
    return TimelineStatus(
        timelineId = id,
        statusId = displayed.id,
        createdAt = displayed.createdAt,
        author = displayed.account.toDomain(),
        boostedBy = account.takeIf { reblog != null }?.toDomain(),
        contentHtml = displayed.content,
        language = displayed.language,
        customEmojis = displayed.emojis.associate { it.shortcode to it.url },
        mentions = displayed.mentions.map { io.github.ponpokoo.mastodonclient.domain.model.StatusMention(it.id, it.acct, it.url) },
        quoteApproval = displayed.quoteApproval?.currentUser,
        filtered = if (displayed.filtered == null && filtered == null) null else (displayed.filtered.orEmpty() + if (reblog != null) filtered.orEmpty() else emptyList())
            .map { it.toDomain() },
        inReplyToId = displayed.inReplyToId,
        inReplyToAccountId = displayed.inReplyToAccountId,
        spoilerText = displayed.spoilerText,
        sensitive = displayed.sensitive,
        visibility = displayed.visibility,
        url = displayed.url,
        repliesCount = displayed.repliesCount,
        boostsCount = displayed.reblogsCount,
        favouritesCount = displayed.favouritesCount,
        favourited = displayed.favourited,
        reblogged = displayed.reblogged,
        bookmarked = displayed.bookmarked,
        pinned = displayed.pinned == true,
        applicationName = displayed.application?.name,
        applicationWebsite = displayed.application?.website,
        reactions = (displayed.emojiReactions ?: displayed.pleroma?.emojiReactions).orEmpty().map {
            EmojiReaction(
                name = it.name,
                count = it.count,
                reactedByMe = it.me,
                imageUrl = it.url?.takeIf { url -> url.isNotBlank() }
                    ?: it.staticUrl?.takeIf { url -> url.isNotBlank() },
                accountIds = it.accountIds.toSet(),
                domain = it.domain,
            )
        },
        previewCard = displayed.card?.let { card ->
            PreviewCard(
                url = card.url,
                title = card.title,
                description = card.description,
                type = card.type,
                byline = card.authorName.ifBlank { card.providerName },
                imageUrl = card.image,
                aspectRatio = if (card.width > 0 && card.height > 0) {
                    card.width.toFloat() / card.height
                } else null,
            )
        },
        poll = displayed.poll?.toDomain(),
        mediaAttachments = displayed.mediaAttachments.map {
            MediaAttachment(
                id = it.id,
                type = it.type,
                url = it.url,
                previewUrl = it.previewUrl,
                previewWidth = it.meta?.small?.width,
                previewHeight = it.meta?.small?.height,
                description = it.description,
                sensitive = displayed.sensitive,
                authorAvatarUrl = displayed.account.avatar.takeIf { _ -> it.type == "audio" }
                    ?.takeIf(String::isNotBlank),
                aspectRatio = it.meta?.let { meta ->
                    mediaAspectRatio(meta.original?.width, meta.original?.height, meta.original?.aspect)
                        ?: mediaAspectRatio(meta.width, meta.height, meta.aspect)
                        ?: mediaAspectRatio(meta.small?.width, meta.small?.height, meta.small?.aspect)
                },
            )
        },
    )
}

private fun mediaAspectRatio(width: Int?, height: Int?, aspect: Float?): Float? =
    if (width != null && height != null && width > 0 && height > 0) {
        width.toFloat() / height
    } else {
        aspect?.takeIf { it.isFinite() && it > 0f }
    }

internal fun io.github.ponpokoo.mastodonclient.data.remote.dto.PollDto.toDomain() =
    io.github.ponpokoo.mastodonclient.domain.model.StatusPoll(
        id = id,
        expiresAt = expiresAt,
        expired = expired,
        multiple = multiple,
        votesCount = votesCount,
        votersCount = votersCount,
        voted = voted,
        ownVotes = ownVotes.toSet(),
        customEmojis = emojis.associate { it.shortcode to it.url },
        options = options.map { option ->
            io.github.ponpokoo.mastodonclient.domain.model.PollOption(option.title, option.votesCount)
        },
    )

internal fun AccountDto.toDomain() = StatusAuthor(
    id = id,
    displayName = displayName.ifBlank { username },
    accountName = acct,
    avatarUrl = avatar,
    customEmojis = emojis.associate { it.shortcode to it.url },
    locked = locked,
)

internal fun nextAccountListCursor(linkHeader: String?): String? {
    val nextUrl = linkHeader?.let {
        Regex("""<([^>]+)>\s*;\s*rel="?next"?""", RegexOption.IGNORE_CASE)
            .find(it)?.groupValues?.getOrNull(1)
    } ?: return null
    val query = runCatching { java.net.URI(nextUrl).rawQuery }.getOrNull() ?: return null
    return query.split('&').firstOrNull { it.startsWith("max_id=") }
        ?.substringAfter('=')?.takeIf(String::isNotBlank)
        ?.let { java.net.URLDecoder.decode(it, Charsets.UTF_8.name()) }
}

internal fun io.github.ponpokoo.mastodonclient.data.remote.dto.RelationshipDto.toDomain() = AccountRelationship(
    following = following, followedBy = followedBy, blocking = blocking, blockedBy = blockedBy,
    muting = muting, requested = requested, mutingNotifications = mutingNotifications,
)

internal fun NotificationDto.toDomain() = TimelineNotification(
    id = id,
    type = type,
    createdAt = createdAt,
    account = account.toDomain(),
    status = status?.toDomain(),
    reactionEmoji = emoji?.takeIf { it.isNotBlank() } ?: emojiReaction?.name,
    reactionEmojiUrl = emojiUrl?.takeIf { it.isNotBlank() }
        ?: emojiReaction?.url?.takeIf { it.isNotBlank() }
        ?: emojiReaction?.staticUrl?.takeIf { it.isNotBlank() },
)

/** Pure shared account mapping; each retrieval path supplies its own paging defaults. */
internal fun AccountDto.toProfile(
    author: StatusAuthor,
    statuses: List<TimelineStatus>,
    pinnedStatuses: List<TimelineStatus>,
    nextMaxId: String?,
    endReached: Boolean,
    isOwnProfile: Boolean,
) = UserProfile(
    author = author, headerUrl = header, noteHtml = note,
    followersCount = followersCount, followingCount = followingCount, statusesCount = statusesCount,
    statuses = statuses, url = url, locked = locked, createdAt = createdAt,
    fields = fields.map { ProfileField(it.name, it.value, it.verifiedAt) },
    customEmojis = emojis.associate { it.shortcode to it.url },
    pinnedStatuses = pinnedStatuses, nextMaxId = nextMaxId, endReached = endReached,
    isOwnProfile = isOwnProfile,
)
