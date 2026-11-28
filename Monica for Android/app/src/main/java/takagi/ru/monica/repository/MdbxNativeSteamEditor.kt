package takagi.ru.monica.repository

import android.content.Context
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import takagi.ru.monica.security.SecurityManager
import uniffi.mdbx_ffi.*
import java.util.UUID

/** Steam forms retain their original native revision, including across token refresh requests. */
internal class MdbxNativeSteamEditor(context: Context, private val sessions: Mdbx2VaultSessionExecutor,
    security: SecurityManager) {
    private val journal = MdbxOperationJournal(context, security, "steam")

    suspend fun save(databaseId: Long, entryId: String, original: MdbxStoredVaultEntry?, title: String,
        payload: String, folderId: String?): String = journal.withLock(databaseId) {
        val session = mdbxAttachmentAuthorization()
        val request = currentCoroutineContext()
        fun authorize() { request.ensureActive(); session() }
        val reference = original?.let { requireNotNull(MdbxNativeReference.decode(it.nativeRef)) }
        require(reference == null || (reference.databaseId == databaseId && reference.schema == 1))
        val hash = MdbxOperationJournal.digest(Json.encodeToString(listOf(entryId, reference?.revision.orEmpty(),
            title, payload, folderId.orEmpty())))
        sessions.flushExternalWorkingCopy(databaseId, onlyIfPending = true)
        sessions.withMutatingVault(databaseId) { database, vault ->
            authorize(); requireMdbxAppReplicaAllowed(database)
            val revision = vault.getVaultRevision()
            val source = MdbxOperationJournal.source(database)
            var previous = journal.readForWrite(databaseId)
            previous?.let { pending ->
                check(pending.source == source && pending.vaultId == revision.vaultId) { "MDBX Steam source changed; preserve recovery materials" }
                if (vault.getOperationReceipt(pending.operationId) != null) {
                    if (pending.requestHash == hash) return@withMutatingVault
                    journal.complete(databaseId, pending.operationId); previous = null
                } else check(pending.requestHash == hash && pending.revisionHash == MdbxOperationJournal.digest(revision.toString())) {
                    "A previous Steam write is unresolved; retry it first"
                }
            }
            val id = reference?.objectId ?: mdbx2PhysicalEntryId(revision.vaultId, entryId)
            val target = folderId ?: Mdbx2VaultSessionExecutor.rootProjectId(revision.vaultId)
            val createRoot = folderId == null && vault.getCollectionSummary(target) == null
            check(createRoot || vault.getCollectionSummary(target)?.deleted == false)
            val current = vault.getObjectSummary(id)
            if (original == null) check(current == null) { "A Steam account with this identity already exists; reopen it before editing" }
            else {
                requireNotNull(reference).requireCurrent(databaseId, revision.vaultId, requireNotNull(current))
                check(!current.deleted && current.objectTypeId == "steam-mafile")
                val record = requireNotNull(vault.revealObjectWithLimits(id, MdbxObjectDisclosureLimits(4uL * 1024uL * 1024uL)).`object`)
                check(record.payloadJson == original.payloadJson && record.title == original.title)
            }
            val decoded = Json.parseToJsonElement(payload).jsonObject
            val stored = if ("mdbx_folder_id" in decoded) JsonObject(decoded + ("mdbx_folder_id" to
                (folderId?.let(::JsonPrimitive) ?: JsonNull))).toString() else payload
            val commands = buildList {
                if (createRoot) add(MdbxWriteCommand.CreateProject(target, Mdbx2VaultSessionExecutor.ROOT_PROJECT_TITLE))
                if (current == null) add(MdbxWriteCommand.CreateEntry(id, target, "steam-mafile", title, stored))
                else {
                    if (current.collectionId != target) add(MdbxWriteCommand.MoveEntry(id, current.collectionId, target))
                    if (title != original!!.title || Json.parseToJsonElement(stored) != Json.parseToJsonElement(original.payloadJson))
                        add(MdbxWriteCommand.UpdateEntry(id, target, "steam-mafile", title, stored))
                }
            }
            if (commands.isNotEmpty()) {
                val pending = previous ?: MdbxOperationJournal.Pending(source, revision.vaultId, hash, UUID.randomUUID().toString(),
                    listOf(MdbxOperationJournal.Target("steam", 0, id)), MdbxOperationJournal.digest(revision.toString()), hash)
                if (previous == null) journal.writePrepared(databaseId, pending)
                journal.commit(databaseId, pending, previous == null, ::authorize) {
                    vault.commitNativeOperation(revision, "monica-save-steam", commands, operationId = pending.operationId)
                }
            }
            authorize()
        }
        sessions.flushExternalWorkingCopy(databaseId, onlyIfPending = true)
        authorize()
        entryId
    }
}
