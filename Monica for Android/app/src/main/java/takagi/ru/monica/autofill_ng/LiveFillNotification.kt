package takagi.ru.monica.autofill_ng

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
import kotlinx.coroutines.launch

/** One-use notification handle. Target metadata stays in this process; credentials never enter it. */
internal object LiveFillNotification {
    const val CHANNEL = "live_form_autofill"
    private const val ID = 9531
    private const val TIMEOUT = 30_000L

    @Volatile private var activeToken: Uri? = null
    private var request: LiveFillRequest? = null
    private var target: takagi.ru.monica.service.NotificationFillTarget? = null
    private var claimed = false
    @Volatile private var deadline = 0L
    private var returning = false

    const val EXTRA = "live_fill_request"

    private var pendingTap: PendingIntent? = null
    private var receiver: BroadcastReceiver? = null
    private val handler = Handler(Looper.getMainLooper())
    private var expiry: Runnable? = null

    fun show(context: Context, request: LiveFillRequest) {
        val app = context.applicationContext
        clear(app)
        ActiveFillNotificationHelper.dismissNotification(app)
        val manager = app.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled() || LiveUpdateNotifications.isDeviceLocked(app)) return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, app.getString(R.string.live_notification_fill),
            NotificationManager.IMPORTANCE_HIGH))
        if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return

        val token = UUID.randomUUID().toString()
        val intent = Intent(app, AutofillPickerActivityV2::class.java)
            .setData(Uri.fromParts("monica-live-fill", token, null))
            .putExtra(EXTRA, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val tap = PendingIntent.getActivity(app, ID, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
        val notification = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_key)
            .setContentTitle(app.getString(R.string.live_notification_prompt))
            .setContentText(app.getString(R.string.live_notification_action))
            .setContentIntent(tap).setAutoCancel(true).setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET).setTimeoutAfter(TIMEOUT).build()
        activeToken = intent.data
        this.request = request
        target = takagi.ru.monica.service.MonicaAccessibilityService.captureNotificationTarget(request)
        claimed = false
        deadline = android.os.SystemClock.elapsedRealtime() + TIMEOUT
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
    fun clearForField(context: Context, signature: String) {
        if (request?.args?.fieldSignatureKey == signature) clear(context)
    }

    fun clear(context: Context) {
        val app = context.applicationContext
        if (activeToken == null && pendingTap == null) return
        activeToken = null
        request = null
        target = null
        claimed = false
        returning = false
        pendingTap?.cancel()
        pendingTap = null
        expiry?.let(handler::removeCallbacks)
        expiry = null
        receiver?.let(app::unregisterReceiver)
        receiver = null
        app.getSystemService(NotificationManager::class.java).cancel(ID)
    }

    fun claim(context: Context, token: Uri?, restoring: Boolean): AutofillPickerActivityV2.Args? {
        if (!isCurrent(context, token) || (claimed && !restoring)) return null
        if (!claimed) deadline = android.os.SystemClock.elapsedRealtime() + 60_000L
        claimed = true
        pendingTap?.cancel()
        pendingTap = null
        context.getSystemService(NotificationManager::class.java).cancel(ID)
        expiry?.let(handler::removeCallbacks)
        expiry = Runnable { clear(context.applicationContext) }.also {
            handler.postDelayed(it, deadline - android.os.SystemClock.elapsedRealtime())
        }
        return request?.args
    }

    fun isCurrent(context: Context, token: Uri?): Boolean = token != null && token == activeToken &&
        android.os.SystemClock.elapsedRealtime() < deadline && !LiveUpdateNotifications.isDeviceLocked(context) &&
        context.getSystemService(android.os.PowerManager::class.java)?.isInteractive == true

    internal fun hasCurrentOffer(context: Context, packageName: String): Boolean =
        request?.args?.applicationId == packageName && isCurrent(context, activeToken)

    fun close(context: Context, token: Uri?) { if (token != null && token == activeToken) clear(context) }

    /** Android can request suggestions again as the original form regains focus. */
    fun isReturningTo(context: Context, structure: android.app.assist.AssistStructure?): Boolean {
        val form = request ?: return false
        if (!returning || structure == null || !isCurrent(context, activeToken) ||
            structure.activityComponent != form.activity || form.fields.isEmpty()) return false
        val refreshed = LiveFillRequest.from(structure, form.args)
        return refreshed.fields.toSet() == form.fields.toSet() && refreshed.webOrigins == form.webOrigins
    }

    fun observeForeground(context: Context, activeRoot: () -> android.view.accessibility.AccessibilityNodeInfo?) {
        val form = request ?: return
        val root = activeRoot() ?: return
        // Android's autofill dropdown and the notification shade are system windows,
        // not a switch to another application's form.
        if (root.window?.type != android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) return
        when (root.packageName?.toString()) {
            context.packageName, "com.android.systemui", "android" -> Unit
            // The shade and picker temporarily hide the original nodes. Check their identity
            // when writing, after returning to the app, rather than revoking during that transition.
            form.args.applicationId -> Unit
            else -> clear(context)
        }
    }

    fun enqueue(context: Context, token: Uri?, values: Map<android.view.autofill.AutofillId, String>,
        onFilled: () -> Unit, beforeWrite: suspend (() -> Boolean) -> Boolean): Boolean {
        if (!claimed || !isCurrent(context, token)) return false
        val destination = target ?: return false
        val packageName = request?.args?.applicationId ?: return false
        if (returning) return false
        returning = true
        val continuation = ManualFillContinuation.create(ManualFillContinuation.RETURN_TIMEOUT_MS)
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main.immediate).launch {
            try {
                val filled = kotlinx.coroutines.withTimeoutOrNull(ManualFillContinuation.RETURN_TIMEOUT_MS) {
                    while (continuation.isCurrent(context) && isCurrent(context, token)) {
                        val active = takagi.ru.monica.service.MonicaAccessibilityService.getNotificationFillForegroundPackage()
                        // Input focus can return before the original controls are visible again.
                        // Wait only for the captured nodes. Once any write starts, never retry it.
                        if (active == packageName && destination.isCurrent()) {
                            return@withTimeoutOrNull destination.fill(values) {
                                continuation.isCurrent(context) && isCurrent(context, token) &&
                                    beforeWrite { continuation.isCurrent(context) && isCurrent(context, token) } &&
                                    takagi.ru.monica.service.MonicaAccessibilityService.getNotificationFillForegroundPackage() == packageName &&
                                    continuation.isCurrent(context) && isCurrent(context, token)
                            }
                        }
                        if (active != null && active != packageName && active != context.packageName && active != "com.android.systemui") break
                        kotlinx.coroutines.delay(100)
                    }
                    false
                } == true
                if (filled && continuation.isCurrent(context) && isCurrent(context, token)) onFilled()
                if (!filled && continuation.isAuthorized(context)) android.widget.Toast.makeText(context,
                    R.string.autofill_active_fill_target_unavailable, android.widget.Toast.LENGTH_LONG).show()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (continuation.isAuthorized(context)) android.widget.Toast.makeText(context,
                    R.string.autofill_active_fill_target_unavailable, android.widget.Toast.LENGTH_LONG).show()
            } finally {
                continuation.finish()
                close(context, token)
            }
        }
        return true
    }
}
