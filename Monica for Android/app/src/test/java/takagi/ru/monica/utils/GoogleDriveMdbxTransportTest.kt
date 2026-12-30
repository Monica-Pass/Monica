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

    @Test fun freshScanAcrossTransportsUsesOneRequestAndFollowsOnlyCurrentParents() = runBlocking {
        MockWebServer().use { server ->
            val streams = MdbxRemoteSyncPaths.streamsRoot("v.mdbx")
            val device = item("device-id", "device", true).under("streams")
            val generation = item("generation-id", "generation", true).under("device-id")
            val segments = item("segments-id", "segments", true).under("generation-id")
            val first = bound(server)
            server.children(bootstrap, sidecar, streamsFolder)
            server.children(device)
            server.children(generation)
            server.children(segments)
            server.children()
            val devices = first.openStreamDirectories(streams)
            val generations = first.listChildren(devices.single())
            assertTrue(first.listSubdirectories(generations, "segments").values.single().isEmpty())
            assertEquals(5, server.requestCount)

            val next = bound(server)
            server.children(bootstrap, sidecar, streamsFolder, device, generation, segments,
                item("new", "new.mdbxsync").under("segments-id"))
            val fresh = next.listChildren(next.openStreamDirectories(streams).single())
            val received = next.listSubdirectories(fresh, "segments").values.single().single()
            assertEquals("$streams/device/generation/segments/new.mdbxsync", received.path)
            assertEquals(6, server.requestCount)
            repeat(5) { server.takeRequest() }
            val query = server.takeRequest().requestUrl!!.queryParameter("q")!!
            for (id in listOf("streams", "device-id", "generation-id", "segments-id")) {
                assertTrue("'$id' in parents" in query)
            }

            server.children(bootstrap, sidecar, item("replacement", "streams", true).under("sidecar"), device)
            server.children(item("current", "current", true).under("replacement"))
            assertEquals("current", bound(server).openStreamDirectories(streams).single().directoryId)
            assertEquals(8, server.requestCount)
        }
    }

    @Test fun bootstrapRequiresStableBytesAndBothAnchorsWhenDriveAdvancesTheRevision() = runBlocking {
        val source = tmp.newFile().apply { writeText("bootstrap") }
        val first = item("bootstrap", "v.mdbx", sha = MdbxRemoteSyncPaths.sha256Hex(source), size = source.length())
            .under("folder-id")
        val next = first.replace("\"version\":\"2\"", "\"version\":\"3\"")
        val replacement = item("other", "v.mdbx.sync", true).under("folder-id")
        for (anchor in listOf(sidecar, replacement)) {
            MockWebServer().use { server ->
                val dest = tmp.newFile().apply { writeText("old") }
                val drive = GoogleDriveMdbxRemoteTransport(files(server), "test-account", "folder-id", "v.mdbx", "bootstrap", null)
                server.children(first, sidecar)
                server.enqueue(MockResponse().setBody(source.readText()))
                server.enqueue(MockResponse().setBody(next))
                server.children(next, anchor)
                val result = runCatching { drive.downloadBootstrap("v.mdbx", dest) }
                if (anchor == sidecar) {
                    result.getOrThrow()
                    assertEquals("sidecar", drive.binding().sidecar)
                    assertEquals(source.readText(), dest.readText())
                } else {
                    assertTrue(result.isFailure)
                    assertTrue(runCatching { drive.binding() }.isFailure)
                    assertEquals("old", dest.readText())
                }
                assertEquals(4, server.requestCount)
            }
        }
    }

    @Test fun bootstrapBatchesCreationAndRejectsARacingDuplicateBeforeBinding() = runBlocking {
        val source = tmp.newFile().apply { writeText("bootstrap") }
        val hash = MdbxRemoteSyncPaths.sha256Hex(source)
        val file = item("bootstrap", "v.mdbx", sha = hash, size = source.length()).under("folder-id")
        val blobs = item("blobs", "blobs", true).under("sidecar")
        val device = item("client", "client", true).under("streams")
        for (duplicate in listOf(false, true)) {
            MockWebServer().use { server ->
                val reservations = java.util.concurrent.atomic.AtomicInteger()
                server.dispatcher = object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse {
                        val url = request.requestUrl!!
                        val query = url.queryParameter("q").orEmpty()
                        val data = when {
                            url.encodedPath.endsWith("generateIds") -> {
                                reservations.incrementAndGet()
                                """{"ids":["bootstrap","sidecar","streams","blobs","client"]}"""
                            }
                            url.encodedPath.startsWith("/upload/") -> file
                            request.method == "POST" -> {
                                val metadata = request.body.readUtf8()
                                when {
                                    "client" in metadata -> device
                                    "streams" in metadata -> streamsFolder
                                    "blobs" in metadata -> blobs
                                    else -> sidecar
                                }
                            }
                            "'sidecar' in parents" in query -> {
                                val extra = if (duplicate) "," + item("other", "streams", true).under("sidecar") else ""
                                """{"files":[$file,$sidecar,$streamsFolder,$blobs,$device$extra]}"""
                            }
                            "v.mdbx.sync" in query -> """{"files":[]}"""
                            else -> """{"files":[$file]}"""
                        }
                        return MockResponse().setBody(data)
                    }
                }
                val drive = GoogleDriveMdbxRemoteTransport(files(server), "test-account", "folder-id",
                    "v.mdbx", null, null, creating = true)
                val result = runCatching { drive.publishBootstrap("v.mdbx", source, "client") }
                if (duplicate) {
                    assertTrue(result.isFailure)
                    assertTrue(runCatching { drive.binding() }.isFailure)
                } else {
                    result.getOrThrow()
                    assertEquals("bootstrap", drive.binding().bootstrap)
                    assertEquals("sidecar", drive.binding().sidecar)
                }
                assertEquals(1, reservations.get())
                assertEquals(8, server.requestCount)
            }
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
            // A second observation of the old version cannot confirm the revision change.
            server.children(sidecar, streamsFolder, device, generation, segments, part)
            assertTrue(runCatching { transport.readTo(path, dest) }.isFailure)
            assertEquals("old", dest.readText())
            val query = server.takeRequest().requestUrl!!.queryParameter("q")!!
            assertTrue("'s' in parents and name = 'part'" in query)
            assertEquals("media", server.takeRequest().requestUrl!!.queryParameter("alt"))
            assertEquals("/drive/v3/files/p", server.takeRequest().requestUrl!!.encodedPath)
            assertEquals(query, server.takeRequest().requestUrl!!.queryParameter("q"))
            server.children(sidecar, streamsFolder, device, generation, segments, part)
            server.enqueue(MockResponse().setBody(source.readText()))
            server.enqueue(MockResponse().setBody(part))
            transport.readTo(path, dest)
            assertEquals(source.readText(), dest.readText())
            // A hint for the old directory must not select its file after replacement.
            server.children(sidecar, streamsFolder, device, generation, item("new", "segments", true).under("g"), part)
            server.children()
            assertTrue(runCatching { transport.readTo(path, dest) }.isFailure)
            assertEquals(14, server.requestCount)
            repeat(4) { server.takeRequest() }
            assertTrue("'new' in parents" in server.takeRequest().requestUrl!!.queryParameter("q")!!)
        }
    }

    @Test fun listedSegmentNeedsOnlyMediaAndFullPathConfirmationAndRejectsRedirection() = runBlocking {
        val source = tmp.newFile().apply { writeText("one segment") }
        val device = item("d", "client", true).under("streams")
        val generation = item("g", "generation", true).under("d")
        val segments = item("s", "segments", true).under("g")
        val part = item("p", "part.mdbxsync", sha = MdbxRemoteSyncPaths.sha256Hex(source), size = source.length()).under("s")
        for (moved in listOf(false, true)) {
            MockWebServer().use { server ->
                val dest = tmp.newFile().apply { writeText("old") }
                val transport = bound(server)
                server.children(bootstrap, sidecar, streamsFolder)
                server.children(device)
                server.children(generation)
                server.children(segments)
                server.children(part)
                val client = transport.openStreamDirectories(MdbxRemoteSyncPaths.streamsRoot("v.mdbx")).single()
                val generations = transport.listChildren(client)
                val path = transport.listSubdirectories(generations, "segments").values.single().single().path
                repeat(5) { server.takeRequest() }
                server.enqueue(MockResponse().setBody(source.readText()))
                val latest = if (moved) item("other", "v.mdbx.sync", true).under("folder-id") else sidecar
                server.children(latest, streamsFolder, device, generation, segments, part)
                val result = runCatching { transport.readTo(path, dest) }
                if (moved) assertTrue(result.isFailure) else result.getOrThrow()
                assertEquals(if (moved) "old" else source.readText(), dest.readText())
                assertEquals(7, server.requestCount)
                assertEquals("media", server.takeRequest().requestUrl!!.queryParameter("alt"))
                val check = server.takeRequest().requestUrl!!.queryParameter("q")!!
                assertTrue("'folder-id' in parents" in check && "'s' in parents" in check)
            }
        }
    }

    @Test fun speculativeReservationFailureStillAllowsReadingButCannotPublish() = runBlocking {
        MockWebServer().use { server ->
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val url = request.requestUrl!!
                    if (url.encodedPath.endsWith("generateIds")) return MockResponse().setResponseCode(403)
                    if ("'streams' in parents" in url.queryParameter("q").orEmpty()) return MockResponse().setBody("""{"files":[]}""")
                    return MockResponse().setBody("""{"files":[$bootstrap,$sidecar,$streamsFolder]}""")
                }
            }
            val transport = GoogleDriveMdbxRemoteTransport(files(server), "test-account", "folder-id",
                "v.mdbx", "bootstrap", "sidecar", pendingUpload = true)
            val streams = MdbxRemoteSyncPaths.streamsRoot("v.mdbx")
            // No cached streams listing yet. Return an empty device list on the second lookup.
            assertTrue(transport.openStreamDirectories(streams).isEmpty())
            val source = tmp.newFile().apply { writeText("pending") }
            val path = MdbxRemoteSyncPaths.segmentPath("v.mdbx", "new", "generation", 0u, MdbxRemoteSyncPaths.sha256Hex(source))
            val error = runCatching { transport.writeFrom(path, source) }.exceptionOrNull()
            assertEquals(403, (error as GoogleDriveHttpException).statusCode)
            assertEquals(3, server.requestCount)
        }
    }

    @Test fun pendingSegmentUsesOneScanAndChecksEveryParentBeforeUploading() = runBlocking {
        val source = tmp.newFile().apply { writeText("immutable segment") }
        val hash = MdbxRemoteSyncPaths.sha256Hex(source)
        val path = MdbxRemoteSyncPaths.segmentPath("v.mdbx", "client", "new", 0u, hash)
        val stream = MdbxRemoteSyncPaths.streamsRoot("v.mdbx")
        val device = item("d", "client", true).under("streams")
        val generation = item("g", "new", true).under("d")
        val segments = item("s", "segments", true).under("g")
        val part = item("p", path.substringAfterLast('/'), sha = hash, size = source.length()).under("s")
        for (moved in listOf(false, true)) {
            MockWebServer().use { server ->
                val seed = bound(server)
                server.children(bootstrap, sidecar, streamsFolder)
                server.children(device)
                seed.openStreamDirectories(stream)
                val uploads = java.util.concurrent.atomic.AtomicInteger()
                server.dispatcher = object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse {
                        val url = request.requestUrl!!
                        val query = url.queryParameter("q").orEmpty()
                        val current = if (moved) item("other", "client", true).under("streams") else device
                        val body = when {
                            url.encodedPath.endsWith("generateIds") -> """{"ids":["unused1","unused2","g","s","p"]}"""
                            url.encodedPath.startsWith("/upload/") -> { uploads.incrementAndGet(); part }
                            request.method == "POST" -> if ("segments" in request.body.readUtf8()) segments else generation
                            "'s' in parents" in query && "'folder-id' in parents" in query ->
                                """{"files":[$bootstrap,$sidecar,$streamsFolder,$current,$generation,$segments]}"""
                            "'s' in parents" in query -> """{"files":[$part]}"""
                            else -> """{"files":[$bootstrap,$sidecar,$streamsFolder,$device]}"""
                        }
                        return MockResponse().setBody(body)
                    }
                }
                val transport = GoogleDriveMdbxRemoteTransport(files(server), "test-account", "folder-id",
                    "v.mdbx", "bootstrap", "sidecar", pendingUpload = true)
                transport.openStreamDirectories(stream)
                val result = runCatching { transport.writeFrom(path, source) }
                if (moved) {
                    assertTrue(result.isFailure)
                    assertEquals(0, uploads.get())
                    assertEquals(7, server.requestCount)
                } else {
                    assertEquals(path, result.getOrThrow().path)
                    assertEquals(1, uploads.get())
                    assertEquals(9, server.requestCount)
                }
            }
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
