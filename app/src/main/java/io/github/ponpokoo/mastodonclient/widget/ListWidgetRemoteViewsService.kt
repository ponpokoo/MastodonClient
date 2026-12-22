package io.github.ponpokoo.mastodonclient.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import coil3.SingletonImageLoader
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.image.AvatarImages
import io.github.ponpokoo.mastodonclient.navigation.WidgetOpenRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private const val WIDGET_AVATAR_PX = 72
private const val AVATAR_FETCH_CONCURRENCY = 4
private const val AVATAR_PREFETCH_TIMEOUT_MS = 3_500L
private const val AVATAR_SINGLE_TIMEOUT_MS = 1_500L

class ListWidgetRemoteViewsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        val widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        )
        return ListWidgetRemoteViewsFactory(applicationContext, widgetId)
    }
}

private class ListWidgetRemoteViewsFactory(
    private val context: Context,
    private val widgetId: Int,
) : RemoteViewsService.RemoteViewsFactory {
    @Volatile
    private var posts: List<ListWidgetPost> = emptyList()

    @Volatile
    private var sessionId: String? = null

    @Volatile
    private var avatars: Map<String, Bitmap> = emptyMap()

    override fun onCreate() = Unit

    override fun onDataSetChanged() {
        val state = ListWidgetStorage.read(context, widgetId)
        val nextPosts = state?.posts.orEmpty()
        posts = nextPosts
        sessionId = state?.source?.sessionId
        avatars = runBlocking(Dispatchers.IO) {
            loadWidgetAvatars(context, nextPosts.map(ListWidgetPost::avatarUrl))
        }
    }

    override fun onDestroy() {
        posts = emptyList()
        sessionId = null
        avatars = emptyMap()
    }

    override fun getCount(): Int = posts.size

    override fun getViewAt(position: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.list_widget_item)
        val post = posts.getOrNull(position) ?: return views
        val timeLabel = formatWidgetPostTime(post.createdAt)
        views.setTextViewText(R.id.widget_item_author, post.author)
        views.setTextViewText(R.id.widget_item_time, timeLabel)
        views.setViewVisibility(R.id.widget_item_time, if (timeLabel.isEmpty()) View.GONE else View.VISIBLE)
        views.setTextViewText(R.id.widget_item_excerpt, post.excerpt)
        val avatar = avatars[post.avatarUrl]
        if (avatar != null) {
            views.setImageViewBitmap(R.id.widget_item_avatar, avatar)
        } else {
            views.setImageViewResource(R.id.widget_item_avatar, R.drawable.widget_avatar_placeholder)
        }
        sessionId?.let { activeSessionId ->
            views.setOnClickFillInIntent(
                R.id.widget_item_row,
                WidgetOpenRequest.Status(activeSessionId, post.id).fillInIntent(),
            )
        }
        return views
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long =
        posts.getOrNull(position)?.id?.hashCode()?.toLong() ?: position.toLong()

    override fun hasStableIds(): Boolean = true
}

internal suspend fun prefetchWidgetAvatars(context: Context, urls: List<String>) {
    loadWidgetAvatars(context, urls)
}

private suspend fun loadWidgetAvatars(context: Context, urls: List<String>): Map<String, Bitmap> {
    val distinctUrls = urls.asSequence()
        .filter { it.toHttpUrlOrNull()?.isHttps == true }
        .distinct()
        .toList()
    if (distinctUrls.isEmpty()) return emptyMap()
    val semaphore = Semaphore(AVATAR_FETCH_CONCURRENCY)
    return withTimeoutOrNull(AVATAR_PREFETCH_TIMEOUT_MS) {
        coroutineScope {
            distinctUrls.map { url ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        loadCircularWidgetAvatar(context, url, WIDGET_AVATAR_PX)?.let { url to it }
                    }
                }
            }.awaitAll().filterNotNull().toMap()
        }
    }.orEmpty()
}

internal suspend fun loadCircularWidgetAvatar(
    context: Context,
    url: String,
    targetPx: Int = WIDGET_AVATAR_PX,
): Bitmap? {
    if (url.toHttpUrlOrNull()?.isHttps != true) return null
    return try {
        withTimeoutOrNull(AVATAR_SINGLE_TIMEOUT_MS) {
            val request = AvatarImages.get(context).request(url).newBuilder()
                .size(targetPx)
                .allowHardware(false)
                .build()
            val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult
                ?: return@withTimeoutOrNull null
            val image = result.image
            val raw = if (image.width <= targetPx && image.height <= targetPx) {
                image.toBitmap()
            } else {
                image.toBitmap(targetPx, targetPx)
            }
            toCircularBitmap(raw, targetPx)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
}

private fun toCircularBitmap(source: Bitmap, targetPx: Int): Bitmap {
    val output = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    val scale = maxOf(targetPx.toFloat() / source.width.coerceAtLeast(1), targetPx.toFloat() / source.height.coerceAtLeast(1))
    val dx = (targetPx - source.width * scale) / 2f
    val dy = (targetPx - source.height * scale) / 2f
    val matrix = Matrix().apply {
        setScale(scale, scale)
        postTranslate(dx, dy)
    }
    shader.setLocalMatrix(matrix)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.shader = shader
    }
    val radius = targetPx / 2f
    canvas.drawCircle(radius, radius, radius, paint)
    return output
}
