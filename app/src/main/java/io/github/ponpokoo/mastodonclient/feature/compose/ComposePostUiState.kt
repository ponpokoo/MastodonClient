package io.github.ponpokoo.mastodonclient.feature.compose

import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.ComposeDraft
import io.github.ponpokoo.mastodonclient.core.preferences.PostVisibility
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.ComposerConfiguration
import io.github.ponpokoo.mastodonclient.domain.model.CustomEmoji
import io.github.ponpokoo.mastodonclient.domain.model.DraftAttachment
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.feature.common.UiMessage

data class ComposePostUiState(
    val sessions: List<AccountSession> = emptyList(),
    val selectedSession: AccountSession? = null,
    val text: String = "",
    val spoilerText: String = "",
    val visibility: PostVisibility = PostVisibility.Public,
    val isVisibilityInitialized: Boolean = false,
    val sensitive: Boolean = false,
    val language: String? = null,
    val quotePolicy: String? = null,
    val quotePolicySupported: Boolean = false,
    val attachments: List<DraftAttachment> = emptyList(),
    val pollOptions: List<String> = emptyList(),
    val pollExpiresInSeconds: Long = 86_400,
    val pollMultiple: Boolean = false,
    val pollHideTotals: Boolean = false,
    val configuration: ComposerConfiguration = ComposerConfiguration(),
    val customEmojis: List<CustomEmoji> = emptyList(),
    val drafts: List<ComposeDraft> = emptyList(),
    val replyToStatus: TimelineStatus? = null,
    val replyToId: String? = null,
    val replyTargetFailed: Boolean = false,
    val needsInitialReplyMentions: Boolean = false,
    val quoteToStatus: TimelineStatus? = null,
    val quoteStatusId: String? = null,
    val quotingNative: Boolean = false,
    val mentionCandidates: List<StatusAuthor> = emptyList(),
    val isLoadingMentions: Boolean = false,
    val mentionSearchQuery: String = "",
    val mentionSearchResults: List<StatusAuthor> = emptyList(),
    val isSearchingMentions: Boolean = false,
    val preferences: AppPreferences = AppPreferences(),
    val isLoading: Boolean = true,
    val isPosting: Boolean = false,
    val isSavingDraft: Boolean = false,
    val isImportingMedia: Boolean = false,
    val pendingSharedMediaCount: Int = 0,
    val posted: Boolean = false,
    val errorMessage: UiMessage? = null,
    val altReminderVisible: Boolean = false,
    val actionMessage: UiMessage.Resource? = null,
) {
    val canClose: Boolean get() = !isPosting && !isSavingDraft && !posted

    internal val canSubmit: Boolean get() = selectedSession != null &&
        !isLoading && !isPosting && !isSavingDraft && !isImportingMedia && !posted &&
        (replyToId == null || replyToStatus != null) &&
        text.length <= configuration.maxCharacters &&
        (text.isNotBlank() || attachments.isNotEmpty())

    internal fun acceptsTextLength(length: Int): Boolean =
        length <= configuration.maxCharacters || length <= text.length
}
