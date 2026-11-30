package io.github.ponpokoo.mastodonclient.feature.status

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.RequestFailure
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus

internal class StatusTranslationUi(
    val target: TranslationTarget? = null,
    val pairs: Map<String, List<String>>? = null,
    private val entries: Map<String, TranslationEntry> = emptyMap(),
    val translate: (TimelineStatus) -> Unit = {},
    val showOriginal: (TranslationKey) -> Unit = {},
) {
    fun entryFor(status: TimelineStatus): TranslationEntry? = target?.let { selected ->
        entries[status.statusId]?.takeIf { it.key == TranslationKey(status, selected) }
    }

    fun canTranslate(status: TimelineStatus): Boolean = target?.requestLanguageFor(status, pairs) != null
}

internal val LocalStatusTranslation = compositionLocalOf { StatusTranslationUi() }

@Composable
internal fun translationLanguageName(tag: String?): String? {
    val locale = translationLocale(tag) ?: return null
    val displayLocale = LocalResources.current.configuration.locales[0]
    return locale.getDisplayName(displayLocale).takeIf { it.isNotBlank() }
}

@Composable
internal fun StatusTranslationFooter(entry: TranslationEntry, onShowOriginal: () -> Unit) {
    val result = requireNotNull(entry.result)
    val source = translationLanguageName(result.detectedSourceLanguage)
        ?: translationLanguageName(entry.key.sourceLanguage)
    val provider = result.provider?.takeIf(String::isNotBlank)
    val label = when {
        provider != null && source != null -> stringResource(R.string.post_translation_attribution, provider, source)
        provider != null -> stringResource(R.string.post_translation_provider, provider)
        source != null -> stringResource(R.string.post_translation_source, source)
        else -> stringResource(R.string.post_translated)
    }
    val attribution: @Composable (Modifier) -> Unit = { modifier ->
        Text(label, modifier = modifier, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val action: @Composable () -> Unit = {
        TextButton(onClick = onShowOriginal) { Text(stringResource(R.string.post_show_original)) }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 240.dp * LocalDensity.current.fontScale) {
            Column(Modifier.fillMaxWidth()) {
                attribution(Modifier)
                Box(Modifier.align(Alignment.End)) { action() }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                attribution(Modifier.weight(1f))
                action()
            }
        }
    }
}

internal fun translationFailureMessage(failure: RequestFailure?): Int = when (failure) {
    RequestFailure.Forbidden, RequestFailure.NotFound, RequestFailure.Unprocessable -> R.string.post_translation_unavailable
    RequestFailure.RateLimited -> R.string.post_translation_rate_limited
    else -> R.string.post_translation_failed
}
