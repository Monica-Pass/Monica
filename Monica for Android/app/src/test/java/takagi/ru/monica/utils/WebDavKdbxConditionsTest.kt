package takagi.ru.monica.utils

import android.app.Application
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import takagi.ru.monica.keepass.KeePassSourceChangedException
import takagi.ru.monica.security.ServerTransport

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class WebDavKdbxConditionsTest {
    @Before fun allowLoopback() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        ServerTransport.attach(context)
        ServerTransport.setHttp(context, true)
    }

    private fun source(server: MockWebServer) = WebDavKeePassFileSource(
        server.url("/dav").toString(), "", "", "file.kdbx", StringResolver { id, _ -> "resource:$id" })

    @Test fun createRaceCannotOverwriteAnExistingFile() = runBlocking<Unit> {
        MockWebServer().use { server ->
            server.enqueue(MockResponse())
            server.enqueue(MockResponse().setResponseCode(404))
            server.enqueue(MockResponse().setResponseCode(412))
            val error = runCatching { source(server).createFileInDirectory("", "file.kdbx", byteArrayOf(1)) }
            assertTrue(error.isFailure)
            assertEquals(3, server.requestCount)
            repeat(2) { server.takeRequest() }
            val put = server.takeRequest()
            assertEquals("PUT", put.method)
            assertEquals("*", put.getHeader("If-None-Match"))
        }
    }

    @Test fun unchangedTagWithDifferentBytesCannotOverwritePeer() = runBlocking<Unit> {
        MockWebServer().use { server ->
            fun sameTag() = MockResponse().setResponseCode(207).setHeader("Content-Type", "application/xml").setBody("""
                <d:multistatus xmlns:d="DAV:"><d:response><d:href>/dav/file.kdbx</d:href>
                <d:propstat><d:prop><d:resourcetype/><d:getetag>"v1"</d:getetag><d:getcontentlength>4</d:getcontentlength></d:prop>
                <d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response></d:multistatus>""".trimIndent())
            server.enqueue(sameTag())
            server.enqueue(MockResponse().setBody("peer"))
            server.enqueue(sameTag())
            val local = "mine".toByteArray()
            val failure = runCatching {
                source(server).writeWorkingCopy(local, WebDavKeePassSupport.sha256Hex(local),
                    WebDavKeePassSupport.sha256Hex("base".toByteArray()), "\"v1\"", null,
                    StringResolver { id, _ -> "resource:$id" })
            }.exceptionOrNull()
            assertTrue(failure is KeePassSourceChangedException)
            assertEquals(3, server.requestCount)
            assertEquals(listOf("PROPFIND", "GET", "PROPFIND"), List(3) { server.takeRequest().method })
        }
    }

    @Test fun onlyStrongPutReceiptCanReplacePostflightMetadata() = runBlocking<Unit> {
        fun metadata(tag: String) = MockResponse().setResponseCode(207).setHeader("Content-Type", "application/xml").setBody("""
            <d:multistatus xmlns:d="DAV:"><d:response><d:href>/dav/file.kdbx</d:href>
            <d:propstat><d:prop><d:resourcetype/><d:getetag>"$tag"</d:getetag></d:prop>
            <d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response></d:multistatus>""".trimIndent())
        for (tag in listOf("\"v2\"", "W/\"weak\"")) {
            MockWebServer().use { server ->
                server.enqueue(metadata("v1"))
                server.enqueue(MockResponse().setResponseCode(204).setHeader("ETag", tag))
                server.enqueue(metadata("v2"))
                assertEquals("\"v2\"", source(server).write(byteArrayOf(1), "\"v1\"").etag)
                assertEquals(if (tag.startsWith("W/")) 3 else 2, server.requestCount)
                assertEquals("PROPFIND", server.takeRequest().method)
                assertEquals("\"v1\"", server.takeRequest().getHeader("If-Match"))
            }
        }
    }

    @Test fun updateRejectsMissingVersionAndPreservesPreconditionAcrossPut() = runBlocking<Unit> {
        MockWebServer().use { server ->
            val file = source(server)
            assertTrue(runCatching { file.write(byteArrayOf(1), null) }.isFailure)
            assertEquals(0, server.requestCount)
            server.enqueue(MockResponse().setResponseCode(207).setHeader("Content-Type", "application/xml").setBody("""
                <d:multistatus xmlns:d="DAV:"><d:response><d:href>/dav/file.kdbx</d:href>
                <d:propstat><d:prop><d:resourcetype/><d:getetag>"v1"</d:getetag></d:prop>
                <d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response></d:multistatus>""".trimIndent()))
            server.enqueue(MockResponse().setResponseCode(412))
            val error = runCatching { file.write(byteArrayOf(1), "\"v1\"") }.exceptionOrNull()
            assertTrue(error is KeePassSourceChangedException)
            assertEquals(2, server.requestCount)
            assertEquals("PROPFIND", server.takeRequest().method)
            assertEquals("\"v1\"", server.takeRequest().getHeader("If-Match"))
        }
    }
}
