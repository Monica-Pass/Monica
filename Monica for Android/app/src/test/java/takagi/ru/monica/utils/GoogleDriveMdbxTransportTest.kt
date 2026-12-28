package takagi.ru.monica.utils

import java.io.File
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import takagi.ru.monica.localization.xmlTestStrings

class GoogleDriveMdbxTransportTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun item(id: String, name: String, folder: Boolean = false, sha: String = "", size: Long = 0): String =
        """{"id":"$id","name":"$name","mimeType":"${if (folder) "application/vnd.google-apps.folder" else "application/octet-stream"}","sha256Checksum":"$sha","size":"$size","version":"2"}"""
    private fun MockWebServer.children(vararg items: String) { enqueue(MockResponse().setBody("""{"files":[${items.joinToString(",")}] }""")) }
    private fun files(server: MockWebServer) = GoogleDriveFiles("test-account", xmlTestStrings("en"), { "fixture" }, {}, server.url("/"))
    private fun bound(server: MockWebServer) = GoogleDriveMdbxRemoteTransport(files(server), "test-account", "folder-id", "v.mdbx", "bootstrap", "sidecar")

    @Test fun pinnedBootstrapAndSidecarCannotBeRedirectedByName() = runBlocking {
        MockWebServer().use { server ->
            server.children(item("bootstrap", "v.mdbx")); server.children(item("substitute", "v.mdbx.sync", true))
            assertTrue(runCatching { bound(server).testConnection() }.isFailure)
            repeat(2) { assertEquals("GET", server.takeRequest().method) }
        }
    }
    @Test fun streamDiscoveryChecksBothPinnedIdsBeforeReturningDevices() = runBlocking {
        MockWebServer().use { server ->
            val transport = bound(server)
            server.children(item("bootstrap", "v.mdbx"))
            server.children(item("sidecar", "v.mdbx.sync", true))
            server.children(item("streams", "streams", true))
            server.children(item("first", "device", true))
            val streams = MdbxRemoteSyncPaths.streamsRoot("v.mdbx")
            val device = transport.openStreamDirectories(streams).single()
            assertEquals("$streams/device", device.path)
            server.children(item("generation-id", "generation", true))
            server.children(item("segments-id", "segments", true))
            server.children(item("segment-id", "latest.mdbxsync"))
            val generation = transport.listChildren(device).single()
            val segment = transport.listChildren(generation, "segments").single()
            assertEquals("$streams/device/generation/segments/latest.mdbxsync", segment.path)
            assertEquals(7, server.requestCount)
            repeat(4) { server.takeRequest() }
            for (id in listOf("first", "generation-id", "segments-id")) {
                assertTrue(server.takeRequest().requestUrl!!.queryParameter("q")!!.contains("'$id' in parents"))
            }
            // The next discovery must check both anchors again, even after a successful walk.
            server.children(item("bootstrap", "v.mdbx"))
            server.children(item("wrong", "v.mdbx.sync", true))
            assertTrue(runCatching { transport.openStreamDirectories(streams) }.isFailure)
            assertEquals(9, server.requestCount)
        }
    }

    @Test fun immutableRetryChecksActualHashNeverReplacesEvenWhenSizeMatches() = runBlocking {
        val source = tmp.newFile().apply { writeText("ciphertext") }
        MockWebServer().use { server ->
            val transport = bound(server)
            server.children(item("bootstrap", "v.mdbx", sha = MdbxRemoteSyncPaths.sha256Hex(source), size = source.length()))
            assertEquals("v.mdbx", transport.writeFrom("v.mdbx",source).path)
            server.children(item("bootstrap", "v.mdbx", sha = "00", size = source.length()))
            assertTrue(runCatching { transport.writeFrom("v.mdbx", source) }.isFailure)
            assertTrue(runCatching { transport.writeFrom("v.mdbx", source, MdbxRemoteWriteMode.REPLACE) }.isFailure)
            assertEquals(2, server.requestCount)
        }
    }
    @Test fun absentSubdirectoryIsEmptyButDeniedAndDuplicateAreErrors() = runBlocking {
        MockWebServer().use { server ->
            val transport = bound(server)
            server.children(item("sidecar", "v.mdbx.sync", true)); server.children()
            assertTrue(transport.list("v.mdbx.sync/streams").isEmpty())
            server.enqueue(MockResponse().setResponseCode(403))
            assertTrue(runCatching { transport.list("v.mdbx.sync/streams") }.exceptionOrNull() is GoogleDriveHttpException)
            server.children(item("sidecar", "v.mdbx.sync",true)); server.children(item("a","streams",true),item("b","streams",true))
            assertTrue(runCatching { transport.list("v.mdbx.sync/streams") }.isFailure)
            assertTrue(runCatching { transport.list("unrelated") }.isFailure)
            assertEquals(5, server.requestCount)
        }
    }

    @Test fun smallSegmentResolvesParentOnceAndVerifiesMultipartReceipt() = runBlocking {
        val source = tmp.newFile().apply { writeText("synthetic segment") }
        val hash = MdbxRemoteSyncPaths.sha256Hex(source)
        val path = MdbxRemoteSyncPaths.segmentPath("v.mdbx", "client", "generation", 0u, hash)
        val receipt = item("allocated", path.substringAfterLast('/'), sha = hash, size = source.length())
        MockWebServer().use { server ->
            server.children(item("sidecar", "v.mdbx.sync", true))
            for (folder in listOf("streams", "client", "generation", "segments")) {
                server.children(item(folder, folder, true))
            }
            server.children() // No existing immutable segment.
            server.children() // Recheck the name immediately before creation.
            server.enqueue(MockResponse().setBody("""{"ids":["allocated"]}"""))
            server.enqueue(MockResponse().setBody(receipt))
            server.children(receipt)
            assertEquals(path, bound(server).writeFrom(path, source).path)
            assertEquals(10, server.requestCount)
            repeat(8) { assertEquals("GET", server.takeRequest().method) }
            val upload = server.takeRequest()
            assertEquals("POST", upload.method)
            assertEquals("multipart", upload.requestUrl!!.queryParameter("uploadType"))
            assertEquals("GET", server.takeRequest().method)
        }
    }
}
