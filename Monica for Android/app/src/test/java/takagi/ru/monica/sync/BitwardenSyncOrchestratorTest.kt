package takagi.ru.monica.sync

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import takagi.ru.monica.localization.xmlTestStrings
import org.junit.Test
import takagi.ru.monica.bitwarden.sync.BitwardenSyncOrchestrator
import takagi.ru.monica.bitwarden.sync.NetworkGateResult
import takagi.ru.monica.bitwarden.sync.SyncExecutionOutcome
import takagi.ru.monica.bitwarden.sync.SyncManagerConfig
import takagi.ru.monica.bitwarden.sync.SyncTriggerReason

class BitwardenSyncOrchestratorTest {
    @Test
    fun cancelledWaiterDoesNotScheduleAnUnrelatedRetry() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val orchestrator = BitwardenSyncOrchestrator(
            strings = xmlTestStrings("en"), scope = this,
            isAutoSyncEnabled = { true }, checkNetwork = { NetworkGateResult.ALLOWED },
            isVaultUnlocked = { true },
            executeSync = { _, _ -> entered.complete(Unit); awaitCancellation() }
        )
        val waiter = orchestrator.requestSync(7L, SyncTriggerReason.MANUAL)
        withTimeout(5_000) { entered.await() }
        waiter.cancelAndJoin()
        val status = orchestrator.statusByVault.value.getValue(7L)
        assertEquals(false, status.isRunning)
        assertEquals(null, status.nextRetryAt)
        assertEquals(null, status.lastError)
        assertEquals(null, status.lastSuccessAt)
    }

    @Test
    fun mergedNotificationPreservesFailureAndDoesNotThrottleNextPageSync() = runBlocking {
        val count = AtomicInteger()
        val orchestrator = BitwardenSyncOrchestrator(
            strings = xmlTestStrings("en"), scope = this,
            isAutoSyncEnabled = { true }, checkNetwork = { NetworkGateResult.ALLOWED },
            isVaultUnlocked = { true }, nowProvider = { 100_000L },
            executeSync = { _, _ ->
                when (count.incrementAndGet()) {
                    1 -> SyncExecutionOutcome.FatalError("Previous failure")
                    2 -> SyncExecutionOutcome.NotExecuted
                    else -> SyncExecutionOutcome.Success(2, 2, 0, 0, 0)
                }
            }
        )
        orchestrator.requestSync(7L, SyncTriggerReason.MANUAL).join()
        orchestrator.requestSync(7L, SyncTriggerReason.REMOTE_NOTIFICATION).join()
        val status = orchestrator.statusByVault.value.getValue(7L)
        assertEquals("Previous failure", status.lastError)
        assertEquals(null, status.lastSuccessAt)
        assertEquals(false, status.isRunning)
        orchestrator.requestSync(7L, SyncTriggerReason.PAGE_ENTER).join()
        assertEquals(3, count.get())
        assertEquals(100_000L, orchestrator.statusByVault.value.getValue(7L).lastSuccessAt)
    }


    @Test
    fun pendingPageEnterWhileSyncingDoesNotBypassThrottleAfterSuccess() = runBlocking {
        val job = Job()
        val syncCount = AtomicInteger(0)
        var nowMs = 100_000L
        val firstStarted = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()

        val orchestrator = BitwardenSyncOrchestrator(
            strings = xmlTestStrings("en"),
            scope = CoroutineScope(coroutineContext + job),
            config = SyncManagerConfig(
                pageEnterThrottleMs = 45_000L,
                appResumeThrottleMs = 60_000L
            ),
            isAutoSyncEnabled = { true },
            checkNetwork = { NetworkGateResult.ALLOWED },
            isVaultUnlocked = { true },
            executeSync = { _, _ ->
                syncCount.incrementAndGet()
                firstStarted.complete(Unit)
                releaseFirst.await()
                SyncExecutionOutcome.Success(
                    appliedChangeCount = 0,
                    availableOfflineCount = 0,
                    conflictCount = 0,
                    uploadFailedCount = 0,
                    skippedDueToLocalDirtyCount = 0
                )
            },
            nowProvider = { nowMs }
        )

        try {
            orchestrator.requestSync(vaultId = 7L, reason = SyncTriggerReason.PAGE_ENTER)
            withTimeout(1_000L) { firstStarted.await() }

            nowMs += 3_000L
            orchestrator.requestSync(vaultId = 7L, reason = SyncTriggerReason.PAGE_ENTER)
            releaseFirst.complete(Unit)
            repeat(8) { yield() }
            delay(50L)

            assertEquals(
                "A page-enter request queued behind a running sync must not force a second full sync immediately after success.",
                1,
                syncCount.get()
            )
        } finally {
            job.cancel()
        }
    }

    @Test
    fun pendingLocalMutationWhileSyncingStillRunsAfterCurrentSync() = runBlocking {
        val job = Job()
        val syncCount = AtomicInteger(0)
        var nowMs = 100_000L
        val firstStarted = CompletableDeferred<Unit>()
        val secondStarted = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        val releaseSecond = CompletableDeferred<Unit>()

        val orchestrator = BitwardenSyncOrchestrator(
            strings = xmlTestStrings("en"),
            scope = CoroutineScope(coroutineContext + job),
            config = SyncManagerConfig(
                pageEnterThrottleMs = 45_000L,
                appResumeThrottleMs = 60_000L,
                localMutationDebounceMs = 1L
            ),
            isAutoSyncEnabled = { true },
            checkNetwork = { NetworkGateResult.ALLOWED },
            isVaultUnlocked = { true },
            executeSync = { _, _ ->
                when (syncCount.incrementAndGet()) {
                    1 -> {
                        firstStarted.complete(Unit)
                        releaseFirst.await()
                    }
                    2 -> {
                        secondStarted.complete(Unit)
                        releaseSecond.await()
                    }
                }
                SyncExecutionOutcome.Success(
                    appliedChangeCount = 0,
                    availableOfflineCount = 0,
                    conflictCount = 0,
                    uploadFailedCount = 0,
                    skippedDueToLocalDirtyCount = 0
                )
            },
            nowProvider = { nowMs }
        )

        try {
            orchestrator.requestSync(vaultId = 7L, reason = SyncTriggerReason.PAGE_ENTER)
            withTimeout(1_000L) { firstStarted.await() }

            nowMs += 3_000L
            orchestrator.requestSync(vaultId = 7L, reason = SyncTriggerReason.LOCAL_MUTATION)
            delay(20L)
            releaseFirst.complete(Unit)

            withTimeout(1_000L) { secondStarted.await() }
            releaseSecond.complete(Unit)
            repeat(8) { yield() }

            assertEquals(
                "A local mutation queued behind a running sync must still replay so newly changed data is uploaded.",
                2,
                syncCount.get()
            )
        } finally {
            job.cancel()
        }
    }

    @Test
    fun passiveAutoSyncRunsSeriallyAcrossVaults() = runBlocking {
        val job = Job()
        val running = AtomicInteger(0)
        val maxConcurrent = AtomicInteger(0)
        val startedSecond = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        val finished = AtomicInteger(0)

        val orchestrator = BitwardenSyncOrchestrator(
            strings = xmlTestStrings("en"),
            scope = CoroutineScope(coroutineContext + job),
            config = SyncManagerConfig(
                pageEnterThrottleMs = 1L,
                appResumeThrottleMs = 1L
            ),
            isAutoSyncEnabled = { true },
            checkNetwork = { NetworkGateResult.ALLOWED },
            isVaultUnlocked = { true },
            executeSync = { vaultId, _ ->
                val current = running.incrementAndGet()
                maxConcurrent.accumulateAndGet(current) { a, b -> maxOf(a, b) }
                if (vaultId == 1L) {
                    releaseFirst.await()
                } else {
                    startedSecond.complete(Unit)
                }
                running.decrementAndGet()
                finished.incrementAndGet()
                SyncExecutionOutcome.Success(
                    appliedChangeCount = 0,
                    availableOfflineCount = 0,
                    conflictCount = 0,
                    uploadFailedCount = 0,
                    skippedDueToLocalDirtyCount = 0
                )
            }
        )

        try {
            orchestrator.requestSync(vaultId = 1L, reason = SyncTriggerReason.APP_RESUME)
            delay(30L)
            orchestrator.requestSync(vaultId = 2L, reason = SyncTriggerReason.PERIODIC)
            delay(30L)
            assertEquals(
                "Second vault passive auto-sync must wait while another vault is syncing.",
                false,
                startedSecond.isCompleted
            )
            releaseFirst.complete(Unit)
            withTimeout(1_000L) { startedSecond.await() }
            repeat(10) { yield() }
            delay(50L)

            assertEquals(
                "Passive auto-sync across multiple Bitwarden vaults must never run in parallel.",
                1,
                maxConcurrent.get()
            )
            assertEquals(2, finished.get())
        } finally {
            job.cancel()
        }
    }
}
