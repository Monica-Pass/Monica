package takagi.ru.monica.webdav

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RateLimitInterceptorTest {
    @org.junit.After fun reset() = WebDavBackoffState.resetForTest()

    @Test fun noServerDeadlineDoesNotBlockManualRetry() {
        MockWebServer().use { server ->
            val codes = listOf(503, 429, 503, 200)
            codes.forEach { server.enqueue(MockResponse().setResponseCode(it)) }
            val client = OkHttpClient.Builder().addInterceptor(RateLimitInterceptor("test")).build()
            val request = Request.Builder().url(server.url("/dav")).build()
            codes.forEach { code -> client.newCall(request).execute().use { assertEquals(code, it.code) } }
            assertEquals(4, server.requestCount)
        }
    }

    @Test fun retryAfterOnlyAppliesToOneAccountAndOrigin() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(503).setHeader("Retry-After", "12"))
            repeat(2) { server.enqueue(MockResponse()) }
            var now = 20_000L
            fun get(user: String) = OkHttpClient.Builder().addInterceptor(RateLimitInterceptor(user) { now }).build()
                .newCall(Request.Builder().url(server.url("/dav")).build()).execute().use { it.code }
            assertEquals(503, get("alice"))
            val failure = runCatching { get("alice") }.exceptionOrNull()
            assertTrue(failure is RateLimitedIOException)
            assertEquals(12_000L, (failure as RateLimitedIOException).retryAfterMillis)
            assertEquals(200, get("bob"))
            val other = server.url("/").newBuilder().port(1).build()
            assertEquals(0L, WebDavBackoffState.suggestedWaitMillis(WebDavGateway.retryScope(other, "alice"), now))
            now += 12_000L
            assertEquals(200, get("alice"))
            assertEquals(3, server.requestCount)
        }
    }
}
