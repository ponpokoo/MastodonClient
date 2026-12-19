package io.github.ponpokoo.mastodonclient.feature.timeline

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.TimelineFeed
import io.github.ponpokoo.mastodonclient.feature.common.AccountSwitchDialog
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenu
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenuItem
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarHeight
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarIconButton
import io.github.ponpokoo.mastodonclient.feature.common.appTopBarColors
import io.github.ponpokoo.mastodonclient.feature.media.mediaContentInsets

@Composable
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
internal fun TimelineTopBar(
    selectedFeed: TimelineFeed,
    onFeedSelected: (TimelineFeed) -> Unit,
    onAnnouncements: () -> Unit,
    onLogout: () -> Unit,
    activeSession: AccountSession?,
    sessions: List<AccountSession>,
    onAccountSelected: (String) -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    scrolled: Boolean = false,
    hasUnreadAnnouncements: Boolean = false,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    onMenuVisibilityChanged: (Boolean) -> Unit = {},
) {
    var feedMenuOpen by remember { mutableStateOf(false) }
    var accountDialogOpen by remember { mutableStateOf(false) }
    LaunchedEffect(feedMenuOpen, accountDialogOpen) {
        onMenuVisibilityChanged(feedMenuOpen || accountDialogOpen)
    }
    DisposableEffect(Unit) {
        onDispose { onMenuVisibilityChanged(false) }
    }
    val motionScheme = MaterialTheme.motionScheme
    val pillContainerColor by animateColorAsState(
        targetValue = if (scrolled) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "feed_selector_container",
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (feedMenuOpen) 180f else 0f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "feed_selector_chevron",
    )

    TopAppBar(
        expandedHeight = AppTopBarHeight,
        modifier = modifier.testTag("home_top_bar"),
        scrollBehavior = scrollBehavior,
        colors = appTopBarColors(scrolled = scrolled),
        windowInsets = mediaContentInsets().only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
        title = {
            Box {
                Button(
                    onClick = { feedMenuOpen = true },
                    modifier = Modifier.testTag("feed_selector"),
                    shapes = ButtonDefaults.shapes(
                        shape = CircleShape,
                        pressedShape = RoundedCornerShape(10.dp),
                    ),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = pillContainerColor,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 0.dp,
                        pressedElevation = 0.dp,
                        focusedElevation = 0.dp,
                        hoveredElevation = 0.dp,
                    ),
                    contentPadding = PaddingValues(start = 16.dp, end = 10.dp, top = 0.dp, bottom = 0.dp),
                ) {
                    Text(
                        when (selectedFeed) {
                            TimelineFeed.Home -> stringResource(R.string.navigation_home)
                            TimelineFeed.Local -> stringResource(R.string.timeline_feed_local)
                            TimelineFeed.Federated -> stringResource(R.string.timeline_feed_federated)
                        },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            lineHeight = 20.sp,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = LineHeightStyle(
                                alignment = LineHeightStyle.Alignment.Center,
                                trim = LineHeightStyle.Trim.Both,
                            ),
                        ),
                        maxLines = 1,
                    )
                    Icon(
                        Icons.Outlined.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.timeline_switch_feed),
                        modifier = Modifier.size(20.dp).graphicsLayer {
                            rotationZ = chevronRotation
                        },
                    )
                }
                AppDropdownMenu(expanded = feedMenuOpen, onDismissRequest = { feedMenuOpen = false }) {
                    TimelineFeed.entries.forEach { feed ->
                        AppDropdownMenuItem(
                            label = when (feed) {
                                TimelineFeed.Home -> stringResource(R.string.navigation_home)
                                TimelineFeed.Local -> stringResource(R.string.timeline_feed_local)
                                TimelineFeed.Federated -> stringResource(R.string.timeline_feed_federated)
                            },
                            isSelected = feed == selectedFeed,
                            onClick = {
                                feedMenuOpen = false
                                onFeedSelected(feed)
                            },
                        )
                    }
                }
            }
        },
        actions = {
            AppTopBarIconButton(onClick = { accountDialogOpen = true }) {
                io.github.ponpokoo.mastodonclient.feature.common.ProfileImage(
                    model = io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel(activeSession),
                    identity = listOf(activeSession?.sessionId, activeSession?.instanceUrl,
                        activeSession?.accountId, "timeline-account-switcher"),
                    retainPreviousImage = true,
                    contentDescription = stringResource(R.string.account_switch_title),
                    modifier = Modifier.size(36.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface),
                    contentScale = ContentScale.Crop,
                )
            }
            AppTopBarIconButton(onClick = onAnnouncements) {
                BadgedBox(badge = {
                    if (hasUnreadAnnouncements) Badge(Modifier.testTag("server_announcements_unread"))
                }) {
                    Icon(
                        Icons.Outlined.Campaign,
                        contentDescription = if (hasUnreadAnnouncements)
                            stringResource(R.string.timeline_announcements_unread) else stringResource(R.string.timeline_announcements_title),
                        modifier = Modifier.testTag("server_announcements"),
                    )
                }
            }
            AppTopBarIconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.settings_root_title)) }
        },
    )

    if (accountDialogOpen) {
        AccountSwitchDialog(
            title = stringResource(R.string.account_switch_title),
            sessions = sessions,
            selectedSessionId = activeSession?.sessionId,
            onSelected = { sessionId ->
                accountDialogOpen = false
                onAccountSelected(sessionId)
            },
            onDismiss = { accountDialogOpen = false },
        )
    }
}
