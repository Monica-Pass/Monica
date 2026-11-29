package takagi.ru.monica.repository

import android.content.Context
import kotlinx.coroutines.withContext
import takagi.ru.monica.security.SecurityManager
import uniffi.mdbx_ffi.*
import java.util.UUID

/** A retained target receipt and exact content digest survive retirement of the per-vault batch journal. */
internal class PasskeyTransferNativeRecovery(context: Context, security: SecurityManager,
    private val sessions: Mdbx2VaultSessionExecutor) {
    private val batch = MdbxOperationJournal(context, security, "manager-batch")
    private val tree = MdbxOperationJournal(context, security, "manager-tree")

    fun verifyTarget(intent: PasskeyTransferIntent, vault: MdbxVault) {
        val pending = checkNotNull(intent.targetReceipt)
        check(pending.operationId == intent.operationId && pending.source == intent.targetIdentity && pending.vaultId == intent.targetVaultId)
        checkNotNull(MdbxSourceLease.active()).verifyPending(pending)
        check(vault.getOperationReceipt(pending.operationId)?.item?.operationId == pending.operationId)
        val ids = pending.targets.filter { it.kind == "copy" }.map { it.objectId }
        check(ids.size == 1 && pending.verifiedTargets.keys == ids.toSet())
        ids.forEach { check(mdbxManagerResultDigest(vault, it) == pending.verifiedTargets[it]) { "Transfer target changed; recovery retained" } }
    }

    suspend fun <T> withTarget(intent: PasskeyTransferIntent,
        block: suspend (takagi.ru.monica.data.LocalMdbxDatabase, MdbxVault) -> T): T =
        batch.withLock(intent.targetId) { sessions.withNativeReadVault(intent.targetId) { row, vault ->
            verifyTarget(intent, vault); block(row, vault)
        } }

    private fun deletion(intent: PasskeyTransferIntent) = UUID.nameUUIDFromBytes(
        "${intent.operationId}:delete:${intent.sourceId}".toByteArray()).toString()

    private fun verifySource(intent: PasskeyTransferIntent, row: takagi.ru.monica.data.LocalMdbxDatabase, vault: MdbxVault) {
        check(MdbxOperationJournal.source(row) == intent.sourceIdentity && vault.info().vaultId == intent.sourceVaultId) {
            "Transfer source identity changed; recovery retained"
        }
    }

    private fun verifyDeleted(intent: PasskeyTransferIntent, vault: MdbxVault) {
        val receipt = checkNotNull(vault.getOperationReceipt(deletion(intent))) { "Source deletion receipt missing; recovery retained" }
        val summary = checkNotNull(vault.getObjectSummary(checkNotNull(intent.sourceObjectId)))
        check(summary.deleted && summary.headCommitId == receipt.item.commitId) {
            "The source was restored or changed after deletion; recovery retained"
        }
    }

    suspend fun deleteSource(intent: PasskeyTransferIntent, authorize: () -> Unit, afterCommit: suspend () -> Unit) {
        val sourceId = checkNotNull(intent.sourceId)
        tree.withLock(0) { batch.withLock(intent.targetId) {
            sessions.withTransferVaults(sourceId, intent.targetId) { row, vault, sourceLease, _, target, targetLease ->
                authorize(); verifySource(intent, row, vault); requireMdbxAppReplicaAllowed(row)
                withContext(targetLease.context()) { verifyTarget(intent, target) }
                withContext(sourceLease.context()) {
                    if (vault.getOperationReceipt(deletion(intent)) == null) {
                        val id = checkNotNull(intent.sourceObjectId)
                        val summary = checkNotNull(vault.getObjectSummary(id))
                        check(!summary.deleted && summary.collectionId == intent.sourceCollectionId && summary.headCommitId == intent.sourceRevision &&
                            mdbxManagerResultDigest(vault, id) == intent.sourceDigest) { "Transfer source changed; both copies retained" }
                        val revision = vault.getVaultRevision()
                        authorize(); sourceLease.beforeWrite(); targetLease.verifyPending(checkNotNull(intent.targetReceipt))
                        vault.commitNativeOperation(revision, "manager-copy-delete-source",
                            listOf(MdbxWriteCommand.DeleteEntry(id, summary.collectionId)), operationId = deletion(intent))
                    }
                    verifyDeleted(intent, vault)
                    afterCommit()
                }
            }
            sessions.flushExternalWorkingCopy(sourceId, onlyIfPending = true); authorize()
            // Publication may merge a remote restoration. Never remove its projection on an old receipt alone.
            sessions.withNativeReadVault(sourceId) { row, vault ->
                authorize(); verifySource(intent, row, vault); verifyDeleted(intent, vault)
            }
        } }
    }

    suspend fun finish(intent: PasskeyTransferIntent, authorize: () -> Unit) {
        sessions.flushExternalWorkingCopy(intent.targetId, onlyIfPending = true)
        batch.withLock(intent.targetId) {
            sessions.withReceiptVault(intent.targetId) { _, vault ->
                authorize(); verifyTarget(intent, vault)
                // Another operation may own the current batch slot. Its journal is never retired here.
                batch.read(intent.targetId)?.takeIf { it.operationId == intent.operationId }?.let {
                    authorize(); batch.complete(intent.targetId, it.operationId)
                }
            }
        }
    }
}
