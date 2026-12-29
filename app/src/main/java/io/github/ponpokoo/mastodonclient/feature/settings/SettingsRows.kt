package io.github.ponpokoo.mastodonclient.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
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
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.MediaDisplay
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownChevron
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenu
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenuItem
import io.github.ponpokoo.mastodonclient.feature.common.AppLoadingIndicator
import io.github.ponpokoo.mastodonclient.feature.common.AppMenuDivider
import io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel
import io.github.ponpokoo.mastodonclient.ui.theme.AppCardBorderWidth
import io.github.ponpokoo.mastodonclient.ui.theme.appCardBorder

@Composable
internal fun SettingsSectionHeader(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier = modifier.padding(start = 4.dp, top = 8.dp, end = 4.dp, bottom = 6.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.titleSmall,
    )
}

@Composable
internal fun SettingsGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
internal fun SettingsGroupDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(horizontal = 16.dp),
        thickness = AppCardBorderWidth,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
    )
}

internal fun settingsSegmentedCardShape(index: Int, count: Int): Shape = when {
    count <= 1 -> RoundedCornerShape(16.dp)
    index == 0 -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
    index == count - 1 -> RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
    else -> RectangleShape
}

@Composable
internal fun SettingsAccountScopeCard(
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = appCardBorder(alpha = 0.85f),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            header()
            HorizontalDivider(
                thickness = AppCardBorderWidth,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f),
            )
            content()
        }
    }
}

@Composable
internal fun SettingsAccountScopeCard(
    session: AccountSession?,
    modifier: Modifier = Modifier,
    avatarShape: Shape = CircleShape,
    content: @Composable ColumnScope.() -> Unit,
) {
    SettingsAccountScopeCard(
        header = {
            SettingsTargetAccountBanner(
                session = session,
                avatarShape = avatarShape,
                inScopeCard = true,
            )
        },
        modifier = modifier,
        content = content,
    )
}

@Composable
internal fun SettingsScopeSectionDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = AppCardBorderWidth,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f),
    )
}

@Composable
internal fun SettingsInCardSubheader(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier = modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 2.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelLarge,
    )
}

@Composable
internal fun SettingsTargetAccountBanner(
    session: AccountSession?,
    modifier: Modifier = Modifier,
    avatarShape: Shape = CircleShape,
    inScopeCard: Boolean = false,
) {
    Surface(
        modifier = modifier.fillMaxWidth().testTag("settings_target_account_banner"),
        shape = if (inScopeCard) RectangleShape else MaterialTheme.shapes.medium,
        color = if (inScopeCard) {
            MaterialTheme.colorScheme.surfaceContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
    ) {
        if (session == null) {
            Text(
                text = stringResource(R.string.settings_notifications_no_active_account),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (inScopeCard) 16.dp else 14.dp, vertical = if (inScopeCard) 12.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = accountAvatarModel(session),
                    contentDescription = null,
                    modifier = Modifier.size(36.dp).clip(avatarShape)
                        .background(MaterialTheme.colorScheme.surface),
                    contentScale = ContentScale.Crop,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_target_account_caption),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = session.displayName.ifBlank { session.username },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "@${session.username} · ${session.instanceUrl.removePrefix("https://")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsNavigationRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun SettingsExternalLinkRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
            contentDescription = stringResource(R.string.action_open_site),
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun SettingsActionRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    loading: Boolean = false,
) {
    val textColor = when {
        !enabled || loading -> MaterialTheme.colorScheme.onSurfaceVariant
        destructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable(enabled = enabled && !loading, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            AppLoadingIndicator(size = 20.dp, strokeWidth = 2.dp, wavelength = 8.dp)
            Spacer(Modifier.width(12.dp))
        } else if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = textColor,
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = textColor,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun SettingsInfoRow(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = subtitle,
            modifier = Modifier.padding(top = 2.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun SwitchRow(
    label: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    description: String? = null,
    errorText: String? = null,
    disabled: Boolean = false,
    switchModifier: Modifier = Modifier,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = !disabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            description?.let {
                Text(
                    text = it,
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            errorText?.let {
                Text(
                    text = it,
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = !disabled,
            modifier = switchModifier,
        )
    }
}

@Composable
internal fun <T> ChoiceRow(
    label: String,
    selected: T,
    choices: List<T>,
    modifier: Modifier = Modifier,
    disabled: Boolean = false,
    description: String? = null,
    choiceLabel: @Composable (T) -> String = { it.displayLabel() },
    onSelected: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(enabled = !disabled) { expanded = true }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = choiceLabel(selected),
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (disabled) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                )
                description?.let {
                    Text(
                        text = it,
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            AppDropdownChevron(
                expanded = expanded,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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
