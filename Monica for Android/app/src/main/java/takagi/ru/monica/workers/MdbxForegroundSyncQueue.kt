package takagi.ru.monica.workers

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One active attempt and at most one follow-up per vault. Durable workers own retries. */
internal class MdbxForegroundSyncQueue(private val scope: CoroutineScope, private val settleMillis: Long = 300) {
    private class Pending(var next: (suspend () -> Unit)?)
    private val pending = mutableMapOf<Long, Pending>()

    fun enqueue(id: Long, action: suspend () -> Unit) {
        synchronized(pending) {
            pending[id]?.let { it.next = action; return }
            val request = Pending(action)
            pending[id] = request
            scope.launch {
                try {
                    do {
                        delay(settleMillis)
                        val next = synchronized(pending) { request.next.also { request.next = null } }
                        try { next?.invoke() }
                        catch (cancelled: CancellationException) { throw cancelled }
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
            }
        }
    }
}
