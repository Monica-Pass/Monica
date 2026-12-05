package takagi.ru.monica.repository

import android.content.Context
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.lansync.DeviceNativeMutation
import takagi.ru.monica.security.SecurityManager
import uniffi.mdbx_ffi.*
import java.security.MessageDigest
import java.util.UUID

/** Serializes recovery as well as planning; an acknowledged native receipt is never replayed. */
internal class MdbxDeviceSyncWriter(context: Context, security: SecurityManager,
    private val sessions: Mdbx2VaultSessionExecutor) {
    private val journal = MdbxOperationJournal(context, security, "device-sync")

    suspend fun <T> run(databaseId: Long, requestHash: String, target: String,
        recover: suspend (LocalMdbxDatabase, MdbxVault) -> T,
        plan: suspend (LocalMdbxDatabase, MdbxVault, DeviceNativeMutation) -> T): T = journal.withLock(databaseId) {
        val active = mdbxAttachmentAuthorization()
        val request = currentCoroutineContext()
        fun authorize() { request.ensureActive(); active() }
        authorize()
        sessions.flushExternalWorkingCopy(databaseId, onlyIfPending = true)
        var committed: String? = null
        val result = sessions.withMutatingVault(databaseId) { source, vault ->
            authorize()
            val fingerprint = MdbxOperationJournal.source(source)
            val revision = vault.getVaultRevision()
            var previous = journal.readForWrite(databaseId)
            previous?.let { pending ->
                check(pending.source == fingerprint && pending.vaultId == revision.vaultId) { "Device sync recovery source changed" }
                val receipt = vault.getOperationReceipt(pending.operationId)
                if (receipt != null && pending.requestHash == requestHash) {
                    committed = pending.operationId
                    return@withMutatingVault recover(source, vault)
                }
                if (receipt != null) {
                    // The executor has published any pending local commit before this callback.
                    journal.complete(databaseId, pending.operationId)
                    previous = null
                } else {
                    check(pending.requestHash == requestHash && pending.revisionHash == MdbxOperationJournal.digest(revision.toString())) {
                        "A previous device sync outcome requires recovery"
                    }
                }
            }
            // The receiver can restart after native acknowledgement but before its own
            // replica binding is saved. The same request must still find the same receipt.
            val operation = previous?.operationId ?: UUID.nameUUIDFromBytes("device-sync:$fingerprint:$requestHash".toByteArray()).toString()
            if (previous == null && vault.getOperationReceipt(operation) != null)
                return@withMutatingVault recover(source, vault)
            val mutation = DeviceNativeMutation(vault, operation, revision) { kind, commands, attachments ->
                authorize()
                val contentHash = attachments.map { attachment -> when (attachment) {
                    is MdbxAttachmentBatchCommand.Create -> listOf(attachment.attachmentId, attachment.projectId,
                        attachment.entryId, attachment.fileName, attachment.mediaType,
                        MessageDigest.getInstance("SHA-256").digest(attachment.content).joinToString("") { "%02x".format(it) }).toString()
                    else -> attachment.toString()
                } }
                val hash = MdbxOperationJournal.digest(listOf(kind, commands.toString(), contentHash.toString()).toString())
                val pending = previous ?: MdbxOperationJournal.Pending(fingerprint, revision.vaultId, requestHash, operation,
                    listOf(MdbxOperationJournal.Target("device-sync", 0, target)), MdbxOperationJournal.digest(revision.toString()), hash)
                check(pending.commandsHash == hash)
                if (previous == null) journal.writePrepared(databaseId, pending)
                journal.commit(databaseId, pending, previous == null, ::authorize) {
                    vault.commitNativeOperation(revision, kind, commands, attachments, operation,
                        mdbxExternalWriteLimits(), externalContent = true)
                }
                committed = operation
                authorize()
            }
            plan(source, vault, mutation).also { authorize() }
        }
        committed?.let { operation -> journal.finish(sessions, databaseId, operation, ::authorize) { source, vault, _ ->
            recover(source, vault)
        } } ?: result
    }
}
