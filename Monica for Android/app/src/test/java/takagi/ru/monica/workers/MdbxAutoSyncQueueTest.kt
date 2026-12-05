package takagi.ru.monica.workers

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class MdbxAutoSyncQueueTest {
    @Test fun burstDuringRunningSyncHasOneFollowUpAndLaterSaveStartsAgain() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val queue = MdbxForegroundSyncQueue(scope, 0)
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val followUp = CompletableDeferred<Int>()
        try {
            queue.enqueue(1) { entered.complete(Unit); release.await() }
            withTimeout(5_000) { entered.await() }
            repeat(100) { index -> queue.enqueue(1) { assertTrue(followUp.complete(index)) } }
            release.complete(Unit)
            assertEquals(99, withTimeout(5_000) { followUp.await() })
            val later = CompletableDeferred<Unit>()
            queue.enqueue(1) { later.complete(Unit) }
            withTimeout(5_000) { later.await() }
        } finally { scope.cancel() }
    }

    @Test fun failedAttemptStillDrainsSaveMadeWhileItWasRunning() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val queue = MdbxForegroundSyncQueue(scope, 0)
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val recovered = CompletableDeferred<Unit>()
        try {
            queue.enqueue(1) { entered.complete(Unit); release.await(); error("synthetic unavailable provider") }
            withTimeout(5_000) { entered.await() }
            queue.enqueue(1) { recovered.complete(Unit) }
            release.complete(Unit)
            withTimeout(5_000) { recovered.await() }
        } finally { scope.cancel() }
    }

    @Test fun blockedVaultDoesNotBlockOtherVaults() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val queue = MdbxForegroundSyncQueue(scope, 0)
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val other = CompletableDeferred<Unit>()
        try {
            queue.enqueue(1) { entered.complete(Unit); release.await() }
            withTimeout(5_000) { entered.await() }
            queue.enqueue(2) { other.complete(Unit) }
            withTimeout(5_000) { other.await() }
        } finally { scope.cancel() }
    }
}
