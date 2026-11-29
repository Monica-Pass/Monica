package takagi.ru.monica.autofill_ng

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class AutofillSaveCandidateScanTest {
    @Test fun pendingEmptyScanIsNotAConclusiveNoMatch() {
        assertTrue(AutofillSaveCandidateScan(loading = true).requiresReview)
        assertFalse(AutofillSaveCandidateScan().requiresReview)
    }

    @Test fun impossibleMatchRequestsDoNotNeedVaultReads() {
        assertFalse(AutofillSaveMatchPolicy.canMatch("", "app", "https://native.example"))
        assertFalse(AutofillSaveMatchPolicy.canMatch("user", "app", "file:///invalid"))
        assertFalse(AutofillSaveMatchPolicy.canMatch("user", "", ""))
        assertTrue(AutofillSaveMatchPolicy.canMatch("user", "app", ""))
        assertTrue(AutofillSaveMatchPolicy.canMatch("user", "", "https://native.example"))
    }

    @Test fun failedScanCannotMeanNoMatchAndRetryCanRecover() = runBlocking {
        val failed = scanAutofillSaveCandidates({ true }) { throw IllegalStateException("synthetic failure") }
        assertTrue(failed.requiresReview)
        assertTrue(failed.failed)
        val retried = scanAutofillSaveCandidates({ true }) { AutofillSaveCandidateScan() }
        assertFalse(retried.requiresReview)
    }

    @Test fun partialFailureKeepsReadableMatchesAndRequiresReview() = runBlocking {
        val match = AutofillSaveCandidate(1, "Synthetic", "account", "Readable")
        val result = scanAutofillSaveCandidates({ true }) {
            AutofillSaveCandidateScan(listOf(match), unavailableSources = listOf("Unavailable"))
        }
        assertEquals(listOf(match), result.candidates)
        assertTrue(result.incomplete)
        assertTrue(result.requiresReview)
    }

    @Test fun cancellationIsNeverRenderedAsFailedOrEmptyScan() = runBlocking {
        try {
            scanAutofillSaveCandidates({ true }) { throw CancellationException("synthetic cancellation") }
            fail("Cancellation must propagate")
        } catch (_: CancellationException) { }
    }

    @Test fun revokedDuringReadCannotPublishLateMatches() = runBlocking {
        var authorized = true
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var published = false
        val request = launch {
            scanAutofillSaveCandidates({ authorized }) {
                started.complete(Unit); release.await(); AutofillSaveCandidateScan()
            }
            published = true
        }
        started.await(); authorized = false; release.complete(Unit); request.join()
        assertTrue(request.isCancelled)
        assertFalse(published)
    }

    @Test fun cancelledJobCannotPublishAfterNonCancellableReadReturns() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var published = false
        val request = launch {
            scanAutofillSaveCandidates({ true }) {
                withContext(NonCancellable) { started.complete(Unit); release.await() }
                AutofillSaveCandidateScan()
            }
            published = true
        }
        started.await(); request.cancel(); release.complete(Unit); request.join()
        assertFalse(published)
    }
}
