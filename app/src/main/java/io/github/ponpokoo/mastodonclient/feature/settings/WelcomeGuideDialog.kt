package io.github.ponpokoo.mastodonclient.feature.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ponpokoo.mastodonclient.BuildConfig
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.feature.common.AppDialogCard
import io.github.ponpokoo.mastodonclient.feature.common.AppDialogHeader
import io.github.ponpokoo.mastodonclient.feature.common.AppDialogItemDivider
import io.github.ponpokoo.mastodonclient.feature.common.AppModalDialog
import io.github.ponpokoo.mastodonclient.feature.web.WebLinkLauncher
import kotlinx.coroutines.launch

internal const val USAGE_GUIDE_URL = "https://ponpokoo.github.io/nagisa-policy/guide/index.html"

internal data class AppUpdateNotice(val versionCode: Int, val highlightResources: List<Int>)

internal val appUpdateNotice = AppUpdateNotice(
    versionCode = 46,
    highlightResources = listOf(
        R.string.update_notice_v46_settings,
        R.string.update_notice_v46_ui_unification,
        R.string.update_notice_v46_composer_protection,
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
        UpdateNoticeDialog(
            title = stringResource(R.string.update_notice_title, BuildConfig.VERSION_NAME),
            highlightResources = updateNotice.highlightResources,
            onDismiss = { scope.launch { store.dismissUpdateNotice(updateNotice.versionCode) } },
        )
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WelcomeGuideDialog(
    onDismiss: () -> Unit,
    onNotifications: () -> Unit,
    onTextSize: () -> Unit,
    onTheme: () -> Unit,
    onUsageGuide: () -> Unit,
) {
    val maxHeight = LocalWindowInfo.current.containerDpSize.height * 0.85f
    AppModalDialog(
        onDismiss = onDismiss,
        modifier = Modifier.testTag("welcome_guide"),
        maxHeight = maxHeight,
    ) {
        AppDialogHeader(
            title = stringResource(R.string.welcome_title),
            closeContentDescription = stringResource(R.string.action_close),
            onDismiss = onDismiss,
        )
        // Keep the completion action reachable on small screens and with large system fonts.
        AppDialogCard(
            modifier = Modifier.weight(1f, fill = false),
            bottomPadding = 10.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                GuideSection(
                    title = stringResource(R.string.welcome_push_title),
                    description = stringResource(R.string.welcome_push_description),
                ) {
                    GuideLink(
                        label = stringResource(R.string.welcome_setup_notifications),
                        tag = "welcome_notifications",
                        onClick = onNotifications,
                    )
                }

                AppDialogItemDivider()

                GuideSection(
                    title = stringResource(R.string.welcome_display_title),
                    description = stringResource(R.string.welcome_display_description),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GuideLink(
                            label = stringResource(R.string.welcome_text_size),
                            tag = "welcome_text_size",
                            onClick = onTextSize,
                        )
                        GuideLink(
                            label = stringResource(R.string.settings_appearance_theme),
                            tag = "welcome_theme",
                            onClick = onTheme,
                        )
                    }
                }

                AppDialogItemDivider()

                GuideSection(
                    title = stringResource(R.string.welcome_usage_title),
                    description = stringResource(R.string.welcome_usage_description),
                ) {
                    GuideLink(
                        label = stringResource(R.string.welcome_open_usage),
                        tag = "welcome_usage",
                        onClick = onUsageGuide,
                        external = true,
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            Button(
                onClick = onDismiss,
                shapes = ButtonDefaults.shapes(
                    shape = CircleShape,
                    pressedShape = RoundedCornerShape(12.dp),
                ),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                modifier = Modifier
                    .heightIn(min = 42.dp)
                    .testTag("welcome_start"),
            ) {
                Text(
                    stringResource(R.string.welcome_start),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun UpdateNoticeDialog(
    title: String,
    highlightResources: List<Int>,
    onDismiss: () -> Unit,
) {
    val maxHeight = LocalWindowInfo.current.containerDpSize.height * 0.85f
    AppModalDialog(
        onDismiss = onDismiss,
        modifier = Modifier.testTag("update_notice"),
        maxHeight = maxHeight,
    ) {
        AppDialogHeader(
            title = title,
            closeContentDescription = stringResource(R.string.action_close),
            onDismiss = onDismiss,
            closeButtonModifier = Modifier.testTag("update_notice_close"),
        )
        AppDialogCard(modifier = Modifier.weight(1f, fill = false)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                highlightResources.forEachIndexed { index, highlightRes ->
                    if (index > 0) {
                        AppDialogItemDivider()
                    }
                    Text(
                        text = stringResource(highlightRes),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun GuideSection(
    title: String,
    description: String,
    actions: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        actions()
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
        modifier = modifier.heightIn(min = 34.dp).testTag(tag),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = if (external) {
                Icons.AutoMirrored.Outlined.OpenInNew
            } else {
                Icons.AutoMirrored.Outlined.KeyboardArrowRight
            },
            contentDescription = if (external) stringResource(R.string.action_open_site) else null,
            modifier = Modifier.size(if (external) 15.dp else 16.dp),
        )
    }
}
