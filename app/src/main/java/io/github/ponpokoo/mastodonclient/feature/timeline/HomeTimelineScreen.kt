package io.github.ponpokoo.mastodonclient.feature.timeline

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.FabPositionStore
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.domain.model.ProfileStatusTab
import io.github.ponpokoo.mastodonclient.domain.model.QuoteMode
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.feature.common.AppLoadingIndicator
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarHeight
import io.github.ponpokoo.mastodonclient.feature.common.LocalReadingSettings
import io.github.ponpokoo.mastodonclient.feature.common.NewItemsNoticeEffect
import io.github.ponpokoo.mastodonclient.feature.common.NewItemsNoticeState
import io.github.ponpokoo.mastodonclient.feature.common.NotificationNoticeEffect
import io.github.ponpokoo.mastodonclient.feature.common.StatusActionsViewModel
import io.github.ponpokoo.mastodonclient.feature.common.StatusConfirmation
import io.github.ponpokoo.mastodonclient.feature.common.StatusConfirmationAction
import io.github.ponpokoo.mastodonclient.feature.common.TimelineNoticeStack
import io.github.ponpokoo.mastodonclient.feature.common.appTopBarColors
import io.github.ponpokoo.mastodonclient.feature.common.appTopBarContainerColor
import io.github.ponpokoo.mastodonclient.feature.common.rememberIsScrolled
import io.github.ponpokoo.mastodonclient.feature.common.resolve
import io.github.ponpokoo.mastodonclient.feature.common.showTwoSecondSnackbar
import io.github.ponpokoo.mastodonclient.feature.main.MainSessionViewModel
import io.github.ponpokoo.mastodonclient.feature.media.LocalMediaSourceIsHome
import io.github.ponpokoo.mastodonclient.feature.media.mediaContentInsets
import io.github.ponpokoo.mastodonclient.feature.notifications.NotificationDisplaySettings
import io.github.ponpokoo.mastodonclient.feature.notifications.NotificationFilter
import io.github.ponpokoo.mastodonclient.feature.notifications.NotificationsContent
import io.github.ponpokoo.mastodonclient.feature.notifications.NotificationsLifecycleEffect
import io.github.ponpokoo.mastodonclient.feature.notifications.NotificationsViewModel
import io.github.ponpokoo.mastodonclient.feature.notifications.notificationRowsForCategory
import io.github.ponpokoo.mastodonclient.feature.notifications.rememberNotificationDisplayRows
import io.github.ponpokoo.mastodonclient.feature.notifications.visibleNotificationIds
import io.github.ponpokoo.mastodonclient.feature.profile.ProfileScreen
import io.github.ponpokoo.mastodonclient.feature.profile.ProfileViewModel
import io.github.ponpokoo.mastodonclient.feature.search.SearchViewModel
import io.github.ponpokoo.mastodonclient.feature.status.ConfirmStatusActionDialog
import io.github.ponpokoo.mastodonclient.feature.status.ListPickerDialog
import io.github.ponpokoo.mastodonclient.feature.status.StatusMenuDialog
import io.github.ponpokoo.mastodonclient.feature.status.StatusReportDialog
import io.github.ponpokoo.mastodonclient.feature.timeline.components.DraggableComposeFab
import io.github.ponpokoo.mastodonclient.notification.NotificationOpenDrawTrace
import io.github.ponpokoo.mastodonclient.notification.NotificationOpenRequest
import io.github.ponpokoo.mastodonclient.notification.NotificationOpenTrace
import io.github.ponpokoo.mastodonclient.ui.theme.MainTopBarTitleStyle
import io.github.ponpokoo.mastodonclient.ui.theme.glassBackdrop
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val MainNavigationContentGap = 8.dp

@Composable
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
fun HomeTimelineScreen(
    viewModel: TimelineViewModel,
    mainViewModel: MainSessionViewModel,
    searchViewModel: SearchViewModel,
    notificationsViewModel: NotificationsViewModel,
    profileViewModel: ProfileViewModel,
    actionsViewModel: StatusActionsViewModel,
    fabPositionStore: FabPositionStore,
    notificationOpenRequest: NotificationOpenRequest? = null,
    onNotificationOpenHandled: (NotificationOpenRequest) -> Unit = {},
    onLoggedOut: () -> Unit,
    onStatusClick: (String) -> Unit,
    onCompose: (String?) -> Unit,
    onComposeFromFab: () -> Unit = { onCompose(null) },
    onQuote: (TimelineStatus, QuoteMode) -> Unit,
    onOpenLink: (String) -> Unit,
    openLinksInApp: Boolean,
    onOpenLinksInAppChange: (Boolean) -> Unit,
    onAccountClick: (String) -> Unit,
    onMediaClick: (List<MediaAttachment>, Int) -> Unit,
    onSettings: () -> Unit,
    onFollowers: (String) -> Unit,
    onFollowing: (String) -> Unit,
    onEditStatus: (String) -> Unit,
    onOpenLists: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenFavourites: () -> Unit,
    onOpenTag: (String, Boolean) -> Unit = { _, _ -> },
    onOpenReactions: () -> Unit = {},
    tabBackEnabled: Boolean = true,
    onTimelineStatusClick: ((TimelineStatus) -> Unit)? = null,
    onOpenFollowRequests: (() -> Unit)? = null,
    preparingNotificationOpen: Boolean = false,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val mainState by mainViewModel.uiState.collectAsStateWithLifecycle()
    val searchState by searchViewModel.uiState.collectAsStateWithLifecycle()
    var exploreScrollToTopRequest by remember(mainState.session?.sessionId) { mutableLongStateOf(0L) }
    val exploreState by searchViewModel.exploreState.collectAsStateWithLifecycle()
    val notificationsState by notificationsViewModel.uiState.collectAsStateWithLifecycle()
    val profileState by profileViewModel.uiState.collectAsStateWithLifecycle()
    val actionsState by actionsViewModel.uiState.collectAsStateWithLifecycle()
    val moderationMenu by actionsViewModel.moderationMenuState.collectAsStateWithLifecycle()
    val snackbarHostState = remember(mainState.session?.sessionId) { SnackbarHostState() }
    val exploreActionMessage = exploreState.actionMessage?.resolve()
    LaunchedEffect(exploreActionMessage) {
        exploreActionMessage?.let { snackbarHostState.showTwoSecondSnackbar(it); searchViewModel.consumeExploreMessage() }
    }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current
    val preferencesStore = remember(context) { UserPreferencesStore(context) }
    val allNotificationRows = rememberNotificationDisplayRows(
        notificationsState.notifications,
        mainState.preferences.groupNotifications,
        LocalReadingSettings.current.transientSessionKey,
    )
    val destinations = MainDestination.entries
    // Keep an off-screen page's viewport when another tab has a different top bar.
    val savedPagePadding = remember { mutableStateMapOf<MainDestination, PaddingValues>() }
    val layoutDirection = LocalLayoutDirection.current
    var tabHistory by rememberSaveable(stateSaver = MainTabHistory.Saver) {
        mutableStateOf(MainTabHistory())
    }
    LaunchedEffect(mainViewModel) {
        // Startup can briefly have no account while restoring the saved timeline entry.
        mainViewModel.uiState.map { it.session?.sessionId }.filterNotNull().distinctUntilChanged()
            .collect { tabHistory = tabHistory.forSession(it) }
    }
    var notificationEntryCount by rememberSaveable { mutableLongStateOf(0L) }
    var notificationEntryGeneration by remember { mutableLongStateOf(0L) }
    var notificationDrawTrace by remember { mutableStateOf<NotificationOpenDrawTrace?>(null) }
    val openingNotification = preparingNotificationOpen || notificationOpenRequest != null ||
        notificationsState.sessionGeneration < notificationEntryGeneration
    val pagerState = remember(notificationEntryCount) {
        PagerState(currentPage = tabHistory.selected.ordinal) { destinations.size }
    }
    SideEffect {
        val selectedPage = tabHistory.selected.ordinal
        if (pagerState.currentPage != selectedPage) pagerState.requestScrollToPage(selectedPage)
    }
    val timelineListState = rememberLazyListState()
    val allNotificationsListState = rememberLazyListState()
    val mentionsNotificationsListState = rememberLazyListState()
    val reactionsNotificationsListState = rememberLazyListState()
    val notificationListStates = listOf(
        allNotificationsListState,
        mentionsNotificationsListState,
        reactionsNotificationsListState,
    )
    val (profileListStates, profileHeaderListState) = key(profileState.imageSessionKey) {
        List(ProfileStatusTab.entries.size) { rememberLazyListState() } to rememberLazyListState()
    }
    val profileListState = profileListStates[profileState.profileSelectedTab.ordinal]
    // NavHost can recreate this destination after a detail route is popped.
    var hasObservedTimelineContext by rememberSaveable { mutableStateOf(false) }
    var observedTimelineSessionId by rememberSaveable { mutableStateOf<String?>(null) }
    var observedTimelineFeed by rememberSaveable { mutableStateOf<String?>(null) }
    var notificationFilter by rememberSaveable { mutableStateOf(NotificationFilter.All) }
    var menuStatus by remember(LocalReadingSettings.current.transientSessionKey, mainState.session?.sessionId) {
        mutableStateOf<Pair<TimelineStatus, Boolean>?>(null)
    }
    val openStatusMenu: (TimelineStatus, Boolean) -> Unit = { post, bodyVisible ->
        if (post.author.id != mainState.session?.accountId) actionsViewModel.loadModerationMenu(post.author.id)
        menuStatus = post to bodyVisible
    }
    var confirmation by remember(mainState.session?.sessionId) { mutableStateOf<StatusConfirmation?>(null) }
    var reportStatus by remember(mainState.session?.sessionId) { mutableStateOf<TimelineStatus?>(null) }
    var listStatus by remember(mainState.session?.sessionId) { mutableStateOf<TimelineStatus?>(null) }
    var scrollHomeAfterRefresh by remember { mutableStateOf(false) }
    var homeRefreshStarted by remember { mutableStateOf(false) }
    val destination = destinations[pagerState.currentPage]
    val topBarStates = destinations.map { tab ->
        key(mainState.session?.sessionId, tab, state.selectedFeed.takeIf { tab == MainDestination.Home }) {
            rememberTopAppBarState()
        }
    }
    val topBarSettleSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val navigationScrollStates = destinations.map { tab ->
        key(mainState.session?.sessionId, tab, state.selectedFeed.takeIf { tab == MainDestination.Home }) {
            val header = topBarStates[tab.ordinal]
            remember(header, topBarSettleSpec) { MainNavigationScrollState(header, topBarSettleSpec) }
        }
    }
    val topMenus = remember(mainState.session?.sessionId) { mutableStateMapOf<MainDestination, Boolean>() }
    var searchEditing by remember(mainState.session?.sessionId) { mutableStateOf(false) }
    val topBarHeights = remember { mutableStateMapOf<MainDestination, Int>() }
    val topInsetPx = mediaContentInsets().getTop(LocalDensity.current)
    val canScrollBars = destinations.map { tab ->
        { destination == tab && topMenus[tab] != true && (tab != MainDestination.Explore || !searchEditing) }
    }
    val scrollBehaviors = destinations.map { tab ->
        TopAppBarDefaults.enterAlwaysScrollBehavior(
            state = topBarStates[tab.ordinal],
            canScroll = canScrollBars[tab.ordinal],
            flingAnimationSpec = null,
        )
    }
    val currentTopBarState = topBarStates[destination.ordinal]
    val currentNavigationScrollState = navigationScrollStates[destination.ordinal]
    val scrollConnections = scrollBehaviors.mapIndexed { index, behavior ->
        val navigationState = navigationScrollStates[index]
        remember(behavior, navigationState, scope) {
            navigationState.connection(scope, canScrollBars[index])
        }
    }
    LaunchedEffect(topMenus[destination], searchEditing, destination, currentNavigationScrollState) {
        if (topMenus[destination] == true || (destination == MainDestination.Explore && searchEditing)) {
            currentTopBarState.heightOffset = 0f
            currentTopBarState.contentOffset = 0f
            currentNavigationScrollState.show()
        }
    }
    val topScrollScope = key(
        mainState.session?.sessionId, destination, state.selectedFeed,
        notificationFilter, profileState.profileSelectedTab,
    ) { rememberCoroutineScope() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsStateWithLifecycle(minActiveState = Lifecycle.State.CREATED)
    // STARTED also includes an uncommitted predictive-back preview.
    val isScreenResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    BackHandler(
        enabled = tabBackEnabled && isScreenResumed && !openingNotification &&
            tabHistory.canGoBack && tabHistory.sessionId == mainState.session?.sessionId &&
            !(destination == MainDestination.Explore && searchState.isSearchActive),
    ) {
        tabHistory = tabHistory.goBack()
    }
    val hasBeenResumed = remember(lifecycleOwner) { mutableStateOf(false) }
    val homeNotice = key(mainState.session?.sessionId, state.selectedFeed) {
        rememberSaveable(saver = NewItemsNoticeState.Saver) { NewItemsNoticeState() }
    }
    val notificationNotice = key(mainState.session?.sessionId) {
        rememberSaveable(saver = NewItemsNoticeState.Saver) { NewItemsNoticeState() }
    }
    val isHomeVisible = !openingNotification && destination == MainDestination.Home
    val homeNewestId = state.statuses.firstOrNull()?.timelineId
    var isStreamAutoScrolling by remember { mutableStateOf(false) }
    val homeAtTop by remember(isHomeVisible, homeNewestId, lifecycleState) {
        derivedStateOf {
            isHomeVisible && isScreenResumed &&
                ((timelineListState.firstVisibleItemIndex == 0 && timelineListState.firstVisibleItemScrollOffset == 0 &&
                    !timelineListState.isScrollInProgress && homeNewestId != null &&
                    timelineListState.layoutInfo.visibleItemsInfo.any { it.key == homeNewestId }) ||
                    isStreamAutoScrolling)
        }
    }
    val notificationsVisible = !openingNotification && destination == MainDestination.Notifications
    LaunchedEffect(homeNotice, state.pendingNewStatusIds, homeAtTop, state.newItemsNoticeResult, state.isResumedWindow) {
        homeNotice.update(state.pendingNewStatusIds.size, homeAtTop,
            resultKey = state.newItemsNoticeResult?.id, resultCount = state.newItemsNoticeResult?.count,
            isRestored = state.isResumedWindow)
    }
    LaunchedEffect(notificationNotice, notificationsState.pendingNewNotificationIds, notificationsState.canShowNewNotice) {
        if (notificationsState.canShowNewNotice) {
            notificationNotice.updateNotificationCount(notificationsState.pendingNewNotificationIds)
        }
    }
    NewItemsNoticeEffect(homeNotice, isHomeVisible && isScreenResumed)
    NotificationNoticeEffect(notificationNotice, notificationsVisible && isScreenResumed)

    LaunchedEffect(mainState.preferencesLoaded, mainState.preferences.keepPositionOnPullRefresh,
        mainState.session?.sessionId, state.isResumedWindow, state.isHomeSyncing, isScreenResumed) {
        if (!isScreenResumed) return@LaunchedEffect
        if (mainState.preferencesLoaded) viewModel.setKeepPositionOnRefresh(mainState.preferences.keepPositionOnPullRefresh)
        if (mainState.preferencesLoaded && !mainState.preferences.keepPositionOnPullRefresh) {
            viewModel.clearSavedViewport()
            if (viewModel.uiState.value.isResumedWindow) viewModel.goToLatest()
        }
    }
    LaunchedEffect(mainState.session?.sessionId, state.selectedFeed) {
        val sessionId = mainState.session?.sessionId
        val feed = state.selectedFeed.name
        val contextChanged = hasObservedTimelineContext &&
            (observedTimelineSessionId != sessionId || observedTimelineFeed != feed)
        if (contextChanged && state.resumeAnchorId == null) timelineListState.scrollToItem(0)
        observedTimelineSessionId = sessionId
        observedTimelineFeed = feed
        hasObservedTimelineContext = true
    }
    LaunchedEffect(state.resumeAnchorId, state.statuses, isScreenResumed) {
        val anchorId = state.resumeAnchorId ?: return@LaunchedEffect
        val index = state.displayRows().indexOfFirst { it is TimelineRow.Post && it.status.timelineId == anchorId }
        if (index >= 0) timelineListState.scrollToItem(index, state.resumeOffset)
        else timelineListState.scrollToItem(0)
        if (isScreenResumed) viewModel.consumeResumeAnchor()
    }
    LaunchedEffect(mainState.session?.sessionId, mainState.preferencesLoaded,
        mainState.preferences.keepPositionOnPullRefresh, state.selectedFeed,
        state.statuses, state.isInitialLoading, state.isRefreshing, state.resumeAnchorId, isScreenResumed) {
        if (!isScreenResumed || !mainState.preferencesLoaded || !mainState.preferences.keepPositionOnPullRefresh ||
            mainState.session == null || state.isInitialLoading || state.isRefreshing ||
            state.resumeAnchorId != null || state.statuses.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            if (timelineListState.isScrollInProgress) null else {
                val visible = timelineListState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                    state.statuses.any { it.timelineId == item.key }
                }
                val visibleId = visible?.key as? String
                val index = state.statuses.indexOfFirst { it.timelineId == visibleId }
                if (index < 0) null else Triple(
                    state.statuses[index].timelineId,
                    state.statuses.getOrNull(index - 1)?.timelineId,
                    -(visible?.offset ?: 0),
                )
            }
        }.distinctUntilChanged().collect { viewport ->
            viewport?.let { (anchorId, beforeAnchorId, offset) ->
                viewModel.saveViewport(anchorId, beforeAnchorId, offset)
            }
        }
    }

    LaunchedEffect(notificationOpenRequest) {
        val request = notificationOpenRequest ?: return@LaunchedEffect
        if (!mainViewModel.switchAccountAndWait(request.sessionId)) {
            onNotificationOpenHandled(request)
            return@LaunchedEffect
        }
        val snapshot = mainViewModel.browsing.snapshot.value
        NotificationOpenTrace.mark("session_confirmed")
        // The notification state collector can still have the previous account's list.
        notificationsViewModel.uiState.first { it.sessionGeneration >= snapshot.generation }
        if (snapshot != mainViewModel.browsing.snapshot.value || snapshot.account?.sessionId != request.sessionId) {
            onNotificationOpenHandled(request)
            return@LaunchedEffect
        }
        notificationEntryGeneration = snapshot.generation
        notificationDrawTrace = if (NotificationOpenTrace.isEnabled()) NotificationOpenDrawTrace(request.notificationId) else null
        notificationFilter = NotificationFilter.All
        tabHistory = MainTabHistory.fromNotification(request.sessionId)
        notificationEntryCount++
        allNotificationsListState.requestScrollToItem(0)
        notificationsViewModel.onSystemNotificationOpened()
        onNotificationOpenHandled(request)
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshAnnouncementsIfNeeded()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(lifecycleOwner, destination, homeAtTop) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    hasBeenResumed.value = true
                    viewModel.updateViewport(homeAtTop)
                }
                Lifecycle.Event.ON_PAUSE -> viewModel.updateViewport(false)
                Lifecycle.Event.ON_STOP -> {
                    viewModel.updateViewport(false)
                    if (hasBeenResumed.value) viewModel.consumeStreamNotice(viewModel.uiState.value.streamAutoScrollId)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(mainState.requiresLogin) {
        if (mainState.requiresLogin) onLoggedOut()
    }
    LaunchedEffect(mainState.errorMessage) {
        mainState.errorMessage?.let { snackbarHostState.showTwoSecondSnackbar(it.resolve(resources)) }
    }
    LaunchedEffect(state.errorMessage, state.statuses.isNotEmpty()) {
        if (state.statuses.isNotEmpty()) {
            state.errorMessage?.let { snackbarHostState.showTwoSecondSnackbar(it.resolve(resources)) }
        }
    }
    LaunchedEffect(homeAtTop, state.pendingNewStatusIds, state.selectedFeed, mainState.session?.sessionId) {
        viewModel.updateViewport(homeAtTop)
    }
    DisposableEffect(viewModel, destination) {
        onDispose {
            viewModel.updateViewport(false)
            if (hasBeenResumed.value) viewModel.consumeStreamNotice(viewModel.uiState.value.streamAutoScrollId)
        }
    }
    LaunchedEffect(state.refreshNewStatusCount, mainState.session?.sessionId, state.selectedFeed, isScreenResumed) {
        if (isScreenResumed && state.refreshNewStatusCount != null) viewModel.consumeRefreshResult()
    }
    LaunchedEffect(state.streamAutoScrollId, isHomeVisible, mainState.session?.sessionId, state.selectedFeed, isScreenResumed) {
        if (isHomeVisible && isScreenResumed && state.streamAutoScrollId > 0) {
            val requestId = state.streamAutoScrollId
            isStreamAutoScrolling = true
            try {
                timelineListState.animateToTimelineTop()
            } finally {
                isStreamAutoScrolling = false
            }
            delay(1_800)
            viewModel.consumeStreamNotice(requestId)
        }
    }
    LaunchedEffect(actionsState.actionMessage) {
        actionsState.actionMessage?.let {
            snackbarHostState.showTwoSecondSnackbar(it.resolve(resources))
            actionsViewModel.consumeActionMessage()
        }
    }
    LaunchedEffect(state.isRefreshing) {
        if (state.isRefreshing) {
            homeRefreshStarted = true
        } else if (homeRefreshStarted) {
            if (scrollHomeAfterRefresh) {
                navigationScrollStates[MainDestination.Home.ordinal].animateShow(topScrollScope)
                timelineListState.animateToTimelineTop()
            }
            homeRefreshStarted = false
            scrollHomeAfterRefresh = false
        }
    }
    LaunchedEffect(notificationsState.refreshResult, isScreenResumed) {
        notificationsState.refreshResult?.takeIf { isScreenResumed }?.let { result ->
            notificationsViewModel.consumeRefreshResult(result.id)
        }
    }
    NotificationsLifecycleEffect(notificationsViewModel, tabHistory.selected == MainDestination.Notifications)
    LaunchedEffect(notificationFilter) { notificationsViewModel.selectCategory(notificationFilter) }
    LaunchedEffect(destination, isScreenResumed) {
        if (isScreenResumed && destination == MainDestination.Profile) profileViewModel.loadProfile()
    }
    LaunchedEffect(
        notificationsVisible, notificationFilter, notificationsState.list(notificationFilter), lifecycleState, allNotificationRows,
    ) {
        val notificationTabState = notificationsState.forCategory(notificationFilter)
        if (notificationsVisible &&
            notificationTabState.isInitialPageLoaded && !notificationTabState.isLoadingNotifications &&
            (notificationTabState.notificationsError == null || notificationTabState.notificationsErrorIsPagination) &&
            notificationsState.canExplore(notificationFilter)
        ) {
            val shown = notificationRowsForCategory(notificationTabState.notifications, notificationFilter, allNotificationRows)
            val newestKey = shown.firstOrNull()?.key
            if (newestKey != null) {
                val listState = notificationListStates[notificationFilter.ordinal]
                snapshotFlow {
                    lifecycleState.isAtLeast(Lifecycle.State.RESUMED) &&
                        listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 &&
                        !listState.isScrollInProgress &&
                        listState.layoutInfo.visibleItemsInfo.any { it.key == newestKey }
                }.distinctUntilChanged().collect { newestIsShown ->
                    if (newestIsShown) notificationsViewModel.onLatestNotificationsShown(
                        visibleNotificationIds(shown, listState.layoutInfo.visibleItemsInfo.mapTo(mutableSetOf()) { it.key }),
                        notificationFilter == NotificationFilter.All,
                    )
                }
            }
        }
    }
    val navigationHidden = destination == MainDestination.Explore &&
        WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val navigationGlass = rememberBottomTabBarHazeState(
        mainState.preferences.bottomTabBarStyle,
        navigationHidden,
    )
    val homeScrolled = !state.isInitialLoading && state.statuses.isNotEmpty() && rememberIsScrolled(timelineListState)
    val notificationsScrolled = rememberIsScrolled(notificationListStates[notificationFilter.ordinal])
    val profileScrolled = rememberIsScrolled(profileHeaderListState) || rememberIsScrolled(profileListState)
    val notificationsTopBarColor = appTopBarContainerColor(scrolled = notificationsScrolled)
    if (openingNotification) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
            AppLoadingIndicator()
        }
        return
    }
    Box(Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = mediaContentInsets(),
        topBar = {
            if (destination == MainDestination.Home) {
                TimelineTopBar(
                    selectedFeed = state.selectedFeed,
                    onFeedSelected = viewModel::selectFeed,
                    onAnnouncements = viewModel::showAnnouncements,
                    hasUnreadAnnouncements = state.hasUnreadAnnouncements,
                    onLogout = mainViewModel::logout,
                    activeSession = mainState.session,
                    sessions = mainState.sessions,
                    onAccountSelected = mainViewModel::switchAccount,
                    onSettings = onSettings,
                    scrolled = homeScrolled,
                    scrollBehavior = scrollBehaviors[MainDestination.Home.ordinal],
                    onMenuVisibilityChanged = { topMenus[MainDestination.Home] = it },
                    modifier = Modifier.onSizeChanged { topBarHeights[MainDestination.Home] = it.height },
                )
            } else if (destination != MainDestination.Explore) {
                val topBarScrolled = when (destination) {
                    MainDestination.Notifications -> notificationsScrolled
                    MainDestination.Profile -> profileScrolled
                    MainDestination.Home, MainDestination.Explore -> false
                }
                TopAppBar(
                    expandedHeight = AppTopBarHeight,
                    modifier = Modifier.testTag("main_top_bar_${destination.name.lowercase()}")
                        .onSizeChanged { topBarHeights[destination] = it.height },
                    scrollBehavior = scrollBehaviors[destination.ordinal],
                    colors = appTopBarColors(scrolled = topBarScrolled),
                    title = { Text(stringResource(destination.labelRes), style = MainTopBarTitleStyle) },
                    actions = {
                        if (destination == MainDestination.Notifications) NotificationDisplaySettings(
                            grouped = mainState.preferences.groupNotifications,
                            onGroupedChange = { enabled -> scope.launch { preferencesStore.setGroupNotifications(enabled) } },
                            onMenuVisibilityChanged = { topMenus[MainDestination.Notifications] = it },
                            onOpenFollowRequests = onOpenFollowRequests,
                        )
                    },
                    windowInsets = mediaContentInsets().only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
                )
            }
        },
        bottomBar = {
            MainTabBar(
                style = mainState.preferences.bottomTabBarStyle,
                selected = tabHistory.selected,
                windowInsets = mediaContentInsets().only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                hidden = navigationHidden,
                unreadNotifications = notificationsState.unreadNotifications,
                showPendingNotificationDot = notificationsState.showPendingNotificationDot,
                hazeState = navigationGlass,
                onTabSelected = { item ->
                    val sessionId = mainViewModel.uiState.value.session?.sessionId ?: return@MainTabBar
                    val history = tabHistory.forSession(sessionId)
                    if (history.selected == item && destination == item) {
                        topScrollScope.launch {
                            currentNavigationScrollState.animateShow(topScrollScope)
                            when (item) {
                                MainDestination.Home -> {
                                    if (state.isResumedWindow) viewModel.goToLatest()
                                    else timelineListState.animateToTimelineTop()
                                }
                                MainDestination.Notifications -> notificationListStates[notificationFilter.ordinal].animateToTimelineTop()
                                MainDestination.Profile -> {
                                    profileListState.animateToTimelineTop(profileHeaderListState)
                                }
                                MainDestination.Explore -> exploreScrollToTopRequest++
                            }
                        }
                    } else {
                        tabHistory = history.select(item)
                    }
                },
            )
        },
        snackbarHost = {},
    ) { padding ->
        val density = LocalDensity.current
        val measuredPadding = PaddingValues(
            start = padding.calculateStartPadding(layoutDirection),
            top = with(density) { topInsetPx.toDp() },
            end = padding.calculateEndPadding(layoutDirection),
            bottom = padding.calculateBottomPadding() + MainNavigationContentGap,
        )
        SideEffect { savedPagePadding[destination] = measuredPadding }
        val fabPadding = remember(padding, currentTopBarState, density) {
            object : PaddingValues by padding {
                override fun calculateTopPadding(): Dp = with(density) {
                    // Restore the pixels removed by the collapsing bar so saved FAB positions stay fixed.
                    padding.calculateTopPadding() - currentTopBarState.heightOffset.roundToInt().toDp()
                }
            }
        }
        Box(Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize().glassBackdrop(navigationGlass),
            key = { destinations[it] },
            userScrollEnabled = false,
        ) { page ->
            val pageDensity = LocalDensity.current
            // Match Material's pixel rounding so the following tabs meet the bar during a drag.
            val expandedTopBarHeight = with(pageDensity) {
                (-topBarStates[page].heightOffsetLimit).takeIf { it < 1_000_000f }?.toDp() ?: AppTopBarHeight
            }
            val pagePadding = if (destinations[page] == destination) measuredPadding
                else savedPagePadding[destinations[page]] ?: measuredPadding
            val pageModifier = if (destinations[page] == destination)
                Modifier.nestedScroll(scrollConnections[page]) else Modifier
            CompositionLocalProvider(
                LocalMediaSourceIsHome provides (destinations[page] == MainDestination.Home),
                io.github.ponpokoo.mastodonclient.feature.status.LocalPollVoteState provides
                    io.github.ponpokoo.mastodonclient.feature.status.PollVoteUiState(
                        mainState.session?.let { "${it.instanceUrl}:${it.sessionId}" }, actionsState.votingPollIds),
            ) {
            when (val pageDestination = destinations[page]) {
                MainDestination.Home -> TimelineContent(
                    state = state,
                    padding = pagePadding,
                    drawBehindBottomBar = true,
                    topContentPadding = expandedTopBarHeight,
                    headerCollapseOffset = { topBarStates[page].heightOffset.roundToInt() },
                    modifier = pageModifier,
                    listState = timelineListState,
                    onRefresh = {
                        viewModel.setKeepPositionOnRefresh(mainState.preferences.keepPositionOnPullRefresh)
                        scrollHomeAfterRefresh = !mainState.preferences.keepPositionOnPullRefresh
                        homeRefreshStarted = false
                        viewModel.refresh()
                    },
                    onRetry = viewModel::retry,
                    onLoadMore = viewModel::loadNextPage,
                    onLoadGap = viewModel::loadGap,
                    onStatusClick = onStatusClick,
                    onTimelineStatusClick = onTimelineStatusClick,
                    onAccountClick = onAccountClick,
                    onMediaClick = onMediaClick,
                    onOpenLink = onOpenLink,
                    onReply = { onCompose(it.statusId) },
                    onBoost = actionsViewModel::toggleReblog,
                    onQuote = onQuote,
                    onFavourite = actionsViewModel::toggleFavourite,
                    onBookmark = actionsViewModel::toggleBookmark,
                    onReact = actionsViewModel::setReaction,
                    onVotePoll = actionsViewModel::votePoll,
                    onMoreClick = openStatusMenu,
                    onUnavailableAction = { label ->
                        scope.launch { snackbarHostState.showTwoSecondSnackbar(resources.getString(R.string.timeline_action_unavailable, label)) }
                    },
                    preferences = mainState.preferences,
                )
                MainDestination.Explore -> SearchContent(
                    state = searchState,
                    modifier = pageModifier,
                    drawBehindBottomBar = true,
                    searchBarModifier = Modifier.testTag("main_search_header")
                        .onSizeChanged { topBarHeights[MainDestination.Explore] = topInsetPx + it.height }
                        .collapsingSearchHeader(topBarStates[MainDestination.Explore.ordinal]),
                    headerCollapseOffset = { topBarStates[page].heightOffset.roundToInt() },
                    onSearchEditingChanged = { searchEditing = it },
                    scrollToTopRequest = exploreScrollToTopRequest,
                    exploreState = exploreState,
                    onSelectExploreFeed = searchViewModel::selectExploreFeed,
                    onEnsureExploreLoaded = searchViewModel::ensureExploreLoaded,
                    onRefreshExplore = searchViewModel::refreshExplore,
                    onLoadMoreExplore = searchViewModel::loadMoreExplore,
                    onRetryExplore = searchViewModel::retryExplore,
                    onUnfollowTag = { searchViewModel.setTagFollowing(it, false) },
                    onOpenTag = onOpenTag,
                    isVisible = destination == MainDestination.Explore,
                    padding = pagePadding,
                    onQueryChanged = searchViewModel::onQueryChanged,
                    onSearch = searchViewModel::search,
                    onEnterSearch = searchViewModel::enterSearch,
                    onBack = { searchViewModel.returnToExplore() },
                    onClear = { searchViewModel.returnToExplore(clear = true) },
                    onSelectTarget = searchViewModel::selectTarget,
                    onLoadMore = searchViewModel::loadMore,
                    onRetry = searchViewModel::retry,
                    onStatusClick = onStatusClick,
                    onOpenLink = onOpenLink,
                    onReply = { onCompose(it.statusId) },
                    onBoost = actionsViewModel::toggleReblog,
                    onQuote = onQuote,
                    onFavourite = actionsViewModel::toggleFavourite,
                    onBookmark = actionsViewModel::toggleBookmark,
                    onReact = actionsViewModel::setReaction,
                    onVotePoll = actionsViewModel::votePoll,
                    onAccountClick = onAccountClick,
                    onMediaClick = onMediaClick,
                    onMoreClick = openStatusMenu,
                    preferences = mainState.preferences,
                )
                MainDestination.Notifications -> key(notificationEntryCount) { NotificationsContent(
                    state = notificationsState,
                    modifier = pageModifier,
                    drawBehindBottomBar = true,
                    topContentPadding = expandedTopBarHeight,
                    headerCollapseOffset = { topBarStates[page].heightOffset.roundToInt() },
                    tabRowContainerColor = notificationsTopBarColor,
                    allDisplayRows = allNotificationRows,
                    openDrawTrace = notificationDrawTrace?.takeIf {
                        notificationsVisible && notificationsState.sessionGeneration == notificationEntryGeneration
                    },
                    padding = pagePadding,
                    onRefresh = notificationsViewModel::refreshNotifications,
                    onLoadMore = notificationsViewModel::loadNextNotifications,
                    onAutoLoadMore = notificationsViewModel::loadNextNotificationsAutomatically,
                    onOpenFollowRequests = onOpenFollowRequests,
                    onFollowRequestDecision = notificationsViewModel::resolveFollowRequest,
                    onStatusClick = onStatusClick,
                    onOpenLink = onOpenLink,
                    onReply = { onCompose(it.statusId) },
                    onBoost = actionsViewModel::toggleReblog,
                    onQuote = onQuote,
                    onFavourite = actionsViewModel::toggleFavourite,
                    onBookmark = actionsViewModel::toggleBookmark,
                    onReact = actionsViewModel::setReaction,
                    onVotePoll = actionsViewModel::votePoll,
                    onMoreClick = openStatusMenu,
                    onAccountClick = onAccountClick,
                    onMediaClick = onMediaClick,
                    preferences = mainState.preferences,
                    listStates = notificationListStates,
                    selectedFilter = notificationFilter,
                    onSelectFilter = { notificationFilter = it },
                    newNoticeMessage = null,
                    onNewNoticeClick = null,
                    noticeContent = {
                        TimelineNoticeStack(notificationNotice.notice, snackbarHostState, onClick = {})
                    },
                ) }
                MainDestination.Profile -> ProfileScreen(
                    viewModel = profileViewModel,
                    modifier = pageModifier,
                    drawBehindBottomBar = true,
                    topContentPadding = expandedTopBarHeight,
                    topBarVisibleHeight = {
                        (with(pageDensity) { expandedTopBarHeight.roundToPx() } +
                            topBarStates[page].heightOffset.roundToInt()).coerceAtLeast(0).toFloat()
                    },
                    preferences = mainState.preferences,
                    padding = pagePadding,
                    snackbarHostState = snackbarHostState,
                    onStatusClick = onStatusClick,
                    onReply = { onCompose(it.statusId) },
                    onQuote = onQuote,
                    onOpenLink = onOpenLink,
                    onAccountClick = onAccountClick,
                    onMediaClick = onMediaClick,
                    onFollowers = onFollowers,
                    onFollowing = onFollowing,
                    onOpenLists = onOpenLists,
                    onOpenBookmarks = onOpenBookmarks,
                    onOpenFavourites = onOpenFavourites,
                    onOpenReactions = onOpenReactions,
                    onEditStatus = onEditStatus,
                    profileListStates = profileListStates,
                    profileHeaderListState = profileHeaderListState,
                )
            }
            }
        }
        DraggableComposeFab(
            store = fabPositionStore,
            onCompose = onComposeFromFab,
            visible = isHomeVisible,
            initialPosition = mainState.preferences.fabPosition,
            hasInitialPosition = mainState.preferencesLoaded,
            modifier = Modifier.fillMaxSize().padding(if (isHomeVisible) fabPadding else padding),
        )
        }
    }
        if (destination != MainDestination.Notifications) {
            TimelineNoticeStack(
                notice = homeNotice.notice.takeIf { destination == MainDestination.Home },
                snackbarHostState = snackbarHostState,
                onClick = {
                    navigationScrollStates[MainDestination.Home.ordinal].animateShow(topScrollScope)
                    if (state.isResumedWindow) viewModel.goToLatest()
                    else topScrollScope.launch { timelineListState.animateToTimelineTop() }
                },
                modifier = Modifier.align(Alignment.TopCenter).offset { IntOffset(0, topBarHeights[destination] ?: topInsetPx) },
            )
        }
    }


    menuStatus?.let { (status, bodyVisible) ->
        StatusMenuDialog(
            status = status,
            bodyVisible = bodyVisible,
            moderation = moderationMenu.takeIf { it.accountId == status.author.id },
            onRetryRelationship = { actionsViewModel.loadModerationMenu(status.author.id) },
            isOwnStatus = status.author.id == mainState.session?.accountId,
            onDismiss = { menuStatus = null },
            onOpenBrowser = {
                menuStatus = null
                status.url?.let { context.startActivity(Intent(Intent.ACTION_VIEW, it.toUri())) }
            },
            onPin = { menuStatus = null; actionsViewModel.setPinned(status) },
            onEdit = { menuStatus = null; onEditStatus(status.statusId) },
            onDelete = { menuStatus = null; confirmation = StatusConfirmation(StatusConfirmationAction.Delete, status) },
            onAddToList = { menuStatus = null; listStatus = status; actionsViewModel.loadLists() },
            onFollow = { menuStatus = null; actionsViewModel.follow(status) },
            onUnfollow = { menuStatus = null; confirmation = StatusConfirmation(StatusConfirmationAction.Unfollow, status) },
            onMute = { menuStatus = null; confirmation = StatusConfirmation((if (moderationMenu.relationship?.muting == true) StatusConfirmationAction.Unmute else StatusConfirmationAction.Mute), status) },
            onBlock = { menuStatus = null; confirmation = StatusConfirmation((if (moderationMenu.relationship?.blocking == true) StatusConfirmationAction.Unblock else StatusConfirmationAction.Block), status) },
            onReport = { menuStatus = null; reportStatus = status },
        )
    }
    confirmation?.let { (action, status) ->
        ConfirmStatusActionDialog(
            action = action,
            status = status,
            onDismiss = { confirmation = null },
            onConfirm = {
                when (action) {
                    StatusConfirmationAction.Delete -> actionsViewModel.deleteStatus(status)
                    StatusConfirmationAction.Unfollow -> actionsViewModel.unfollow(status)
                    StatusConfirmationAction.Mute -> actionsViewModel.mute(status)
                    StatusConfirmationAction.Unmute -> actionsViewModel.mute(status, false)
                    StatusConfirmationAction.Block -> actionsViewModel.block(status)
                    StatusConfirmationAction.Unblock -> actionsViewModel.block(status, false)
                }
            },
        )
    }
    reportStatus?.let { status ->
        StatusReportDialog(
            status = status,
            onDismiss = { reportStatus = null },
            onSubmit = { comment -> actionsViewModel.report(status, comment); reportStatus = null },
        )
    }
    listStatus?.let { status ->
        ListPickerDialog(
            lists = actionsState.lists,
            loading = actionsState.isLoadingLists,
            onDismiss = { listStatus = null },
            onSelected = { listId -> actionsViewModel.addToList(status, listId); listStatus = null },
        )
    }

    if (state.announcementsVisible) {
        AnnouncementsSheet(
            announcements = state.announcements,
            isLoading = state.isLoadingAnnouncements,
            errorMessage = state.announcementsError?.resolve(),
            onRetry = viewModel::showAnnouncements,
            onDismiss = viewModel::dismissAnnouncements,
            onOpenLink = onOpenLink,
            onShown = viewModel::onAnnouncementsShown,
        )
    }
}
