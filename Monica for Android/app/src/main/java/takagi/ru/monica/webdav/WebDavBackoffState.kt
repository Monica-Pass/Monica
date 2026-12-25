package takagi.ru.monica.webdav

import android.content.Context
import java.security.MessageDigest

/** Only a server Retry-After survives a request. Local retry budgets belong to the job. */
object WebDavBackoffState {
    private val deadlines = mutableMapOf<String, Long>()
    private var context: Context? = null

    @Synchronized
    fun attachPersistence(context: Context) {
        this.context = context.applicationContext
    }

    // Old host-wide deadlines mixed server hints and local penalties and had no account identity.
    private fun persistence() = context?.getSharedPreferences("webdav_retry_after", Context.MODE_PRIVATE)

    private fun storageKey(scope: String): String = MessageDigest.getInstance("SHA-256")
        .digest(scope.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    private fun deadline(key: String): Long = deadlines[key] ?: persistence()?.getLong(key, 0L) ?: 0L

    @Synchronized
    fun recordRateLimit(scope: String, retryAfterMillis: Long? = null, now: Long = System.currentTimeMillis()) {
        if (scope.isEmpty() || retryAfterMillis == null || retryAfterMillis <= 0) return
        val key = storageKey(scope)
        val until = now + retryAfterMillis.coerceAtMost(Long.MAX_VALUE - now)
        if (until <= deadline(key)) return
        deadlines[key] = until
        persistence()?.edit()?.putLong(key, until)?.apply()
    }

    @Synchronized
    fun suggestedWaitMillis(scope: String, now: Long = System.currentTimeMillis()): Long {
        if (scope.isEmpty()) return 0L
        val key = storageKey(scope)
        val until = deadline(key)
        if (until > now) return until - now
        if (until > 0L) {
            deadlines.remove(key)
            persistence()?.edit()?.remove(key)?.apply()
        }
        return 0L
    }

    fun shouldBlock(scope: String, now: Long = System.currentTimeMillis()) = suggestedWaitMillis(scope, now) > 0

    @Synchronized
    internal fun resetForTest() {
        deadlines.clear()
        persistence()?.edit()?.clear()?.apply()
    }
}
