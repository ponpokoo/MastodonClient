package io.github.ponpokoo.mastodonclient.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.AppLicenseNotice
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarBackButton
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarHeight
import io.github.ponpokoo.mastodonclient.feature.common.ListLoadingMoreIndicator
import io.github.ponpokoo.mastodonclient.feature.common.appTopBarColors
import io.github.ponpokoo.mastodonclient.feature.common.rememberIsScrolled
import io.github.ponpokoo.mastodonclient.feature.common.withoutBottomPadding
import io.github.ponpokoo.mastodonclient.ui.theme.MainTopBarTitleStyle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LicenseTextScreen(viewModel: LicensesViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val blocks = remember(state.notices) { licenseTextBlocks(state.notices) }
    val listState = rememberLazyListState()
    val scrolled = rememberIsScrolled(listState)
    val pillShapes = ButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(12.dp))
    LaunchedEffect(viewModel) { viewModel.load() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.settings_licenses_title),
                        style = MainTopBarTitleStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    AppTopBarBackButton(onClick = onBack)
                },
                expandedHeight = AppTopBarHeight,
                colors = appTopBarColors(scrolled = scrolled),
            )
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding.withoutBottomPadding())
                .testTag("license_document"),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = 8.dp,
                end = 16.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
        ) {
            if (state.loading) {
                item {
                    ListLoadingMoreIndicator(label = stringResource(R.string.status_loading))
                }
            }
            if (state.failed) {
                item {
                    SettingsGroupCard {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                stringResource(R.string.settings_licenses_error_loading),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            FilledTonalButton(
                                onClick = viewModel::load,
                                shapes = pillShapes,
                                modifier = Modifier.padding(top = 12.dp),
                            ) {
                                Text(stringResource(R.string.action_retry))
                            }
                        }
                    }
                }
            }
            licenseTextItems(blocks)
        }
    }
}

internal fun LazyListScope.licenseTextItems(blocks: List<LicenseTextBlock>) {
    items(blocks, key = { it.id }) { block ->
        Text(
            block.text,
            Modifier.fillMaxWidth().testTag(block.id),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

internal data class LicenseTextBlock(val id: String, val text: String)

// Identical documents are shown once, with every associated component named.
internal fun licenseTextBlocks(notices: List<AppLicenseNotice>): List<LicenseTextBlock> = buildList {
    notices.groupBy { it.text }.values.forEach { group ->
        val id = group.first().id
        val names = group.joinToString("\n") { notice ->
            listOf(notice.title, notice.version, notice.license)
                .filter { it.isNotBlank() }.joinToString(" · ")
        }
        licenseTextChunks("\n$names\n\n").forEachIndexed { index, text ->
            add(LicenseTextBlock("license_names_${id}_$index", text))
        }
        licenseTextChunks(group.first().text).forEachIndexed { index, text ->
            add(LicenseTextBlock("license_text_${id}_$index", text))
        }
    }
}

// Keep every character and Unicode pair while staying within Android's text layout limits.
internal fun licenseTextChunks(text: String): List<String> = buildList {
    var start = 0
    while (start < text.length) {
        var end = minOf(start + 4000, text.length)
        if (end < text.length) {
            val newline = text.lastIndexOf('\n', end - 1)
            if (newline >= start) end = newline + 1
            else if (text[end - 1].isHighSurrogate()) end--
        }
        add(text.substring(start, end))
        start = end
    }
}
