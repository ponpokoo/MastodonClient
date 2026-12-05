package io.github.ponpokoo.mastodonclient.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.format.DateUtils
import android.view.View
import android.widget.RemoteViews
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.navigation.WidgetOpenRequest
import kotlinx.coroutines.launch
import java.time.Instant

class ListWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        dispatch { appWidgetIds.forEach { render(context, it) } }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        dispatch { render(context, appWidgetId) }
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
        if (intent.action != NEXT && intent.action != REFRESH) {
            super.onReceive(context, intent)
            return
        }
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id !in widgetIds(context)) return
        dispatch {
            when (intent.action) {
                NEXT -> {
                    ListWidgetStorage.change(context, id, ListWidgetState::next)
                    render(context, id)
                }
                REFRESH -> {
                    render(context, id, refreshing = true)
                    ListWidgetRefreshWorker.enqueue(context, id)
                }
            }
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
        private const val NEXT = "io.github.ponpokoo.mastodonclient.widget.NEXT"
        private const val REFRESH = "io.github.ponpokoo.mastodonclient.widget.REFRESH"
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

        internal fun widgetIds(context: Context): IntArray =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, ListWidgetProvider::class.java))

        internal fun excerptMaxLinesForHeight(minHeightDp: Int): Int = when {
            minHeightDp <= 0 -> 3
            minHeightDp < 165 -> 2
            minHeightDp < 210 -> 3
            minHeightDp < 260 -> 5
            minHeightDp < 320 -> 7
            else -> 10
        }

        @Synchronized
        internal fun render(context: Context, id: Int, refreshing: Boolean = false) {
            val manager = AppWidgetManager.getInstance(context)
            val state = ListWidgetStorage.read(context, id)
            val post = state?.selected
            val views = RemoteViews(context.packageName, R.layout.list_widget)
            val configure = ListWidgetConfigureActivity.intent(context, id)
            val minHeightDp = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
            views.setTextViewText(R.id.widget_title, state?.title ?: context.getString(R.string.widget_name))
            views.setOnClickPendingIntent(R.id.widget_title, PendingIntent.getActivity(context, id, configure, FLAGS))
            views.setOnClickPendingIntent(R.id.widget_settings, PendingIntent.getActivity(context, id, configure, FLAGS))
            views.setViewVisibility(R.id.widget_refresh, if (state?.source != null) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_post_content, if (post != null) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_empty_message, if (post == null) View.VISIBLE else View.GONE)
            val showFooter = post != null || refreshing
            views.setViewVisibility(R.id.widget_footer, if (showFooter) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_next, if ((state?.posts?.size ?: 0) > 1) View.VISIBLE else View.GONE)
            views.setInt(R.id.widget_excerpt, "setMaxLines", excerptMaxLinesForHeight(minHeightDp))

            if (post != null) {
                val timestamp = runCatching { Instant.parse(post.createdAt).toEpochMilli() }.getOrNull()
                val timeLabel = timestamp?.let {
                    DateUtils.getRelativeTimeSpanString(
                        it,
                        System.currentTimeMillis(),
                        DateUtils.MINUTE_IN_MILLIS,
                        DateUtils.FORMAT_ABBREV_RELATIVE,
                    ).toString()
                }
                views.setTextViewText(R.id.widget_author, post.author)
                views.setTextViewText(R.id.widget_time, timeLabel.orEmpty())
                views.setViewVisibility(R.id.widget_time, if (timeLabel.isNullOrEmpty()) View.GONE else View.VISIBLE)
                views.setTextViewText(R.id.widget_excerpt, post.excerpt)
                val openIntent = state.source?.let { WidgetOpenRequest.Status(it.sessionId, post.id).intent(context) }
                    ?: ListWidgetConfigureActivity.samplePostIntent(context, id, post.id)
                views.setOnClickPendingIntent(R.id.widget_post, PendingIntent.getActivity(context, id, openIntent, FLAGS))
            } else {
                val message = when {
                    refreshing -> R.string.widget_refreshing
                    state?.loadState == ListWidgetLoadState.Loading -> R.string.widget_loading
                    state?.loadState == ListWidgetLoadState.Loaded -> R.string.widget_empty
                    state?.loadState == ListWidgetLoadState.Failed -> R.string.widget_load_failed
                    else -> R.string.widget_choose_list
                }
                views.setTextViewText(R.id.widget_empty_message, context.getString(message))
                views.setOnClickPendingIntent(R.id.widget_post, PendingIntent.getActivity(context, id, configure, FLAGS))
            }

            val isRefreshFailed = !refreshing && state?.loadState == ListWidgetLoadState.Failed && post != null
            val positionText = when {
                refreshing -> context.getString(R.string.widget_refreshing)
                isRefreshFailed -> context.getString(R.string.widget_refresh_failed)
                post != null -> context.getString(R.string.widget_position, state.selectedIndex + 1, state.posts.size)
                else -> ""
            }
            views.setTextViewText(R.id.widget_position, positionText)
            views.setTextColor(
                R.id.widget_position,
                context.getColor(if (isRefreshFailed) R.color.widget_error else R.color.widget_muted),
            )
            views.setOnClickPendingIntent(R.id.widget_next, action(context, id, NEXT))
            views.setOnClickPendingIntent(R.id.widget_refresh, action(context, id, REFRESH))
            manager.updateAppWidget(id, views)
        }

        private fun action(context: Context, id: Int, action: String): PendingIntent =
            PendingIntent.getBroadcast(context, id, Intent(context, ListWidgetProvider::class.java)
                .setAction(action).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id), FLAGS)
    }
}
