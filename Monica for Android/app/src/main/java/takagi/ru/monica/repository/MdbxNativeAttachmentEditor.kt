package takagi.ru.monica.repository

import android.content.Context
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import takagi.ru.monica.attachments.model.Attachment
import takagi.ru.monica.data.LocalMdbxDatabaseDao
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*
import java.util.UUID

/** Attachment uploads are creates, not permission to overwrite an existing native asset. */
internal class MdbxNativeAttachmentEditor(context: Context, dao: LocalMdbxDatabaseDao, security: SecurityManager) {
    private val sessions = Mdbx2VaultSessionExecutor(context, dao, security)
    private val journal = MdbxOperationJournal(context, security, "attachment")

    suspend fun mutate(databaseId: Long, parentId: String, attachment: Attachment,
        attachmentId: (String) -> String, content: ByteArray?) = journal.withLock(databaseId) {
        val generation = SecurityManager.dataReadGeneration.value
        val lock = SessionManager.lockGeneration.value
        val foreground = Mdbx2NativeReadSessions.foregroundGeneration
        val request = currentCoroutineContext()
        fun active() {
            request.ensureActive()
            check(SessionManager.isUnlocked.value && Mdbx2NativeReadSessions.isForeground &&
                generation == SecurityManager.dataReadGeneration.value && lock == SessionManager.lockGeneration.value &&
                foreground == Mdbx2NativeReadSessions.foregroundGeneration) { "MDBX attachment session expired" }
        }
        active()
        var completed: String? = null
        sessions.withMutatingVault(databaseId) { source, vault ->
            active(); requireMdbxAppReplicaAllowed(source)
            val revision = vault.getVaultRevision()
            val sourceId = MdbxOperationJournal.source(source)
            val id = attachmentId(revision.vaultId)
            val parent = mdbx2PhysicalEntryId(revision.vaultId, parentId)
            val hash = MdbxOperationJournal.digest(Json.encodeToString(listOf(parent, id,
                if (content == null) "delete" else "upload", attachment.fileName, attachment.mimeType,
                attachment.sha256Hex, attachment.sizeBytes.toString())))
            val previous = journal.readForWrite(databaseId)
            if (previous != null) {
                check(previous.source == sourceId && previous.vaultId == revision.vaultId) {
                    "MDBX attachment source changed; preserve recovery materials"
                }
                if (vault.getOperationReceipt(previous.operationId) != null) {
                    if (previous.requestHash == hash && (attachment.mdbxOperationId == null || attachment.mdbxOperationId == previous.operationId)) {
                        completed = previous.operationId
                        return@withMutatingVault
                    }
                    journal.complete(databaseId, previous.operationId)
                } else check(previous.requestHash == hash) { "Another MDBX attachment operation is unresolved" }
            }
            // A durable Room intent survives projection failure and process death. Even if
            // another action consumed the journal, its native receipt prevents reapplication.
            attachment.mdbxOperationId?.let { operationId ->
                if (vault.getOperationReceipt(operationId) != null) return@withMutatingVault
            }
            val owner = requireNotNull(vault.getObjectSummary(parent)) { "MDBX attachment owner is unavailable" }
            require(owner.payloadSchemaVersion == 1u && !owner.deleted) { "MDBX attachment owner is read-only" }
            val existing = vault.getAttachment(id)
            val commands = if (content == null) {
                if (existing == null || existing.deleted) emptyList() else {
                    check(existing.entryId == parent && existing.fileName == attachment.fileName &&
                        existing.contentHash == attachment.sha256Hex && existing.originalSize.toLong() == attachment.sizeBytes) {
                        "MDBX attachment changed; reload before deleting"
                    }
                    listOf(MdbxAttachmentBatchCommand.Delete(id))
                }
            } else {
                if (existing == null) {
                    check(attachment.mdbxAttachmentId == null || attachment.mdbxPendingAction == "upload") {
                        "Native attachment is missing; reload instead of recreating it"
                    }
                    listOf(MdbxAttachmentBatchCommand.Create(id, owner.collectionId, parent, attachment.fileName,
                        attachment.mimeType.ifBlank { "application/octet-stream" }, content))
                } else {
                    check(!existing.deleted && existing.entryId == parent && existing.fileName == attachment.fileName &&
                        existing.mediaType.orEmpty() == attachment.mimeType && existing.contentHash == attachment.sha256Hex &&
                        existing.originalSize.toLong() == attachment.sizeBytes) {
                        "Native attachment differs; refresh its projection instead of overwriting it"
                    }
                    emptyList()
                }
            }
            active(); check(vault.getVaultRevision() == revision)
            if (commands.isNotEmpty()) {
                val revisionHash = MdbxOperationJournal.digest(Json.encodeToString(listOf(revision.vaultId) +
                    revision.branches.sortedBy { it.branchId }.flatMap { listOf(it.branchId, it.headCommitId) }))
                val pending = journal.readForWrite(databaseId) ?: MdbxOperationJournal.Pending(sourceId, revision.vaultId,
                    hash, attachment.mdbxOperationId ?: UUID.randomUUID().toString(),
                    listOf(MdbxOperationJournal.Target("attachment", attachment.id, id)), revisionHash, hash)
                check(pending.requestHash == hash && pending.revisionHash == revisionHash)
                val fresh = journal.readForWrite(databaseId) == null
                if (fresh) journal.writePrepared(databaseId, pending)
                journal.commit(databaseId, pending, fresh, ::active) {
                    vault.commitNativeOperation(revision, "monica-attachment-${if (content == null) "delete" else "upload"}",
                        emptyList(), commands, pending.operationId, mdbxExternalWriteLimits(), externalContent=true)
                }
                active(); completed = pending.operationId
            }
        }
        // Do not clear until the executor also completed external publication.
        completed?.let { journal.finish(sessions, databaseId, it, ::active) { _, _, _ -> Unit } }
    }
}

internal fun mdbxAttachmentAuthorization(): () -> Unit {
    val data = SecurityManager.dataReadGeneration.value
    val lock = SessionManager.lockGeneration.value
    val foreground = Mdbx2NativeReadSessions.foregroundGeneration
    return {
        check(SessionManager.isUnlocked.value && Mdbx2NativeReadSessions.isForeground &&
            data == SecurityManager.dataReadGeneration.value && lock == SessionManager.lockGeneration.value &&
            foreground == Mdbx2NativeReadSessions.foregroundGeneration) { "MDBX attachment session expired" }
    }.also { it() }
}
