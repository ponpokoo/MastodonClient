package io.github.ponpokoo.mastodonclient.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import io.github.ponpokoo.mastodonclient.MainActivity
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.navigation.WidgetOpenRequest
import kotlinx.coroutines.launch

class ListWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        dispatch {
            appWidgetIds.forEach { id ->
                if (ListWidgetStorage.read(context, id)?.source != null) {
                    ListWidgetRefreshWorker.schedulePeriodic(context, id, replace = false)
                }
                render(context, id)
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        dispatch {
            appWidgetIds.forEach {
                ListWidgetStorage.remove(context, it)
                ListWidgetRefreshWorker.cancel(context, it)
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != REFRESH) {
            super.onReceive(context, intent)
            return
        }
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id !in widgetIds(context)) return
        dispatch {
            render(context, id, refreshing = true)
            ListWidgetRefreshWorker.enqueue(context, id)
        }
    }

    private fun dispatch(block: suspend () -> Unit) {
        val pending = goAsync()
        ListWidgetRuntime.scope.launch {
            try {
                block()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val REFRESH = "io.github.ponpokoo.mastodonclient.widget.REFRESH"
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        private const val TEMPLATE_FLAGS = PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        private const val TEMPLATE_REQUEST_CODE_MASK = 0x40000000

        internal fun widgetIds(context: Context): IntArray =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, ListWidgetProvider::class.java))

        @Synchronized
        internal fun render(context: Context, id: Int, refreshing: Boolean = false) {
            val manager = AppWidgetManager.getInstance(context)
            val state = ListWidgetStorage.read(context, id)
            val source = state?.source
            val hasPosts = !state?.posts.isNullOrEmpty()
            val views = RemoteViews(context.packageName, R.layout.list_widget)
            val configure = ListWidgetConfigureActivity.intent(context, id)
            val titleIntent = source?.let {
                WidgetOpenRequest.SavedList(it.sessionId, it.listId, state.title).intent(context)
            } ?: configure

            views.setTextViewText(R.id.widget_title, state?.title ?: context.getString(R.string.widget_name))
            views.setOnClickPendingIntent(
                R.id.widget_title_container,
                PendingIntent.getActivity(context, id, titleIntent, FLAGS),
            )
            views.setOnClickPendingIntent(
                R.id.widget_settings,
                PendingIntent.getActivity(context, id, configure, FLAGS),
            )
            views.setViewVisibility(R.id.widget_refresh, if (source != null) View.VISIBLE else View.GONE)
            views.setOnClickPendingIntent(R.id.widget_refresh, action(context, id, REFRESH))

            val isRefreshFailed = !refreshing && state?.loadState == ListWidgetLoadState.Failed && hasPosts
            val statusText = when {
                refreshing && hasPosts -> context.getString(R.string.widget_refreshing)
                isRefreshFailed -> context.getString(R.string.widget_refresh_failed)
                else -> ""
            }
            views.setTextViewText(R.id.widget_status, statusText)
            views.setViewVisibility(R.id.widget_status, if (statusText.isEmpty()) View.GONE else View.VISIBLE)
            views.setTextColor(
                R.id.widget_status,
                context.getColor(if (isRefreshFailed) R.color.widget_error else R.color.widget_muted),
            )

            val serviceIntent = Intent(context, ListWidgetRemoteViewsService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            views.setRemoteAdapter(R.id.widget_list, serviceIntent)
            val templatePendingIntent = PendingIntent.getActivity(
                context,
                id xor TEMPLATE_REQUEST_CODE_MASK,
                Intent(context, MainActivity::class.java),
                TEMPLATE_FLAGS,
            )
            views.setPendingIntentTemplate(R.id.widget_list, templatePendingIntent)

            views.setViewVisibility(R.id.widget_list, if (hasPosts) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_empty_message, if (hasPosts) View.GONE else View.VISIBLE)

            if (!hasPosts) {
                val message = when {
                    refreshing -> R.string.widget_refreshing
                    state?.loadState == ListWidgetLoadState.Loading -> R.string.widget_loading
                    state?.loadState == ListWidgetLoadState.Loaded -> R.string.widget_empty
                    state?.loadState == ListWidgetLoadState.Failed -> R.string.widget_load_failed
                    else -> R.string.widget_choose_list
                }
                views.setTextViewText(R.id.widget_empty_message, context.getString(message))
                views.setOnClickPendingIntent(
                    R.id.widget_empty_message,
                    PendingIntent.getActivity(context, id, configure, FLAGS),
                )
            }

            manager.updateAppWidget(id, views)
            if (!refreshing) {
                manager.notifyAppWidgetViewDataChanged(id, R.id.widget_list)
            }
        }

        private fun action(context: Context, id: Int, action: String): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                id,
                Intent(context, ListWidgetProvider::class.java)
                    .setAction(action)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
                FLAGS,
            )
    }
}
