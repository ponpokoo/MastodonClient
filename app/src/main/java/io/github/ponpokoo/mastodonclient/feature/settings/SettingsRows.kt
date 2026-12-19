package io.github.ponpokoo.mastodonclient.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.ActionIconSize
import io.github.ponpokoo.mastodonclient.core.preferences.AutoplayPolicy
import io.github.ponpokoo.mastodonclient.core.preferences.AvatarIconShape
import io.github.ponpokoo.mastodonclient.core.preferences.AvatarIconSize
import io.github.ponpokoo.mastodonclient.core.preferences.BottomTabBarStyle
import io.github.ponpokoo.mastodonclient.core.preferences.FontSizePreset
import io.github.ponpokoo.mastodonclient.core.preferences.LineSpacingPreset
import io.github.ponpokoo.mastodonclient.core.preferences.PostVisibility
import io.github.ponpokoo.mastodonclient.core.preferences.StreamingPolicy
import io.github.ponpokoo.mastodonclient.core.preferences.ThemeMode
import io.github.ponpokoo.mastodonclient.core.preferences.ThumbnailSize
import io.github.ponpokoo.mastodonclient.domain.model.MediaDisplay
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenu
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenuItem
import io.github.ponpokoo.mastodonclient.feature.common.AppMenuDivider

@Composable
internal fun SectionTitle(text: String) {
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
internal fun SwitchRow(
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
internal fun <T> ChoiceRow(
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

@Composable
internal fun Any?.displayLabel(): String = when (this) {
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
