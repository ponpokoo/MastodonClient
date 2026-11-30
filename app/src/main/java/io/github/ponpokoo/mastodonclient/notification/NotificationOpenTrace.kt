package io.github.ponpokoo.mastodonclient.notification

import android.os.Build
import android.os.Trace
import io.github.ponpokoo.mastodonclient.BuildConfig

/** Debug trace points contain timings only. */
internal object NotificationOpenTrace {
    fun isEnabled(): Boolean = BuildConfig.DEBUG && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && Trace.isEnabled()

    fun mark(event: String) {
        if (!isEnabled()) return
        Trace.beginSection("NotificationOpen/$event")
        Trace.endSection()
    }
}

internal class NotificationOpenDrawTrace(val targetId: String) {
    private var tabDrawn = false
    private var rowDrawn = false
    private var targetDrawn = false

    fun onTabDrawn() {
        if (tabDrawn) return
        tabDrawn = true
        NotificationOpenTrace.mark("tab_drawn")
    }

    fun onRowDrawn(hasTarget: Boolean, initialPageLoaded: Boolean) {
        if (!rowDrawn) {
            rowDrawn = true
            NotificationOpenTrace.mark(if (initialPageLoaded) "first_row_drawn" else "first_row_before_rest_drawn")
        }
        if (hasTarget && !targetDrawn) {
            targetDrawn = true
            NotificationOpenTrace.mark("target_row_drawn")
        }
    }
}
