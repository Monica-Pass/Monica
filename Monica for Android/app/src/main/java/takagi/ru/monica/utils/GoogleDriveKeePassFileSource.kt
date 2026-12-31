package takagi.ru.monica.utils

import android.content.Context
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import takagi.ru.monica.BuildConfig
import takagi.ru.monica.R
import takagi.ru.monica.data.KeepassRemoteSource
import takagi.ru.monica.keepass.KeePassSourceChangedException
import takagi.ru.monica.keepass.KeePassSourceRevision

class GoogleDriveKeePassFileSource(
    context: Context,
    accountIdentifier: String,
    private val itemId: String? = null,
    remotePath: String? = null,
) : KeePassFileSource {
    private val strings = AppLocaleStringResolver(context)
    private val files = GoogleDriveFiles(context, accountIdentifier)
    private val path = normalizeOptionalRemotePath(remotePath)

    private suspend fun resolve(path: String, id: String?): DriveItem {
        if (!id.isNullOrBlank()) return files.metadata(id)
        if (path.isBlank()) return files.metadata("root")
        var parent = "root"
        var item: DriveItem? = null
        for (part in path.split('/')) {
            if (item?.folder == false) throw IOException(strings.get(R.string.cloud_message_target_directory_invalid))
            item = files.child(parent,part) ?: throw IOException(strings.get(R.string.cloud_message_remote_file_missing,path))
            parent = item.id
        }
        return requireNotNull(item)
    }
    private suspend fun directory(path: String,id: String?): String {
        if (!id.isNullOrBlank()) return id
        if (path.isBlank()) return "root"
        return resolve(path,null).takeIf { it.folder }?.id ?: throw IOException(strings.get(R.string.cloud_message_target_directory_invalid))
    }
    private fun DriveItem.entry(parent: String) = FileSourceEntry(id=id,name=name,
        path=if (parent.isEmpty()) name else "$parent/$name", isDirectory=folder,versionToken=version,lastModified=modified,
        sizeBytes = size, sha256Checksum = sha256)
    private fun DriveItem.toStat() = FileSourceStat(versionToken = version, lastModified = modified, sizeBytes = size,
        remoteId = id, isDirectory = folder, displayName = name, sha256Checksum = sha256)
    override suspend fun stat(): FileSourceStat {
        val item = if (itemId.isNullOrBlank()) resolve(path, null) else files.kdbxMetadata(itemId)
        return item.toStat()
    }
    override suspend fun read(): ByteArray = files.bytes(itemId ?: resolve(path,null).id)
    internal fun confirms(receipt: FileSourceWriteResult, revision: KeePassSourceRevision): Boolean =
        !itemId.isNullOrBlank() && receipt.remoteId == itemId && !receipt.versionToken.isNullOrBlank() &&
            receipt.verifiedSha256 == revision.sha256 && receipt.verifiedSizeBytes == revision.sizeBytes

    override suspend fun write(bytes: ByteArray, expectedVersion: String?): FileSourceWriteResult =
        writeGuarded(bytes, expectedVersion) {}

    internal suspend fun prepareWrite(
        expectedVersion: String?, baseHash: String?, beforeProbe: suspend () -> Unit,
    ): String? {
        if (itemId.isNullOrBlank() || expectedVersion.isNullOrBlank()) return expectedVersion
        val digest = baseHash.takeIf { BuildConfig.DRIVE_SYNC_LAB }
        val version = files.prepareKdbxWrite(itemId, expectedVersion, digest, beforeProbe)
        return if (BuildConfig.DRIVE_SYNC_LAB) version else expectedVersion
    }

    internal suspend fun writeGuarded(
        bytes: ByteArray, expectedVersion: String?, beforeWrite: suspend () -> Unit,
    ): FileSourceWriteResult {
        if (expectedVersion.isNullOrBlank()) throw KeePassSourceChangedException(strings.get(R.string.cloud_message_remote_changed))
        val item = files.replace(itemId ?: resolve(path, null).id, expectedVersion, bytes, beforeWrite)
        return FileSourceWriteResult(
            versionToken = item.version, lastModified = item.modified, remoteId = item.id,
            verifiedSha256 = item.sha256, verifiedSizeBytes = item.size
        )
    }
    override suspend fun listChildren(): List<FileSourceEntry> {
        if (path.isBlank() && itemId == null) return listDirectory()
        val item = resolve(path,itemId)
        return if (item.folder) listDirectory(path,item.id) else listDirectory(parentPathOf(path,strings),
            item.parents.singleOrNull() ?: throw IOException(strings.get(R.string.cloud_message_remote_directory_unavailable)))
    }
    override suspend fun createFile(name: String) = createFileInDirectory(parentPathOf(path,strings),name)
    override suspend fun testConnection() = runCatching { if (itemId != null || path.isNotBlank()) stat() else files.metadata("root"); Unit }
    suspend fun listDirectory(directoryPath: String? = null,directoryId: String? = null): List<FileSourceEntry> {
        val parent = normalizeOptionalRemotePath(directoryPath)
        return files.list(directory(parent,directoryId)).filter { '/' !in it.name && '\\' !in it.name }.map { it.entry(parent) }
            .sortedWith(compareBy<FileSourceEntry> { !it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) })
    }
    suspend fun createDirectory(parentPath: String?,name: String,parentId: String? = null): FileSourceEntry {
        val parent = normalizeOptionalRemotePath(parentPath)
        return files.folder(directory(parent,parentId),name.trim()).entry(parent)
    }
    suspend fun createFileInDirectory(
        parentPath: String?, name: String, bytes: ByteArray = byteArrayOf(), parentId: String? = null,
        preparationScope: CoroutineScope? = null, beforeWrite: () -> Unit = {},
    ): FileSourceEntry {
        val parent = normalizeOptionalRemotePath(parentPath)
        return files.createKdbx(directory(parent, parentId), name.trim(), bytes, preparationScope, beforeWrite).entry(parent)
    }
    internal data class NewVault(val entry: FileSourceEntry, val bytes: ByteArray, val current: FileSourceStat?)

    internal suspend fun createVault(
        parentPath: String, parentId: String?, name: String, preparationScope: CoroutineScope,
        beforeWrite: () -> Unit, produceBytes: () -> ByteArray,
    ): NewVault {
        if (!BuildConfig.DRIVE_SYNC_LAB) {
            val bytes = produceBytes()
            beforeWrite()
            val entry = createFileInDirectory(parentPath, name, bytes, parentId, preparationScope, beforeWrite)
            return NewVault(entry, bytes, null)
        }
        val created = files.createPreparedKdbx(directory(parentPath, parentId), name.trim(),
            preparationScope, beforeWrite, produceBytes)
        return NewVault(created.receipt.entry(parentPath), created.bytes, created.current.toStat())
    }

    companion object {
        internal fun normalizeRemotePath(remotePath: String, strings: StringResolver): String {
            val normalized = remotePath
                .trim()
                .replace('\\', '/')
                .trimStart('/')
                .replace(Regex("/+"), "/")
            if (normalized.isBlank()) {
                throw IllegalArgumentException(strings.get(R.string.cloud_message_path_required))
            }
            return normalized
        }

        fun normalizeOptionalRemotePath(remotePath: String?): String {
            return remotePath
                ?.trim()
                ?.replace('\\', '/')
                ?.trim('/')
                ?.replace(Regex("/+"), "/")
                .orEmpty()
        }

        internal fun parentPathOf(remotePath: String, strings: StringResolver): String {
            if (remotePath.isBlank()) {
                return ""
            }
            val normalized = normalizeRemotePath(remotePath, strings = strings)
            val index = normalized.lastIndexOf('/')
            return if (index <= 0) "" else normalized.substring(0, index)
        }

        internal fun buildChildPath(parentPath: String, name: String, strings: StringResolver): String {
            val sanitizedName = name.trim().trim('/').ifBlank {
                throw IllegalArgumentException(strings.get(R.string.cloud_message_filename_required))
            }
            require('/' !in sanitizedName) { strings.get(R.string.cloud_message_filename_separator) }
            return if (parentPath.isBlank()) sanitizedName else "$parentPath/$sanitizedName"
        }
    }
}

object GoogleDriveKeePassSupport {
    fun createFileSource(
        context: Context,
        source: KeepassRemoteSource
    ): GoogleDriveKeePassFileSource {
        val strings = AppLocaleStringResolver(context)
        val accountIdentifier = source.tokenRef?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException(strings.get(R.string.cloud_message_provider_account_required, "Google Drive"))
        return GoogleDriveKeePassFileSource(
            context = context,
            accountIdentifier = accountIdentifier,
            itemId = source.itemId,
            remotePath = source.remotePath
        )
    }

    internal fun buildLocalMirrorPaths(sourceId: Long, remotePath: String, strings: StringResolver): KeePassLocalMirrorPaths {
        val fileName = displayNameFromRemotePath(remotePath, strings = strings)
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "remote.kdbx" }
        val baseDir = "keepass_remote/gdrive_$sourceId"
        return KeePassLocalMirrorPaths(
            workingCopyPath = "$baseDir/working_$fileName",
            cacheCopyPath = "$baseDir/cache_$fileName"
        )
    }

    internal fun displayNameFromRemotePath(remotePath: String, strings: StringResolver): String {
        val normalized = GoogleDriveKeePassFileSource.normalizeRemotePath(remotePath, strings = strings)
        return normalized.substringAfterLast('/').ifBlank { "remote.kdbx" }
    }

    fun writeRelativeFile(
        context: Context,
        relativePath: String,
        bytes: ByteArray
    ) {
        WebDavKeePassSupport.writeRelativeFile(context, relativePath, bytes)
    }

    fun deleteRelativeFile(context: Context, relativePath: String?) {
        WebDavKeePassSupport.deleteRelativeFile(context, relativePath)
    }

    fun sha256Hex(bytes: ByteArray): String {
        return WebDavKeePassSupport.sha256Hex(bytes)
    }
}
