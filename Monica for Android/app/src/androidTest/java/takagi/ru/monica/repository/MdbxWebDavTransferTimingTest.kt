package takagi.ru.monica.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.net.InetAddress
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.utils.MdbxRemoteWriteMode
import takagi.ru.monica.utils.WebDavMdbxRemoteTransport

@RunWith(AndroidJUnit4::class)
class MdbxWebDavTransferTimingTest {
    @Test fun slowDirectoryListingCompletesWithoutRepeatingTheRequest() = runBlocking {
        withServer { server, transport, _ ->
            server.enqueue(MockResponse().setResponseCode(207).setHeader("Content-Type", "application/xml")
                .setHeadersDelay(17, TimeUnit.SECONDS).setBody("""<d:multistatus xmlns:d="DAV:"><d:response>
                    <d:href>/dav/stream/child/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/>
                    </d:resourcetype></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat>
                    </d:response></d:multistatus>"""))
            server.enqueue(MockResponse().setResponseCode(503).setHeader("Retry-After", "120"))
            val child = transport.list("stream").single()
            assertEquals("stream/child", child.path)
            assertTrue(child.isDirectory)
            assertEquals(1, server.requestCount)
        }
    }

    @Test fun progressingDownloadOutlivesDirectoryProbeDeadline() = runBlocking {
        withServer { server, transport, dir ->
            val bytes = ByteArray(18 * 4096) { (it % 251).toByte() }
            server.enqueue(MockResponse().setBody(Buffer().write(bytes)).throttleBody(4096, 1, TimeUnit.SECONDS))
            val target = File(dir, "vault.mdbx")
            transport.readTo("vault.mdbx", target)
            assertArrayEquals(bytes, target.readBytes())
        }
    }

    @Test fun delayedUploadReceiptDoesNotLoseTheConditionalWrite() = runBlocking {
        withServer { server, transport, dir ->
            val source = File(dir, "segment").apply { writeText("synthetic encrypted segment bytes") }
            server.enqueue(MockResponse().setResponseCode(404)) // Preflight.
            server.enqueue(MockResponse().setResponseCode(201).setHeadersDelay(17, TimeUnit.SECONDS).setHeader("ETag", "\"v1\""))
            val uploaded = transport.writeFrom("segment", source, MdbxRemoteWriteMode.CREATE_ONLY)
            assertEquals("\"v1\"", uploaded.versionToken)
            assertEquals("PROPFIND", server.takeRequest().method)
            val put = server.takeRequest()
            assertEquals("PUT", put.method)
            assertEquals("*", put.getHeader("If-None-Match"))
            assertArrayEquals(source.readBytes(), put.body.readByteArray())
            assertEquals(2, server.requestCount)
        }
    }

    @Test fun cancelKeepsLastCompleteFileAndNextDownloadCanRecover() = runBlocking {
        withServer { server, transport, dir -> coroutineScope {
            val target = File(dir, "vault.mdbx").apply { writeText("previous") }
            server.enqueue(MockResponse().setBody("abcdefgh").throttleBody(1, 1, TimeUnit.SECONDS))
            val download = async(Dispatchers.IO) { transport.readTo("vault.mdbx", target) }
            assertNotNull(server.takeRequest(5, TimeUnit.SECONDS))
            withTimeout(3_000) { download.cancelAndJoin() }
            assertEquals("previous", target.readText())
            assertEquals(listOf(target.name), dir.list()?.toList())
            server.enqueue(MockResponse().setBody("complete"))
            transport.readTo("vault.mdbx", target)
            assertEquals("complete", target.readText())
        } }
    }

    @Test fun interruptedGetRecoversWithoutReplacingTheFileWithPartialData() = runBlocking {
        withServer { server, transport, dir ->
            val target = File(dir, "vault.mdbx").apply { writeText("previous") }
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
            server.enqueue(MockResponse().setBody("complete"))
            transport.readTo("vault.mdbx", target)
            assertEquals("complete", target.readText())
            assertEquals(listOf("GET", "GET"), List(server.requestCount) { server.takeRequest().method })
            assertEquals(listOf(target.name), dir.list()?.toList())
        }
    }

    @Test fun neitherPartialResponseNorTruncatedBodyReplacesLastCompleteFile() = runBlocking {
        withServer { server, transport, dir ->
            val target = File(dir, "vault.mdbx").apply { writeText("previous") }
            server.enqueue(MockResponse().setResponseCode(206).setBody("prefix"))
            server.enqueue(MockResponse().setBody("x".repeat(65536)).setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY))
            repeat(2) {
                assertTrue(runCatching { transport.readTo("vault.mdbx", target) }.exceptionOrNull() is java.io.IOException)
                assertEquals("previous", target.readText())
                assertEquals(listOf(target.name), dir.list()?.toList())
            }
            assertEquals(2, server.requestCount)
        }
    }

    @Test fun lostDirectoryCreationReplyIsRecoveredByCheckingTheDirectory() = runBlocking {
        withServer { server, transport, _ ->
            server.enqueue(MockResponse().setResponseCode(404))
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
            server.enqueue(MockResponse().setResponseCode(207).setHeader("Content-Type", "application/xml")
                .setBody("""<d:multistatus xmlns:d="DAV:"><d:response><d:href>/dav/stream/</d:href><d:propstat>
                    <d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop>
                    <d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response></d:multistatus>"""))
            transport.ensureDirectory("stream")
            assertEquals(3, server.requestCount)
            assertEquals(listOf("PROPFIND", "MKCOL", "PROPFIND"), List(3) { server.takeRequest().method })
        }
    }

    @Test fun uploadRechecksItsParentAfterDisconnectBeforeSendingTheFile() = runBlocking {
        withServer { server, transport, dir ->
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
            server.enqueue(MockResponse().setResponseCode(207).setHeader("Content-Type", "application/xml")
                .setBody("""<d:multistatus xmlns:d="DAV:"><d:response><d:href>/dav/stream/</d:href><d:propstat>
                    <d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop>
                    <d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response></d:multistatus>"""))
            server.enqueue(MockResponse().setResponseCode(404))
            server.enqueue(MockResponse().setResponseCode(201))
            val file = File(dir, "segment").apply { writeText("synthetic-segment") }
            transport.writeFrom("stream/segment", file, MdbxRemoteWriteMode.CREATE_ONLY)
            val requests = List(server.requestCount) { server.takeRequest() }
            assertEquals(listOf("PROPFIND /dav/stream", "PROPFIND /dav/stream", "PROPFIND /dav/stream/segment",
                "PUT /dav/stream/segment"), requests.map { "${it.method} ${it.path?.trimEnd('/')}" })
            assertEquals("*", requests.last().getHeader("If-None-Match"))
            assertEquals(file.readText(), requests.last().body.readUtf8())
        }
    }

    @Test fun uploadRechecksTheCurrentVersionAfterDisconnectAndRejectsAStaleWriter() = runBlocking {
        withServer { server, transport, dir ->
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
            server.enqueue(MockResponse().setResponseCode(207).setHeader("Content-Type", "application/xml")
                .setBody("""<d:multistatus xmlns:d="DAV:"><d:response><d:href>/dav/segment</d:href><d:propstat>
                    <d:prop><d:resourcetype/><d:getetag>"new"</d:getetag></d:prop>
                    <d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response></d:multistatus>"""))
            val file = File(dir, "segment").apply { writeText("stale") }
            val failure = runCatching {
                transport.writeFrom("segment", file, MdbxRemoteWriteMode.IF_MATCH, "\"old\"")
            }.exceptionOrNull()
            assertTrue("The recheck must reject the stale ETag: $failure",
                failure is takagi.ru.monica.keepass.KeePassSourceChangedException)
            assertEquals(listOf("PROPFIND", "PROPFIND"), List(server.requestCount) { server.takeRequest().method })
        }
    }

    @Test fun anUploadWithAnUnknownOutcomeIsNotAutomaticallyRepeated() = runBlocking {
        withServer { server, transport, dir ->
            server.enqueue(MockResponse().setResponseCode(404))
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
            server.enqueue(MockResponse().setResponseCode(404))
            server.enqueue(MockResponse().setResponseCode(201))
            val file = File(dir, "segment").apply { writeText("synthetic-segment") }
            assertTrue(runCatching {
                transport.writeFrom("segment", file, MdbxRemoteWriteMode.CREATE_ONLY)
            }.exceptionOrNull() is java.io.IOException)
            assertEquals(listOf("PROPFIND", "PUT"), List(server.requestCount) { server.takeRequest().method })
        }
    }

    private suspend fun withServer(block: suspend (MockWebServer, WebDavMdbxRemoteTransport, File) -> Unit) {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val runId = UUID.randomUUID().toString()
        val dir = File(ctx.cacheDir, "mdbx-timing-$runId").apply { check(mkdir()) }
        val server = MockWebServer()
        server.start(InetAddress.getByName("127.0.0.1"), 0)
        val url = "http://127.0.0.1:${server.port}/dav"
        val restore = Mdbx2RealWebDavInstrumentedTest().configureLoopbackHttpFixture(ctx, url, runId)
        try {
            block(server, WebDavMdbxRemoteTransport(url, "fixture", "fixture", AppLocaleStringResolver(ctx)), dir)
        } finally {
            try { server.shutdown() } finally { restore(); dir.deleteRecursively() }
        }
    }
}
