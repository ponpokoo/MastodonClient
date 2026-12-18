package io.github.ponpokoo.mastodonclient.feature.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.R

@Composable
internal fun ComposerTextFields(
    state: ComposePostUiState,
    isReply: Boolean,
    cwEnabled: Boolean,
    textFieldValue: TextFieldValue,
    focusRequester: FocusRequester,
    onSpoilerChange: (String) -> Unit,
    onBodyChange: (TextFieldValue) -> Unit,
) {
    if (cwEnabled) {
        val cwInteractionSource = remember { MutableInteractionSource() }
        val cwFocused by cwInteractionSource.collectIsFocusedAsState()
        val cwLabel = stringResource(R.string.compose_content_warning)
        Surface(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 48.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = if (cwFocused) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = if (cwFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = state.spoilerText,
                    onValueChange = onSpoilerChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    interactionSource = cwInteractionSource,
                    modifier = Modifier.weight(1f).semantics { contentDescription = cwLabel },
                    decorationBox = { innerTextField ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (state.spoilerText.isEmpty()) {
                                Text(cwLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            innerTextField()
                        }
                    },
                )
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = if (cwEnabled) 14.dp else 8.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 112.dp)) {
            if (textFieldValue.text.isEmpty()) {
                Text(
                    if (isReply) stringResource(R.string.compose_reply_placeholder) else stringResource(R.string.compose_post_placeholder),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            BasicTextField(
                value = textFieldValue,
                onValueChange = onBodyChange,
                modifier = Modifier.fillMaxWidth().heightIn(min = 112.dp)
                    .focusRequester(focusRequester).testTag("compose_text"),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            )
        }
        val maxCharacters = state.configuration.maxCharacters.coerceAtLeast(1)
        val remainingCharacters = state.configuration.maxCharacters - state.text.length
        val charProgress = (state.text.length.toFloat() / maxCharacters).coerceIn(0f, 1f)
        val remainingColor = when {
            remainingCharacters <= 0 -> MaterialTheme.colorScheme.error
            remainingCharacters <= 20 -> MaterialTheme.colorScheme.onSurface
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        val ringColor = when {
            remainingCharacters <= 0 -> MaterialTheme.colorScheme.error
            remainingCharacters <= 20 -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
        }
        Row(
            modifier = Modifier.align(Alignment.End).padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CircularProgressIndicator(
                progress = { charProgress },
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = ringColor,
                trackColor = MaterialTheme.colorScheme.outlineVariant,
            )
            Text(
                text = pluralStringResource(R.plurals.compose_remaining_characters, remainingCharacters, remainingCharacters),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = if (remainingCharacters <= 20) FontWeight.SemiBold else FontWeight.Normal,
                color = remainingColor,
            )
        }
    }
}
