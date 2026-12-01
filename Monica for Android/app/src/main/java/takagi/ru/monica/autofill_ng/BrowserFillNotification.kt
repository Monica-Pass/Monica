package takagi.ru.monica.autofill_ng

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import takagi.ru.monica.R

internal object BrowserFillNotification {
    const val EXTRA = "browser_notification_session"
    const val DISMISS = "takagi.ru.monica.BROWSER_NOTIFICATION_DISMISSED"
    private const val ID = 9531
    private const val CHANNEL = "browser_login_form"
    const val TIMEOUT = 30_000L

    fun available(context: Context): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(NotificationChannel(CHANNEL,
            context.getString(R.string.browser_notification_fill), NotificationManager.IMPORTANCE_LOW))
        return NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            nm.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun visible(context: Context) = available(context) &&
        context.getSystemService(NotificationManager::class.java).activeNotifications.any { it.id == ID }

    fun show(context: Context, token: String): Boolean = runCatching {
        if (!available(context)) return false
        // Only the opaque handle crosses SystemUI. Resolve the actual target in this process.
        val intent = Intent(context, AutofillPickerActivityV2::class.java)
            .setData(Uri.fromParts("monica-browser-fill", token, null))
            .putExtra(EXTRA, token).putExtra(AutofillPickerActivityV2.EXTRA_MANUAL_MODE, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pending = PendingIntent.getActivity(context, ID, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
        val dismissed = PendingIntent.getBroadcast(context, ID,
            Intent(DISMISS).setPackage(context.packageName).setData(intent.data),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_key)
            .setContentTitle(context.getString(R.string.browser_notification_prompt))
            .setContentText(context.getString(R.string.browser_notification_action))
            .setContentIntent(pending).setDeleteIntent(dismissed).setOnlyAlertOnce(true).setSilent(true).setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET).setTimeoutAfter(TIMEOUT).build()
        context.getSystemService(NotificationManager::class.java).notify(ID, notification)
        true
    }.getOrDefault(false)

    fun dismiss(context: Context) = context.getSystemService(NotificationManager::class.java).cancel(ID)
}
