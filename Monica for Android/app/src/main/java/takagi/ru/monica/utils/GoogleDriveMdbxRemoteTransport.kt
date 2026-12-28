package takagi.ru.monica.utils

import android.content.Context
import java.io.File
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
    init { require(MdbxRemoteSyncPaths.component(vault) == vault && account.isNotBlank() && parent.isNotBlank()) }

    fun binding() = GoogleMdbxBinding(account, parent, requireNotNull(bootstrap), requireNotNull(sidecar))

    override val parallelDirectoryReads = true

    override suspend fun openStreamDirectories(streamsRoot: String): List<MdbxRemoteObject> {
        // list resolves and checks the pinned sidecar before looking up its streams.
        require(streamsRoot == MdbxRemoteSyncPaths.streamsRoot(vault))
        verifyAnchor(vault, bootstrap, false)
        return list(streamsRoot)
    }

    override suspend fun testConnection() {
        // Lookup by parent + name in addition to checking ID: duplicate, moved or replaced anchors are conflicts.
        verifyAnchor(vault, bootstrap, false)
        verifyAnchor(root, sidecar, true)
    }
    private suspend fun verifyAnchor(name: String, id: String?, folder: Boolean) {
        val found = files.child(parent, name)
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
    private suspend fun resolve(path: String, mkdir: Boolean = false): DriveItem? {
        val parts = components(path)
        var id = parent
        var item: DriveItem? = null
        for ((index, name) in parts.withIndex()) {
            val anchor = index == 0
            val pin = if (anchor && name == vault) bootstrap else if (anchor) sidecar else null
            item = files.child(id, name)
            if (anchor && pin != null) check(item?.id == pin) { "Google Drive MDBX anchor moved or was replaced" }
            if (anchor && pin == null && item != null) error("Google Drive MDBX name already exists")
            if (item == null && mkdir) {
                check(name != vault && (!anchor || creating))
                item = files.folder(id, name)
                if (anchor) sidecar = item.id
            }
            if (item == null) return null
            if (mkdir || index < parts.lastIndex) check(item.folder) { "Google Drive MDBX path is not a directory" }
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
    // Never reuse these IDs across syncs or for reading or publishing segment bytes.
    override suspend fun listChildren(parent: MdbxRemoteObject, subdirectory: String?): List<MdbxRemoteObject> {
        require(parent.isDirectory && parent.path.startsWith(MdbxRemoteSyncPaths.streamsRoot(vault) + "/"))
        val id = requireNotNull(parent.directoryId)
        if (subdirectory == null) return listDirectory(parent.path, id)
        require(MdbxRemoteSyncPaths.component(subdirectory) == subdirectory)
        val dir = files.child(id, subdirectory) ?: return emptyList()
        check(dir.folder)
        return listDirectory("${parent.path}/$subdirectory", dir.id)
    }

    private suspend fun listDirectory(current: String, id: String): List<MdbxRemoteObject> {
        val children = files.list(id)
        check(children.map { it.name }.distinct().size == children.size) { "Ambiguous names in Google Drive MDBX directory" }
        return children.map { child ->
            require(MdbxRemoteSyncPaths.component(child.name) == child.name)
            child.remote("$current/${child.name}")
        }
    }
    override suspend fun readTo(path: String, destination: File) {
        val item = requireNotNull(resolve(path)) { "Google Drive MDBX file is missing" }
        check(!item.folder)
        files.download(item.id, destination)
    }
    override suspend fun writeFrom(path: String, source: File, mode: MdbxRemoteWriteMode, expectedVersion: String?): MdbxRemoteObject {
        require(mode == MdbxRemoteWriteMode.CREATE_ONLY) { "MDBX sync objects are immutable" }
        MdbxRemoteSyncPaths.requireRegularFile(source)
        val name = path.substringAfterLast('/')
        val target = if (path == vault) parent else {
            require(components(path).size > 1)
            requireNotNull(resolve(path.substringBeforeLast('/'), mkdir = true)).id
        }
        val existing = if (path == vault) resolve(path) else files.child(target, name)
        val item = if (existing != null) {
            check(!existing.folder && existing.size == source.length() && existing.sha256 == MdbxRemoteSyncPaths.sha256Hex(source)) {
                "Google Drive MDBX immutable object differs"
            }
            existing
        } else {
            files.upload(target, name, source, allowMultipart = true).also { if (path == vault) bootstrap = it.id }
        }
        return item.remote(path)
    }
    companion object {
        fun bound(context: Context, ref: GoogleMdbxBinding, vault: String) = GoogleDriveMdbxRemoteTransport(
            GoogleDriveFiles(context, ref.account), ref.account, ref.parent, vault, ref.bootstrap, ref.sidecar)
        suspend fun open(context: Context, account: String, parent: String, vault: String, fileId: String): GoogleDriveMdbxRemoteTransport {
            val files = GoogleDriveFiles(context, account)
            val sync = requireNotNull(files.child(parent, MdbxRemoteSyncPaths.syncRoot(vault))) { "The matching MDBX sync folder is not available in Google Drive" }
            return GoogleDriveMdbxRemoteTransport(files, account, parent, vault, fileId, sync.id).also { it.testConnection() }
        }
    }
}
