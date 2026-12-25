package takagi.ru.monica.webdav

import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.utils.MdbxRemoteWriteMode

class WebDavConditionalWriterTest {
    @Test fun onlyTransientUploadFailuresAllowAForegroundResume() = kotlinx.coroutines.runBlocking<Unit> {
        val server = MockWebServer().apply { start() }
        val source = tempFile("immutable payload")
        try {
            val writer = WebDavMdbxObjectTransfer(OkHttpClient())
            suspend fun canResume(response: MockResponse): Boolean {
                server.enqueue(response)
                val error = runCatching {
                    writer.write(server.url("/segment").toString(), source, MdbxRemoteWriteMode.CREATE_ONLY, null)
                }.exceptionOrNull()
                return canResumeMdbxUpload(error as java.io.IOException)
            }
            for (status in listOf(408, 500, 502, 504)) {
                assertTrue(canResume(MockResponse().setResponseCode(status)))
                assertEquals(false, canResume(MockResponse().setResponseCode(status).setHeader("Retry-After", "120")))
            }
            assertTrue(canResumeMdbxUpload(java.io.IOException("connection ended", java.io.EOFException())))
            for (status in listOf(401, 403, 409, 412, 429, 503)) {
                assertEquals(false, canResume(MockResponse().setResponseCode(status)))
            }
        } finally { source.delete(); server.shutdown() }
    }

    @Test fun transient503RetainsRetryAfterAndConditionalHeaderOnRetry() = kotlinx.coroutines.runBlocking {
        val server = MockWebServer().apply { start() }
        val source = tempFile("immutable retry payload")
        val waits = mutableListOf<Long>()
        try {
            server.enqueue(MockResponse().setResponseCode(503).setHeader("Retry-After", "2"))
            server.enqueue(MockResponse().setResponseCode(201))
            val writer = WebDavMdbxObjectTransfer(OkHttpClient())
            MdbxWebDavRetry("fixture", { 0L }, { waits += it }).run {
                writer.write(server.url("/segment").toString(), source, MdbxRemoteWriteMode.CREATE_ONLY, null)
            }
            assertEquals(listOf(2000L), waits)
            repeat(2) {
                val request = server.takeRequest(5, TimeUnit.SECONDS)!!
                assertEquals("*", request.getHeader("If-None-Match"))
                assertArrayEquals(source.readBytes(), request.body.readByteArray())
            }
        } finally { source.delete(); server.shutdown() }
    }
    @Test
    fun createOnlyUsesAtomicIfNoneMatchAndStreamsFile() = kotlinx.coroutines.runBlocking<Unit> {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(201))
        server.start()
        val source = tempFile("immutable payload")
        try {
            WebDavMdbxObjectTransfer(OkHttpClient()).write(
                targetUrl = server.url("/dav/object").toString(),
                source = source,
                mode = MdbxRemoteWriteMode.CREATE_ONLY,
                expectedVersion = null
            )
            val request = server.takeRequest(5, TimeUnit.SECONDS)!!
            assertEquals("PUT", request.method)
            assertEquals("*", request.getHeader("If-None-Match"))
            assertArrayEquals(source.readBytes(), request.body.readByteArray())
        } finally {
            source.delete()
            server.shutdown()
        }
    }

    @Test
    fun propfindTagsBecomeSingleHttpValidators() {
        assertEquals("\"v1\"", WebDavGateway.ifMatchTag("v1"))
        assertEquals("\"v1\"", WebDavGateway.ifMatchTag("\"v1\""))
        assertEquals("\"*\"", WebDavGateway.ifMatchTag("*"))
        assertEquals(null, WebDavGateway.ifMatchTag("W/\"v1\""))
        assertEquals(null, WebDavGateway.ifMatchTag("\"v1\", \"v2\""))
    }

    @Test
    fun conditionalReplacementUsesExactEtag() = kotlinx.coroutines.runBlocking<Unit> {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(204))
        server.start()
        val source = tempFile("replacement")
        try {
            WebDavMdbxObjectTransfer(OkHttpClient()).write(
                targetUrl = server.url("/dav/object").toString(),
                source = source,
                mode = MdbxRemoteWriteMode.IF_MATCH,
                expectedVersion = "\"etag-7\""
            )
            val request = server.takeRequest(5, TimeUnit.SECONDS)!!
            assertEquals("\"etag-7\"", request.getHeader("If-Match"))
        } finally {
            source.delete()
            server.shutdown()
        }
    }

    @Test
    fun preconditionFailureIsNotDowngradedToSuccess() = kotlinx.coroutines.runBlocking<Unit> {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(412))
        server.start()
        val source = tempFile("collision")
        try {
            val error = runCatching {
                WebDavMdbxObjectTransfer(OkHttpClient()).write(
                    targetUrl = server.url("/dav/object").toString(),
                    source = source,
                    mode = MdbxRemoteWriteMode.CREATE_ONLY,
                    expectedVersion = null
                )
            }.exceptionOrNull()
            assertTrue(error is WebDavPreconditionException)
            assertEquals(412, (error as WebDavPreconditionException).statusCode)
        } finally {
            source.delete()
            server.shutdown()
        }
    }

    @Test
    fun ifMatchRequiresARealProviderToken() = kotlinx.coroutines.runBlocking<Unit> {
        val source = tempFile("replacement")
        try {
            assertTrue(
                runCatching {
                    WebDavMdbxObjectTransfer(OkHttpClient()).write(
                        targetUrl = "http://127.0.0.1/unused",
                        source = source,
                        mode = MdbxRemoteWriteMode.IF_MATCH,
                        expectedVersion = null
                    )
                }.exceptionOrNull() is IllegalArgumentException
            )
        } finally {
            source.delete()
        }
    }

    private fun tempFile(content: String): File =
        File.createTempFile("webdav-conditional-", ".bin").apply { writeText(content) }
}
