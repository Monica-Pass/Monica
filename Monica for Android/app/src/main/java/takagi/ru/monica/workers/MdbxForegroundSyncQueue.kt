package takagi.ru.monica.workers

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** One active attempt and at most one follow-up per vault. Durable workers own retries. */
internal class MdbxForegroundSyncQueue(
    private val scope: CoroutineScope,
    private val settleMillis: Long = 300,
    private val onBatchStarted: (Long, Job) -> Unit = { _, _ -> },
) {
    private class Pending(var next: (suspend () -> Unit)?) {
        var job: Job? = null
    }
    private val pending = mutableMapOf<Long, Pending>()

    // Only wait for this vault's current batch. Never hold the monitor while it drains.
    suspend fun awaitCurrent(id: Long) {
        val active = synchronized(pending) { pending[id]?.job }
        active?.join()
    }

    fun enqueue(id: Long, action: suspend () -> Unit) {
        synchronized(pending) {
            pending[id]?.let { it.next = action; return }
            val request = Pending(action)
            pending[id] = request
            request.job = scope.launch {
                try {
                    do {
                        delay(settleMillis)
                        val next = synchronized(pending) { request.next.also { request.next = null } }
                        try { next?.invoke() }
                        catch (_: CancellationException) {
                            // A cancelled attempt must not discard an independent newer save.
                            currentCoroutineContext().ensureActive()
                        }
                        catch (_: Exception) { /* The durable job and native recovery material remain. */ }
                        val again = synchronized(pending) {
                            if (request.next != null) true else {
                                // Remove under the same lock as enqueue, including the final-check race.
                                pending.remove(id)
                                false
                            }
                        }
                    } while (again)
                } finally {
                    synchronized(pending) { if (pending[id] === request) pending.remove(id) }
                }
            }.also { onBatchStarted(id, it) }
        }
    }
}
