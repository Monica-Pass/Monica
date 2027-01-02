package takagi.ru.monica.workers

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class MdbxAutoSyncQueueTest {
    @Test fun cancelledAttemptDoesNotDropANewerSaveOrEndItsBusyState() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val started = CompletableDeferred<Unit>()
        val cancelFirst = CompletableDeferred<Unit>()
        val saved = CompletableDeferred<Unit>()
        val batch = CompletableDeferred<kotlinx.coroutines.Job>()
        val queue = MdbxForegroundSyncQueue(scope, 0) { id, job ->
            assertEquals(7L, id)
            assertTrue(batch.complete(job))
        }
        try {
            queue.enqueue(7) {
                started.complete(Unit)
                cancelFirst.await()
                throw kotlinx.coroutines.CancellationException("only this attempt")
            }
            withTimeout(5_000) { started.await() }
            queue.enqueue(7) { saved.complete(Unit) }
            cancelFirst.complete(Unit)
            withTimeout(5_000) { batch.await().join() }
            assertTrue(saved.isCompleted)
        } finally { scope.cancel() }
    }

    @Test fun completedDriveScanOnlyCoversTheSameVisibleSessionAndBinding() {
        val scan = MdbxAutoSyncWorker.Companion.VisiblePull(4, 7, 100, retry = false, sourceId = 88)
        assertTrue(scan.covers(4, 7, 10099, retrying = false, drive = true, source = 88))
        assertFalse(scan.covers(4, 7, 10100, retrying = false, drive = true, source = 88))
        assertFalse(scan.covers(4, 7, 150, retrying = true, drive = true, source = 88))
        assertFalse(scan.covers(5, 7, 150, retrying = false, drive = true, source = 88))
        assertFalse(scan.covers(4, 8, 150, retrying = false, drive = true, source = 88))
        assertFalse(scan.covers(4, 7, 150, retrying = false, drive = true, source = 89))
    }

    @Test fun backupWaitsForSameVaultBatchIncludingEditsDuringFailedUpload() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val queue = MdbxForegroundSyncQueue(scope, 0)
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val followUp = CompletableDeferred<Unit>()
        try {
            queue.enqueue(1) { entered.complete(Unit); release.await(); error("synthetic failure") }
            withTimeout(5_000) { entered.await() }
            val backup = async(start = CoroutineStart.UNDISPATCHED) { queue.awaitCurrent(1) }
            withTimeout(5_000) { queue.awaitCurrent(2) }
            assertFalse(backup.isCompleted)
            queue.enqueue(1) { followUp.complete(Unit) }
            release.complete(Unit)
            withTimeout(5_000) { backup.await() }
            assertTrue(followUp.isCompleted)
        } finally { scope.cancel() }
    }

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
