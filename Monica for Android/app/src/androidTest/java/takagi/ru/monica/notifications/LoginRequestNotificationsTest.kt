package takagi.ru.monica.notifications

import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.R

@RunWith(AndroidJUnit4::class)
class LoginRequestNotificationsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val manager = checkNotNull(context.getSystemService(NotificationManager::class.java))

    @Test
    fun loginRequestsStayPrivateUpdateInPlaceAndCancelIndependently() {
        assertTrue("Enable notifications for ${context.packageName}", manager.areNotificationsEnabled())
        assertEquals(Build.VERSION.SDK_INT >= 36, LiveUpdateNotifications.isSupported())
        val requestLive = Build.VERSION.SDK_INT >= 36 && manager.canPostPromotedNotifications()
        assertEquals(requestLive, LiveUpdateNotifications.canPostPromotedNotifications(context))

        val bitwardenTag = "fixture-bitwarden-${UUID.randomUUID()}"
        val steamTag = "fixture-steam-${UUID.randomUUID()}"
        try {
            LoginRequestNotifications.post(context, LoginService.Bitwarden, bitwardenTag)
            LoginRequestNotifications.post(context, LoginService.Steam, steamTag)
            val bitwarden = awaitPosted(bitwardenTag)
            val steam = awaitPosted(steamTag)
            assertPrivateRequest(bitwarden.notification, "bitwarden_login_requests", R.string.filter_bitwarden, requestLive)
            assertPrivateRequest(steam.notification, "steam_login_requests", R.string.nav_steam, requestLive)
            assertNotEquals(bitwarden.notification.contentIntent, steam.notification.contentIntent)

            LoginRequestNotifications.post(context, LoginService.Bitwarden, bitwardenTag)
            val updated = awaitPosted(bitwardenTag, bitwarden.postTime)
            assertEquals(bitwarden.key, updated.key)
            assertEquals(bitwarden.notification.contentIntent, updated.notification.contentIntent)
            assertPrivateRequest(updated.notification, "bitwarden_login_requests", R.string.filter_bitwarden, requestLive)
            assertEquals(steam.key, active(steamTag).single().key)

            if (InstrumentationRegistry.getArguments().getString("capture") == "true") {
                SystemClock.sleep(15_000L)
            }

            LoginRequestNotifications.cancel(context, bitwardenTag)
            await("Bitwarden cancellation") { active(bitwardenTag).isEmpty() }
            assertEquals(steam.key, active(steamTag).single().key)
            LoginRequestNotifications.cancel(context, steamTag)
            await("Steam cancellation") { active(steamTag).isEmpty() }
        } finally {
            LoginRequestNotifications.cancel(context, bitwardenTag)
            LoginRequestNotifications.cancel(context, steamTag)
        }
    }

    private fun active(tag: String) = manager.activeNotifications.filter { it.tag == tag }

    private fun awaitPosted(tag: String, previousPostTime: Long = 0L): StatusBarNotification {
        await("a single new notification for $tag") {
            val current = active(tag).singleOrNull() ?: return@await false
            current.postTime > previousPostTime
        }
        return active(tag).single()
    }

    private fun await(description: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 5_000L
        while (!condition()) {
            assertTrue("Timed out waiting for $description", SystemClock.elapsedRealtime() < deadline)
            SystemClock.sleep(40L)
        }
    }

    private fun assertPrivateRequest(notification: Notification, channel: String, labelId: Int, requestLive: Boolean) {
        val label = context.getString(labelId)
        val extras = notification.extras
        assertEquals(channel, notification.channelId)
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        assertEquals(context.getString(R.string.login_request_service, label), extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals(context.getString(R.string.login_review_hint), extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
        assertNull(extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
        assertNull(extras.getCharSequence(Notification.EXTRA_BIG_TEXT))
        assertTrue(notification.actions.isNullOrEmpty())
        assertNotNull(notification.contentIntent)
        assertTrue(notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
        assertTrue(notification.flags and Notification.FLAG_AUTO_CANCEL != 0)
        assertEquals(300_000L, notification.timeoutAfter)
        assertEquals(requestLive, extras.getBoolean(LiveUpdateNotifications.REQUEST_PROMOTED_ONGOING))
        assertEquals(requestLive, notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        if (Build.VERSION.SDK_INT >= 36) {
            assertEquals(if (requestLive) label.take(7) else null, notification.shortCriticalText?.toString())
        }
    }
}
