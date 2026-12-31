package takagi.ru.monica.keepass

import java.io.File
import takagi.ru.monica.R
import takagi.ru.monica.data.KeePassSyncPhase
import takagi.ru.monica.data.KeepassRemoteSyncState
import takagi.ru.monica.data.KeePassRemoteProviderType
import takagi.ru.monica.data.KeepassRemoteSource
import takagi.ru.monica.utils.FileSourceStat
import takagi.ru.monica.utils.GoogleDriveKeePassSupport
import takagi.ru.monica.utils.KeePassFileSource
import takagi.ru.monica.utils.readStable
import takagi.ru.monica.utils.StringResolver

internal object GoogleDriveKeePassRevision {
    // The same path (or even the same file name in one folder) need not identify the same object.
    fun isBoundFile(source: KeepassRemoteSource, account: String, fileId: String): Boolean =
        source.providerType == KeePassRemoteProviderType.GOOGLE_DRIVE &&
            source.tokenRef.equals(account, ignoreCase = true) && source.itemId == fileId

    /** A Drive digest can confirm an unchanged vault, never settle a pending write or conflict. */
    fun matchesSyncedCopy(
        stat: FileSourceStat,
        expectedId: String?,
        state: KeepassRemoteSyncState?,
        working: File,
    ): Boolean {
        if (expectedId.isNullOrBlank() || stat.remoteId != expectedId || stat.isDirectory ||
            stat.versionToken.isNullOrBlank() || stat.sizeBytes == null || stat.sizeBytes <= 0) return false
        val hash = stat.sha256Checksum ?: return false
        if (state == null || state.hasLocalChanges || state.hasRemoteChanges ||
            state.syncPhase != KeePassSyncPhase.COMPARING || state.baseHash != hash || state.workingHash != hash) return false
        return KeePassSourceSafety.revisionOf(working) == KeePassSourceRevision(hash, stat.sizeBytes)
    }

    /** Newly created vaults have a verified local ciphertext. An existing vault still needs a full read. */
    suspend fun readForAttachment(
        source: KeePassFileSource, before: FileSourceStat, fileId: String,
        expectedBytes: ByteArray?, strings: StringResolver,
        postUploadStat: FileSourceStat? = null,
    ): ByteArray {
        if (expectedBytes != null) {
            val current = postUploadStat ?: source.stat()
            requireStable(before, current, fileId, expectedBytes.size, strings)
            if (current.sha256Checksum != null) {
                if (current.sha256Checksum != GoogleDriveKeePassSupport.sha256Hex(expectedBytes)) {
                    throw KeePassSourceChangedException(strings.get(R.string.cloud_message_remote_changed))
                }
                return expectedBytes
            }
        }
        return source.readStable(before, fileId, strings, expectedBytes)
    }

    fun requireStable(before: FileSourceStat, after: FileSourceStat, expectedId: String?, byteCount: Int, strings: StringResolver) {
        if (before.remoteId.isNullOrBlank() || before.remoteId != after.remoteId ||
            (!expectedId.isNullOrBlank() && before.remoteId != expectedId) || before.isDirectory || after.isDirectory ||
            before.versionToken.isNullOrBlank() || before.versionToken != after.versionToken ||
            before.sizeBytes != byteCount.toLong() || after.sizeBytes != before.sizeBytes) {
            throw KeePassSourceChangedException(strings.get(R.string.cloud_message_remote_changed))
        }
    }
}
