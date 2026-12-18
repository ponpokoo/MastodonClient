package io.github.ponpokoo.mastodonclient.feature.status

import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.feature.common.FilterWarning
import io.github.ponpokoo.mastodonclient.domain.model.MediaDisplay
import io.github.ponpokoo.mastodonclient.feature.common.LocalReadingSettings
import androidx.compose.runtime.MutableState

internal class StatusMediaState(
    filterRevealed: MutableState<Boolean>,
    visibilityOverride: MutableState<Boolean?>,
) {
    var filterRevealed by filterRevealed
    var visibilityOverride by visibilityOverride
}

@Composable
internal fun rememberStatusMediaState(status: TimelineStatus): StatusMediaState {
    val reading = LocalReadingSettings.current
    val filterRevealed = rememberSaveable(status.filterScope, status.statusId, status.filterDisplay.mediaWarnings) {
        mutableStateOf(false)
    }
    val visibilityOverride = rememberSaveable(reading.accountKey, status.filterScope, status.statusId, status.sensitive) {
        mutableStateOf<Boolean?>(null)
    }
    return remember(filterRevealed, visibilityOverride) { StatusMediaState(filterRevealed, visibilityOverride) }
}

@Composable
internal fun StatusMediaSection(
    status: TimelineStatus,
    state: StatusMediaState,
    preferences: StatusDisplayPreferences,
    onMediaClick: ((List<MediaAttachment>, Int) -> Unit)?,
    useTimelineImagePreviews: Boolean,
) {
    if (status.mediaAttachments.isEmpty()) return
    val display = preferences.timelineDisplay
    val mediaPolicy = LocalReadingSettings.current.preferences.media
    val mediaRevealed = state.visibilityOverride ?: mediaPolicy.initiallyVisible(status.sensitive)
    Spacer(Modifier.height(4.dp))
    if (status.filterDisplay.mediaWarnings.isNotEmpty()) FilterWarning(
        status.filterDisplay.mediaWarnings, state.filterRevealed, { state.filterRevealed = !state.filterRevealed }, media = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            fontSize = display.fontSize.spValue(),
            lineHeight = display.lineHeightSp().sp,
        ),
    )
    if (status.filterDisplay.mediaWarnings.isEmpty() || state.filterRevealed) {
        MediaGrid(
            status.mediaAttachments,
            onMediaClick,
            display.thumbnailSize,
            preferences.gifAutoplay,
            preferences.videoAutoplay,
            audioAuthorAvatarUrl = status.author.avatarUrl,
            useTimelineImagePreviews = useTimelineImagePreviews,
            onHideMedia = if (status.sensitive || mediaPolicy == MediaDisplay.HideAll) {
                { state.visibilityOverride = false }
            } else null,
            onRevealMedia = if (mediaRevealed) null else { { state.visibilityOverride = true } },
            revealMediaLabel = if (status.sensitive) stringResource(R.string.post_reveal_sensitive_media) else stringResource(R.string.filter_warning_show_media),
        )
    }
}
