package takagi.ru.monica.webdav

import takagi.ru.monica.security.ServerTransport
import android.app.Application
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class WebDavConcurrentBackoffTest {
    @org.junit.Before fun allowLoopbackHttp() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        ServerTransport.attach(context)
        ServerTransport.setHttp(context, true)
    }

    @Before fun prepare() = WebDavBackoffState.resetForTest()
    @After fun cleanup() = WebDavBackoffState.resetForTest()

    @Test
    fun shorterOrMissingHintCannotOverrideLongerDeadline() {
        val scope = "example.invalid"
        val now = 10_000L
        WebDavBackoffState.recordRateLimit(scope, 600_000L, now)
        WebDavBackoffState.recordRateLimit(scope, 100L, now + 1)
        WebDavBackoffState.recordRateLimit(scope, now = now + 2)
        assertEquals(300_000L, WebDavBackoffState.suggestedWaitMillis(scope, now + 300_000L))
        assertFalse(WebDavBackoffState.shouldBlock(scope, now + 600_000L))
    }

    @Test
    fun inFlightSuccessCannotClearAnotherClientsRetryAfter() {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val executor = Executors.newSingleThreadExecutor()
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.path == "/sync/in-flight") {
                    started.countDown()
                    check(release.await(5, TimeUnit.SECONDS))
                    return MockResponse().setResponseCode(200)
                }
                return MockResponse().setResponseCode(503).setHeader("Retry-After", "60")
            }
        }
        server.start()
        // MDBX sync and full backup create separate clients, sharing the account deadline.
        val syncClient = WebDavGateway.buildHttpClient(WebDavCredentials("test", "test"))
        val backupClient = WebDavGateway.buildHttpClient(WebDavCredentials("test", "test"))
        try {
            val inFlight = executor.submit<Int> {
                syncClient.newCall(Request.Builder().url(server.url("/sync/in-flight")).build())
                    .execute().use { it.code }
            }
            if (!started.await(5, TimeUnit.SECONDS)) {
                // Surface a transport failure instead of hiding it behind a latch timeout.
                inFlight.get(1, TimeUnit.SECONDS)
                error("The held request never reached the local server")
            }
            backupClient.newCall(Request.Builder().url(server.url("/backups")).build())
                .execute().use { assertEquals(503, it.code) }
            assertTrue(WebDavBackoffState.shouldBlock(WebDavGateway.retryScope(server.url("/"), "test")))
            release.countDown()
            assertEquals(200, inFlight.get(5, TimeUnit.SECONDS))
            assertTrue("An older successful request must not cancel Retry-After",
                WebDavBackoffState.shouldBlock(WebDavGateway.retryScope(server.url("/"), "test")))
            val failure = runCatching {
                backupClient.newCall(Request.Builder().url(server.url("/backups/retry")).build())
                    .execute().close()
            }.exceptionOrNull()
            assertTrue(failure is RateLimitedIOException)
            assertEquals("Retry must be blocked before reaching the server", 2, server.requestCount)
        } finally {
            release.countDown()
            executor.shutdownNow()
            syncClient.connectionPool.evictAll()
            backupClient.connectionPool.evictAll()
            server.shutdown()
        }
    }
}
