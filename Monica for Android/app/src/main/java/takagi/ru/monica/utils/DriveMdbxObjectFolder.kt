package takagi.ru.monica.utils

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Drive lab only. Preserve the engine's canonical paths, but store each one as a
 * single immutable Drive object. The distinct sidecar prevents legacy readers
 * from opening a bootstrap and silently overlooking this vault's history. */
internal class DriveMdbxObjectFolder(
    private val files: GoogleDriveFiles,
    private val vault: String,
    private val ref: GoogleMdbxBinding,
) {
    private val anchors = anchorKeys(ref.parent, vault)
    private val prefix = MdbxRemoteSyncPaths.syncRoot(vault) + "/"
    private var listed: Map<String, DriveItem>? = null
    private var reservation: Result<String>? = null
    private val plannedReads = linkedSetOf<String>()
    private val prefetched = mutableMapOf<DriveItem, ByteArray>()

    fun planSegmentRead(path: String) {
        if (plannedReads.size < MAX_PLANNED_SEGMENT_READS && path.startsWith(prefix + "streams/")) plannedReads += path
    }

    private fun checkBinding(named: Map<Pair<String, String>, DriveItem?>) {
        val source = requireNotNull(named[ref.parent to vault])
        val folder = requireNotNull(named[ref.parent to folderName(vault)])
        check(source.id == ref.bootstrap && !source.folder && folder.id == ref.sidecar && folder.folder)
        check(named[ref.parent to MdbxRemoteSyncPaths.syncRoot(vault)] == null)
    }

    suspend fun checkConnection() = checkBinding(files.children(anchors))

    private fun objectName(path: String): String {
        require(path.startsWith(prefix))
        val relative = path.removePrefix(prefix)
        val parts = relative.split('/')
        val canonical = when (parts.first()) {
            "streams" -> {
                require(parts.size == 5 && parts[3] == "segments")
                val name = parts.last().removeSuffix(".mdbxsync")
                MdbxRemoteSyncPaths.segmentPath(vault, parts[1], parts[2],
                    name.substringBefore('-').toUInt(), name.substringAfter('-'))
            }
            "blobs" -> MdbxRemoteSyncPaths.blobPath(vault, parts.last())
            else -> error("Unknown MDBX object")
        }
        require(canonical == path)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(relative.toByteArray())
    }

    /** Always walk the full folder, including all pages. A previous scan cannot
     * authorize a new publication or hide a late segment from another device. */
    suspend fun scan(pending: Boolean, openingBatch: GoogleDriveFiles.DirectoryBatch? = null): List<String> = coroutineScope {
        check(openingBatch == null || !pending)
        listed = null
        reservation = null
        plannedReads.clear()
        prefetched.clear()
        val reserve = if (pending) async {
            try {
                Result.success(files.reserveIds(1).single())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Result.failure(error)
            }
        } else null
        val batch = openingBatch ?: files.lookup(anchors, setOf(ref.sidecar))
        checkBinding(batch.named)
        val objects = mutableMapOf<String, DriveItem>()
        val segments = mutableListOf<String>()
        val sequences = hashSetOf<String>()
        for (item in batch.listings.getValue(ref.sidecar)) {
            check(!item.folder && item.parents.single() == ref.sidecar)
            val relative = Base64.getUrlDecoder().decode(item.name).toString(Charsets.UTF_8)
            val path = prefix + relative
            check(objectName(path) == item.name && objects.put(path, item) == null)
            if (relative.startsWith("streams/")) {
                check(sequences.add(relative.substringBeforeLast('-'))) { "Conflicting MDBX segment sequence" }
                segments += relative.removePrefix("streams/")
            }
        }
        listed = objects
        reservation = reserve?.await()
        segments
    }

    private suspend fun lookup(path: String): DriveItem? {
        val key = ref.sidecar to objectName(path)
        val named = files.children(anchors + key)
        checkBinding(named)
        return named[key]?.also { check(!it.folder && it.parents.single() == ref.sidecar) }
    }

    suspend fun stat(path: String): DriveItem? = listed?.get(path) ?: lookup(path)

    suspend fun read(path: String, destination: File) {
        val item = requireNotNull(stat(path))
        val cached = prefetched.remove(item)
        if (cached == null) {
            files.download(item, destination, verifyListedPath = true) { requireNotNull(lookup(path)) }
            return
        }
        val temp = File.createTempFile(".drive-", ".part", destination.absoluteFile.parentFile)
        try {
            temp.writeBytes(cached)
            currentCoroutineContext().ensureActive()
            Files.move(temp.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { temp.delete() }
    }

    suspend fun publish(path: String, source: File): DriveItem {
        val name = objectName(path)
        val segment = path.startsWith(prefix + "streams/")
        // Carry only paths across a pull's mandatory rescan. Resolve IDs from the fresh listing.
        val peerPaths = if (segment) plannedReads - path else emptySet()
        if (segment) plannedReads.clear()
        if (segment && reservation == null) {
            // A pull may discover a local edit, or a second segment may be needed. Overlap
            // ID allocation with the fresh conflict check only after a successful first scan.
            scan(pending = listed != null)
        }
        val reserved = reservation
        reservation = null
        val snapshot = listed.orEmpty()
        if (segment) {
            val sequence = path.substringBeforeLast('-')
            check(snapshot.keys.none { it != path && it.substringBeforeLast('-') == sequence }) {
                "Conflicting MDBX segment sequence"
            }
        }
        val existing = if (segment || reserved != null) snapshot[path] else lookup(path)
        if (existing != null) {
            check(existing.size == source.length() && existing.sha256 == MdbxRemoteSyncPaths.sha256Hex(source))
            return existing
        }
        val id = reserved?.getOrThrow() ?: files.reserveIds(1).single()
        val peers = mutableMapOf<String, DriveItem>()
        var remaining = MAX_PREFETCH_BYTES
        for (peerPath in peerPaths) {
            val item = snapshot[peerPath] ?: continue
            val size = item.size ?: continue
            if (size !in 1L..remaining || item.version.isNullOrBlank() || item.sha256 == null) continue
            peers[peerPath] = item
            remaining -= size
        }
        // Only overlap network I/O. Never wait for a speculative GET to finish before
        // checking the upload, and never inspect/apply a segment on the upload coroutine.
        val (receipt, downloads) = coroutineScope {
            val incoming = peers.mapValues { (_, item) ->
                async {
                    try { files.selectedBytes(item.id, requireNotNull(item.size).toInt()) }
                    catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { null }
                }
            }
            val sent = files.uploadReserved(id, ref.sidecar, name, source, groupedNameCheck = true)
            val ready = incoming.mapNotNull { (peerPath, transfer) ->
                if (transfer.isCompleted) transfer.await()?.let { peerPath to it }
                else {
                    transfer.cancel()
                    null
                }
            }
            sent to ready
        }
        // A competing publisher may have created the same sequence under a different digest.
        val confirmed = if (segment) {
            scan(pending = false)
            val current = requireNotNull(listed)
            check(snapshot.all { (key, item) -> current[key]?.id == item.id }) { "MDBX history changed during publication" }
            requireNotNull(current[path])
        } else requireNotNull(lookup(path))
        check(confirmed.id == id && confirmed.sha256 == receipt.sha256 && confirmed.size == receipt.size)
        // The full post-upload scan started after these GETs finished. It checks the
        // binding and every sequence, so only that exact, unchanged revision qualifies.
        for ((peerPath, bytes) in downloads) {
            val item = peers.getValue(peerPath)
            if (listed?.get(peerPath) == item &&
                GoogleDriveKeePassSupport.sha256Hex(bytes) == item.sha256
            ) prefetched[item] = bytes
        }
        return confirmed
    }

    companion object {
        private const val MAX_PREFETCH_BYTES = 1_048_576L
        fun folderName(vault: String) = MdbxRemoteSyncPaths.syncRoot(vault) + ".drive-v2"
        fun anchorKeys(parent: String, vault: String) = listOf(
            parent to vault, parent to MdbxRemoteSyncPaths.syncRoot(vault), parent to folderName(vault)
        )

        suspend fun prepare(files: GoogleDriveFiles, parent: String, vault: String) = coroutineScope {
            val reservation = async { files.reserveIds(2) }
            check(files.children(anchorKeys(parent, vault)).values.all { it == null })
            reservation.await()
        }

        suspend fun create(
            files: GoogleDriveFiles, account: String, parent: String, vault: String, source: File,
            ids: List<String>,
        ) = coroutineScope {
            val keys = anchorKeys(parent, vault)
            val (fileId, folderId) = ids
            val upload = async { files.uploadReserved(fileId, parent, vault, source, groupedNameCheck = true) }
            files.createReservedFolder(folderId, parent, folderName(vault))
            val receipt = upload.await()
            val ref = GoogleMdbxBinding(account, parent, fileId, folderId, compact = true)
            val batch = files.lookup(keys, setOf(folderId))
            DriveMdbxObjectFolder(files, vault, ref).checkBinding(batch.named)
            check(batch.listings.getValue(folderId).isEmpty())
            val published = requireNotNull(batch.named[parent to vault])
            check(published.sha256 == receipt.sha256 && published.size == receipt.size)
            ref
        }
    }
}
