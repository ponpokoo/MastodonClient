package io.github.ponpokoo.mastodonclient.navigation

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.app.LocaleManagerCompat
import androidx.core.graphics.drawable.toDrawable
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.dialog
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.network.ApiClientFactory
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.core.security.SecureAuthStore
import io.github.ponpokoo.mastodonclient.data.repository.DefaultAuthRepository
import io.github.ponpokoo.mastodonclient.data.repository.DefaultTimelineRepository
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.domain.model.QuoteMode
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession
import io.github.ponpokoo.mastodonclient.feature.common.AppLoadingIndicator
import io.github.ponpokoo.mastodonclient.feature.common.ComposeOverlayHost
import io.github.ponpokoo.mastodonclient.feature.common.ScreenViewModelFactory
import io.github.ponpokoo.mastodonclient.feature.common.rememberComposeOverlayState
import io.github.ponpokoo.mastodonclient.feature.common.StatusAccountsRequest
import io.github.ponpokoo.mastodonclient.feature.common.StatusAccountsUiState
import io.github.ponpokoo.mastodonclient.feature.common.StatusInteractionsViewModel
import io.github.ponpokoo.mastodonclient.feature.common.resolve
import io.github.ponpokoo.mastodonclient.feature.common.toShape
import io.github.ponpokoo.mastodonclient.feature.compose.ComposePostViewModel
import io.github.ponpokoo.mastodonclient.feature.compose.IncomingShareBus
import io.github.ponpokoo.mastodonclient.feature.detail.StatusAccountsDialog
import io.github.ponpokoo.mastodonclient.feature.detail.StatusDetailSeed
import io.github.ponpokoo.mastodonclient.feature.main.MainSessionViewModel
import io.github.ponpokoo.mastodonclient.feature.media.MediaTransitionHost
import io.github.ponpokoo.mastodonclient.feature.media.MediaViewerScreen
import io.github.ponpokoo.mastodonclient.feature.media.rememberMediaTransitionState
import io.github.ponpokoo.mastodonclient.feature.notifications.NotificationsViewModel
import io.github.ponpokoo.mastodonclient.feature.status.LocalFavouriteListOpener
import io.github.ponpokoo.mastodonclient.feature.status.LocalReactionListOpener
import io.github.ponpokoo.mastodonclient.feature.status.LocalStatusTranslation
import io.github.ponpokoo.mastodonclient.feature.status.StatusTranslationUi
import io.github.ponpokoo.mastodonclient.feature.status.StatusTranslationViewModel
import io.github.ponpokoo.mastodonclient.feature.status.TranslationTarget
import io.github.ponpokoo.mastodonclient.feature.status.translationFailureMessage
import io.github.ponpokoo.mastodonclient.feature.timeline.LocalReactionEmojiPickerConnection
import io.github.ponpokoo.mastodonclient.feature.web.PostLinkViewModel
import io.github.ponpokoo.mastodonclient.feature.web.WebLinkLauncher
import io.github.ponpokoo.mastodonclient.notification.NotificationOpenRequest
import io.github.ponpokoo.mastodonclient.notification.NotificationOpenTrace
import io.github.ponpokoo.mastodonclient.core.common.runCatchingCancellable
import io.github.ponpokoo.mastodonclient.domain.model.hasSameCredentials
import io.github.ponpokoo.mastodonclient.feature.compose.ComposePostUiState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

private data class PendingNotificationNavigation(
    val source: NotificationOpenRequest,
    val target: NotificationOpenRequest,
    val backStackEntryId: String,
)

@Composable
fun AppNavigation(
    preferences: UserPreferencesStore,
    notificationOpenRequest: NotificationOpenRequest? = null,
    onNotificationOpenHandled: (NotificationOpenRequest) -> Unit = {},
    onMediaVisibilityChanged: (Boolean) -> Unit = {},
    widgetOpenRequest: WidgetOpenRequest? = null,
    onWidgetOpenHandled: (WidgetOpenRequest) -> Unit = {},
) {
    val appLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val navController = rememberNavController()
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val apiClientFactory = remember { ApiClientFactory() }
    val authStore = remember { SecureAuthStore(context) }
    val serverSuggestionsRepository = remember {
        io.github.ponpokoo.mastodonclient.data.repository.DefaultServerSuggestionsRepository(
            io.github.ponpokoo.mastodonclient.data.remote.ServerCatalogRemoteDataSource(),
            io.github.ponpokoo.mastodonclient.data.local.FileServerSuggestionsLocalDataSource(context),
        )
    }
    val notificationLocalDataSource = remember {
        io.github.ponpokoo.mastodonclient.data.local.RoomNotificationLocalDataSource(
            io.github.ponpokoo.mastodonclient.data.local.BrowsingDatabase.get(context),
            isAccountPresent = { session -> authStore.getSessions().any {
                it.sessionId == session.sessionId && it.instanceUrl.trimEnd('/') == session.instanceUrl.trimEnd('/')
            } },
        )
    }
    val pushRuntime = remember { io.github.ponpokoo.mastodonclient.notification.PushRuntime.get(context) }
    val homeTimelineLocalDataSource = remember {
        io.github.ponpokoo.mastodonclient.data.local.RoomHomeTimelineLocalDataSource(
            io.github.ponpokoo.mastodonclient.data.local.BrowsingDatabase.get(context),
            isAccountPresent = { session -> authStore.getSessions().any {
                it.sessionId == session.sessionId && it.instanceUrl.trimEnd('/') == session.instanceUrl.trimEnd('/')
            } },
        )
    }
    val networkAvailability = remember { io.github.ponpokoo.mastodonclient.data.local.NetworkAvailability(context) }
    val accountDisplay = remember { io.github.ponpokoo.mastodonclient.data.repository.AccountDisplaySynchronizer(authStore) }
    val authRepository = remember { DefaultAuthRepository(apiClientFactory, authStore, pushRuntime.control, notificationLocalDataSource, homeTimelineLocalDataSource, accountDisplay,
        io.github.ponpokoo.mastodonclient.data.local.DefaultAccountDataLocalDataSource(preferences,
            io.github.ponpokoo.mastodonclient.data.local.DraftMediaDataSource(context),
            io.github.ponpokoo.mastodonclient.notification.SystemNotificationDataSource(context))) }
    val pushSettings: io.github.ponpokoo.mastodonclient.feature.settings.PushSettingsViewModel = viewModel(
        factory = ScreenViewModelFactory { io.github.ponpokoo.mastodonclient.feature.settings.PushSettingsViewModel(pushRuntime.control, authRepository) },
    )
    androidx.compose.runtime.DisposableEffect(appLifecycle, pushSettings) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, _ ->
            pushSettings.setForeground(appLifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED))
        }
        appLifecycle.addObserver(observer)
        pushSettings.setForeground(appLifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED))
        onDispose { appLifecycle.removeObserver(observer); pushSettings.setForeground(false) }
    }
    val pushCallback by io.github.ponpokoo.mastodonclient.feature.login.OAuthCallbackBus.callback.collectAsStateWithLifecycle()
    LaunchedEffect(pushCallback) {
        pushCallback?.let { callback ->
            if (pushSettings.handlesCallback()) {
                io.github.ponpokoo.mastodonclient.feature.login.OAuthCallbackBus.consume(callback)
                pushSettings.complete(callback)
            }
        }
    }
    val authorizationUrl by pushSettings.authorizationUrl.collectAsStateWithLifecycle()
    val browserContext = LocalContext.current
    val resources = LocalResources.current
    val webLinkLauncher = remember(browserContext) { WebLinkLauncher(browserContext) }
    LaunchedEffect(authorizationUrl) {
        authorizationUrl?.let { url ->
            try {
                androidx.browser.customtabs.CustomTabsIntent.Builder().build().launchUrl(browserContext, url.toUri())
                pushSettings.urlOpened()
            } catch (_: ActivityNotFoundException) { pushSettings.browserFailed() }
        }
    }
    val startupRoute by produceState<Route?>(initialValue = null, authRepository) {
        value = if (runCatching { authRepository.restoreSession() }.getOrNull() == null) Route.Login else Route.Timeline
    }
    AccountRemovalNavigation(pushSettings, navController, ready = startupRoute != null)
    val wordMuteRepository = remember(preferences) {
        io.github.ponpokoo.mastodonclient.data.repository.DefaultWordMuteRepository(preferences, scope)
    }
    val timelineRepository = remember { DefaultTimelineRepository(apiClientFactory,
        capabilitiesRepository = io.github.ponpokoo.mastodonclient.notification.PushRuntime.get(context).capabilities,
        wordMuteRepository = wordMuteRepository,
        settingsStore = preferences, settingsScope = scope,
        accountDisplay = accountDisplay,
        notificationLocalDataSource = notificationLocalDataSource,
        homeTimelineLocalDataSource = homeTimelineLocalDataSource,
        networkAvailable = networkAvailability::isAvailable,
        networkChanges = networkAvailability.observeChanges(),
        onReactionSucceeded = { session, emoji -> preferences.recordReaction(session.sessionId, emoji) }) }
    val profileImages = remember {
        io.github.ponpokoo.mastodonclient.data.repository.DefaultProfileImageRepository(
            io.github.ponpokoo.mastodonclient.data.local.ProfileImageDataSource(context))
    }
    val accountAvatars = remember {
        io.github.ponpokoo.mastodonclient.data.repository.DefaultAccountAvatarRepository(context)
    }
    val mainSessionFactory = remember(authRepository, timelineRepository, preferences, appLifecycle) {
        ScreenViewModelFactory {
                MainSessionViewModel(authRepository, timelineRepository, preferences,
                    pushSync = pushRuntime.sync,
                    systemNotifications = io.github.ponpokoo.mastodonclient.data.repository.DefaultSystemNotificationRepository(
                        io.github.ponpokoo.mastodonclient.notification.SystemNotificationDataSource(context),
                    ), networkIsWifi = {
                    val manager = context.getSystemService(ConnectivityManager::class.java)
                    manager.getNetworkCapabilities(manager.activeNetwork)
                        ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
                }).also { it.setForeground(appLifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) }
        }
    }
    fun notificationsFactory(browsing: BrowsingSession) = ScreenViewModelFactory {
        NotificationsViewModel(
            timelineRepository, browsing,
            io.github.ponpokoo.mastodonclient.data.repository.DefaultSystemNotificationRepository(
                io.github.ponpokoo.mastodonclient.notification.SystemNotificationDataSource(context),
            ),
            pushSync = pushRuntime.sync,
        )
    }
    val timelineEntry = remember(currentBackStackEntry) {
        currentBackStackEntry?.let { runCatching { navController.getBackStackEntry<Route.Timeline>() }.getOrNull() }
    }
    val mainSessionModel = timelineEntry?.let { entry ->
        viewModel<MainSessionViewModel>(viewModelStoreOwner = entry, factory = mainSessionFactory)
    }
    androidx.compose.runtime.DisposableEffect(appLifecycle, mainSessionModel) {
        val observer = androidx.lifecycle.LifecycleEventObserver { owner, _ ->
            mainSessionModel?.setForeground(owner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED))
        }
        appLifecycle.addObserver(observer)
        mainSessionModel?.setForeground(appLifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED))
        onDispose {
            appLifecycle.removeObserver(observer)
            mainSessionModel?.setForeground(false)
        }
    }
    val readingSession = mainSessionModel?.uiState?.collectAsStateWithLifecycle()?.value?.session
    val mediaSnapshot = mainSessionModel?.browsing?.snapshot?.collectAsStateWithLifecycle()?.value
    val mediaSessionKey = mediaSnapshot?.account?.let {
        "${it.sessionId}|${it.instanceUrl}|${mediaSnapshot.generation}"
    }
    val mediaMotion = rememberMediaTransitionState()
    SideEffect {
        onMediaVisibilityChanged(mediaMotion.active || currentBackStackEntry?.destination?.hasRoute<Route.MediaViewer>() == true)
    }
    val interactions = timelineEntry?.let { entry ->
        viewModel<StatusInteractionsViewModel>(viewModelStoreOwner = entry, factory = ScreenViewModelFactory {
            StatusInteractionsViewModel(timelineRepository, requireNotNull(mainSessionModel).browsing, preferences)
        })
    }
    val accountsState = interactions?.accounts?.collectAsStateWithLifecycle()?.value ?: StatusAccountsUiState()
    val capabilitiesModel = timelineEntry?.let { entry ->
        viewModel<io.github.ponpokoo.mastodonclient.feature.common.ServerCapabilitiesViewModel>(
            viewModelStoreOwner = entry, factory = ScreenViewModelFactory {
                io.github.ponpokoo.mastodonclient.feature.common.ServerCapabilitiesViewModel(
                    timelineRepository, requireNotNull(mainSessionModel).browsing)
            })
    }
    val capabilitiesState = capabilitiesModel?.state?.collectAsStateWithLifecycle()?.value
    val serverCapabilities = capabilitiesState?.takeIf { it.snapshot == mediaSnapshot }?.capabilities
        ?: io.github.ponpokoo.mastodonclient.domain.model.ServerCapabilities()
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        capabilitiesModel?.refresh()
    }
    LaunchedEffect(capabilitiesModel, currentBackStackEntry?.id) { capabilitiesModel?.refresh() }
    var detailSeed by remember(mainSessionModel) { mutableStateOf<Pair<String, StatusDetailSeed>?>(null) }
    val navigationJson = remember { Json { ignoreUnknownKeys = true; explicitNulls = false } }
    val openLinksInApp by preferences.openLinksInApp.collectAsStateWithLifecycle(initialValue = true)
    val postLinks = timelineEntry?.let { entry ->
        viewModel<PostLinkViewModel>(viewModelStoreOwner = entry, factory = ScreenViewModelFactory {
            PostLinkViewModel(timelineRepository, requireNotNull(mainSessionModel).browsing)
        })
    }
    androidx.compose.runtime.DisposableEffect(postLinks, currentBackStackEntry?.id) {
        onDispose { postLinks?.cancelLookup() }
    }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) {
        postLinks?.cancelLookup()
    }
    val appPreferences by preferences.preferences.collectAsStateWithLifecycle(initialValue = AppPreferences())
    val avatarShape = appPreferences.timelineDisplay.avatarIconShape.toShape()
    val translationModel = timelineEntry?.let { entry ->
        viewModel<StatusTranslationViewModel>(viewModelStoreOwner = entry, factory = ScreenViewModelFactory {
            StatusTranslationViewModel(timelineRepository, requireNotNull(mainSessionModel).browsing)
        })
    }
    val translationState = translationModel?.state?.collectAsStateWithLifecycle()?.value
    val translationContext = LocalContext.current
    val configuration = LocalConfiguration.current
    val deviceLanguage = remember(translationContext, configuration) {
        LocaleManagerCompat.getSystemLocales(translationContext)[0]?.toLanguageTag()
    }
    val savedTranslationLanguage = appPreferences.translationLanguage
    val translationTarget = (savedTranslationLanguage ?: deviceLanguage)?.let {
        TranslationTarget(it, followsDevice = savedTranslationLanguage == null)
    }
    LaunchedEffect(translationModel, translationTarget) { translationModel?.setTarget(translationTarget) }
    LaunchedEffect(translationModel, mediaSnapshot, translationContext) {
        translationModel?.errors?.collect { (snapshot, failure) ->
            if (snapshot == mediaSnapshot) Toast.makeText(
                translationContext, translationFailureMessage(failure), Toast.LENGTH_SHORT,
            ).show()
        }
    }
    val translationPairs = capabilitiesState?.takeIf { it.snapshot == mediaSnapshot && serverCapabilities.translationEnabled == true }
        ?.translationLanguagePairs
    val translationUi = remember(translationModel, translationState, mediaSnapshot, serverCapabilities.translationEnabled,
        translationTarget, translationPairs) {
        val snapshot = mediaSnapshot
        val model = translationModel
        val target = translationTarget
        if (snapshot?.account != null && model != null && target != null && serverCapabilities.translationEnabled == true) {
            StatusTranslationUi(target, translationPairs,
                translationState?.takeIf { it.snapshot == snapshot }?.entries.orEmpty(),
                translate = { model.translate(snapshot, it, target, translationPairs) },
                showOriginal = { model.showOriginal(snapshot, it) },
            )
        } else StatusTranslationUi()
    }
    val incomingShare by IncomingShareBus.share.collectAsStateWithLifecycle()
    val composerModels = remember { mutableStateMapOf<String, ComposePostViewModel>() }
    val composeOverlay = rememberComposeOverlayState()
    val composeOverlayStoreHolder: ComposeOverlayStoreHolder = viewModel()

    fun composerId(): String? = if (composeOverlay.active) composeOverlay.instanceId
        else currentBackStackEntry?.takeIf { it.destination.hasRoute<Route.ComposePost>() }?.id

    fun currentComposer(): ComposePostViewModel? = composerId()?.let(composerModels::get)

    suspend fun prepareComposerExit(initial: ComposePostUiState?): Boolean {
        val id = composerId() ?: return true
        // A restored dialog can register its ViewModel after the intent arrives.
        snapshotFlow { composerId() != id || composerModels[id] != null }.first { it }
        if (composerId() != id) return composerId() == null
        val composer = composerModels[id] ?: return false
        if (!composer.uiState.awaitExternalExit(initial)) return false
        if (composerId() != id) return composerId() == null
        if (composer.uiState.value.posted) {
            // Let onPosted refresh the reply count and close its own destination first.
            snapshotFlow { composerId() }.first { it != id }
            return composerId() == null
        }
        return composer.retainInputThen {
            if (composeOverlay.active) composeOverlay.close(byDrag = true)
        }
    }

    var readyNotificationNavigation by remember { mutableStateOf<PendingNotificationNavigation?>(null) }
    LaunchedEffect(notificationOpenRequest, startupRoute) {
        val request = notificationOpenRequest ?: run {
            readyNotificationNavigation = null
            return@LaunchedEffect
        }
        if (startupRoute == null) return@LaunchedEffect
        readyNotificationNavigation = null
        val initial = currentComposer()?.uiState?.value
        val sessionId = request.sessionId.ifBlank {
            runCatchingCancellable { authRepository.restoreSession()?.sessionId }.getOrNull().orEmpty()
        }
        val accountExists = runCatchingCancellable { authRepository.getSessions().any { it.sessionId == sessionId } }
            .getOrDefault(false)
        if (!accountExists || !prepareComposerExit(initial)) {
            onNotificationOpenHandled(request)
            return@LaunchedEffect
        }
        NotificationOpenTrace.mark("account_validated")
        navController.prepareNotificationTimeline()
        val targetEntryId = navController.currentBackStackEntry?.id ?: return@LaunchedEffect
        readyNotificationNavigation = PendingNotificationNavigation(
            request, request.copy(sessionId = sessionId), targetEntryId,
        )
    }
    var readyWidgetNavigation by remember { mutableStateOf<Pair<WidgetOpenRequest, String>?>(null) }
    LaunchedEffect(widgetOpenRequest, startupRoute) {
        readyWidgetNavigation = null
        val request = widgetOpenRequest ?: return@LaunchedEffect
        if (startupRoute == null) return@LaunchedEffect
        val initial = currentComposer()?.uiState?.value
        val accountExists = runCatchingCancellable {
            authRepository.getSessions().any { it.sessionId == request.sessionId }
        }.getOrDefault(false)
        if (!accountExists || !prepareComposerExit(initial)) {
            onWidgetOpenHandled(request)
            return@LaunchedEffect
        }
        navController.prepareNotificationTimeline()
        val entryId = navController.currentBackStackEntry?.id
        if (entryId == null) onWidgetOpenHandled(request)
        else readyWidgetNavigation = request to entryId
    }
    val atLogin = currentBackStackEntry?.destination?.hasRoute<Route.Login>() == true
    LaunchedEffect(incomingShare, startupRoute, atLogin) {
        val shared = incomingShare?.takeIf { it == IncomingShareBus.share.value } ?: return@LaunchedEffect
        val initial = currentComposer()?.uiState?.value
        if (startupRoute == null || authRepository.restoreSession() == null) return@LaunchedEffect
        if (prepareComposerExit(initial)) navController.openSharedComposer(shared)
        IncomingShareBus.consume(shared.requestId)
    }
    val openLink: (String) -> Unit = { url ->
        val uri = url.toUri()
        if (uri.scheme in setOf("http", "https") && !uri.host.isNullOrBlank()) {
            val tagIndex = uri.pathSegments.indexOf("tags")
            val hashtag = uri.pathSegments.getOrNull(tagIndex + 1)
            if (uri.isYouTubeUrl()) {
                postLinks?.cancelLookup()
                val openYoutube = Intent(Intent.ACTION_VIEW, uri)
                    .setPackage("com.google.android.youtube")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    context.startActivity(openYoutube)
                } catch (_: ActivityNotFoundException) {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            } else if (tagIndex >= 0 && !hashtag.isNullOrBlank()) {
                postLinks?.cancelLookup()
                navController.openHashtag(hashtag)
            } else {
                val sourceEntryId = navController.currentBackStackEntry?.id
                val openResolvedLink: (String?) -> Unit = result@{ statusId ->
                    if (navController.currentBackStackEntry?.id != sourceEntryId) return@result
                    if (statusId != null) {
                        navController.navigate(Route.StatusDetail(statusId))
                    } else if (!webLinkLauncher.open(uri, inApp = openLinksInApp, preferNonBrowser = true)) {
                        Toast.makeText(browserContext, R.string.error_no_browser, Toast.LENGTH_SHORT).show()
                    }
                }
                if (postLinks != null) postLinks.resolve(url, openResolvedLink) else openResolvedLink(null)
            }
        }
    }
    val openMedia: (List<MediaAttachment>, Int) -> Unit = { media, initialIndex ->
        val selectedId = media.getOrNull(initialIndex)?.id
        val availableMedia = media.filter { it.url != null || it.previewUrl != null }
        if (availableMedia.isNotEmpty()) {
            val resolvedIndex = availableMedia.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
            mediaSessionKey?.let { session ->
                currentBackStackEntry?.id?.let { owner -> mediaMotion.open(availableMedia, resolvedIndex, session, owner) }
            }
        }
    }
    val openQuote: (TimelineStatus, QuoteMode) -> Unit = { status, mode ->
        navController.navigate(Route.ComposePost(
            quoteStatusId = status.statusId,
            quoteStatusUrl = status.url,
            nativeQuote = mode == QuoteMode.Native,
        ))
    }
    MediaTransitionHost(mediaMotion, mediaSessionKey, currentBackStackEntry?.id,
        sessionReady = (mediaSnapshot?.generation ?: 0) > 0 || currentBackStackEntry?.destination?.hasRoute<Route.Login>() == true) {
    CompositionLocalProvider(
        LocalStatusTranslation provides translationUi,
        io.github.ponpokoo.mastodonclient.feature.common.LocalServerCapabilities provides serverCapabilities,
        io.github.ponpokoo.mastodonclient.feature.common.LocalReadingSettings provides
            io.github.ponpokoo.mastodonclient.feature.common.ReadingSettings(
                readingSession?.let { it.sessionId + it.instanceUrl } ?: "",
                appPreferences.readingForAccount(readingSession),
                transientSessionKey = mediaSessionKey.orEmpty()),
        LocalFavouriteListOpener provides { statusId -> interactions?.openFavourites(statusId); Unit },
        LocalReactionListOpener provides { statusId, reaction -> interactions?.openReaction(statusId, reaction); Unit },
        LocalReactionEmojiPickerConnection provides interactions?.emojiPickerConnection(),
    ) {
    ComposeOverlayHost(
        state = composeOverlay,
        sessionKey = mediaSessionKey,
        routeId = currentBackStackEntry?.id,
        sessionReady = (mediaSnapshot?.generation ?: 0) > 0 || currentBackStackEntry?.destination?.hasRoute<Route.Login>() == true,
        onClosed = { closedId -> composeOverlayStoreHolder.clear(closedId) },
        overlayContent = { instanceId ->
            ComposeOverlayDestination(
                instanceId = instanceId,
                overlayState = composeOverlay,
                storeHolder = composeOverlayStoreHolder,
                browsing = mainSessionModel?.browsing,
                timelineRepository = timelineRepository,
                authRepository = authRepository,
                preferences = preferences,
                context = context,
                composerModels = composerModels,
            )
        },
    ) {
    val initialRoute = startupRoute
    if (initialRoute == null) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
            AppLoadingIndicator()
        }
    } else ScreenNavHost(
        navController = navController,
        startDestination = initialRoute,
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
        animatedScreen<Route.Login> {
            LoginDestination(navController, apiClientFactory, authRepository, serverSuggestionsRepository)
        }
        animatedScreen<Route.AddAccount> {
            AddAccountDestination(navController, apiClientFactory, authRepository, serverSuggestionsRepository)
        }
        animatedScreen<Route.Timeline> { backStackEntry ->
            val pendingNotification = readyNotificationNavigation?.takeIf {
                it.source == notificationOpenRequest && it.backStackEntryId == backStackEntry.id
            }
            val pendingWidgetNotifications = readyWidgetNavigation?.takeIf { (req, entryId) ->
                req is WidgetOpenRequest.Notifications && req == widgetOpenRequest && entryId == backStackEntry.id
            }
            val activeNotificationOpen = pendingNotification?.target
                ?: pendingWidgetNotifications?.let { (req, _) -> NotificationOpenRequest(req.sessionId, "") }
            val mainViewModel: MainSessionViewModel = viewModel(factory = mainSessionFactory)
            LaunchedEffect(readyWidgetNavigation, widgetOpenRequest) {
                val (request, entryId) = readyWidgetNavigation ?: return@LaunchedEffect
                if (request != widgetOpenRequest || entryId != backStackEntry.id) return@LaunchedEffect
                if (request is WidgetOpenRequest.Notifications) return@LaunchedEffect
                val opened = mainViewModel.switchAccountAndWait(request.sessionId)
                readyWidgetNavigation = null
                onWidgetOpenHandled(request)
                val targetRoute = request.route
                if (opened && targetRoute != null && navController.currentBackStackEntry?.id == backStackEntry.id) {
                    navController.navigate(targetRoute) { launchSingleTop = true }
                }
            }
            TimelineDestination(
                backStackEntry, navController, mainSessionFactory, ::notificationsFactory,
                timelineRepository, authRepository, profileImages, accountAvatars, preferences, resources,
                currentBackStackEntry = currentBackStackEntry,
                tabBackEnabled = currentBackStackEntry?.id == backStackEntry.id && !mediaMotion.active && !composeOverlay.active,
                notificationOpenRequest = activeNotificationOpen,
                preparingNotificationOpen = (notificationOpenRequest != null && pendingNotification == null) ||
                    (widgetOpenRequest is WidgetOpenRequest.Notifications && pendingWidgetNotifications == null),
                onNotificationOpenHandled = { handled ->
                    val pending = readyNotificationNavigation
                    val widgetPending = readyWidgetNavigation
                    if (pending?.target == handled && pending.backStackEntryId == backStackEntry.id) {
                        readyNotificationNavigation = null
                        onNotificationOpenHandled(pending.source)
                    } else if (
                        widgetPending != null &&
                        widgetPending.first is WidgetOpenRequest.Notifications &&
                        widgetPending.second == backStackEntry.id &&
                        handled == NotificationOpenRequest(widgetPending.first.sessionId, "")
                    ) {
                        readyWidgetNavigation = null
                        onWidgetOpenHandled(widgetPending.first)
                    }
                },
                setDetailSeed = { detailSeed = it },
                openQuote = openQuote,
                openLink = openLink,
                openMedia = openMedia,
                openLinksInApp = openLinksInApp,
                onOpenLinksInAppChange = { enabled ->
                    scope.launch { preferences.setOpenLinksInApp(enabled) }
                },
                onOpenComposeFromFab = {
                    val session = mediaSessionKey
                    if (session != null) {
                        composeOverlay.openFromFab(session, backStackEntry.id)
                    } else {
                        navController.navigate(Route.ComposePost())
                    }
                },
            )
        }
        animatedScreen<Route.StatusDetail> { backStackEntry ->
            StatusDetailDestination(
                backStackEntry, navController, mainSessionFactory, timelineRepository, authRepository, appPreferences,
                seed = detailSeed?.takeIf { it.first == backStackEntry.id }?.second,
                openQuote = openQuote, openLink = openLink, openMedia = openMedia, interactions = interactions,
            )
        }
        dialog<Route.ComposePost>(
            dialogProperties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) { backStackEntry ->
            ComposePostDestination(
                backStackEntry, navController, mainSessionFactory, timelineRepository, authRepository,
                preferences, appPreferences, context, composerModels,
            )
        }
        animatedScreen<Route.Settings> { backStackEntry ->
            SettingsDestination(
                backStackEntry, navController, mainSessionFactory, timelineRepository, authRepository,
                wordMuteRepository, context, preferences, appPreferences, pushSettings,
            )
        }
        // Older versions may restore a WebView entry. Replace it with a browser tab once.
        animatedScreen<Route.WebPage> { backStackEntry ->
            val route = backStackEntry.toRoute<Route.WebPage>()
            LaunchedEffect(backStackEntry.id) {
                navController.popBackStack()
                if (!webLinkLauncher.open(route.url.toUri(), inApp = true)) {
                    Toast.makeText(browserContext, R.string.error_no_browser, Toast.LENGTH_SHORT).show()
                }
            }
        }
        animatedScreen<Route.AccountProfile> { backStackEntry ->
            AccountProfileDestination(
                backStackEntry, navController, mainSessionFactory, timelineRepository, authRepository,
                profileImages, accountAvatars, appPreferences, resources, openQuote, openLink, openMedia,
            )
        }
        animatedScreen<Route.FollowRequests> { backStackEntry ->
            FollowRequestsDestination(backStackEntry, navController, mainSessionFactory, ::notificationsFactory, avatarShape)
        }
        animatedScreen<Route.AccountList> { backStackEntry ->
            AccountListDestination(backStackEntry, navController, timelineRepository, authRepository, avatarShape)
        }
        animatedScreen<Route.HashtagTimeline> { backStackEntry ->
            HashtagTimelineDestination(
                backStackEntry, navController, mainSessionFactory, timelineRepository, appPreferences,
                openQuote, openLink, openMedia,
            )
        }
        animatedScreen<Route.Lists> { backStackEntry ->
            ListsDestination(
                backStackEntry, navController, mainSessionFactory, timelineRepository, appPreferences,
                openQuote, openLink, openMedia,
            )
        }
        animatedScreen<Route.SavedTimeline> { backStackEntry ->
            SavedTimelineDestination(
                backStackEntry, navController, mainSessionFactory, timelineRepository, appPreferences,
                openQuote, openLink, openMedia,
            )
        }
        // Compatibility for a previously saved media dialog navigation entry.
        // New openings use the overlay and retain their source navigation entry.
        dialog<Route.MediaViewer>(
            dialogProperties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) { backStackEntry ->
            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect {
                dialogWindow?.setDimAmount(0f)
                dialogWindow?.setBackgroundDrawable(android.graphics.Color.TRANSPARENT.toDrawable())
            }
            val route = backStackEntry.toRoute<Route.MediaViewer>()
            val media = remember(route.mediaJson) {
                runCatching { navigationJson.decodeFromString<List<MediaAttachment>>(route.mediaJson) }
                    .getOrDefault(emptyList())
            }
            MediaViewerScreen(
                media = media,
                initialIndex = route.initialIndex,
                onBack = { navController.popBackStack() },
            )
        }
    }
    }
    }
    accountsState.request?.let { request ->
        androidx.compose.runtime.key(request) {
            StatusAccountsDialog(
                avatarShape = avatarShape,
                title = when (request) {
                    is StatusAccountsRequest.Favourites -> stringResource(R.string.post_favourited_accounts)
                    is StatusAccountsRequest.Boosters -> stringResource(R.string.post_boosted_accounts)
                    is StatusAccountsRequest.Reaction -> if (request.reaction.accountIds.isEmpty()) stringResource(R.string.post_reacted_accounts)
                        else stringResource(R.string.post_reacted_with_accounts, request.reaction.name)
                },
                accounts = accountsState.accounts,
                isLoading = accountsState.isLoading,
                errorMessage = accountsState.error?.resolve(),
                nextMaxId = accountsState.nextMaxId,
                onLoadMore = { interactions?.loadMoreAccounts() },
                onRetry = { interactions?.retryAccounts() },
                onDismiss = { interactions?.dismissAccounts() },
                onAccountClick = { accountId ->
                    interactions?.dismissAccounts()
                    navController.navigate(Route.AccountProfile(accountId))
                },
            )
        }
    }
    }
}

// Capture the operation before account validation, which can suspend past a failure.
internal suspend fun StateFlow<ComposePostUiState>.awaitExternalExit(initial: ComposePostUiState?): Boolean {
    val before = initial?.takeIf { it.isPosting || it.isSavingDraft } ?: value
    val result = first { !it.isPosting && !it.isSavingDraft }
    return when {
        before.isPosting -> result.posted
        before.isSavingDraft -> result.errorMessage == null &&
            before.selectedSession?.hasSameCredentials(result.selectedSession) == true
        else -> true
    }
}

internal fun NavController.prepareNotificationTimeline() {
    if (currentBackStackEntry?.destination?.hasRoute<Route.Timeline>() != true) {
        navigate(Route.Timeline) {
            popUpTo(graph.id) { inclusive = true }
            launchSingleTop = true
        }
    }
}

private fun android.net.Uri.isYouTubeUrl(): Boolean {
    val normalizedHost = host?.lowercase() ?: return false
    return normalizedHost == "youtu.be" ||
        normalizedHost == "youtube.com" ||
        normalizedHost.endsWith(".youtube.com") ||
        normalizedHost == "youtube-nocookie.com" ||
        normalizedHost.endsWith(".youtube-nocookie.com")
}
