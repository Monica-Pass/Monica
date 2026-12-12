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
) : MdbxRemoteTransport {
    private val root = MdbxRemoteSyncPaths.syncRoot(vault)
    init { require(MdbxRemoteSyncPaths.component(vault) == vault && account.isNotBlank() && parent.isNotBlank()) }

    fun binding() = GoogleMdbxBinding(account, parent, requireNotNull(bootstrap), requireNotNull(sidecar))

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
    private fun DriveItem.remote(path: String) = MdbxRemoteObject(path, folder, size, version, modified)
    override suspend fun stat(path: String) = resolve(path)?.remote(path)
    override suspend fun ensureDirectory(path: String) { requireNotNull(resolve(path, true)) }
    override suspend fun list(path: String?): List<MdbxRemoteObject> {
        val current = requireNotNull(path)
        val dir = resolve(current) ?: return emptyList()
        check(dir.folder)
        val children = files.list(dir.id)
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
        val existing = resolve(path)
        val item = if (existing != null) {
            check(!existing.folder && existing.size == source.length() && existing.sha256 == MdbxRemoteSyncPaths.sha256Hex(source)) {
                "Google Drive MDBX immutable object differs"
            }
            existing
        } else {
            val target = if (path == vault) parent else requireNotNull(resolve(path.substringBeforeLast('/'), true)).id
            files.upload(target, path.substringAfterLast('/'), source).also { if (path == vault) bootstrap = it.id }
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
