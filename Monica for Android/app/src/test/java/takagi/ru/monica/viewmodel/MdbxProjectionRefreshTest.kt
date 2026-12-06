package takagi.ru.monica.viewmodel

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MdbxProjectionRefreshTest {

    @Test
    fun `refresh failure does not escape the post-commit path`() = runBlocking {
        val refreshed = refreshMdbxProjectionAfterCommit {
            error("synthetic projection failure")
        }

        assertFalse(refreshed)
    }

    @Test
    fun `refresh finishes after the caller is cancelled`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val outcome = CompletableDeferred<Boolean>()
        var finished = false
        val job = launch {
            outcome.complete(refreshMdbxProjectionAfterCommit {
                started.complete(Unit)
                release.await()
                finished = true
            })
        }

        started.await()
        job.cancel()
        release.complete(Unit)

        assertTrue(outcome.await())
        assertTrue(finished)
        job.cancel()
    }
}
