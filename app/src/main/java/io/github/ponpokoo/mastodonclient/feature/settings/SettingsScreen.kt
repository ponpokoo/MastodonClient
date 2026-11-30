package io.github.ponpokoo.mastodonclient.feature.settings

import io.github.ponpokoo.mastodonclient.feature.common.resolve
import androidx.compose.ui.res.stringResource
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import io.github.ponpokoo.mastodonclient.feature.web.WebLinkLauncher
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenu
import io.github.ponpokoo.mastodonclient.feature.status.LocalStatusTranslation
import io.github.ponpokoo.mastodonclient.feature.status.translationLanguageName
import io.github.ponpokoo.mastodonclient.feature.status.translationLocale
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenuItem
import io.github.ponpokoo.mastodonclient.feature.common.AppMenuDivider
import io.github.ponpokoo.mastodonclient.feature.common.toShape
import io.github.ponpokoo.mastodonclient.feature.common.withoutBottomPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import io.github.ponpokoo.mastodonclient.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ponpokoo.mastodonclient.core.preferences.AccountPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.ActionIconSize
import io.github.ponpokoo.mastodonclient.core.preferences.AvatarIconSize
import io.github.ponpokoo.mastodonclient.core.preferences.AvatarIconShape
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.ComposerAction
import io.github.ponpokoo.mastodonclient.core.preferences.AutoplayPolicy
import io.github.ponpokoo.mastodonclient.core.preferences.FontSizePreset
import io.github.ponpokoo.mastodonclient.core.preferences.LineSpacingPreset
import io.github.ponpokoo.mastodonclient.core.preferences.PostVisibility
import io.github.ponpokoo.mastodonclient.core.preferences.StatusAction
import io.github.ponpokoo.mastodonclient.core.preferences.StreamingPolicy
import io.github.ponpokoo.mastodonclient.core.preferences.ThemeMode
import io.github.ponpokoo.mastodonclient.core.preferences.BottomTabBarStyle
import io.github.ponpokoo.mastodonclient.core.preferences.ThumbnailSize
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.MediaDisplay
import io.github.ponpokoo.mastodonclient.domain.model.hasSameCredentials
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.feature.status.StatusCard
import io.github.ponpokoo.mastodonclient.feature.status.toStatusDisplayPreferences
import io.github.ponpokoo.mastodonclient.feature.timeline.MainDestination
import io.github.ponpokoo.mastodonclient.feature.timeline.MainTabBar
import io.github.ponpokoo.mastodonclient.feature.timeline.rememberBottomTabBarHazeState
import io.github.ponpokoo.mastodonclient.ui.theme.glassBackdrop
import io.github.ponpokoo.mastodonclient.feature.status.LocalFavouriteListOpener
import io.github.ponpokoo.mastodonclient.feature.status.LocalReactionListOpener
import coil3.compose.AsyncImage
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
                item { SectionTitle(stringResource(R.string.settings_appearance_title)) }
                item {
                    ChoiceRow(stringResource(R.string.settings_appearance_theme), preferences.themeMode, ThemeMode.entries) {
                        scope.launch { store.setThemeMode(it) }
                    }
                }
                item {
                    ChoiceRow(stringResource(R.string.settings_appearance_bottom_bar), preferences.bottomTabBarStyle, BottomTabBarStyle.entries) {
                        scope.launch { store.setBottomTabBarStyle(it) }
                    }
                    BottomTabBarPreview(preferences.bottomTabBarStyle)
                }
            }
            if (page == SettingsPage.Timeline) {
                item { SectionTitle(stringResource(R.string.settings_timeline_title)) }
                item { TimelineDisplayPreview(preferences) }
                item {
                    ChoiceRow(stringResource(R.string.settings_timeline_font_size), preferences.timelineDisplay.fontSize, FontSizePreset.entries) {
                        updateDisplay(preferences.timelineDisplay.copy(fontSize = it))
                    }
                }
                item {
                    ChoiceRow(stringResource(R.string.settings_timeline_line_spacing), preferences.timelineDisplay.lineSpacing, LineSpacingPreset.entries) {
                        updateDisplay(preferences.timelineDisplay.copy(lineSpacing = it))
                    }
                }
                item {
                    ChoiceRow(stringResource(R.string.settings_timeline_avatar_size), preferences.timelineDisplay.avatarIconSize, AvatarIconSize.entries) {
                        updateDisplay(preferences.timelineDisplay.copy(avatarIconSize = it))
                    }
                }
                item {
                    ChoiceRow(stringResource(R.string.settings_timeline_avatar_shape), preferences.timelineDisplay.avatarIconShape, AvatarIconShape.entries) {
                        updateDisplay(preferences.timelineDisplay.copy(avatarIconShape = it))
                    }
                }
                item {
                    ChoiceRow(stringResource(R.string.settings_timeline_action_size), preferences.timelineDisplay.actionIconSize, ActionIconSize.entries) {
                        updateDisplay(preferences.timelineDisplay.copy(actionIconSize = it))
                    }
                }
                item {
                    ChoiceRow(stringResource(R.string.settings_timeline_thumbnail_size), preferences.timelineDisplay.thumbnailSize, ThumbnailSize.entries) {
                        updateDisplay(preferences.timelineDisplay.copy(thumbnailSize = it))
                    }
                }
                item {
                    val pairs = LocalStatusTranslation.current.pairs
                    val supported = pairs?.values?.flatten()
                        ?.mapNotNull { translationLocale(it)?.toLanguageTag() }?.distinct()?.sorted()
                    val selected = preferences.translationLanguage
                    ChoiceRow(
                        stringResource(R.string.settings_translation_language),
                        selected,
                        (listOf(null) + (supported ?: listOf("en", "ja")) + listOfNotNull(selected)).distinct(),
                        choiceLabel = { tag -> translationLanguageName(tag) ?: stringResource(R.string.settings_translation_device) },
                    ) { tag -> scope.launch { store.setTranslationLanguage(tag) } }
                }
                item {
                    SwitchRow(stringResource(R.string.settings_timeline_show_counts), preferences.timelineDisplay.showCounts) {
                        updateDisplay(preferences.timelineDisplay.copy(showCounts = it))
                    }
                }
                item {
                    SwitchRow(stringResource(R.string.settings_timeline_show_reactions), preferences.timelineDisplay.showReactions,
                        description = stringResource(R.string.settings_timeline_reactions_supported_servers)) {
                        updateDisplay(preferences.timelineDisplay.copy(showReactions = it))
                    }
                }
                item { Text(stringResource(R.string.settings_timeline_post_actions), modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) }
                reorderActionItems(
                    state = statusOrder, reorderableState = reorderableState,
                    label = { it.label() }, icon = { it.settingsIcon() },
                    leading = { action ->
                        Checkbox(
                            checked = action !in preferences.timelineDisplay.hiddenActions,
                            onCheckedChange = { visible ->
                                val hidden = preferences.timelineDisplay.hiddenActions.toMutableSet().apply {
                                    if (visible) remove(action) else add(action)
                                }
                                updateDisplay(preferences.timelineDisplay.copy(hiddenActions = hidden))
                            },
                        )
                    },
                )
                item {
                    TextButton(
                        onClick = { updateDisplay(io.github.ponpokoo.mastodonclient.core.preferences.TimelineDisplayPreferences()) },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    ) { Text(stringResource(R.string.settings_timeline_reset_display)) }
                    TextButton(
                        onClick = {
                            scope.launch {
                                try {
                                    store.resetFabPosition()
                                    fabResetMessageRes = R.string.settings_timeline_post_button_reset
                                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    android.util.Log.w("ComposeFab", "Could not reset FAB position")
                                    fabResetMessageRes = R.string.settings_timeline_post_button_reset_failed
                                }
                            }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    ) { Text(stringResource(R.string.settings_timeline_reset_post_button)) }
                    fabResetMessageRes?.let { Text(stringResource(it), modifier = Modifier.padding(horizontal = 20.dp)) }
                }

            }
            if (page == SettingsPage.Media) {
                item { SectionTitle(stringResource(R.string.settings_media_title)) }
                item {
                    ChoiceRow(stringResource(R.string.settings_media_visibility), accountPreferences.mediaDisplay, MediaDisplay.entries, activeSession == null) { value ->
                        activeSession?.let { session -> scope.launch { store.setMediaDisplay(session.sessionId, value) } }
                    }
                }
                item {
                    SwitchRow(stringResource(R.string.settings_media_expand_content_warning), accountPreferences.expandSpoilers, disabled = activeSession == null) { enabled ->
                        activeSession?.let { session -> scope.launch { store.setExpandSpoilers(session.sessionId, enabled) } }
                    }
                }
                item {
                    ChoiceRow(stringResource(R.string.settings_media_gif_autoplay), preferences.gifAutoplay, AutoplayPolicy.entries) {
                        scope.launch { store.setGifAutoplay(it) }
                    }
                }
                item {
                    ChoiceRow(stringResource(R.string.settings_media_video_autoplay), preferences.videoAutoplay, AutoplayPolicy.entries) {
                        scope.launch { store.setVideoAutoplay(it) }
                    }
                }

            }
            if (page == SettingsPage.Connection) {
                item { SectionTitle(stringResource(R.string.settings_connection_title)) }
                item {
                    ChoiceRow(stringResource(R.string.settings_connection_streaming), accountPreferences.streaming, StreamingPolicy.entries, activeSession == null) {
                        updateAccount(accountPreferences.copy(streaming = it))
                    }
                }
                item {
                    SwitchRow(stringResource(R.string.settings_connection_pause_in_background), preferences.pauseStreamingInBackground) {
                        scope.launch { store.setPauseStreamingInBackground(it) }
                    }
                }
                item {
                    SwitchRow(stringResource(R.string.settings_connection_keep_refresh_position), preferences.keepPositionOnPullRefresh) {
                        scope.launch { store.setKeepPositionOnPullRefresh(it) }
                    }
                }

            }
            if (page == SettingsPage.Notifications) {
                item { SectionTitle(stringResource(R.string.settings_notifications_receive_title)) }
                item {
                    androidx.compose.material3.ListItem(
                        headlineContent = { Text(stringResource(R.string.settings_connection_streaming)) },
                        supportingContent = {
                            Column {
                                Text(
                                    activeSession?.let { "@${it.username} · ${accountPreferences.streaming.displayLabel()}" }
                                        ?: stringResource(R.string.settings_notifications_no_active_account),
                                )
                                Text(stringResource(R.string.settings_notifications_streaming_description))
                            }
                        },
                        trailingContent = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null) },
                        modifier = Modifier.clickable { onPage(SettingsPage.Connection) }.testTag("notification_streaming_link"),
                    )
                }
                if (pushSettings != null) item { PushNotificationSettings(pushSettings, sessions) }
                item {
                    SwitchRow(stringResource(R.string.settings_notifications_polling), preferences.simpleNotificationsEnabled) {
                        scope.launch { store.setSimpleNotificationsEnabled(it) }
                    }
                }
                item {
                    Text(
                        stringResource(R.string.settings_notifications_polling_description),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (preferences.simpleNotificationSetupFailed) {
                    item {
                        Text(
                            stringResource(R.string.settings_notifications_polling_error),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                item { SectionTitle(stringResource(R.string.settings_notifications_android_title)) }
                item {
                    SwitchRow(stringResource(R.string.settings_notifications_foreground), preferences.foregroundNotificationsEnabled) {
                        scope.launch { store.setForegroundNotificationsEnabled(it) }
                    }
                }
                item {
                    Text(
                        stringResource(R.string.settings_notifications_foreground_description),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (page == SettingsPage.Composer) {
                item { SectionTitle(stringResource(R.string.settings_composer_title)) }
                activeSession?.let { session ->
                    item {
                        Text(
                            "@${session.username} · ${session.instanceUrl}",
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item {
                    key(activeSession?.sessionId) {
                        ChoiceRow(stringResource(R.string.settings_composer_visibility), postingState?.visibility ?: savedVisibility ?: accountPreferences.defaultVisibility,
                            PostVisibility.entries.filterNot { it == PostVisibility.Direct }, postingState == null || postingState.saving) {
                            posting?.setVisibility(it)
                        }
                    }
                    if (postingState?.saving == true) Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.status_saving), style = MaterialTheme.typography.bodySmall)
                    }
                    postingState?.error?.let { Text(it.resolve(), Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
                item {
                    SwitchRow(stringResource(R.string.settings_composer_alt_reminder), preferences.altTextReminder) {
                        scope.launch { store.setAltTextReminder(it) }
                    }
                }
                item {
                    SwitchRow(stringResource(R.string.settings_composer_default_sensitive), accountPreferences.defaultSensitive, disabled = activeSession == null) { enabled ->
                        activeSession?.let { session -> scope.launch { store.setDefaultSensitive(session.sessionId, enabled) } }
                    }
                }
                item { Text(stringResource(R.string.settings_composer_button_order), modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) }
                reorderActionItems(
                    state = composerOrder, reorderableState = reorderableState,
                    label = { it.label() }, icon = { it.settingsIcon() },
                    leading = { action ->
                        Checkbox(
                            checked = action !in preferences.hiddenComposerActions,
                            onCheckedChange = { visible ->
                                val hidden = preferences.hiddenComposerActions.toMutableSet().apply {
                                    if (visible) remove(action) else add(action)
                                }
                                scope.launch { store.setHiddenComposerActions(hidden) }
                            },
                        )
                    },
                )
                item {
                    SwitchRow(stringResource(R.string.settings_open_links_in_app), preferences.openLinksInApp) {
                        scope.launch { store.setOpenLinksInApp(it) }
                    }
                }
            }
            if (page == SettingsPage.Accounts) {
                item { SectionTitle(stringResource(R.string.settings_accounts_title)) }
                item { Text(stringResource(R.string.settings_accounts_order_description),
                    Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant) }
                accountOrderError?.let { message -> item {
                    Text(message, Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.error)
                } }
                if (pushSettings != null) item {
                    val error by pushSettings.error.collectAsStateWithLifecycle()
                    error?.let { Text(stringResource(it), Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.error) }
                }
                dragAndDropItems(
                    state = accountOrder,
                    reorderableState = reorderableState,
                    label = { it.displayName.ifBlank { it.username } },
                    rowModifier = { Modifier.testTag("registered_account_${it.sessionId}").padding(vertical = 10.dp) },
                    cardStyle = true,
                    isHighlighted = { it.sessionId == activeSession?.sessionId },
                ) { session ->
                    RegisteredAccountRow(
                        session,
                        active = session.sessionId == activeSession?.sessionId,
                        avatarShape = preferences.timelineDisplay.avatarIconShape.toShape(),
                    )
                }
                item {
                    FilledTonalButton(
                        onClick = onAddAccount,
                        shapes = ButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(12.dp)),
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp)
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.login_add_account))
                    }
                }
                item {
                    val busy = pushSettings?.busy?.collectAsStateWithLifecycle()?.value ?: false
                    io.github.ponpokoo.mastodonclient.feature.common.AccountRemovalButton(
                        activeSession,
                        onLogout,
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp),
                        enabled = !busy,
                    )
                }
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

@Composable
private fun SectionTitle(text: String) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleSmall,
        )
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    description: String? = null,
    disabled: Boolean = false,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(enabled = !disabled) { onCheckedChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label)
            description?.let {
                Text(it, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = !disabled)
    }
}

@Composable
private fun <T> ChoiceRow(
    label: String,
    selected: T,
    choices: List<T>,
    disabled: Boolean = false,
    choiceLabel: @Composable (T) -> String = { it.displayLabel() },
    onSelected: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxWidth().clickable(enabled = !disabled) { expanded = true }
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Text(label)
        Text(
            choiceLabel(selected),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AppDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            choices.forEachIndexed { index, choice ->
                if (index > 0) AppMenuDivider()
                AppDropdownMenuItem(
                    label = choiceLabel(choice),
                    onClick = { expanded = false; onSelected(choice) },
                    isSelected = choice == selected,
                    trailingIcon = {
                        Box(Modifier.size(22.dp)) {
                            if (choice == selected) Icon(Icons.Outlined.Check, contentDescription = null)
                        }
                    },
                )
            }
        }
    }
}

private fun <T> List<T>.move(from: Int, to: Int): List<T> = toMutableList().apply {
    add(to, removeAt(from))
}

@Composable
private fun StatusAction.label() = when (this) {
    StatusAction.Reply -> stringResource(R.string.settings_timeline_action_reply)
    StatusAction.Boost -> stringResource(R.string.settings_timeline_action_boost)
    StatusAction.Favourite -> stringResource(R.string.settings_timeline_action_favourite)
    StatusAction.Reaction -> stringResource(R.string.settings_timeline_action_reaction)
    StatusAction.Bookmark -> stringResource(R.string.settings_timeline_action_bookmark)
    StatusAction.Share -> stringResource(R.string.settings_timeline_action_share)
}

@Composable
private fun ComposerAction.label() = when (this) {
    ComposerAction.Media -> stringResource(R.string.settings_composer_action_media)
    ComposerAction.Poll -> stringResource(R.string.settings_composer_action_poll)
    ComposerAction.Emoji -> stringResource(R.string.settings_composer_action_emoji)
    ComposerAction.ContentWarning -> stringResource(R.string.settings_composer_action_content_warning)
    ComposerAction.Mention -> stringResource(R.string.settings_composer_action_mention)
    ComposerAction.Language -> stringResource(R.string.settings_composer_action_language)
    ComposerAction.Hashtag -> stringResource(R.string.settings_composer_action_hashtag)
    ComposerAction.SaveDraft -> stringResource(R.string.settings_composer_action_save_draft)
    ComposerAction.DeleteDraft -> stringResource(R.string.settings_composer_action_clear_body)
}

@Composable
private fun Any?.displayLabel(): String = when (this) {
    FontSizePreset.Small -> stringResource(R.string.settings_size_small)
    FontSizePreset.Standard -> stringResource(R.string.settings_size_standard)
    FontSizePreset.Large -> stringResource(R.string.settings_size_large)
    FontSizePreset.ExtraLarge -> stringResource(R.string.settings_size_extra_large)
    LineSpacingPreset.Compact -> stringResource(R.string.settings_timeline_line_spacing_compact)
    LineSpacingPreset.Standard -> stringResource(R.string.settings_timeline_line_spacing_standard)
    LineSpacingPreset.Relaxed -> stringResource(R.string.settings_timeline_line_spacing_relaxed)
    AvatarIconSize.Small -> stringResource(R.string.settings_size_small)
    AvatarIconSize.Standard -> stringResource(R.string.settings_size_standard)
    AvatarIconSize.Large -> stringResource(R.string.settings_size_large)
    AvatarIconShape.Circle -> stringResource(R.string.settings_timeline_avatar_shape_circle)
    AvatarIconShape.Square -> stringResource(R.string.settings_timeline_avatar_shape_square)
    ActionIconSize.Small -> stringResource(R.string.settings_size_small)
    ActionIconSize.Standard -> stringResource(R.string.settings_size_standard)
    ActionIconSize.Large -> stringResource(R.string.settings_size_large)
    ThumbnailSize.Compact -> stringResource(R.string.settings_size_small)
    ThumbnailSize.Standard -> stringResource(R.string.settings_size_standard)
    AutoplayPolicy.Always -> stringResource(R.string.settings_media_autoplay_always)
    AutoplayPolicy.WifiOnly -> stringResource(R.string.settings_media_autoplay_wifi_only)
    AutoplayPolicy.Never -> stringResource(R.string.settings_media_autoplay_never)
    MediaDisplay.Default -> stringResource(R.string.settings_media_visibility_default)
    MediaDisplay.ShowAll -> stringResource(R.string.settings_media_visibility_show_all)
    MediaDisplay.HideAll -> stringResource(R.string.settings_media_visibility_hide_all)
    StreamingPolicy.On -> stringResource(R.string.settings_connection_streaming_on)
    StreamingPolicy.WifiOnly -> stringResource(R.string.settings_connection_streaming_wifi_only)
    StreamingPolicy.Off -> stringResource(R.string.settings_connection_streaming_off)
    ThemeMode.Light -> stringResource(R.string.settings_appearance_theme_light)
    ThemeMode.Dark -> stringResource(R.string.settings_appearance_theme_dark)
    ThemeMode.System -> stringResource(R.string.settings_appearance_theme_system)
    BottomTabBarStyle.Floating -> stringResource(R.string.settings_appearance_bottom_bar_floating)
    BottomTabBarStyle.FullWidth -> stringResource(R.string.settings_appearance_bottom_bar_full_width)
    BottomTabBarStyle.LiquidGlass -> stringResource(R.string.settings_appearance_bottom_bar_liquid_glass)
    PostVisibility.Public -> stringResource(R.string.post_visibility_public)
    PostVisibility.Unlisted -> stringResource(R.string.post_visibility_unlisted)
    PostVisibility.FollowersOnly -> stringResource(R.string.post_visibility_followers_only)
    PostVisibility.Direct -> stringResource(R.string.post_visibility_direct)
    else -> toString()
}

@Composable
private fun BottomTabBarPreview(style: BottomTabBarStyle) {
    val hazeState = rememberBottomTabBarHazeState(style)
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
        Text(
            stringResource(R.string.settings_preview_title),
            modifier = Modifier.padding(bottom = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(
            Modifier.fillMaxWidth()
                .testTag("bottom_tab_bar_preview")
                .clearAndSetSemantics {}
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(top = 16.dp),
        ) {
            if (hazeState != null) {
                Canvas(Modifier.matchParentSize().glassBackdrop(hazeState)) {
                    drawRect(colors.surfaceContainerHighest)
                    drawCircle(colors.primary, size.minDimension * 0.48f, Offset(size.width * 0.25f, size.height * 0.3f))
                    drawCircle(colors.tertiary, size.minDimension * 0.58f, Offset(size.width * 0.7f, size.height * 0.8f))
                }
            }
            MainTabBar(style = style, selected = MainDestination.Home, hazeState = hazeState)
        }
    }
}

@Composable
internal fun TimelineDisplayPreview(preferences: AppPreferences) {
    Text(stringResource(R.string.settings_preview_title), modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
    CompositionLocalProvider(
        LocalFavouriteListOpener provides null,
        LocalReactionListOpener provides null,
        io.github.ponpokoo.mastodonclient.feature.common.LocalServerCapabilities provides
            io.github.ponpokoo.mastodonclient.domain.model.ServerCapabilities(
                reactionApi = io.github.ponpokoo.mastodonclient.domain.model.EmojiReactionApi.Fedibird),
    ) {
        StatusCard(
            status = previewStatus(
                stringResource(R.string.app_name),
                stringResource(R.string.settings_timeline_preview_body),
            ),
            collapseLongContent = false,
            onStatusClick = null,
            onUnavailableAction = {},
            preferences = preferences.toStatusDisplayPreferences(),
            authorAvatarResource = R.drawable.nagisa_launcher_art,
        )
    }
}

private fun previewStatus(appName: String, body: String) = TimelineStatus(
    timelineId = "settings-preview",
    statusId = "settings-preview",
    createdAt = "2026-09-09T00:00:00Z",
    author = StatusAuthor("preview", appName, "preview@example.social", ""),
    boostedBy = null,
    contentHtml = "<p>${android.text.TextUtils.htmlEncode(body)}</p>",
    spoilerText = "",
    sensitive = false,
    visibility = "public",
    url = null,
    repliesCount = 2,
    boostsCount = 3,
    favouritesCount = 5,
    reactions = listOf(io.github.ponpokoo.mastodonclient.domain.model.EmojiReaction(
        name = "👍", count = 2, reactedByMe = false, imageUrl = null, accountIds = emptySet(),
    )),
    mediaAttachments = emptyList(),
)
