package takagi.ru.monica.utils

import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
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
    ) : Dispatcher() {
        var probe: ByteArray? = null; var probeRev=1; var vaultRev=4;var vaultBytes="original".toByteArray(); var writes=0; var trashed=false
        override fun dispatch(request: RecordedRequest): MockResponse {
            val target=request.requestUrl!!;val path=target.encodedPath
            fun validator(id:String,v:Int) = reply("""{"id":"$id","etag":"\"$v\"","version":"$v"}""")
            return when {
                path=="/drive/v3/files" -> reply("""{"files":[${probe?.let { item("probe",it,probeRev) }.orEmpty()}]}""")
                path.endsWith("/generateIds") -> reply("""{"ids":["probe"]}""")
                path=="/upload/drive/v3/files" -> {
                    assertEquals("multipart", target.queryParameter("uploadType"))
                    assertTrue(request.body.readUtf8().contains("\r\n\r\n\u0000\r\n"))
                    probe = byteArrayOf(0)
                    reply(item("probe", probe!!))
                }
                path=="/drive/v2/files/probe" -> validator("probe",probeRev)
                path=="/drive/v2/files/vault" -> validator("vault",vaultRev)
                path=="/upload/drive/v2/files/probe" -> if (!ignoresCondition && request.getHeader("If-Match")!="\"$probeRev\"") code(412) else {
                    probeRev++
                    probe = request.body.readByteArray()
                    if (probeReceipt) validator("probe", probeRev) else reply("""{"id":"probe","version":"$probeRev"}""")
                }
                path=="/drive/v3/files/probe" && request.method=="PATCH" -> {trashed=true;reply("""{"id":"probe"}""")}
                path=="/drive/v3/files/probe" -> MockResponse().setBody(okio.Buffer().write(probe!!))
                path=="/upload/drive/v2/files/vault" -> {writes++; if(race){vaultRev++;vaultBytes="other client".toByteArray()}
                    if(request.getHeader("If-Match")!="\"$vaultRev\"") code(412) else {vaultBytes=request.body.readByteArray();vaultRev++;validator("vault", vaultRev)} }
                path=="/drive/v3/files/vault" && target.queryParameter("alt") == "media" ->
                    MockResponse().setBody(okio.Buffer().write(vaultBytes))
                path=="/drive/v3/files/vault" -> reply(item("vault",vaultBytes,vaultRev))
                else -> code(500)
            }
        }
    }
    @Test fun repeatedWriteUsesTheExactReturnedConditionAndOverlapsBothReads() = runBlocking {
        val remote = Drive()
        val readers = java.util.concurrent.CountDownLatch(2)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.requestUrl!!.encodedPath == "/drive/v3/files/vault") {
                    readers.countDown()
                    if (!readers.await(3, TimeUnit.SECONDS)) return code(408)
                }
                return remote.dispatch(request)
            }
        }
        val data = byteArrayOf(9)
        assertArrayEquals(data, files.replaceKdbxAndReadBack("vault", "4", data).second)
        val before = server.requestCount
        val next = byteArrayOf(8)
        assertArrayEquals(next, files.replaceKdbxAndReadBack("vault", "5", next).second)
        assertEquals(3, server.requestCount - before)
        remote.vaultRev++
        remote.vaultBytes = byteArrayOf(7)
        val failure = runCatching { files.replaceKdbxAndReadBack("vault", "6", data) }.exceptionOrNull()
        assertTrue(failure is KeePassSourceChangedException)
        assertArrayEquals(byteArrayOf(7), remote.vaultBytes)
        assertEquals(4, server.requestCount - before)
    }

    @Test fun matchingMetadataCannotHideAnIncorrectDownload() = runBlocking {
        val remote = Drive()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val url = request.requestUrl!!
                if (url.encodedPath.endsWith("/vault") && url.queryParameter("alt") == "media") return reply("wrong")
                return remote.dispatch(request)
            }
        }
        val failure = runCatching { files.replaceKdbxAndReadBack("vault", "4", byteArrayOf(9)) }.exceptionOrNull()
        assertTrue(failure is java.io.IOException)
        assertEquals(1, remote.writes)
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

    @Test fun reservedIdDoesNotAllowUploadingOverAnExistingName() = runBlocking {
        val existing = item("existing", byteArrayOf(1))
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.method != "GET" -> code(400)
                request.requestUrl!!.encodedPath.endsWith("/generateIds") -> reply("""{"ids":["other"]}""")
                else -> reply("""{"files":[$existing]}""")
            }
        }
        val failure = runCatching { files.createKdbx("root", "vault.kdbx", byteArrayOf(2)) }.exceptionOrNull()
        assertTrue(failure is java.io.IOException)
        val requests = List(server.requestCount) { server.takeRequest() }
        assertTrue(requests.any { it.requestUrl!!.encodedPath == "/drive/v3/files" })
        assertTrue(requests.all { it.method == "GET" })
    }

    @Test fun completeProbeReceiptStillRequiresStaleWriteRejectionAndReadback() = runBlocking {
        val remote = Drive(probeReceipt = true)
        server.dispatcher = remote
        files.replaceKdbxAndReadBack("vault", "4", byteArrayOf(9))
        val requests = List(server.requestCount) { server.takeRequest() }
        assertEquals(1, requests.count { it.requestUrl!!.encodedPath == "/drive/v2/files/probe" })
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
        assertEquals(2, requests.count { it.requestUrl!!.encodedPath == "/drive/v2/files/probe" })
        assertTrue(runCatching { files.replace("vault","4",byteArrayOf(8)) }.exceptionOrNull() is KeePassSourceChangedException)
        assertEquals(1,remote.writes);assertTrue(remote.trashed)
    }
}
