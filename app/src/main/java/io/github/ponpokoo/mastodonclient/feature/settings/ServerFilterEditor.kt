package io.github.ponpokoo.mastodonclient.feature.settings

import io.github.ponpokoo.mastodonclient.feature.common.resolve
import io.github.ponpokoo.mastodonclient.feature.common.UiMessage
import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.domain.model.*
import io.github.ponpokoo.mastodonclient.feature.common.AppDropdownMenuItem
import io.github.ponpokoo.mastodonclient.feature.common.AppMenuDefaults
import io.github.ponpokoo.mastodonclient.feature.common.AppMenuDivider
import io.github.ponpokoo.mastodonclient.feature.common.currentDisplayLocale
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

internal val filterContexts = linkedMapOf("home" to R.string.settings_filter_context_home,
    "notifications" to R.string.settings_filter_context_notifications,
    "public" to R.string.settings_filter_context_public,
    "thread" to R.string.settings_filter_context_thread,
    "account" to R.string.navigation_profile,)

@Composable
internal fun formatFilterExpiry(expiresAt: String?): String {
    if (expiresAt == null) return stringResource(R.string.settings_filter_no_expiry)
    val pattern = stringResource(R.string.settings_filter_expiry_date_pattern)
    val displayLocale = currentDisplayLocale()
    return try {
        DateTimeFormatter.ofPattern(pattern, displayLocale)
            .withZone(ZoneId.systemDefault()).format(Instant.parse(expiresAt))
    } catch (_: DateTimeParseException) {
        expiresAt
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun ServerFilterEditor(
    editor: FilterEditorState, busy: Boolean, error: UiMessage?, onChange: (FilterEdit) -> Unit,
    onSave: () -> Unit, onDismiss: () -> Unit,
) {
    val edit = editor.edit
    val enabled = !busy && !editor.awaitingConfirmation
    val canSave = enabled && edit.title.isNotBlank() && edit.context.isNotEmpty() && edit.keywords.none { it.keyword.isBlank() }
    val keyboard = LocalSoftwareKeyboardController.current
    val keywordFocus = remember(edit.keywords.size) { List(edit.keywords.size) { FocusRequester() } }
    var focusNewKeyword by remember { mutableStateOf<Int?>(null) }
    val fieldShape = RoundedCornerShape(14.dp)
    val pillShapes = ButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(10.dp))
    LaunchedEffect(edit.keywords.size, focusNewKeyword) {
        focusNewKeyword?.takeIf { it in keywordFocus.indices }?.let {
            keywordFocus[it].requestFocus()
            keyboard?.show()
            focusNewKeyword = null
        }
    }
    BackHandler { if (!busy) onDismiss() }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(if (editor.original == null) stringResource(R.string.settings_filter_add_title) else stringResource(R.string.settings_filter_edit_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { IconButton(onClick = onDismiss, enabled = !busy) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back)) } },
            actions = {
                Button(
                    onClick = onSave,
                    enabled = canSave,
                    shapes = pillShapes,
                    modifier = Modifier.padding(end = 8.dp).sizeIn(minWidth = 88.dp, minHeight = 48.dp).testTag("filter_save"),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    if (busy) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        if (busy) stringResource(R.string.status_saving) else if (editor.original == null) stringResource(R.string.action_add) else stringResource(R.string.action_save),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            },
        )
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp).testTag("filter_editor"),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            if (editor.awaitingConfirmation) Text(stringResource(R.string.settings_filter_creation_unconfirmed), style = MaterialTheme.typography.bodyMedium)
            error?.let { Text(it.resolve(), color = MaterialTheme.colorScheme.error) }
            OutlinedTextField(
                value = edit.title, onValueChange = { onChange(edit.copy(title = it)) },
                modifier = Modifier.fillMaxWidth().testTag("filter_title"), label = { Text(stringResource(R.string.settings_filter_name)) },
                singleLine = true, enabled = enabled, shape = fieldShape,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterSectionTitle(stringResource(R.string.settings_filter_keywords))
                edit.keywords.forEachIndexed { index, keyword ->
                    val keywordLabel = stringResource(R.string.settings_filter_keyword_label, index + 1)
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = keyword.keyword,
                                onValueChange = { text -> onChange(edit.copy(keywords = edit.keywords.mapIndexed { i, old -> if (i == index) old.copy(keyword = text) else old })) },
                                modifier = Modifier.weight(1f).padding(start = 12.dp).focusRequester(keywordFocus[index])
                                    .testTag("filter_keyword_$index").semantics { contentDescription = keywordLabel },
                                placeholder = { Text(keywordLabel, style = MaterialTheme.typography.bodyMedium) },
                                textStyle = MaterialTheme.typography.bodyMedium,
                                singleLine = true, enabled = enabled, shape = fieldShape,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                            )
                            IconButton(onClick = { onChange(edit.copy(keywords = edit.keywords.filterIndexed { i, _ -> i != index })) }, enabled = enabled) {
                                Icon(Icons.Outlined.Close, stringResource(R.string.settings_filter_remove_keyword, index + 1))
                            }
                        }
                        FilterCheckbox(stringResource(R.string.settings_filter_whole_word), keyword.wholeWord, enabled) { whole ->
                            onChange(edit.copy(keywords = edit.keywords.mapIndexed { i, old -> if (i == index) old.copy(wholeWord = whole) else old }))
                        }
                    }
                }
                FilledTonalButton(
                    onClick = {
                        focusNewKeyword = edit.keywords.size
                        onChange(edit.copy(keywords = edit.keywords + FilterKeyword(keyword = "")))
                    },
                    enabled = enabled,
                    shapes = pillShapes,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_filter_add_keyword))
                }
            }
            Column {
                FilterSectionTitle(stringResource(R.string.settings_filter_context))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    filterContexts.forEach { (value, labelRes) ->
                        val label = stringResource(labelRes)
                        FilterCheckbox(label, value in edit.context, enabled, Modifier.widthIn(min = 148.dp)) { selected ->
                            onChange(edit.copy(context = if (selected) edit.context + value else edit.context - value))
                        }
                    }
                }
            }
            Column {
                FilterSectionTitle(stringResource(R.string.settings_filter_matched_posts))
                FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (listOf("warn" to stringResource(R.string.settings_composer_action_content_warning), "hide" to stringResource(R.string.settings_filter_action_hide)) + if (editor.original?.action == "blur") listOf("blur" to stringResource(R.string.filter_warning_hide_media)) else emptyList()).forEach { (value, label) ->
                        Row(
                            Modifier.heightIn(min = 48.dp).selectable(edit.action == value, enabled = enabled, role = Role.RadioButton,
                                onClick = { onChange(edit.copy(action = value)) }),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(edit.action == value, onClick = null, enabled = enabled)
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterExpiryField(editor, enabled, onChange)
                editor.original?.let {
                    Text(stringResource(R.string.settings_filter_current_expiry, formatFilterExpiry(it.expiresAt)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            editor.original?.statuses?.takeIf { it.isNotEmpty() }?.let {
                Text(pluralStringResource(R.plurals.settings_filter_preserved_posts, it.size, it.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun FilterSectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun FilterCheckbox(label: String, checked: Boolean, enabled: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    Row(modifier.heightIn(min = 48.dp).toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onCheckedChange = null, enabled = enabled)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterExpiryField(editor: FilterEditorState, enabled: Boolean, onChange: (FilterEdit) -> Unit) {
    val edit = editor.edit
    val choices = listOf(null to stringResource(R.string.settings_filter_expiry_unchanged), 0L to stringResource(R.string.settings_filter_no_expiry), 300L to stringResource(R.string.settings_filter_expiry_5_minutes), 3600L to stringResource(R.string.settings_filter_expiry_1_hour), 86400L to stringResource(R.string.settings_filter_expiry_1_day), 604800L to stringResource(R.string.settings_filter_expiry_7_days))
        .filter { it.first != null || editor.original != null }
    val selected = if (!edit.changeExpiry && editor.original != null) null else edit.expiresIn ?: 0L
    val displayLocale = currentDisplayLocale()
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded && enabled, onExpandedChange = { expanded = it && enabled }) {
        OutlinedTextField(
            value = choices.firstOrNull { it.first == selected }?.second ?: pluralStringResource(
                R.plurals.settings_filter_expiry_seconds,
                (selected ?: 0L).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
                NumberFormat.getIntegerInstance(displayLocale).format(selected ?: 0L),
            ), onValueChange = {},
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = enabled).testTag("filter_expiry"),
            label = { Text(stringResource(R.string.settings_filter_expiry_label)) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled) },
            readOnly = true, enabled = enabled, shape = RoundedCornerShape(14.dp),
        )
        ExposedDropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false },
            shape = AppMenuDefaults.shape,
            containerColor = AppMenuDefaults.containerColor,
            shadowElevation = AppMenuDefaults.shadowElevation,
        ) {
            choices.forEachIndexed { index, (seconds, label) ->
                if (index > 0) AppMenuDivider()
                AppDropdownMenuItem(label = label, isSelected = selected == seconds, onClick = {
                    onChange(edit.copy(changeExpiry = seconds != null, expiresIn = seconds?.takeIf { it > 0 }))
                    expanded = false
                }, leadingIcon = { RadioButton(selected == seconds, onClick = null, modifier = Modifier.size(22.dp)) })
            }
        }
    }
}
