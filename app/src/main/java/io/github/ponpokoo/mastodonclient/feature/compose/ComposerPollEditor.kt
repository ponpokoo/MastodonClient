package io.github.ponpokoo.mastodonclient.feature.compose

import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.domain.model.pollCharacterCount
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownChevron
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenu
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenuItem
import io.github.ponpokoo.mastodonclient.feature.common.AppMenuDivider
import io.github.ponpokoo.mastodonclient.feature.status.pollDurationLabel

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ComposerPollEditor(state: ComposePostUiState, viewModel: ComposePostViewModel) {
    val limits = state.configuration.polls
    val enabled = !state.isLoading && !state.isPosting && !state.isSavingDraft
    var durationMenu by remember { mutableStateOf(false) }
    LaunchedEffect(enabled) {
        if (!enabled) durationMenu = false
    }
    val durationMenuExpanded = durationMenu && enabled
    val durations = remember(limits) {
        (listOf(300L, 1_800L, 3_600L, 21_600L, 86_400L, 259_200L, 604_800L) +
            listOf(limits.minExpiration, limits.maxExpiration))
            .filter { it in limits.minExpiration..limits.maxExpiration }.distinct().sorted()
    }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).testTag("compose_poll"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_composer_action_poll), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.compose_poll_options_count, state.pollOptions.size, limits.maxOptions),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            state.pollOptions.forEachIndexed { index, option ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    PollOptionInput(
                        value = option,
                        onValueChange = { viewModel.setPollOption(index, it) },
                        index = index,
                        maxCharacters = limits.maxCharactersPerOption,
                        enabled = enabled,
                        modifier = Modifier.weight(1f).testTag("compose_poll_option_$index"),
                    )
                    IconButton(
                        onClick = { viewModel.removePollOption(index) },
                        enabled = enabled && state.pollOptions.size > 2,
                        modifier = Modifier.size(48.dp).testTag("compose_poll_remove_$index"),
                    ) { Icon(Icons.Outlined.Close, stringResource(R.string.compose_poll_remove_option, index + 1)) }
                }
            }
            FilledTonalButton(
                onClick = viewModel::addPollOption,
                enabled = enabled && state.pollOptions.size < limits.maxOptions,
                shapes = ButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(10.dp)),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(stringResource(R.string.compose_poll_add_option))
            }
            Box {
                Button(
                    onClick = { durationMenu = true },
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("compose_poll_duration"),
                    shapes = ButtonDefaults.shapes(shape = RoundedCornerShape(14.dp), pressedShape = RoundedCornerShape(10.dp)),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (enabled) {
                            MaterialTheme.colorScheme.outlineVariant
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
                        },
                    ),
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 0.dp,
                        pressedElevation = 0.dp,
                        focusedElevation = 0.dp,
                        hoveredElevation = 0.dp,
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(stringResource(R.string.compose_poll_duration), Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        pollDurationLabel(state.pollExpiresInSeconds, limits.maxExpiration),
                        color = if (enabled) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                    )
                    Spacer(Modifier.width(4.dp))
                    AppDropdownChevron(
                        expanded = durationMenuExpanded,
                        size = 20.dp,
                    )
                }
                AppDropdownMenu(
                    expanded = durationMenuExpanded,
                    onDismissRequest = { durationMenu = false },
                ) {
                    durations.forEachIndexed { index, seconds ->
                        if (index > 0) AppMenuDivider()
                        AppDropdownMenuItem(
                            label = pollDurationLabel(seconds, limits.maxExpiration),
                            isSelected = seconds == state.pollExpiresInSeconds,
                            onClick = {
                                viewModel.setPollDuration(seconds)
                                durationMenu = false
                            },
                        )
                    }
                }
            }
            Text(
                stringResource(
                    R.string.compose_poll_duration_range,
                    pollDurationLabel(limits.minExpiration),
                    pollDurationLabel(limits.maxExpiration, limits.maxExpiration),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = if (state.pollExpiresInSeconds !in limits.minExpiration..limits.maxExpiration)
                    MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!limits.confirmed) Text(
                stringResource(R.string.compose_poll_default_limits),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PollSettingRow(stringResource(R.string.compose_poll_allow_multiple), state.pollMultiple, enabled, viewModel::setPollMultiple)
            PollSettingRow(stringResource(R.string.compose_poll_hide_results), state.pollHideTotals, enabled, viewModel::setPollHideTotals)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = viewModel::disablePoll, enabled = enabled) { Text(stringResource(R.string.compose_remove_poll)) }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun PollOptionInput(
    value: String,
    onValueChange: (String) -> Unit,
    index: Int,
    maxCharacters: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val count = value.trim().pollCharacterCount()
    val isError = count > maxCharacters
    val optionLabel = stringResource(R.string.compose_poll_option_label, index + 1)
    val errorLabel = pluralStringResource(R.plurals.compose_poll_max_characters, maxCharacters, maxCharacters)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.padding(top = 6.dp).heightIn(min = 40.dp).semantics {
            contentDescription = optionLabel
            if (isError) error(errorLabel)
        },
        enabled = enabled,
        singleLine = true,
        interactionSource = interaction,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color =
            if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { editor ->
            OutlinedTextFieldDefaults.DecorationBox(
                value = value,
                innerTextField = editor,
                enabled = enabled,
                singleLine = true,
                visualTransformation = VisualTransformation.None,
                interactionSource = interaction,
                isError = isError,
                label = { Text(optionLabel, style = MaterialTheme.typography.bodySmall) },
                suffix = {
                    Text("$count / $maxCharacters", style = MaterialTheme.typography.labelSmall,
                        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                container = {
                    OutlinedTextFieldDefaults.Container(
                        enabled = enabled,
                        isError = isError,
                        interactionSource = interaction,
                        shape = RoundedCornerShape(12.dp),
                    )
                },
            )
        },
    )
}

@Composable
private fun PollSettingRow(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}
