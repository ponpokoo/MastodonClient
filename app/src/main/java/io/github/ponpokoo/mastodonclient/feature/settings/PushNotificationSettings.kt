package io.github.ponpokoo.mastodonclient.feature.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.repository.PushControlMessage
import io.github.ponpokoo.mastodonclient.domain.repository.PushControlState
import io.github.ponpokoo.mastodonclient.domain.repository.PushControlStatus
import io.github.ponpokoo.mastodonclient.feature.common.AppLoadingIndicator

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PushNotificationSettings(
    viewModel: PushSettingsViewModel,
    session: AccountSession?,
    inGroupCard: Boolean = false,
) {
    val content: @Composable () -> Unit = {
        PushNotificationSettingsContent(viewModel = viewModel, session = session)
    }
    if (inGroupCard) {
        Column(modifier = Modifier.fillMaxWidth().testTag("push_settings")) {
            content()
        }
    } else {
        SettingsGroupCard(modifier = Modifier.testTag("push_settings")) {
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PushNotificationSettingsContent(
    viewModel: PushSettingsViewModel,
    session: AccountSession?,
) {
    val states by viewModel.states.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pendingPermission by rememberSaveable { mutableStateOf<String?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pendingPermission?.let { if (granted) viewModel.setEnabled(it, true) else viewModel.notificationPermissionDenied() }
        pendingPermission = null
    }
    val pillShapes = ButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(12.dp))

    if (session == null) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = stringResource(R.string.settings_push_title),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.settings_notifications_no_active_account),
                modifier = Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.settings_push_description),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val state = states[session.sessionId] ?: PushControlState()
    val accountDescription = stringResource(R.string.settings_push_account_description, session.username)
    val switchEnabled = !busy &&
        state.status !in setOf(PushControlStatus.REGISTERING, PushControlStatus.REMOVING) &&
        (state.status != PushControlStatus.PREPARING || state.enabled)

    val overrideMessage = when (state.message) {
        PushControlMessage.CleanupPending -> R.string.settings_push_cleanup_pending
        PushControlMessage.RefreshFailed -> R.string.settings_push_refresh_failed
        PushControlMessage.WaitingForService -> R.string.settings_push_waiting_for_service
        PushControlMessage.RegistrationFailed -> R.string.settings_push_register_failed
        null -> null
    }
    val statusText = overrideMessage?.let { stringResource(it) } ?: when (state.status) {
        PushControlStatus.PREPARING -> stringResource(R.string.settings_push_preparing)
        PushControlStatus.OFF -> stringResource(R.string.settings_push_off)
        PushControlStatus.NEEDS_AUTH -> stringResource(R.string.settings_push_needs_auth)
        PushControlStatus.REGISTERING -> stringResource(R.string.settings_push_registering)
        PushControlStatus.ACTIVE -> stringResource(R.string.settings_push_active)
        PushControlStatus.REMOVING -> stringResource(R.string.settings_push_removing)
        PushControlStatus.ERROR -> stringResource(R.string.settings_push_registration_failed)
    }
    val statusColor = when (state.status) {
        PushControlStatus.ACTIVE -> MaterialTheme.colorScheme.primary
        PushControlStatus.ERROR -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val onToggle: (Boolean) -> Unit = { enabled ->
        if (enabled && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingPermission = session.sessionId
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.setEnabled(session.sessionId, enabled)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = switchEnabled) { onToggle(!state.enabled) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.settings_push_title),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = statusText,
                modifier = Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = statusColor,
            )
            Text(
                text = stringResource(R.string.settings_push_description),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = state.enabled,
            onCheckedChange = onToggle,
            enabled = switchEnabled,
            modifier = Modifier
                .testTag("push_switch_${session.sessionId}")
                .semantics { contentDescription = accountDescription },
        )
    }

    val hasFooterActions = busy ||
        state.status == PushControlStatus.NEEDS_AUTH ||
        state.status in setOf(PushControlStatus.ERROR, PushControlStatus.REMOVING) ||
        error != null

    if (hasFooterActions) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (busy) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppLoadingIndicator(size = 24.dp, strokeWidth = 2.5.dp, wavelength = 9.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.login_processing),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (state.status == PushControlStatus.NEEDS_AUTH) {
                FilledTonalButton(
                    onClick = { viewModel.authorize(session.sessionId) },
                    enabled = !busy,
                    shapes = pillShapes,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(stringResource(R.string.settings_push_reauthorize))
                }
            }
            if (state.status in setOf(PushControlStatus.ERROR, PushControlStatus.REMOVING)) {
                FilledTonalButton(
                    onClick = viewModel::retry,
                    enabled = !busy,
                    shapes = pillShapes,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(stringResource(R.string.action_retry))
                }
            }
            error?.let { errorRes ->
                Text(
                    text = stringResource(errorRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                FilledTonalButton(
                    onClick = viewModel::retry,
                    enabled = !busy,
                    shapes = pillShapes,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(stringResource(R.string.action_retry))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SignedOutPushCleanupSection(
    viewModel: PushSettingsViewModel,
    sessions: List<AccountSession>,
) {
    val states by viewModel.states.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val hasSignedOutRemoving = states.any { (id, value) ->
        sessions.none { it.sessionId == id } && value.status == PushControlStatus.REMOVING
    }
    if (!hasSignedOutRemoving) return

    val pillShapes = ButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(12.dp))
    SettingsGroupCard(modifier = Modifier.testTag("push_signed_out_cleanup")) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_push_signed_out_removing),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(
                onClick = viewModel::retry,
                enabled = !busy,
                shapes = pillShapes,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(stringResource(R.string.settings_push_retry_removal))
            }
        }
    }
}
