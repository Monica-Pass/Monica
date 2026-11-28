package takagi.ru.monica.repository

import android.content.Context
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import takagi.ru.monica.security.SecurityManager
import uniffi.mdbx_ffi.*
import java.util.UUID

internal data class MdbxNativeMutationPlan(val commands: List<MdbxWriteCommand>,
    val attachments: List<MdbxAttachmentBatchCommand> = emptyList())

/** Retain the last durable receipt until the next distinct action, including lost replies. */
internal suspend fun journaledMdbxWrite(context: Context, security: SecurityManager,
    sessions: Mdbx2VaultSessionExecutor, databaseId: Long, kind: String, objectId: String, requestHash: String,
    prepare: (MdbxVault, MdbxVaultRevision) -> MdbxNativeMutationPlan) {
    val journal = MdbxOperationJournal(context, security, kind)
    val authorize = sessions.userWriteAuthorization(databaseId)
    journal.withLock(databaseId) {
        authorize()
        sessions.flushExternalWorkingCopy(databaseId, onlyIfPending = true)
        sessions.withMutatingVault(databaseId) { database, vault ->
            authorize(); requireMdbxAppReplicaAllowed(database)
            val source = MdbxOperationJournal.source(database)
            val revision = vault.getVaultRevision()
            var previous = journal.readForWrite(databaseId)
            previous?.let { pending ->
                check(pending.source == source && pending.vaultId == revision.vaultId) { "MDBX source changed; preserve recovery materials" }
                if (vault.getOperationReceipt(pending.operationId) != null) {
                    if (pending.requestHash == requestHash) return@withMutatingVault
                    journal.complete(databaseId, pending.operationId); previous = null
                } else check(pending.requestHash == requestHash && pending.revisionHash == MdbxOperationJournal.digest(revision.toString())) {
                    "A previous MDBX write is unresolved; retry it first"
                }
            }
            val plan = prepare(vault, revision)
            if (plan.commands.isNotEmpty() || plan.attachments.isNotEmpty()) {
                val pending = previous ?: MdbxOperationJournal.Pending(source, revision.vaultId, requestHash,
                    UUID.randomUUID().toString(), listOf(MdbxOperationJournal.Target(kind, 0, objectId)),
                    MdbxOperationJournal.digest(revision.toString()), requestHash)
                if (previous == null) journal.writePrepared(databaseId, pending)
                journal.commit(databaseId, pending, previous == null, authorize) {
                    vault.commitNativeOperation(revision, "monica-$kind", plan.commands, plan.attachments, pending.operationId)
                }
            }
            authorize()
        }
        sessions.flushExternalWorkingCopy(databaseId, onlyIfPending = true)
        authorize()
    }
}
