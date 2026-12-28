package takagi.ru.monica.utils

import takagi.ru.monica.localization.xmlTestStrings

import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OneDriveMdbxProviderTest {
    @Test fun knownKdbxRevisionUsesConditionalPutThenIndependentReadback() = runBlocking {
        val cache = tempDirectory()
        val server = MockWebServer().apply { start() }
        try {
            val strings = xmlTestStrings("en")
            val file = OneDriveKeePassFileSource("fixture", itemId = "item-1", remotePath = "vault.kdbx",
                accessTokenProvider = OneDriveAccessTokenProvider { "fixture" }, httpClient = OkHttpClient(),
                graphBaseUrl = server.url("/v1.0").toString(), cacheDirectory = cache, strings = strings)
            val bytes = "encrypted fixture".toByteArray()
            server.enqueue(MockResponse().setBody(driveItemJson("new", bytes.size.toLong())))
            server.enqueue(MockResponse().setBody(okio.Buffer().write(bytes)))
            val receipt = file.writeWorkingCopy(bytes, GoogleDriveKeePassSupport.sha256Hex(bytes), "base-hash",
                "previous", "item-1", strings).receipt
            assertEquals("new", receipt.etag)
            assertArrayEquals(bytes, file.read())
            assertEquals(2, server.requestCount)
            val upload = server.takeRequest()
            assertEquals("PUT", upload.method)
            assertEquals("previous", upload.getHeader("If-Match"))
            assertEquals("GET", server.takeRequest().method)
        } finally { server.shutdown(); cache.deleteRecursively() }
    }

    @Test fun largeKdbxUploadResumesFromTheServerContinuationRange() = runBlocking {
        val server = MockWebServer()
        server.start()
        val payload = ByteArray(3 * 1024 * 1024 + 1) { (it % 251).toByte() }
        val cacheDirectory = tempDirectory()
        try {
            server.enqueue(MockResponse().setResponseCode(200).setBody(
                """{"uploadUrl":"${server.url("/upload-session")}"}"""
            ))
            server.enqueue(MockResponse().setResponseCode(202).setBody("""{"nextExpectedRanges":["0-"]}"""))
            server.enqueue(MockResponse().setResponseCode(201).setBody(driveItemJson("etag-new", payload.size.toLong())))
            source(server, cacheDirectory).write(payload, "etag-old")
            server.takeRequest(5, TimeUnit.SECONDS)!!
            val first = server.takeRequest(20, TimeUnit.SECONDS)!!
            val resumed = server.takeRequest(20, TimeUnit.SECONDS)!!
            assertEquals("bytes 0-${payload.size - 1}/${payload.size}", first.getHeader("Content-Range"))
            assertEquals(first.getHeader("Content-Range"), resumed.getHeader("Content-Range"))
        } finally {
            cacheDirectory.deleteRecursively()
            server.shutdown()
        }
    }
    @Test fun uploadSessionContinuationUsesTheServerOffset() {
        val cacheDirectory = tempDirectory()
        try {
            val source = source(MockWebServer(), cacheDirectory)
            assertEquals(7L, source.nextExpectedOffset("""{"nextExpectedRanges":["7-"]}""", 10L, 20L))
            assertEquals(10L, source.nextExpectedOffset("{}", 10L, 20L))
            assertTrue(runCatching {
                source.nextExpectedOffset("""{"nextExpectedRanges":["21-"]}""", 10L, 20L)
            }.isFailure)
        } finally {
            cacheDirectory.deleteRecursively()
        }
    }
    @Test
    fun createOnlyUsesGraphConflictFailAndBearerToken() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(
            MockResponse()
                .setResponseCode(201)
                .setBody(driveItemJson("etag-created", 16))
        )
        server.start()
        val cacheDirectory = tempDirectory()
        val sourceFile = tempFile("one-drive-create")
        try {
            val result = source(server, cacheDirectory).writeFrom(
                sourceFile,
                MdbxRemoteWriteMode.CREATE_ONLY
            )
            assertEquals("etag-created", result.versionToken)
            val metadata = server.takeRequest(5, TimeUnit.SECONDS)!!
            val upload = server.takeRequest(5, TimeUnit.SECONDS)!!
            assertEquals("GET", metadata.method)
            assertEquals("PUT", upload.method)
            assertEquals(
                "fail",
                upload.requestUrl?.queryParameter("@microsoft.graph.conflictBehavior")
            )
            assertEquals("Bearer test-token", upload.getHeader("Authorization"))
            assertArrayEquals(sourceFile.readBytes(), upload.body.readByteArray())
        } finally {
            sourceFile.delete()
            cacheDirectory.deleteRecursively()
            server.shutdown()
        }
    }

    @Test
    fun ifMatchUsesExactEtagAndRejectsStaleMetadata() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setBody(driveItemJson("etag-current", 7)))
        server.enqueue(MockResponse().setResponseCode(200).setBody(driveItemJson("etag-next", 7)))
        server.enqueue(MockResponse().setResponseCode(200).setBody(driveItemJson("etag-current", 7)))
        server.start()
        val cacheDirectory = tempDirectory()
        val sourceFile = tempFile("replace")
        try {
            val source = source(server, cacheDirectory)
            source.writeFrom(
                sourceFile,
                MdbxRemoteWriteMode.IF_MATCH,
                expectedVersion = "etag-current"
            )
            server.takeRequest(5, TimeUnit.SECONDS)!!
            val upload = server.takeRequest(5, TimeUnit.SECONDS)!!
            assertEquals("etag-current", upload.getHeader("If-Match"))

            val stale = runCatching {
                source.writeFrom(
                    sourceFile,
                    MdbxRemoteWriteMode.IF_MATCH,
                    expectedVersion = "etag-stale"
                )
            }.exceptionOrNull()
            assertTrue(stale is java.io.IOException)
            val staleMetadata = server.takeRequest(5, TimeUnit.SECONDS)!!
            assertEquals("GET", staleMetadata.method)
            assertEquals(3, server.requestCount)
        } finally {
            sourceFile.delete()
            cacheDirectory.deleteRecursively()
            server.shutdown()
        }
    }

    @Test
    fun existingIdenticalImmutableObjectIsIdempotent() = runBlocking {
        val bytes = "same-object".toByteArray()
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(driveItemJson("etag-same", bytes.size.toLong()))
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(Buffer().write(bytes))
        )
        server.start()
        val cacheDirectory = tempDirectory()
        val sourceFile = File.createTempFile("onedrive-identical-", ".bin").apply {
            writeBytes(bytes)
        }
        try {
            val result = source(server, cacheDirectory).writeFrom(
                sourceFile,
                MdbxRemoteWriteMode.CREATE_ONLY
            )
            assertEquals("etag-same", result.versionToken)
            val metadata = server.takeRequest(5, TimeUnit.SECONDS)!!
            val download = server.takeRequest(5, TimeUnit.SECONDS)!!
            assertEquals("GET", metadata.method)
            assertEquals("GET", download.method)
            assertTrue(download.path?.endsWith("/content") == true)
            assertEquals(2, server.requestCount)
        } finally {
            sourceFile.delete()
            cacheDirectory.deleteRecursively()
            server.shutdown()
        }
    }

    @Test
    fun non404MetadataFailureIsPropagated() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(401).setBody("denied"))
        server.start()
        val cacheDirectory = tempDirectory()
        try {
            val error = runCatching { source(server, cacheDirectory).stat() }.exceptionOrNull()
            assertTrue(error is OneDriveHttpException)
            assertEquals(401, (error as OneDriveHttpException).statusCode)
        } finally {
            cacheDirectory.deleteRecursively()
            server.shutdown()
        }
    }

    @Test
    fun localizedPreconditionFailuresRemainConflictsAndNeverOverwriteStaleFiles() = runBlocking {
        val server = MockWebServer().apply { start() }
        val cacheDirectory = tempDirectory()
        val sourceFile = tempFile("replace")
        try {
            listOf("en", "zh", "lzh", "pl", "fr").forEach { locale ->
                val strings = xmlTestStrings(locale)
                val localizedSource = source(server, cacheDirectory, strings)
                server.enqueue(MockResponse().setBody(driveItemJson("current", 7)))
                val before = server.requestCount
                val stale = runCatching {
                    localizedSource.writeFrom(sourceFile, MdbxRemoteWriteMode.IF_MATCH, "old")
                }.exceptionOrNull()
                assertTrue(stale is takagi.ru.monica.keepass.KeePassSourceChangedException)
                assertEquals(strings.get(takagi.ru.monica.R.string.cloud_message_remote_changed), stale?.message)
                assertEquals(before + 1, server.requestCount)
                assertEquals("GET", server.takeRequest(5, TimeUnit.SECONDS)!!.method)

                // The server can change after the metadata check; HTTP 412 must still block the write.
                server.enqueue(MockResponse().setBody(driveItemJson("current", 7)))
                server.enqueue(MockResponse().setResponseCode(412))
                val rejected = runCatching {
                    localizedSource.writeFrom(sourceFile, MdbxRemoteWriteMode.IF_MATCH, "current")
                }.exceptionOrNull()!!
                assertEquals("GET", server.takeRequest(5, TimeUnit.SECONDS)!!.method)
                val upload = server.takeRequest(5, TimeUnit.SECONDS)!!
                assertEquals("current", upload.getHeader("If-Match"))
                assertEquals(
                    takagi.ru.monica.sync.SyncErrorKind.CONFLICT,
                    takagi.ru.monica.sync.classifySyncFailure(java.io.IOException("Upload failed", rejected)).kind
                )
            }
        } finally {
            sourceFile.delete()
            cacheDirectory.deleteRecursively()
            server.shutdown()
        }
    }

    @Test
    fun pathSegmentsUseRfc3986EncodingWithoutAndroidRuntime() {
        assertEquals(
            "%E8%B4%A6%E6%88%B7%20A%21",
            OneDriveKeePassFileSource.encodePathSegment("账户 A!")
        )
    }

    private fun source(
        server: MockWebServer,
        cacheDirectory: File,
        strings: StringResolver = xmlTestStrings("en")
    ): OneDriveKeePassFileSource = OneDriveKeePassFileSource(
        accountIdentifier = "test-account",
        remotePath = "main.mdbx",
        accessTokenProvider = OneDriveAccessTokenProvider { "test-token" },
        httpClient = OkHttpClient(),
        graphBaseUrl = server.url("/v1.0").toString().trimEnd('/'),
        cacheDirectory = cacheDirectory,
        strings = strings,
    )

    private fun tempFile(content: String): File =
        File.createTempFile("onedrive-provider-", ".bin").apply { writeText(content) }

    private fun tempDirectory(): File =
        kotlin.io.path.createTempDirectory("onedrive-provider-cache-").toFile()

    private fun driveItemJson(etag: String, size: Long): String =
        """{"id":"item-1","name":"main.mdbx","size":$size,"eTag":"$etag","file":{}}"""
}
