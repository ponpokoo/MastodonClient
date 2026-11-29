package io.github.ponpokoo.mastodonclient

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Locale

internal fun appString(@StringRes id: Int, vararg args: Any): String {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    return if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
}

internal fun appQuantityString(@PluralsRes id: Int, quantity: Int, vararg args: Any): String {
    val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
    return resources.getQuantityString(id, quantity, *args)
}

internal fun appDisplayLocale(): Locale {
    val locales = InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration.locales
    return if (!locales.isEmpty) locales[0] else Locale.getDefault()
}
