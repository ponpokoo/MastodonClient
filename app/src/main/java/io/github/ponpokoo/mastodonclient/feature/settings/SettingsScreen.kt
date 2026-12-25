package io.github.ponpokoo.mastodonclient.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.AccountPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.PostVisibility
import io.github.ponpokoo.mastodonclient.core.preferences.TimelineDisplayPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.hasSameCredentials
import io.github.ponpokoo.mastodonclient.feature.common.AccountSwitcherRow
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarBackButton
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarHeight
import io.github.ponpokoo.mastodonclient.feature.common.DestructiveConfirmButton
import io.github.ponpokoo.mastodonclient.feature.common.appTopBarColors
import io.github.ponpokoo.mastodonclient.feature.common.rememberIsScrolled
import io.github.ponpokoo.mastodonclient.feature.common.showTwoSecondSnackbar
import io.github.ponpokoo.mastodonclient.feature.common.toShape
import io.github.ponpokoo.mastodonclient.feature.common.withoutBottomPadding
import io.github.ponpokoo.mastodonclient.feature.web.WebLinkLauncher
import io.github.ponpokoo.mastodonclient.ui.theme.MainTopBarTitleStyle
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SettingsPageContent(
    page: SettingsPage,
    onPage: (SettingsPage) -> Unit,
    maintenance: SettingsMaintenanceViewModel,
    store: UserPreferencesStore,
    activeSession: AccountSession?,
    sessions: List<AccountSession>,
    onBack: () -> Unit,
    onLogout: (AccountSession) -> Unit,
    onAddAccount: () -> Unit,
    preferences: AppPreferences,
    pushSettings: PushSettingsViewModel? = null,
    onMoveAccount: (String, String?) -> Unit = { _, _ -> },
    changingAccountOrder: Boolean = false,
    accountOrderError: String? = null,
    posting: PostingSettingsViewModel? = null,
    targetSession: AccountSession? = activeSession,
    onOpenAccountSwitcher: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val snackbarHostState = remember { SnackbarHostState() }
    val showSnackbarMessage: (Int) -> Unit = remember(scope, snackbarHostState, resources) {
        { messageRes ->
            scope.launch {
                snackbarHostState.showTwoSecondSnackbar(resources.getString(messageRes))
            }
        }
    }

    val cacheState by maintenance.cacheState.collectAsStateWithLifecycle()
    var confirmClearCache by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(cacheState.messageRes) {
        val messageRes = cacheState.messageRes ?: return@LaunchedEffect
        try {
            snackbarHostState.showTwoSecondSnackbar(resources.getString(messageRes))
        } finally {
            maintenance.consumeMessage()
        }
    }

    val listState = rememberLazyListState()
    val scrolled = rememberIsScrolled(listState)
    val avatarShape = preferences.timelineDisplay.avatarIconShape.toShape()

    val updateDisplay = { value: TimelineDisplayPreferences ->
        scope.launch { store.setTimelineDisplay(value) }
    }
    val accountPreferences = preferences.forAccount(targetSession?.sessionId)
    val postingState = posting?.state?.collectAsStateWithLifecycle()?.value
        ?.takeIf { it.account?.hasSameCredentials(targetSession) == true }
    val savedVisibility = targetSession?.let { session ->
        preferences.serverSettings[session.sessionId]?.takeIf { it.belongsTo(session) }?.defaults?.visibility
    }?.let { value -> PostVisibility.entries.firstOrNull { it.apiValue == value } }
    val updateAccount = { value: AccountPreferences ->
        targetSession?.let { session -> scope.launch { store.setAccountPreferences(session.sessionId, value) } }
    }

    val statusOrder = rememberActionReorderState(preferences.timelineDisplay.actionOrder) {
        updateDisplay(preferences.timelineDisplay.copy(actionOrder = it))
    }
    val composerOrder = rememberActionReorderState(preferences.composerActionOrder) {
        scope.launch { store.setComposerActionOrder(it) }
    }
    val accountOrder = rememberDragAndDropListState(
        sessions,
        AccountSession::sessionId,
        onMove = { session, before -> onMoveAccount(session.sessionId, before?.sessionId) },
        enabled = !changingAccountOrder,
        saveFailed = accountOrderError != null,
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(page.titleRes),
                        style = MainTopBarTitleStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    AppTopBarBackButton(onClick = onBack)
                },
                expandedHeight = AppTopBarHeight,
                colors = appTopBarColors(scrolled = scrolled),
            )
        },
        snackbarHost = {
            SnackbarHost(snackbarHostState, Modifier.testTag("settings_snackbar"))
        },
    ) { padding ->
        val reorderableState = rememberSettingsReorderableState(listState) { from, to ->
            when (page) {
                SettingsPage.Timeline -> statusOrder.move(from, to)
                SettingsPage.Composer -> composerOrder.move(from, to)
                SettingsPage.Accounts -> accountOrder.move(from, to)
                else -> Unit
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding.withoutBottomPadding())
                .testTag("settings_screen"),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = 8.dp,
                end = 16.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(if (page in setOf(SettingsPage.Timeline, SettingsPage.Composer)) 0.dp else 6.dp),
        ) {
            when (page) {
                SettingsPage.Root -> {
                    item {
                        SettingsSectionHeader(stringResource(R.string.settings_section_account))
                        SettingsAccountScopeCard(
                            header = {
                                AccountSwitcherRow(
                                    session = targetSession,
                                    onClick = { onOpenAccountSwitcher?.invoke() },
                                    modifier = Modifier.testTag("settings_account_switcher"),
                                    enabled = sessions.isNotEmpty() && onOpenAccountSwitcher != null,
                                    avatarShape = avatarShape,
                                    shape = RectangleShape,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    outerVerticalPadding = 0.dp,
                                    horizontalPadding = 16.dp,
                                    verticalPadding = 12.dp,
                                )
                            },
                        ) {
                            listOf(
                                SettingsPage.PostingAndReading,
                                SettingsPage.NotificationsAndConnection,
                                SettingsPage.Moderation,
                            ).forEachIndexed { index, destination ->
                                if (index > 0) SettingsGroupDivider()
                                SettingsNavigationRow(
                                    title = stringResource(destination.titleRes),
                                    subtitle = destination.descriptionRes?.let { stringResource(it) },
                                    onClick = { onPage(destination) },
                                    modifier = Modifier.testTag("settings_category_${destination.name}"),
                                )
                            }
                        }
                    }
                    item {
                        SettingsSectionHeader(stringResource(R.string.settings_section_account_management))
                        SettingsGroupCard {
                            SettingsNavigationRow(
                                title = stringResource(SettingsPage.Accounts.titleRes),
                                subtitle = SettingsPage.Accounts.descriptionRes?.let { stringResource(it) },
                                onClick = { onPage(SettingsPage.Accounts) },
                                modifier = Modifier.testTag("settings_category_${SettingsPage.Accounts.name}"),
                            )
                        }
                    }
                    item {
                        SettingsSectionHeader(stringResource(R.string.settings_section_app))
                        SettingsGroupCard {
                            listOf(
                                SettingsPage.Appearance,
                                SettingsPage.Timeline,
                                SettingsPage.Browsing,
                                SettingsPage.Composer,
                            ).forEachIndexed { index, destination ->
                                if (index > 0) SettingsGroupDivider()
                                SettingsNavigationRow(
                                    title = stringResource(destination.titleRes),
                                    subtitle = destination.descriptionRes?.let { stringResource(it) },
                                    onClick = { onPage(destination) },
                                    modifier = Modifier.testTag("settings_category_${destination.name}"),
                                )
                            }
                        }
                    }
                    item {
                        val openUsageGuide = rememberUsageGuideOpener(
                            inApp = preferences.openLinksInApp,
                            onNoBrowser = { showSnackbarMessage(R.string.error_no_browser) },
                        )
                        SettingsSectionHeader(stringResource(R.string.settings_section_other))
                        SettingsGroupCard {
                            SettingsActionRow(
                                title = if (cacheState.isClearing) {
                                    stringResource(R.string.settings_storage_clearing)
                                } else {
                                    stringResource(R.string.settings_storage_clear_cache_title)
                                },
                                subtitle = stringResource(R.string.settings_storage_cache_description),
                                onClick = { confirmClearCache = true },
                                enabled = !cacheState.isClearing,
                                destructive = true,
                                loading = cacheState.isClearing,
                                modifier = Modifier.testTag("settings_clear_image_cache"),
                            )
                            SettingsGroupDivider()
                            SettingsExternalLinkRow(
                                title = stringResource(R.string.settings_help_guide),
                                subtitle = stringResource(R.string.settings_help_guide_description),
                                onClick = openUsageGuide,
                                modifier = Modifier.testTag("settings_usage_guide"),
                            )
                            SettingsGroupDivider()
                            SettingsNavigationRow(
                                title = stringResource(SettingsPage.About.titleRes),
                                subtitle = stringResource(R.string.settings_about_description),
                                onClick = { onPage(SettingsPage.About) },
                                modifier = Modifier.testTag("settings_category_About"),
                            )
                        }
                    }
                }

                SettingsPage.PostingAndReading -> {
                    postingAndReadingItems(
                        store = store,
                        scope = scope,
                        accountPreferences = accountPreferences,
                        targetSession = targetSession,
                        avatarShape = avatarShape,
                        postingState = postingState,
                        savedVisibility = savedVisibility,
                        posting = posting,
                    )
                }

                SettingsPage.NotificationsAndConnection -> {
                    notificationsAndConnectionItems(
                        preferences = preferences,
                        store = store,
                        scope = scope,
                        accountPreferences = accountPreferences,
                        targetSession = targetSession,
                        avatarShape = avatarShape,
                        pushSettings = pushSettings,
                        sessions = sessions,
                        updateAccount = updateAccount,
                    )
                }

                SettingsPage.Accounts -> {
                    accountItems(
                        preferences = preferences,
                        activeSession = activeSession,
                        pushSettings = pushSettings,
                        accountOrder = accountOrder,
                        reorderableState = reorderableState,
                        accountOrderError = accountOrderError,
                        onAddAccount = onAddAccount,
                        onLogout = onLogout,
                    )
                }

                SettingsPage.Appearance -> {
                    appearanceItems(
                        preferences = preferences,
                        store = store,
                        scope = scope,
                        onNotice = showSnackbarMessage,
                    )
                }

                SettingsPage.Timeline -> {
                    timelineItems(
                        preferences = preferences,
                        updateDisplay = updateDisplay,
                        statusOrder = statusOrder,
                        reorderableState = reorderableState,
                        onNotice = showSnackbarMessage,
                    )
                }

                SettingsPage.Browsing -> {
                    browsingItems(
                        preferences = preferences,
                        store = store,
                        scope = scope,
                    )
                }

                SettingsPage.Composer -> {
                    composerItems(
                        preferences = preferences,
                        store = store,
                        scope = scope,
                        composerOrder = composerOrder,
                        reorderableState = reorderableState,
                    )
                }

                SettingsPage.About -> {
                    item {
                        val context = LocalContext.current
                        val webLinkLauncher = remember(context) { WebLinkLauncher(context) }
                        SettingsGroupCard {
                            SettingsInfoRow(
                                title = stringResource(R.string.app_name),
                                subtitle = stringResource(
                                    R.string.settings_about_version,
                                    maintenance.versionName ?: stringResource(R.string.settings_about_version_unknown),
                                    maintenance.versionCode,
                                ),
                            )
                            SettingsGroupDivider()
                            SettingsNavigationRow(
                                title = stringResource(R.string.settings_licenses_title),
                                onClick = { onPage(SettingsPage.Licenses) },
                                modifier = Modifier.testTag("settings_licenses"),
                            )
                            SettingsGroupDivider()
                            SettingsExternalLinkRow(
                                title = stringResource(R.string.settings_about_privacy_policy),
                                onClick = {
                                    if (!webLinkLauncher.open(
                                            "https://ponpokoo.github.io/nagisa-policy/policy/index.html#privacy".toUri(),
                                            inApp = preferences.openLinksInApp,
                                        )
                                    ) {
                                        showSnackbarMessage(R.string.error_no_browser)
                                    }
                                },
                                modifier = Modifier.testTag("settings_privacy_policy"),
                            )
                        }
                    }
                }

                SettingsPage.Moderation, SettingsPage.Licenses -> Unit
            }
        }
    }

    if (confirmClearCache) {
        AlertDialog(
            onDismissRequest = { confirmClearCache = false },
            title = { Text(stringResource(R.string.settings_storage_clear_cache_title)) },
            text = { Text(stringResource(R.string.settings_storage_clear_cache_confirmation)) },
            confirmButton = {
                DestructiveConfirmButton(
                    text = stringResource(R.string.action_delete),
                    onClick = {
                        confirmClearCache = false
                        maintenance.clearCache()
                    },
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCache = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}
