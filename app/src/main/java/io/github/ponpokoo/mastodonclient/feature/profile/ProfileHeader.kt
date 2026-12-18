package io.github.ponpokoo.mastodonclient.feature.profile

import io.github.ponpokoo.mastodonclient.feature.common.UiMessage
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.core.preferences.AvatarIconShape
import io.github.ponpokoo.mastodonclient.domain.model.AccountRelationship
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.domain.model.UserProfile
import io.github.ponpokoo.mastodonclient.feature.common.StatusContentText
import io.github.ponpokoo.mastodonclient.feature.media.MediaSourceGroup

@Composable
internal fun ProfileHeaderSection(
    profile: UserProfile,
    state: ProfileUiState,
    avatarIconShape: AvatarIconShape,
    relationship: AccountRelationship?,
    mediaSourceGroup: MediaSourceGroup,
    headerMedia: MediaAttachment,
    avatarMedia: MediaAttachment,
    webLinks: ProfileWebLinks?,
    instanceUrl: String?,
    followActionInProgress: Boolean,
    moderationReady: Boolean,
    moderationError: UiMessage?,
    isProfileMuted: Boolean,
    isProfileBlocked: Boolean,
    onHeaderClick: () -> Unit,
    onAvatarClick: () -> Unit,
    onEditProfile: () -> Unit,
    onToggleFollow: () -> Unit,
    onProfileMenuOpen: () -> Unit,
    onShareProfile: (() -> Unit)?,
    onOpenLink: (String) -> Unit,
    onOpenLists: () -> Unit,
    onOpenFavourites: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenReactions: () -> Unit,
    onAddProfileToList: (() -> Unit)?,
    onMuteProfile: (() -> Unit)?,
    onBlockProfile: (() -> Unit)?,
    onReportProfile: (() -> Unit)?,
    onRetryModeration: () -> Unit,
    onFollowing: () -> Unit,
    onFollowers: () -> Unit,
    onSelectHashtag: (String) -> Unit,
    onRetryFeaturedTags: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().testTag("profile_header")) {
        ProfileHeroHeader(
            profile = profile,
            state = state,
            avatarIconShape = avatarIconShape,
            relationship = relationship,
            mediaSourceGroup = mediaSourceGroup,
            headerMedia = headerMedia,
            avatarMedia = avatarMedia,
            webLinks = webLinks,
            instanceUrl = instanceUrl,
            followActionInProgress = followActionInProgress,
            moderationReady = moderationReady,
            moderationError = moderationError,
            isProfileMuted = isProfileMuted,
            isProfileBlocked = isProfileBlocked,
            onHeaderClick = onHeaderClick,
            onAvatarClick = onAvatarClick,
            onEditProfile = onEditProfile,
            onToggleFollow = onToggleFollow,
            onProfileMenuOpen = onProfileMenuOpen,
            onShareProfile = onShareProfile,
            onOpenLink = onOpenLink,
            onOpenLists = onOpenLists,
            onOpenFavourites = onOpenFavourites,
            onOpenBookmarks = onOpenBookmarks,
            onOpenReactions = onOpenReactions,
            onAddProfileToList = onAddProfileToList,
            onMuteProfile = onMuteProfile,
            onBlockProfile = onBlockProfile,
            onReportProfile = onReportProfile,
            onRetryModeration = onRetryModeration,
        )
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 8.dp)) {
            ProfileIdentitySection(profile = profile, relationship = relationship)
            ProfileStatsGroup(
                statusesCount = profile.statusesCount,
                followingCount = profile.followingCount,
                followersCount = profile.followersCount,
                onFollowing = onFollowing,
                onFollowers = onFollowers,
            )
            if (profile.noteHtml.isNotBlank()) {
                StatusContentText(
                    contentHtml = profile.noteHtml,
                    customEmojis = profile.customEmojis,
                    onLinkClick = onOpenLink,
                )
            }
            ProfileFeaturedTags(
                state = state,
                hasBio = profile.noteHtml.isNotBlank(),
                onSelect = onSelectHashtag,
                onRetry = onRetryFeaturedTags,
            )
            ProfileFieldsSection(
                fields = profile.fields,
                customEmojis = profile.customEmojis,
                hasPrecedingContent = profile.noteHtml.isNotBlank() ||
                    state.featuredTags.isNotEmpty() || state.featuredTagsError != null,
                onOpenLink = onOpenLink,
            )
        }
    }
}
