package takagi.ru.monica.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import takagi.ru.monica.MainActivity
import takagi.ru.monica.R
import java.util.UUID

internal enum class LoginService(val channel: String, val label: Int) {
    Bitwarden("bitwarden_login_requests", R.string.filter_bitwarden),
    Steam("steam_login_requests", R.string.nav_steam)
}

internal object LoginRequestNotifications {
    private const val ID = 770001
    class Pending(val service: LoginService, val device: String, val account: String, val count: Int = 1)
    private val active = mutableStateMapOf<String, Pending>()
    private val lastOpened = mutableMapOf<LoginService, String>()
    val pending get() = active.values.toList()
    var review by mutableStateOf<String?>(null)
        private set

    fun receive(intent: Intent?) {
        intent?.action?.takeIf { it in active }?.let { review = it }
    }

    fun open(service: LoginService) {
        val tags = active.filterValues { it.service == service }.keys.toList()
        if (tags.isEmpty()) return
        val next = tags[(tags.indexOf(lastOpened[service]) + 1) % tags.size]
        lastOpened[service] = next
        review = next
    }

    fun close(tag: String) {
        if (review == tag) review = null
    }

    @Composable
    fun Observe(request: Pending, autoOpen: Boolean, requestId: String? = null, content: @Composable (() -> Unit) -> Unit) {
        val context = LocalContext.current.applicationContext
        val tag = remember { UUID.randomUUID().toString() }
        var presented by remember(tag, requestId) { mutableStateOf(false) }
        val service = request.service
        DisposableEffect(tag) {
            active[tag] = request
            post(context, service, tag)
            onDispose {
                active.remove(tag)
                if (lastOpened[service] == tag) lastOpened.remove(service)
                close(tag)
                cancel(context, tag)
            }
        }
        SideEffect { if (active[tag] !== request) active[tag] = request }
        LaunchedEffect(tag, requestId, autoOpen, review) {
            if (review == tag) presented = true
            else if (!presented && autoOpen && review == null) {
                presented = true
                review = tag
            }
        }
        if (review == tag) content { close(tag) }
    }

    fun cancel(context: Context, tag: String) {
        runCatching { context.getSystemService(NotificationManager::class.java).cancel(tag, ID) }
    }

    fun post(context: Context, service: LoginService, tag: String) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (!manager.areNotificationsEnabled()) return
            val label = context.getString(service.label)
            val title = context.getString(R.string.login_request_service, label)
            if (Build.VERSION.SDK_INT >= 26) {
                manager.createNotificationChannel(NotificationChannel(service.channel, title, NotificationManager.IMPORTANCE_HIGH))
                if (manager.getNotificationChannel(service.channel)?.importance == NotificationManager.IMPORTANCE_NONE) return
            }
            val intent = Intent(context, MainActivity::class.java).setAction(tag)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val ordinary = NotificationCompat.Builder(context, service.channel)
                .setSmallIcon(R.drawable.ic_key_24dp)
                .setContentTitle(title)
                .setContentText(context.getString(R.string.login_review_hint))
                .setContentIntent(PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE))
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setOnlyAlertOnce(true).setAutoCancel(true).setTimeoutAfter(300_000L).build()
            val preferred = LiveUpdateNotifications.enhance(context, ordinary.clone(), label)
            try {
                manager.notify(tag, ID, preferred)
            } catch (failure: RuntimeException) {
                if (!preferred.extras.getBoolean(LiveUpdateNotifications.REQUEST_PROMOTED_ONGOING)) throw failure
                manager.notify(tag, ID, ordinary)
            }
        }
    }
}
