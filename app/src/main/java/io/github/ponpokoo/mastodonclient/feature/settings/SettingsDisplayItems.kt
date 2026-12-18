package io.github.ponpokoo.mastodonclient.feature.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.feature.status.LocalFavouriteListOpener
import io.github.ponpokoo.mastodonclient.feature.status.LocalReactionListOpener
import io.github.ponpokoo.mastodonclient.feature.status.LocalStatusTranslation
import io.github.ponpokoo.mastodonclient.feature.status.StatusCard
import io.github.ponpokoo.mastodonclient.feature.status.toStatusDisplayPreferences
import io.github.ponpokoo.mastodonclient.feature.status.translationLanguageName
import io.github.ponpokoo.mastodonclient.feature.status.translationLocale
import io.github.ponpokoo.mastodonclient.feature.timeline.MainDestination
import io.github.ponpokoo.mastodonclient.feature.timeline.MainTabBar
import io.github.ponpokoo.mastodonclient.feature.timeline.rememberBottomTabBarHazeState
import io.github.ponpokoo.mastodonclient.ui.theme.glassBackdrop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableLazyListState

internal fun LazyListScope.appearanceItems(
    preferences: AppPreferences,
    store: UserPreferencesStore,
    scope: CoroutineScope,
) {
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

internal fun LazyListScope.timelineItems(
    preferences: AppPreferences,
    store: UserPreferencesStore,
    scope: CoroutineScope,
    updateDisplay: (TimelineDisplayPreferences) -> Job,
    statusOrder: DragAndDropListState<StatusAction, StatusAction>,
    reorderableState: ReorderableLazyListState,
    fabResetMessageRes: () -> Int?,
    onFabResetMessage: (Int) -> Unit,
) {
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
                        onFabResetMessage(R.string.settings_timeline_post_button_reset)
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        android.util.Log.w("ComposeFab", "Could not reset FAB position")
                        onFabResetMessage(R.string.settings_timeline_post_button_reset_failed)
                    }
                }
            },
            modifier = Modifier.padding(horizontal = 12.dp),
        ) { Text(stringResource(R.string.settings_timeline_reset_post_button)) }
        fabResetMessageRes()?.let { Text(stringResource(it), modifier = Modifier.padding(horizontal = 20.dp)) }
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
