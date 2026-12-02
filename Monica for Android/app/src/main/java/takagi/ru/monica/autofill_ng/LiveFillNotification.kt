package takagi.ru.monica.autofill_ng

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import takagi.ru.monica.R
import takagi.ru.monica.notifications.LiveUpdateNotifications
import java.util.UUID

/** The system owns the destination and all writes. The notification holds no form or vault data. */
internal object LiveFillNotification {
    const val CHANNEL = "live_form_autofill"
    private const val ID = 9531
    private const val TIMEOUT = 30_000L

    private var activeToken: Uri? = null
    private var pendingTap: PendingIntent? = null
    private var receiver: BroadcastReceiver? = null
    private val handler = Handler(Looper.getMainLooper())
    private var expiry: Runnable? = null

    fun show(context: Context) {
        val app = context.applicationContext
        clear(app)
        val manager = app.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled() || LiveUpdateNotifications.isDeviceLocked(app)) return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, app.getString(R.string.live_notification_fill),
            NotificationManager.IMPORTANCE_HIGH))
        if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return

        val token = UUID.randomUUID().toString()
        val intent = Intent(app, LiveFillReturnActivity::class.java)
            .setData(Uri.fromParts("monica-live-fill", token, null))
        val tap = PendingIntent.getActivity(app, ID, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
        val notification = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_key)
            .setContentTitle(app.getString(R.string.live_notification_prompt))
            .setContentText(app.getString(R.string.live_notification_action))
            .setContentIntent(tap).setAutoCancel(true).setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET).setTimeoutAfter(TIMEOUT).build()
        activeToken = intent.data
        pendingTap = tap
        receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = clear(app)
        }.also { ContextCompat.registerReceiver(app, it, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED) }
        expiry = Runnable { clear(app) }.also { handler.postDelayed(it, TIMEOUT) }
        try {
            manager.notify(ID, LiveUpdateNotifications.enhance(app, notification, app.getString(R.string.autofill)))
        } catch (_: SecurityException) {
            clear(app)
        }
    }

    // Main looper, including when the service is unbound between two requests.
    fun clear(context: Context) {
        val app = context.applicationContext
        if (pendingTap == null) return
        activeToken = null
        pendingTap?.cancel()
        pendingTap = null
        expiry?.let(handler::removeCallbacks)
        expiry = null
        receiver?.let(app::unregisterReceiver)
        receiver = null
        app.getSystemService(NotificationManager::class.java).cancel(ID)
    }

    fun consume(context: Context, token: Uri?) {
        if (token == null || token != activeToken) return
        clear(context)
    }
}

/** Dismiss the shade so Android can show the original form's suggestions again. */
class LiveFillReturnActivity : Activity() {
    override fun onResume() {
        super.onResume()
        LiveFillNotification.consume(this, intent.data)
        finish()
    }
}
