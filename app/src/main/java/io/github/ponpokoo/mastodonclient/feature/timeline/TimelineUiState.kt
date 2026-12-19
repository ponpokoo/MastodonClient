package io.github.ponpokoo.mastodonclient.feature.timeline

import io.github.ponpokoo.mastodonclient.domain.model.HomeTimelineGap
import io.github.ponpokoo.mastodonclient.domain.model.HomeTimelineIndex
import io.github.ponpokoo.mastodonclient.domain.model.ServerAnnouncement
import io.github.ponpokoo.mastodonclient.domain.model.TimelineFeed
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.feature.common.NewItemsNoticeResult
import io.github.ponpokoo.mastodonclient.feature.common.UiMessage

data class TimelineUiState(
    val statuses: List<TimelineStatus> = emptyList(),
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val endReached: Boolean = false,
    val nextMaxId: String? = null,
    val errorMessage: UiMessage? = null,
    val announcements: List<ServerAnnouncement> = emptyList(),
    val announcementsVisible: Boolean = false,
    val isLoadingAnnouncements: Boolean = false,
    val announcementsError: UiMessage? = null,
    val refreshNewStatusCount: Int? = null,
    val selectedFeed: TimelineFeed = TimelineFeed.Home,
    val unseenStreamIds: Set<String> = emptySet(),
    val unseenRefreshIds: Set<String> = emptySet(),
    internal val newItemsNoticeResult: NewItemsNoticeResult? = null,
    val streamAutoScrollId: Long = 0,
    val streamAtTopCount: Int? = null,
    val resumeAnchorId: String? = null,
    val resumeOffset: Int = 0,
    val isResumedWindow: Boolean = false,
    val isHomeSyncing: Boolean = false,
    val isShowingSavedStatuses: Boolean = false,
    val homeIndex: HomeTimelineIndex? = null,
    val loadingGapId: String? = null,
    val automaticGapCheck: HomeTimelineGap? = null,
    val gapErrors: Map<String, UiMessage> = emptyMap(),
) {
    val pendingNewStatusIds: Set<String> get() = unseenStreamIds + unseenRefreshIds
    val hasUnreadAnnouncements: Boolean get() = announcements.any { it.read == false }
}
