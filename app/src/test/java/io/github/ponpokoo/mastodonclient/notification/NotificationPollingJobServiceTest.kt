package io.github.ponpokoo.mastodonclient.notification

import io.github.ponpokoo.mastodonclient.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationPollingJobServiceTest {
    @Test
    fun foregroundSettingControlsPeriodicNotificationDisplayOnlyWhileAppIsVisible() {
        assertFalse(canShowPolledNotification(isForeground = true, foregroundNotificationsEnabled = false))
        assertTrue(canShowPolledNotification(isForeground = true, foregroundNotificationsEnabled = true))
        assertTrue(canShowPolledNotification(isForeground = false, foregroundNotificationsEnabled = false))
    }

    @Test
    fun mapsKnownNotificationTypesToTitleResources() {
        assertEquals(R.string.notification_title_mention, notificationTitleRes("mention"))
        assertEquals(R.string.notification_title_boost, notificationTitleRes("reblog"))
        assertEquals(R.string.notification_title_reaction, notificationTitleRes("emoji_reaction"))
        assertEquals(R.string.notification_title_reaction, notificationTitleRes("pleroma:emoji_reaction"))
    }

    @Test
    fun mapsUnknownNotificationTypeToFallbackTitle() {
        assertEquals(
            R.string.notification_title_unknown,
            notificationTitleRes("future_type"),
        )
    }
}
