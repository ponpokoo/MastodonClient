package io.github.ponpokoo.mastodonclient.navigation

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.toRoute
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.domain.model.QuoteMode
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.repository.AccountAvatarRepository
import io.github.ponpokoo.mastodonclient.domain.repository.AuthRepository
import io.github.ponpokoo.mastodonclient.domain.repository.ProfileImageRepository
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession
import io.github.ponpokoo.mastodonclient.feature.common.ScreenViewModelFactory
import io.github.ponpokoo.mastodonclient.feature.notifications.FollowRequestsScreen
import io.github.ponpokoo.mastodonclient.feature.notifications.NotificationsViewModel
import io.github.ponpokoo.mastodonclient.feature.profile.AccountListScreen
import io.github.ponpokoo.mastodonclient.feature.profile.AccountListViewModel
import io.github.ponpokoo.mastodonclient.feature.profile.AccountProfileScreen
import io.github.ponpokoo.mastodonclient.feature.profile.ProfileViewModel

@Composable
internal fun AccountProfileDestination(
    backStackEntry: NavBackStackEntry,
    navController: NavController,
    mainSessionFactory: ViewModelProvider.Factory,
    timelineRepository: TimelineRepository,
    authRepository: AuthRepository,
    profileImages: ProfileImageRepository,
    accountAvatars: AccountAvatarRepository,
    appPreferences: AppPreferences,
    resources: Resources,
    openQuote: (TimelineStatus, QuoteMode) -> Unit,
    openLink: (String) -> Unit,
    openMedia: (List<MediaAttachment>, Int) -> Unit,
) {
    val route = backStackEntry.toRoute<Route.AccountProfile>()
    val mainEntry = remember(backStackEntry) { navController.getBackStackEntry<Route.Timeline>() }
    val mainModel = mainSessionViewModel(mainEntry, mainSessionFactory)
    val profileViewModel: ProfileViewModel = viewModel(factory = ScreenViewModelFactory {
        ProfileViewModel(timelineRepository, mainModel.browsing, authRepository, profileImages,
            accountId = route.accountId, statusActionManager = mainModel.statusActionManager, avatarRepository = accountAvatars)
    })
    AccountProfileScreen(
        viewModel = profileViewModel,
        openEditor = route.openEditor,
        preferences = appPreferences,
        onBack = { navController.popBackStack() },
        onStatusClick = { navController.navigate(Route.StatusDetail(it)) },
        onReply = { navController.navigate(Route.ComposePost(it.statusId)) },
        onQuote = openQuote,
        onOpenLink = openLink,
        onAccountClick = { navController.navigate(Route.AccountProfile(it)) },
        onMediaClick = openMedia,
        onFollowers = { navController.navigate(Route.AccountList(it, followers = true)) },
        onFollowing = { navController.navigate(Route.AccountList(it, followers = false)) },
        onOpenLists = { navController.navigate(Route.Lists) },
        onOpenBookmarks = { navController.navigate(Route.SavedTimeline("bookmarks", title = resources.getString(R.string.post_bookmark))) },
        onOpenFavourites = { navController.navigate(Route.SavedTimeline("favourites", title = resources.getString(R.string.post_favourite))) },
        onOpenReactions = { navController.navigate(Route.SavedTimeline("reactions", title = resources.getString(R.string.profile_reacted_posts))) },
        onEditStatus = { navController.navigate(Route.ComposePost(editStatusId = it)) },
    )
}

@Composable
internal fun FollowRequestsDestination(
    backStackEntry: NavBackStackEntry,
    navController: NavController,
    mainSessionFactory: ViewModelProvider.Factory,
    notificationsFactory: (BrowsingSession) -> ViewModelProvider.Factory,
    avatarShape: Shape,
) {
    val mainEntry = remember(backStackEntry) { navController.getBackStackEntry<Route.Timeline>() }
    val mainModel = mainSessionViewModel(mainEntry, mainSessionFactory)
    val notificationsViewModel: NotificationsViewModel = viewModel(
        viewModelStoreOwner = mainEntry,
        factory = notificationsFactory(mainModel.browsing),
    )
    FollowRequestsScreen(
        avatarShape = avatarShape,
        viewModel = notificationsViewModel,
        onBack = { navController.popBackStack() },
        onAccountClick = { navController.navigate(Route.AccountProfile(it)) { launchSingleTop = true } },
    )
}

@Composable
internal fun AccountListDestination(
    backStackEntry: NavBackStackEntry,
    navController: NavController,
    timelineRepository: TimelineRepository,
    authRepository: AuthRepository,
    avatarShape: Shape,
) {
    val route = backStackEntry.toRoute<Route.AccountList>()
    val accountListViewModel: AccountListViewModel = viewModel(
        factory = AccountListViewModel.Factory(
            route.accountId,
            route.followers,
            timelineRepository,
            authRepository,
        ),
    )
    AccountListScreen(
        avatarShape = avatarShape,
        title = if (route.followers) stringResource(R.string.profile_stats_followers) else stringResource(R.string.account_following),
        viewModel = accountListViewModel,
        onBack = { navController.popBackStack() },
        onAccountClick = { navController.navigate(Route.AccountProfile(it)) },
    )
}
