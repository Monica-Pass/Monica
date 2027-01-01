package takagi.ru.monica.utils

import android.content.Context
import android.util.Log
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import takagi.ru.monica.BuildConfig
import takagi.ru.monica.R
import takagi.ru.monica.sync.SyncDiagnostics
import takagi.ru.monica.keepass.KeePassSourceChangedException

internal data class DriveItem(val id: String, val name: String, val folder: Boolean, val size: Long?,
    val modified: Long?, val version: String?, val kind: String?, val md5: String?, val parents: List<String>,
    val sha256: String?)

internal class GoogleDriveHttpException(val statusCode: Int, message: String, val retryAfter: String? = null) : IOException(message)

/** Queries and writes always belong to one authorization account. Names are labels, not identities. */
internal class GoogleDriveFiles internal constructor(
    private val account: String, private val strings: StringResolver,
    private val token: suspend () -> String, private val invalidate: suspend (String) -> Unit,
    val origin: HttpUrl, private val http: OkHttpClient = client,
    private val appContext: Context? = null,
) {
    private constructor(context: Context, account: String, auth: GoogleDriveAuthManager) : this(
        account, AppLocaleStringResolver(context),
        { requireNotNull(auth.acquireAccessToken(account).accessToken) }, auth::clearAccessToken, endpoint, appContext = context)
    constructor(context: Context, account: String) : this(context.applicationContext, account, GoogleDriveAuthManager(context))
    init { require(account.isNotBlank()) }

    private fun url(path: String, vararg params: Pair<String,String>): HttpUrl = origin.newBuilder()
        .addPathSegments(path).apply { params.forEach { (k,v) -> addQueryParameter(k,v) } }.build()
    private fun fileUrl(id: String, vararg params: Pair<String,String>): HttpUrl =
        url("drive/v3/files/${safeId(id)}", *params)
    private fun failure(code: Int, retryAfter: String? = null) = GoogleDriveHttpException(code, strings.get(R.string.cloud_message_request_http, "Google Drive", code), retryAfter)
    private fun conflict(): Nothing = throw KeePassSourceChangedException(strings.get(R.string.cloud_message_remote_changed))
    private fun unconfirmed(): Nothing = throw IOException(strings.get(R.string.cloud_message_upload_unconfirmed, "Google Drive"))

    // Consume and close the body inside the callback. Cancelling the coroutine also cancels a blocked body read.
    private suspend fun <T> send(request: Request, beforeSend: suspend () -> Unit = {}, consume: (Response) -> T): T {
        for (attempt in 0..1) {
            val started = System.nanoTime()
            val access = token()
            val authorized = System.nanoTime()
            beforeSend()
            try {
                return suspendCancellableCoroutine { c ->
                    val call = http.newCall(request.newBuilder().header("Authorization", "Bearer $access").build())
                    c.invokeOnCancellation { call.cancel() }
                    call.enqueue(object : Callback {
                        override fun onFailure(call: Call, e: IOException) { c.resumeWithException(e) }
                        override fun onResponse(call: Call, response: Response) {
                            val outcome = runCatching { response.use {
                                if (!it.isSuccessful) throw failure(it.code, it.header("Retry-After"))
                                consume(it)
                            } }
                            c.resumeWith(outcome)
                        }
                    })
                }
            } catch (e: GoogleDriveHttpException) {
                if (e.statusCode != 401 || attempt != 0) throw e
                invalidate(access) // only a definite unauthorized response is replayed, never a disconnect
            } finally {
                if (BuildConfig.DEBUG && appContext != null) {
                    val operation = when {
                        request.url.queryParameter("q") != null -> "list"
                        request.url.queryParameter("alt") != null -> "media"
                        request.url.queryParameter("uploadType") != null -> "upload"
                        request.url.encodedPath.endsWith("/generateIds") -> "ids"
                        else -> "metadata"
                    }
                    val authMs = (authorized - started) / 1_000_000
                    val requestMs = (System.nanoTime() - authorized) / 1_000_000
                    Log.d("MonicaSyncDiag", "drive-http " + request.method + " $operation authMs=$authMs requestMs=$requestMs")
                }
            }
        }
        error("unreachable")
    }
    private fun IOException.transientFailure() = when (this) {
        is GoogleDriveHttpException -> statusCode in setOf(408, 429, 500, 502, 503, 504)
        is java.net.SocketException, is java.net.SocketTimeoutException, is java.net.UnknownHostException,
        is java.io.EOFException, is java.net.ProtocolException -> true
        else -> false
    }

    private suspend fun <T> readWithRetry(read: suspend () -> T): T = try {
        read()
    } catch (e: IOException) {
        currentCoroutineContext().ensureActive()
        if (!e.transientFailure()) throw e
        val seconds = (e as? GoogleDriveHttpException)?.retryAfter?.let { value ->
            value.toLongOrNull()?.takeIf { it in 0L..5L } ?: throw e
        }
        delay(seconds?.times(1000) ?: 500L)
        read()
    }

    private suspend fun json(builder: Request.Builder, beforeSend: suspend () -> Unit = {}): JsonObject {
        val request = builder.build()
        suspend fun fetch() = send(request, beforeSend) { Json.parseToJsonElement(requireNotNull(it.body).string()).jsonObject }
        return if (request.method == "GET") readWithRetry { fetch() } else fetch()
    }
    private fun JsonObject.text(key: String) = get(key)?.jsonPrimitive?.contentOrNull
    private fun JsonObject.item(): DriveItem {
        if (get("trashed")?.jsonPrimitive?.booleanOrNull == true) throw failure(404)
        return DriveItem(safeId(getValue("id").jsonPrimitive.content), getValue("name").jsonPrimitive.content,
            text("mimeType") == FOLDER, text("size")?.toLong(), text("modifiedTime")?.let { Instant.parse(it).toEpochMilli() },
            text("version"), get("appProperties")?.jsonObject?.text("monicaKind"), text("md5Checksum"),
            get("parents")?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty(), text("sha256Checksum"))
    }
    suspend fun metadata(id: String) = json(Request.Builder().url(fileUrl(id, "fields" to FIELDS))).item()
    private fun nameQuery(parentId: String, name: String): String {
        val escaped = name.replace("\\", "\\\\").replace("'", "\\'")
        return "'${safeId(parentId)}' in parents and name = '$escaped'"
    }

    private suspend fun search(query: String, single: Boolean = false): List<DriveItem> {
        val result = mutableListOf<DriveItem>(); val pages = mutableSetOf<String>()
        var page: String? = null
        do {
            val target = url("drive/v3/files", "q" to query, "spaces" to "drive", "fields" to
                "nextPageToken,incompleteSearch,files($FIELDS)", "pageSize" to (if (single) "2" else "1000"))
                .newBuilder().apply { page?.let { addQueryParameter("pageToken", it) } }.build()
            val data = json(Request.Builder().url(target))
            if (data["incompleteSearch"]?.jsonPrimitive?.booleanOrNull == true) throw IOException(strings.get(R.string.keepass_gdrive_load_files_failed))
            result += data.getValue("files").jsonArray.map { it.jsonObject.item() }
            if (single && result.size > 1) throw IOException(strings.get(R.string.drive_duplicate_name))
            page = data.text("nextPageToken")?.takeIf { it.isNotEmpty() }
            if (page != null && !pages.add(page)) throw IOException(strings.get(R.string.keepass_gdrive_load_files_failed))
        } while (page != null)
        return result
    }
    suspend fun list(parentId: String = "root") = search("'${safeId(parentId)}' in parents and trashed = false")
    suspend fun listByParent(parentIds: Set<String>): Map<String, List<DriveItem>> {
        if (parentIds.isEmpty()) return emptyMap()
        val query = parentIds.joinToString(" or ") { "'${safeId(it)}' in parents" }
        return search("trashed = false and ($query)").groupBy { item ->
            item.parents.singleOrNull()?.takeIf { it in parentIds } ?: unconfirmed()
        }
    }

    suspend fun child(parentId: String, name: String) =
        search("${nameQuery(parentId, name)} and trashed = false", single = true).singleOrNull()

    /** Resolve several exact names in one paginated query. A missing parent is never evidence of absence. */
    suspend fun children(keys: List<Pair<String, String>>): Map<Pair<String, String>, DriveItem?> =
        lookup(keys, emptySet()).named

    data class DirectoryBatch(
        val named: Map<Pair<String, String>, DriveItem?>,
        val listings: Map<String, List<DriveItem>>,
    )

    /** Query named anchors and a bounded set of possible descendants in one paginated search. */
    suspend fun lookup(keys: List<Pair<String, String>>, parents: Set<String>): DirectoryBatch {
        require(keys.isNotEmpty() && keys.none { it.first in parents })
        val terms = keys.distinct().map { (parent, name) -> "(" + nameQuery(parent, name) + ")" } +
            parents.map { "'${safeId(it)}' in parents" }
        val query = terms.joinToString(" or ")
        val named = mutableMapOf<Pair<String, String>, DriveItem>()
        val listings = parents.associateWith { mutableListOf<DriveItem>() }
        for (item in search("trashed = false and ($query)")) {
            val parent = item.parents.singleOrNull() ?: unconfirmed()
            val listing = listings[parent]
            if (listing != null) {
                listing += item
                continue
            }
            // Drive expands the root alias to its concrete ID in the response.
            val key = (parent to item.name).takeIf { it in keys } ?: ("root" to item.name)
            if (key !in keys) unconfirmed()
            if (named.put(key, item) != null) throw IOException(strings.get(R.string.drive_duplicate_name))
        }
        return DirectoryBatch(keys.associateWith { named[it] }, listings)
    }

    suspend fun reserveIds(count: Int): List<String> {
        require(count in 1..1000)
        val target = url("drive/v3/files/generateIds", "count" to count.toString(), "space" to "drive")
        val ids = json(Request.Builder().url(target)).getValue("ids").jsonArray.map { safeId(it.jsonPrimitive.content) }
        if (ids.size != count || ids.distinct().size != count) unconfirmed()
        return ids
    }
    private fun validateName(name: String) {
        require(name.isNotBlank() && name.none { it == '/' || it == '\\' || it == '\u0000' }) { strings.get(R.string.cloud_message_filename_separator) }
    }

    private fun newMetadata(id: String, parent: String, name: String, kind: String?, folder: Boolean): JsonObject {
        return buildJsonObject {
            put("id",id); put("name",name); putJsonArray("parents") { add(safeId(parent)) }
            put("mimeType",if (folder) FOLDER else BINARY)
            if (kind != null) putJsonObject("appProperties") { put("monicaKind",kind) }
        }
    }
    suspend fun folder(parentId: String,name: String): DriveItem {
        validateName(name)
        if (child(parentId, name) != null) throw IOException(strings.get(R.string.cloud_message_item_exists))
        return createUniqueFolder(parentId, name)
    }

    /** Caller has already checked absence. Confirm uniqueness again after the insert. */
    suspend fun createUniqueFolder(parentId: String, name: String): DriveItem {
        val item = createReservedFolder(reserveIds(1).single(), parentId, name)
        if (child(parentId, name)?.id != item.id) unconfirmed()
        return item
    }

    suspend fun createReservedFolder(id: String, parentId: String, name: String): DriveItem {
        validateName(name)
        val meta = newMetadata(id, parentId, name, null, true)
        val item = json(Request.Builder().url(url("drive/v3/files", "fields" to FIELDS)).post(meta.body())).item()
        if (item.id != id || !item.folder || item.name != name) unconfirmed()
        return item
    }
    suspend fun upload(parentId: String, name: String, file: File, kind: String? = null,
        allowMultipart: Boolean = false): DriveItem = withContext(Dispatchers.IO) {
        require(file.isFile)
        create(parentId, name, file.asRequestBody(BINARY.toMediaType()), file.inputStream().use { it.hash() },
            kind, allowMultipart = allowMultipart)
    }
    suspend fun uploadReserved(
        id: String, parent: String, name: String, file: File, groupedNameCheck: Boolean = false,
    ): DriveItem = withContext(Dispatchers.IO) {
        create(parent, name, file.asRequestBody(BINARY.toMediaType()), file.inputStream().use { it.hash() },
            null, allowMultipart = true, allocatedId = id, groupedNameCheck = groupedNameCheck)
    }

    // Each backup has its own random name and preallocated ID. No lookup by name is needed to create it.
    suspend fun uploadBackup(parent: String, file: File, automatic: Boolean, kind: String, hash: String,
        partial: Boolean = false, beforeWrite: () -> Unit): DriveItem = withContext(Dispatchers.IO) {
        require(file.isFile)
        val suffix = when {
            partial -> "_partial_permanent.enc.zip"
            automatic -> "_auto.enc.zip"
            else -> "_permanent.enc.zip"
        }
        val name = file.name.removeSuffix(".enc.zip") + suffix
        create(parent, name, file.asRequestBody(BINARY.toMediaType()), hash, kind, uniqueBackup = true, beforeWrite = beforeWrite)
    }
    suspend fun create(parent: String,name: String,bytes: ByteArray): DriveItem = create(parent,name,
        bytes.toRequestBody(BINARY.toMediaType()), MessageDigest.getInstance("SHA-256").digest(bytes).hex(),null)
    private suspend fun requireAvailableName(parent: String, name: String) {
        if (child(parent, name) != null) throw IOException(strings.get(R.string.cloud_message_item_exists))
    }

    suspend fun createKdbx(
        parent: String, name: String, bytes: ByteArray,
        preparationScope: CoroutineScope? = null, beforeWrite: () -> Unit = {},
    ): DriveItem = uploadNewKdbx(parent, name, preparationScope, beforeWrite, false) { bytes }

    internal data class CreatedKdbx(val receipt: DriveItem, val current: DriveItem, val bytes: ByteArray)

    /** Start preparing the ciphertext only for the confirmed destination. Join both
     * read-only checks before the first write, then verify name and revision together. */
    suspend fun createPreparedKdbx(
        parent: String, name: String, preparationScope: CoroutineScope?, beforeWrite: () -> Unit,
        produceBytes: () -> ByteArray,
    ): CreatedKdbx = coroutineScope {
        validateName(name)
        beforeWrite()
        val content = async(Dispatchers.Default) { produceBytes() }
        val receipt = uploadNewKdbx(parent, name, preparationScope, beforeWrite, true) { content.await() }
        val named = async { child(parent, name) }
        val current = kdbxMetadata(receipt.id)
        val listed = named.await() ?: conflict()
        if (listed.id != receipt.id || listed.folder || listed.name != name || current.name != name || current.folder ||
            (listed.version != null && listed.version != current.version) ||
            (listed.size != null && listed.size != receipt.size) ||
            (listed.sha256 != null && listed.sha256 != receipt.sha256)) conflict()
        CreatedKdbx(receipt, current, content.await())
    }

    private suspend fun uploadNewKdbx(
        parent: String, name: String, preparationScope: CoroutineScope?, beforeWrite: () -> Unit,
        groupedNameCheck: Boolean, content: suspend () -> ByteArray,
    ): DriveItem = coroutineScope {
        validateName(name)
        val ids = async { reserveIds(1) }
        requireAvailableName(parent, name)
        val id = ids.await().single()
        val bytes = content()
        currentCoroutineContext().ensureActive()
        beforeWrite()
        // Only an explicit new-vault operation opts in. Probe a disposable file while the
        // new vault uploads. The first edit still needs a validator for the vault itself.
        preparationScope?.launch(Dispatchers.IO) {
            try {
                requireConditionalWrites { beforeWrite() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A transient failure is retried by the next edit. Unsupported writes stay blocked.
            }
        }
        create(parent, name, bytes.toRequestBody(BINARY.toMediaType()),
            MessageDigest.getInstance("SHA-256").digest(bytes).hex(), null,
            allowMultipart = true, allocatedId = id, groupedNameCheck = groupedNameCheck, beforeWrite = beforeWrite)
    }

    private suspend fun resumableRequest(meta: JsonObject, body: RequestBody, beforeWrite: () -> Unit): Request {
        val start = Request.Builder().url(url("upload/drive/v3/files", "uploadType" to "resumable", "fields" to FIELDS))
            .header("X-Upload-Content-Type",BINARY).header("X-Upload-Content-Length", body.contentLength().toString()).post(meta.body())
        val location = send(start.build(), beforeWrite) { it.header("Location")?.toHttpUrl() ?: unconfirmed() }
        if (location.scheme != origin.scheme || location.host != origin.host || location.port != origin.port ||
            location.username.isNotEmpty() || location.password.isNotEmpty() || !location.encodedPath.startsWith("/upload/drive/")) unconfirmed()
        return Request.Builder().url(location).put(body).build()
    }
    private suspend fun create(parent: String,name: String,body: RequestBody,hash: String,kind: String?,
        uniqueBackup: Boolean = false, allowMultipart: Boolean = uniqueBackup, allocatedId: String? = null,
        groupedNameCheck: Boolean = false, beforeWrite: () -> Unit = {}): DriveItem {
        validateName(name)
        if (!uniqueBackup && allocatedId == null) requireAvailableName(parent, name)
        val meta = newMetadata(allocatedId ?: reserveIds(1).single(), parent, name, kind, folder = false)
        val request = if (allowMultipart && body.contentLength() <= 5_000_000L) {
            val multipart = MultipartBody.Builder().setType("multipart/related".toMediaType())
                .addPart(meta.body()).addPart(body).build()
            Request.Builder().url(url("upload/drive/v3/files", "uploadType" to "multipart", "fields" to FIELDS))
                .post(multipart).build()
        } else resumableRequest(meta, body, beforeWrite)
        val item = try {
            send(request, beforeWrite) {
                Json.parseToJsonElement(requireNotNull(it.body).string()).jsonObject.item()
            }
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            // The upload may already have committed. Only read back the ID allocated for this upload.
            if (e is GoogleDriveHttpException && (!e.transientFailure() || e.retryAfter != null)) throw e
            try { metadata(meta.getValue("id").jsonPrimitive.content) }
            catch (_: IOException) { unconfirmed() }
        }
        if (item.id != meta.text("id") || item.size != body.contentLength() || item.sha256 != hash || item.kind != kind) unconfirmed()
        if ((uniqueBackup || groupedNameCheck) && (item.folder || item.name != name)) unconfirmed()
        // The bootstrap's final grouped query checks both anchors, including the concrete root ID.
        if ((uniqueBackup || groupedNameCheck) && parent != "root") {
            if (item.parents.singleOrNull() != parent) unconfirmed()
        } else if (!groupedNameCheck && child(parent,name)?.id != item.id) unconfirmed()
        return item
    }
    private fun media(id: String) = Request.Builder().url(fileUrl(id,"alt" to "media")).build()
    suspend fun bytes(id: String): ByteArray = send(media(id)) { requireNotNull(it.body).bytes() }
    suspend fun selectedBytes(id: String, expectedSize: Int): ByteArray? = send(media(id)) { response ->
        val body = requireNotNull(response.body)
        if (body.contentLength() > expectedSize) return@send null
        val input = java.io.DataInputStream(body.byteStream())
        ByteArray(expectedSize).also { input.readFully(it) }.takeIf { input.read() < 0 }
    }
    suspend fun download(id: String, to: File) {
        val item = metadata(id)
        if (item.id != id) conflict()
        download(item, to)
    }

    /** An exact-name lookup already returned the pre-download revision and digest. */
    suspend fun download(
        item: DriveItem, to: File, verifyListedPath: Boolean = false,
        recheckImmutable: (suspend () -> DriveItem)? = null,
    ) = withContext(Dispatchers.IO) {
        val id = item.id
        val before = if (item.version.isNullOrBlank() || item.sha256 == null || item.size == null) metadata(id) else item
        if (before.id != id || before.folder || before.version.isNullOrBlank() ||
            (item.version != null && before.version != item.version)) conflict()
        val expected = before.sha256 ?: unconfirmed()
        val temp = File.createTempFile(".drive-", ".part",requireNotNull(to.absoluteFile.parentFile))
        try {
            // Open before starting the HTTP callback: cancellation closes this handle and the
            // callback cannot recreate a file after the coroutine's cleanup has removed it.
            val hash = readWithRetry {
                temp.outputStream().use { output ->
                    send(media(id)) { response -> requireNotNull(response.body).byteStream().use { it.hash(output) } }
                }
            }
            if (hash != expected || temp.length() != before.size) conflict()
            // A listed segment needs a fresh full path check after the transfer. That query
            // also supplies the current revision and digest, replacing a separate metadata GET.
            val after = if (verifyListedPath) requireNotNull(recheckImmutable).invoke() else metadata(id)
            if (verifyListedPath && (after.name != item.name || after.parents != item.parents)) conflict()
            if (after.id != id || after.folder || after.size != before.size || after.sha256 != expected) conflict()
            if (after.version != before.version) {
                // Drive can advance an immutable MDBX object's metadata immediately after publication.
                // Require the same bytes, location and a second observation of the newer revision.
                val previous = before.version.toLongOrNull() ?: conflict()
                val current = after.version?.toLongOrNull() ?: conflict()
                if (current <= previous || after.name != before.name || after.parents != before.parents) conflict()
                val confirmed = if (verifyListedPath) metadata(id) else recheckImmutable?.invoke() ?: conflict()
                if (confirmed.id != id || confirmed.folder || confirmed.version != after.version ||
                    confirmed.name != after.name || confirmed.parents != after.parents ||
                    confirmed.size != before.size || confirmed.sha256 != expected) conflict()
                if (BuildConfig.DEBUG && appContext != null) Log.d("MonicaSyncDiag", "drive-mdbx immutable=metadata-advanced")
            }
            currentCoroutineContext().ensureActive()
            Files.move(temp.toPath(),to.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)
            Unit
        } finally { temp.delete() }
    }
    suspend fun rename(id: String,name: String) { patch(id,buildJsonObject { put("name",name) }) }
    suspend fun trash(id: String) { patch(id,buildJsonObject { put("trashed",true) }) }
    private suspend fun patch(id: String,changes: JsonObject) {
        val result = json(Request.Builder().url(fileUrl(id,"fields" to "id")).patch(changes.body()))
        if (result.text("id") != id) unconfirmed()
    }
    private data class Validator(val version: String, val etag: String, val digest: String? = null) {
        fun matchesBase(expected: String, baseHash: String?): Boolean = version == expected ||
            matchesAdvancedDriveRevision(expected, version, baseHash, digest)
    }
    private data class WriteKey(val origin: HttpUrl, val account: String, val id: String)

    private fun traceWrite(detail: String) {
        if (BuildConfig.DEBUG && appContext != null) Log.d("MonicaSyncDiag", "drive-kdbx $detail")
    }

    private fun JsonObject.strongTag(): String? = text("etag")?.takeIf {
        it.length >= 3 && it.first() == '"' && it.last() == '"' &&
            it.substring(1, it.lastIndex).all { ch -> ch in '!'..'~' && ch != '"' }
    }
    /** Retrieve content metadata and the condition for this exact revision in one request. */
    suspend fun kdbxMetadata(id: String): DriveItem {
        val info = json(Request.Builder().url(url("drive/v2/files/${safeId(id)}", "fields" to WRITE_FIELDS)))
        if (info.text("id") != id || info["labels"]?.jsonObject?.text("trashed") == "true") conflict()
        val version = info.text("version")?.takeIf { it.isNotBlank() }
        val title = info.text("title")
        val type = info.text("mimeType")
        if (title == null || type == null || version == null || info["labels"]?.jsonObject?.text("trashed") != "false") {
            return metadata(id)
        }
        val item = DriveItem(id, title, type == FOLDER, info.text("fileSize")?.toLong(),
            info.text("modifiedDate")?.let { Instant.parse(it).toEpochMilli() }, version,
            null, null, emptyList(), info.text("sha256Checksum"))
        if (!item.folder) info.strongTag()?.let {
            val digest = item.sha256.takeIf { (item.size ?: 0) > 0 }
            rememberValidator(id, Validator(version, it, digest))
        }
        return item
    }

    private suspend fun validator(id: String, includeDigest: Boolean = false): Validator {
        val fields = if (includeDigest) WRITE_FIELDS else "id,etag,version,labels/trashed"
        val info = json(Request.Builder().url(url("drive/v2/files/${safeId(id)}", "fields" to fields)))
        if (info.text("id") != id || info["labels"]?.jsonObject?.get("trashed")?.jsonPrimitive?.booleanOrNull == true) conflict()
        val digest = info.text("sha256Checksum")?.takeIf {
            includeDigest && info["labels"]?.jsonObject?.text("trashed") == "false" &&
                !info.text("mimeType").isNullOrBlank() && info.text("mimeType") != FOLDER &&
                (info.text("fileSize")?.toLongOrNull() ?: 0) > 0
        }
        return Validator(info.text("version") ?: unconfirmed(), info.strongTag() ?: conflict(), digest)
    }
    private suspend fun conditionalPut(
        id: String, etag: String, body: RequestBody, beforeWrite: suspend () -> Unit = {},
    ): JsonObject {
        val target = url("upload/drive/v2/files/${safeId(id)}", "uploadType" to "media", "fields" to WRITE_FIELDS)
        return json(Request.Builder().url(target).header("If-Match", etag).put(body), beforeWrite)
    }

    // The probe is addressed only by its preallocated ID. Never look up or replace another file by name.
    private suspend fun createProbe(id: String): JsonObject {
        val title = ".monica-write-check-" + UUID.randomUUID()
        val body = buildJsonObject {
            put("id", id)
            put("title", title)
            put("mimeType", BINARY)
        }
        val fields = "id,title,etag,version,labels/trashed"
        val result = try {
            json(Request.Builder().url(url("drive/v2/files", "fields" to fields)).post(body.body()))
        } catch (error: IOException) {
            currentCoroutineContext().ensureActive()
            if (error is GoogleDriveHttpException && !error.transientFailure()) throw error
            // An ambiguous insert may have committed. Never issue another insert for this attempt.
            json(Request.Builder().url(url("drive/v2/files/$id", "fields" to fields)))
        }
        if (result.text("id") != id || result.text("title") != title ||
            result["labels"]?.jsonObject?.text("trashed") == "true") unconfirmed()
        return result
    }

    // Drive v3 exposes no documented file ETag. Before trusting v2 media PUT, exercise its exact
    // endpoint on our own disposable object. Servers that ignore If-Match never receive vault bytes.
    private suspend fun requireConditionalWrites(beforeProbe: suspend () -> Unit = {}) {
        val key = origin to account
        capabilityLock.withLock {
            val previous = capabilities[key]
            if (previous == UNSUPPORTED) throw IOException(strings.get(R.string.drive_conditional_unavailable))
            if (previous != null && DriveWriteProbeCache.fresh(previous, SyncDiagnostics.now())) return
            val cache = appContext?.takeIf { origin == endpoint }?.let { DriveWriteProbeCache.forDrive(it, account) }
            val saved = cache?.read()
            if (saved != null && DriveWriteProbeCache.fresh(saved, SyncDiagnostics.now())) {
                traceWrite("probe=cached")
                capabilities[key] = saved
                return
            }
            beforeProbe()
            if (!probeConditionalWrites()) {
                capabilities[key] = UNSUPPORTED
                throw IOException(strings.get(R.string.drive_conditional_unavailable))
            }
            traceWrite("probe=verified")
            val verifiedAt = SyncDiagnostics.now()
            capabilities[key] = verifiedAt
            cache?.remember(verifiedAt)
        }
    }

    private suspend fun probeConditionalWrites(): Boolean {
        val probeId = reserveIds(1).single()
        // If the editor closes during the insert, still obtain the receipt and remove our file.
        val probe = withContext(NonCancellable) { createProbe(probeId) }
        return try {
            currentCoroutineContext().ensureActive()
            val initialTag = probe.strongTag()
            val initialVersion = probe.text("version")
            val first = if (initialTag != null && !initialVersion.isNullOrBlank()) {
                Validator(initialVersion, initialTag)
            } else validator(probeId)
            val receipt = conditionalPut(probeId, first.etag, byteArrayOf(1).toRequestBody(BINARY.toMediaType()))
            // A complete receipt already identifies the new probe revision. Still require
            // rejection of the stale condition and an independent read of the probe bytes.
            val version = receipt.text("version")
            val advanced = receipt.strongTag()?.takeIf {
                receipt.text("id") == probeId && !version.isNullOrBlank() && version != first.version
            } ?: validator(probeId).etag
            if (advanced == first.etag) return false
            try {
                conditionalPut(probeId,first.etag, byteArrayOf(2).toRequestBody(BINARY.toMediaType()))
                false
            } catch (e: GoogleDriveHttpException) {
                if (e.statusCode != 412) throw e
                bytes(probeId).contentEquals(byteArrayOf(1))
            }
        } finally { withContext(NonCancellable) { trash(probeId) } }
    }

    suspend fun replace(id: String, expectedVersion: String, file: File): DriveItem = withContext(Dispatchers.IO) {
        val hash = file.inputStream().use { it.hash() }
        val result = replaceConditionally(id, expectedVersion, file.asRequestBody(BINARY.toMediaType()))
        val item = metadata(id)
        if (item.id != id || item.version != result.text("version") || item.sha256 != hash || item.folder) conflict()
        item
    }

    suspend fun replace(
        id: String, expectedVersion: String, bytes: ByteArray, beforeWrite: suspend () -> Unit = {},
    ): DriveItem {
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).hex()
        val result = replaceConditionally(id, expectedVersion, bytes.toRequestBody(BINARY.toMediaType()), beforeWrite)
        val item = confirmReplacement(id, result, hash, bytes)
        currentCoroutineContext().ensureActive()
        result.strongTag()?.let {
            rememberValidator(id, Validator(requireNotNull(item.version), it, item.sha256))
        }
        return item
    }

    // A metadata read for another open vault must not evict this editor's If-Match condition.
    // Keep only the latest validator per file. Even a cache hit still requires a conditional PUT.
    private fun rememberValidator(id: String, validator: Validator) {
        synchronized(validators) {
            validators[WriteKey(origin, account, id)] = validator
            if (validators.size > MAX_VALIDATORS) validators.remove(validators.keys.first())
        }
    }

    private suspend fun writeCondition(id: String, expectedVersion: String, baseHash: String? = null): Validator {
        // Only preparation can advance the base. The PUT always requests an exact revision.
        val key = WriteKey(origin, account, id)
        val cached = synchronized(validators) { validators[key] }
        val current = cached?.takeIf { it.matchesBase(expectedVersion, baseHash) }
            ?: validator(id, includeDigest = baseHash != null).also { traceWrite("validator=fetched") }
        if (!current.matchesBase(expectedVersion, baseHash) && expectedVersion != current.etag) conflict()
        return current
    }

    /** Prepare only the account capability and exact revision. A future PUT still needs its own guard. */
    suspend fun prepareKdbxWrite(
        id: String, expectedVersion: String, baseHash: String? = null, beforeProbe: suspend () -> Unit,
    ): String {
        val condition = writeCondition(id, expectedVersion, baseHash)
        if (condition.version.toLongOrNull() == null) unconfirmed()
        rememberValidator(id, condition)
        requireConditionalWrites(beforeProbe)
        return condition.version
    }

    private suspend fun replaceConditionally(
        id: String, expectedVersion: String, body: RequestBody, beforeWrite: suspend () -> Unit = {},
    ): JsonObject {
        val current = writeCondition(id, expectedVersion)
        val previousVersion = current.version.toLongOrNull() ?: unconfirmed()
        withContext(Dispatchers.IO) { requireConditionalWrites() }
        currentCoroutineContext().ensureActive()
        // The probe or reauthorization can outlive the unlocked session. Guard every real PUT.
        val result = try {
            conditionalPut(id, current.etag, body, beforeWrite)
        } catch (e: GoogleDriveHttpException) {
            if (e.statusCode == 412 || e.statusCode == 409) conflict() else throw e
        }
        val version = result.text("version")?.toLongOrNull() ?: unconfirmed()
        if (result.text("id") != id || version <= previousVersion || result.strongTag() == current.etag ||
            result["labels"]?.jsonObject?.text("trashed") == "true" || result.text("mimeType") == FOLDER) conflict()
        return result
    }

    private suspend fun confirmReplacement(id: String, result: JsonObject, hash: String, data: ByteArray): DriveItem {
        val version = requireNotNull(result.text("version"))
        val size = data.size.toLong()
        val reportedSize = result.text("fileSize")
        val reportedHash = result.text("sha256Checksum")
        if (reportedSize != null && reportedSize.toLongOrNull() != size || reportedHash != null && reportedHash != hash) {
            unconfirmed()
        }
        val title = result.text("title")
        if (reportedSize != null && reportedHash != null && title != null && result.text("mimeType") != null &&
            result["labels"]?.jsonObject?.text("trashed") == "false") {
            traceWrite("verified=receipt")
            return DriveItem(id, title, false, size, result.text("modifiedDate")?.let { Instant.parse(it).toEpochMilli() },
                version, null, null, emptyList(), hash)
        }

        // Only incomplete evidence can fall back. Never use a later revision to excuse a mismatch.
        fun checkMetadata(item: DriveItem) {
            if (item.id != id || item.version != version || item.folder) conflict()
            if (item.size != null && item.size != size || item.sha256 != null && item.sha256 != hash) unconfirmed()
        }
        val item = metadata(id)
        checkMetadata(item)
        if (item.size == null || item.sha256 == null) {
            if (!bytes(id).contentEquals(data)) unconfirmed()
            checkMetadata(metadata(id))
            traceWrite("verified=media")
        } else {
            traceWrite("verified=metadata")
        }
        return item.copy(size = size, sha256 = hash)
    }
    companion object {
        private val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .retryOnConnectionFailure(false).readTimeout(90, TimeUnit.SECONDS).writeTimeout(90,TimeUnit.SECONDS).build()
        private val endpoint = "https://www.googleapis.com/".toHttpUrl()
        private val capabilityLock = Mutex()
        private const val MAX_VALIDATORS = 16
        private val validators = LinkedHashMap<WriteKey, Validator>(MAX_VALIDATORS, 0.75f, true)
        private const val UNSUPPORTED = -1L
        private val capabilities = mutableMapOf<Pair<HttpUrl, String>, Long>()
        private const val FOLDER = "application/vnd.google-apps.folder"
        private const val BINARY = "application/octet-stream"
        private const val WRITE_FIELDS = "id,title,mimeType,labels/trashed,fileSize,modifiedDate,version,etag,sha256Checksum"
        private const val FIELDS = "id,name,mimeType,trashed,size,modifiedTime,version,md5Checksum,sha256Checksum,parents,appProperties"
        private val ID = Regex("[A-Za-z0-9_-]+")
        private fun safeId(id: String) = id.also { require(ID.matches(it)) { "Invalid Drive file ID" } }
        private fun JsonObject.body() = toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
        private fun java.io.InputStream.hash(copy: java.io.OutputStream? = null): String {
            val digest = MessageDigest.getInstance("SHA-256"); val buffer = ByteArray(65536)
            while (true) { val n = read(buffer); if (n < 0) break; digest.update(buffer,0,n); copy?.write(buffer,0,n) }
            return digest.digest().hex()
        }
    }
}
