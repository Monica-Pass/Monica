package takagi.ru.monica.workers

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** One active attempt and at most one follow-up per vault. Durable workers own retries. */
internal class MdbxForegroundSyncQueue(private val scope: CoroutineScope, private val settleMillis: Long = 300) {
    private class Pending(var next: (suspend () -> Unit)?)
    private val pending = mutableMapOf<Long, Pending>()
    private val active = MutableStateFlow<Set<Long>>(emptySet())
    val activeIds = active.asStateFlow()

    private fun removeLocked(id: Long) {
        pending.remove(id)
        active.value = pending.keys.toSet()
    }

    fun enqueue(id: Long, action: suspend () -> Unit) {
        synchronized(pending) {
            pending[id]?.let { it.next = action; return }
            val request = Pending(action)
            pending[id] = request
            active.value = pending.keys.toSet()
            scope.launch {
                while (true) {
                    delay(settleMillis)
                    val next = synchronized(pending) { checkNotNull(request.next).also { request.next = null } }
                    try {
                        next()
                    } catch (_: CancellationException) {
                        // Only the attempt may have expired. A new session can already be queued.
                        ensureActive()
                    } catch (_: Exception) {
                        // The durable job and native recovery material remain.
                    }
                    synchronized(pending) {
                        if (request.next == null) {
                            // Check and remove atomically so a concurrent enqueue cannot be lost.
                            removeLocked(id)
                            return@launch
                        }
                    }
                }
            }.invokeOnCompletion {
                // Also covers scope cancellation before the coroutine starts.
                synchronized(pending) { if (pending[id] === request) removeLocked(id) }
            }
        }
    }
}
