package io.github.ponpokoo.mastodonclient.feature.web

import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession
import io.github.ponpokoo.mastodonclient.feature.common.SessionScopedViewModel
import java.net.URI
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal class PostLinkViewModel(
    private val repository: TimelineRepository,
    browsing: BrowsingSession,
) : SessionScopedViewModel(browsing) {
    private var lookup: Job? = null

    init {
        observeSession()
    }

    fun resolve(url: String, onResult: (String?) -> Unit) {
        cancelLookup()
        val snapshot = currentSnapshot()
        val account = snapshot?.account
        if (snapshot == null || account == null || !isPostUrl(url)) {
            onResult(null)
            return
        }
        lookup = requestScope.launch {
            val resolution = withTimeoutOrNull(3_000) {
                repository.resolveStatusUrl(account, url)
            } ?: Result.success(null)
            onResult(resolution.forSession(snapshot).getOrNull())
        }
    }

    fun cancelLookup() {
        lookup?.cancel()
        lookup = null
    }

    override fun onSessionChanged(snapshot: BrowsingSession.Snapshot) = cancelLookup()
}

private val postPath = Regex("/(?:@[^/]+|notes)/[^/]+/?")

private fun isPostUrl(url: String): Boolean {
    val uri = runCatching { URI(url) }.getOrNull() ?: return false
    val authority = uri.rawAuthority ?: return false
    return uri.scheme in setOf("http", "https") && '@' !in authority &&
        uri.rawPath?.matches(postPath) == true
}
