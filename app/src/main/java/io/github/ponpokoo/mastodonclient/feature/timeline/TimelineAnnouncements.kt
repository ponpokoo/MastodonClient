package io.github.ponpokoo.mastodonclient.feature.timeline

import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.ServerAnnouncement
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession
import io.github.ponpokoo.mastodonclient.feature.common.messageOrResource
import io.github.ponpokoo.mastodonclient.feature.common.messageResource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class TimelineAnnouncements(
    private val _uiState: MutableStateFlow<TimelineUiState>,
    private val requestScope: CoroutineScope,
    private val announcementTimeMillis: () -> Long,
    private val currentSnapshot: () -> BrowsingSession.Snapshot?,
    private val isNetworkAvailable: () -> Boolean,
    private val getAnnouncements: suspend (BrowsingSession.Snapshot) -> Result<List<ServerAnnouncement>>,
    private val dismissAnnouncement: suspend (BrowsingSession.Snapshot, String) -> Result<Unit>,
) {
    private var lastAnnouncementsCheck: Long? = null
    private val readingAnnouncementIds = mutableSetOf<String>()
    private val readAnnouncementVersions = mutableMapOf<String, String?>()

    fun reset() {
        lastAnnouncementsCheck = null
        readingAnnouncementIds.clear()
        readAnnouncementVersions.clear()
    }

    fun showAnnouncements() {
        _uiState.update { it.copy(announcementsVisible = true) }
        loadAnnouncements(manual = true)
    }

    fun refreshAnnouncementsIfNeeded() {
        val lastCheck = lastAnnouncementsCheck
        if (lastCheck != null && announcementTimeMillis() - lastCheck < 30 * 60 * 1_000L) return
        if (!isNetworkAvailable()) return
        loadAnnouncements(manual = false)
    }

    private fun loadAnnouncements(manual: Boolean) {
        val snapshot = currentSnapshot() ?: return
        if (_uiState.value.isLoadingAnnouncements) return
        lastAnnouncementsCheck = announcementTimeMillis()
        readAnnouncementVersions.clear()
        _uiState.update { it.copy(isLoadingAnnouncements = true, announcementsError = null) }
        requestScope.launch {
            getAnnouncements(snapshot)
                .onSuccess { announcements ->
                    // A read request can finish while a new list is being fetched.
                    val merged = announcements.map { announcement ->
                        if (readAnnouncementVersions.containsKey(announcement.id) &&
                            readAnnouncementVersions[announcement.id] == announcement.updatedAt
                        ) announcement.copy(read = true) else announcement
                    }
                    readAnnouncementVersions.keys.retainAll(announcements.map { it.id }.toSet())
                    _uiState.update {
                        it.copy(announcements = merged, isLoadingAnnouncements = false)
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoadingAnnouncements = false,
                            announcementsError = if (manual || it.announcementsVisible)
                                error.messageOrResource(messageResource(R.string.timeline_announcements_load_failed)) else null,
                        )
                    }
                }
        }
    }

    fun onAnnouncementsShown(ids: Set<String>) {
        val snapshot = currentSnapshot() ?: return
        val state = _uiState.value
        if (!state.announcementsVisible || state.isLoadingAnnouncements || state.announcementsError != null) return
        state.announcements.filter { it.id in ids && it.read == false }.forEach { announcement ->
            if (!readingAnnouncementIds.add(announcement.id)) return@forEach
            requestScope.launch {
                try {
                    dismissAnnouncement(snapshot, announcement.id)
                        .onSuccess {
                            readAnnouncementVersions[announcement.id] = announcement.updatedAt
                            _uiState.update { current ->
                                current.copy(announcements = current.announcements.map {
                                    if (it.id == announcement.id && it.updatedAt == announcement.updatedAt)
                                        it.copy(read = true) else it
                                })
                            }
                        }
                } finally {
                    if (currentSnapshot() == snapshot) readingAnnouncementIds.remove(announcement.id)
                }
            }
        }
    }

    fun dismissAnnouncements() {
        _uiState.update { it.copy(announcementsVisible = false) }
    }
}
