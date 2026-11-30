package io.github.ponpokoo.mastodonclient.feature.profile


import io.github.ponpokoo.mastodonclient.feature.common.resolve
import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import io.github.ponpokoo.mastodonclient.feature.common.DestructiveConfirmButton
import io.github.ponpokoo.mastodonclient.feature.common.StatusConfirmation
import io.github.ponpokoo.mastodonclient.feature.common.StatusConfirmationAction
import io.github.ponpokoo.mastodonclient.feature.common.showTwoSecondSnackbar
import android.content.Intent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import java.io.File
import io.github.ponpokoo.mastodonclient.domain.model.*
import io.github.ponpokoo.mastodonclient.feature.status.ConfirmStatusActionDialog
import io.github.ponpokoo.mastodonclient.feature.status.ListPickerDialog
import io.github.ponpokoo.mastodonclient.feature.status.StatusMenuDialog
import io.github.ponpokoo.mastodonclient.feature.status.StatusReportDialog
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.feature.timeline.animateToTimelineTop

private enum class ProfileAccountAction { Unfollow, CancelFollowRequest, Mute, Unmute, Block, Unblock }

@Composable
internal fun ProfileScreen(
    viewModel: ProfileViewModel,
    preferences: AppPreferences,
    padding: PaddingValues,
    snackbarHostState: SnackbarHostState,
    onStatusClick: (String) -> Unit,
    onReply: (TimelineStatus) -> Unit,
    onQuote: (TimelineStatus, QuoteMode) -> Unit,
    onOpenLink: (String) -> Unit,
    onAccountClick: (String) -> Unit,
    onMediaClick: (List<MediaAttachment>, Int) -> Unit,
    onFollowers: (String) -> Unit,
    onFollowing: (String) -> Unit,
    onOpenLists: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenFavourites: () -> Unit,
    onEditStatus: (String) -> Unit,
    modifier: Modifier = Modifier,
    openEditor: Boolean = false,
    profileListStates: List<androidx.compose.foundation.lazy.LazyListState>? = null,
    profileHeaderListState: androidx.compose.foundation.lazy.LazyListState? = null,
    onOpenReactions: () -> Unit = {},
    drawBehindBottomBar: Boolean = false,
    topContentPadding: androidx.compose.ui.unit.Dp = 0.dp,
    topBarVisibleHeight: () -> Float = { 0f },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.loadProfile() }
    key(state.imageSessionKey) {
        val listStates = profileListStates ?: List(ProfileStatusTab.entries.size) { rememberLazyListState() }
        val headerListState = profileHeaderListState ?: rememberLazyListState()
        val moderationMenu by viewModel.moderationMenuState.collectAsStateWithLifecycle()
        val context = LocalContext.current
        val resources = LocalResources.current
        var confirmAction by remember { mutableStateOf<ProfileAccountAction?>(null) }
        var reportOpen by remember { mutableStateOf(false) }
        val imageEdit by viewModel.profileImageEditState.collectAsStateWithLifecycle()
        val editableProfile by viewModel.editableProfile.collectAsStateWithLifecycle()
        DisposableEffect(viewModel) { onDispose { viewModel.dismissProfileEdit() } }
        var initialEditorHandled by rememberSaveable { mutableStateOf(false) }
        var statusMenu by remember(io.github.ponpokoo.mastodonclient.feature.common.LocalReadingSettings.current.transientSessionKey) {
            mutableStateOf<Pair<TimelineStatus, Boolean>?>(null)
        }
        var statusConfirmation by remember { mutableStateOf<StatusConfirmation?>(null) }
        var statusReport by remember { mutableStateOf<TimelineStatus?>(null) }
        var listStatus by remember { mutableStateOf<TimelineStatus?>(null) }
        var profileListOpen by remember { mutableStateOf(false) }
        val profile = state.profile
        val profileListState = listStates[state.profileSelectedTab.ordinal]
        var scrollAfterRefresh by remember { mutableStateOf(false) }
        var refreshStarted by remember { mutableStateOf(false) }

        LaunchedEffect(openEditor, profile?.author?.id) {
            if (openEditor && profile != null && !initialEditorHandled) {
                viewModel.beginProfileEdit()
                initialEditorHandled = true
            }
        }
        LaunchedEffect(state.message) {
            state.message?.let {
                snackbarHostState.showTwoSecondSnackbar(it.resolve(resources))
                viewModel.clearMessage(it)
            }
        }
        LaunchedEffect(state.isRefreshingProfile, state.profileSelectedTab) {
            if (state.isRefreshingProfile) {
                refreshStarted = true
            } else if (refreshStarted) {
                val returnToTop = scrollAfterRefresh
                refreshStarted = false
                scrollAfterRefresh = false
                if (returnToTop) profileListState.animateToTimelineTop(headerListState)
            }
        }

        androidx.compose.runtime.CompositionLocalProvider(
            io.github.ponpokoo.mastodonclient.feature.status.LocalPollVoteState provides
                io.github.ponpokoo.mastodonclient.feature.status.PollVoteUiState(state.imageSessionKey, state.votingPollIds),
        ) {
            ProfileContent(
                instanceUrl = state.instanceUrl,
                state = state,
                padding = padding,
                drawBehindBottomBar = drawBehindBottomBar,
                topContentPadding = topContentPadding,
                topBarVisibleHeight = topBarVisibleHeight,
                modifier = modifier,
                onRetry = viewModel::retryProfile,
                onRetryPosts = viewModel::retryProfile,
                onSelectHashtag = viewModel::selectHashtag,
                onRetryFeaturedTags = viewModel::retryFeaturedTags,
                onRefresh = {
                    scrollAfterRefresh = !preferences.keepPositionOnPullRefresh
                    refreshStarted = false
                    viewModel.refreshProfile()
                },
                onStatusClick = onStatusClick, onOpenLink = onOpenLink,
                onReply = onReply, onBoost = viewModel::toggleReblog, onQuote = onQuote,
                onFavourite = viewModel::toggleFavourite,
                onVotePoll = viewModel::votePoll,
                onBookmark = viewModel::toggleBookmark, onReact = viewModel::setReaction, onAccountClick = onAccountClick,
                onMediaClick = onMediaClick, relationship = state.relationship, selectedTab = state.profileSelectedTab,
                preferences = preferences,
                isLoadingMore = state.isLoadingMoreProfile, onSelectTab = viewModel::selectProfileTab, onLoadMore = viewModel::loadMoreProfile,
                onAutoLoadMore = viewModel::loadMoreProfileAutomatically,
                onFollowers = { profile?.author?.id?.let(onFollowers) },
                onFollowing = { profile?.author?.id?.let(onFollowing) },
                onHeaderClick = { profile?.headerUrl?.takeIf(String::isNotBlank)?.let { onMediaClick(listOf(MediaAttachment("profile-header", "image", it, it, resources.getString(R.string.profile_header_image), cacheRevision = state.headerRefreshRevision)), 0) } },
                onAvatarClick = { profile?.author?.avatarUrl?.takeIf(String::isNotBlank)?.let { onMediaClick(listOf(MediaAttachment("profile-avatar", "image", it, it, resources.getString(R.string.profile_avatar_image), isAccountAvatar = true)), 0) } },
                onEditProfile = { viewModel.beginProfileEdit() }, onToggleFollow = {
                    when {
                        state.relationship?.following == true -> confirmAction = ProfileAccountAction.Unfollow
                        state.relationship?.requested == true -> confirmAction = ProfileAccountAction.CancelFollowRequest
                        else -> viewModel.toggleFollow()
                    }
                },
                followActionInProgress = state.isMutating,
                onOpenLists = onOpenLists,
                onOpenBookmarks = onOpenBookmarks,
                onOpenFavourites = onOpenFavourites,
                onOpenReactions = onOpenReactions,
                onShareProfile = { profile?.url?.let {
                    context.startActivity(Intent.createChooser(
                        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, it),
                        resources.getString(R.string.profile_share_title),
                    ))
                } },
                onAddProfileToList = { profileListOpen = true; viewModel.loadLists() },
                onProfileMenuOpen = {
                    if (profile?.isOwnProfile == true) viewModel.loadReactionHistorySupport()
                    else if (profile != null) viewModel.loadModerationMenu()
                },
                moderationReady = moderationMenu.accountId == profile?.author?.id && moderationMenu.relationship != null && !moderationMenu.loading && !moderationMenu.busy,
                moderationError = moderationMenu.error,
                onRetryModeration = { viewModel.loadModerationMenu() },
                onMuteProfile = { confirmAction = if (moderationMenu.relationship?.muting == true) ProfileAccountAction.Unmute else ProfileAccountAction.Mute },
                onBlockProfile = { confirmAction = if (moderationMenu.relationship?.blocking == true) ProfileAccountAction.Unblock else ProfileAccountAction.Block },
                onReportProfile = { reportOpen = true },
                isProfileMuted = moderationMenu.relationship?.muting == true,
                isProfileBlocked = moderationMenu.relationship?.blocking == true,
                onMoreClick = { post, bodyVisible ->
                    if (post.author.id != state.currentAccountId) viewModel.loadModerationMenu(post.author.id)
                    statusMenu = post to bodyVisible
                },
                listStates = listStates,
                headerListState = headerListState,
            )
        }

        statusMenu?.let { (status, bodyVisible) ->
            StatusMenuDialog(
                status = status,
                bodyVisible = bodyVisible,
                moderation = moderationMenu.takeIf { it.accountId == status.author.id },
                onRetryRelationship = { viewModel.loadModerationMenu(status.author.id) },
                isOwnStatus = status.author.id == state.currentAccountId,
                onDismiss = { statusMenu = null },
                onOpenBrowser = {
                    statusMenu = null
                    status.url?.let { context.startActivity(Intent(Intent.ACTION_VIEW, it.toUri())) }
                },
                onPin = { statusMenu = null; viewModel.setPinned(status) },
                onEdit = { statusMenu = null; onEditStatus(status.statusId) },
                onDelete = { statusMenu = null; statusConfirmation = StatusConfirmation(StatusConfirmationAction.Delete, status) },
                onAddToList = { statusMenu = null; listStatus = status; viewModel.loadLists() },
                onFollow = { statusMenu = null; viewModel.followStatus(status) },
                onUnfollow = { statusMenu = null; statusConfirmation = StatusConfirmation(StatusConfirmationAction.Unfollow, status) },
                onMute = { statusMenu = null; statusConfirmation = StatusConfirmation((if (moderationMenu.relationship?.muting == true) StatusConfirmationAction.Unmute else StatusConfirmationAction.Mute), status) },
                onBlock = { statusMenu = null; statusConfirmation = StatusConfirmation((if (moderationMenu.relationship?.blocking == true) StatusConfirmationAction.Unblock else StatusConfirmationAction.Block), status) },
                onReport = { statusMenu = null; statusReport = status },
            )
        }
        statusConfirmation?.let { (action, status) ->
            ConfirmStatusActionDialog(action, status, { statusConfirmation = null }) {
                when (action) {
                    StatusConfirmationAction.Delete -> viewModel.deleteStatus(status)
                    StatusConfirmationAction.Unfollow -> viewModel.unfollowStatus(status)
                    StatusConfirmationAction.Mute -> viewModel.muteStatus(status)
                    StatusConfirmationAction.Unmute -> viewModel.muteStatus(status, false)
                    StatusConfirmationAction.Block -> viewModel.blockStatus(status)
                    StatusConfirmationAction.Unblock -> viewModel.blockStatus(status, false)
                }
            }
        }
        statusReport?.let { status ->
            StatusReportDialog(status, { statusReport = null }) { comment ->
                viewModel.reportStatus(status, comment)
                statusReport = null
            }
        }
        listStatus?.let { status ->
            ListPickerDialog(state.lists, state.isLoadingLists, { listStatus = null }) { listId ->
                viewModel.addToList(status, listId)
                listStatus = null
            }
        }
        if (profileListOpen) {
            ListPickerDialog(state.lists, state.isLoadingLists, { profileListOpen = false }) { listId ->
                viewModel.addProfileToList(listId)
                profileListOpen = false
            }
        }

        confirmAction?.let { action -> AlertDialog(
            onDismissRequest = { confirmAction = null }, title = { Text(when (action) {
                ProfileAccountAction.Mute -> stringResource(R.string.account_mute)
                ProfileAccountAction.Unmute -> stringResource(R.string.account_unmute_title)
                ProfileAccountAction.Unblock -> stringResource(R.string.account_unblock_title)
                ProfileAccountAction.Unfollow -> stringResource(R.string.tag_unfollow_title)
                ProfileAccountAction.CancelFollowRequest -> stringResource(R.string.profile_cancel_follow_request_title)
                ProfileAccountAction.Block -> stringResource(R.string.account_block)
            }) },
            text = { Text(stringResource(when (action) {
                ProfileAccountAction.Unfollow -> R.string.account_unfollow_confirmation
                ProfileAccountAction.CancelFollowRequest -> R.string.profile_cancel_follow_request_confirmation
                ProfileAccountAction.Mute -> R.string.account_mute_confirmation
                ProfileAccountAction.Unmute -> R.string.account_unmute_confirmation
                ProfileAccountAction.Unblock -> R.string.account_unblock_confirmation
                ProfileAccountAction.Block -> R.string.account_block_confirmation
            }, profile?.author?.displayName.orEmpty())) },
            confirmButton = {
                DestructiveConfirmButton(
                    text = when (action) {
                        ProfileAccountAction.Unfollow -> stringResource(R.string.action_unset)
                        ProfileAccountAction.CancelFollowRequest -> stringResource(R.string.action_retract)
                        ProfileAccountAction.Mute -> stringResource(R.string.account_mute_confirm)
                        ProfileAccountAction.Unmute -> stringResource(R.string.action_unset)
                        ProfileAccountAction.Block -> stringResource(R.string.account_block_confirm)
                        ProfileAccountAction.Unblock -> stringResource(R.string.action_unset)
                    },
                    onClick = {
                        when (action) {
                            ProfileAccountAction.Mute -> viewModel.setProfileMuted(true)
                            ProfileAccountAction.Unmute -> viewModel.setProfileMuted(false)
                            ProfileAccountAction.Unblock -> viewModel.setProfileBlocked(false)
                            ProfileAccountAction.Unfollow -> viewModel.toggleFollow()
                            ProfileAccountAction.CancelFollowRequest -> profile?.author?.id?.let {
                                viewModel.cancelFollowRequest(state.imageSessionKey, it)
                            }
                            ProfileAccountAction.Block -> viewModel.setProfileBlocked(true)
                        }
                        confirmAction = null
                    },
                )
            },
            dismissButton = { TextButton(onClick = { confirmAction = null }) { Text(stringResource(R.string.action_cancel)) } },
        ) }
        if (reportOpen) ReportDialog(onDismiss = { reportOpen = false }, onSubmit = { text, forward -> viewModel.report(text, forward); reportOpen = false })
        if (imageEdit.isOpen && profile?.isOwnProfile == true) {
            val edit = editableProfile?.getOrNull()
            if (edit != null) {
                EditProfileDialog(
                    edit, imageEdit, viewModel::selectProfileImage, viewModel::dismissProfileEdit, viewModel::updateProfile,
                    avatarUrl = profile.author.avatarUrl,
                    headerUrl = profile.headerUrl,
                )
                imageEdit.pendingCrop?.let { pending ->
                    ProfileImageCropDialog(pending, viewModel::cancelProfileImageCrop, viewModel::confirmProfileImageCrop)
                }
            } else {
                LoadEditableProfileDialog(
                    failed = editableProfile?.isFailure == true,
                    onRetry = viewModel::beginProfileEdit,
                    onDismiss = viewModel::dismissProfileEdit,
                )
            }
        }
    }
}

@Composable private fun ReportDialog(onDismiss: () -> Unit, onSubmit: (String, Boolean) -> Unit) {
    var text by remember { mutableStateOf("") }; var forward by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.profile_report_title)) }, text = { Column {
        OutlinedTextField(text, { text = it.take(1000) }, label = { Text(stringResource(R.string.report_reason)) }, minLines = 3)
        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(forward, { forward = it }); Text(stringResource(R.string.profile_report_forward)) }
    } }, confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onSubmit(text, forward) }) { Text(stringResource(R.string.action_send)) } }, dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } })
}

@Composable
private fun LoadEditableProfileDialog(failed: Boolean, onRetry: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.profile_edit_title)) },
        text = {
            if (failed) {
                Text(stringResource(R.string.profile_edit_load_failed), color = MaterialTheme.colorScheme.error)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.profile_loading))
                }
            }
        },
        confirmButton = { if (failed) TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun EditProfileDialog(
    profile: EditableProfile,
    images: ProfileImageEditState,
    onSelectImage: (ProfileImageSlot, String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (ProfileEditRequest) -> Unit,
    avatarUrl: String? = null,
    headerUrl: String? = null,
) {
    var name by remember(profile) { mutableStateOf(profile.displayName) }
    var note by remember(profile) { mutableStateOf(profile.note) }
    var locked by remember(profile) { mutableStateOf(profile.locked) }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {
        it?.let { uri -> onSelectImage(ProfileImageSlot.Avatar, uri.toString()) }
    }
    val headerPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {
        it?.let { uri -> onSelectImage(ProfileImageSlot.Header, uri.toString()) }
    }
    val fields = remember(profile) { profile.fields.toMutableStateList() }
    var addedFieldIndex by remember(profile) { mutableStateOf<Int?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
    val canChooseImage = !images.isSaving && images.importing.isEmpty() && images.pendingCrop == null
    val changes = profile.changesTo(EditableProfile(name, note, locked, fields.toList()))
    val hasChanges = changes != ProfileEditRequest() || images.avatarPath != null || images.headerPath != null
    val fieldShape = RoundedCornerShape(14.dp)
    val pillButtonShapes = ButtonDefaults.shapes(
        shape = CircleShape,
        pressedShape = RoundedCornerShape(10.dp),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.profile_edit_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    name, { name = it }, Modifier.fillMaxWidth(),
                    enabled = !images.isSaving, label = { Text(stringResource(R.string.profile_edit_display_name)) }, singleLine = true,
                    shape = fieldShape,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    note, { note = it }, Modifier.fillMaxWidth(),
                    enabled = !images.isSaving, label = { Text(stringResource(R.string.profile_edit_bio)) }, minLines = 4, maxLines = 6,
                    shape = fieldShape,
                )
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ProfileImageChangeButton(
                        label = stringResource(R.string.profile_edit_change_avatar),
                        image = images.avatarPath?.let(::File) ?: avatarUrl?.takeIf(String::isNotBlank),
                        placeholder = Icons.Outlined.Person,
                        enabled = canChooseImage,
                        modifier = Modifier.weight(1f),
                        onClick = { keyboard?.hide(); avatarPicker.launch("image/*") },
                    )
                    ProfileImageChangeButton(
                        label = stringResource(R.string.profile_edit_change_header),
                        image = images.headerPath?.let(::File) ?: headerUrl?.takeIf(String::isNotBlank),
                        placeholder = Icons.Outlined.Image,
                        enabled = canChooseImage,
                        modifier = Modifier.weight(1f),
                        onClick = { keyboard?.hide(); headerPicker.launch("image/*") },
                    )
                }
                if (images.importing.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.profile_edit_importing_image))
                }
                images.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(stringResource(R.string.profile_edit_require_follow_approval), modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        Switch(locked, { locked = it }, enabled = !images.isSaving)
                    }
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.profile_edit_fields), style = MaterialTheme.typography.titleSmall)
                fields.forEachIndexed { index, (fieldName, value) ->
                    if (index > 0) {
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider()
                    }
                    Spacer(Modifier.height(8.dp))
                    val fieldFocus = remember { FocusRequester() }
                    if (index == addedFieldIndex) {
                        LaunchedEffect(fieldFocus) {
                            fieldFocus.requestFocus()
                            keyboard?.show()
                            addedFieldIndex = null
                        }
                    }
                    OutlinedTextField(
                        fieldName, { fields[index] = it to value }, Modifier.fillMaxWidth().focusRequester(fieldFocus),
                        enabled = !images.isSaving, label = { Text(stringResource(R.string.profile_edit_field_name)) }, singleLine = true,
                        shape = fieldShape,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value, { fields[index] = fieldName to it }, Modifier.fillMaxWidth(),
                        enabled = !images.isSaving, label = { Text(stringResource(R.string.profile_edit_field_value)) }, maxLines = 3,
                        shape = fieldShape,
                    )
                }
                if (fields.size < 4) {
                    Spacer(Modifier.height(10.dp))
                    FilledTonalButton(
                        enabled = !images.isSaving,
                        shapes = pillButtonShapes,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        onClick = {
                            fields.add("" to "")
                            addedFieldIndex = fields.lastIndex
                        },
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.profile_edit_add_field))
                    }
                }
            }
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth()) {
                images.saveError?.let { error ->
                    Text(
                        stringResource(error), Modifier.padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
                    Button(
                        enabled = hasChanges && canChooseImage,
                        shapes = pillButtonShapes,
                        onClick = { onSave(changes) },
                    ) {
                        if (images.isSaving) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (images.isSaving) stringResource(R.string.status_saving) else stringResource(R.string.action_save))
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProfileImageChangeButton(
    label: String,
    image: Any?,
    placeholder: ImageVector,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 56.dp),
        shapes = ButtonDefaults.shapes(
            shape = RoundedCornerShape(16.dp),
            pressedShape = RoundedCornerShape(10.dp),
        ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            if (image == null) {
                Icon(placeholder, contentDescription = null, modifier = Modifier.size(18.dp))
            } else {
                val icon = rememberVectorPainter(placeholder)
                AsyncImage(
                    model = image,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    placeholder = icon,
                    error = icon,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(label, Modifier.weight(1f))
    }
}
