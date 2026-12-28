package takagi.ru.monica.webdav

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class MdbxTransientUploadException(status: Int) : IOException("MDBX upload failed: HTTP $status")

// Resume the coordinator from its durable cursor, never retry a raw PUT with an unknown outcome.
internal fun mdbxUploadResumeDelayMillis(failure: IOException): Long? {
    val error = WebDavErrorClassifier.classify(failure)
    val cause = error.cause
    if (error.kind == WebDavErrorKind.RateLimited) return null
    if (cause is MdbxTransientUploadException) return 250L
    if (!isMdbxDisconnect(cause)) return null
    // A dropped response can be checked promptly. Give an unreachable network time to recover.
    return when (error.kind) {
        WebDavErrorKind.NetworkUnreachable, WebDavErrorKind.Timeout -> 1_000L
        else -> 150L
    }
}

private fun isMdbxDisconnect(cause: Throwable?) = cause is java.net.SocketException ||
    cause is java.net.SocketTimeoutException || cause is java.net.UnknownHostException || cause is java.io.EOFException

/** Resume a failed MDBX transport operation, preserving its immutable/conditional write intent. */
internal class MdbxWebDavRetry(
    private val host: String,
    private val remainingBackoff: (String) -> Long = { WebDavBackoffState.suggestedWaitMillis(it) },
    private val wait: suspend (Long) -> Unit = { delay(it) }
) {
    // One instance belongs to one transport/sync. Many files must not each
    // restart the retry allowance and repeatedly hit the same throttled host.
    private var retries = 0
    private var waited = 0L
    private var retriedDisconnect = false

    suspend fun <T> run(recheckAfterDisconnect: Boolean = false, operation: suspend () -> T): T {
        while (true) {
            currentCoroutineContext().ensureActive()
            try {
                return operation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                wait(reserveRetry(error, recheckAfterDisconnect))
            }
        }
    }

    // Reserve before suspending so concurrent directory reads share the same limits.
    @Synchronized
    private fun reserveRetry(error: Exception, recheckAfterDisconnect: Boolean): Long {
        val classified = WebDavErrorClassifier.classify(error)
        if (retries >= 2) throw error
        if (classified.kind != WebDavErrorKind.RateLimited) {
            // Only metadata and atomic downloads opt in. Directory creation starts with a fresh
            // PROPFIND, so a lost MKCOL reply never implies another MKCOL is needed.
            if (!recheckAfterDisconnect || retriedDisconnect || !isMdbxDisconnect(classified.cause)) throw error
            retriedDisconnect = true
        }
        val backoff = maxOf(classified.retryAfterMillis ?: 0L, remainingBackoff(host), 1_000L)
        // Never shorten Retry-After or park an interactive sync for an unbounded period.
        if (backoff > 30_000L - waited) throw error
        waited += backoff
        retries++
        return backoff
    }
}
