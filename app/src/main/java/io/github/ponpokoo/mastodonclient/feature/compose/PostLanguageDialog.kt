package io.github.ponpokoo.mastodonclient.feature.compose

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.feature.common.AppDialogCard
import io.github.ponpokoo.mastodonclient.feature.common.AppDialogHeader
import io.github.ponpokoo.mastodonclient.feature.common.AppDialogItemDivider
import io.github.ponpokoo.mastodonclient.feature.common.AppModalDialog
import io.github.ponpokoo.mastodonclient.feature.common.currentDisplayLocale
import java.text.Collator
import java.util.Locale

@Composable
internal fun PostLanguageDialog(
    selected: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val displayLocale = currentDisplayLocale()
    val languages = remember(selected, displayLocale) {
        val collator = Collator.getInstance(displayLocale)
        (Locale.getISOLanguages().toList() + listOfNotNull(selected)).distinct().map { code ->
            code to Locale.forLanguageTag(code).getDisplayLanguage(displayLocale).ifBlank { code }
        }.sortedWith { left, right -> collator.compare(left.second, right.second) }
    }
    val maxHeight = LocalWindowInfo.current.containerDpSize.height * 0.72f
    AppModalDialog(
        onDismiss = onDismiss,
        maxHeight = maxHeight,
    ) {
        AppDialogHeader(
            title = stringResource(R.string.settings_composer_action_language),
            closeContentDescription = stringResource(R.string.action_close),
            onDismiss = onDismiss,
        )
        AppDialogCard(modifier = Modifier.weight(1f, fill = false)) {
            LanguageOption(stringResource(R.string.compose_default_language), selected == null) { onSelect(null) }
            AppDialogItemDivider()
            LazyColumn(Modifier.fillMaxWidth()) {
                itemsIndexed(languages, key = { _, it -> it.first }) { index, (code, label) ->
                    val optionLabel = if (label.equals(code, ignoreCase = true)) code else "$label ($code)"
                    LanguageOption(optionLabel, selected == code) { onSelect(code) }
                    if (index < languages.lastIndex) {
                        AppDialogItemDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
