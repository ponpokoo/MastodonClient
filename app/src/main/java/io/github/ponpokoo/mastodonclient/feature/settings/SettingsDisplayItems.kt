package io.github.ponpokoo.mastodonclient.feature.settings

import android.text.TextUtils
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.ActionIconSize
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.AvatarIconShape
import io.github.ponpokoo.mastodonclient.core.preferences.AvatarIconSize
import io.github.ponpokoo.mastodonclient.core.preferences.BottomTabBarStyle
import io.github.ponpokoo.mastodonclient.core.preferences.FontSizePreset
import io.github.ponpokoo.mastodonclient.core.preferences.LineSpacingPreset
import io.github.ponpokoo.mastodonclient.core.preferences.StatusAction
import io.github.ponpokoo.mastodonclient.core.preferences.ThemeMode
import io.github.ponpokoo.mastodonclient.core.preferences.ThumbnailSize
import io.github.ponpokoo.mastodonclient.core.preferences.TimelineDisplayPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.EmojiReaction
import io.github.ponpokoo.mastodonclient.domain.model.EmojiReactionApi
import io.github.ponpokoo.mastodonclient.domain.model.ServerCapabilities
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.feature.common.LocalServerCapabilities
import io.github.ponpokoo.mastodonclient.feature.status.LocalFavouriteListOpener
import io.github.ponpokoo.mastodonclient.feature.status.LocalReactionListOpener
import io.github.ponpokoo.mastodonclient.feature.status.StatusCard
import io.github.ponpokoo.mastodonclient.feature.status.toStatusDisplayPreferences
import io.github.ponpokoo.mastodonclient.feature.timeline.MainDestination
import io.github.ponpokoo.mastodonclient.feature.timeline.MainTabBar
import io.github.ponpokoo.mastodonclient.feature.timeline.rememberBottomTabBarHazeState
import io.github.ponpokoo.mastodonclient.ui.theme.glassBackdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableLazyListState

internal fun LazyListScope.appearanceItems(
    preferences: AppPreferences,
    store: UserPreferencesStore,
    scope: CoroutineScope,
    onNotice: (Int) -> Unit,
) {
    item {
        SettingsGroupCard {
            ChoiceRow(
                label = stringResource(R.string.settings_appearance_theme),
                selected = preferences.themeMode,
                choices = ThemeMode.entries,
            ) {
                scope.launch { store.setThemeMode(it) }
            }
            SettingsGroupDivider()
            ChoiceRow(
                label = stringResource(R.string.settings_appearance_bottom_bar),
                selected = preferences.bottomTabBarStyle,
                choices = BottomTabBarStyle.entries,
            ) {
                scope.launch { store.setBottomTabBarStyle(it) }
            }
        }
    }
    item {
        SettingsSectionHeader(stringResource(R.string.settings_preview_title))
        BottomTabBarPreview(preferences.bottomTabBarStyle)
    }
    item {
        SettingsSectionHeader(stringResource(R.string.settings_appearance_post_button_section))
        SettingsGroupCard {
            SettingsActionRow(
                title = stringResource(R.string.settings_timeline_reset_post_button),
                onClick = {
                    scope.launch {
                        try {
                            store.resetFabPosition()
                            onNotice(R.string.settings_timeline_post_button_reset)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            Log.w("ComposeFab", "Could not reset FAB position")
                            onNotice(R.string.settings_timeline_post_button_reset_failed)
                        }
                    }
                },
            )
        }
    }
}

internal fun LazyListScope.timelineItems(
    preferences: AppPreferences,
    updateDisplay: (TimelineDisplayPreferences) -> Job,
    statusOrder: DragAndDropListState<StatusAction, StatusAction>,
    reorderableState: ReorderableLazyListState,
    onNotice: (Int) -> Unit,
) {
    item {
        TimelineDisplayPreview(preferences)
        Spacer(Modifier.height(6.dp))
    }
    item {
        SettingsSectionHeader(stringResource(R.string.settings_timeline_text_icons_section))
        SettingsGroupCard {
            ChoiceRow(
                label = stringResource(R.string.settings_timeline_font_size),
                selected = preferences.timelineDisplay.fontSize,
                choices = FontSizePreset.entries,
            ) {
                updateDisplay(preferences.timelineDisplay.copy(fontSize = it))
            }
            SettingsGroupDivider()
            ChoiceRow(
                label = stringResource(R.string.settings_timeline_line_spacing),
                selected = preferences.timelineDisplay.lineSpacing,
                choices = LineSpacingPreset.entries,
            ) {
                updateDisplay(preferences.timelineDisplay.copy(lineSpacing = it))
            }
            SettingsGroupDivider()
            ChoiceRow(
                label = stringResource(R.string.settings_timeline_avatar_size),
                selected = preferences.timelineDisplay.avatarIconSize,
                choices = AvatarIconSize.entries,
            ) {
                updateDisplay(preferences.timelineDisplay.copy(avatarIconSize = it))
            }
            SettingsGroupDivider()
            ChoiceRow(
                label = stringResource(R.string.settings_timeline_avatar_shape),
                selected = preferences.timelineDisplay.avatarIconShape,
                choices = AvatarIconShape.entries,
            ) {
                updateDisplay(preferences.timelineDisplay.copy(avatarIconShape = it))
            }
            SettingsGroupDivider()
            ChoiceRow(
                label = stringResource(R.string.settings_timeline_action_size),
                selected = preferences.timelineDisplay.actionIconSize,
                choices = ActionIconSize.entries,
            ) {
                updateDisplay(preferences.timelineDisplay.copy(actionIconSize = it))
            }
            SettingsGroupDivider()
            ChoiceRow(
                label = stringResource(R.string.settings_timeline_thumbnail_size),
                selected = preferences.timelineDisplay.thumbnailSize,
                choices = ThumbnailSize.entries,
            ) {
                updateDisplay(preferences.timelineDisplay.copy(thumbnailSize = it))
            }
        }
        Spacer(Modifier.height(6.dp))
    }
    item {
        SettingsSectionHeader(stringResource(R.string.settings_timeline_reactions_section))
        SettingsGroupCard {
            SwitchRow(
                label = stringResource(R.string.settings_timeline_show_counts),
                checked = preferences.timelineDisplay.showCounts,
            ) {
                updateDisplay(preferences.timelineDisplay.copy(showCounts = it))
            }
            SettingsGroupDivider()
            SwitchRow(
                label = stringResource(R.string.settings_timeline_show_reactions),
                checked = preferences.timelineDisplay.showReactions,
                description = stringResource(R.string.settings_timeline_reactions_supported_servers),
            ) {
                updateDisplay(preferences.timelineDisplay.copy(showReactions = it))
            }
        }
        Spacer(Modifier.height(6.dp))
    }
    item {
        SettingsSectionHeader(stringResource(R.string.settings_timeline_post_actions))
    }
    reorderActionItems(
        state = statusOrder,
        reorderableState = reorderableState,
        label = { it.label() },
        icon = { it.settingsIcon() },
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
        Spacer(Modifier.height(12.dp))
        SettingsGroupCard {
            SettingsActionRow(
                title = stringResource(R.string.settings_timeline_reset_display),
                onClick = {
                    updateDisplay(TimelineDisplayPreferences())
                    onNotice(R.string.settings_timeline_display_reset_done)
                },
            )
        }
    }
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
private fun BottomTabBarPreview(style: BottomTabBarStyle) {
    val hazeState = rememberBottomTabBarHazeState(style)
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .testTag("bottom_tab_bar_preview")
            .clearAndSetSemantics {}
            .clip(MaterialTheme.shapes.medium)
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

@Composable
internal fun TimelineDisplayPreview(preferences: AppPreferences) {
    Column(Modifier.fillMaxWidth()) {
        SettingsSectionHeader(stringResource(R.string.settings_preview_title))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        ) {
            CompositionLocalProvider(
                LocalFavouriteListOpener provides null,
                LocalReactionListOpener provides null,
                LocalServerCapabilities provides ServerCapabilities(reactionApi = EmojiReactionApi.Fedibird),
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
    }
}

private fun previewStatus(appName: String, body: String) = TimelineStatus(
    timelineId = "settings-preview",
    statusId = "settings-preview",
    createdAt = "2026-09-09T00:00:00Z",
    author = StatusAuthor("preview", appName, "preview@example.social", ""),
    boostedBy = null,
    contentHtml = "<p>${TextUtils.htmlEncode(body)}</p>",
    spoilerText = "",
    sensitive = false,
    visibility = "public",
    url = null,
    repliesCount = 2,
    boostsCount = 3,
    favouritesCount = 5,
    reactions = listOf(
        EmojiReaction(
            name = "👍",
            count = 2,
            reactedByMe = false,
            imageUrl = null,
            accountIds = emptySet(),
        ),
    ),
    mediaAttachments = emptyList(),
)
