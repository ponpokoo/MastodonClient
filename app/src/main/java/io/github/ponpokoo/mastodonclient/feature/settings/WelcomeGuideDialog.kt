package io.github.ponpokoo.mastodonclient.feature.settings

import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ponpokoo.mastodonclient.BuildConfig
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.feature.web.WebLinkLauncher
import kotlinx.coroutines.launch

internal const val USAGE_GUIDE_URL = "https://ponpokoo.github.io/nagisa-policy/guide/index.html"

internal data class AppUpdateNotice(val versionCode: Int, val highlightResources: List<Int>)

internal val appUpdateNotice = AppUpdateNotice(
    versionCode = 45,
    highlightResources = listOf(
        R.string.update_notice_v45_widgets,
        R.string.update_notice_v45_composer,
        R.string.update_notice_v45_video_thumbnail,
    ),
)

/** Wait for persisted preferences before deciding which guide to show. */
@Composable
internal fun StartupGuide(
    store: UserPreferencesStore,
    eligible: Boolean,
    onSettings: (String) -> Unit,
    updateNotice: AppUpdateNotice = appUpdateNotice,
) {
    val preferences by store.preferences.collectAsStateWithLifecycle(initialValue = null)
    val saved = preferences ?: return
    if (!eligible) return

    val scope = rememberCoroutineScope()
    if (!saved.welcomeGuideCompleted) {
        WelcomeGuideDialog(
            onDismiss = { scope.launch { store.completeWelcomeGuide(BuildConfig.VERSION_CODE) } },
            onNotifications = { onSettings(SettingsPage.NotificationsAndConnection.name) },
            onTextSize = { onSettings(SettingsPage.Timeline.name) },
            onTheme = { onSettings(SettingsPage.Appearance.name) },
            onUsageGuide = rememberUsageGuideOpener(saved.openLinksInApp),
        )
    } else if (
        updateNotice.versionCode == BuildConfig.VERSION_CODE &&
        updateNotice.versionCode > saved.updateNoticeSeenThroughVersionCode
    ) {
        GuideDialog(
            title = stringResource(R.string.update_notice_title, BuildConfig.VERSION_NAME),
            dialogTag = "update_notice",
            dismissLabel = stringResource(R.string.action_close),
            dismissTag = "update_notice_close",
            onDismiss = { scope.launch { store.dismissUpdateNotice(updateNotice.versionCode) } },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                updateNotice.highlightResources.forEach { highlightRes ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                        Text(
                            stringResource(highlightRes),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun rememberUsageGuideOpener(
    inApp: Boolean,
    onNoBrowser: (() -> Unit)? = null,
): () -> Unit {
    val context = LocalContext.current
    val launcher = remember(context) { WebLinkLauncher(context) }
    return {
        if (!launcher.open(USAGE_GUIDE_URL.toUri(), inApp = inApp)) {
            if (onNoBrowser != null) {
                onNoBrowser()
            } else {
                Toast.makeText(context, R.string.error_no_browser, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Composable
private fun WelcomeGuideDialog(
    onDismiss: () -> Unit,
    onNotifications: () -> Unit,
    onTextSize: () -> Unit,
    onTheme: () -> Unit,
    onUsageGuide: () -> Unit,
) {
    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    GuideDialog(
        title = stringResource(R.string.welcome_title),
        dialogTag = "welcome_guide",
        dismissLabel = stringResource(R.string.welcome_start),
        dismissTag = "welcome_start",
        onDismiss = onDismiss,
    ) {
        Text(
            stringResource(R.string.welcome_push_title),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            stringResource(R.string.welcome_push_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        GuideLink(stringResource(R.string.welcome_setup_notifications), "welcome_notifications", onNotifications)

        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = dividerColor)

        Text(
            stringResource(R.string.welcome_display_title),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GuideLink(stringResource(R.string.welcome_text_size), "welcome_text_size", onTextSize)
            GuideLink(stringResource(R.string.settings_appearance_theme), "welcome_theme", onTheme)
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = dividerColor)

        Text(
            stringResource(R.string.welcome_usage_description),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(4.dp))
        GuideLink(stringResource(R.string.welcome_open_usage), "welcome_usage", onUsageGuide, external = true)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GuideDialog(
    title: String,
    dialogTag: String,
    dismissLabel: String,
    dismissTag: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().testTag(dialogTag),
        ) {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 22.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(16.dp))
                // Keep the completion action reachable on small screens and with large system fonts.
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    content()
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onDismiss,
                    shapes = ButtonDefaults.shapes(
                        shape = CircleShape,
                        pressedShape = RoundedCornerShape(12.dp),
                    ),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag(dismissTag),
                ) {
                    Text(
                        dismissLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GuideLink(
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    external: Boolean = false,
) {
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(
            shape = CircleShape,
            pressedShape = RoundedCornerShape(10.dp),
        ),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        modifier = modifier.heightIn(min = 36.dp).testTag(tag),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
        if (external) {
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.AutoMirrored.Outlined.OpenInNew,
                contentDescription = stringResource(R.string.action_open_site),
                modifier = Modifier.size(15.dp),
            )
        }
    }
}
