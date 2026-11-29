package io.github.ponpokoo.mastodonclient.feature.settings

import androidx.compose.ui.res.stringResource
import androidx.annotation.StringRes
import io.github.ponpokoo.mastodonclient.R
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.*
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.feature.common.DestructiveConfirmButton
import io.github.ponpokoo.mastodonclient.feature.common.toShape
import io.github.ponpokoo.mastodonclient.navigation.animatedScreen
import io.github.ponpokoo.mastodonclient.navigation.ScreenNavHost

internal enum class SettingsPage(
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int? = null,
) {
    Root(R.string.settings_root_title),
    Appearance(R.string.settings_appearance_title, R.string.settings_appearance_description),
    Timeline(R.string.settings_timeline_title, R.string.settings_timeline_description),
    Media(R.string.settings_media_title, R.string.settings_media_description),
    Connection(R.string.settings_connection_title, R.string.settings_connection_description),
    Notifications(R.string.settings_notifications_title, R.string.settings_notifications_description),
    Composer(R.string.settings_composer_title, R.string.settings_composer_description),
    Moderation(R.string.settings_moderation_title, R.string.settings_moderation_description),
    Accounts(R.string.settings_accounts_title, R.string.settings_accounts_description),
    Storage(R.string.settings_storage_title, R.string.settings_storage_description),
    About(R.string.settings_about_title, R.string.settings_about_description),
    Licenses(R.string.settings_licenses_title),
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
    LaunchedEffect(initialPage) {
        if (!initialPageOpened) {
            initialPageOpened = true
            SettingsPage.entries.firstOrNull { it.name == initialPage && it != SettingsPage.Root }?.let {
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
                        moderation,
                        onBack = { nav.popBackStack() },
                        avatarShape = preferences.timelineDisplay.avatarIconShape.toShape(),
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
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CacheSettings(viewModel: SettingsMaintenanceViewModel) {
    val state by viewModel.cacheState.collectAsStateWithLifecycle()
    var confirm by rememberSaveable { mutableStateOf(false) }
    val pillShapes = ButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(10.dp))
    Column(Modifier.padding(20.dp)) {
        Text(stringResource(R.string.settings_storage_cache_title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.settings_storage_cache_description),
            Modifier.padding(vertical = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
        FilledTonalButton(
            onClick = { confirm = true },
            enabled = !state.isClearing,
            shapes = pillShapes,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ),
        ) {
            if (state.isClearing) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(if (state.isClearing) stringResource(R.string.settings_storage_clearing) else stringResource(R.string.settings_storage_clear_cache))
        }
        state.messageRes?.let { Text(stringResource(it), Modifier.padding(top = 12.dp)) }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.settings_storage_clear_cache_title)) },
            text = { Text(stringResource(R.string.settings_storage_clear_cache_confirmation)) },
            confirmButton = {
                DestructiveConfirmButton(
                    text = stringResource(R.string.action_delete),
                    onClick = { confirm = false; viewModel.clearCache() },
                )
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
