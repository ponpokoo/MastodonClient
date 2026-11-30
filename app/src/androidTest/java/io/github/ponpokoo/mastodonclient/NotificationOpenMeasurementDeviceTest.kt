package io.github.ponpokoo.mastodonclient

import androidx.test.platform.app.InstrumentationRegistry
import io.github.ponpokoo.mastodonclient.core.preferences.AccountPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.BottomTabBarStyle
import io.github.ponpokoo.mastodonclient.core.preferences.StreamingPolicy
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.core.security.SecureAuthStore
import io.github.ponpokoo.mastodonclient.data.local.BrowsingDatabase
import io.github.ponpokoo.mastodonclient.data.local.RoomNotificationLocalDataSource
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.domain.model.TimelineNotification
import io.github.ponpokoo.mastodonclient.domain.model.hasSameCredentials
import io.github.ponpokoo.mastodonclient.notification.SystemNotificationDataSource
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test

class NotificationOpenMeasurementDeviceTest {
    @Test fun seedAndPostNotificationForManualTap() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("measureNotificationOpen") == "true")
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val auth = SecureAuthStore(context)
            val first = session("a")
            val second = session("b")
            check(auth.getSessions().all { it.hasSameCredentials(first) || it.hasSameCredentials(second) }) {
                "Use a dedicated QA installation"
            }
            val target = when (args.getString("targetAccount", "a")) {
                "a" -> first
                "b" -> second
                else -> error("Unknown fixture account")
            }
            val targetId = requireNotNull(args.getString("notificationId"))
            require(targetId.matches(Regex("qa-[0-9]+")))

            val preferences = UserPreferencesStore(context)
            preferences.setSimpleNotificationsEnabled(false)
            preferences.setForegroundNotificationsEnabled(false)
            preferences.completeWelcomeGuide(BuildConfig.VERSION_CODE)
            preferences.dismissUpdateNotice(BuildConfig.VERSION_CODE)
            args.getString("bottomTabBarStyle")?.let { preferences.setBottomTabBarStyle(BottomTabBarStyle.valueOf(it)) }

            val cache = RoomNotificationLocalDataSource(BrowsingDatabase.get(context)) { session ->
                auth.getSessions().any { it.hasSameCredentials(session) }
            }
            for (account in listOf(first, second)) {
                auth.saveSession(account)
                preferences.setAccountPreferences(account.sessionId, AccountPreferences(streaming = StreamingPolicy.Off))
                val seedRows = account != target || args.getString("seedCache", "true") == "true"
                cache.write(account, if (seedRows) (1..8).map {
                    event("old-${account.sessionId}-$it", "Cached ${account.sessionId} $it", "2026-11-29T00:00:00Z")
                } else emptyList())
            }
            auth.setActiveSession(first.sessionId)
            val systemNotifications = SystemNotificationDataSource(context)
            systemNotifications.dismissForAccount(first.sessionId)
            systemNotifications.dismissForAccount(second.sessionId)
            systemNotifications.showNotification(target, event(targetId, "Nagisa QA $targetId", "2026-11-30T00:00:00Z"))
            check(context.getSystemService(android.app.NotificationManager::class.java).activeNotifications.isNotEmpty()) {
                "Grant POST_NOTIFICATIONS to the QA installation"
            }
        }
    }

    private fun event(id: String, name: String, date: String) =
        TimelineNotification(id, "follow", date, StatusAuthor("sender-$id", name, "sender-$id", ""), null)

    private fun session(id: String) =
        AccountSession(id, "http://127.0.0.1:10442", "account-$id", "qa-$id", "QA $id", "", "fixture-$id")
}
