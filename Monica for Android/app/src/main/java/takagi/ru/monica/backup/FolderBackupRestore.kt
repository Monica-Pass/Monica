package takagi.ru.monica.backup

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import takagi.ru.monica.R
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.BackupFile
import takagi.ru.monica.utils.BackupTemporaryFiles
import takagi.ru.monica.utils.EncryptionHelper
import takagi.ru.monica.utils.RestoreResult
import takagi.ru.monica.utils.WebDavHelper
import java.util.Date

internal fun FolderBackupRecord.asBackupFile() = BackupFile(name, uri, size, Date(createdAt))

/** Only adapts an authorized SAF archive to the shared full-backup parser. */
internal suspend fun readFolderBackup(
    context: Context,
    record: FolderBackupRecord,
    password: String?,
    overwrite: Boolean,
    restoreConfig: Boolean?,
): Result<RestoreResult> {
    val generation = SessionManager.lockGeneration.value
    val caller = currentCoroutineContext()
    fun checkAccess() {
        caller.ensureActive()
        check(SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation)
        require(record.complete)
    }
    return BackupTemporaryFiles.deliverOnIo(
        discard = { it.getOrNull()?.content?.portableAttachments?.close() },
    ) {
        checkAccess()
        try {
            val uri = Uri.parse(record.uri)
            val encrypted = context.contentResolver.openInputStream(uri)?.use(EncryptionHelper::hasEncryptedFileHeader)
                ?: error(context.getString(R.string.bitwarden_message_file_unreadable))
            // A folder archive must never fall back to the unrelated WebDAV password.
            if (encrypted && password.isNullOrEmpty()) {
                return@deliverOnIo Result.failure(WebDavHelper.PasswordRequiredException(context.getString(R.string.backup_password_required)))
            }
            BackupTemporaryFiles.create(context.cacheDir).use { temporary ->
                val file = temporary.file("folder-restore.zip")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    file.outputStream().buffered().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        try {
                            while (true) {
                                checkAccess()
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                            }
                        } finally { buffer.fill(0) }
                    }
                } ?: error(context.getString(R.string.bitwarden_message_file_unreadable))
                checkAccess()
                WebDavHelper(context).restoreFromBackupFile(file, password, overwrite, restoreConfig)
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { Result.failure(error) }
    }
}
