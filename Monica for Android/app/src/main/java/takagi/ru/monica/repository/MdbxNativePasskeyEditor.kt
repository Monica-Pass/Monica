package takagi.ru.monica.repository

import takagi.ru.monica.passkey.PasskeyBlobMaterial

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import takagi.ru.monica.data.*
import takagi.ru.monica.passkey.PasskeyPrivateKeyStore
import takagi.ru.monica.passkey.PasskeyPrivateKeySupport
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*
import java.util.UUID

internal class MdbxNativePasskeyEditor(private val context: Context, private val db: PasswordDatabase,
    private val security: SecurityManager) {
    private val sessions = Mdbx2VaultSessionExecutor(context, db.localMdbxDatabaseDao(), security)
    private val journal = MdbxOperationJournal(context, security, "passkey")
    private fun active(request: (() -> Boolean)?): () -> Unit {
        val generation = SecurityManager.dataReadGeneration.value
        val lock = SessionManager.lockGeneration.value
        val foreground = Mdbx2NativeReadSessions.foregroundGeneration
        return {
            check(generation == SecurityManager.dataReadGeneration.value && lock == SessionManager.lockGeneration.value &&
                (request?.invoke() ?: (SessionManager.isUnlocked.value && Mdbx2NativeReadSessions.isForeground &&
                    foreground == Mdbx2NativeReadSessions.foregroundGeneration))) { "MDBX credential request expired" }
        }.also { it() }
    }
    private fun key(value: String): String = PasskeyPrivateKeyStore.resolve(security, value).orEmpty().also {
        check(value.isEmpty() || it.isNotEmpty()) { "MDBX Passkey key is unavailable" }
    }
    private fun id(vault: MdbxVault, row: PasskeyEntry): String =
        MdbxNativeReference.decode(row.mdbxNativeRef)?.objectId ?: mdbx2PhysicalEntryId(vault.info().vaultId, "passkey:${row.credentialId}")
    private fun read(vault: MdbxVault, id: String): Pair<MdbxObjectSummary, JsonObject> {
        val summary = requireNotNull(vault.getObjectSummary(id))
        require(!summary.deleted && summary.objectTypeId == "passkey" && summary.payloadSchemaVersion == 1u) { "MDBX Passkey is unavailable or read-only" }
        val record = vault.revealObjectWithLimits(id, MdbxObjectDisclosureLimits(1024uL * 1024uL)).`object`
            ?: error("MDBX Passkey disclosure was not authorized")
        check(record.objectId == id && record.collectionId == summary.collectionId && record.objectTypeId == summary.objectTypeId &&
            record.payloadSchemaVersion == summary.payloadSchemaVersion && record.title == summary.title && !record.deleted)
        return summary to Json.parseToJsonElement(record.payloadJson).jsonObject
    }
    private suspend fun decode(vault: MdbxVault, databaseId: Long, objectId: String, base: PasskeyEntry?): PasskeyEntry {
        val (summary, source) = read(vault, objectId)
        val empty = PasskeyEntry(credentialId = "", rpId = "", rpName = "", userId = "", userName = "", userDisplayName = "",
            publicKey = "", privateKeyAlias = "", publicKeyAlgorithm = -7)
        val decoded = MdbxPasskeyPayload.decode(source, base ?: empty)
        val target = source["bound_password_entry_id"]?.jsonPrimitive?.contentOrNull
        val passwordId = target?.let { db.passwordEntryDao().getByMdbxDatabaseIdSync(databaseId).singleOrNull {
            MdbxNativeReference.decode(it.mdbxNativeRef)?.objectId == target || it.replicaGroupId == target || mdbxPasswordObjectId(it) == target
        }?.id }
        return PasskeyPrivateKeyStore.protectPasskey(context, decoded.copy(mdbxDatabaseId = databaseId,
            mdbxFolderId = summary.collectionId, mdbxNativeRef = MdbxNativeReference.from(databaseId, vault.info().vaultId, summary).encode(),
            boundPasswordId = passwordId, keepassDatabaseId = null, bitwardenVaultId = null))
    }
    suspend fun load(row: PasskeyEntry, request: (() -> Boolean)? = null): PasskeyEntry =
        journal.withLock(requireNotNull(row.mdbxDatabaseId)) { loadLocked(row, request) }
    private suspend fun loadLocked(row: PasskeyEntry, request: (() -> Boolean)?): PasskeyEntry = withContext(Dispatchers.IO) {
        val check = active(request); val databaseId = requireNotNull(row.mdbxDatabaseId)
        sessions.withMutatingVault(databaseId) { source, vault ->
            check(); requireMdbxAppReplicaAllowed(source)
            journal.readForWrite(databaseId)?.let { pending ->
                check(pending.source == MdbxOperationJournal.source(source) && pending.vaultId == vault.info().vaultId)
                if (vault.getOperationReceipt(pending.operationId) != null) {
                    project(source, vault, pending.targets, check)
                    check(); journal.complete(databaseId, pending.operationId)
                }
            }
            val revision = vault.getVaultRevision()
            val result = decode(vault, databaseId, id(vault, row), row)
            check(revision == vault.getVaultRevision()); check()
            db.withTransaction { check(); db.passkeyDao().update(result); check() }
            check(); result
        }
    }
    internal suspend fun projectTransferred(source: LocalMdbxDatabase, vault: MdbxVault, ids: List<String>,
        authorize: () -> Unit): List<PasskeyEntry> = project(source, vault,
        ids.map { MdbxOperationJournal.Target("passkey", 0, it) }, authorize)

    private suspend fun project(source: LocalMdbxDatabase, vault: MdbxVault, targets: List<MdbxOperationJournal.Target>,
        check: () -> Unit): List<PasskeyEntry> {
        val revision = vault.getVaultRevision()
        val known = db.passkeyDao().getByMdbxDatabaseId(source.id)
        val removed = mutableListOf<Long>()
        val archived = mutableListOf<Pair<Long, String>>()
        val purged = mutableListOf<PasskeyEntry>()
        val restored = mutableListOf<PasskeyEntry>()
        val rows = targets.mapNotNull { target ->
            val matching = known.filter { it.id == target.roomId && target.roomId != 0L ||
                MdbxNativeReference.decode(it.mdbxNativeRef)?.objectId == target.objectId }
            require(matching.size <= 1) { "Ambiguous MDBX Passkey projection" }
            val summary = requireNotNull(vault.getObjectSummary(target.objectId))
            val trash = db.passkeyDao().trashedById(target.roomId)
            if (trash != null) {
                val reference = checkNotNull(MdbxNativeReference.decode(trash.mdbxNativeRef))
                check(reference.databaseId == source.id && reference.vaultId == revision.vaultId &&
                    reference.objectId == target.objectId && summary.objectTypeId == "passkey")
            }
            when {
                target.kind == "passkey-purge" -> {
                    check(summary.deleted && matching.isEmpty())
                    if (trash != null) purged += trash
                    null
                }
                summary.deleted -> {
                    check(target.kind != "passkey-restore")
                    matching.singleOrNull()?.let {
                        if (target.kind == "passkey-trash") {
                            archived += it.id to MdbxNativeReference.from(source.id, revision.vaultId, summary).encode()
                        } else removed += it.id
                    }
                    null
                }
                else -> {
                    check(target.kind != "passkey-trash")
                    if (trash != null) {
                        check(target.kind == "passkey-restore" && matching.isEmpty())
                        restored += trash
                    }
                    decode(vault, source.id, target.objectId, matching.singleOrNull() ?: trash?.copy(trashedAt = null))
                }
            }
        }
        check(revision == vault.getVaultRevision()); check()
        return db.withTransaction {
            check()
            // Keep protected/hardware key material: tombstones/history can still refer to it.
            val dao = db.passkeyDao()
            archived.forEach { (id, ref) -> check(dao.archiveNative(id, source.id, System.currentTimeMillis(), ref) == 1) }
            purged.forEach { check(dao.purge(it.id, checkNotNull(it.trashedAt)) == 1) }
            restored.forEach { check(dao.restore(it.id, checkNotNull(it.trashedAt)) == 1) }
            removed.forEach { dao.deleteByRecordId(it) }
            rows.map { row -> if (row.id == 0L) row.copy(id = db.passkeyDao().insertCopy(row))
                else row.also { db.passkeyDao().update(it) } }.also { check() }
        }
    }
    suspend fun save(rows: List<PasskeyEntry>, delete: Boolean = false, request: (() -> Boolean)? = null): List<PasskeyEntry> =
        journal.withLock(requireNotNull(rows.first().mdbxDatabaseId)) { saveLocked(rows, delete, request) }
    suspend fun archive(row: PasskeyEntry, generation: Long) = journal.withLock(checkNotNull(row.mdbxDatabaseId)) {
        checkTrashAccess(generation)
        check(db.passkeyDao().getPasskeyByRecordId(row.id) == row)
        val current = loadLocked(row, null)
        val previous = checkNotNull(MdbxNativeReference.decode(row.mdbxNativeRef))
        check(previous.sameRevision(checkNotNull(MdbxNativeReference.decode(current.mdbxNativeRef))))
        check(current.credentialId == row.credentialId && current.rpId == row.rpId)
        checkTrashAccess(generation)
        saveLocked(listOf(current), true, null, "passkey-trash")
    }

    suspend fun changeTrash(row: PasskeyEntry, purge: Boolean, generation: Long) =
        journal.withLock(checkNotNull(row.mdbxDatabaseId)) {
            checkTrashAccess(generation)
            check(row.trashedAt != null && db.passkeyDao().trashedById(row.id) == row)
            saveLocked(listOf(row), false, null, if (purge) "passkey-purge" else "passkey-restore")
        }

    private suspend fun saveLocked(rows: List<PasskeyEntry>, delete: Boolean, request: (() -> Boolean)?,
        action: String = "passkey"): List<PasskeyEntry> = withContext(Dispatchers.IO) {
        require(rows.isNotEmpty() && rows.size <= 256)
        val databaseId = requireNotNull(rows.first().mdbxDatabaseId)
        require(rows.all { it.mdbxDatabaseId == databaseId && it.keepassDatabaseId == null && it.bitwardenVaultId == null })
        val check = active(request); val coroutine = currentCoroutineContext()
        var completed: String? = null
        var recoveredDifferentRequest = false
        val saved = sessions.withMutatingVault(databaseId) { source, vault ->
            check(); coroutine.ensureActive(); requireMdbxAppReplicaAllowed(source)
            val revision = vault.getVaultRevision(); val vaultId = revision.vaultId
            val sourceId = MdbxOperationJournal.source(source)
            val requestHash = MdbxOperationJournal.digest(JsonArray(rows.map { row -> buildJsonObject {
                if (action != "passkey") put("action", action)
                put("id", row.id); put("ref", row.mdbxNativeRef); put("delete", delete); put("folder", row.mdbxFolderId)
                put("binding", row.boundPasswordId); put("payload", MdbxPasskeyPayload.known(row, ::key))
            } }).toString())
            val pending = journal.readForWrite(databaseId)
            if (pending != null) {
                check(pending.source == sourceId && pending.vaultId == vaultId) { "MDBX source changed; preserve pending credential operation" }
                if (vault.getOperationReceipt(pending.operationId) != null) {
                    val result = project(source, vault, pending.targets, check)
                    recoveredDifferentRequest = pending.requestHash != requestHash
                    completed = pending.operationId
                    return@withMutatingVault result
                }
                check(pending.requestHash == requestHash && pending.revisionHash == revisionHash(revision)) { "MDBX credential operation outcome is unresolved" }
            }
            val root = Mdbx2VaultSessionExecutor.rootProjectId(vaultId)
            val commands = mutableListOf<MdbxWriteCommand>()
            val newCredentials = mutableSetOf<String>()
            val targets = rows.mapIndexed { index, row ->
                val ref = MdbxNativeReference.decode(row.mdbxNativeRef)
                require(row.id == 0L || ref != null) { "Reload MDBX Passkey before editing" }
                val objectId = ref?.objectId ?: pending?.targets?.get(index)?.objectId ?: UUID.randomUUID().toString()
                if (action == "passkey-restore" || action == "passkey-purge") {
                    val deleted = checkNotNull(vault.getObjectSummary(objectId))
                    check(deleted.deleted && deleted.objectTypeId == "passkey" && deleted.payloadSchemaVersion == 1u)
                    check(checkNotNull(ref).sameRevision(MdbxNativeReference.from(databaseId, vaultId, deleted)))
                    check(db.passkeyDao().trashedById(row.id) == row)
                    commands += MdbxWriteCommand.RestoreEntry(objectId, deleted.collectionId)
                    if (action == "passkey-purge") {
                        // Refuse destructive cleanup of a richer native object.
                        check(vault.listAttachments(deleted.collectionId, objectId).none { !it.deleted })
                        check(vault.listObjectRelationsFrom(objectId, null).none { !it.deleted })
                        check(vault.listObjectLabelAssignments(objectId).none { !it.deleted })
                        val empty = buildJsonObject {
                            put("kind", "passkey"); put("deleted_at", 0); put("monica_entry_id", objectId)
                            put("credential_id", row.credentialId); put("rp_id", row.rpId)
                        }
                        commands += MdbxWriteCommand.UpdateEntry(objectId, deleted.collectionId, "passkey", deleted.title, empty.toString())
                        commands += MdbxWriteCommand.DeleteEntry(objectId, deleted.collectionId)
                    } else {
                        fun normalized(value: String) = takagi.ru.monica.passkey.PasskeyCredentialIdCodec.normalize(value) ?: value
                        readMdbxNativeBrowser(vault).objects.values.filter { it.type == "passkey" && it.id != objectId }.forEach {
                            val payload = read(vault, it.id).second
                            check(normalized(payload.getValue("credential_id").jsonPrimitive.content) != normalized(row.credentialId))
                        }
                    }
                    return@mapIndexed MdbxOperationJournal.Target(action, row.id, objectId)
                }
                val old = ref?.let { read(vault, objectId) }
                if (ref == null) {
                    fun normalized(value: String) = takagi.ru.monica.passkey.PasskeyCredentialIdCodec.normalize(value) ?: value
                    val credential = normalized(row.credentialId)
                    require(newCredentials.add(credential)) { "Duplicate Passkey in this operation" }
                    readMdbxNativeBrowser(vault).objects.values.filter { it.type == "passkey" }.forEach { existing ->
                        val payload = read(vault, existing.id).second
                        require(normalized(payload["credential_id"]?.jsonPrimitive?.content.orEmpty()) != credential) {
                            "Target already contains this Passkey"
                        }
                    }
                }
                old?.let { ref.requireCurrent(databaseId, vaultId, it.first) }
                if (delete) {
                    require(old != null)
                    commands += MdbxWriteCommand.DeleteEntry(objectId, old.first.collectionId)
                } else {
                    val baseline = old?.let { decode(vault, databaseId, objectId, row) }
                    if (baseline == null) require(PasskeyPrivateKeySupport.exportPkcs8Base64(PasskeyBlobMaterial.signingKey(key(row.privateKeyAlias))) != null) {
                        "MDBX Passkey requires portable private-key material"
                    }
                    val folder = row.mdbxFolderId?.takeUnless { it.isBlank() || it == "root" } ?: root
                    if (folder == root && vault.getCollectionSummary(folder) == null) {
                        if (commands.none { it is MdbxWriteCommand.CreateProject }) commands += MdbxWriteCommand.CreateProject(root, Mdbx2VaultSessionExecutor.ROOT_PROJECT_TITLE)
                    } else check(vault.getCollectionSummary(folder)?.deleted == false)
                    val bindingChanged = baseline?.boundPasswordId != row.boundPasswordId
                    val target = row.boundPasswordId?.takeIf { baseline == null || bindingChanged }?.let { localId ->
                        val password = requireNotNull(db.passwordEntryDao().getPasswordEntryById(localId))
                        require(password.mdbxDatabaseId == databaseId && !password.isDeleted)
                        (MdbxNativeReference.decode(password.mdbxNativeRef)?.objectId ?: mdbx2PhysicalEntryId(vaultId, mdbxPasswordObjectId(password))).also {
                            val metadata = requireNotNull(vault.getObjectSummary(it)); require(!metadata.deleted && metadata.objectTypeId == "login")
                        }
                    }
                    val payload = MdbxPasskeyPayload.encode(old?.second, baseline, row, ::key, target, bindingChanged)
                    require(payload.toByteArray(Charsets.UTF_8).size <= 1024 * 1024)
                    val title = if (baseline == null || row.rpName != baseline.rpName) row.rpName.ifBlank { row.rpId } else old!!.first.title
                    if (old == null) commands += MdbxWriteCommand.CreateEntry(objectId, folder, "passkey", title, payload)
                    else {
                        if (old.first.collectionId != folder) commands += MdbxWriteCommand.MoveEntry(objectId, old.first.collectionId, folder)
                        if (title != old.first.title || old.second != Json.parseToJsonElement(payload))
                            commands += MdbxWriteCommand.UpdateEntry(objectId, folder, "passkey", title, payload)
                    }
                }
                MdbxOperationJournal.Target(action, row.id, objectId)
            }
            require(targets.map { it.objectId }.distinct().size == targets.size)
            check(vault.getVaultRevision() == revision); check(); coroutine.ensureActive()
            if (commands.isNotEmpty()) {
                val commandHash = MdbxOperationJournal.digest(commands.joinToString("\n"))
                val operation = pending ?: MdbxOperationJournal.Pending(sourceId, vaultId, requestHash, UUID.randomUUID().toString(), targets,
                    revisionHash(revision), commandHash)
                check(operation.targets == targets && operation.commandsHash == commandHash)
                if (pending == null) journal.writePrepared(databaseId, operation)
                journal.commit(databaseId, operation, pending == null, { check(); coroutine.ensureActive() }) {
                    vault.commitNativeOperation(revision, "monica-passkey-edit", commands, operationId = operation.operationId)
                }
                check(); coroutine.ensureActive()
                project(source, vault, targets, check).also { completed = operation.operationId }
            } else project(source, vault, targets, check)
        }
        val refreshed = completed?.let { operationId -> journal.finish(sessions, databaseId, operationId, check) { source, vault, pending ->
            project(source, vault, pending.targets, check)
        } } ?: saved
        check(!recoveredDifferentRequest) { "Previous MDBX save recovered; reopen the editor" }
        refreshed
    }
    private fun revisionHash(revision: MdbxVaultRevision) = MdbxOperationJournal.digest(
        Json.encodeToString(listOf(revision.vaultId) + revision.branches.sortedBy { it.branchId }.flatMap { listOf(it.branchId, it.headCommitId) }))
}
