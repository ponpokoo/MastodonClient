package io.github.ponpokoo.mastodonclient.feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.compose.rememberNavController
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.feature.common.AccountSwitchDialog
import io.github.ponpokoo.mastodonclient.feature.common.toShape
import io.github.ponpokoo.mastodonclient.navigation.ScreenNavHost
import io.github.ponpokoo.mastodonclient.navigation.animatedScreen

internal enum class SettingsPage(
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int? = null,
) {
    Root(R.string.settings_root_title),
    PostingAndReading(R.string.settings_posting_reading_title, R.string.settings_posting_reading_description),
    NotificationsAndConnection(R.string.settings_notifications_connection_title, R.string.settings_notifications_connection_description),
    Moderation(R.string.settings_moderation_title, R.string.settings_moderation_description),
    Accounts(R.string.settings_accounts_title, R.string.settings_accounts_description),
    Appearance(R.string.settings_appearance_title, R.string.settings_appearance_description),
    Timeline(R.string.settings_timeline_title, R.string.settings_timeline_description),
    Browsing(R.string.settings_browsing_title, R.string.settings_browsing_description),
    Composer(R.string.settings_composer_title, R.string.settings_composer_description),
    About(R.string.settings_about_title, R.string.settings_about_description),
    Licenses(R.string.settings_licenses_title),
}

private fun resolveInitialSettingsPage(name: String): SettingsPage? = when (name) {
    "Notifications" -> SettingsPage.NotificationsAndConnection
    else -> SettingsPage.entries.firstOrNull { it.name == name && it != SettingsPage.Root }
}

@Composable
fun SettingsScreen(
    store: UserPreferencesStore,
    activeSession: AccountSession?,
    sessions: List<AccountSession>,
    maintenance: SettingsMaintenanceViewModel,
    onBack: () -> Unit,
    onLogout: (AccountSession) -> Unit,
    onAddAccount: () -> Unit,
    preferences: AppPreferences,
    pushSettings: PushSettingsViewModel? = null,
    moderation: ModerationManagementViewModel? = null,
    onMoveAccount: (String, String?) -> Unit = { _, _ -> },
    changingAccountOrder: Boolean = false,
    accountOrderError: String? = null,
    licenses: LicensesViewModel? = null,
    posting: PostingSettingsViewModel? = null,
    initialPage: String = SettingsPage.Root.name,
) {
    val nav = rememberNavController()
    var initialPageOpened by rememberSaveable { mutableStateOf(false) }
    var selectedSessionId by rememberSaveable {
        mutableStateOf(activeSession?.sessionId ?: sessions.firstOrNull()?.sessionId)
    }
    var showAccountPicker by rememberSaveable { mutableStateOf(false) }

    val targetSession = sessions.firstOrNull { it.sessionId == selectedSessionId }
        ?: activeSession
        ?: sessions.firstOrNull()

    LaunchedEffect(targetSession?.sessionId) {
        if (targetSession != null && selectedSessionId != targetSession.sessionId) {
            selectedSessionId = targetSession.sessionId
        }
    }

    LaunchedEffect(
        targetSession?.sessionId,
        targetSession?.instanceUrl,
        targetSession?.accountId,
        targetSession?.accessToken,
        targetSession?.scopes,
    ) {
        if (targetSession != null) {
            moderation?.selectAccount(targetSession.sessionId)
        }
        posting?.selectAccount(targetSession, syncFromServer = moderation == null)
    }

    LaunchedEffect(initialPage) {
        if (!initialPageOpened) {
            initialPageOpened = true
            resolveInitialSettingsPage(initialPage)?.let {
                nav.navigate(it.name) { launchSingleTop = true }
            }
        }
    }

    ScreenNavHost(
        navController = nav,
        startDestination = SettingsPage.Root.name,
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
    ) {
        SettingsPage.entries.forEach { page ->
            animatedScreen(page.name) {
                if (page == SettingsPage.Licenses && licenses != null) {
                    LicenseTextScreen(licenses, onBack = { nav.popBackStack() })
                } else if (page == SettingsPage.Moderation && moderation != null) {
                    ModerationManagementScreen(
                        viewModel = moderation,
                        onBack = { nav.popBackStack() },
                        avatarShape = preferences.timelineDisplay.avatarIconShape.toShape(),
                        showAccountSwitcher = false,
                    )
                } else {
                    SettingsPageContent(
                        page = page,
                        onPage = { nav.navigate(it.name) { launchSingleTop = true } },
                        maintenance = maintenance,
                        store = store,
                        preferences = preferences,
                        activeSession = activeSession,
                        sessions = sessions,
                        onBack = { if (page == SettingsPage.Root) onBack() else nav.popBackStack() },
                        onLogout = onLogout,
                        onAddAccount = onAddAccount,
                        pushSettings = pushSettings,
                        onMoveAccount = onMoveAccount,
                        changingAccountOrder = changingAccountOrder,
                        accountOrderError = accountOrderError,
                        posting = posting,
                        targetSession = targetSession,
                        onOpenAccountSwitcher = { showAccountPicker = true },
                    )
                }
            }
        }
    }

    if (showAccountPicker) {
        AccountSwitchDialog(
            title = stringResource(R.string.account_switch_title),
            sessions = sessions,
            selectedSessionId = targetSession?.sessionId,
            onSelected = { id ->
                selectedSessionId = id
                showAccountPicker = false
            },
            onDismiss = { showAccountPicker = false },
        )
    }
}
