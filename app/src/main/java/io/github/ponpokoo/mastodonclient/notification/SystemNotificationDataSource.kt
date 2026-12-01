package io.github.ponpokoo.mastodonclient.notification

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.text.Html
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import coil3.SingletonImageLoader
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import io.github.ponpokoo.mastodonclient.core.image.AvatarImages
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.FOLLOWED_NOTIFICATION_TYPE
import io.github.ponpokoo.mastodonclient.domain.model.TimelineNotification
import io.github.ponpokoo.mastodonclient.domain.model.isFollowedNotification
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

import io.github.ponpokoo.mastodonclient.domain.model.PushNotification
import io.github.ponpokoo.mastodonclient.domain.model.hasSameCredentials
import io.github.ponpokoo.mastodonclient.core.security.SecureAuthStore

class SystemNotificationDataSource(private val context: android.content.Context,
    private val sessions: suspend () -> List<AccountSession> = SecureAuthStore(context)::getSessions,
) {
    private val seenStore by lazy { context.getSharedPreferences("delivered_notifications", android.content.Context.MODE_PRIVATE) }
    private val markers by lazy { context.getSharedPreferences("notification_poll_markers", android.content.Context.MODE_PRIVATE) }
    private suspend fun isRegistered(session: AccountSession) = sessions().any { it.hasSameCredentials(session) }
    private val delivery by lazy {
        NotificationDeliveryCoordinator(
            read = { sessionId ->
                val stored = org.json.JSONArray(seenStore.getString(sessionId, "[]"))
                (0 until stored.length()).map { stored.getString(it) }
            },
            write = { sessionId, ids ->
                seenStore.edit().putString(sessionId, org.json.JSONArray(ids).toString()).commit()
                Unit
            },
        )
    }
    private fun canPostNotifications(): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED)

    suspend fun showNotification(
        session: AccountSession,
        notification: TimelineNotification,
        isCurrent: suspend () -> Boolean = { true },
    ): Unit = kotlinx.coroutines.withContext(Dispatchers.IO) {
        if (notification.isFollowedNotification) return@withContext
        NotificationPollingScheduler.ensureNotificationChannel(context)
        val accountName = notification.account.displayName.ifBlank { notification.account.accountName }
        val title = context.getString(notificationTitleRes(notification.type), accountName)
        val statusText = notification.status?.contentHtml.orEmpty().toPlainText()
        val body = statusText.ifBlank {
            "@${notification.account.accountName} · ${session.instanceUrl.removePrefix("https://")}"
        }
        showContent(session, notification.id, title, body, notification.account.avatarUrl) { isCurrent() }
    }

    suspend fun showPush(session: AccountSession, notification: PushNotification, isCurrent: suspend () -> Boolean) {
        if (notification.type == FOLLOWED_NOTIFICATION_TYPE) return
        showContent(
            session, notification.id,
            notification.title ?: context.getString(R.string.notification_push_reaction_default_title),
            notification.body, notification.icon.orEmpty(), isCurrent,
        )
    }

    suspend fun dismissForAccount(sessionId: String): Unit = kotlinx.coroutines.withContext(Dispatchers.IO) {
        if (sessionId.isBlank()) return@withContext
        val manager = context.getSystemService(NotificationManager::class.java)
        try {
            manager.activeNotifications
                .filter { it.notification.group == notificationGroup(sessionId) }
                .forEach { manager.cancel(it.tag, it.id) }
        } catch (_: SecurityException) {
            // Notification access can change while opening the account.
        }
    }

    suspend fun dismissRead(sessionId: String, notificationIds: Set<String>): Unit = kotlinx.coroutines.withContext(Dispatchers.IO) {
        if (sessionId.isBlank() || notificationIds.isEmpty()) return@withContext
        delivery.acknowledge(sessionId, notificationIds, isCurrent = { sessions().any { it.sessionId == sessionId } }) {
            val manager = context.getSystemService(NotificationManager::class.java)
            notificationIds.forEach { manager.cancel("$sessionId:$it", 0) }
        }
    }

    suspend fun deleteAccount(sessionId: String): Unit = kotlinx.coroutines.withContext(Dispatchers.IO) {
        delivery.removeAccount {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.activeNotifications.filter { it.notification.group == notificationGroup(sessionId) }
                .forEach { manager.cancel(it.tag, it.id) }
            check(seenStore.edit().remove(sessionId).commit()) { "通知履歴を削除できません" }
            check(markers.edit().remove("last_notification_$sessionId").commit()) { "通知の取得位置を削除できません" }
        }
    }

    suspend fun writePollingMarker(session: AccountSession, id: String) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        delivery.updateIfCurrent({ isRegistered(session) }) {
            check(markers.edit().putString("last_notification_${session.sessionId}", id).commit())
        }
    }

    private suspend fun showContent(session: AccountSession, id: String, title: String, body: String, avatarUrl: String,
        isCurrent: suspend () -> Boolean,
    ): Unit = kotlinx.coroutines.withContext(Dispatchers.IO) {
        NotificationPollingScheduler.ensureNotificationChannel(context)
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            NotificationOpenIntent.create(context, session.sessionId, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notificationTag = "${session.sessionId}:$id"
        fun buildNotification(largeIcon: Bitmap? = null) =
            NotificationCompat.Builder(context, NotificationPollingScheduler.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .apply { if (largeIcon != null) setLargeIcon(largeIcon) }
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(pendingIntent)
                .setCategory(NotificationCompat.CATEGORY_SOCIAL)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setGroup(notificationGroup(session.sessionId))
                .build()

        val posted = delivery.deliver(session.sessionId, id, isCurrent = { canPostNotifications() && isRegistered(session) && isCurrent() }) {
            try {
                NotificationManagerCompat.from(context).notify(notificationTag, 0, buildNotification())
                true
            } catch (_: SecurityException) {
                // The user can revoke notification permission after the request starts.
                false
            }
        }
        if (!posted) return@withContext

        // Post promptly, then enrich the same notification without alerting twice.
        val avatar = loadAvatarIcon(avatarUrl) ?: return@withContext
        if (!canPostNotifications() || !isCurrent()) return@withContext
        delivery.updateVisibleNotification {
            if (!isRegistered(session) || !isCurrent()) return@updateVisibleNotification
            val isStillVisible = try {
                context.getSystemService(NotificationManager::class.java)
                    .activeNotifications
                    .any { it.tag == notificationTag && it.id == 0 }
            } catch (_: SecurityException) {
                false
            }
            if (!isStillVisible) return@updateVisibleNotification
            try {
                NotificationManagerCompat.from(context).notify(notificationTag, 0, buildNotification(avatar))
            } catch (_: SecurityException) {
                // The user can revoke notification permission while the avatar is loading.
            }
        }
    }

    private suspend fun loadAvatarIcon(url: String): Bitmap? {
        if (url.toHttpUrlOrNull()?.isHttps != true) return null
        return try {
            withTimeoutOrNull(5_000) {
                val request = AvatarImages.get(context).request(url).newBuilder()
                    .size(AVATAR_ICON_SIZE).allowHardware(false).build()
                val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult
                    ?: return@withTimeoutOrNull null
                val image = result.image
                if (image.width <= AVATAR_ICON_SIZE && image.height <= AVATAR_ICON_SIZE) image.toBitmap()
                else image.toBitmap(AVATAR_ICON_SIZE, AVATAR_ICON_SIZE)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    private fun String.toPlainText(): String = Html.fromHtml(
        this,
        Html.FROM_HTML_MODE_COMPACT,
    ).toString().trim().take(MAX_BODY_LENGTH)

    private companion object {
        fun notificationGroup(sessionId: String) = "mastodon_$sessionId"
        const val MAX_BODY_LENGTH = 240
        const val AVATAR_ICON_SIZE = 128
    }
}
