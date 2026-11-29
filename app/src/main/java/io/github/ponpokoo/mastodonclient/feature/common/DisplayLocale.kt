package io.github.ponpokoo.mastodonclient.feature.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalLocale
import java.util.Locale

@Composable
internal fun currentDisplayLocale(): Locale = LocalLocale.current.platformLocale
