package io.github.ponpokoo.mastodonclient.feature.common

import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import io.github.ponpokoo.mastodonclient.domain.model.ServerFilter

@Composable
internal fun FilterWarning(
    filters: List<ServerFilter>,
    expanded: Boolean,
    onToggle: () -> Unit,
    media: Boolean = false,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    nested: Boolean = false,
) {
    ContentWarning(
        expanded = expanded,
        onToggle = onToggle,
        modifier = Modifier.testTag("filter_warning"),
        toggleModifier = Modifier.testTag("filter_reveal"),
        showLabel = if (media) stringResource(R.string.filter_warning_show_media) else stringResource(R.string.content_warning_show),
        hideLabel = if (media) stringResource(R.string.filter_warning_hide_media) else stringResource(R.string.content_warning_hide),
        nested = nested,
    ) {
        val untitled = stringResource(R.string.filter_warning_untitled)
        val names = filters.joinToString(stringResource(R.string.filter_warning_separator)) { it.title.ifBlank { untitled } }
        Text(
            stringResource(R.string.filter_warning_title, names),
            style = textStyle,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
