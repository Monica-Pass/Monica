package takagi.ru.monica.utils

import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.mockwebserver.*
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import takagi.ru.monica.keepass.KeePassSourceChangedException

class GoogleDriveFilesTest {
    @get:Rule val dir = TemporaryFolder()
    private lateinit var server: MockWebServer
    private lateinit var files: GoogleDriveFiles
    private var generation = 0
    private val strings = StringResolver { id,_ -> id.toString() }
    private fun reply(data: String) = MockResponse().setBody(data)
    private fun code(status: Int) = MockResponse().setResponseCode(status)
    private fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    private fun item(id: String,bytes: ByteArray,version: Int=1) = """{"id":"$id","name":"vault.kdbx","size":"${bytes.size}","version":"$version","sha256Checksum":"${digest(bytes)}"}"""
    @Before fun start() {
        server = MockWebServer().also { it.start() }
        files = GoogleDriveFiles("test",strings,{ "test-$generation" },{ check(it == "test-$generation"); generation++ },server.url("/"))
    }
    @After fun stop() { server.shutdown() }

    @Test fun probeCacheRequiresSameBootInstallAccountAndIntactTimestamp() {
        val file = dir.newFile()
        val scope = "drive-v2-media:1:20:a"
        val cache = DriveWriteProbeCache(file, scope)
        val checksum = digest("$scope:123".toByteArray())
        file.writeText("123:$checksum")
        assertEquals(123L, cache.read())
        for (other in listOf("2:20:a", "1:21:a", "1:20:b")) {
            assertNull(DriveWriteProbeCache(file, "drive-v2-media:$other").read())
        }
        file.writeText("124:$checksum")
        assertNull(cache.read())
        file.writeText("123:" + checksum.dropLast(1))
        assertNull(cache.read())
        assertTrue(DriveWriteProbeCache.fresh(123L, 123L))
        assertTrue(DriveWriteProbeCache.fresh(123L, 123L + 3_599_999L))
        assertFalse(DriveWriteProbeCache.fresh(123L, 123L + 3_600_000L))
        assertFalse(DriveWriteProbeCache.fresh(123L, 122L))
        assertFalse(DriveWriteProbeCache.fresh(-1L, 123L))
    }

    @Test fun reservationRejectsDuplicateAndMissingIds() = runBlocking {
        server.enqueue(reply("""{"ids":["first","first"]}"""))
        server.enqueue(reply("""{"ids":["first"]}"""))
        repeat(2) {
            assertTrue(runCatching { files.reserveIds(2) }.exceptionOrNull() is java.io.IOException)
            assertEquals("2", server.takeRequest().requestUrl!!.queryParameter("count"))
        }
    }

    @Test fun smallBackupAvoidsNameLookupsAndSessionSetup() = runBlocking {
        val data = ByteArray(1200) { it.toByte() }
        val file = dir.newFile("fixture.enc.zip").apply { writeBytes(data) }
        val hash = digest(data)
        val name = "fixture_auto.enc.zip"
        val receipt = """{"id":"backup","name":"$name","size":"${file.length()}","sha256Checksum":"$hash","parents":["folder"],"appProperties":{"monicaKind":"marker"}}"""
        fun delayed(response: MockResponse) = server.enqueue(response.setHeadersDelay(100, TimeUnit.MILLISECONDS))
        val ids = """{"ids":["backup"]}"""
        delayed(reply("""{"files":[]}"""))
        delayed(reply(ids))
        delayed(code(200).setHeader("Location", server.url("/upload/drive/session")))
        delayed(reply(receipt))
        delayed(reply("""{"files":[$receipt]}"""))
        val baseline = kotlin.system.measureTimeMillis { files.upload("folder", name, file, "marker") }
        assertEquals(5, server.requestCount)
        repeat(5) { server.takeRequest() }
        delayed(reply(ids))
        delayed(reply(receipt))
        val optimized = kotlin.system.measureTimeMillis { files.uploadBackup("folder", file, true, "marker", hash) {} }
        println("Drive upload, 100 ms per response: legacy=$baseline ms (5 requests), backup=$optimized ms (2 requests)")
        assertEquals(7, server.requestCount)
        assertEquals("/drive/v3/files/generateIds", server.takeRequest().requestUrl!!.encodedPath)
        assertEquals("multipart", server.takeRequest().requestUrl!!.queryParameter("uploadType"))
        for (parent in listOf("folder", "other")) {
            server.enqueue(reply(ids))
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
            server.enqueue(reply(receipt.replace("folder", parent)))
            assertEquals(parent == "folder", runCatching { files.uploadBackup("folder", file, true, "marker", hash) {} }.isSuccess)
            assertEquals(listOf("GET", "POST", "GET"), List(3) { server.takeRequest().method })
        }
    }

    @Test fun largeBackupUsesResumableSessionAndRechecksPlanBeforeSendingContent() = runBlocking {
        val file = dir.newFile("fixture.enc.zip")
        java.io.RandomAccessFile(file, "rw").use { it.setLength(5_000_001L) }
        server.enqueue(reply("""{"ids":["backup"]}"""))
        server.enqueue(code(200).setHeader("Location", server.url("/upload/drive/session")))
        var checks = 0
        val result = runCatching {
            files.uploadBackup("folder", file, true, "marker", "fixture") {
                if (++checks == 2) throw CancellationException("plan changed")
            }
        }
        assertTrue(result.exceptionOrNull() is CancellationException)
        assertEquals(2, server.requestCount)
        server.takeRequest()
        assertEquals("resumable", server.takeRequest().requestUrl!!.queryParameter("uploadType"))
    }

    @Test fun transientReadsRetryOnceAndRespectLongBackoff() = runBlocking {
        server.enqueue(code(503)); server.enqueue(reply("""{"files":[]}"""))
        assertTrue(files.list().isEmpty())
        repeat(2) { server.enqueue(code(502)) }
        assertEquals(502, (runCatching { files.list() }.exceptionOrNull() as GoogleDriveHttpException).statusCode)
        server.enqueue(code(429).setHeader("Retry-After", "60"))
        assertEquals(429, (runCatching { files.list() }.exceptionOrNull() as GoogleDriveHttpException).statusCode)
        assertEquals(5, server.requestCount)
    }

    @Test fun disconnectedDownloadRestartsWithoutAppendingPartialBytes() = runBlocking {
        val data = ByteArray(65536) { it.toByte() }
        val dest = dir.newFile().apply { writeText("previous") }
        server.enqueue(reply(item("id", data)))
        server.enqueue(MockResponse().setBody(okio.Buffer().write(data)).setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY))
        server.enqueue(MockResponse().setBody(okio.Buffer().write(data)))
        server.enqueue(reply(item("id", data)))
        files.download("id", dest)
        assertArrayEquals(data, dest.readBytes())
        assertEquals(4, server.requestCount)
    }

    @Test fun missingFinalReceiptOnlyAcceptsVerifiedPreallocatedFileWithoutReposting() = runBlocking {
        val data = byteArrayOf(42)
        for (valid in listOf(true, false)) {
            server.enqueue(reply("""{"files":[]}""")); server.enqueue(reply("""{"ids":["newid"]}"""))
            server.enqueue(code(200).setHeader("Location", server.url("/upload/drive/session")))
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
            server.enqueue(reply(item("newid", if (valid) data else byteArrayOf(43))))
            if (valid) server.enqueue(reply("""{"files":[${item("newid", data)}]}"""))
            assertEquals(valid, runCatching { files.create("root", "vault.kdbx", data) }.isSuccess)
            val requests = List(if (valid) 6 else 5) { server.takeRequest(2, TimeUnit.SECONDS)!! }
            assertEquals(1, requests.count { it.method == "PUT" })
            assertEquals(1, requests.count { it.method == "POST" })
            assertEquals("/drive/v3/files/newid", requests[4].requestUrl!!.encodedPath)
        }
    }

    @Test fun ambiguousNamesAcrossPagesAndIncompleteSearchNeverMeanAbsent() = runBlocking {
        server.enqueue(reply("""{"files":[{"id":"a","name":"a'b"}],"nextPageToken":"two"}"""))
        server.enqueue(reply("""{"files":[{"id":"b","name":"a'b"}]}"""))
        assertTrue(runCatching { files.child("root","a'b") }.isFailure)
        assertTrue(server.takeRequest().requestUrl!!.queryParameter("q")!!.contains("a\\'b"))
        assertEquals("two",server.takeRequest().requestUrl!!.queryParameter("pageToken"))
        server.enqueue(reply("""{"files":[],"incompleteSearch":true}""")); assertTrue(runCatching { files.child("root","x") }.isFailure)
        server.enqueue(code(403)); assertEquals(403,(runCatching { files.child("root","x") }.exceptionOrNull() as GoogleDriveHttpException).statusCode)
    }

    @Test fun onlyOneExplicit401RenewsThePinnedToken() = runBlocking {
        repeat(2) { server.enqueue(code(401)) }
        assertEquals(401,(runCatching { files.list() }.exceptionOrNull() as GoogleDriveHttpException).statusCode)
        assertEquals("Bearer test-0",server.takeRequest().getHeader("Authorization")); assertEquals("Bearer test-1",server.takeRequest().getHeader("Authorization")); assertEquals(1,generation)
    }

    @Test fun uploadSessionCannotRedirectBearerOrContentToAnotherHost() = runBlocking {
        val external = MockWebServer().also { it.start() }
        try {
            server.enqueue(reply("""{"files":[]}"""));server.enqueue(reply("""{"ids":["newid"]}"""));server.enqueue(code(200).setHeader("Location",external.url("/upload/drive/v3/files")))
            assertTrue(runCatching { files.create("root","vault.kdbx",byteArrayOf(42)) }.isFailure)
            assertEquals(0,external.requestCount);assertEquals(3,server.requestCount)
        } finally { external.shutdown() }
    }

    @Test fun metadataForAnotherFileCannotRedirectADownload() = runBlocking {
        val dest = dir.newFile().apply { writeText("original") }
        server.enqueue(reply(item("other", byteArrayOf(7))))
        server.enqueue(code(404))
        val failure = runCatching { files.download("vault", dest) }.exceptionOrNull()
        assertTrue(failure is KeePassSourceChangedException)
        assertEquals(1, server.requestCount)
        assertEquals("original", dest.readText())
    }

    @Test fun truncatedCorruptOrChangedDownloadsPreserveOldDestination() = runBlocking {
        val dest = dir.newFile().apply { writeText("original") };val data="expected bytes".toByteArray()
        server.enqueue(reply(item("id",data))); server.enqueue(reply("wrong"))
        assertTrue(runCatching { files.download("id",dest) }.isFailure);assertEquals("original",dest.readText())
        server.enqueue(reply(item("id",data))); server.enqueue(reply(String(data)));server.enqueue(reply(item("id",data,2)))
        assertTrue(runCatching { files.download("id",dest) }.isFailure);assertEquals("original",dest.readText())
        server.enqueue(reply(item("id",data))); server.enqueue(reply(String(data)));server.enqueue(reply(item("id",data)))
        files.download("id",dest);assertArrayEquals(data,dest.readBytes())
    }

    @Test fun cancellingInFlightDownloadKeepsDestinationAndRemovesTemporaryFile() = runBlocking {
        val dest = dir.newFile().apply { writeText("original") }
        val bytes = ByteArray(131072) { 42 }
        server.enqueue(reply(item("id", bytes)))
        server.enqueue(MockResponse().setBody(okio.Buffer().write(bytes)).throttleBody(1024,50,TimeUnit.MILLISECONDS))
        val work = launch(Dispatchers.IO) { files.download("id", dest) }
        repeat(2) { assertNotNull(server.takeRequest(5,TimeUnit.SECONDS)) }
        work.cancelAndJoin()
        assertEquals("original",dest.readText())
        assertEquals(listOf(dest),dir.root.listFiles()!!.toList())
    }

    /** A server which silently ignores a stale validator must never receive an update to the vault. */
    private inner class Drive(
        val ignoresCondition: Boolean = false,
        val race: Boolean = false,
        val probeReceipt: Boolean = false,
        val completeReceipt: Boolean = true,
        val fullMetadata: Boolean = false,
        val receiptTransform: (String) -> String = { it },
    ) : Dispatcher() {
        var probe: ByteArray? = null; var probeRev=1; var vaultRev=4;var vaultBytes="original".toByteArray(); var writes=0; var trashed=false
        override fun dispatch(request: RecordedRequest): MockResponse {
            val target=request.requestUrl!!;val path=target.encodedPath
            fun validator(id:String,v:Int) = reply("""{"id":"$id","etag":"\"$v\"","version":"$v"}""")
            return when {
                path.endsWith("/generateIds") -> reply("""{"ids":["probe"]}""")
                path=="/drive/v2/files" -> {
                    val body = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
                    assertEquals("probe", body.getValue("id").jsonPrimitive.content)
                    val title = body.getValue("title").jsonPrimitive.content
                    assertTrue(title.startsWith(".monica-write-check-"))
                    probe = byteArrayOf()
                    reply("""{"id":"probe","title":"$title","etag":"\"1\"","version":"1"}""")
                }
                path=="/drive/v2/files/probe" -> validator("probe",probeRev)
                path == "/drive/v2/files/vault" && fullMetadata &&
                    target.queryParameter("fields")?.contains("sha256Checksum") == true -> reply(buildJsonObject {
                        put("id", "vault")
                        put("title", "vault.kdbx")
                        put("mimeType", "application/octet-stream")
                        putJsonObject("labels") { put("trashed", false) }
                        put("version", vaultRev.toString())
                        put("etag", "\"$vaultRev\"")
                        put("fileSize", vaultBytes.size.toString())
                        put("sha256Checksum", digest(vaultBytes))
                    }.toString())
                path=="/drive/v2/files/vault" -> validator("vault",vaultRev)
                path=="/upload/drive/v2/files/probe" -> if (!ignoresCondition && request.getHeader("If-Match")!="\"$probeRev\"") code(412) else {
                    probeRev++
                    probe = request.body.readByteArray()
                    if (probeReceipt) validator("probe", probeRev) else reply("""{"id":"probe","version":"$probeRev"}""")
                }
                path=="/drive/v3/files/probe" && request.method=="PATCH" -> {trashed=true;reply("""{"id":"probe"}""")}
                path=="/drive/v3/files/probe" -> MockResponse().setBody(okio.Buffer().write(probe!!))
                path=="/upload/drive/v2/files/vault" -> {
                    writes++
                    if (race) {
                        vaultRev++
                        vaultBytes = "other client".toByteArray()
                    }
                    if (request.getHeader("If-Match") != "\"$vaultRev\"") return code(412)
                    vaultBytes = request.body.readByteArray()
                    vaultRev++
                    if (!completeReceipt) return validator("vault", vaultRev)
                    val result = buildJsonObject {
                        put("id", "vault")
                        put("title", "vault.kdbx")
                        put("mimeType", "application/octet-stream")
                        putJsonObject("labels") { put("trashed", false) }
                        put("version", vaultRev.toString())
                        put("etag", "\"$vaultRev\"")
                        put("fileSize", vaultBytes.size.toString())
                        put("sha256Checksum", digest(vaultBytes))
                    }
                    reply(receiptTransform(result.toString()))
                }
                path=="/drive/v3/files/vault" && target.queryParameter("alt") == "media" ->
                    MockResponse().setBody(okio.Buffer().write(vaultBytes))
                path=="/drive/v3/files/vault" -> reply(item("vault",vaultBytes,vaultRev))
                else -> code(500)
            }
        }
    }
    @Test fun preparingAnEditSharesTheProbeButStillGuardsTheActualPut() = runBlocking {
        val drive = Drive(probeReceipt = true)
        server.dispatcher = drive
        var checked = false
        files.prepareKdbxWrite("vault", "4") { checked = true }
        assertTrue(checked && drive.trashed)
        assertEquals(0, drive.writes)
        val prepared = server.requestCount
        val locked = IllegalStateException("locked")
        val failure = runCatching { files.replace("vault", "4", byteArrayOf(1)) { throw locked } }
        assertSame(locked, failure.exceptionOrNull())
        assertEquals(prepared, server.requestCount)
        drive.vaultRev++
        val changed = runCatching { files.replace("vault", "4", byteArrayOf(2)) }
        assertTrue(changed.exceptionOrNull() is KeePassSourceChangedException)
        assertEquals(prepared + 1, server.requestCount)
        assertArrayEquals("original".toByteArray(), drive.vaultBytes)
    }

    @Test fun metadataAdvanceSharesOneValidatorAndStillRejectsAConcurrentEdit() = runBlocking {
        val drive = Drive(fullMetadata = true)
        server.dispatcher = drive
        val hash = digest(drive.vaultBytes)
        assertEquals("4", files.prepareKdbxWrite("vault", "3", hash) {})
        val version = files.prepareKdbxWrite("vault", "3", hash) { fail() }
        assertEquals("4", version)
        val prepared = List(server.requestCount) { server.takeRequest() }
        assertEquals(1, prepared.count { it.requestUrl!!.encodedPath == "/drive/v2/files/vault" })
        drive.vaultRev++
        drive.vaultBytes = "other client".toByteArray()
        val result = runCatching { files.replace("vault", version, byteArrayOf(9)) }
        assertTrue(result.exceptionOrNull() is KeePassSourceChangedException)
        assertEquals("\"4\"", server.takeRequest().getHeader("If-Match"))
        assertEquals(prepared.size + 1, server.requestCount)
        assertArrayEquals("other client".toByteArray(), drive.vaultBytes)
    }

    @Test fun metadataAdvanceRequiresAnIdenticalBaseAndIncreasingVersion() = runBlocking {
        val drive = Drive(fullMetadata = true)
        server.dispatcher = drive
        for ((version, hash) in listOf("3" to digest(byteArrayOf(9)), "5" to digest(drive.vaultBytes))) {
            val result = runCatching { files.prepareKdbxWrite("vault", version, hash) { fail() } }
            assertTrue(result.exceptionOrNull() is KeePassSourceChangedException)
        }
        assertNull(drive.probe)
        assertEquals(0, drive.writes)
    }

    @Test fun revokedEditorAndStaleRevisionNeverCreateAProbe() = runBlocking {
        val drive = Drive()
        server.dispatcher = drive
        val failure = runCatching { files.prepareKdbxWrite("vault", "3") { fail() } }
        assertTrue(failure.exceptionOrNull() is KeePassSourceChangedException)
        val locked = IllegalStateException("locked")
        val revoked = runCatching { files.prepareKdbxWrite("vault", "4") { throw locked } }
        assertSame(locked, revoked.exceptionOrNull())
        assertEquals(2, server.requestCount)
        assertNull(drive.probe)
    }

    @Test fun lockDuringProbeStopsTheVaultWriteAfterProbeCleanup() = runBlocking {
        val drive = Drive(probeReceipt = true)
        server.dispatcher = drive
        val locked = IllegalStateException("locked")
        val failure = runCatching {
            files.replace("vault", "4", byteArrayOf(9)) {
                if (drive.trashed) throw locked
            }
        }.exceptionOrNull()
        assertSame(locked, failure)
        assertTrue(drive.trashed)
        assertEquals(0, drive.writes)
    }

    @Test fun reauthorizationRechecksTheSessionBeforeRetryingTheVaultWrite() = runBlocking {
        val drive = Drive(probeReceipt = true)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.requestUrl!!.encodedPath == "/upload/drive/v2/files/vault") return code(401)
                return drive.dispatch(request)
            }
        }
        val changed = IllegalStateException("source changed")
        val failure = runCatching {
            files.replace("vault", "4", byteArrayOf(9)) {
                if (generation > 0) throw changed
            }
        }.exceptionOrNull()
        assertSame(changed, failure)
        assertEquals(1, generation)
        val requests = List(server.requestCount) { server.takeRequest() }
        assertEquals(1, requests.count { it.requestUrl!!.encodedPath == "/upload/drive/v2/files/vault" })
    }

    @Test fun verifiedReceiptNeedsOnlyOneConditionalRequestPerSubsequentSave() = runBlocking {
        val remote = Drive(probeReceipt = true)
        server.dispatcher = remote
        val data = byteArrayOf(9)
        assertEquals(digest(data), files.replace("vault", "4", data).sha256)
        val first = List(server.requestCount) { server.takeRequest() }
        assertFalse(first.any { it.requestUrl!!.encodedPath == "/drive/v3/files/vault" })
        assertFalse(first.any { it.requestUrl!!.encodedPath == "/drive/v3/files" })
        val next = byteArrayOf(8)
        assertEquals(digest(next), files.replace("vault", "5", next).sha256)
        assertEquals(first.size + 1, server.requestCount)
        val put = server.takeRequest()
        assertEquals("PUT", put.method)
        assertEquals("\"5\"", put.getHeader("If-Match"))
        assertTrue(put.requestUrl!!.queryParameter("fields")!!.contains("sha256Checksum"))
        remote.vaultRev++
        remote.vaultBytes = byteArrayOf(7)
        val failure = runCatching { files.replace("vault", "6", data) }.exceptionOrNull()
        assertTrue(failure is KeePassSourceChangedException)
        assertArrayEquals(byteArrayOf(7), remote.vaultBytes)
        assertEquals(first.size + 2, server.requestCount)
    }

    @Test fun alternatingVaultsReuseOnlyTheirOwnAccountAndFileValidators() = runBlocking {
        val drive = Drive(probeReceipt = true, fullMetadata = true)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.requestUrl!!.encodedPath == "/drive/v2/files/other" ||
                    request.getHeader("Authorization") == "Bearer second") {
                    return reply(buildJsonObject {
                        put("id", request.requestUrl!!.pathSegments.last())
                        put("title", "other.kdbx")
                        put("mimeType", "application/octet-stream")
                        putJsonObject("labels") { put("trashed", false) }
                        put("version", "5")
                        put("etag", "\"different\"")
                    }.toString())
                }
                return drive.dispatch(request)
            }
        }
        files.replace("vault", "4", byteArrayOf(1))
        files.kdbxMetadata("other")
        val otherAccount = GoogleDriveFiles("second", strings, { "second" }, {}, server.url("/"))
        otherAccount.kdbxMetadata("vault")
        val before = server.requestCount
        repeat(before) { server.takeRequest() }
        val worker = GoogleDriveFiles("test", strings, { "worker" }, {}, server.url("/"))
        worker.prepareKdbxWrite("vault", "5") { fail() }
        worker.replace("vault", "5", byteArrayOf(2))
        assertEquals(before + 1, server.requestCount)
        val put = server.takeRequest()
        assertEquals("/upload/drive/v2/files/vault", put.requestUrl!!.encodedPath)
        assertEquals("\"5\"", put.getHeader("If-Match"))
        assertEquals("Bearer worker", put.getHeader("Authorization"))
    }

    @Test fun boundMetadataProvidesTheWriteConditionOnlyForItsOwnRevision() = runBlocking {
        val drive = Drive(probeReceipt = true)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.requestUrl!!.encodedPath == "/drive/v2/files/vault" &&
                    "sha256Checksum" in request.requestUrl!!.queryParameter("fields").orEmpty()) {
                    val metadata = buildJsonObject {
                        put("id", "vault")
                        put("title", "v.kdbx")
                        put("mimeType", "application/octet-stream")
                        putJsonObject("labels") { put("trashed", false) }
                        put("fileSize", drive.vaultBytes.size)
                        put("sha256Checksum", digest(drive.vaultBytes))
                        put("version", "4")
                        put("etag", "\"4\"")
                    }
                    return reply(metadata.toString())
                }
                return drive.dispatch(request)
            }
        }
        val stat = files.kdbxMetadata("vault")
        assertEquals(digest(drive.vaultBytes), stat.sha256)
        assertEquals("v.kdbx", stat.name)
        assertEquals("4", stat.version)
        assertEquals("5", files.replace("vault", "4", byteArrayOf(1)).version)
        val requests = List(server.requestCount) { server.takeRequest() }
        assertEquals(1, requests.count { it.requestUrl!!.encodedPath == "/drive/v2/files/vault" })
        assertEquals("\"4\"", requests.single { it.requestUrl!!.encodedPath == "/upload/drive/v2/files/vault" }.getHeader("If-Match"))
        assertTrue(runCatching { files.replace("vault", "4", byteArrayOf(2)) }.exceptionOrNull() is KeePassSourceChangedException)
        assertEquals(1, drive.writes)
    }

    @Test fun missingStrongTagRequiresFreshValidatorOnNextSave() = runBlocking {
        server.dispatcher = Drive(receiptTransform = { json ->
            JsonObject(Json.parseToJsonElement(json).jsonObject - "etag").toString()
        })
        files.replace("vault", "4", byteArrayOf(9))
        repeat(server.requestCount) { server.takeRequest() }
        files.replace("vault", "5", byteArrayOf(8))
        assertEquals("/drive/v2/files/vault", server.takeRequest().requestUrl!!.encodedPath)
        assertEquals("\"5\"", server.takeRequest().getHeader("If-Match"))
    }

    @Test fun incompleteReceiptUsesOnlyMetadataWhenItConfirmsTheExactRevision() = runBlocking {
        server.dispatcher = Drive(completeReceipt = false)
        val data = byteArrayOf(9)
        assertEquals(digest(data), files.replace("vault", "4", data).sha256)
        val reads = List(server.requestCount) { server.takeRequest() }
            .filter { it.requestUrl!!.encodedPath == "/drive/v3/files/vault" }
        assertNull(reads.single().requestUrl!!.queryParameter("alt"))
    }

    @Test fun invalidReceiptsCannotBeRescuedByLaterMetadataOrSeedTheValidatorCache() = runBlocking {
        val data = byteArrayOf(9)
        val changes = listOf(
            "id" to JsonPrimitive("other"), "fileSize" to JsonPrimitive("9"),
            "version" to JsonPrimitive("4"), "version" to JsonPrimitive("unknown"),
            "sha256Checksum" to JsonPrimitive(digest(byteArrayOf(1))),
            "mimeType" to JsonPrimitive("application/vnd.google-apps.folder"),
            "labels" to buildJsonObject { put("trashed", true) }, "etag" to JsonPrimitive("\"4\"")
        )
        for ((key, value) in changes) {
            val remote = Drive(receiptTransform = { json ->
                JsonObject(Json.parseToJsonElement(json).jsonObject + (key to value)).toString()
            })
            server.dispatcher = remote
            val before = server.requestCount
            assertTrue(key, runCatching { files.replace("vault", "4", data) }.exceptionOrNull() is java.io.IOException)
            val requests = List(server.requestCount - before) { server.takeRequest() }
            assertFalse(requests.any { it.requestUrl!!.encodedPath == "/drive/v3/files/vault" })
            assertEquals(1, remote.writes)
            remote.vaultRev++
            assertTrue(runCatching { files.replace("vault", "5", data) }.exceptionOrNull() is KeePassSourceChangedException)
            assertEquals("/drive/v2/files/vault", server.takeRequest().requestUrl!!.encodedPath)
            assertEquals(1, remote.writes)
        }
    }

    @Test fun missingDigestRequiresStableMatchingMedia() = runBlocking {
        val data = byteArrayOf(9)
        for (mode in listOf("wrong", "changed", "stable")) {
            val remote = Drive(completeReceipt = false)
            var reads = 0
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val url = request.requestUrl!!
                    if (url.encodedPath != "/drive/v3/files/vault") return remote.dispatch(request)
                    if (url.queryParameter("alt") == "media") {
                        if (mode == "wrong") return reply("wrong")
                        if (mode == "changed") remote.vaultRev++
                        return remote.dispatch(request)
                    }
                    reads++
                    return reply("""{"id":"vault","name":"vault.kdbx","version":"${remote.vaultRev}","size":"1"}""")
                }
            }
            val attempt = runCatching { files.replace("vault", "4", data) }
            assertEquals(mode, mode == "stable", attempt.isSuccess)
            assertEquals(if (mode == "wrong") 1 else 2, reads)
            assertEquals(1, remote.writes)
        }
    }

    @Test fun preparedCreationOverlapsLocalWorkAndBothPostUploadChecks() = runBlocking {
        val bytes = byteArrayOf(3, 4)
        val receipt = item("allocated", bytes)
        val preparation = java.util.concurrent.CountDownLatch(3)
        val confirmation = java.util.concurrent.CountDownLatch(2)
        val uploaded = java.util.concurrent.atomic.AtomicBoolean()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl!!.encodedPath
                if (request.method == "POST") {
                    if (preparation.count != 0L || !uploaded.compareAndSet(false, true)) return code(400)
                    return reply(receipt)
                }
                if (!uploaded.get()) {
                    preparation.countDown()
                    if (!preparation.await(3, TimeUnit.SECONDS)) return code(400)
                    return if (path.endsWith("/generateIds")) reply("""{"ids":["allocated"]}""") else reply("""{"files":[]}""")
                }
                confirmation.countDown()
                if (!confirmation.await(3, TimeUnit.SECONDS)) return code(400)
                return when (path) {
                    "/drive/v3/files" -> reply("""{"files":[$receipt]}""")
                    "/drive/v2/files/allocated" -> reply("""{"id":"allocated","title":"vault.kdbx","mimeType":"application/octet-stream","fileSize":"2","version":"1","labels":{"trashed":false},"sha256Checksum":"${digest(bytes)}"}""")
                    else -> code(400)
                }
            }
        }
        val created = files.createPreparedKdbx("root", "vault.kdbx", null, {}) {
            preparation.countDown()
            check(preparation.await(3, TimeUnit.SECONDS))
            bytes
        }
        assertSame(bytes, created.bytes)
        assertEquals(created.receipt.id, created.current.id)
        assertEquals(digest(bytes), created.current.sha256)
        assertEquals(5, server.requestCount)
    }

    @Test fun preparedCreationDoesNotUploadAfterCancellationOrRevocation() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.method != "GET" -> code(400)
                request.requestUrl!!.encodedPath.endsWith("/generateIds") -> reply("""{"ids":["reserved"]}""")
                else -> reply("""{"files":[]}""")
            }
        }
        val cancelled = runCatching {
            files.createPreparedKdbx("root", "vault.kdbx", null, {}) { throw CancellationException() }
        }
        assertTrue(cancelled.exceptionOrNull() is CancellationException)
        var checks = 0
        val expired = runCatching {
            files.createPreparedKdbx("root", "vault.kdbx", null, { check(++checks == 1) }) { byteArrayOf(1) }
        }
        assertTrue(expired.exceptionOrNull() is IllegalStateException)
        repeat(server.requestCount) { assertEquals("GET", server.takeRequest().method) }
    }

    @Test fun smallKdbxCreationUsesOneUploadAndChecksTheAllocatedFile() = runBlocking {
        val bytes = byteArrayOf(1, 2, 3)
        val receipt = item("allocated", bytes)
        val lookups = java.util.concurrent.CountDownLatch(2)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.method == "POST") return reply(receipt)
                if (lookups.count == 0L) return reply("""{"files":[$receipt]}""")
                lookups.countDown()
                if (!lookups.await(3, TimeUnit.SECONDS)) return code(400)
                return if (request.requestUrl!!.encodedPath.endsWith("/generateIds")) {
                    reply("""{"ids":["allocated"]}""")
                } else reply("""{"files":[]}""")
            }
        }
        val created = files.createKdbx("root", "vault.kdbx", bytes)
        assertEquals("allocated", created.id)
        assertEquals("1", created.version)
        assertEquals(4, server.requestCount)
        val upload = List(4) { server.takeRequest() }.single { it.method == "POST" }
        assertEquals("multipart", upload.requestUrl!!.queryParameter("uploadType"))
    }

    @Test fun explicitCreationOverlapsProbeAndStillRequiresAVaultValidator() = runBlocking {
        val drive = Drive(probeReceipt = true)
        val bytes = byteArrayOf(7)
        val receipt = item("vault", bytes, 4)
        val reserved = java.util.concurrent.atomic.AtomicBoolean()
        val uploaded = java.util.concurrent.atomic.AtomicBoolean()
        val both = java.util.concurrent.CountDownLatch(2)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl!!.encodedPath
                if (path.endsWith("/generateIds") && reserved.compareAndSet(false, true)) {
                    return reply("""{"ids":["vault"]}""")
                }
                if (path == "/drive/v3/files") {
                    return if (uploaded.get()) reply("""{"files":[$receipt]}""") else reply("""{"files":[]}""")
                }
                if (path == "/upload/drive/v3/files" || path == "/drive/v2/files") {
                    both.countDown()
                    if (!both.await(3, TimeUnit.SECONDS)) return code(400)
                }
                if (path == "/upload/drive/v3/files") {
                    uploaded.set(true)
                    return reply(receipt)
                }
                return drive.dispatch(request)
            }
        }
        coroutineScope { files.createKdbx("root", "vault.kdbx", bytes, preparationScope = this) }
        assertTrue(drive.trashed)
        assertEquals(0, drive.writes)
        val count = server.requestCount
        files.replace("vault", "4", byteArrayOf(8))
        assertEquals(count + 2, server.requestCount)
        assertEquals(1, drive.writes)
    }

    @Test fun reservedIdDoesNotAllowUploadingOverAnExistingName() = runBlocking {
        val existing = item("existing", byteArrayOf(1))
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.method != "GET" -> code(400)
                request.requestUrl!!.encodedPath.endsWith("/generateIds") -> reply("""{"ids":["other"]}""")
                else -> reply("""{"files":[$existing]}""")
            }
        }
        val failure = runCatching { files.createKdbx("root", "vault.kdbx", byteArrayOf(2), preparationScope = this) }.exceptionOrNull()
        assertTrue(failure is java.io.IOException)
        val requests = List(server.requestCount) { server.takeRequest() }
        assertTrue(requests.any { it.requestUrl!!.encodedPath == "/drive/v3/files" })
        assertTrue(requests.all { it.method == "GET" })
    }

    @Test fun completeProbeReceiptStillRequiresStaleWriteRejectionAndReadback() = runBlocking {
        val remote = Drive(probeReceipt = true)
        server.dispatcher = remote
        files.replace("vault", "4", byteArrayOf(9))
        val requests = List(server.requestCount) { server.takeRequest() }
        assertEquals(0, requests.count { it.requestUrl!!.encodedPath == "/drive/v2/files/probe" })
        assertEquals(2, requests.count { it.requestUrl!!.encodedPath == "/upload/drive/v2/files/probe" })
        assertTrue(requests.any { it.requestUrl!!.encodedPath == "/drive/v3/files/probe" &&
            it.requestUrl!!.queryParameter("alt") == "media" })
        assertTrue(remote.trashed)
        assertEquals(1, remote.writes)
    }

    @Test fun staleDriveVersionStopsBeforeCreatingAProbe() = runBlocking {
        val remote = Drive()
        server.dispatcher = remote
        val failure = runCatching { files.replace("vault", "3", byteArrayOf(9)) }.exceptionOrNull()
        assertTrue(failure is KeePassSourceChangedException)
        assertEquals(1, server.requestCount)
        assertNull(remote.probe)
        assertEquals(0, remote.writes)
    }

    @Test fun unsafeProviderOnlyChangesTheDisposableProbe() = runBlocking {
        val remote = Drive(ignoresCondition = true, probeReceipt = true)
        server.dispatcher = remote
        repeat(2) { assertTrue(runCatching { files.replace("vault","4",byteArrayOf(9)) }.isFailure) }
        assertTrue(remote.trashed);assertEquals(0,remote.writes);assertEquals("original",String(remote.vaultBytes))
    }
    @Test fun interveningWriteWinsAndIsNeverRetriedUnconditionally() = runBlocking {
        val remote=Drive(race=true);server.dispatcher=remote
        assertTrue(runCatching { files.replace("vault","4",byteArrayOf(9)) }.exceptionOrNull() is KeePassSourceChangedException)
        assertEquals(1,remote.writes);assertEquals("other client",String(remote.vaultBytes));assertTrue(remote.trashed)
    }
    @Test fun safeProviderAcceptsOnlyMatchingGenerationAndVerifiesWrittenBytes() = runBlocking {
        val remote=Drive();server.dispatcher=remote
        assertEquals("5",files.replace("vault","4",byteArrayOf(9)).version);assertArrayEquals(byteArrayOf(9),remote.vaultBytes)
        val requests = List(server.requestCount) { server.takeRequest() }
        assertEquals(1, requests.count { it.requestUrl!!.encodedPath == "/drive/v2/files/probe" })
        assertTrue(runCatching { files.replace("vault","4",byteArrayOf(8)) }.exceptionOrNull() is KeePassSourceChangedException)
        assertEquals(1,remote.writes);assertTrue(remote.trashed)
    }
}
