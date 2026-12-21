package takagi.ru.monica.webdav

import com.thegrizzlylabs.sardineandroid.impl.SardineException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class MdbxWebDavRetryTest {
    @Test fun slowRecursiveProbeFallsBackWithoutRetryingOrMaskingThrottling() = runBlocking<Unit> {
        var attempts = 0
        val client = okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            attempts++
            assertEquals("infinity", chain.request().header("Depth"))
            assertEquals(2_000_000_000L, chain.call().timeout().timeoutNanos())
            throw java.io.InterruptedIOException("probe timeout")
        }.build()
        val root = "https://example.invalid/streams"
        assertNull(MdbxStreamTree.read(client, root))
        assertEquals(1, attempts)

        val limited = okhttp3.OkHttpClient.Builder().addInterceptor {
            throw RateLimitedIOException("backoff", 60_000L)
        }.build()
        val failure = runCatching { MdbxStreamTree.read(limited, root) }.exceptionOrNull()
        assertTrue(failure is RateLimitedIOException)
    }

    @Test fun repeatedRateLimitsCannotOverflowOrClearAnOutstandingWait() {
        val state = WebDavBackoffState
        val host = "backoff-test.invalid"
        state.resetForTest()
        try {
            repeat(70) { state.recordRateLimit(host, now = 1000L) }
            assertEquals(60000L, state.computeExponentialWait(61))
            state.recordSuccess(host, now = 1001L)
            assertEquals(299999L, state.suggestedWaitMillis(host, now = 1001L))
            state.recordRateLimit(host, Long.MAX_VALUE, 2000L)
            assertEquals(Long.MAX_VALUE - 2000L, state.suggestedWaitMillis(host, now = 2000L))
        } finally { state.resetForTest() }
    }

    @Test fun directoryConnectionTimeoutMayRetryOnceButUnknownWriteOutcomeIsNotReplayed() = runBlocking<Unit> {
        val failure = java.net.SocketTimeoutException("connect timed out")
        val waits = mutableListOf<Long>()
        val retry = MdbxWebDavRetry("fixture", { 0 }, { waits += it })
        var directoryAttempts = 0
        retry.run(recheckAfterDisconnect = true) { if (directoryAttempts++ == 0) throw failure }
        assertEquals(2, directoryAttempts)
        var nextAttempts = 0
        assertSame(failure, runCatching { retry.run(recheckAfterDisconnect = true) { nextAttempts++; throw failure } }.exceptionOrNull())
        assertEquals(1, nextAttempts)
        assertEquals(listOf(1000L), waits)
        var writes = 0
        val fresh = MdbxWebDavRetry("fixture", { 0 }, { fail("ambiguous writes must not be retried") })
        assertSame(failure, runCatching { fresh.run { writes++; throw failure } }.exceptionOrNull())
        assertEquals(1, writes)
    }

    @Test fun parallelReadsReserveRetriesBeforeWaiting() = runBlocking {
        var waits = 0
        val retry = MdbxWebDavRetry("fixture", { 0L }, { waits++; yield() })
        val successes = List(4) {
            async {
                var attempts = 0
                runCatching {
                    retry.run { if (attempts++ == 0) throw RateLimitedIOException("limited", 1000) }
                }.isSuccess
            }
        }.awaitAll()
        assertEquals(2, waits)
        assertEquals(2, successes.count { it })
    }

    @Test fun oneSyncSharesItsRetryBudgetAcrossFiles() = runBlocking<Unit> {
        val waits = mutableListOf<Long>()
        val retry = MdbxWebDavRetry("fixture", { 0L }, { waits += it })
        repeat(2) {
            var attempts = 0
            retry.run { if (attempts++ == 0) throw RateLimitedIOException("limited", 1000) }
        }
        var attempts = 0
        val error = runCatching { retry.run { attempts++; throw RateLimitedIOException("limited", 1000) } }.exceptionOrNull()
        assertTrue(error is RateLimitedIOException)
        assertEquals(1, attempts)
        assertEquals(listOf(1000L, 1000L), waits)
    }

    @Test fun cancellationBeforeTheNextOperationDoesNotSendARequest() = runBlocking<Unit> {
        val job = kotlinx.coroutines.Job()
        job.cancel()
        var requests = 0
        val error = runCatching { kotlinx.coroutines.withContext(job) {
            MdbxWebDavRetry("fixture").run { requests++ }
        } }.exceptionOrNull()
        assertTrue(error is CancellationException)
        assertEquals(0, requests)
    }

    @Test fun temporary503ResumesOnlyTheFailedOperation() = runBlocking<Unit> {
        var requests = 0
        val waits = mutableListOf<Long>()
        val retry = MdbxWebDavRetry("fixture", { 1500L }, { waits += it })
        val result = retry.run {
            requests++
            if (requests == 1) throw SardineException("Service Unavailable", 503, "fixture")
            "complete"
        }
        assertEquals("complete", result)
        assertEquals(2, requests)
        assertEquals(listOf(1500L), waits)
    }
    @Test fun permanentRateLimitHasBoundedAttempts() = runBlocking<Unit> {
        var requests = 0
        val waits = mutableListOf<Long>()
        val failure = runCatching { MdbxWebDavRetry("fixture", { 0 }, { waits += it }).run {
            requests++
            throw RateLimitedIOException("limited", 2000)
        } }.exceptionOrNull()
        assertTrue(failure is RateLimitedIOException)
        assertEquals(3, requests)
        assertEquals(listOf(2000L, 2000L), waits)
    }
    @Test fun longServerDelayIsNeverShortened() = runBlocking<Unit> {
        var requests = 0
        val failure = runCatching { MdbxWebDavRetry("fixture", { 60_000 }, { fail("must not wait") }).run {
            requests++
            throw RateLimitedIOException("limited", 60_000)
        } }.exceptionOrNull()
        assertTrue(failure is RateLimitedIOException)
        assertEquals(1, requests)
    }
    @Test fun authConflictsAndCancellationAreNotRetried() = runBlocking<Unit> {
        for (error in listOf(SardineException("Auth", 401, "fixture"),
            SardineException("Conflict", 412, "fixture"), CancellationException("cancelled"))) {
            var requests = 0
            assertSame(error, runCatching { MdbxWebDavRetry("fixture", { 0 }, { fail("must not wait") }).run {
                requests++
                throw error
            } }.exceptionOrNull())
            assertEquals(1, requests)
        }
    }
}
