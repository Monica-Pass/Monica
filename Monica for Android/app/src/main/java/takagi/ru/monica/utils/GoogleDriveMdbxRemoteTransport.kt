package takagi.ru.monica.utils

import android.content.Context
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.supervisorScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One account, a selected parent, and the immutable identities of the bootstrap and its sidecar. */
@Serializable
internal data class GoogleMdbxBinding(
    val account: String, val parent: String, val bootstrap: String, val sidecar: String,
    val compact: Boolean = false,
) {
    fun encode(): String = Json.encodeToString(serializer(), this)
    companion object { fun decode(value: String) = Json.decodeFromString(serializer(), value) }
}

internal class GoogleDriveMdbxRemoteTransport(
    private val files: GoogleDriveFiles, private val account: String, private val parent: String,
    private val vault: String, private var bootstrap: String?, private var sidecar: String?,
    private val creating: Boolean = false,
    private val pendingUpload: Boolean = false,
    private val driveLab: Boolean = false,
    compact: Boolean = false,
    private var selection: DriveCiphertext? = null,
    createCompact: Boolean = takagi.ru.monica.BuildConfig.CREATE_COMPACT_DRIVE_MDBX,
) : MdbxRemoteTransport, MdbxDirectoryReader, MdbxBootstrapTransport {
    private var objectFolder = if (compact) {
        require(driveLab)
        DriveMdbxObjectFolder(files, vault, GoogleMdbxBinding(account, parent,
            requireNotNull(bootstrap), requireNotNull(sidecar), compact = true))
    } else null
    private val root = MdbxRemoteSyncPaths.syncRoot(vault)
    private val anchorKeys = if (driveLab) DriveMdbxObjectFolder.anchorKeys(parent, vault) else listOf(parent to vault, parent to root)
    private val compactKey = parent to DriveMdbxObjectFolder.folderName(vault)
    private var openingBatch: GoogleDriveFiles.DirectoryBatch? = null
    private val directoryHints = ConcurrentHashMap<String, String>()
    private val prefetched = ConcurrentHashMap<String, List<DriveItem>>()
    private val listedSegments = ConcurrentHashMap<String, DriveItem>()

    // Consumed once, by the first segment of this pass. No listing survives the next scan.
    private data class PublicationPlan(
        val ids: Result<List<String>>?,
        val anchors: Map<Pair<String, String>, DriveItem?>,
        val streams: String,
        val devices: List<DriveItem>,
        val listings: Map<String, List<DriveItem>>,
    ) {
        fun missingBranch(parts: List<String>): Map<Pair<String, String>, DriveItem?>? {
            val device = devices.singleOrNull { it.name == parts[2] }
            val known = anchors.toMutableMap()
            known[streams to parts[2]] = device
            if (device != null) {
                val generations = listings[device.id] ?: return null
                if (generations.any { it.name == parts[3] }) return null
                known[device.id to parts[3]] = null
            }
            return known
        }
    }
    private var publicationPlan: PublicationPlan? = null

    // Only opaque IDs survive a transport restart. Never reuse content, a listing or a permission.
    private fun rememberDirectory(id: String) {
        if (bootstrap == null || sidecar == null) return
        synchronized(recentDirectories) {
            val ids = recentDirectories.getOrPut(files.origin to binding()) { linkedSetOf() }
            ids.remove(id)
            ids.add(id)
            if (ids.size > MAX_DIRECTORIES) ids.remove(ids.first())
            if (recentDirectories.size > MAX_BINDINGS) recentDirectories.remove(recentDirectories.keys.first())
        }
    }

    init { require(MdbxRemoteSyncPaths.component(vault) == vault && account.isNotBlank() && parent.isNotBlank()) }

    fun binding() = GoogleMdbxBinding(account, parent, requireNotNull(bootstrap), requireNotNull(sidecar), objectFolder != null)

    override val parallelDirectoryReads = true
    // Compact folders already couple prefetch to the post-upload verification scan.
    override val parallelSegmentTransfers get() = objectFolder == null
    override val deferConcurrentReadDeltas get() = pendingUpload && objectFolder != null

    /** Only this new registration may consume the listing started alongside local setup. */
    suspend fun <T> withInitialScan(block: suspend (MdbxRemoteTransport) -> T): T = coroutineScope {
        val folder = objectFolder ?: return@coroutineScope block(this@GoogleDriveMdbxRemoteTransport)
        val batch = openingBatch
        openingBatch = null
        val listing = async { folder.scan(pending = false, openingBatch = batch) }
        val transport = this@GoogleDriveMdbxRemoteTransport
        block(object : MdbxRemoteTransport by transport, MdbxDirectoryReader by transport {
            private var consumed = false
            override suspend fun listStreamTree(streamsRoot: String): List<String>? {
                require(streamsRoot == MdbxRemoteSyncPaths.streamsRoot(vault))
                if (consumed) return transport.listStreamTree(streamsRoot)
                consumed = true
                return listing.await()
            }
        })
    }

    override suspend fun listStreamTree(streamsRoot: String): List<String>? {
        require(streamsRoot == MdbxRemoteSyncPaths.streamsRoot(vault))
        openingBatch = null
        return objectFolder?.scan(pendingUpload)
    }

    override fun planSegmentRead(path: String) {
        objectFolder?.planSegmentRead(path)
    }

    override suspend fun openStreamDirectories(streamsRoot: String): List<MdbxRemoteObject> {
        // The flat scan is exhaustive. A missing previously applied segment cannot
        // be recovered by falling back to an unrelated legacy directory tree.
        check(objectFolder == null) { "Incomplete Drive MDBX history" }
        require(streamsRoot == MdbxRemoteSyncPaths.streamsRoot(vault))
        val syncId = sidecar
        if (syncId == null) {
            checkAnchor(files.child(parent, vault), bootstrap, false)
            return list(streamsRoot)
        }
        val streams = syncId to streamsRoot.substringAfterLast('/')
        prefetched.clear()
        listedSegments.clear()
        val hints = synchronized(recentDirectories) {
            recentDirectories[files.origin to binding()].orEmpty().toSet() - parent - syncId
        }
        publicationPlan = null
        val (batch, reserved) = coroutineScope {
            // A stale pending flag should not make a read-only pass depend on ID allocation.
            val ids = if (pendingUpload) async {
                try {
                    Result.success(files.reserveIds(SEGMENT_DEPTH))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Result.failure(error)
                }
            } else null
            files.lookup(anchorKeys + streams, hints) to ids?.await()
        }
        val entries = batch.named
        check(entries[compactKey] == null) { "Ambiguous MDBX sync folders" }
        checkAnchor(entries[parent to vault], bootstrap, false)
        checkAnchor(entries[parent to root], syncId, true)
        val directory = entries[streams] ?: return emptyList()
        check(directory.folder)
        // A hint only widens the search. Consume each listing through its freshly resolved parent.
        prefetched.putAll(batch.listings)
        rememberDirectory(directory.id)
        directoryHints[streamsRoot] = directory.id
        val devices = prefetched.remove(directory.id) ?: files.list(directory.id)
        val result = directoryEntries(streamsRoot, devices)
        // An edit or read audit may surface only at export. Reuse this scan even
        // then, reserving IDs only when a segment actually needs publishing.
        publicationPlan = PublicationPlan(reserved, entries, directory.id, devices, batch.listings)
        return result
    }

    private var creation: Deferred<List<String>>? = null
    private val createCompact = driveLab && createCompact

    private suspend fun reserveBootstrap() = coroutineScope {
        val reservation = async { files.reserveIds(if (createCompact) 2 else 5) }
        testConnection()
        reservation.await()
    }

    /** Owned by the single create operation. A failed check is observed inside its normal cleanup path. */
    fun prepareCreation(scope: CoroutineScope) {
        if (!driveLab) return
        check(creating && bootstrap == null && sidecar == null && creation == null)
        creation = scope.async { reserveBootstrap() }
    }

    override suspend fun publishBootstrap(path: String, source: File, deviceId: String) = coroutineScope {
        require(path == vault && creating && bootstrap == null && sidecar == null)
        MdbxRemoteSyncPaths.requireRegularFile(source)
        val device = MdbxRemoteSyncPaths.component(deviceId)
        val pending = creation
        creation = null
        val ids = pending?.await() ?: reserveBootstrap()
        if (createCompact) {
            val ref = DriveMdbxObjectFolder.create(files, account, parent, vault, source, ids)
            bootstrap = ref.bootstrap
            sidecar = ref.sidecar
            objectFolder = DriveMdbxObjectFolder(files, vault, ref)
            return@coroutineScope
        }
        val (fileId, syncId, streamsId, blobsId, deviceFolder) = ids
        // Both names are free. All creates target fresh IDs, even if a response is lost.
        val upload = async { files.uploadReserved(fileId, parent, vault, source, groupedNameCheck = true) }
        files.createReservedFolder(syncId, parent, root)
        // The exporting device is already known. Prepare its empty stream during the initial
        // upload so that the first incremental save has the same path as subsequent saves.
        val streams = async {
            files.createReservedFolder(streamsId, syncId, "streams")
            files.createReservedFolder(deviceFolder, streamsId, device)
        }
        files.createReservedFolder(blobsId, syncId, "blobs")
        streams.await()
        val uploaded = upload.await()

        // Check the completed tree, including competing creates, before exposing a binding.
        val keys = anchorKeys + listOf(syncId to "streams", syncId to "blobs", streamsId to device)
        val created = files.children(keys)
        check(created[compactKey] == null) { "Ambiguous MDBX sync folders" }
        val published = requireNotNull(created[parent to vault])
        checkAnchor(published, fileId, false)
        check(published.sha256 == uploaded.sha256 && published.size == uploaded.size)
        checkAnchor(created[parent to root], syncId, true)
        checkAnchor(created[syncId to "streams"], streamsId, true)
        checkAnchor(created[syncId to "blobs"], blobsId, true)
        checkAnchor(created[streamsId to device], deviceFolder, true)
        bootstrap = fileId
        sidecar = syncId
        rememberDirectory(streamsId)
        rememberDirectory(deviceFolder)
        directoryHints[MdbxRemoteSyncPaths.streamsRoot(vault)] = streamsId
        directoryHints[MdbxRemoteSyncPaths.blobsRoot(vault)] = blobsId
    }

    override suspend fun downloadBootstrap(path: String, destination: File) {
        require(path == vault && bootstrap != null)
        // The picker ID only widens the query. Resolve both anchors and the layout again
        // and consume the complete listing once, only for a verified picker download.
        openingBatch = null
        val hint = selection?.syncFolderHint?.takeIf { driveLab && sidecar == null && it != parent }
        val batch = files.lookup(anchorKeys, setOfNotNull(hint))
        val anchors = batch.named
        val selected = requireNotNull(anchors[parent to vault])
        val compact = anchors[compactKey] != null
        check(sidecar == null || compact == (objectFolder != null)) { "MDBX layout changed" }
        val syncKey = if (compact) compactKey else parent to root
        val otherKey = if (compact) parent to root else compactKey
        check(anchors[otherKey] == null) { "Ambiguous MDBX sync folders" }
        val sync = requireNotNull(anchors[syncKey]) { "The matching MDBX sync folder is not available in Google Drive" }
        checkAnchor(selected, bootstrap, false)
        val expectedSidecar = sidecar ?: sync.id
        checkAnchor(sync, expectedSidecar, true)
        val prefetched = selection?.verifiedBytes(selected.id, selected.version, selected.size, selected.sha256)
        selection = null
        if (prefetched != null) {
            // The coordinator owns this temporary destination and atomically promotes it.
            destination.writeBytes(prefetched)
        } else files.download(selected, destination, verifyListedPath = driveLab) {
            val latest = files.children(anchorKeys)
            check(latest[otherKey] == null)
            checkAnchor(latest[syncKey], expectedSidecar, true)
            requireNotNull(latest[parent to vault])
        }
        sidecar = expectedSidecar
        if (compact) {
            objectFolder = DriveMdbxObjectFolder(files, vault, binding().copy(compact = true))
            if (prefetched != null && hint == expectedSidecar) openingBatch = batch
        }
    }

    override suspend fun testConnection() {
        objectFolder?.let { return it.checkConnection() }
        // Lookup by parent + name in addition to checking ID: duplicate, moved or replaced anchors are conflicts.
        val anchors = files.children(anchorKeys)
        check(anchors[compactKey] == null) { "Ambiguous MDBX sync folders" }
        checkAnchor(anchors[parent to vault], bootstrap, false)
        checkAnchor(anchors[parent to root], sidecar, true)
    }

    private fun checkAnchor(found: DriveItem?, id: String?, folder: Boolean) {
        check(if (id == null) creating && found == null else found != null && found.id == id && found.folder == folder) {
            "Google Drive MDBX binding changed: reconnect the vault"
        }
    }
    private fun components(path: String): List<String> {
        require(path == MdbxRemoteSyncPaths.normalizePath(path))
        val parts = path.split('/')
        require(parts.first() == root || parts == listOf(vault))
        return parts
    }
    // Hints only select predicates. Consume results by exact parent and name, starting at the pinned sidecar.
    private suspend fun lookupPath(parts: List<String>, syncId: String): Map<Pair<String, String>, DriveItem?> {
        val keys = if (driveLab) anchorKeys.toMutableList() else mutableListOf(parent to root)
        var id = syncId
        for (index in 1..parts.lastIndex) {
            keys += id to parts[index]
            val prefix = parts.take(index + 1).joinToString("/")
            id = directoryHints[prefix] ?: break
        }
        return files.children(keys).also { entries ->
            if (driveLab) {
                check(entries[compactKey] == null) { "Ambiguous MDBX sync folders" }
                checkAnchor(entries[parent to vault], bootstrap, false)
            }
        }
    }

    private suspend fun publish(parts: List<String>, source: File): DriveItem = supervisorScope {
        val syncId = sidecar ?: requireNotNull(resolve(root, mkdir = true)).id
        // One reservation covers the file and all potentially missing directories. Never reuse IDs on retry.
        val plan = if (parts.lastIndex == SEGMENT_DEPTH && parts[1] == "streams" && parts[4] == "segments") {
            publicationPlan.also { publicationPlan = null }
        } else null
        val ids = async { plan?.ids?.getOrThrow() ?: files.reserveIds(parts.lastIndex) }
        val branch = plan?.missingBranch(parts)
        val entries = branch ?: lookupPath(parts, syncId)
        val verifyFolders = mutableMapOf<Pair<String, String>, String>()
        checkAnchor(entries[parent to root], syncId, true)
        // The scan can authorize creating empty folders only. Recheck every ancestor with
        // the new directories before allowing any encrypted segment bytes out.
        if (branch != null) verifyFolders[parent to root] = syncId
        var parentId = syncId
        for (index in 1 until parts.lastIndex) {
            val name = parts[index]
            val key = parentId to name
            // Below a newly allocated parent we can only create new IDs. Verify the entire
            // new chain and name uniqueness together before sending any vault content.
            val child = when {
                key in entries -> entries[key]
                verifyFolders.isNotEmpty() -> null
                else -> files.child(parentId, name)
            }
            if (child == null) {
                val folder = files.createReservedFolder(ids.await()[index - 1], parentId, name)
                verifyFolders[key] = folder.id
                parentId = folder.id
            } else {
                check(child.folder) { "Google Drive MDBX path is not a directory" }
                parentId = child.id
                if (branch != null) verifyFolders[key] = child.id
            }
            if (parts[1] == "streams") rememberDirectory(parentId)
            directoryHints[parts.take(index + 1).joinToString("/")] = parentId
        }
        val name = parts.last()
        val key = parentId to name
        val existing = if (verifyFolders.isNotEmpty()) {
            val anchors = when {
                driveLab -> anchorKeys
                branch != null -> listOf(parent to vault)
                else -> emptyList()
            }
            val confirmed = files.children(anchors + verifyFolders.keys + key)
            if (driveLab || branch != null) checkAnchor(confirmed[parent to vault], bootstrap, false)
            if (driveLab) {
                check(confirmed[compactKey] == null) { "Ambiguous MDBX sync folders" }
                checkAnchor(confirmed[parent to root], syncId, true)
            }
            for ((directory, id) in verifyFolders) checkAnchor(confirmed[directory], id, true)
            confirmed[key]
        } else if (key in entries) entries[key] else files.child(parentId, name)
        if (existing != null) {
            ids.cancel()
            return@supervisorScope existing.requireIdentical(source)
        }
        files.uploadReserved(ids.await().last(), parentId, name, source)
    }

    private fun DriveItem.requireIdentical(source: File): DriveItem {
        check(!folder && size == source.length() && sha256 == MdbxRemoteSyncPaths.sha256Hex(source)) {
            "Google Drive MDBX immutable object differs"
        }
        return this
    }

    private suspend fun resolve(path: String, mkdir: Boolean = false): DriveItem? {
        val parts = components(path)
        val syncId = sidecar
        val entries = if (parts.size > 1 && syncId != null) lookupPath(parts, syncId) else emptyMap()
        var id = parent
        var item: DriveItem? = null
        for ((index, name) in parts.withIndex()) {
            val anchor = index == 0
            val pin = if (anchor && name == vault) bootstrap else if (anchor) sidecar else null
            val key = id to name
            item = if (key in entries) entries[key] else files.child(id, name)
            if (anchor && pin != null) check(item?.id == pin) { "Google Drive MDBX anchor moved or was replaced" }
            if (anchor && pin == null && item != null) error("Google Drive MDBX name already exists")
            if (item == null && mkdir) {
                check(name != vault && (!anchor || creating))
                item = files.createUniqueFolder(id, name)
                if (anchor) sidecar = item.id
            }
            if (item == null) return null
            if (mkdir || index < parts.lastIndex) {
                check(item.folder) { "Google Drive MDBX path is not a directory" }
                if (!anchor) directoryHints[parts.take(index + 1).joinToString("/")] = item.id
            }
            id = item.id
        }
        return item
    }
    private fun DriveItem.remote(path: String) = MdbxRemoteObject(path, folder, size, version, modified,
        directoryId = if (folder) id else null)
    // A password edit must still check all previously uploaded attachments. Walk each
    // level once per batch, following only parents resolved in this pass. A missing
    // branch is reported to the coordinator, which verifies or republishes its blobs.
    override suspend fun statBlobs(paths: List<String>): Map<String, MdbxRemoteObject?>? {
        if (objectFolder != null || paths.isEmpty()) return null
        val syncId = sidecar ?: return null
        val parts = paths.associateWith { path ->
            require(path == MdbxRemoteSyncPaths.blobPath(vault, path.substringAfterLast('/')))
            path.split('/')
        }
        val blobs = syncId to "blobs"
        val anchors = files.children(anchorKeys + blobs)
        check(anchors[compactKey] == null) { "Ambiguous MDBX sync folders" }
        checkAnchor(anchors[parent to vault], bootstrap, false)
        checkAnchor(anchors[parent to root], syncId, true)
        var current = parts.keys.associateWith { anchors[blobs] }
        for (level in 2..4) {
            val keys = mutableMapOf<String, Pair<String, String>>()
            for ((path, directory) in current) {
                if (directory == null) continue
                check(directory.folder) { "Google Drive MDBX path is not a directory" }
                keys[path] = directory.id to parts.getValue(path)[level]
            }
            if (keys.isEmpty()) break
            val children = mutableMapOf<Pair<String, String>, DriveItem?>()
            // Only siblings are independent. Finish and validate the entire level
            // before using any returned ID as a parent for the next one.
            val batches = keys.values.distinct().chunked(MAX_BLOB_KEYS)
            for (window in batches.chunked(MAX_BLOB_QUERIES)) {
                val results = coroutineScope {
                    window.map { batch -> async { files.children(batch) } }.awaitAll()
                }
                results.forEach { children.putAll(it) }
            }
            current = parts.keys.associateWith { path -> keys[path]?.let { children.getValue(it) } }
        }
        return current.mapValues { (path, item) -> item?.remote(path) }
    }

    override suspend fun stat(path: String): MdbxRemoteObject? {
        objectFolder?.let { return it.stat(path)?.remote(path) }
        return resolve(path)?.remote(path)
    }
    override suspend fun ensureDirectory(path: String) { requireNotNull(resolve(path, true)) }
    override suspend fun list(path: String?): List<MdbxRemoteObject> {
        val current = requireNotNull(path)
        val dir = resolve(current) ?: return emptyList()
        check(dir.folder)
        return directoryEntries(current, files.list(dir.id))
    }

    // The current walk already resolved each parent by name under the pinned sidecar.
    // Publishing revalidates the entire path independently of the walk.
    override suspend fun listChildren(parent: MdbxRemoteObject, subdirectory: String?): List<MdbxRemoteObject> {
        require(parent.isDirectory && parent.path.startsWith(MdbxRemoteSyncPaths.streamsRoot(vault) + "/"))
        val id = requireNotNull(parent.directoryId)
        if (subdirectory == null) return listDirectory(parent.path, id)
        require(MdbxRemoteSyncPaths.component(subdirectory) == subdirectory)
        val dir = files.child(id, subdirectory) ?: return emptyList()
        check(dir.folder)
        directoryHints["${parent.path}/$subdirectory"] = dir.id
        return listDirectory("${parent.path}/$subdirectory", dir.id)
    }

    override suspend fun listSubdirectories(
        parents: List<MdbxRemoteObject>, subdirectory: String
    ): Map<String, List<MdbxRemoteObject>> {
        if (parents.isEmpty()) return emptyMap()
        require(MdbxRemoteSyncPaths.component(subdirectory) == subdirectory)
        val prefix = MdbxRemoteSyncPaths.streamsRoot(vault) + "/"
        val keys = parents.map { parent ->
            require(parent.isDirectory && parent.path.startsWith(prefix))
            requireNotNull(parent.directoryId) to subdirectory
        }
        check(keys.distinct().size == parents.size)
        val folders = mutableMapOf<Pair<String, String>, DriveItem?>()
        for (key in keys) {
            val listing = prefetched.remove(key.first) ?: continue
            val matches = listing.filter { it.name == subdirectory }
            check(matches.size <= 1) { "Ambiguous names in Google Drive MDBX directory" }
            folders[key] = matches.singleOrNull()
        }
        val missing = keys.filterNot { it in folders }
        if (missing.isNotEmpty()) folders.putAll(files.children(missing))
        val ids = folders.values.filterNotNull().map { folder ->
            check(folder.folder)
            folder.id
        }
        check(ids.distinct().size == ids.size)
        val listings = mutableMapOf<String, List<DriveItem>>()
        for (id in ids) {
            rememberDirectory(id)
            prefetched.remove(id)?.let { listings[id] = it }
        }
        listings.putAll(files.listByParent(ids.toSet() - listings.keys))
        return parents.associate { parent ->
            val folder = folders.getValue(requireNotNull(parent.directoryId) to subdirectory)
                ?: return@associate parent.path to emptyList()
            val path = "${parent.path}/$subdirectory"
            directoryHints[path] = folder.id
            parent.path to directoryEntries(path, listings[folder.id].orEmpty())
        }
    }

    private suspend fun listDirectory(current: String, id: String) =
        directoryEntries(current, prefetched.remove(id) ?: files.list(id))

    private fun directoryEntries(current: String, children: List<DriveItem>): List<MdbxRemoteObject> {
        check(children.map { it.name }.distinct().size == children.size) { "Ambiguous names in Google Drive MDBX directory" }
        return children.map { child ->
            require(MdbxRemoteSyncPaths.component(child.name) == child.name)
            val path = "$current/${child.name}"
            if (child.folder) {
                directoryHints[path] = child.id
                if (current.startsWith(MdbxRemoteSyncPaths.streamsRoot(vault))) rememberDirectory(child.id)
            } else if (current.endsWith("/segments") && child.name.endsWith(".mdbxsync") &&
                child.parents.size == 1 && child.size != null && child.sha256 != null && !child.version.isNullOrBlank() &&
                listedSegments.size < MAX_LISTED_SEGMENTS) {
                listedSegments[path] = child
            }
            child.remote(path)
        }
    }
    override suspend fun readTo(path: String, destination: File) {
        objectFolder?.let { return it.read(path, destination) }
        val listed = listedSegments.remove(path)
        val item = listed ?: requireNotNull(resolve(path)) { "Google Drive MDBX file is missing" }
        check(!item.folder)
        files.download(item, destination, verifyListedPath = listed != null) {
            requireNotNull(resolve(path)) { "Google Drive MDBX object moved during download" }
        }
    }
    override suspend fun writeFrom(path: String, source: File, mode: MdbxRemoteWriteMode, expectedVersion: String?): MdbxRemoteObject {
        require(mode == MdbxRemoteWriteMode.CREATE_ONLY) { "MDBX sync objects are immutable" }
        MdbxRemoteSyncPaths.requireRegularFile(source)
        objectFolder?.let { return it.publish(path, source).remote(path) }
        if (path != vault) {
            val parts = components(path)
            require(parts.size > 1)
            return publish(parts, source).remote(path)
        }
        val item = resolve(path)?.requireIdentical(source)
            ?: files.upload(parent, vault, source, allowMultipart = true).also { bootstrap = it.id }
        return item.remote(path)
    }

    companion object {
        // Bound the encoded Drive query even when every encrypted blob has a different parent.
        private const val MAX_BLOB_KEYS = 16
        private const val MAX_BLOB_QUERIES = 4
        private const val MAX_LISTED_SEGMENTS = 128
        private const val SEGMENT_DEPTH = 5
        private const val MAX_BINDINGS = 8
        private const val MAX_DIRECTORIES = 32
        private val recentDirectories = linkedMapOf<Pair<okhttp3.HttpUrl, GoogleMdbxBinding>, MutableSet<String>>()

        fun bound(context: Context, ref: GoogleMdbxBinding, vault: String, pendingUpload: Boolean = false) =
            GoogleDriveMdbxRemoteTransport(GoogleDriveFiles(context, ref.account), ref.account, ref.parent,
                vault, ref.bootstrap, ref.sidecar, pendingUpload = pendingUpload,
                driveLab = takagi.ru.monica.BuildConfig.DRIVE_SYNC_LAB, compact = ref.compact)
    }
}
