package io.github.ponpokoo.mastodonclient.feature.compose

import io.github.ponpokoo.mastodonclient.core.preferences.ComposeDraft
import io.github.ponpokoo.mastodonclient.core.preferences.PostVisibility
import io.github.ponpokoo.mastodonclient.domain.model.DraftAttachment

internal fun ComposePostUiState.toDraft(
    sessionId: String,
    activeReplyToId: String?,
    editStatusId: String?,
    activeQuoteStatusId: String?,
    activeQuoteStatusUrl: String?,
    activeNativeQuote: Boolean,
) = ComposeDraft(
    key = draftKey(sessionId, activeReplyToId, editStatusId, activeQuoteStatusId, activeNativeQuote),
    sessionId = sessionId,
    replyToId = activeReplyToId,
    quotedStatusId = activeQuoteStatusId,
    quotedStatusUrl = activeQuoteStatusUrl,
    nativeQuote = activeNativeQuote,
    text = text,
    spoilerText = spoilerText,
    visibility = visibility,
    sensitive = sensitive,
    language = language,
    quotePolicy = quotePolicy,
    attachmentUris = attachments.map(DraftAttachment::uri),
    attachmentFileNames = attachments.associate { it.uri to it.fileName },
    attachmentMimeTypes = attachments.associate { it.uri to it.mimeType },
    attachmentDescriptions = attachments.associate { it.uri to it.description },
    attachmentMediaIds = attachments.mapNotNull { item -> item.mediaId?.let { item.uri to it } }.toMap(),
    pollOptions = pollOptions,
    pollExpiresInSeconds = pollExpiresInSeconds,
    pollMultiple = pollMultiple,
    pollHideTotals = pollHideTotals,
    updatedAtEpochMillis = System.currentTimeMillis(),
    isVisibilityInitialized = isVisibilityInitialized,
    needsInitialReplyMentions = needsInitialReplyMentions,
)

internal fun draftKey(
    sessionId: String,
    activeReplyToId: String?,
    editStatusId: String?,
    activeQuoteStatusId: String?,
    activeNativeQuote: Boolean,
): String {
    val base = "$sessionId:${activeReplyToId ?: "new"}:${editStatusId.orEmpty()}"
    return activeQuoteStatusId?.let {
        "$base:quote-$it:${if (activeNativeQuote) "native" else "link"}"
    } ?: base
}

internal fun ComposePostUiState.withDraft(draft: ComposeDraft, resolvedVisibility: PostVisibility) = copy(
    text = draft.text,
    spoilerText = draft.spoilerText,
    visibility = resolvedVisibility,
    isVisibilityInitialized = draft.isVisibilityInitialized || draft.replyToId == null,
    replyTargetFailed = false,
    needsInitialReplyMentions = draft.replyToId != null && draft.needsInitialReplyMentions,
    sensitive = draft.sensitive,
    language = draft.language,
    quotePolicy = draft.quotePolicy,
    attachments = draft.toAttachments(),
    pollOptions = draft.pollOptions,
    pollExpiresInSeconds = draft.pollExpiresInSeconds,
    pollMultiple = draft.pollMultiple,
    pollHideTotals = draft.pollHideTotals,
)

internal fun ComposeDraft?.toAttachments(): List<DraftAttachment> = this?.attachmentUris.orEmpty().map { uri ->
    DraftAttachment(
        uri = uri,
        fileName = this?.attachmentFileNames?.get(uri) ?: uri.substringAfterLast('/').ifBlank { "attachment" },
        mimeType = this?.attachmentMimeTypes?.get(uri) ?: "application/octet-stream",
        description = this?.attachmentDescriptions?.get(uri).orEmpty(),
        mediaId = this?.attachmentMediaIds?.get(uri),
    )
}
