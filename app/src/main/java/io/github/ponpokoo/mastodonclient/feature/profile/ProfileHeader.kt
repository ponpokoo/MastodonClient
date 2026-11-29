package io.github.ponpokoo.mastodonclient.feature.profile

import io.github.ponpokoo.mastodonclient.feature.common.resolve
import io.github.ponpokoo.mastodonclient.feature.common.UiMessage
import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ponpokoo.mastodonclient.core.preferences.AvatarIconShape
import io.github.ponpokoo.mastodonclient.domain.model.AccountRelationship
import io.github.ponpokoo.mastodonclient.domain.model.FeaturedTag
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.domain.model.ProfileField
import io.github.ponpokoo.mastodonclient.domain.model.UserProfile
import io.github.ponpokoo.mastodonclient.feature.common.CustomEmojiText
import io.github.ponpokoo.mastodonclient.feature.common.ProfileImage
import io.github.ponpokoo.mastodonclient.feature.common.StatusContentText
import io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel
import io.github.ponpokoo.mastodonclient.feature.common.currentDisplayLocale
import io.github.ponpokoo.mastodonclient.feature.common.profileHeaderModel
import io.github.ponpokoo.mastodonclient.feature.common.toShape
import io.github.ponpokoo.mastodonclient.feature.media.MediaSourceGroup
import io.github.ponpokoo.mastodonclient.feature.media.mediaTransitionThumbnail
import io.github.ponpokoo.mastodonclient.ui.theme.onProfileFollowedByContainer
import io.github.ponpokoo.mastodonclient.ui.theme.onProfileVerifiedContainer
import io.github.ponpokoo.mastodonclient.ui.theme.onReactionSelectedContainer
import io.github.ponpokoo.mastodonclient.ui.theme.profileFollowedByContainer
import io.github.ponpokoo.mastodonclient.ui.theme.profileVerifiedContainer
import io.github.ponpokoo.mastodonclient.ui.theme.reactionSelectedOutline
import java.net.URI
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val HeaderBannerHeight = 140.dp
private val AvatarRingPadding = 2.dp
private val AvatarImageSize = 84.dp
private val AvatarOuterSize = AvatarImageSize + AvatarRingPadding * 2
private val AvatarTopOffset = 106.dp
private val AvatarBottomEdge = AvatarTopOffset + AvatarOuterSize
private val FieldOuterCorner = 18.dp
private val FieldInnerCorner = 6.dp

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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProfileHeroHeader(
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

@Composable
private fun ProfileIdentitySection(
    profile: UserProfile,
    relationship: AccountRelationship?,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val handle = profileAccountHandle(profile.author.accountName, profile.url)
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val badgeStyle = MaterialTheme.typography.labelSmall
        val handleStyle = MaterialTheme.typography.bodyMedium
        val badgeHorizontalPadding = 8.dp
        val badgeModifier = Modifier
            .padding(start = 8.dp)
            .background(
                MaterialTheme.colorScheme.profileFollowedByContainer,
                CircleShape,
            )
            .padding(horizontal = badgeHorizontalPadding, vertical = 2.dp)
        val badgeWidth = measurer.measure(stringResource(R.string.profile_follows_you), badgeStyle).size.width +
            with(density) { badgeHorizontalPadding.roundToPx() * 2 }
        val handleWidth = measurer.measure(handle, handleStyle).size.width
        val extraWidth = with(density) { (if (profile.locked) 28.dp else 8.dp).roundToPx() }
        val badgeById = handleWidth + badgeWidth + extraWidth <= constraints.maxWidth
        val followed = relationship?.followedBy == true

        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CustomEmojiText(
                    text = profile.author.displayName,
                    emojis = profile.customEmojis,
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                if (followed && !badgeById) {
                    Text(
                        stringResource(R.string.profile_follows_you),
                        badgeModifier,
                        style = badgeStyle,
                        color = MaterialTheme.colorScheme.onProfileFollowedByContainer,
                        maxLines = 1,
                    )
                }
            }
            Row(
                modifier = Modifier.padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    handle,
                    Modifier.weight(1f, fill = false),
                    style = handleStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (profile.locked) {
                    Icon(
                        Icons.Outlined.Lock,
                        contentDescription = stringResource(R.string.account_locked),
                        modifier = Modifier.padding(start = 4.dp).size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (followed && badgeById) {
                    Text(
                        stringResource(R.string.profile_follows_you),
                        badgeModifier,
                        style = badgeStyle,
                        color = MaterialTheme.colorScheme.onProfileFollowedByContainer,
                        maxLines = 1,
                    )
                }
            }
            Row(
                modifier = Modifier.padding(top = 6.dp).semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.CalendarToday,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.profile_joined_date, formatProfileDate(profile.createdAt)),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileStatsGroup(
    statusesCount: Long,
    followingCount: Long,
    followersCount: Long,
    onFollowing: () -> Unit,
    onFollowers: () -> Unit,
) {
    val displayLocale = currentDisplayLocale()
    val postsText = remember(statusesCount, displayLocale) { NumberFormat.getIntegerInstance(displayLocale).format(statusesCount) }
    val followingText = remember(followingCount, displayLocale) { NumberFormat.getIntegerInstance(displayLocale).format(followingCount) }
    val followersText = remember(followersCount, displayLocale) { NumberFormat.getIntegerInstance(displayLocale).format(followersCount) }
    val countStyle = MaterialTheme.typography.titleMedium.copy(
        fontSize = 17.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
    )
    val labelStyle = MaterialTheme.typography.bodySmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
        val dividerWidth = 0.5.dp
        val columnWidthPx = with(density) { ((maxWidth - dividerWidth * 2) / 3).toPx() }
        val chevronPx = with(density) { 15.dp.toPx() }
        val itemPaddingPx = with(density) { 12.dp.toPx() }
        fun itemMinWidthPx(countText: String, label: String, interactive: Boolean): Float {
            val countWidth = measurer.measure(countText, countStyle, maxLines = 1).size.width.toFloat()
            val labelWidth = measurer.measure(label, labelStyle, maxLines = 1).size.width.toFloat() +
                if (interactive) chevronPx else 0f
            return maxOf(countWidth, labelWidth) + itemPaddingPx
        }
        val fitsThreeColumns =
            itemMinWidthPx(postsText, stringResource(R.string.profile_stats_posts), interactive = false) <= columnWidthPx &&
                itemMinWidthPx(followingText, stringResource(R.string.profile_stats_following), interactive = true) <= columnWidthPx &&
                itemMinWidthPx(followersText, stringResource(R.string.profile_stats_followers), interactive = true) <= columnWidthPx

        if (fitsThreeColumns) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProfileStatItem(
                    label = stringResource(R.string.profile_stats_posts),
                    formattedCount = postsText,
                    countStyle = countStyle,
                    labelStyle = labelStyle,
                    centered = true,
                    modifier = Modifier.weight(1f).testTag("profile_stat_posts"),
                    onClick = null,
                )
                Box(
                    Modifier
                        .width(dividerWidth)
                        .height(24.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
                ProfileStatItem(
                    label = stringResource(R.string.profile_stats_following),
                    formattedCount = followingText,
                    countStyle = countStyle,
                    labelStyle = labelStyle,
                    centered = true,
                    modifier = Modifier.weight(1f).testTag("profile_stat_following"),
                    onClick = onFollowing,
                )
                Box(
                    Modifier
                        .width(dividerWidth)
                        .height(24.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
                ProfileStatItem(
                    label = stringResource(R.string.profile_stats_followers),
                    formattedCount = followersText,
                    countStyle = countStyle,
                    labelStyle = labelStyle,
                    centered = true,
                    modifier = Modifier.weight(1f).testTag("profile_stat_followers"),
                    onClick = onFollowers,
                )
            }
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ProfileStatItem(
                    label = stringResource(R.string.profile_stats_posts),
                    formattedCount = postsText,
                    countStyle = countStyle,
                    labelStyle = labelStyle,
                    centered = false,
                    modifier = Modifier.testTag("profile_stat_posts"),
                    onClick = null,
                )
                ProfileStatItem(
                    label = stringResource(R.string.profile_stats_following),
                    formattedCount = followingText,
                    countStyle = countStyle,
                    labelStyle = labelStyle,
                    centered = false,
                    modifier = Modifier.testTag("profile_stat_following"),
                    onClick = onFollowing,
                )
                ProfileStatItem(
                    label = stringResource(R.string.profile_stats_followers),
                    formattedCount = followersText,
                    countStyle = countStyle,
                    labelStyle = labelStyle,
                    centered = false,
                    modifier = Modifier.testTag("profile_stat_followers"),
                    onClick = onFollowers,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProfileStatItem(
    label: String,
    formattedCount: String,
    countStyle: androidx.compose.ui.text.TextStyle,
    labelStyle: androidx.compose.ui.text.TextStyle,
    centered: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)?,
) {
    val interactive = onClick != null
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val motionScheme = MaterialTheme.motionScheme
    val scale by animateFloatAsState(
        targetValue = if (interactive && pressed) 0.96f else 1f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "profileStatScale",
    )
    val highlightColor by animateColorAsState(
        targetValue = if (interactive && pressed) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            Color.Transparent
        },
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "profileStatHighlight",
    )
    val pillShape = RoundedCornerShape(10.dp)

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .then(if (centered) Modifier.padding(horizontal = 4.dp) else Modifier)
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(pillShape)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = androidx.compose.material3.ripple(),
                            role = Role.Button,
                            onClick = onClick,
                        )
                } else {
                    Modifier
                },
            )
            .semantics(mergeDescendants = true) {},
        contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart,
    ) {
        Column(
            modifier = Modifier
                .then(if (centered) Modifier.fillMaxWidth() else Modifier)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .background(highlightColor, pillShape)
                .padding(horizontal = if (centered) 2.dp else if (interactive) 6.dp else 0.dp, vertical = 4.dp),
            horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = formattedCount,
                style = countStyle,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = label,
                    style = labelStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                if (interactive) {
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun ProfileFeaturedTags(
    state: ProfileUiState,
    hasBio: Boolean,
    onSelect: (String) -> Unit,
    onRetry: () -> Unit,
) {
    if (state.featuredTags.isEmpty() && state.featuredTagsError == null) return
    Column(Modifier.fillMaxWidth().padding(top = if (hasBio) 12.dp else 4.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.featuredTags.forEach { tag ->
                ProfileFeaturedTagChip(
                    tag = tag,
                    active = state.selectedHashtag == tag.name,
                    onClick = { onSelect(tag.name) },
                )
            }
        }
        if (state.featuredTagsError != null) {
            Text(
                state.featuredTagsError.resolve(),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProfileFeaturedTagChip(
    tag: FeaturedTag,
    active: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val motionScheme = MaterialTheme.motionScheme
    val cornerRadius by animateDpAsState(
        targetValue = if (active || pressed) 10.dp else 18.dp,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "featuredTagCorner",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "featuredTagScale",
    )
    val containerColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "featuredTagContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.onReactionSelectedContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "featuredTagContent",
    )
    val shape = RoundedCornerShape(cornerRadius)

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .heightIn(min = 36.dp)
            .semantics { selected = active },
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.reactionSelectedOutline) else null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (active) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = "#${tag.name}" + (tag.statusesCount?.let { " ($it)" } ?: ""),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun ProfileFieldsSection(
    fields: List<ProfileField>,
    customEmojis: Map<String, String>,
    hasPrecedingContent: Boolean,
    onOpenLink: (String) -> Unit,
) {
    if (fields.isEmpty()) return
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = if (hasPrecedingContent) 12.dp else 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        fields.forEachIndexed { index, field ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = profileFieldShape(index, fields.lastIndex),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        CustomEmojiText(
                            text = field.name,
                            emojis = customEmojis,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        StatusContentText(
                            field.valueHtml,
                            customEmojis = customEmojis,
                            onLinkClick = onOpenLink,
                        )
                    }
                    if (field.verifiedAt != null) {
                        Box(
                            modifier = Modifier.padding(start = 10.dp)
                                .size(24.dp)
                                .background(MaterialTheme.colorScheme.profileVerifiedContainer, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.Check,
                                contentDescription = stringResource(R.string.profile_link_verified),
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.onProfileVerifiedContainer,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun profileFieldShape(index: Int, lastIndex: Int): Shape = when {
    lastIndex <= 0 -> RoundedCornerShape(FieldOuterCorner)
    index == 0 -> RoundedCornerShape(
        topStart = FieldOuterCorner,
        topEnd = FieldOuterCorner,
        bottomStart = FieldInnerCorner,
        bottomEnd = FieldInnerCorner,
    )
    index == lastIndex -> RoundedCornerShape(
        topStart = FieldInnerCorner,
        topEnd = FieldInnerCorner,
        bottomStart = FieldOuterCorner,
        bottomEnd = FieldOuterCorner,
    )
    else -> RoundedCornerShape(FieldInnerCorner)
}

private fun profileAccountHandle(accountName: String, profileUrl: String): String {
    if ('@' in accountName) return "@$accountName"
    val host = runCatching { URI(profileUrl).host }.getOrNull().orEmpty()
    return if (host.isBlank()) "@$accountName" else "@$accountName@$host"
}

@Composable
private fun formatProfileDate(createdAt: String?): String {
    val pattern = stringResource(R.string.profile_joined_date_pattern)
    val displayLocale = currentDisplayLocale()
    if (createdAt.isNullOrBlank()) return "—"
    return runCatching {
        LocalDate.parse(createdAt.take(10)).format(DateTimeFormatter.ofPattern(pattern, displayLocale))
    }.getOrDefault(createdAt.take(10))
}
