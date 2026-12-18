package io.github.ponpokoo.mastodonclient.navigation

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.toRoute
import io.github.ponpokoo.mastodonclient.core.network.ApiClientFactory
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.data.repository.DefaultInstanceRepository
import io.github.ponpokoo.mastodonclient.domain.repository.AuthRepository
import io.github.ponpokoo.mastodonclient.domain.repository.ServerSuggestionsRepository
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.domain.repository.WordMuteRepository
import io.github.ponpokoo.mastodonclient.feature.common.ScreenViewModelFactory
import io.github.ponpokoo.mastodonclient.feature.common.resolve
import io.github.ponpokoo.mastodonclient.feature.login.InstanceLoginScreen
import io.github.ponpokoo.mastodonclient.feature.login.LoginViewModel
import io.github.ponpokoo.mastodonclient.feature.settings.PushSettingsViewModel
import io.github.ponpokoo.mastodonclient.feature.settings.SettingsScreen

@Composable
internal fun LoginDestination(
    navController: NavController,
    apiClientFactory: ApiClientFactory,
    authRepository: AuthRepository,
    serverSuggestionsRepository: ServerSuggestionsRepository,
) {
    val loginViewModel: LoginViewModel = viewModel(
        factory = LoginViewModel.Factory(
            DefaultInstanceRepository(apiClientFactory),
            authRepository,
            serverSuggestionsRepository = serverSuggestionsRepository,
        ),
    )
    InstanceLoginScreen(loginViewModel) {
        navController.navigate(Route.Timeline) {
            popUpTo(Route.Login) { inclusive = true }
        }
    }
}

@Composable
internal fun AddAccountDestination(
    navController: NavController,
    apiClientFactory: ApiClientFactory,
    authRepository: AuthRepository,
    serverSuggestionsRepository: ServerSuggestionsRepository,
) {
    val loginViewModel: LoginViewModel = viewModel(
        factory = LoginViewModel.Factory(
            DefaultInstanceRepository(apiClientFactory),
            authRepository,
            restoreExistingSession = false,
            serverSuggestionsRepository = serverSuggestionsRepository,
        ),
    )
    InstanceLoginScreen(loginViewModel, onBack = { navController.popBackStack() }) {
        navController.navigate(Route.Timeline) {
            popUpTo(Route.Timeline) { inclusive = true }
        }
    }
}

@Composable
internal fun SettingsDestination(
    backStackEntry: NavBackStackEntry,
    navController: NavController,
    mainSessionFactory: ViewModelProvider.Factory,
    timelineRepository: TimelineRepository,
    authRepository: AuthRepository,
    wordMuteRepository: WordMuteRepository,
    context: Context,
    preferences: UserPreferencesStore,
    appPreferences: AppPreferences,
    pushSettings: PushSettingsViewModel,
) {
    val settingsRoute = backStackEntry.toRoute<Route.Settings>()
    val mainEntry = remember(backStackEntry) { navController.getBackStackEntry<Route.Timeline>() }
    val mainModel = mainSessionViewModel(mainEntry, mainSessionFactory)
    val accountState by mainModel.uiState.collectAsStateWithLifecycle()
    SettingsScreen(
        initialPage = settingsRoute.initialPage,
        licenses = viewModel<io.github.ponpokoo.mastodonclient.feature.settings.LicensesViewModel>(
            factory = ScreenViewModelFactory {
                io.github.ponpokoo.mastodonclient.feature.settings.LicensesViewModel(
                    io.github.ponpokoo.mastodonclient.data.repository.DefaultAppLicensesRepository(
                        io.github.ponpokoo.mastodonclient.data.local.AppLicensesLocalDataSource(context),
                    ),
                )
            },
        ),
        maintenance = viewModel<io.github.ponpokoo.mastodonclient.feature.settings.SettingsMaintenanceViewModel>(
            factory = ScreenViewModelFactory {
                io.github.ponpokoo.mastodonclient.feature.settings.SettingsMaintenanceViewModel(
                    io.github.ponpokoo.mastodonclient.data.repository.DefaultAppMaintenanceRepository(
                        io.github.ponpokoo.mastodonclient.data.local.AppMaintenanceDataSource(context),
                    ),
                )
            },
        ),
        store = preferences,
        preferences = appPreferences,
        activeSession = accountState.session,
        sessions = accountState.sessions,
        pushSettings = pushSettings,
        posting = viewModel<io.github.ponpokoo.mastodonclient.feature.settings.PostingSettingsViewModel>(
            factory = ScreenViewModelFactory {
                io.github.ponpokoo.mastodonclient.feature.settings.PostingSettingsViewModel(timelineRepository, mainModel.browsing)
            },
        ),
        moderation = viewModel<io.github.ponpokoo.mastodonclient.feature.settings.ModerationManagementViewModel>(
            factory = ScreenViewModelFactory {
                io.github.ponpokoo.mastodonclient.feature.settings.ModerationManagementViewModel(timelineRepository, authRepository, wordRepository = wordMuteRepository)
            },
        ),
        onBack = { navController.popBackStack() },
        onAddAccount = { navController.navigate(Route.AddAccount) },
        onLogout = pushSettings::logout,
        onMoveAccount = mainModel::moveAccount,
        changingAccountOrder = accountState.changingAccountOrder,
        accountOrderError = accountState.accountOrderError?.resolve(),
    )
}
