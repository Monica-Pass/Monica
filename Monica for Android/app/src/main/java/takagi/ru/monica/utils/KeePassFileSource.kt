package takagi.ru.monica.utils

import takagi.ru.monica.BuildConfig
import takagi.ru.monica.R
import takagi.ru.monica.keepass.KeePassSourceChangedException

const val KEEPASS_KDBX_MIME_TYPE = "application/x-keepass2"

data class FileSourceStat(
    val versionToken: String? = null,
    val etag: String? = null,
    val lastModified: Long? = null,
    val sizeBytes: Long? = null,
    val remoteId: String? = null,
    val driveId: String? = null,
    val isDirectory: Boolean = false,
    val displayName: String? = null,
    val sha256Checksum: String? = null
)

data class FileSourceEntry(
    val id: String? = null,
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val versionToken: String? = null,
    val lastModified: Long? = null,
    val sizeBytes: Long? = null,
    val sha256Checksum: String? = null,
)

data class FileSourceWriteResult(
    val versionToken: String? = null,
    val etag: String? = null,
    val lastModified: Long? = null,
    val remoteId: String? = null,
    val driveId: String? = null,
    val verifiedSha256: String? = null,
    val verifiedSizeBytes: Long? = null
)

interface KeePassFileSource {
    suspend fun stat(): FileSourceStat
    suspend fun read(): ByteArray
    suspend fun write(
        bytes: ByteArray,
        expectedVersion: String? = null
    ): FileSourceWriteResult

    suspend fun listChildren(): List<FileSourceEntry>
    suspend fun createFile(name: String): FileSourceEntry
    suspend fun testConnection(): Result<Unit>
}

internal val FileSourceStat.writeVersion: String?
    get() = etag?.takeIf { it.isNotBlank() } ?: versionToken?.takeIf { it.isNotBlank() }

/** Bind downloaded bytes to the exact revision used for the next conditional write. */
internal suspend fun KeePassFileSource.readStable(
    before: FileSourceStat, expectedId: String?, strings: StringResolver, expectedBytes: ByteArray? = null,
): ByteArray {
    val bytes = read()
    val after = stat()
    if (this is GoogleDriveKeePassFileSource) {
        takagi.ru.monica.keepass.GoogleDriveKeePassRevision.requireStable(before, after, expectedId, bytes.size, strings)
    }
    if (before.writeVersion == null || before.writeVersion != after.writeVersion ||
        (expectedBytes != null && !bytes.contentEquals(expectedBytes)) ||
        before.remoteId != after.remoteId || before.driveId != after.driveId ||
        (!expectedId.isNullOrBlank() && before.remoteId != expectedId) ||
        before.isDirectory || after.isDirectory || listOf(before, after).any {
            it.sizeBytes != null && it.sizeBytes >= 0 && it.sizeBytes != bytes.size.toLong()
        }) {
        throw KeePassSourceChangedException(strings.get(R.string.cloud_message_remote_changed))
    }
    return bytes
}

/** The optional download belongs to this write only and still needs revision and decode checks. */
internal class WorkingCopyUpload(val receipt: FileSourceWriteResult, val readBack: ByteArray? = null)

internal suspend fun KeePassFileSource.writeWithSessionCheck(
    bytes: ByteArray, expectedVersion: String, beforeWrite: suspend () -> Unit,
): FileSourceWriteResult {
    beforeWrite()
    return if (this is GoogleDriveKeePassFileSource) {
        writeGuarded(bytes, expectedVersion, beforeWrite)
    } else write(bytes, expectedVersion)
}

/** Only retry a rejected precondition if the contents still match our common ancestor. */
internal suspend fun KeePassFileSource.writeWorkingCopy(
    bytes: ByteArray, workingHash: String, baseHash: String?, expectedVersion: String?,
    expectedId: String?, strings: StringResolver, beforeWrite: suspend () -> Unit = {},
): WorkingCopyUpload {
    suspend fun upload(version: String) = WorkingCopyUpload(writeWithSessionCheck(bytes, version, beforeWrite))

    // Some DAV servers derive even strong-looking tags from whole seconds and file size.
    // A cached tag alone cannot distinguish two same-sized edits within one second.
    val attemptedWrite = this !is WebDavKeePassFileSource && !expectedVersion.isNullOrBlank() && !baseHash.isNullOrBlank()
    if (attemptedWrite) {
        try {
            return upload(requireNotNull(expectedVersion))
        } catch (changed: KeePassSourceChangedException) {
            // A metadata-only change or a lost response can advance the version.
        }
    }
    val current = stat()
    if (BuildConfig.DRIVE_SYNC_LAB && this is GoogleDriveKeePassFileSource && attemptedWrite &&
        workingHash != baseHash && !expectedId.isNullOrBlank() && current.remoteId == expectedId &&
        !current.isDirectory && (current.sizeBytes ?: 0) > 0 &&
        matchesAdvancedDriveRevision(expectedVersion, current.versionToken, baseHash, current.sha256Checksum)) {
        return upload(requireNotNull(current.versionToken))
    }
    val downloaded = readStable(current, expectedId, strings)
    val hash = GoogleDriveKeePassSupport.sha256Hex(downloaded)
    if (hash == workingHash) {
        val receipt = FileSourceWriteResult(current.versionToken, current.etag, current.lastModified, current.remoteId, current.driveId)
        return WorkingCopyUpload(receipt, downloaded)
    }
    if (hash != baseHash || (attemptedWrite && current.writeVersion == expectedVersion)) {
        throw KeePassSourceChangedException(strings.get(R.string.cloud_message_remote_changed))
    }
    return upload(requireNotNull(current.writeVersion))
}
