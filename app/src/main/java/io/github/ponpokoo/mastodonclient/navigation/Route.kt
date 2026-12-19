package io.github.ponpokoo.mastodonclient.navigation

import kotlinx.serialization.Serializable

sealed interface Route {
    @Serializable
    data object Login : Route

    @Serializable
    data object AddAccount : Route

    @Serializable
    data object Timeline : Route

    @Serializable
    data object FollowRequests : Route

    @Serializable
    data class StatusDetail(val statusId: String, val conversationSourceId: String? = null) : Route

    @Serializable
    data class ComposePost(
        val replyToId: String? = null,
        val editStatusId: String? = null,
        val quoteStatusId: String? = null,
        val quoteStatusUrl: String? = null,
        val nativeQuote: Boolean = false,
        val sharedText: String? = null,
        val sharedImageUri: String? = null,
        val sharedMediaUris: List<String> = emptyList(),
        val shareRequestId: String? = null,
        val showDrafts: Boolean = false,
    ) : Route

    @Serializable
    data class Settings(val initialPage: String = "Root") : Route

    @Serializable
    data class WebPage(val url: String) : Route

    @Serializable
    data class AccountProfile(val accountId: String, val openEditor: Boolean = false) : Route

    @Serializable
    data class AccountList(
        val accountId: String,
        val followers: Boolean,
    ) : Route

    @Serializable
    data class HashtagTimeline(val hashtag: String, val fromTrend: Boolean = false) : Route

    @Serializable
    data object Lists : Route

    @Serializable
    data class SavedTimeline(
        val kind: String,
        val listId: String? = null,
        val title: String,
    ) : Route

    @Serializable
    data class MediaViewer(
        val mediaJson: String,
        val initialIndex: Int = 0,
    ) : Route
}
