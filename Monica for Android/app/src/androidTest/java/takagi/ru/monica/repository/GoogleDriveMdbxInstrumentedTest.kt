package takagi.ru.monica.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.utils.*
import uniffi.mdbx_ffi.MdbxTigaMode
import uniffi.mdbx_ffi.MdbxWriteCommand
import uniffi.mdbx_ffi.createVaultWithTigaMode

/** Real native vault, real Drive adapter, and an isolated in-process Drive HTTP peer. No Google account. */
@RunWith(AndroidJUnit4::class)
class GoogleDriveMdbxInstrumentedTest {
    @Test fun publishBootstrapThenReopenAndPullIncrementalCommit() = runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val room = PasswordDatabase.getDatabase(ctx)
        val security = SecurityManager(ctx)
        val dao = room.localMdbxDatabaseDao()
        val repo = Mdbx2Repository(ctx, dao, security)
        val state = MdbxSyncStateStore(room.mdbxSyncStateDao())
        val dir = File(ctx.filesDir, "mdbx2").apply { mkdirs() }
        val scratch = File(ctx.cacheDir, "drive-${UUID.randomUUID()}").apply { mkdirs() }
        val copies = List(2) { File(dir,"${UUID.randomUUID()}.mdbx") }
        val ids = mutableListOf<Long>()
        val password = "fixture-drive-only"
        val vault = "test.mdbx"
        val peer = DrivePeer()
        val files = GoogleDriveFiles("fixture", AppLocaleStringResolver(ctx), { "offline-test-token" }, {}, peer.origin, peer.client)
        val transport = GoogleDriveMdbxRemoteTransport(files,"fixture","root",vault,null,null,creating = true)
        val sync = Mdbx2RemoteSyncCoordinator(scratch,Mdbx2RepositorySyncSessionProvider(repo),state)
        suspend fun register(file: File) = dao.insertDatabase(LocalMdbxDatabase(name = "Drive fixture", filePath = vault,
            workingCopyPath = file.absolutePath, engineType = MdbxEngineType.RUST_MDBX2.name,
            sourceType = MdbxSourceType.REMOTE_GOOGLE_DRIVE.name, encryptedPassword = security.encryptData(password))).also(ids::add)
        Mdbx2NativeRuntime.ensureLoaded()
        try {
            createVaultWithTigaMode(copies.first().absolutePath,password,"fixture",MdbxTigaMode.SKY).close()
            val a = register(copies.first())
            sync.publishBootstrap(a,vault,transport)
            val binding = GoogleMdbxBinding.decode(transport.binding().encode())
            val cold = GoogleDriveMdbxRemoteTransport(files,binding.account,binding.parent,vault,binding.bootstrap,binding.sidecar)
            sync.downloadBootstrapTo(vault,cold,copies.last())
            val b = register(copies.last()); sync.registerDownloadedBootstrap(b,vault)
            val titles = listOf("Arrived via Drive", "Second Drive commit", "Third Drive commit")
            for (title in titles) {
                repo.withVaultForSync(a) { _, opened ->
                    opened.executeWriteOperation(UUID.randomUUID().toString(), "fixture-device", listOf(
                        MdbxWriteCommand.CreateProject(UUID.randomUUID().toString(), title)))
                }
                assertTrue(sync.synchronize(a, vault, transport).uploadedSegments > 0)
            }
            assertEquals(0, sync.synchronize(b,vault,cold).blockedStreams)
            val received = repo.withReadVaultForSync(b) { _, opened ->
                opened.listCollectionSummaries(20u, null).items.map { it.title }
            }
            assertTrue(received.containsAll(titles))
        } finally {
            ids.forEach { Mdbx2NativeReadSessions.invalidate(it); state.delete(it); dao.deleteDatabaseById(it) }
            copies.filter(File::exists).forEach { repo.deleteOwnedVaultFile(it) }
            check(scratch.canonicalFile.parentFile == ctx.cacheDir.canonicalFile); scratch.deleteRecursively()
        }
    }

    private class DrivePeer {
        val origin = "https://drive.test/".toHttpUrl()
        private val metadata = java.util.concurrent.ConcurrentHashMap<String, JSONObject>()
        private val bytes = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
        private val pending = mutableMapOf<String,JSONObject>()
        private fun store(info: JSONObject, data: ByteArray): String {
            val key = info.getString("id")
            bytes[key] = data
            val sha = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
            info.put("size", data.size.toString()).put("version", "1").put("sha256Checksum", sha)
            metadata[key] = info
            return info.toString()
        }

        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            require(request.url.host == origin.host && request.header("Authorization") == "Bearer offline-test-token")
            val path = request.url.encodedPath; val id = path.substringAfterLast('/')
            val response = Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("fixture")
            fun body() = Buffer().apply { request.body!!.writeTo(this) }.readByteArray()
            val payload = when {
                path.endsWith("/generateIds") -> {
                    val count = requireNotNull(request.url.queryParameter("count")).toInt()
                    JSONObject().put("ids", JSONArray(List(count) { UUID.randomUUID().toString() })).toString()
                }
                path == "/drive/v3/files" && request.method == "GET" -> {
                    val query = requireNotNull(request.url.queryParameter("q"))
                    val matches = metadata.values.filter { item ->
                        query.split(" or ").any { part ->
                            val parent = part.substringAfter("'").substringBefore("'")
                            val name = part.substringAfter(" and name = '", "").substringBefore("'")
                            item.getJSONArray("parents").getString(0) == parent &&
                                (name.isEmpty() || item.getString("name") == name)
                        }
                    }
                    JSONObject().put("files", JSONArray(matches)).toString()
                }
                path == "/drive/v3/files" && request.method == "POST" -> JSONObject(String(body(),Charsets.UTF_8)).also { metadata[it.getString("id")] = it }.toString()
                path == "/upload/drive/v3/files" && request.url.queryParameter("uploadType") == "multipart" -> {
                    val parts = (request.body as okhttp3.MultipartBody).parts
                    val info = JSONObject(Buffer().apply { parts[0].body.writeTo(this) }.readUtf8())
                    store(info, Buffer().apply { parts[1].body.writeTo(this) }.readByteArray())
                }
                path == "/upload/drive/v3/files" && request.method == "POST" -> {
                    val info = JSONObject(String(body(),Charsets.UTF_8)); val key = info.getString("id"); pending[key] = info
                    response.header("Location","${origin}upload/drive/session/$key"); ""
                }
                path.startsWith("/upload/drive/session/") && request.method == "PUT" -> {
                    store(requireNotNull(pending.remove(id)), body())
                }
                path.startsWith("/drive/v3/files/") && request.url.queryParameter("alt") == "media" -> return@addInterceptor response.body(bytes.getValue(id).toResponseBody("application/octet-stream".toMediaType())).build()
                path.startsWith("/drive/v3/files/") -> metadata.getValue(id).toString()
                else -> error("Unknown synthetic Drive request")
            }
            response.body(payload.toResponseBody("application/json".toMediaType())).build()
        }.build()
    }
}
