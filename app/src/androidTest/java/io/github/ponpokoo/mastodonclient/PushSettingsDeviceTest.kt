package io.github.ponpokoo.mastodonclient

import android.Manifest
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.repository.AuthRepository
import io.github.ponpokoo.mastodonclient.domain.repository.PushControlRepository
import io.github.ponpokoo.mastodonclient.domain.repository.PushControlState
import io.github.ponpokoo.mastodonclient.domain.repository.PushControlStatus
import io.github.ponpokoo.mastodonclient.feature.settings.PushNotificationSettings
import io.github.ponpokoo.mastodonclient.feature.settings.PushSettingsViewModel
import io.github.ponpokoo.mastodonclient.feature.settings.SignedOutPushCleanupSection
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test

class PushSettingsDeviceTest {
    @get:Rule val compose = createComposeRule()
    private val account = AccountSession("one", "https://instance.example", "id", "user", "User", "", "synthetic")

    private class Control(status: PushControlStatus, extra: Map<String, PushControlState> = emptyMap()) : PushControlRepository {
        override val states = MutableStateFlow(mapOf("one" to PushControlState(status = status)) + extra)
        var changes = 0
        var refreshes = 0
        override suspend fun refresh() { refreshes++ }
        override suspend fun tokenChanged(token: String?) { }
        override suspend fun setEnabled(sessionId: String, enabled: Boolean) {
            changes++
            states.value = states.value + (sessionId to PushControlState(enabled, if (enabled) PushControlStatus.NEEDS_AUTH else PushControlStatus.OFF))
        }
    }

    private inner class Auth(private val gate: CompletableDeferred<Unit>? = null) : AuthRepository {
        var requested: String? = null
        override suspend fun createAuthorizationUrl(instanceUrl: String): Result<String> = error("Not used")
        override suspend fun createPushAuthorizationUrl(sessionId: String): Result<String> {
            requested = sessionId
            gate?.await()
            return Result.success("https://instance.example/oauth/authorize")
        }
        override suspend fun completeAuthorization(callbackUrl: String): Result<AccountSession> = error("Not used")
        override suspend fun restoreSession() = account
        override suspend fun logout() { }
    }

    @Test fun unconfiguredServicePreventsOptIn() {
        val control = Control(PushControlStatus.PREPARING)
        val model = PushSettingsViewModel(control, Auth())
        compose.setContent { MaterialTheme { PushNotificationSettings(model, account) } }
        compose.onNodeWithTag("push_switch_one").assertIsNotEnabled().assertIsOff()
        assertEquals(0, control.changes)
        compose.onNodeWithText(appString(R.string.settings_push_reauthorize)).assertDoesNotExist()
    }

    @Test fun accountOptInOffersReauthorizationAndCanBeDisabled() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(instrumentation.targetContext.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        val control = Control(PushControlStatus.OFF)
        val auth = Auth()
        val model = PushSettingsViewModel(control, auth)
        compose.setContent { MaterialTheme { PushNotificationSettings(model, account) } }
        compose.onNodeWithTag("push_switch_one").performClick()
        compose.onNodeWithText(appString(R.string.settings_push_reauthorize)).performClick()
        compose.runOnIdle { assertEquals(account.sessionId, auth.requested); assertNotNull(model.authorizationUrl.value) }
        compose.onNodeWithTag("push_switch_one").assertIsOn().performClick()
        compose.onNodeWithTag("push_switch_one").assertIsOff()
        compose.onNodeWithText(appString(R.string.settings_push_reauthorize)).assertDoesNotExist()
        compose.runOnIdle { assertEquals(2, control.changes) }
    }

    @Test fun busyReauthorizationShowsWavyProgressIndicatorUntilFinished() {
        val gate = CompletableDeferred<Unit>()
        val control = Control(PushControlStatus.NEEDS_AUTH)
        val model = PushSettingsViewModel(control, Auth(gate))
        compose.setContent { MaterialTheme { PushNotificationSettings(model, account) } }
        compose.onNodeWithText(appString(R.string.settings_push_reauthorize)).performClick()
        compose.waitUntil(3_000) { model.busy.value }
        compose.onNodeWithText(appString(R.string.login_processing)).assertIsDisplayed()
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate))
            .assertIsDisplayed()
        compose.onNodeWithTag("push_switch_one").assertIsNotEnabled()
        gate.complete(Unit)
        compose.waitUntil(3_000) { !model.busy.value }
        compose.onNodeWithText(appString(R.string.login_processing)).assertDoesNotExist()
    }

    @Test fun signedOutRemovingAccountShowsCleanupRetryOnlyWhenPresent() {
        val control = Control(
            status = PushControlStatus.OFF,
            extra = mapOf("removed" to PushControlState(enabled = false, status = PushControlStatus.REMOVING)),
        )
        val model = PushSettingsViewModel(control, Auth())
        compose.setContent { MaterialTheme { SignedOutPushCleanupSection(model, listOf(account)) } }
        compose.onNodeWithText(appString(R.string.settings_push_signed_out_removing)).assertIsDisplayed()
        compose.onNodeWithText(appString(R.string.settings_push_retry_removal)).performClick()
        compose.runOnIdle { assertEquals(1, control.refreshes) }
    }
}
