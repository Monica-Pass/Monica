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
import takagi.ru.monica.BuildConfig
import takagi.ru.monica.localization.xmlTestStrings

class GoogleDriveMdbxTransportTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun item(id: String, name: String, folder: Boolean = false, sha: String = "", size: Long = 0): String =
        """{"id":"$id","name":"$name","mimeType":"${if (folder) "application/vnd.google-apps.folder" else "application/octet-stream"}","sha256Checksum":"$sha","size":"$size","version":"2"}"""
    private fun MockWebServer.children(vararg items: String) { enqueue(MockResponse().setBody("""{"files":[${items.joinToString(",")}] }""")) }
    private fun String.under(parent: String) = dropLast(1) + ""","parents":["$parent"]}"""
    private val bootstrap = item("bootstrap", "v.mdbx").under("folder-id")
    private val sidecar = item("sidecar", "v.mdbx.sync", true).under("folder-id")
    private val flat = item("flat", "v.mdbx.sync.drive-v2", true).under("folder-id")
    private fun compact(server: MockWebServer) = GoogleDriveMdbxRemoteTransport(
        files(server), "test-account", "folder-id", "v.mdbx", "bootstrap", "flat", driveLab = true, compact = true)

    private fun encoded(path: String) = java.util.Base64.getUrlEncoder().withoutPadding()
        .encodeToString(path.removePrefix("v.mdbx.sync/").toByteArray())

    @Test fun legacyBindingAndAmbiguousSidecars() = runBlocking {
        val old = """{"account":"a","parent":"p","bootstrap":"b","sidecar":"s"}"""
        val binding = GoogleMdbxBinding.decode(old)
        assertFalse(binding.compact)
        assertEquals(old, binding.encode())
        MockWebServer().use { server ->
            val dest = tmp.newFile().apply { writeText("prior") }
            val transport = GoogleDriveMdbxRemoteTransport(files(server), "test-account", "folder-id",
                "v.mdbx", "bootstrap", null, driveLab = true)
            server.children(bootstrap, sidecar, flat)
            assertTrue(runCatching { transport.downloadBootstrap("v.mdbx", dest) }.isFailure)
            assertEquals("prior", dest.readText())
            assertTrue(runCatching { transport.binding() }.isFailure)
            val legacy = GoogleDriveMdbxRemoteTransport(files(server), "test-account", "folder-id",
                "v.mdbx", "bootstrap", "sidecar", driveLab = true)
            server.children(bootstrap, sidecar, flat)
            assertTrue(runCatching { legacy.openStreamDirectories("v.mdbx.sync/streams") }.isFailure)
            server.children(bootstrap, item("sidecar", "v.mdbx.sync.drive-v2", true).under("folder-id"))
            assertTrue(runCatching { legacy.downloadBootstrap("v.mdbx", dest) }.isFailure)
            assertFalse(legacy.binding().compact)
            assertEquals("prior", dest.readText())
        }
    }

    @Test fun standardTreeReopensAcrossOldAndNewReadersWithoutChangingItsBinding() = runBlocking {
        val bytes = "fixture".toByteArray()
        val file = item("bootstrap", "v.mdbx", sha = GoogleDriveKeePassSupport.sha256Hex(bytes),
            size = bytes.size.toLong()).under("folder-id")
        val original = GoogleMdbxBinding("test-account", "folder-id", "bootstrap", "sidecar").encode()
        var binding = original
        for (optimized in listOf(false, BuildConfig.DRIVE_SYNC_LAB, false)) {
            MockWebServer().use { server ->
                val saved = GoogleMdbxBinding.decode(binding)
                val transport = GoogleDriveMdbxRemoteTransport(files(server), saved.account, saved.parent,
                    "v.mdbx", saved.bootstrap, saved.sidecar, driveLab = optimized, compact = saved.compact)
                server.children(file, sidecar)
                server.enqueue(MockResponse().setBody("fixture"))
                if (optimized) server.children(file, sidecar) else server.enqueue(MockResponse().setBody(file))
                val dest = tmp.newFile()
                transport.downloadBootstrap("v.mdbx", dest)
                assertArrayEquals(bytes, dest.readBytes())
                binding = transport.binding().encode()
                assertEquals(original, binding)
                repeat(server.requestCount) { assertEquals("GET", server.takeRequest().method) }
            }
        }
    }

    @Test fun preparedCreationObservesAnOccupiedNameBeforeEitherWrite() = runBlocking {
        val src = tmp.newFile().apply { writeText("bootstrap") }
        MockWebServer().use { server ->
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = when {
                    request.method != "GET" -> MockResponse().setResponseCode(400)
                    request.requestUrl!!.encodedPath.endsWith("/generateIds") -> MockResponse().setBody(
                        if (request.requestUrl!!.queryParameter("count") == "2") """{"ids":["file","folder"]}"""
                        else """{"ids":["file","folder","streams","blobs","client"]}""")
                    else -> MockResponse().setBody("""{"files":[$flat]}""")
                }
            }
            val transport = GoogleDriveMdbxRemoteTransport(files(server), "test-account", "folder-id",
                "v.mdbx", null, null, creating = true, driveLab = true)
            kotlinx.coroutines.supervisorScope {
                transport.prepareCreation(this)
                assertTrue(runCatching { transport.publishBootstrap("v.mdbx", src, "device") }.isFailure)
            }
            repeat(server.requestCount) { assertEquals("GET", server.takeRequest().method) }
            assertTrue(runCatching { transport.binding() }.isFailure)
        }
    }

    @Test fun editDuringPullOverlapsReservationAndFreshScanButNeverWritesThroughAConflict() = runBlocking {
        val path = MdbxRemoteSyncPaths.segmentPath("v.mdbx", "d", "g", 0u, "a".repeat(64))
        val other = MdbxRemoteSyncPaths.segmentPath("v.mdbx", "d", "g", 0u, "b".repeat(64))
        val conflict = item("competing", encoded(other)).under("flat")
        val src = tmp.newFile().apply { writeText("segment") }
        MockWebServer().use { server ->
            val transport = compact(server)
            server.children(bootstrap, flat)
            transport.listStreamTree(MdbxRemoteSyncPaths.streamsRoot("v.mdbx"))
            val both = java.util.concurrent.CountDownLatch(2)
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    if (request.method != "GET") return MockResponse().setResponseCode(400)
                    both.countDown()
                    if (!both.await(3, java.util.concurrent.TimeUnit.SECONDS)) return MockResponse().setResponseCode(400)
                    return if (request.requestUrl!!.encodedPath.endsWith("/generateIds")) {
                        MockResponse().setBody("""{"ids":["unused"]}""")
                    } else MockResponse().setBody("""{"files":[$bootstrap,$flat,$conflict]}""")
                }
            }
            val error = runCatching { transport.writeFrom(path, src) }.exceptionOrNull()
            assertEquals("Conflicting MDBX segment sequence", error?.message)
            assertEquals(3, server.requestCount)
            repeat(3) { assertEquals("GET", server.takeRequest().method) }
        }
    }

    @Test fun plannedPeerReadOverlapsUploadAndRequiresUnchangedPostUploadListing() = runBlocking {
        checkPeerRead(pending = true)
        checkPeerRead(pending = false)
    }

    private suspend fun checkPeerRead(pending: Boolean) {
        val beforeUpload = if (pending) 1 else 2
        val local = MdbxRemoteSyncPaths.segmentPath("v.mdbx", "local", "g", 0u, "a".repeat(64))
        val peer = MdbxRemoteSyncPaths.segmentPath("v.mdbx", "peer", "g", 0u, "b".repeat(64))
        val source = tmp.newFile().apply { writeText("local") }
        val receipt = item("allocated", encoded(local), sha = MdbxRemoteSyncPaths.sha256Hex(source), size = source.length()).under("flat")
        fun listed(text: String) = item("incoming", encoded(peer), sha = GoogleDriveKeePassSupport.sha256Hex(text.toByteArray()),
            size = text.length.toLong()).under("flat")
        for (after in listOf("first", "newer")) MockWebServer().use { server ->
            val transport = GoogleDriveMdbxRemoteTransport(files(server), "test-account", "folder-id",
                "v.mdbx", "bootstrap", "flat", pendingUpload = pending, driveLab = true, compact = true)
            val both = java.util.concurrent.CountDownLatch(2)
            val media = java.util.concurrent.atomic.AtomicInteger()
            val scans = java.util.concurrent.atomic.AtomicInteger()
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val url = requireNotNull(request.requestUrl)
                    if (url.encodedPath.endsWith("/generateIds")) return MockResponse().setBody("""{"ids":["allocated"]}""")
                    if (url.queryParameter("q") != null) {
                        val rows = when (scans.incrementAndGet()) {
                            in 1..beforeUpload -> listed("first")
                            beforeUpload + 1 -> receipt + "," + listed(after)
                            else -> listed(after)
                        }
                        return MockResponse().setBody("""{"files":[$bootstrap,$flat,$rows]}""")
                    }
                    both.countDown()
                    if (!both.await(3, java.util.concurrent.TimeUnit.SECONDS)) return MockResponse().setResponseCode(400)
                    if (request.method == "POST") return MockResponse().setBody(receipt)
                        .setBodyDelay(250, java.util.concurrent.TimeUnit.MILLISECONDS)
                    return MockResponse().setBody(if (media.incrementAndGet() == 1) "first" else after)
                }
            }
            transport.listStreamTree(MdbxRemoteSyncPaths.streamsRoot("v.mdbx"))
            transport.planSegmentRead(peer)
            transport.writeFrom(local, source)
            val dest = tmp.newFile()
            transport.readTo(peer, dest)
            assertEquals(after, dest.readText())
            assertEquals(if (after == "first") 1 else 2, media.get())
            assertEquals(beforeUpload + if (after == "first") 1 else 2, scans.get())
        }
    }

    @Test fun overlappingPeerReadsShareOneBudgetAndValidateEachRevisionIndependently() = runBlocking {
        val source = tmp.newFile().apply { writeText("local") }
        val local = MdbxRemoteSyncPaths.segmentPath("v.mdbx", "local", "g", 0u, "a".repeat(64))
        val peers = List(4) { MdbxRemoteSyncPaths.segmentPath("v.mdbx", "peer", "g", it.toUInt(), "b".repeat(64)) }
        val receipt = item("allocated", encoded(local), sha = MdbxRemoteSyncPaths.sha256Hex(source), size = source.length()).under("flat")
        fun peer(index: Int, text: String, size: Long = text.length.toLong()) = item(
            "peer$index", encoded(peers[index]), sha = GoogleDriveKeePassSupport.sha256Hex(text.toByteArray()), size = size,
        ).under("flat")
        MockWebServer().use { server ->
            val transport = compact(server)
            val before = listOf(bootstrap, flat, peer(0, "zero"), peer(1, "first"), peer(2, "big", 1_048_576), peer(3, "four"))
            val requests = java.util.concurrent.ConcurrentLinkedQueue<String>()
            val posted = java.util.concurrent.atomic.AtomicBoolean()
            val reads = java.util.concurrent.CountDownLatch(2)
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val url = requireNotNull(request.requestUrl)
                    if (url.encodedPath.endsWith("/generateIds")) return MockResponse().setBody("""{"ids":["allocated"]}""")
                    if (request.method == "POST") {
                        if (!reads.await(3, java.util.concurrent.TimeUnit.SECONDS)) return MockResponse().setResponseCode(400)
                        posted.set(true)
                        return MockResponse().setBody(receipt).setBodyDelay(250, java.util.concurrent.TimeUnit.MILLISECONDS)
                    }
                    if (url.queryParameter("q") != null) {
                        val rows = when {
                            !posted.get() -> before
                            url.queryParameter("q")!!.contains(encoded(peers[1])) -> listOf(bootstrap, flat, peer(1, "newer"))
                            else -> before - peer(1, "first") + peer(1, "newer") + receipt
                        }
                        return MockResponse().setBody("""{"files":[${rows.joinToString(",")}] }""")
                    }
                    val id = url.pathSegments.last()
                    requests.add(id)
                    reads.countDown()
                    return MockResponse().setBody(if (id == "peer0") "zero" else if (posted.get()) "newer" else "first")
                }
            }
            transport.listStreamTree(MdbxRemoteSyncPaths.streamsRoot("v.mdbx"))
            peers.forEach(transport::planSegmentRead)
            transport.writeFrom(local, source)
            val dest = tmp.newFile()
            transport.readTo(peers[0], dest)
            assertEquals("zero", dest.readText())
            transport.readTo(peers[1], dest)
            assertEquals("newer", dest.readText())
            assertEquals(listOf("peer0", "peer1", "peer1"), requests.sorted())
        }
    }

    @Test fun compactPublicationRejectsACompetingDigestBeforeOrDuringUpload() = runBlocking {
        val src = tmp.newFile().apply { writeText("segment") }
        val path = MdbxRemoteSyncPaths.segmentPath("v.mdbx", "d", "g", 0u, "a".repeat(64))
        val other = MdbxRemoteSyncPaths.segmentPath("v.mdbx", "d", "g", 0u, "b".repeat(64))
        val conflict = item("competing", encoded(other)).under("flat")
        val remote = item("allocated", encoded(path), sha = MdbxRemoteSyncPaths.sha256Hex(src), size = src.length()).under("flat")
        MockWebServer().use { server ->
            server.children(bootstrap, flat, conflict)
            assertTrue(runCatching { compact(server).writeFrom(path, src) }.isFailure)
            assertEquals(1, server.requestCount)
            server.children(bootstrap, flat)
            server.enqueue(MockResponse().setBody("""{"ids":["allocated"]}"""))
            server.enqueue(MockResponse().setBody(remote))
            server.children(bootstrap, flat, remote, conflict)
            assertTrue(runCatching { compact(server).writeFrom(path, src) }.isFailure)
            assertEquals(5, server.requestCount)
        }
    }

    @Test fun compactScanIncludesLaterPagesAndRejectsSequenceCollisionsAndUnknownObjects() = runBlocking {
        val streams = MdbxRemoteSyncPaths.streamsRoot("v.mdbx")
        val path = MdbxRemoteSyncPaths.segmentPath("v.mdbx", "device-1", "g-1", 0u, "a".repeat(64))
        val other = MdbxRemoteSyncPaths.segmentPath("v.mdbx", "device-1", "g-1", 0u, "b".repeat(64))
        val segment = item("first", encoded(path)).under("flat")
        val conflict = item("second", encoded(other)).under("flat")
        MockWebServer().use { server ->
            val transport = compact(server)
            server.enqueue(MockResponse().setBody("""{"files":[$bootstrap,$flat],"nextPageToken":"more"}"""))
            server.children(segment)
            assertEquals(listOf(path.removePrefix("$streams/")), transport.listStreamTree(streams))
            for (invalid in listOf(conflict, segment, item("unknown", "bad").under("flat"), sidecar)) {
                server.children(bootstrap, flat, segment, invalid)
                assertTrue(runCatching { transport.listStreamTree(streams) }.isFailure)
            }
            assertTrue(runCatching { transport.openStreamDirectories(streams) }.isFailure)
        }
    }

    @Test fun compactLostReceiptRechecksReservedIdAndRetryNeverReplacesContent() = runBlocking {
        val path = MdbxRemoteSyncPaths.segmentPath("v.mdbx", "device", "gen", 0u, "a".repeat(64))
        val src = tmp.newFile().apply { writeText("original") }
        val remote = item("allocated", encoded(path), sha = MdbxRemoteSyncPaths.sha256Hex(src), size = src.length()).under("flat")
        MockWebServer().use { server ->
            server.children(bootstrap, flat)
            server.enqueue(MockResponse().setBody("""{"ids":["allocated"]}"""))
            server.enqueue(MockResponse().setResponseCode(503))
            server.enqueue(MockResponse().setBody(remote))
            server.children(bootstrap, flat, remote)
            compact(server).writeFrom(path, src, MdbxRemoteWriteMode.CREATE_ONLY)
            server.children(bootstrap, flat, remote)
            compact(server).writeFrom(path, src, MdbxRemoteWriteMode.CREATE_ONLY)
            src.writeText("modified")
            server.children(bootstrap, flat, remote)
            assertTrue(runCatching { compact(server).writeFrom(path, src, MdbxRemoteWriteMode.CREATE_ONLY) }.isFailure)
            assertEquals(7, server.requestCount)
            assertEquals(1, List(server.requestCount) { server.takeRequest().method }.count { it == "POST" })
        }
    }

    @Test fun initialScanConsumesOnlyTheVerifiedFolderOnce() = runBlocking {
        val src = tmp.newFile().apply { writeText("current") }
        val hash = MdbxRemoteSyncPaths.sha256Hex(src)
        val current = item("bootstrap", "v.mdbx", sha = hash, size = src.length()).under("folder-id")
        val streams = MdbxRemoteSyncPaths.streamsRoot("v.mdbx")
        val path = MdbxRemoteSyncPaths.segmentPath("v.mdbx", "device", "gen", 0u, "a".repeat(64))
        val segment = item("segment", encoded(path)).under("flat")
        for (hint in listOf("flat", "stale")) {
            MockWebServer().use { server ->
                val data = DriveCiphertext("bootstrap", "2", src.readBytes(), hash, hint) { true }
                val transport = GoogleDriveMdbxRemoteTransport(files(server), "test-account", "folder-id",
                    "v.mdbx", "bootstrap", null, driveLab = true, selection = data)
                if (hint == "flat") server.children(current, flat) else {
                    server.children(current, flat, item("ignored", "bad").under(hint))
                    server.children(current, flat)
                }
                transport.downloadBootstrap("v.mdbx", tmp.newFile())
                server.children(current, flat, segment)
                transport.withInitialScan { opening ->
                    assertEquals(emptyList<String>(), opening.listStreamTree(streams))
                    assertEquals(if (hint == "flat") 1 else 2, server.requestCount)
                    assertEquals(listOf(path.removePrefix("$streams/")), opening.listStreamTree(streams))
                }
                assertEquals(if (hint == "flat") 2 else 3, server.requestCount)
            }
        }
    }

    @Test fun selectedKdbxRequiresMatchingBytesWhenDriveAdvancesMetadata() {
        val src = tmp.newFile().apply { writeText("current") }
        val hash = MdbxRemoteSyncPaths.sha256Hex(src)
        val data = DriveCiphertext("id", "2", src.readBytes(), hash) { true }
        val current = FileSourceStat(versionToken = "3", remoteId = "id", sizeBytes = src.length(), sha256Checksum = hash)
        assertArrayEquals(src.readBytes(), data.verifiedKdbxBytes(current))
        assertNull(data.verifiedKdbxBytes(current.copy(versionToken = "1")))
        assertNull(data.verifiedKdbxBytes(current.copy(remoteId = "other")))
        assertNull(data.verifiedKdbxBytes(current.copy(sizeBytes = src.length() + 1)))
        assertNull(data.verifiedKdbxBytes(current.copy(sha256Checksum = "0".repeat(64))))
        assertNull(DriveCiphertext("id", "2", src.readBytes()) { true }.verifiedKdbxBytes(current))
        val expired = DriveCiphertext("id", "2", src.readBytes(), hash) { false }
        assertTrue(runCatching { expired.verifiedKdbxBytes(current) }.isFailure)
    }

    @Test fun selectedCiphertextRequiresLiveSessionAndExactCurrentRevision() = runBlocking {
        val src = tmp.newFile().apply { writeText("current") }
        val hash = MdbxRemoteSyncPaths.sha256Hex(src)
        val current = item("bootstrap", "v.mdbx", sha = hash, size = src.length()).under("folder-id")
        val dest = tmp.newFile()
        for (version in listOf("2", "1")) {
            MockWebServer().use { server ->
                val data = DriveCiphertext("bootstrap", version, src.readBytes()) { true }
                assertNull(data.verifiedBytes("wrong", version, src.length(), hash))
                assertNull(data.verifiedBytes("bootstrap", version, src.length(), "0".repeat(64)))
                val transport = GoogleDriveMdbxRemoteTransport(files(server), "test-account", "folder-id",
                    "v.mdbx", "bootstrap", null, driveLab = true, selection = data)
                server.children(current, flat)
                server.enqueue(MockResponse().setBody(src.readText()))
                server.children(current, flat)
                transport.downloadBootstrap("v.mdbx", dest)
                assertTrue(transport.binding().compact)
                assertArrayEquals(src.readBytes(), dest.readBytes())
                assertEquals(if (version == "2") 1 else 3, server.requestCount)
            }
        }
        val expired = DriveCiphertext("bootstrap", "2", src.readBytes()) { false }
        assertTrue(runCatching { expired.verifiedBytes("bootstrap", "2", src.length(), hash) }.isFailure)
    }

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
        val lab = BuildConfig.APPLICATION_ID.endsWith(".kpsavelab1227.pickertest")
        for (conflict in listOf("none", "duplicate", "otherLayout")) {
            MockWebServer().use { server ->
                val reservations = java.util.concurrent.atomic.AtomicInteger()
                server.dispatcher = object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse {
                        val url = request.requestUrl!!
                        val query = url.queryParameter("q").orEmpty()
                        val data = when {
                            url.encodedPath.endsWith("generateIds") -> {
                                reservations.incrementAndGet()
                                if (lab) """{"ids":["bootstrap","flat"]}"""
                                else """{"ids":["bootstrap","sidecar","streams","blobs","client"]}"""
                            }
                            url.encodedPath.startsWith("/upload/") -> file
                            request.method == "POST" -> {
                                val metadata = request.body.readUtf8()
                                when {
                                    "v.mdbx.sync.drive-v2" in metadata -> flat
                                    "client" in metadata -> device
                                    "streams" in metadata -> streamsFolder
                                    "blobs" in metadata -> blobs
                                    else -> sidecar
                                }
                            }
                            "'flat' in parents" in query -> {
                                val extra = when (conflict) {
                                    "duplicate" -> "," + item("other", "v.mdbx.sync.drive-v2", true).under("folder-id")
                                    "otherLayout" -> ",$sidecar"
                                    else -> ""
                                }
                                """{"files":[$file,$flat$extra]}"""
                            }
                            "'sidecar' in parents" in query -> {
                                val extra = when (conflict) {
                                    "duplicate" -> "," + item("other", "streams", true).under("sidecar")
                                    "otherLayout" -> if ("v.mdbx.sync.drive-v2" in query) ",$flat" else ""
                                    else -> ""
                                }
                                """{"files":[$file,$sidecar,$streamsFolder,$blobs,$device$extra]}"""
                            }
                            "v.mdbx.sync" in query -> """{"files":[]}"""
                            else -> """{"files":[$file]}"""
                        }
                        return MockResponse().setBody(data)
                    }
                }
                val drive = GoogleDriveMdbxRemoteTransport(files(server), "test-account", "folder-id",
                    "v.mdbx", null, null, creating = true, driveLab = BuildConfig.DRIVE_SYNC_LAB)
                val result = kotlinx.coroutines.supervisorScope {
                    drive.prepareCreation(this)
                    runCatching { drive.publishBootstrap("v.mdbx", source, "client") }
                }
                if (conflict != "none") {
                    assertTrue(result.isFailure)
                    assertTrue(runCatching { drive.binding() }.isFailure)
                } else {
                    result.getOrThrow()
                    assertEquals("bootstrap", drive.binding().bootstrap)
                    assertEquals(if (lab) "flat" else "sidecar", drive.binding().sidecar)
                    assertEquals(lab, drive.binding().compact)
                    assertEquals(lab, drive.binding().encode().contains("compact"))
                }
                assertEquals(1, reservations.get())
                assertEquals(if (lab) 5 else 8, server.requestCount)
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

    @Test fun attachmentChecksShareParentsAndRejectAmbiguousOrReplacedBranches() = runBlocking {
        val ids = List(17) { "abcd" + it.toString().padStart(60, '0') }
        val paths = ids.map { MdbxRemoteSyncPaths.blobPath("v.mdbx", it) }
        val blobs = item("blob-root", "blobs", true).under("sidecar")
        val first = item("first", "ab", true).under("blob-root")
        val second = item("second", "cd", true).under("first")
        MockWebServer().use { server ->
            val drive = bound(server)
            val siblings = java.util.concurrent.CountDownLatch(2)
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val query = request.requestUrl!!.queryParameter("q").orEmpty()
                    val body = when {
                        "'sidecar' in parents" in query -> "$bootstrap,$sidecar,$blobs"
                        "'blob-root' in parents" in query -> first
                        "'first' in parents" in query -> second
                        "'second' in parents" in query -> {
                            siblings.countDown()
                            if (!siblings.await(3, java.util.concurrent.TimeUnit.SECONDS)) {
                                return MockResponse().setResponseCode(400)
                            }
                            ids.take(16).mapIndexedNotNull { i, name ->
                                if (name in query) item("file-$i", name, size = i + 1L).under("second") else null
                            }.joinToString(",")
                        }
                        else -> return MockResponse().setResponseCode(400)
                    }
                    return MockResponse().setBody("""{"files":[$body]}""")
                }
            }
            val results = requireNotNull(drive.statBlobs(paths))
            assertEquals(5, server.requestCount)
            assertEquals(paths.toSet(), results.keys)
            paths.take(16).forEachIndexed { i, path -> assertEquals(i + 1L, results[path]?.sizeBytes) }
            assertNull(results.getValue(paths.last()))
            repeat(server.requestCount) { assertEquals("GET", server.takeRequest().method) }
        }
        MockWebServer().use { server ->
            val drive = bound(server)
            server.children(bootstrap, sidecar, blobs)
            server.children(first, item("other", "ab", true).under("blob-root"))
            assertTrue(runCatching { drive.statBlobs(paths) }.isFailure)
            server.children(bootstrap, item("moved", "v.mdbx.sync", true).under("folder-id"), blobs)
            assertTrue(runCatching { drive.statBlobs(paths) }.isFailure)
            server.children(bootstrap, sidecar, blobs)
            server.children()
            assertTrue(requireNotNull(drive.statBlobs(paths)).values.all { it == null })
            assertEquals(5, server.requestCount)
            repeat(server.requestCount) { assertEquals("GET", server.takeRequest().method) }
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
        checkSegmentPublication(pending = true)
    }

    @Test fun segmentDiscoveredAtExportAlsoReusesScanAndChecksEveryParent() = runBlocking {
        checkSegmentPublication(pending = false)
    }

    private suspend fun checkSegmentPublication(pending: Boolean) {
        val source = tmp.newFile().apply { writeText("immutable segment") }
        val hash = MdbxRemoteSyncPaths.sha256Hex(source)
        val path = MdbxRemoteSyncPaths.segmentPath("v.mdbx", "client", "new", 0u, hash)
        val stream = MdbxRemoteSyncPaths.streamsRoot("v.mdbx")
        val device = item("d", "client", true).under("streams")
        val generation = item("g", "new", true).under("d")
        val segments = item("s", "segments", true).under("g")
        val part = item("p", path.substringAfterLast('/'), sha = hash, size = source.length()).under("s")
        for (conflict in listOf("none", "moved", "compact")) {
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
                        val current = if (conflict == "moved") item("other", "client", true).under("streams") else device
                        val extra = if (conflict == "compact" && "v.mdbx.sync.drive-v2" in query) ",$flat" else ""
                        val body = when {
                            url.encodedPath.endsWith("generateIds") -> """{"ids":["unused1","unused2","g","s","p"]}"""
                            url.encodedPath.startsWith("/upload/") -> { uploads.incrementAndGet(); part }
                            request.method == "POST" -> if ("segments" in request.body.readUtf8()) segments else generation
                            "'s' in parents" in query && "'folder-id' in parents" in query ->
                                """{"files":[$bootstrap,$sidecar,$streamsFolder,$current,$generation,$segments$extra]}"""
                            "'s' in parents" in query -> """{"files":[$part]}"""
                            else -> """{"files":[$bootstrap,$sidecar,$streamsFolder,$device]}"""
                        }
                        return MockResponse().setBody(body)
                    }
                }
                val transport = GoogleDriveMdbxRemoteTransport(files(server), "test-account", "folder-id",
                    "v.mdbx", "bootstrap", "sidecar", pendingUpload = pending, driveLab = true)
                transport.openStreamDirectories(stream)
                assertEquals(if (pending) 4 else 3, server.requestCount)
                val result = runCatching { transport.writeFrom(path, source) }
                if (conflict != "none") {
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
