package io.github.ponpokoo.mastodonclient.navigation

import android.content.Context
import android.content.Intent
import android.net.Uri
import io.github.ponpokoo.mastodonclient.MainActivity

sealed interface WidgetOpenRequest {
    val sessionId: String
    val route: Route

    data class Status(override val sessionId: String, val statusId: String) : WidgetOpenRequest {
        override val route get() = Route.StatusDetail(statusId)
    }

    data class Composer(override val sessionId: String, val showDrafts: Boolean = false) : WidgetOpenRequest {
        override val route get() = Route.ComposePost(showDrafts = showDrafts)
    }

    fun intent(context: Context): Intent = Intent(context, MainActivity::class.java).apply {
        val target = Uri.Builder().scheme("nagisa-widget")
        // PendingIntent identity excludes extras. Bind each tap to the account shown in the widget.
        when (this@WidgetOpenRequest) {
            is Status -> {
                action = OPEN_STATUS
                data = target.authority("status").appendPath(sessionId).appendPath(statusId).build()
            }
            is Composer -> {
                action = OPEN_COMPOSER
                data = target.authority("compose").appendPath(sessionId)
                    .appendPath(if (showDrafts) "drafts" else "new").build()
            }
        }
    }

    companion object {
        private const val OPEN_STATUS = "io.github.ponpokoo.mastodonclient.OPEN_WIDGET_STATUS"
        private const val OPEN_COMPOSER = "io.github.ponpokoo.mastodonclient.OPEN_WIDGET_COMPOSER"

        fun parse(intent: Intent?): WidgetOpenRequest? {
            val uri = intent?.data ?: return null
            val parts = uri.pathSegments
            if (uri.scheme != "nagisa-widget" || parts.size != 2 || parts.any(String::isBlank)) return null
            return when {
                intent.action == OPEN_STATUS && uri.host == "status" -> Status(parts[0], parts[1])
                intent.action == OPEN_COMPOSER && uri.host == "compose" -> when (parts[1]) {
                    "new" -> Composer(parts[0])
                    "drafts" -> Composer(parts[0], showDrafts = true)
                    else -> null
                }
                else -> null
            }
        }
    }
}
