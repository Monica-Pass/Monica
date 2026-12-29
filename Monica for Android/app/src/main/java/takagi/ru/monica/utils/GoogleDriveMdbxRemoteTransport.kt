package takagi.ru.monica.utils

import android.content.Context
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One account, a selected parent, and the immutable identities of the bootstrap and its sidecar. */
@Serializable
internal data class GoogleMdbxBinding(val account: String, val parent: String, val bootstrap: String, val sidecar: String) {
    fun encode(): String = Json.encodeToString(serializer(), this)
    companion object { fun decode(value: String) = Json.decodeFromString(serializer(), value) }
}

internal class GoogleDriveMdbxRemoteTransport(
    private val files: GoogleDriveFiles, private val account: String, private val parent: String,
    private val vault: String, private var bootstrap: String?, private var sidecar: String?,
    private val creating: Boolean = false,
) : MdbxRemoteTransport, MdbxDirectoryReader {
    private val root = MdbxRemoteSyncPaths.syncRoot(vault)
    private val directoryHints = ConcurrentHashMap<String, String>()
    init { require(MdbxRemoteSyncPaths.component(vault) == vault && account.isNotBlank() && parent.isNotBlank()) }

    fun binding() = GoogleMdbxBinding(account, parent, requireNotNull(bootstrap), requireNotNull(sidecar))

    override val parallelDirectoryReads = true

    override suspend fun openStreamDirectories(streamsRoot: String): List<MdbxRemoteObject> {
        require(streamsRoot == MdbxRemoteSyncPaths.streamsRoot(vault))
        val syncId = sidecar
        if (syncId == null) {
            checkAnchor(files.child(parent, vault), bootstrap, false)
            return list(streamsRoot)
        }
        val streams = syncId to streamsRoot.substringAfterLast('/')
        val entries = files.children(listOf(parent to vault, parent to root, streams))
        checkAnchor(entries[parent to vault], bootstrap, false)
        checkAnchor(entries[parent to root], syncId, true)
        val directory = entries[streams] ?: return emptyList()
        check(directory.folder)
        directoryHints[streamsRoot] = directory.id
        return listDirectory(streamsRoot, directory.id)
    }

    override suspend fun testConnection() {
        // Lookup by parent + name in addition to checking ID: duplicate, moved or replaced anchors are conflicts.
        val anchors = files.children(listOf(parent to vault, parent to root))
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
        val keys = mutableListOf(parent to root)
        var id = syncId
        for (index in 1..parts.lastIndex) {
            keys += id to parts[index]
            val prefix = parts.take(index + 1).joinToString("/")
            id = directoryHints[prefix] ?: break
        }
        return files.children(keys)
    }

    private suspend fun publish(parts: List<String>, source: File): DriveItem = supervisorScope {
        val syncId = sidecar ?: requireNotNull(resolve(root, mkdir = true)).id
        // One reservation covers the file and all potentially missing directories. Never reuse IDs on retry.
        val ids = async { files.reserveIds(parts.lastIndex) }
        val entries = lookupPath(parts, syncId)
        val created = mutableMapOf<Pair<String, String>, String>()
        checkAnchor(entries[parent to root], syncId, true)
        var parentId = syncId
        for (index in 1 until parts.lastIndex) {
            val name = parts[index]
            val key = parentId to name
            // Below a newly allocated parent we can only create new IDs. Verify the entire
            // new chain and name uniqueness together before sending any vault content.
            val child = when {
                created.isNotEmpty() -> null
                key in entries -> entries[key]
                else -> files.child(parentId, name)
            }
            if (child == null) {
                val folder = files.createReservedFolder(ids.await()[index - 1], parentId, name)
                created[key] = folder.id
                parentId = folder.id
            } else {
                check(child.folder) { "Google Drive MDBX path is not a directory" }
                parentId = child.id
            }
            directoryHints[parts.take(index + 1).joinToString("/")] = parentId
        }
        val name = parts.last()
        val key = parentId to name
        val existing = if (created.isNotEmpty()) {
            val confirmed = files.children(created.keys.toList() + key)
            for ((directory, id) in created) checkAnchor(confirmed[directory], id, true)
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
    override suspend fun stat(path: String) = resolve(path)?.remote(path)
    override suspend fun ensureDirectory(path: String) { requireNotNull(resolve(path, true)) }
    override suspend fun list(path: String?): List<MdbxRemoteObject> {
        val current = requireNotNull(path)
        val dir = resolve(current) ?: return emptyList()
        check(dir.folder)
        return listDirectory(current, dir.id)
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
        val folders = files.children(keys)
        val ids = folders.values.filterNotNull().map { folder ->
            check(folder.folder)
            folder.id
        }
        check(ids.distinct().size == ids.size)
        val listings = files.listByParent(ids.toSet())
        return parents.associate { parent ->
            val folder = folders.getValue(requireNotNull(parent.directoryId) to subdirectory)
                ?: return@associate parent.path to emptyList()
            val path = "${parent.path}/$subdirectory"
            directoryHints[path] = folder.id
            parent.path to directoryEntries(path, listings[folder.id].orEmpty())
        }
    }

    private suspend fun listDirectory(current: String, id: String) = directoryEntries(current, files.list(id))

    private fun directoryEntries(current: String, children: List<DriveItem>): List<MdbxRemoteObject> {
        check(children.map { it.name }.distinct().size == children.size) { "Ambiguous names in Google Drive MDBX directory" }
        return children.map { child ->
            require(MdbxRemoteSyncPaths.component(child.name) == child.name)
            val path = "$current/${child.name}"
            if (child.folder) directoryHints[path] = child.id
            child.remote(path)
        }
    }
    override suspend fun readTo(path: String, destination: File) {
        val item = requireNotNull(resolve(path)) { "Google Drive MDBX file is missing" }
        check(!item.folder)
        files.download(item, destination)
    }
    override suspend fun writeFrom(path: String, source: File, mode: MdbxRemoteWriteMode, expectedVersion: String?): MdbxRemoteObject {
        require(mode == MdbxRemoteWriteMode.CREATE_ONLY) { "MDBX sync objects are immutable" }
        MdbxRemoteSyncPaths.requireRegularFile(source)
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
        fun bound(context: Context, ref: GoogleMdbxBinding, vault: String) = GoogleDriveMdbxRemoteTransport(
            GoogleDriveFiles(context, ref.account), ref.account, ref.parent, vault, ref.bootstrap, ref.sidecar)
        suspend fun open(context: Context, account: String, parent: String, vault: String, fileId: String): GoogleDriveMdbxRemoteTransport {
            val files = GoogleDriveFiles(context, account)
            val root = MdbxRemoteSyncPaths.syncRoot(vault)
            val anchors = files.children(listOf(parent to vault, parent to root))
            val sync = requireNotNull(anchors[parent to root]) { "The matching MDBX sync folder is not available in Google Drive" }
            val transport = GoogleDriveMdbxRemoteTransport(files, account, parent, vault, fileId, sync.id)
            transport.checkAnchor(anchors[parent to vault], fileId, false)
            check(sync.folder)
            return transport
        }
    }
}
