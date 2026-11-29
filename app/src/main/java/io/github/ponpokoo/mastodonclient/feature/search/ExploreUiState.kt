package io.github.ponpokoo.mastodonclient.feature.search

import io.github.ponpokoo.mastodonclient.feature.common.messageResource
import io.github.ponpokoo.mastodonclient.feature.common.UiMessage
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.ExploreFeed
import io.github.ponpokoo.mastodonclient.domain.model.ExplorePage
import io.github.ponpokoo.mastodonclient.domain.model.SearchException
import io.github.ponpokoo.mastodonclient.domain.model.SearchFailure

data class ExploreTabState(val page: ExplorePage? = null, val loading: Boolean = false,
    val loadingMore: Boolean = false, val error: UiMessage? = null, val errorIsPagination: Boolean = false)

data class ExploreUiState(val selectedFeed: ExploreFeed = ExploreFeed.Posts,
    val tabs: Map<ExploreFeed, ExploreTabState> = emptyMap(), val busyTags: Set<String> = emptySet(),
    val actionMessage: UiMessage? = null, val sessionKey: String? = null)

internal fun Throwable.exploreMessage(): UiMessage.Resource = when (this) {
    is UnsupportedOperationException -> messageResource(R.string.explore_error_unsupported)
    is SearchException -> when (failure) {
        SearchFailure.Timeout -> messageResource(R.string.explore_error_timeout)
        SearchFailure.Authentication -> messageResource(R.string.explore_error_authentication)
        SearchFailure.RateLimited -> messageResource(R.string.explore_error_rate_limit)
        SearchFailure.Rejected -> messageResource(R.string.explore_error_rejected)
        else -> failure.message()
    }
    else -> messageResource(R.string.explore_error_unknown)
}
