package io.github.ponpokoo.mastodonclient.feature.common

import androidx.annotation.PluralsRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource

internal data class QuantityText(@PluralsRes val resource: Int, val count: Long) {
    @Composable
    fun resolve(): String = pluralStringResource(
        resource,
        count.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt(),
        count,
    )
}
