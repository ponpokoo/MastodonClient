package io.github.ponpokoo.mastodonclient.feature.compose

import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.DraftMediaFailure
import io.github.ponpokoo.mastodonclient.domain.model.MediaRejectionReason
import io.github.ponpokoo.mastodonclient.feature.common.UiMessage
import io.github.ponpokoo.mastodonclient.feature.common.messageResource

internal fun DraftMediaFailure.displayMessage(): UiMessage.Resource = when (this) {
    is DraftMediaFailure.Rejected -> when (reason) {
        MediaRejectionReason.UnknownType -> messageResource(R.string.compose_media_unknown_type)
        MediaRejectionReason.UnsupportedType -> messageResource(R.string.compose_media_unsupported_type, mimeType)
        MediaRejectionReason.Unreadable -> messageResource(R.string.compose_media_unreadable)
        MediaRejectionReason.PermissionDenied -> messageResource(R.string.compose_media_permission_denied)
        MediaRejectionReason.TooManyAttachments -> messageResource(R.string.compose_media_too_many)
        MediaRejectionReason.IncompatibleCombination -> messageResource(R.string.compose_media_incompatible_combination)
        MediaRejectionReason.ConfigurationUnavailable -> messageResource(R.string.compose_media_configuration_unavailable)
    }
    DraftMediaFailure.Conflict.Quote -> messageResource(R.string.compose_quote_media_conflict)
    DraftMediaFailure.Conflict.Poll -> messageResource(R.string.compose_poll_media_conflict)
    is DraftMediaFailure.Transfer -> messageResource(when (this) {
        DraftMediaFailure.Transfer.ProcessingDelayed -> R.string.compose_media_processing_delayed
        DraftMediaFailure.Transfer.Timeout -> R.string.compose_media_timeout
        DraftMediaFailure.Transfer.Authorization -> R.string.compose_media_authorization
        DraftMediaFailure.Transfer.Unprocessable -> R.string.compose_media_unprocessable
        DraftMediaFailure.Transfer.Server -> R.string.compose_media_server_error
        DraftMediaFailure.Transfer.Connection -> R.string.compose_media_connection_error
        DraftMediaFailure.Transfer.Unknown -> R.string.compose_media_transfer_failed
    })
}
