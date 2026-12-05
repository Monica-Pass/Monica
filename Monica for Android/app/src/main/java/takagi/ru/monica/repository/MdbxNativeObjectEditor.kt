package takagi.ru.monica.repository

import android.content.Context
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.*
import takagi.ru.monica.data.NativeApiTokenAssets
import takagi.ru.monica.data.NativeApiTokenUpload
import takagi.ru.monica.security.SecurityManager
import java.util.UUID

/** The generic editor shares durable identity, authorization and transport recovery with typed editors. */
internal class MdbxNativeObjectEditor(context: Context, security: SecurityManager,
    private val sessions: Mdbx2VaultSessionExecutor) {
    private val journal = MdbxOperationJournal(context, security, "native-editor")

    suspend fun save(databaseId: Long, original: MdbxNativeObjectDetail?, title: String, type: String,
        payload: String, uploads: List<NativeApiTokenUpload>, removed: Set<String>, folder: String?): String {
        val session = sessions.userWriteAuthorization(databaseId)
        return journal.withLock(databaseId) {
            val request = currentCoroutineContext()
            fun authorize() { request.ensureActive(); session() }
            val expectedSource = sessions.withNativeReadVault(databaseId) { source, vault ->
                authorize(); MdbxOperationJournal.source(source) to vault.info().vaultId
            }
            val buffers = mutableListOf<ByteArray>()
            try {
                require(uploads.size <= 16)
                var remaining = 16L * 1024 * 1024
                val prepared = uploads.map { upload ->
                    authorize()
                    val bytes = upload.open().use { NativeApiTokenAssets.readBounded(it, remaining) }
                    buffers += bytes; remaining -= bytes.size; authorize()
                    NativeApiTokenAssets.validate(bytes, upload.expectedSize, upload.expectedSha256)
                    NativeApiTokenUpload(upload.fileName, upload.mimeType, bytes.size.toLong(), NativeApiTokenAssets.digest(bytes)) {
                        authorize(); bytes.inputStream()
                    }
                }
                val hash = MdbxOperationJournal.digest(buildJsonObject {
                    put("object", original?.summary?.id); put("baseline", original?.summary?.revision)
                    put("title", title); put("type", type); put("payload", Json.parseToJsonElement(payload)); put("folder", folder)
                    put("removed", JsonArray(removed.sorted().map(::JsonPrimitive)))
                    put("uploads", JsonArray(prepared.map { buildJsonObject {
                        put("name", it.fileName); put("mime", it.mimeType); put("size", it.expectedSize); put("hash", it.expectedSha256)
                    } }))
                }.toString())
                var completed: String? = null
                var different = false
                val id = sessions.withMutatingVault(databaseId) { source, vault ->
                    authorize()
                    val revision = vault.getVaultRevision()
                    val fingerprint = MdbxOperationJournal.source(source)
                    check(expectedSource == (fingerprint to revision.vaultId)) { "MDBX source changed while preparing attachments" }
                    val previous = journal.readForWrite(databaseId)
                    if (previous != null) {
                        check(previous.source == fingerprint && previous.vaultId == revision.vaultId) { "MDBX source changed; recovery retained" }
                        if (vault.getOperationReceipt(previous.operationId) != null) {
                            completed = previous.operationId; different = previous.requestHash != hash
                            return@withMutatingVault previous.targets.single().objectId
                        }
                        check(previous.requestHash == hash && previous.revisionHash == MdbxOperationJournal.digest(revision.toString())) {
                            "MDBX save is unresolved; recover its original source first"
                        }
                    }
                    val operationId = previous?.operationId ?: UUID.randomUUID().toString()
                    val objectId = original?.summary?.id ?: previous?.targets?.single()?.objectId ?: UUID.randomUUID().toString()
                    saveMdbxNativeObject(vault, original, title, type, payload, prepared, removed, folder,
                        objectId, operationId, ::authorize) { expected, commands, assets, target ->
                        val pending = previous ?: MdbxOperationJournal.Pending(fingerprint, revision.vaultId, hash,
                            operationId, listOf(MdbxOperationJournal.Target("native-editor", 0, target)),
                            MdbxOperationJournal.digest(expected.toString()), hash)
                        if (previous == null) journal.writePrepared(databaseId, pending)
                        journal.commit(databaseId, pending, previous == null, ::authorize) {
                            vault.commitNativeOperation(expected, "monica-native-edit", commands, assets, operationId,
                                mdbxExternalWriteLimits(16uL*1024uL*1024uL),externalContent=true)
                        }
                        completed = operationId
                    }
                }
                completed?.let { operationId -> journal.finish(sessions, databaseId, operationId, ::authorize) { _, vault, pending ->
                    // Disclosure after the external merge confirms the final object, without a full list scan.
                    readMdbxNativeObject(vault, pending.targets.single().objectId)
                } }
                authorize()
                check(!different) { "Previous MDBX save recovered; reopen the editor" }
                id
            } finally { buffers.forEach { it.fill(0) } }
        }
    }
}
