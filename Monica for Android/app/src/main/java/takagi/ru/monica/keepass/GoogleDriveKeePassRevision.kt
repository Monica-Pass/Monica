package takagi.ru.monica.keepass

import takagi.ru.monica.R
import takagi.ru.monica.data.KeePassRemoteProviderType
import takagi.ru.monica.data.KeepassRemoteSource
import takagi.ru.monica.utils.FileSourceStat
import takagi.ru.monica.utils.StringResolver

internal object GoogleDriveKeePassRevision {
    // The same path (or even the same file name in one folder) need not identify the same object.
    fun isBoundFile(source: KeepassRemoteSource, account: String, fileId: String): Boolean =
        source.providerType == KeePassRemoteProviderType.GOOGLE_DRIVE &&
            source.tokenRef.equals(account, ignoreCase = true) && source.itemId == fileId

    fun requireStable(before: FileSourceStat, after: FileSourceStat, expectedId: String?, byteCount: Int, strings: StringResolver) {
        if (before.remoteId.isNullOrBlank() || before.remoteId != after.remoteId ||
            (!expectedId.isNullOrBlank() && before.remoteId != expectedId) || before.isDirectory || after.isDirectory ||
            before.versionToken.isNullOrBlank() || before.versionToken != after.versionToken ||
            before.sizeBytes != byteCount.toLong() || after.sizeBytes != before.sizeBytes) {
            throw KeePassSourceChangedException(strings.get(R.string.cloud_message_remote_changed))
        }
    }
}
