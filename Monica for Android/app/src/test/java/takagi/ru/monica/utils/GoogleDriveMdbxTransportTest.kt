package takagi.ru.monica.utils

import java.io.File
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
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
    private fun String.under(parent: String) = dropLast(1) + ""","parents":["$parent"]}"""
    private val bootstrap = item("bootstrap", "v.mdbx").under("folder-id")
    private val sidecar = item("sidecar", "v.mdbx.sync", true).under("folder-id")
    private val streamsFolder = item("streams", "streams", true).under("sidecar")
    private fun files(server: MockWebServer) = GoogleDriveFiles("test-account", xmlTestStrings("en"), { "fixture" }, {}, server.url("/"))
    private fun bound(server: MockWebServer) = GoogleDriveMdbxRemoteTransport(files(server), "test-account", "folder-id", "v.mdbx", "bootstrap", "sidecar")

    @Test fun pinnedBootstrapAndSidecarCannotBeRedirectedByName() = runBlocking {
        MockWebServer().use { server ->
            server.children(bootstrap, item("substitute", "v.mdbx.sync", true).under("folder-id"))
            assertTrue(runCatching { bound(server).testConnection() }.isFailure)
            assertEquals(1, server.requestCount)
            val query = server.takeRequest().requestUrl!!.queryParameter("q")!!
            assertTrue("name = 'v.mdbx'" in query && "name = 'v.mdbx.sync'" in query)
        }
    }
    @Test fun streamDiscoveryChecksBothPinnedIdsBeforeReturningDevices() = runBlocking {
        MockWebServer().use { server ->
            val transport = bound(server)
            server.children(bootstrap, sidecar, streamsFolder)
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
            assertEquals(5, server.requestCount)
            val query = server.takeRequest().requestUrl!!.queryParameter("q")!!
            assertTrue(query.contains("'folder-id' in parents and name = 'v.mdbx'"))
            assertTrue(query.contains("'folder-id' in parents and name = 'v.mdbx.sync'"))
            assertTrue(query.contains("'sidecar' in parents and name = 'streams'"))
            server.takeRequest()
            for (id in listOf("first", "generation-id", "segments-id")) {
                assertTrue(server.takeRequest().requestUrl!!.queryParameter("q")!!.contains("'$id' in parents"))
            }
            // The next discovery must check both anchors again, even after a successful walk.
            server.children(bootstrap, item("wrong", "v.mdbx.sync", true).under("folder-id"), streamsFolder)
            assertTrue(runCatching { transport.openStreamDirectories(streams) }.isFailure)
            assertEquals(6, server.requestCount)
        }
    }

    @Test fun groupedSegmentsPreserveParentsAcrossPagesAndRejectDuplicateOrUnrelatedFiles() = runBlocking {
        val streams = MdbxRemoteSyncPaths.streamsRoot("v.mdbx")
        val parents = listOf("a", "b", "c").map { MdbxRemoteObject("$streams/client/$it", true, directoryId = it) }
        val first = item("sa", "segments", true).under("a")
        val second = item("sb", "segments", true).under("b")
        val a = item("fa", "part").under("sa")
        val b = item("fb", "part").under("sb")
        MockWebServer().use { server ->
            val transport = bound(server)
            server.children(second, first)
            server.enqueue(MockResponse().setBody("""{"files":[$b],"nextPageToken":"more"}"""))
            server.children(a)
            val entries = transport.listSubdirectories(parents, "segments")
            for (parent in parents.take(2)) {
                assertEquals("${parent.path}/segments/part", entries.getValue(parent.path).single().path)
            }
            assertTrue(entries.getValue(parents.last().path).isEmpty())
            assertEquals(3, server.requestCount)
            server.children(first, second)
            server.children(a, item("other", "part").under("sa"))
            assertTrue(runCatching { transport.listSubdirectories(parents, "segments") }.isFailure)
            server.children(first, second)
            server.children(item("other", "part").under("unexpected"))
            assertTrue(runCatching { transport.listSubdirectories(parents, "segments") }.isFailure)
        }
    }

    @Test fun groupedDiscoveryRejectsIncompleteAndAmbiguousResultsAcrossPages() = runBlocking {
        MockWebServer().use { server ->
            val transport = bound(server)
            val streams = MdbxRemoteSyncPaths.streamsRoot("v.mdbx")
            server.enqueue(MockResponse().setBody("""{"files":[$bootstrap,$sidecar],"nextPageToken":"more"}"""))
            server.children(streamsFolder, item("duplicate", "v.mdbx.sync", true).under("folder-id"))
            assertTrue(runCatching { transport.openStreamDirectories(streams) }.isFailure)
            server.enqueue(MockResponse().setBody("""{"files":[$bootstrap,$sidecar],"incompleteSearch":true}"""))
            assertTrue(runCatching { transport.openStreamDirectories(streams) }.isFailure)
            server.children(bootstrap, sidecar, item("bad", "streams", true).under("elsewhere"))
            assertTrue(runCatching { transport.openStreamDirectories(streams) }.isFailure)
            assertEquals(4, server.requestCount)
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
            server.children(sidecar)
            assertTrue(transport.list("v.mdbx.sync/streams").isEmpty())
            server.enqueue(MockResponse().setResponseCode(403))
            assertTrue(runCatching { transport.list("v.mdbx.sync/streams") }.exceptionOrNull() is GoogleDriveHttpException)
            server.children(sidecar, streamsFolder, item("b", "streams", true).under("sidecar"))
            assertTrue(runCatching { transport.list("v.mdbx.sync/streams") }.isFailure)
            assertTrue(runCatching { transport.list("unrelated") }.isFailure)
            assertEquals(3, server.requestCount)
        }
    }

    @Test fun segmentReadBatchesTheWalkAndRechecksTheDownloadedRevision() = runBlocking {
        val stream = MdbxRemoteSyncPaths.streamsRoot("v.mdbx")
        val device = item("d", "client", true).under("streams")
        val generation = item("g", "generation", true).under("d")
        val segments = item("s", "segments", true).under("g")
        val source = tmp.newFile().apply { writeText("segment bytes") }
        val part = item("p", "part", sha = MdbxRemoteSyncPaths.sha256Hex(source), size = source.length()).under("s")
        val dest = tmp.newFile().apply { writeText("old") }
        MockWebServer().use { server ->
            val transport = bound(server)
            server.children(bootstrap, sidecar, streamsFolder)
            server.children(device)
            server.children(generation)
            server.children(segments)
            server.children(part)
            val client = transport.openStreamDirectories(stream).single()
            val path = transport.listChildren(transport.listChildren(client).single(), "segments").single().path
            repeat(5) { server.takeRequest() }
            server.children(sidecar, streamsFolder, device, generation, segments, part)
            server.enqueue(MockResponse().setBody(source.readText()))
            server.enqueue(MockResponse().setBody(part.replace("\"version\":\"2\"", "\"version\":\"3\"")))
            assertTrue(runCatching { transport.readTo(path, dest) }.isFailure)
            assertEquals("old", dest.readText())
            val query = server.takeRequest().requestUrl!!.queryParameter("q")!!
            assertTrue("'s' in parents and name = 'part'" in query)
            assertEquals("media", server.takeRequest().requestUrl!!.queryParameter("alt"))
            assertEquals("/drive/v3/files/p", server.takeRequest().requestUrl!!.encodedPath)
            server.children(sidecar, streamsFolder, device, generation, segments, part)
            server.enqueue(MockResponse().setBody(source.readText()))
            server.enqueue(MockResponse().setBody(part))
            transport.readTo(path, dest)
            assertEquals(source.readText(), dest.readText())
            // A hint for the old directory must not select its file after replacement.
            server.children(sidecar, streamsFolder, device, generation, item("new", "segments", true).under("g"), part)
            server.children()
            assertTrue(runCatching { transport.readTo(path, dest) }.isFailure)
            assertEquals(13, server.requestCount)
            repeat(4) { server.takeRequest() }
            assertTrue("'new' in parents" in server.takeRequest().requestUrl!!.queryParameter("q")!!)
        }
    }

    @Test fun duplicateNewDirectoryStopsPublicationBeforeSendingBytes() = runBlocking {
        val source = tmp.newFile().apply { writeText("segment") }
        val first = item("a", "streams", true).under("sidecar")
        val second = item("b", "device", true).under("a")
        MockWebServer().use { server ->
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val url = request.requestUrl!!
                    val body = when {
                        url.encodedPath.endsWith("generateIds") -> """{"ids":["a","b","file"]}"""
                        request.method == "POST" -> if ("streams" in request.body.readUtf8()) first else second
                        "'a' in parents" in url.queryParameter("q").orEmpty() ->
                            """{"files":[$first,$second,${item("dup", "device", true).under("a")}]}"""
                        else -> """{"files":[$sidecar]}"""
                    }
                    return MockResponse().setBody(body)
                }
            }
            assertTrue(runCatching { bound(server).writeFrom("v.mdbx.sync/streams/device/part", source) }.isFailure)
            assertEquals(5, server.requestCount)
            repeat(5) { assertFalse(server.takeRequest().requestUrl!!.encodedPath.startsWith("/upload/")) }
        }
    }

    @Test fun smallSegmentResolvesParentOnceAndVerifiesMultipartReceipt() = runBlocking {
        val source = tmp.newFile().apply { writeText("synthetic segment") }
        val hash = MdbxRemoteSyncPaths.sha256Hex(source)
        val path = MdbxRemoteSyncPaths.segmentPath("v.mdbx", "client", "generation", 0u, hash)
        val receipt = item("allocated", path.substringAfterLast('/'), sha = hash, size = source.length())
        MockWebServer().use { server ->
            val client = item("client", "client", true).under("streams")
            val generation = item("generation", "generation", true).under("client")
            val segments = item("segments", "segments", true).under("generation")
            var uploaded = false
            var replaced = false
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val url = request.requestUrl!!
                    val query = url.queryParameter("q").orEmpty()
                    val body = when {
                        url.encodedPath.endsWith("generateIds") -> """{"ids":["i1","i2","i3","i4","allocated"]}"""
                        request.method == "POST" -> {
                            uploaded = true
                            receipt
                        }
                        "'folder-id' in parents" in query && replaced ->
                            """{"files":[${item("other", "v.mdbx.sync", true).under("folder-id")},$streamsFolder,$client,$generation,$segments]}"""
                        "'folder-id' in parents" in query && "'generation' in parents" in query ->
                            """{"files":[$sidecar,$streamsFolder,$client,$generation,$segments,${receipt.under("segments")}]}"""
                        "'folder-id' in parents" in query -> """{"files":[$sidecar,$streamsFolder]}"""
                        "'streams' in parents" in query -> """{"files":[$client]}"""
                        "'client' in parents" in query -> """{"files":[$generation]}"""
                        "'generation' in parents" in query -> """{"files":[$segments]}"""
                        "'segments' in parents" in query && uploaded -> """{"files":[$receipt]}"""
                        else -> """{"files":[]}"""
                    }
                    return MockResponse().setBody(body)
                }
            }
            val transport = bound(server)
            assertEquals(path, transport.writeFrom(path, source).path)
            assertEquals(8, server.requestCount)
            repeat(6) { assertEquals("GET", server.takeRequest().method) }
            val upload = server.takeRequest()
            assertEquals("POST", upload.method)
            assertEquals("multipart", upload.requestUrl!!.queryParameter("uploadType"))
            assertEquals("GET", server.takeRequest().method)
            assertEquals(path, transport.writeFrom(path, source).path)
            val afterRetry = server.requestCount
            assertTrue(afterRetry in 9..10)
            repeat(afterRetry - 8) { assertEquals("GET", server.takeRequest().method) }
            replaced = true
            assertTrue(runCatching { transport.writeFrom(path, source) }.isFailure)
            repeat(server.requestCount - afterRetry) { assertEquals("GET", server.takeRequest().method) }
        }
    }
}
