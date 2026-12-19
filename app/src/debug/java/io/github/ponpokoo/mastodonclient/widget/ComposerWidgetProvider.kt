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
        private const val WIDE_DRAFTS_LABEL_MIN_WIDTH_DP = 215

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
                val manager = AppWidgetManager.getInstance(context)
                for (id in ids) {
                    val views = RemoteViews(context.packageName, R.layout.composer_widget)
                    views.setTextViewText(R.id.composer_widget_account, account.orEmpty())
                    views.setViewVisibility(R.id.composer_widget_account, if (account == null) View.GONE else View.VISIBLE)
                    views.setTextViewText(R.id.composer_widget_new, primaryLabel)
                    views.setViewVisibility(R.id.composer_widget_drafts, if (hasDrafts) View.VISIBLE else View.GONE)
                    val minWidthDp = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
                    views.setViewVisibility(
                        R.id.composer_widget_drafts_label,
                        if (hasDrafts && minWidthDp >= WIDE_DRAFTS_LABEL_MIN_WIDTH_DP) View.VISIBLE else View.GONE,
                    )
                    views.setOnClickPendingIntent(
                        R.id.composer_widget_new_container,
                        PendingIntent.getActivity(context, id, open, FLAGS),
                    )
                    if (session != null && hasDrafts) {
                        val drafts = WidgetOpenRequest.Composer(session.sessionId, showDrafts = true).intent(context)
                        views.setOnClickPendingIntent(
                            R.id.composer_widget_drafts,
                            PendingIntent.getActivity(context, id, drafts, FLAGS),
                        )
                    }
                    manager.updateAppWidget(id, views)
                }
            }
        }
    }
}
