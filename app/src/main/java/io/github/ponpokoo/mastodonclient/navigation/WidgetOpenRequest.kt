package io.github.ponpokoo.mastodonclient.navigation

import android.content.Context
import android.content.Intent
import android.net.Uri
import io.github.ponpokoo.mastodonclient.MainActivity

sealed interface WidgetOpenRequest {
    val sessionId: String
    val route: Route?

    data class Status(override val sessionId: String, val statusId: String) : WidgetOpenRequest {
        override val route get() = Route.StatusDetail(statusId)
    }

    data class Composer(override val sessionId: String, val showDrafts: Boolean = false) : WidgetOpenRequest {
        override val route get() = Route.ComposePost(showDrafts = showDrafts)
    }

    data class SavedList(
        override val sessionId: String,
        val listId: String,
        val title: String,
    ) : WidgetOpenRequest {
        override val route get() = Route.SavedTimeline("list", listId, title)
    }

    data class Notifications(override val sessionId: String) : WidgetOpenRequest {
        override val route: Route? get() = null
    }

    fun fillInIntent(): Intent = Intent().apply {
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
            is SavedList -> {
                action = OPEN_LIST
                data = target.authority("list").appendPath(sessionId).appendPath(listId)
                    .appendQueryParameter("title", title).build()
            }
            is Notifications -> {
                action = OPEN_NOTIFICATIONS
                data = target.authority("notifications").appendPath(sessionId).build()
            }
        }
    }

    fun intent(context: Context): Intent = fillInIntent().setClass(context, MainActivity::class.java)

    companion object {
        private const val OPEN_STATUS = "io.github.ponpokoo.mastodonclient.OPEN_WIDGET_STATUS"
        private const val OPEN_COMPOSER = "io.github.ponpokoo.mastodonclient.OPEN_WIDGET_COMPOSER"
        private const val OPEN_LIST = "io.github.ponpokoo.mastodonclient.OPEN_WIDGET_LIST"
        private const val OPEN_NOTIFICATIONS = "io.github.ponpokoo.mastodonclient.OPEN_WIDGET_NOTIFICATIONS"

        fun parse(intent: Intent?): WidgetOpenRequest? {
            val uri = intent?.data ?: return null
            val parts = uri.pathSegments
            if (uri.scheme != "nagisa-widget" || parts.isEmpty() || parts.any(String::isBlank)) return null
            return when {
                intent.action == OPEN_STATUS && uri.host == "status" && parts.size == 2 -> Status(parts[0], parts[1])
                intent.action == OPEN_COMPOSER && uri.host == "compose" && parts.size == 2 -> when (parts[1]) {
                    "new" -> Composer(parts[0])
                    "drafts" -> Composer(parts[0], showDrafts = true)
                    else -> null
                }
                intent.action == OPEN_LIST && uri.host == "list" && parts.size == 2 -> SavedList(
                    sessionId = parts[0],
                    listId = parts[1],
                    title = uri.getQueryParameter("title").orEmpty(),
                )
                intent.action == OPEN_NOTIFICATIONS && uri.host == "notifications" && parts.size == 1 ->
                    Notifications(parts[0])
                else -> null
            }
        }
    }
}
