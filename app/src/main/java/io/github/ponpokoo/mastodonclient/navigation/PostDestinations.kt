package io.github.ponpokoo.mastodonclient.navigation

import android.content.Context
import android.view.WindowManager
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.graphics.drawable.toDrawable
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.toRoute
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.ThemeMode
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.domain.model.QuoteMode
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.model.hasSameCredentials
import io.github.ponpokoo.mastodonclient.domain.repository.AuthRepository
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession
import io.github.ponpokoo.mastodonclient.feature.common.ComposeOverlayState
import io.github.ponpokoo.mastodonclient.feature.common.ScreenViewModelFactory
import io.github.ponpokoo.mastodonclient.feature.common.StatusActionsViewModel
import io.github.ponpokoo.mastodonclient.feature.common.StatusInteractionsViewModel
import io.github.ponpokoo.mastodonclient.feature.compose.ComposePostScreen
import io.github.ponpokoo.mastodonclient.feature.compose.ComposePostViewModel
import io.github.ponpokoo.mastodonclient.feature.detail.StatusDetailScreen
import io.github.ponpokoo.mastodonclient.feature.detail.StatusDetailSeed
import io.github.ponpokoo.mastodonclient.feature.detail.StatusDetailViewModel

private const val POSTED_REPLY_TO_ID = "postedReplyToId"
private const val POSTED_REPLY_GENERATION = "postedReplyGeneration"
private const val POSTED_REPLY_SESSION_ID = "postedReplySessionId"

@Composable
internal fun StatusDetailDestination(
    backStackEntry: NavBackStackEntry,
    navController: NavController,
    mainSessionFactory: ViewModelProvider.Factory,
    timelineRepository: TimelineRepository,
    authRepository: AuthRepository,
    appPreferences: AppPreferences,
    seed: StatusDetailSeed?,
    openQuote: (TimelineStatus, QuoteMode) -> Unit,
    openLink: (String) -> Unit,
    openMedia: (List<MediaAttachment>, Int) -> Unit,
    interactions: StatusInteractionsViewModel?,
) {
    val route = backStackEntry.toRoute<Route.StatusDetail>()
    val mainEntry = remember(backStackEntry) { navController.getBackStackEntry(Route.Timeline) }
    val mainModel = mainSessionViewModel(mainEntry, mainSessionFactory)
    val detailActionOwner: StatusActionsViewModel = viewModel(viewModelStoreOwner = mainEntry, factory = ScreenViewModelFactory {
        StatusActionsViewModel(timelineRepository, mainModel.browsing, mainModel.statusActionManager)
    })
    val detailViewModel: StatusDetailViewModel = viewModel(
        key = "status-detail-${route.statusId}",
        factory = StatusDetailViewModel.Factory(
            route.statusId,
            timelineRepository,
            authRepository,
            mainModel.statusActionManager,
            browsing = mainModel.browsing,
            conversationSourceId = route.conversationSourceId,
            seed = seed,
            actionOwner = detailActionOwner,
        ),
    )
    LaunchedEffect(backStackEntry, detailViewModel) {
        val handle = backStackEntry.savedStateHandle
        handle.getStateFlow<String?>(POSTED_REPLY_TO_ID, null).collect { replyToId ->
            if (replyToId != null) {
                val snapshot = mainModel.browsing.snapshot.value
                if (handle.get<Long>(POSTED_REPLY_GENERATION) == snapshot.generation &&
                    handle.get<String>(POSTED_REPLY_SESSION_ID) == snapshot.account?.sessionId &&
                    !detailViewModel.onReplyPosted(replyToId)
                ) {
                    mainModel.refreshReplyCount(snapshot, replyToId)
                }
                handle.set<String?>(POSTED_REPLY_TO_ID, null)
            }
        }
    }
    StatusDetailScreen(
        detailViewModel,
        preferences = appPreferences,
        onBack = { navController.popBackStack() },
        onReply = { navController.navigate(Route.ComposePost(it)) },
        onQuote = openQuote,
        onEditStatus = { navController.navigate(Route.ComposePost(editStatusId = it)) },
        onOpenLink = openLink,
        onAccountClick = { navController.navigate(Route.AccountProfile(it)) },
        onMediaClick = openMedia,
        onStatusClick = { navController.navigate(Route.StatusDetail(it, conversationSourceId = route.statusId)) },
        onShowBoosters = { interactions?.openBoosters(it) },
        onShowFavourites = { interactions?.openFavourites(it) },
        onShowReaction = { statusId, reaction -> interactions?.openReaction(statusId, reaction) },
    )
}

@Composable
internal fun ComposePostDestination(
    backStackEntry: NavBackStackEntry,
    navController: NavController,
    mainSessionFactory: ViewModelProvider.Factory,
    timelineRepository: TimelineRepository,
    authRepository: AuthRepository,
    preferences: UserPreferencesStore,
    appPreferences: AppPreferences,
    context: Context,
    composerModels: MutableMap<String, ComposePostViewModel>,
) {
    val route = backStackEntry.toRoute<Route.ComposePost>()
    val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
    val darkTheme = when (appPreferences.themeMode) {
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
        ThemeMode.System -> isSystemInDarkTheme()
    }
    SideEffect {
        dialogWindow?.setDimAmount(0f)
        dialogWindow?.setBackgroundDrawable(android.graphics.Color.TRANSPARENT.toDrawable())
        dialogWindow?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
        dialogWindow?.setSoftInputMode(
            if (route.showDrafts) WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
            else WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE,
        )
        dialogWindow?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    val mainEntry = remember(backStackEntry) { runCatching { navController.getBackStackEntry(Route.Timeline) }.getOrNull() }
    val mainModel = mainEntry?.let { mainSessionViewModel(it, mainSessionFactory) }
    val composeViewModel: ComposePostViewModel = viewModel(
        factory = ComposePostViewModel.Factory(
            route.replyToId,
            route.editStatusId,
            timelineRepository,
            authRepository,
            preferences,
            draftMediaRepository = io.github.ponpokoo.mastodonclient.data.repository.DefaultDraftMediaRepository(
                io.github.ponpokoo.mastodonclient.data.local.DraftMediaDataSource(context),
            ),
            deleteDraftFile = { uri ->
                uri.toUri().path?.let { java.io.File(it).delete() }
            },
            quoteStatusId = route.quoteStatusId,
            quoteStatusUrl = route.quoteStatusUrl,
            nativeQuote = route.nativeQuote,
            initialSharedText = route.sharedText,
            initialSharedMediaUris = (route.sharedMediaUris + listOfNotNull(route.sharedImageUri)).distinct(),
            browsing = mainModel?.browsing,
        ),
    )
    androidx.compose.runtime.DisposableEffect(backStackEntry.id, composeViewModel) {
        composerModels[backStackEntry.id] = composeViewModel
        onDispose { composerModels.remove(backStackEntry.id) }
    }
    ComposePostScreen(
        viewModel = composeViewModel,
        isEditing = route.editStatusId != null,
        showDraftsInitially = route.showDrafts,
        onClose = { navController.popBackStack() },
        onPosted = {
            val reply = composeViewModel.consumePostedReply()
            if (reply != null && mainModel != null && mainModel.browsing.snapshot.value == reply.snapshot) {
                val previous = navController.previousBackStackEntry
                if (previous?.destination?.hasRoute<Route.StatusDetail>() == true &&
                    reply.account.hasSameCredentials(reply.snapshot.account)
                ) {
                    previous.savedStateHandle[POSTED_REPLY_GENERATION] = reply.snapshot.generation
                    previous.savedStateHandle[POSTED_REPLY_SESSION_ID] = reply.account.sessionId
                    previous.savedStateHandle[POSTED_REPLY_TO_ID] = reply.statusId
                } else {
                    mainModel.refreshReplyCount(reply.snapshot, reply.statusId, reply.account)
                }
            }
            navController.popBackStack()
        },
    )
}

internal class ComposeOverlayStoreHolder : ViewModel() {
    private var currentId: String? = null
    private var store: ViewModelStore? = null

    fun ownerFor(instanceId: String): ViewModelStoreOwner {
        if (currentId != instanceId || store == null) {
            store?.clear()
            currentId = instanceId
            store = ViewModelStore()
        }
        val activeStore = requireNotNull(store)
        return object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = activeStore
        }
    }

    fun clear(instanceId: String? = null) {
        if (instanceId == null || currentId == instanceId) {
            store?.clear()
            store = null
            currentId = null
        }
    }

    override fun onCleared() {
        store?.clear()
        store = null
        currentId = null
    }
}

@Composable
internal fun ComposeOverlayDestination(
    instanceId: String,
    overlayState: ComposeOverlayState,
    storeHolder: ComposeOverlayStoreHolder,
    browsing: BrowsingSession?,
    timelineRepository: TimelineRepository,
    authRepository: AuthRepository,
    preferences: UserPreferencesStore,
    context: Context,
    composerModels: MutableMap<String, ComposePostViewModel>,
) {
    val storeOwner = remember(storeHolder, instanceId) { storeHolder.ownerFor(instanceId) }
    CompositionLocalProvider(LocalViewModelStoreOwner provides storeOwner) {
        val composeViewModel: ComposePostViewModel = viewModel(
            key = "compose-overlay-$instanceId",
            factory = ComposePostViewModel.Factory(
                replyToId = null,
                editStatusId = null,
                timelineRepository = timelineRepository,
                authRepository = authRepository,
                preferencesStore = preferences,
                draftMediaRepository = io.github.ponpokoo.mastodonclient.data.repository.DefaultDraftMediaRepository(
                    io.github.ponpokoo.mastodonclient.data.local.DraftMediaDataSource(context),
                ),
                deleteDraftFile = { uri ->
                    uri.toUri().path?.let { java.io.File(it).delete() }
                },
                browsing = browsing,
            ),
        )
        DisposableEffect(instanceId, composeViewModel) {
            composerModels[instanceId] = composeViewModel
            onDispose { composerModels.remove(instanceId) }
        }
        ComposePostScreen(
            viewModel = composeViewModel,
            isEditing = false,
            showDraftsInitially = false,
            onClose = { overlayState.close() },
            onCloseByDrag = { overlayState.close(byDrag = true) },
            onPosted = { overlayState.close() },
            hostedInOverlay = true,
        )
    }
}
