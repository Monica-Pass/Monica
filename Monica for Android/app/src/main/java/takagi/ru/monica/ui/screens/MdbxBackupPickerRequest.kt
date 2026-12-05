package takagi.ru.monica.ui.screens

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.withResumed
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.repository.MdbxOperationJournal
import takagi.ru.monica.repository.mdbxAttachmentAuthorization
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager

/** A picker may stop the Activity, but must never survive a lock or a different source. */
internal class MdbxBackupPickerRequest(database: LocalMdbxDatabase) {
    private val sourceResult = runCatching { MdbxOperationJournal.source(database) }
    val source: String get() = sourceResult.getOrThrow()
    private val originallyUnlocked = SessionManager.isUnlocked.value
    private val lock = SessionManager.lockGeneration.value
    private val data = SecurityManager.dataReadGeneration.value

    suspend fun resume(lifecycle: Lifecycle): () -> Unit = lifecycle.withResumed {
        check(originallyUnlocked && SessionManager.isUnlocked.value && lock == SessionManager.lockGeneration.value &&
            data == SecurityManager.dataReadGeneration.value) { "Backup request expired" }
        sourceResult.getOrThrow()
        mdbxAttachmentAuthorization()
    }
}
