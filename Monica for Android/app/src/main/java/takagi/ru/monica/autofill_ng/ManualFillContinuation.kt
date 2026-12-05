package takagi.ru.monica.autofill_ng

import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import java.util.concurrent.atomic.AtomicLong
import takagi.ru.monica.security.SecurityManager

/** Revocable lifetime for the return from one explicit selection; holds no credentials. */
internal class ManualFillContinuation private constructor(
    private val operation: Long,
    private val generation: Long,
    private val expiresAt: Long,
) {
    fun isCurrent(context: Context): Boolean =
        isAuthorized(context) && SystemClock.elapsedRealtime() < expiresAt

    fun isAuthorized(context: Context): Boolean {
        if (latest.get() != operation) return false
        val valid = SecurityManager.dataReadGeneration.value == generation &&
            context.getSystemService(PowerManager::class.java)?.isInteractive == true &&
            context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false
        if (!valid) latest.compareAndSet(operation, operation + 1)
        return valid
    }

    fun finish() { latest.compareAndSet(operation, operation + 1) }

    companion object {
        const val RETURN_TIMEOUT_MS = 8_000L
        private val latest = AtomicLong()

        fun create(timeoutMillis: Long): ManualFillContinuation = ManualFillContinuation(
            latest.incrementAndGet(), SecurityManager.dataReadGeneration.value,
            SystemClock.elapsedRealtime() + timeoutMillis,
        )

        fun revokeAll() { latest.incrementAndGet() }
    }
}
