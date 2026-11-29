package io.github.ponpokoo.mastodonclient.feature.common

import io.github.ponpokoo.mastodonclient.domain.model.TimelineOperationFailure
import io.github.ponpokoo.mastodonclient.domain.model.TimelineOperationError
import io.github.ponpokoo.mastodonclient.R
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources

sealed interface UiMessage {
    data class Resource(@StringRes val id: Int, val arguments: List<Any?> = emptyList()) : UiMessage
    data class Raw(val text: String) : UiMessage
    data class Lines(val items: List<UiMessage>) : UiMessage
}

internal fun messageResource(@StringRes id: Int, vararg arguments: Any?): UiMessage.Resource =
    UiMessage.Resource(id, arguments.toList())

internal fun Throwable.messageOrResource(fallback: UiMessage.Resource, maxRawLength: Int = Int.MAX_VALUE): UiMessage =
    if (this is TimelineOperationError) messageResource(when (failure) {
        TimelineOperationFailure.EmptyAccountList -> R.string.accounts_list_empty_response
        TimelineOperationFailure.MissingRelationship -> R.string.account_relationship_load_failed
        TimelineOperationFailure.AlreadyInList -> R.string.list_account_already_added
        TimelineOperationFailure.ReactionHistoryUnsupported -> R.string.timeline_reaction_history_unsupported
        TimelineOperationFailure.ReactionAccountsUnsupported -> R.string.timeline_reaction_accounts_unsupported
        TimelineOperationFailure.EmptyPollSelection -> R.string.poll_select_option
        TimelineOperationFailure.ReactionUnsupported -> R.string.timeline_reaction_unsupported
    }) else message?.takeIf { it.length <= maxRawLength }?.let { UiMessage.Raw(it) } ?: fallback

internal fun UiMessage.resolve(resources: Resources): String = when (this) {
    is UiMessage.Raw -> text
    is UiMessage.Lines -> items.joinToString("\n") { it.resolve(resources) }
    is UiMessage.Resource -> if (arguments.isEmpty()) resources.getString(id) else resources.getString(
        id,
        *arguments.map { if (it is UiMessage) it.resolve(resources) else it }.toTypedArray(),
    )
}

@Composable
internal fun UiMessage.resolve(): String = resolve(LocalResources.current)
