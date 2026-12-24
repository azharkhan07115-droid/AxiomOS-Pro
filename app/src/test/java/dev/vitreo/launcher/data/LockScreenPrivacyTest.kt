package dev.vitreo.launcher.data

import android.app.Notification
import android.service.notification.NotificationListenerService
import dev.vitreo.launcher.core.LockScreenSettings
import org.junit.Assert.*
import org.junit.Test

class LockScreenPrivacyTest {
    @Test fun lockCardsNeverCarryPrivateFieldsAndExcludeAppAndChannelSecrets() {
        fun notice(
            key: String,
            visibility: Int = Notification.VISIBILITY_PRIVATE,
            channel: Int = NotificationListenerService.Ranking.VISIBILITY_NO_OVERRIDE,
        ) = Notice(
            key, "dev.example", "Example", "Secret title", "Secret body",
            1, false, null, visibility = visibility, channelVisibility = channel,
        )
        val cards = lockNotices(listOf(
            notice("a"),
            notice("b"),
            notice("secret", Notification.VISIBILITY_SECRET),
            notice("channel", channel = Notification.VISIBILITY_SECRET),
        ))
        assertEquals(1, cards.size)
        assertEquals(2, cards.single().count)
        assertFalse(cards.toString().contains("Secret"))
        assertEquals(
            setOf("key", "app", "count", "time", "packageName", "appIcon"),
            LockNotice::class.java.declaredFields
                .filter { !it.isSynthetic && !java.lang.reflect.Modifier.isStatic(it.modifiers) }
                .map { it.name }.toSet(),
        )
    }

    @Test fun lockIdleAndNotificationsHaveSafeLegacyDefaultsAndBounds() {
        assertEquals(10, LockScreenSettings(idleTimeoutSeconds = -1).sanitized().idleTimeoutSeconds)
        assertTrue(LockScreenCodec.decode(null).showNotifications)
        val options = LockScreenSettings(showNotifications = false, idleTimeoutSeconds = 5)
        assertEquals(options, LockScreenCodec.decode(LockScreenCodec.encode(options)))
    }
}
