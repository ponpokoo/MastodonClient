package io.github.ponpokoo.mastodonclient.domain.model

enum class TimelineOperationFailure {
    EmptyAccountList, MissingRelationship, AlreadyInList, ReactionHistoryUnsupported,
    ReactionAccountsUnsupported, EmptyPollSelection, ReactionUnsupported,
}

interface TimelineOperationError {
    val failure: TimelineOperationFailure
}

class InvalidTimelineOperation(override val failure: TimelineOperationFailure) :
    IllegalArgumentException(failure.name), TimelineOperationError

class TimelineOperationConflict(override val failure: TimelineOperationFailure, cause: Throwable) :
    IllegalStateException(failure.name, cause), TimelineOperationError

class UnsupportedTimelineOperation(override val failure: TimelineOperationFailure) :
    UnsupportedOperationException(failure.name), TimelineOperationError
