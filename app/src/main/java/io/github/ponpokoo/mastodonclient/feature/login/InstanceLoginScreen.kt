package io.github.ponpokoo.mastodonclient.feature.login

import androidx.browser.customtabs.CustomTabsIntent
import android.content.ActivityNotFoundException
import androidx.core.net.toUri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.MastodonInstance
import io.github.ponpokoo.mastodonclient.feature.common.AppLoadingIndicator
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarBackButton
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarHeight
import io.github.ponpokoo.mastodonclient.feature.common.appTopBarColors
import io.github.ponpokoo.mastodonclient.ui.theme.MainTopBarTitleStyle

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun InstanceLoginScreen(
    viewModel: LoginViewModel,
    onBack: (() -> Unit)? = null,
    onAuthenticated: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val callback by OAuthCallbackBus.callback.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(state.session?.sessionId) {
        if (state.session != null) onAuthenticated()
    }

    LaunchedEffect(state.authorizationUrl) {
        state.authorizationUrl?.let { url ->
            try {
                CustomTabsIntent.Builder().build().launchUrl(context, url.toUri())
                viewModel.authorizationUrlOpened()
            } catch (_: ActivityNotFoundException) {
                viewModel.authorizationUrlOpenFailed()
            } catch (_: SecurityException) {
                viewModel.authorizationUrlOpenFailed()
            }
        }
    }

    LaunchedEffect(callback) {
        callback?.let { url ->
            OAuthCallbackBus.consume(url)
            viewModel.completeAuthorization(url)
        }
    }

    InstanceLoginContent(
        state = state,
        onInstanceChanged = viewModel::onInstanceChanged,
        onDiscover = viewModel::discover,
        onStartAuthorization = viewModel::startAuthorization,
        onBack = onBack,
        hasPendingCallback = callback != null,
    )
}

@Composable
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
internal fun InstanceLoginContent(
    state: LoginUiState,
    onInstanceChanged: (String) -> Unit,
    onDiscover: () -> Unit,
    onStartAuthorization: () -> Unit,
    onBack: (() -> Unit)? = null,
    hasPendingCallback: Boolean = false,
) {
    if (state.session != null) {
        Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            AppLoadingIndicator()
        }
        return
    }

    val focusManager = LocalFocusManager.current
    val inputFocus = remember { FocusRequester() }
    var suggestionsExpanded by remember { mutableStateOf(false) }
    var inputFocused by remember { mutableStateOf(false) }
    var lastConfirmedInstance by remember { mutableStateOf<MastodonInstance?>(null) }
    if (state.instance != null) lastConfirmedInstance = state.instance
    val inputLocked = state.isLoading || state.authorizationUrl != null || hasPendingCallback
    LaunchedEffect(inputLocked) {
        if (inputLocked) {
            suggestionsExpanded = false
            focusManager.clearFocus()
        }
    }
    val suggestionsVisible = suggestionsExpanded && inputFocused && !inputLocked && state.instance == null &&
        state.serverSuggestions.isNotEmpty()
    val primaryAction = {
        suggestionsExpanded = false
        focusManager.clearFocus()
        if (state.instance == null) onDiscover() else onStartAuthorization()
    }
    val motionScheme = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme
    Scaffold(
        containerColor = colors.background,
        topBar = {
            if (onBack != null) {
                TopAppBar(
                    expandedHeight = AppTopBarHeight,
                    colors = appTopBarColors(scrolled = false),
                    title = { Text(stringResource(R.string.login_add_account), style = MainTopBarTitleStyle) },
                    navigationIcon = {
                        AppTopBarBackButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("login_back"),
                        )
                    },
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .padding(horizontal = 24.dp, vertical = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center,
        ) {
            if (onBack == null) {
                Text(
                    stringResource(R.string.app_name),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.login_server_prompt),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant,
                )
            } else {
                Text(
                    stringResource(R.string.login_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.login_server_prompt),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(24.dp))
            ExposedDropdownMenuBox(
                expanded = suggestionsVisible,
                onExpandedChange = { suggestionsExpanded = it },
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedTextField(
                    value = state.instanceInput,
                    onValueChange = { suggestionsExpanded = true; onInstanceChanged(it) },
                    modifier = Modifier.fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable, enabled = !inputLocked)
                        .focusRequester(inputFocus)
                        .onFocusChanged { inputFocused = it.isFocused }
                        .testTag("instance_input"),
                    label = { Text(stringResource(R.string.login_server_domain)) },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = colors.surfaceContainerLow,
                        focusedContainerColor = colors.surfaceContainerLow,
                        disabledContainerColor = colors.surfaceContainerLow,
                        unfocusedBorderColor = colors.outlineVariant.copy(alpha = 0.7f),
                        disabledBorderColor = colors.outlineVariant.copy(alpha = 0.7f),
                        disabledTextColor = colors.onSurface,
                        disabledLabelColor = colors.onSurfaceVariant,
                        disabledSupportingTextColor = colors.onSurfaceVariant,
                    ),
                    singleLine = true,
                    enabled = !inputLocked,
                    isError = state.inputErrorMessageRes != null,
                    supportingText = {
                        Text(stringResource(state.inputErrorMessageRes ?: R.string.login_server_domain_hint))
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri,
                        autoCorrectEnabled = false, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { if (!inputLocked) primaryAction() }),
                )
                ExposedDropdownMenu(
                    expanded = suggestionsVisible,
                    onDismissRequest = { suggestionsExpanded = false },
                    shape = RoundedCornerShape(16.dp),
                    containerColor = colors.surfaceContainerHigh,
                    modifier = Modifier.testTag("server_suggestions"),
                ) {
                    state.serverSuggestions.forEach { domain ->
                        DropdownMenuItem(
                            text = { Text(domain) },
                            onClick = {
                                onInstanceChanged(domain)
                                suggestionsExpanded = false
                            },
                        )
                    }
                }
            }
            AnimatedVisibility(
                visible = state.instance != null,
                enter = expandVertically(motionScheme.fastSpatialSpec()) + fadeIn(motionScheme.fastEffectsSpec()),
                exit = shrinkVertically(motionScheme.fastSpatialSpec()) + fadeOut(motionScheme.fastEffectsSpec()),
            ) {
                val instance = state.instance ?: lastConfirmedInstance ?: return@AnimatedVisibility
                Column {
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = colors.surfaceContainer,
                    ) {
                        // The end-aligned TextButton supplies its own 16.dp label inset.
                        Column(Modifier.fillMaxWidth().padding(start = 16.dp, top = 14.dp, bottom = 6.dp)) {
                            Text(
                                text = stringResource(
                                    R.string.login_server_connected,
                                    instance.title?.takeIf { it.isNotBlank() } ?: instance.host,
                                ),
                                modifier = Modifier.padding(end = 16.dp).testTag("instance_success"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primary,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                instance.baseUrl,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.padding(end = 16.dp).testTag("confirmed_instance_url"),
                            )
                            TextButton(
                                onClick = { onInstanceChanged(state.instanceInput); inputFocus.requestFocus() },
                                shapes = ButtonDefaults.shapes(
                                    shape = CircleShape,
                                    pressedShape = RoundedCornerShape(10.dp),
                                ),
                                modifier = Modifier.align(Alignment.End).testTag("change_instance"),
                                enabled = !state.isLoading,
                            ) { Text(stringResource(R.string.login_change_server)) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = primaryAction,
                shapes = ButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(12.dp)),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    .testTag(if (state.instance == null) "discover_button" else "authorize_button"),
                enabled = state.instanceInput.isNotBlank() && !state.isLoading && state.authorizationUrl == null,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.isLoading) CircularProgressIndicator(
                        modifier = Modifier.size(20.dp), strokeWidth = 2.dp,
                        color = colors.onPrimary,
                    )
                    val actionLabel = when (state.operation) {
                        LoginOperation.Discover -> R.string.login_checking_server
                        LoginOperation.PrepareAuthorization -> R.string.login_preparing_authorization
                        LoginOperation.CompleteAuthorization -> R.string.login_completing_authorization
                        LoginOperation.Logout -> R.string.login_processing
                        null -> if (state.instance == null) R.string.login_check_connection else R.string.login_open_browser
                    }
                    Text(
                        stringResource(actionLabel),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            state.errorMessageRes?.let { messageRes ->
                Spacer(Modifier.height(12.dp))
                Text(stringResource(messageRes), color = colors.error, modifier = Modifier.testTag("login_error"))
            }
        }
    }
}
