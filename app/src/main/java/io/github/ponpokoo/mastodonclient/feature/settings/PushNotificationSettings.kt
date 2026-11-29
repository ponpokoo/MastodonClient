package io.github.ponpokoo.mastodonclient.feature.settings

import io.github.ponpokoo.mastodonclient.domain.repository.PushControlMessage
import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.repository.*
import io.github.ponpokoo.mastodonclient.feature.common.AppLoadingIndicator

@Composable
internal fun PushNotificationSettings(viewModel: PushSettingsViewModel, sessions: List<AccountSession>) {
    val states by viewModel.states.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    var pendingPermission by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val permission = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
        pendingPermission?.let { if (granted) viewModel.setEnabled(it, true) else viewModel.notificationPermissionDenied() }
        pendingPermission = null
    }
    Column(Modifier.fillMaxWidth().padding(20.dp).testTag("push_settings")) {
        Text(stringResource(R.string.settings_push_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.settings_push_description), style = MaterialTheme.typography.bodySmall)
        if (busy) Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            AppLoadingIndicator(size = 28.dp, strokeWidth = 2.5.dp, wavelength = 10.dp)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.login_processing), style = MaterialTheme.typography.bodySmall)
        }
        sessions.forEach { session ->
            val state = states[session.sessionId] ?: PushControlState()
            val accountDescription = stringResource(R.string.settings_push_account_description, session.username)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("@${session.username}")
                    Text(session.instanceUrl, style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = state.enabled, onCheckedChange = { enabled ->
                    if (enabled && android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        pendingPermission = session.sessionId
                        permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    } else viewModel.setEnabled(session.sessionId, enabled)
                },
                    enabled = !busy && state.status !in setOf(PushControlStatus.REGISTERING, PushControlStatus.REMOVING) &&
                        (state.status != PushControlStatus.PREPARING || state.enabled),
                    modifier = Modifier.testTag("push_switch_${session.sessionId}").semantics { contentDescription = accountDescription })
            }
            val overrideMessage = when (state.message) {
                PushControlMessage.CleanupPending -> R.string.settings_push_cleanup_pending
                PushControlMessage.RefreshFailed -> R.string.settings_push_refresh_failed
                PushControlMessage.WaitingForService -> R.string.settings_push_waiting_for_service
                PushControlMessage.RegistrationFailed -> R.string.settings_push_register_failed
                null -> null
            }
            Text(overrideMessage?.let { stringResource(it) } ?: when (state.status) {
                PushControlStatus.PREPARING -> stringResource(R.string.settings_push_preparing)
                PushControlStatus.OFF -> stringResource(R.string.settings_push_off)
                PushControlStatus.NEEDS_AUTH -> stringResource(R.string.settings_push_needs_auth)
                PushControlStatus.REGISTERING -> stringResource(R.string.settings_push_registering)
                PushControlStatus.ACTIVE -> stringResource(R.string.settings_push_active)
                PushControlStatus.REMOVING -> stringResource(R.string.settings_push_removing)
                PushControlStatus.ERROR -> stringResource(R.string.settings_push_registration_failed)
            }, style = MaterialTheme.typography.bodySmall)
            if (state.status == PushControlStatus.NEEDS_AUTH) TextButton(onClick = { viewModel.authorize(session.sessionId) }, enabled = !busy) { Text(stringResource(R.string.settings_push_reauthorize)) }
            if (state.status in setOf(PushControlStatus.ERROR, PushControlStatus.REMOVING)) TextButton(onClick = viewModel::retry) { Text(stringResource(R.string.action_retry)) }
        }
        // Includes cleanup of accounts already logged out, without retaining their profile in UI.
        if (states.any { (id, value) -> sessions.none { it.sessionId == id } && value.status == PushControlStatus.REMOVING }) {
            Text(stringResource(R.string.settings_push_signed_out_removing), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = viewModel::retry) { Text(stringResource(R.string.settings_push_retry_removal)) }
        }
        error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error); TextButton(onClick = viewModel::retry) { Text(stringResource(R.string.action_retry)) } }
    }
}
