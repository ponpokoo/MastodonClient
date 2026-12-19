package io.github.ponpokoo.mastodonclient.feature.settings

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.AccountPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.PostVisibility
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.hasSameCredentials
import io.github.ponpokoo.mastodonclient.feature.common.withoutBottomPadding
import io.github.ponpokoo.mastodonclient.feature.web.WebLinkLauncher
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
) {
    val scope = rememberCoroutineScope()
    var fabResetMessageRes by remember { mutableStateOf<Int?>(null) }
    val listState = rememberLazyListState()
    val updateDisplay = { value: io.github.ponpokoo.mastodonclient.core.preferences.TimelineDisplayPreferences ->
        scope.launch { store.setTimelineDisplay(value) }
    }
    val accountPreferences = preferences.forAccount(activeSession?.sessionId)
    val postingState = posting?.state?.collectAsStateWithLifecycle()?.value
        ?.takeIf { it.account?.hasSameCredentials(activeSession) == true }
    val savedVisibility = activeSession?.let { session ->
        preferences.serverSettings[session.sessionId]?.takeIf { it.belongsTo(session) }?.defaults?.visibility
    }?.let { value -> PostVisibility.entries.firstOrNull { it.apiValue == value } }
    val updateAccount = { value: AccountPreferences ->
        activeSession?.let { session -> scope.launch { store.setAccountPreferences(session.sessionId, value) } }
    }
    val statusOrder = rememberActionReorderState(preferences.timelineDisplay.actionOrder) {
        updateDisplay(preferences.timelineDisplay.copy(actionOrder = it))
    }
    val composerOrder = rememberActionReorderState(preferences.composerActionOrder) {
        scope.launch { store.setComposerActionOrder(it) }
    }
    val accountOrder = rememberDragAndDropListState(sessions, AccountSession::sessionId,
        onMove = { session, before -> onMoveAccount(session.sessionId, before?.sessionId) },
        enabled = !changingAccountOrder, saveFailed = accountOrderError != null)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(page.titleRes)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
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
            modifier = Modifier.padding(padding.withoutBottomPadding()).testTag("settings_screen"),
            contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 8.dp),
        ) {
            if (page == SettingsPage.Appearance) {
                appearanceItems(preferences, store, scope)
            }
            if (page == SettingsPage.Timeline) {
                timelineItems(
                    preferences, store, scope, updateDisplay, statusOrder, reorderableState,
                    fabResetMessageRes = { fabResetMessageRes },
                    onFabResetMessage = { fabResetMessageRes = it },
                )
            }
            if (page == SettingsPage.Media) {
                mediaItems(preferences, store, scope, accountPreferences, activeSession)
            }
            if (page == SettingsPage.Connection) {
                connectionItems(preferences, store, scope, accountPreferences, activeSession, updateAccount)
            }
            if (page == SettingsPage.Notifications) {
                notificationItems(preferences, store, scope, accountPreferences, activeSession, pushSettings, sessions, onPage)
            }
            if (page == SettingsPage.Composer) {
                composerItems(
                    preferences, store, scope, accountPreferences, activeSession,
                    postingState, savedVisibility, posting, composerOrder, reorderableState,
                )
            }
            if (page == SettingsPage.Accounts) {
                accountItems(
                    preferences, activeSession, pushSettings, accountOrder, reorderableState,
                    accountOrderError, onAddAccount, onLogout,
                )
            }
            if (page == SettingsPage.Root) {
                items(SettingsPage.entries.filter { it !in setOf(SettingsPage.Root, SettingsPage.Licenses, SettingsPage.About) }) { destination ->
                    androidx.compose.material3.ListItem(
                        headlineContent = { Text(stringResource(destination.titleRes)) },
                        supportingContent = { Text(destination.descriptionRes?.let { stringResource(it) }.orEmpty()) },
                        trailingContent = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null) },
                        modifier = Modifier.clickable { onPage(destination) }.testTag("settings_category_" + destination.name),
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 20.dp))
                }
                item { SectionTitle(stringResource(R.string.settings_help_title)) }
                item {
                    val openUsageGuide = rememberUsageGuideOpener(preferences.openLinksInApp)
                    androidx.compose.material3.ListItem(
                        headlineContent = { Text(stringResource(R.string.settings_help_guide)) },
                        supportingContent = { Text(stringResource(R.string.settings_help_guide_description)) },
                        trailingContent = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.action_open_site)) },
                        modifier = Modifier.clickable(onClick = openUsageGuide).testTag("settings_usage_guide"),
                    )
                }
                item {
                    androidx.compose.material3.ListItem(
                        headlineContent = { Text(stringResource(SettingsPage.About.titleRes)) },
                        supportingContent = { Text(stringResource(R.string.settings_about_description)) },
                        trailingContent = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null) },
                        modifier = Modifier.clickable { onPage(SettingsPage.About) }.testTag("settings_category_About"),
                    )
                }
            }
            if (page == SettingsPage.Storage) {
                item { CacheSettings(maintenance) }
            }
            if (page == SettingsPage.About) {
                item {
                    androidx.compose.material3.ListItem(
                        headlineContent = { Text(stringResource(R.string.app_name)) },
                        supportingContent = { Text(stringResource(
                            R.string.settings_about_version,
                            maintenance.versionName ?: stringResource(R.string.settings_about_version_unknown),
                            maintenance.versionCode,
                        )) },
                    )
                }
                item {
                    androidx.compose.material3.ListItem(
                        headlineContent = { Text(stringResource(R.string.settings_licenses_title)) },
                        trailingContent = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null) },
                        modifier = Modifier.clickable { onPage(SettingsPage.Licenses) }.testTag("settings_licenses"),
                    )
                }
                item {
                    val context = LocalContext.current
                    val webLinkLauncher = remember(context) { WebLinkLauncher(context) }
                    androidx.compose.material3.ListItem(
                        headlineContent = { Text(stringResource(R.string.settings_about_privacy_policy)) },
                        trailingContent = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null) },
                        modifier = Modifier.clickable {
                            if (!webLinkLauncher.open(
                                    "https://ponpokoo.github.io/nagisa-policy/policy/index.html#privacy".toUri(),
                                    inApp = preferences.openLinksInApp,
                                )) {
                                Toast.makeText(context, R.string.error_no_browser, Toast.LENGTH_SHORT).show()
                            }
                        }.testTag("settings_privacy_policy"),
                    )
                }
            }
            item { Spacer(Modifier.padding(bottom = 24.dp)) }
        }
    }
}

private fun <T> List<T>.move(from: Int, to: Int): List<T> = toMutableList().apply {
    add(to, removeAt(from))
}
