package io.github.ponpokoo.mastodonclient.feature.profile

import io.github.ponpokoo.mastodonclient.feature.common.resolve
import io.github.ponpokoo.mastodonclient.feature.common.UiMessage
import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.core.preferences.AvatarIconShape
import io.github.ponpokoo.mastodonclient.domain.model.AccountRelationship
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.domain.model.UserProfile
import io.github.ponpokoo.mastodonclient.feature.common.ProfileImage
import io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel
import io.github.ponpokoo.mastodonclient.feature.common.profileHeaderModel
import io.github.ponpokoo.mastodonclient.feature.common.toShape
import io.github.ponpokoo.mastodonclient.feature.media.MediaSourceGroup
import io.github.ponpokoo.mastodonclient.feature.media.mediaTransitionThumbnail

private val HeaderBannerHeight = 140.dp
private val AvatarRingPadding = 2.dp
private val AvatarImageSize = 84.dp
private val AvatarOuterSize = AvatarImageSize + AvatarRingPadding * 2
private val AvatarTopOffset = 106.dp
private val AvatarBottomEdge = AvatarTopOffset + AvatarOuterSize

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ProfileHeroHeader(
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
) {
    var profileMenuExpanded by remember { mutableStateOf(false) }
    val innerAvatarShape = avatarIconShape.toShape()
    val outerAvatarShape = when (avatarIconShape) {
        AvatarIconShape.Circle -> CircleShape
        AvatarIconShape.Square -> RoundedCornerShape(12.dp)
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Reserve the same space before and after the relationship arrives.
        val actionLabels = if (profile.isOwnProfile) listOf(stringResource(R.string.profile_edit_title))
            else listOf(stringResource(R.string.account_follow_checking), stringResource(R.string.account_follow), stringResource(R.string.account_following), stringResource(R.string.account_follow_request), stringResource(R.string.account_follow_requested))
        val actionMeasurer = rememberTextMeasurer()
        val actionDensity = LocalDensity.current
        val actionStyle = MaterialTheme.typography.labelLarge
        val naturalTextWidth = with(actionDensity) {
            actionLabels.maxOf { actionMeasurer.measure(it, actionStyle).size.width }.toDp()
        }
        val horizontalPadding = 32.dp
        val actionContentPadding = if (profile.isOwnProfile) horizontalPadding
            else horizontalPadding + ButtonDefaults.IconSize + ButtonDefaults.IconSpacing + 6.dp
        val avatarReservedSpan = AvatarOuterSize + 12.dp
        // The text-only editor stays beside the avatar and wraps when needed.
        val actionsBelowAvatar = !profile.isOwnProfile &&
            naturalTextWidth + actionContentPadding + 56.dp > maxWidth - 32.dp - avatarReservedSpan
        val actionsWidth = maxWidth - 32.dp - if (actionsBelowAvatar) 0.dp else avatarReservedSpan
        val followButtonWidth = (naturalTextWidth + actionContentPadding)
            .coerceAtMost((actionsWidth - 56.dp).coerceAtLeast(1.dp))
        val actionTextHeight = with(actionDensity) {
            // Keep a small rounding margin through the button's dp padding.
            (actionLabels.maxOf { label ->
                actionMeasurer.measure(
                    label,
                    actionStyle,
                    constraints = Constraints(
                        maxWidth = (actionsWidth - 56.dp - actionContentPadding).coerceAtLeast(1.dp).roundToPx(),
                    ),
                ).size.height
            } + 2).toDp()
        }
        val actionButtonHeight = (
            actionTextHeight.coerceAtLeast(if (profile.isOwnProfile) 0.dp else ButtonDefaults.IconSize) +
                ProfileActionButtonContentPadding.calculateTopPadding() +
                ProfileActionButtonContentPadding.calculateBottomPadding()
            ).coerceAtLeast(ButtonDefaults.MinHeight)
        val actionsHeight = (actionButtonHeight + 12.dp).coerceAtLeast(54.dp)
        val headerHeight = if (actionsBelowAvatar) AvatarBottomEdge + actionsHeight + 8.dp
            else (HeaderBannerHeight + actionsHeight).coerceAtLeast(AvatarBottomEdge)

        Box(Modifier.fillMaxWidth().height(headerHeight)) {
            ProfileImage(
                model = if (profile.isOwnProfile) profileHeaderModel(
                    profile.headerUrl, state.headerRefreshRevision,
                ) else profile.headerUrl,
                identity = listOf(state.imageSessionKey, instanceUrl, profile.author.id, "header"),
                retainPreviousImage = profile.isOwnProfile,
                contentDescription = stringResource(R.string.profile_header_image),
                modifier = Modifier.fillMaxWidth().height(HeaderBannerHeight)
                    .mediaTransitionThumbnail(headerMedia, mediaSourceGroup, cornerRadiusDp = 0f)
                    .clickable { mediaSourceGroup.prepare(headerMedia); onHeaderClick() }
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentScale = ContentScale.Crop,
                onDisplayedPainter = { mediaSourceGroup.displayed(headerMedia, it) },
            )
            Box(
                modifier = Modifier.padding(start = 16.dp, top = AvatarTopOffset)
                    .align(Alignment.TopStart)
                    .size(AvatarOuterSize)
                    .background(MaterialTheme.colorScheme.surface, outerAvatarShape)
                    .padding(AvatarRingPadding)
                    .testTag("profile_avatar"),
            ) {
                ProfileImage(
                    model = accountAvatarModel(profile.author.avatarUrl),
                    identity = listOf(state.imageSessionKey, instanceUrl, profile.author.id, "avatar"),
                    retainPreviousImage = profile.isOwnProfile,
                    contentDescription = stringResource(R.string.profile_avatar_image),
                    modifier = Modifier.fillMaxSize()
                        .mediaTransitionThumbnail(
                            avatarMedia,
                            mediaSourceGroup,
                            cornerRadiusDp = 10f,
                            circular = avatarIconShape == AvatarIconShape.Circle,
                        )
                        .clip(innerAvatarShape)
                        .clickable { mediaSourceGroup.prepare(avatarMedia); onAvatarClick() }
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), innerAvatarShape),
                    contentScale = ContentScale.Crop,
                    onDisplayedPainter = { mediaSourceGroup.displayed(avatarMedia, it) },
                )
            }
            Box(modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp).width(actionsWidth)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                ) {
                    if (profile.isOwnProfile) {
                        EditProfileButton(
                            onClick = onEditProfile,
                            connectedLeading = true,
                            modifier = Modifier.weight(1f, fill = false)
                                .minimumInteractiveComponentSize().height(actionButtonHeight),
                        )
                    } else {
                        FollowActionButton(
                            relationship = relationship,
                            locked = profile.locked,
                            onClick = onToggleFollow,
                            modifier = Modifier.weight(1f, fill = false)
                                .width(followButtonWidth)
                                .minimumInteractiveComponentSize().height(actionButtonHeight),
                            enabled = !followActionInProgress,
                            allowCancelRequest = true,
                            connectedLeading = true,
                        )
                    }
                    Spacer(Modifier.width(ButtonGroupDefaults.ConnectedSpaceBetween))
                    Box {
                        FilledTonalIconButton(
                            onClick = { onProfileMenuOpen(); profileMenuExpanded = true },
                            shapes = IconButtonDefaults.shapes(
                                shape = ConnectedTrailingProfileShape,
                                pressedShape = ConnectedTrailingPressedShape,
                            ),
                            modifier = Modifier.minimumInteractiveComponentSize()
                                .width(48.dp).height(actionButtonHeight),
                        ) {
                            Icon(
                                Icons.Outlined.MoreVert,
                                contentDescription = stringResource(R.string.profile_more_menu),
                            )
                        }
                        ProfileDropdownMenu(
                            expanded = profileMenuExpanded,
                            onDismissRequest = { profileMenuExpanded = false },
                            actions = buildList {
                                if (profile.isOwnProfile) {
                                    onShareProfile?.let { action ->
                                        add(ProfileMenuAction(stringResource(R.string.action_share)) { profileMenuExpanded = false; action() })
                                    }
                                    webLinks?.profile?.takeIf(String::isNotBlank)?.let { url ->
                                        add(ProfileMenuAction(stringResource(R.string.action_open_in_browser)) { profileMenuExpanded = false; onOpenLink(url) })
                                    }
                                    add(ProfileMenuAction(stringResource(R.string.profile_lists_title), startsGroup = true) { profileMenuExpanded = false; onOpenLists() })
                                    add(ProfileMenuAction(stringResource(R.string.post_favourite)) { profileMenuExpanded = false; onOpenFavourites() })
                                    add(ProfileMenuAction(stringResource(R.string.post_bookmark)) { profileMenuExpanded = false; onOpenBookmarks() })
                                    if (state.supportsReactionHistory) {
                                        add(ProfileMenuAction(stringResource(R.string.profile_reacted_posts)) { profileMenuExpanded = false; onOpenReactions() })
                                    }
                                    webLinks?.settings?.let { url ->
                                        add(ProfileMenuAction(stringResource(R.string.profile_server_preferences), startsGroup = true) { profileMenuExpanded = false; onOpenLink(url) })
                                    }
                                } else {
                                    onShareProfile?.let { action ->
                                        add(ProfileMenuAction(stringResource(R.string.action_share)) { profileMenuExpanded = false; action() })
                                    }
                                    webLinks?.profile?.takeIf(String::isNotBlank)?.let { url ->
                                        add(ProfileMenuAction(stringResource(R.string.action_open_in_browser)) { profileMenuExpanded = false; onOpenLink(url) })
                                    }
                                    onAddProfileToList?.let { action ->
                                        add(ProfileMenuAction(stringResource(R.string.post_add_to_list)) { profileMenuExpanded = false; action() })
                                    }
                                    onMuteProfile?.let { action ->
                                        add(ProfileMenuAction(
                                            if (isProfileMuted) stringResource(R.string.account_unmute) else stringResource(R.string.account_mute),
                                            enabled = moderationReady,
                                            destructive = true,
                                            startsGroup = true,
                                        ) { profileMenuExpanded = false; action() })
                                    }
                                    onBlockProfile?.let { action ->
                                        add(ProfileMenuAction(
                                            if (isProfileBlocked) stringResource(R.string.account_unblock) else stringResource(R.string.account_block),
                                            enabled = moderationReady,
                                            destructive = true,
                                            startsGroup = onMuteProfile == null,
                                        ) { profileMenuExpanded = false; action() })
                                    }
                                    onReportProfile?.let { action ->
                                        add(ProfileMenuAction(
                                            stringResource(R.string.action_report),
                                            destructive = true,
                                            startsGroup = onMuteProfile == null && onBlockProfile == null,
                                        ) { profileMenuExpanded = false; action() })
                                    }
                                    moderationError?.let { error ->
                                        add(ProfileMenuAction(stringResource(R.string.profile_moderation_retry, error.resolve()), destructive = true, onClick = onRetryModeration))
                                    }
                                }
                                webLinks?.about?.let { url ->
                                    add(ProfileMenuAction(
                                        stringResource(R.string.profile_about_server),
                                        startsGroup = !profile.isOwnProfile || webLinks.settings == null,
                                    ) { profileMenuExpanded = false; onOpenLink(url) })
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
