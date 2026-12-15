package takagi.ru.monica.bitwarden.service

import java.io.IOException
import java.net.SocketException
import javax.net.ssl.SSLHandshakeException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Response

class BitwardenSyncDownloadTest {
    @Test fun rechecksLeaseAfterDisconnectBeforeSendingAgain() = runBlocking {
        var current = true
        var calls = 0
        val error = runCatching {
            downloadBitwardenSync({ check(current) }) {
                calls++
                current = false
                throw SocketException("Connection reset")
            }
        }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertEquals(1, calls)
    }

    @Test fun cancellationAndTlsFailuresNeverRetry() = runBlocking {
        for (failure in listOf(CancellationException(), SSLHandshakeException("untrusted"))) {
            var calls = 0
            val error = runCatching {
                downloadBitwardenSync({}) { calls++; throw failure }
            }.exceptionOrNull()
            assertSame(failure, error)
            assertEquals(1, calls)
        }
    }

    @Test fun onlyOneExtraAttemptEvenWhenDisconnectedTwice() = runBlocking {
        var calls = 0
        val failure = IOException("unexpected end of stream")
        val error = runCatching {
            downloadBitwardenSync({}) { calls++; throw failure }
        }.exceptionOrNull()
        assertSame(failure, error)
        assertEquals(2, calls)
    }

    @Test fun httpRejectionIsReturnedWithoutReplaying() = runBlocking {
        var calls = 0
        val rejection = Response.error<ResponseBody>(403, "".toResponseBody())
        assertSame(rejection, downloadBitwardenSync({}) { calls++; rejection })
        assertEquals(1, calls)
    }
}
