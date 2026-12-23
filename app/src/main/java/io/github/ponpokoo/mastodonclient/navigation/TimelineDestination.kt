package io.github.ponpokoo.mastodonclient.navigation

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.domain.model.QuoteMode
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.repository.AccountAvatarRepository
import io.github.ponpokoo.mastodonclient.domain.repository.AuthRepository
import io.github.ponpokoo.mastodonclient.domain.repository.ProfileImageRepository
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession
import io.github.ponpokoo.mastodonclient.feature.common.ScreenViewModelFactory
import io.github.ponpokoo.mastodonclient.feature.common.StatusActionsViewModel
import io.github.ponpokoo.mastodonclient.feature.detail.StatusDetailSeed
import io.github.ponpokoo.mastodonclient.feature.main.MainSessionViewModel
import io.github.ponpokoo.mastodonclient.feature.notifications.NotificationsViewModel
import io.github.ponpokoo.mastodonclient.feature.profile.ProfileViewModel
import io.github.ponpokoo.mastodonclient.feature.search.SearchViewModel
import io.github.ponpokoo.mastodonclient.feature.timeline.HomeTimelineScreen
import io.github.ponpokoo.mastodonclient.feature.timeline.TimelineViewModel
import io.github.ponpokoo.mastodonclient.notification.NotificationOpenRequest

@Composable
internal fun TimelineDestination(
    backStackEntry: NavBackStackEntry,
    navController: NavController,
    mainSessionFactory: ViewModelProvider.Factory,
    notificationsFactory: (BrowsingSession) -> ViewModelProvider.Factory,
    timelineRepository: TimelineRepository,
    authRepository: AuthRepository,
    profileImages: ProfileImageRepository,
    accountAvatars: AccountAvatarRepository,
    preferences: UserPreferencesStore,
    resources: Resources,
    currentBackStackEntry: NavBackStackEntry?,
    tabBackEnabled: Boolean,
    notificationOpenRequest: NotificationOpenRequest?,
    preparingNotificationOpen: Boolean,
    onNotificationOpenHandled: (NotificationOpenRequest) -> Unit,
    setDetailSeed: (Pair<String, StatusDetailSeed>?) -> Unit,
    openQuote: (TimelineStatus, QuoteMode) -> Unit,
    openLink: (String) -> Unit,
    openMedia: (List<MediaAttachment>, Int) -> Unit,
    openLinksInApp: Boolean,
    onOpenLinksInAppChange: (Boolean) -> Unit,
    onOpenComposeFromFab: () -> Unit = { navController.navigate(Route.ComposePost()) },
) {
    val mainViewModel: MainSessionViewModel = viewModel(factory = mainSessionFactory)
    val browsing = mainViewModel.browsing
    val timelineViewModel: TimelineViewModel = viewModel(
        factory = TimelineViewModel.Factory(timelineRepository, browsing),
    )
    val searchViewModel: SearchViewModel = viewModel(factory = ScreenViewModelFactory {
        SearchViewModel(timelineRepository, browsing)
    })
    val notificationsViewModel: NotificationsViewModel = viewModel(
        viewModelStoreOwner = backStackEntry, factory = notificationsFactory(browsing),
    )
    val profileViewModel: ProfileViewModel = viewModel(factory = ScreenViewModelFactory {
        ProfileViewModel(timelineRepository, browsing, authRepository, profileImages,
            statusActionManager = mainViewModel.statusActionManager, avatarRepository = accountAvatars)
    })
    val actionsViewModel: StatusActionsViewModel = viewModel(factory = ScreenViewModelFactory {
        StatusActionsViewModel(timelineRepository, browsing, mainViewModel.statusActionManager)
    })
    HomeTimelineScreen(
        fabPositionStore = preferences,
        viewModel = timelineViewModel,
        mainViewModel = mainViewModel,
        searchViewModel = searchViewModel,
        notificationsViewModel = notificationsViewModel,
        profileViewModel = profileViewModel,
        actionsViewModel = actionsViewModel,
        tabBackEnabled = tabBackEnabled,
        notificationOpenRequest = notificationOpenRequest,
        preparingNotificationOpen = preparingNotificationOpen,
        onNotificationOpenHandled = onNotificationOpenHandled,
        onLoggedOut = {
            navController.navigate(Route.Login) {
                popUpTo(Route.Timeline) { inclusive = true }
            }
        },
        onStatusClick = { statusId ->
            navController.navigate(Route.StatusDetail(statusId)) { launchSingleTop = true }
        },
        onTimelineStatusClick = { status ->
            val source = timelineViewModel.detailSource(status)
            navController.navigate(Route.StatusDetail(status.statusId)) { launchSingleTop = true }
            setDetailSeed(navController.currentBackStackEntry?.id?.let { entryId ->
                source?.let { (snapshot, confirmed) -> entryId to StatusDetailSeed(snapshot, confirmed) }
            })
        },
        onCompose = { replyToId -> navController.navigate(Route.ComposePost(replyToId)) },
        onComposeFromFab = {
            if (navController.currentBackStackEntry?.id == backStackEntry.id) {
                onOpenComposeFromFab()
            }
        },
        onQuote = openQuote,
        onOpenLink = openLink,
        openLinksInApp = openLinksInApp,
        onOpenTag = { name, trend -> navController.openHashtag(name, trend) },
        onOpenLinksInAppChange = onOpenLinksInAppChange,
        onAccountClick = { accountId ->
            navController.navigate(Route.AccountProfile(accountId)) { launchSingleTop = true }
        },
        onMediaClick = openMedia,
        onSettings = { navController.navigate(Route.Settings()) },
        onOpenFollowRequests = { navController.navigate(Route.FollowRequests) { launchSingleTop = true } },
        onFollowers = { accountId -> navController.navigate(Route.AccountList(accountId, followers = true)) },
        onFollowing = { accountId -> navController.navigate(Route.AccountList(accountId, followers = false)) },
        onEditStatus = { statusId -> navController.navigate(Route.ComposePost(editStatusId = statusId)) },
        onOpenLists = { navController.navigate(Route.Lists) },
        onOpenBookmarks = { navController.navigate(Route.SavedTimeline("bookmarks", title = resources.getString(R.string.post_bookmark))) },
        onOpenFavourites = { navController.navigate(Route.SavedTimeline("favourites", title = resources.getString(R.string.post_favourite))) },
        onOpenReactions = { navController.navigate(Route.SavedTimeline("reactions", title = resources.getString(R.string.profile_reacted_posts))) },
    )
    val mainState by mainViewModel.uiState.collectAsStateWithLifecycle()
    io.github.ponpokoo.mastodonclient.feature.settings.StartupGuide(
        store = preferences,
        eligible = mainState.session != null && !mainState.requiresLogin &&
            currentBackStackEntry?.id == backStackEntry.id,
        onSettings = { page -> navController.navigate(Route.Settings(page)) },
    )
}
