package io.github.ponpokoo.mastodonclient.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.toRoute
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.domain.model.QuoteMode
import io.github.ponpokoo.mastodonclient.domain.model.SavedTimelineKind
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.feature.common.ScreenViewModelFactory
import io.github.ponpokoo.mastodonclient.feature.common.StatusActionsViewModel
import io.github.ponpokoo.mastodonclient.feature.profile.SavedTimelinesScreen
import io.github.ponpokoo.mastodonclient.feature.profile.SavedTimelinesViewModel
import io.github.ponpokoo.mastodonclient.feature.tag.HashtagTimelineScreen
import io.github.ponpokoo.mastodonclient.feature.tag.HashtagTimelineViewModel

@Composable
internal fun HashtagTimelineDestination(
    backStackEntry: NavBackStackEntry,
    navController: NavController,
    mainSessionFactory: ViewModelProvider.Factory,
    timelineRepository: TimelineRepository,
    appPreferences: AppPreferences,
    openQuote: (TimelineStatus, QuoteMode) -> Unit,
    openLink: (String) -> Unit,
    openMedia: (List<MediaAttachment>, Int) -> Unit,
) {
    val route = backStackEntry.toRoute<Route.HashtagTimeline>()
    val mainEntry = remember(backStackEntry) { navController.getBackStackEntry(Route.Timeline) }
    val mainModel = mainSessionViewModel(mainEntry, mainSessionFactory)
    val mainState by mainModel.uiState.collectAsStateWithLifecycle()
    val actionsViewModel: StatusActionsViewModel = viewModel(
        viewModelStoreOwner = mainEntry,
        factory = ScreenViewModelFactory {
            StatusActionsViewModel(timelineRepository, mainModel.browsing, mainModel.statusActionManager)
        },
    )
    val hashtagViewModel: HashtagTimelineViewModel = viewModel(
        factory = HashtagTimelineViewModel.Factory(
            route.hashtag,
            timelineRepository,
            mainModel.browsing,
            mainModel.statusActionManager,
        ),
    )
    HashtagTimelineScreen(
        hashtag = route.hashtag,
        fromTrend = route.fromTrend,
        viewModel = hashtagViewModel,
        actionsViewModel = actionsViewModel,
        currentAccountId = mainState.session?.accountId,
        preferences = appPreferences,
        onBack = { navController.popBackStack() },
        onStatusClick = { navController.navigate(Route.StatusDetail(it)) },
        onReply = { navController.navigate(Route.ComposePost(it)) },
        onQuote = openQuote,
        onOpenLink = openLink,
        onAccountClick = { navController.navigate(Route.AccountProfile(it)) },
        onMediaClick = openMedia,
        onEditStatus = { navController.navigate(Route.ComposePost(editStatusId = it)) },
    )
}

@Composable
internal fun ListsDestination(
    backStackEntry: NavBackStackEntry,
    navController: NavController,
    mainSessionFactory: ViewModelProvider.Factory,
    timelineRepository: TimelineRepository,
    appPreferences: AppPreferences,
    openQuote: (TimelineStatus, QuoteMode) -> Unit,
    openLink: (String) -> Unit,
    openMedia: (List<MediaAttachment>, Int) -> Unit,
) {
    val mainEntry = remember(backStackEntry) { navController.getBackStackEntry(Route.Timeline) }
    val mainModel = mainSessionViewModel(mainEntry, mainSessionFactory)
    val mainState by mainModel.uiState.collectAsStateWithLifecycle()
    val actionsViewModel: StatusActionsViewModel = viewModel(viewModelStoreOwner = mainEntry, factory = ScreenViewModelFactory {
        StatusActionsViewModel(timelineRepository, mainModel.browsing, mainModel.statusActionManager)
    })
    val savedViewModel: SavedTimelinesViewModel = viewModel(
        factory = ScreenViewModelFactory {
            SavedTimelinesViewModel(null, null, timelineRepository, mainModel.browsing)
        },
    )
    SavedTimelinesScreen(
        title = stringResource(R.string.profile_lists_title),
        viewModel = savedViewModel,
        actionsViewModel = actionsViewModel,
        currentAccountId = mainState.session?.accountId,
        preferences = appPreferences,
        showLists = true,
        onBack = { navController.popBackStack() },
        onListClick = { list -> navController.navigate(Route.SavedTimeline("list", list.id, list.title)) },
        onStatusClick = { navController.navigate(Route.StatusDetail(it)) },
        onAccountClick = { navController.navigate(Route.AccountProfile(it)) },
        onMediaClick = openMedia,
        onOpenLink = openLink,
        onReply = { navController.navigate(Route.ComposePost(it)) },
        onQuote = openQuote,
        onEditStatus = { navController.navigate(Route.ComposePost(editStatusId = it)) },
    )
}

@Composable
internal fun SavedTimelineDestination(
    backStackEntry: NavBackStackEntry,
    navController: NavController,
    mainSessionFactory: ViewModelProvider.Factory,
    timelineRepository: TimelineRepository,
    appPreferences: AppPreferences,
    openQuote: (TimelineStatus, QuoteMode) -> Unit,
    openLink: (String) -> Unit,
    openMedia: (List<MediaAttachment>, Int) -> Unit,
) {
    val route = backStackEntry.toRoute<Route.SavedTimeline>()
    val kind = when (route.kind) {
        "list" -> SavedTimelineKind.List
        "bookmarks" -> SavedTimelineKind.Bookmarks
        "reactions" -> SavedTimelineKind.Reactions
        else -> SavedTimelineKind.Favourites
    }
    val mainEntry = remember(backStackEntry) { navController.getBackStackEntry(Route.Timeline) }
    val mainModel = mainSessionViewModel(mainEntry, mainSessionFactory)
    val mainState by mainModel.uiState.collectAsStateWithLifecycle()
    val actionsViewModel: StatusActionsViewModel = viewModel(viewModelStoreOwner = mainEntry, factory = ScreenViewModelFactory {
        StatusActionsViewModel(timelineRepository, mainModel.browsing, mainModel.statusActionManager)
    })
    val savedViewModel: SavedTimelinesViewModel = viewModel(
        factory = ScreenViewModelFactory {
            SavedTimelinesViewModel(kind, route.listId, timelineRepository, mainModel.browsing)
        },
    )
    SavedTimelinesScreen(
        title = when (route.kind) {
            "bookmarks" -> stringResource(R.string.post_bookmark)
            "favourites" -> stringResource(R.string.post_favourite)
            "reactions" -> stringResource(R.string.profile_reacted_posts)
            else -> route.title
        },
        viewModel = savedViewModel,
        actionsViewModel = actionsViewModel,
        currentAccountId = mainState.session?.accountId,
        preferences = appPreferences,
        showLists = false,
        onBack = { navController.popBackStack() },
        onListClick = {},
        onStatusClick = { navController.navigate(Route.StatusDetail(it)) },
        onAccountClick = { navController.navigate(Route.AccountProfile(it)) },
        onMediaClick = openMedia,
        onOpenLink = openLink,
        onReply = { navController.navigate(Route.ComposePost(it)) },
        onQuote = openQuote,
        onEditStatus = { navController.navigate(Route.ComposePost(editStatusId = it)) },
    )
}
