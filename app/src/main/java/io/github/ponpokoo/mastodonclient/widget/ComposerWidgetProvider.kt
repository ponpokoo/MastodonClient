package io.github.ponpokoo.mastodonclient.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import io.github.ponpokoo.mastodonclient.MainActivity
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.navigation.WidgetOpenRequest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class ComposerWidgetLayout(
    val showText: Boolean,
    val showAccount: Boolean,
    val showDrafts: Boolean,
    val showDraftsLabel: Boolean,
    val showNotifications: Boolean,
    val showNotificationsLabel: Boolean,
)

class ComposerWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        dispatchRender(context, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        dispatchRender(context, intArrayOf(appWidgetId))
    }

    private fun dispatchRender(context: Context, ids: IntArray) {
        val pending = goAsync()
        ListWidgetRuntime.scope.launch {
            try {
                render(context, ids)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val updates = Mutex()
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        private const val TWO_CELL_MIN_WIDTH_DP = 110
        private const val THREE_CELL_MIN_WIDTH_DP = 175
        private const val THREE_CELL_TEXT_MIN_WIDTH_DP = 195
        private const val FOUR_CELL_MIN_WIDTH_DP = 245
        private const val FIVE_CELL_MIN_WIDTH_DP = 320
        private const val COMPOSER_AVATAR_PX = 96

        internal fun resolveLayout(
            minWidthDp: Int,
            signedIn: Boolean,
            hasDrafts: Boolean,
        ): ComposerWidgetLayout {
            if (minWidthDp < TWO_CELL_MIN_WIDTH_DP) {
                return ComposerWidgetLayout(
                    showText = false,
                    showAccount = false,
                    showDrafts = false,
                    showDraftsLabel = false,
                    showNotifications = false,
                    showNotificationsLabel = false,
                )
            }
            if (!signedIn) {
                return ComposerWidgetLayout(
                    showText = true,
                    showAccount = false,
                    showDrafts = false,
                    showDraftsLabel = false,
                    showNotifications = false,
                    showNotificationsLabel = false,
                )
            }
            return when {
                minWidthDp < THREE_CELL_MIN_WIDTH_DP -> ComposerWidgetLayout(
                    showText = false,
                    showAccount = false,
                    showDrafts = hasDrafts,
                    showDraftsLabel = false,
                    showNotifications = !hasDrafts,
                    showNotificationsLabel = false,
                )
                minWidthDp < FOUR_CELL_MIN_WIDTH_DP -> {
                    val showText = !hasDrafts && minWidthDp >= THREE_CELL_TEXT_MIN_WIDTH_DP
                    ComposerWidgetLayout(
                        showText = showText,
                        showAccount = showText,
                        showDrafts = hasDrafts,
                        showDraftsLabel = false,
                        showNotifications = true,
                        showNotificationsLabel = false,
                    )
                }
                minWidthDp < FIVE_CELL_MIN_WIDTH_DP -> ComposerWidgetLayout(
                    showText = true,
                    showAccount = true,
                    showDrafts = hasDrafts,
                    showDraftsLabel = false,
                    showNotifications = true,
                    showNotificationsLabel = !hasDrafts,
                )
                else -> ComposerWidgetLayout(
                    showText = true,
                    showAccount = true,
                    showDrafts = hasDrafts,
                    showDraftsLabel = hasDrafts,
                    showNotifications = true,
                    showNotificationsLabel = true,
                )
            }
        }

        internal suspend fun renderPlaced(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ComposerWidgetProvider::class.java))
            render(context, ids)
        }

        private suspend fun render(context: Context, ids: IntArray) {
            if (ids.isEmpty()) return
            updates.withLock {
                val session = ListWidgetRuntime.auth(context).observeActiveSession().first()
                val hasDrafts = session != null && UserPreferencesStore(context).drafts.first().any {
                    it.sessionId == session.sessionId
                }
                val account = session?.let {
                    val host = Uri.parse(it.instanceUrl).host.orEmpty()
                    if (host.isEmpty()) "@${it.username}" else "@${it.username}@$host"
                }
                val primaryLabel = context.getString(
                    if (session == null) R.string.widget_sign_in_to_post else R.string.compose_new_post,
                )
                val open = session?.let { WidgetOpenRequest.Composer(it.sessionId).intent(context) }
                    ?: Intent(context, MainActivity::class.java)
                val avatarBitmap = session?.avatarUrl?.takeIf { it.isNotBlank() }?.let {
                    loadCircularWidgetAvatar(context, it, COMPOSER_AVATAR_PX)
                }
                val manager = AppWidgetManager.getInstance(context)
                for (id in ids) {
                    val minWidthDp = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
                    val layout = resolveLayout(minWidthDp, signedIn = session != null, hasDrafts = hasDrafts)
                    val layoutRes = if (layout.showText) R.layout.composer_widget else R.layout.composer_widget_compact
                    val views = RemoteViews(context.packageName, layoutRes)
                    if (avatarBitmap != null) {
                        views.setImageViewBitmap(R.id.composer_widget_avatar, avatarBitmap)
                    } else {
                        views.setImageViewResource(
                            R.id.composer_widget_avatar,
                            if (session == null) R.drawable.widget_brand_mark else R.drawable.widget_avatar_placeholder,
                        )
                    }
                    views.setContentDescription(R.id.composer_widget_new_container, primaryLabel)
                    if (layout.showText) {
                        views.setViewVisibility(R.id.composer_widget_text_column, View.VISIBLE)
                        views.setTextViewText(R.id.composer_widget_new, primaryLabel)
                        views.setTextViewText(R.id.composer_widget_account, account.orEmpty())
                        views.setViewVisibility(
                            R.id.composer_widget_account,
                            visibility(layout.showAccount && !account.isNullOrEmpty()),
                        )
                        views.setViewVisibility(R.id.composer_widget_drafts_label, visibility(layout.showDraftsLabel))
                        views.setViewVisibility(
                            R.id.composer_widget_notifications_label,
                            visibility(layout.showNotificationsLabel),
                        )
                    }
                    views.setViewVisibility(R.id.composer_widget_drafts_divider, visibility(layout.showDrafts))
                    views.setViewVisibility(R.id.composer_widget_drafts, visibility(layout.showDrafts))
                    views.setViewVisibility(
                        R.id.composer_widget_notifications_divider,
                        visibility(layout.showNotifications),
                    )
                    views.setViewVisibility(R.id.composer_widget_notifications, visibility(layout.showNotifications))
                    views.setOnClickPendingIntent(
                        R.id.composer_widget_new_container,
                        PendingIntent.getActivity(context, id, open, FLAGS),
                    )
                    if (session != null && layout.showDrafts) {
                        val drafts = WidgetOpenRequest.Composer(session.sessionId, showDrafts = true).intent(context)
                        views.setOnClickPendingIntent(
                            R.id.composer_widget_drafts,
                            PendingIntent.getActivity(context, id, drafts, FLAGS),
                        )
                    }
                    if (session != null && layout.showNotifications) {
                        val notifications = WidgetOpenRequest.Notifications(session.sessionId).intent(context)
                        views.setOnClickPendingIntent(
                            R.id.composer_widget_notifications,
                            PendingIntent.getActivity(context, id, notifications, FLAGS),
                        )
                    }
                    manager.updateAppWidget(id, views)
                }
            }
        }

        private fun visibility(visible: Boolean): Int = if (visible) View.VISIBLE else View.GONE
    }
}
