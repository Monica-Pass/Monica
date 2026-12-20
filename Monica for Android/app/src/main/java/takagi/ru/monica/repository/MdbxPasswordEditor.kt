package takagi.ru.monica.repository

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import takagi.ru.monica.data.*
import takagi.ru.monica.data.model.DeferredEmbeddedContentSave
import takagi.ru.monica.data.model.EmbeddedWalletContent
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** A screen-owned native baseline. Room is updated only as a projection of a native read/commit. */
internal class MdbxPasswordEditor(context: Context, private val db: PasswordDatabase,
    private val security: SecurityManager,
    private val readObject: (MdbxVault, String) -> MdbxNativeObjectDetail = ::readMdbxNativeObject) {
    private val sessions = Mdbx2VaultSessionExecutor(context, db.localMdbxDatabaseDao(), security, Mdbx2ExternalStorage(context))
    private val journal = MdbxOperationJournal(context, security, "password")
    private val mutex = Mutex()
    private val stateLock = Any()
    private data class Baseline(val entry: PasswordEntry, val detail: MdbxNativeObjectDetail,
        val vaultId: String, val branches: List<MdbxBranchInfo>, val source: LocalMdbxDatabase)
    private val baselines = ConcurrentHashMap<Long, Baseline>()
    @Volatile private var epoch = 0L
    @Volatile private var active = false
    private var generation = -1L
    private var foregroundGeneration = -1L
    private var lockGeneration = -1L
    @Volatile private var requestAuthorized: (() -> Boolean)? = null
    private data class Projection(val databaseId: Long, val saved: List<Pair<PasswordEntry, MdbxNativeObjectDetail>>,
        val removed: List<Long>, val vaultId: String, val branches: List<MdbxBranchInfo>, val source: LocalMdbxDatabase)
    val isOpen: Boolean get() = active
    private var revocation: AutoCloseable? = null
    private fun revoke() = synchronized(stateLock) {
        active = false; epoch++; baselines.clear(); requestAuthorized = null
    }

    // Autofill owns an authenticated request, not the main application's unlock state.
    // Its caller must recheck that request and foreground lifecycle on every use.
    fun begin(isRequestAuthorized: (() -> Boolean)? = null): AutoCloseable = synchronized(stateLock) {
        revocation?.close()
        val token = ++epoch
        baselines.clear()
        generation = SecurityManager.dataReadGeneration.value
        foregroundGeneration = Mdbx2NativeReadSessions.foregroundGeneration
        lockGeneration = SessionManager.lockGeneration.value
        requestAuthorized = isRequestAuthorized
        active = true
        val listener = Mdbx2NativeReadSessions.onRevoke(::revoke)
        revocation = listener
        AutoCloseable { listener.close(); synchronized(stateLock) { if (epoch == token) revoke() } }
    }
    private fun checkSession(token: Long) {
        val authorized = requestAuthorized?.invoke() ?: (
            foregroundGeneration == Mdbx2NativeReadSessions.foregroundGeneration &&
                SessionManager.isUnlocked.value && Mdbx2NativeReadSessions.isForeground)
        check(active && epoch == token && generation == SecurityManager.dataReadGeneration.value &&
            lockGeneration == SessionManager.lockGeneration.value && authorized) { "MDBX editor session expired" }
    }
    private inline fun <T> publishState(token: Long, block: () -> T): T = synchronized(stateLock) {
        checkSession(token)
        block()
    }
    fun entry(id: Long): PasswordEntry? = baselines[id]?.let { checkSession(epoch); it.entry }
    fun entries(): List<PasswordEntry> = if (baselines.isEmpty()) emptyList() else {
        checkSession(epoch); baselines.values.map { it.entry }
    }
    fun fields(id: Long): List<CustomField>? = baselines[id]?.let { checkSession(epoch); MdbxPasswordEditorPayload.fields(it.detail, id) }
    private fun decrypt(value: String): String = security.decryptDataIfMonicaCiphertext(value)
    private fun PasswordEntry.identity() = MdbxPasswordIdentity(id, replicaGroupId, mdbxNativeRef)

    private fun frontier(branches: List<MdbxBranchInfo>) = branches.associate { it.branchId to it.headCommitId }
    private fun sameSource(a: LocalMdbxDatabase, b: LocalMdbxDatabase): Boolean =
        a.id == b.id && a.filePath == b.filePath && a.workingCopyPath == b.workingCopyPath &&
            a.encryptedPassword == b.encryptedPassword && a.unlockMethod == b.unlockMethod &&
            a.keyFileUri == b.keyFileUri && a.keyFileFingerprint == b.keyFileFingerprint && a.engineType == b.engineType &&
            a.sourceType == b.sourceType && a.sourceId == b.sourceId && a.externalTreeUri == b.externalTreeUri

    /** Explicit ID actions may refresh a tombstone, but cannot reveal or rebuild its payload. */
    suspend fun loadForAction(owner: PasswordEntry): PasswordEntry {
        val deleted = sessions.withVault(requireNotNull(owner.mdbxDatabaseId)) { source, vault ->
            checkSession(epoch); requireMdbxAppReplicaAllowed(source)
            val objectId = physicalId(vault, vault.info().vaultId, owner.identity())
            val summary = requireNotNull(vault.getObjectSummary(objectId))
            require(summary.objectTypeId == "login" && summary.payloadSchemaVersion == 1u)
            if (summary.deleted) owner.copy(title = summary.title, isDeleted = true,
                mdbxFolderId = summary.collectionId,
                mdbxNativeRef = MdbxNativeReference.from(source.id, vault.info().vaultId, summary).encode()) else null
        }
        return deleted ?: load(owner)
    }

    suspend fun setDeletedState(rows: List<PasswordEntry>): List<PasswordEntry> {
        require(rows.isNotEmpty() && rows.size <= 256)
        val databaseId = requireNotNull(rows.first().mdbxDatabaseId)
        require(rows.all { it.mdbxDatabaseId == databaseId })
        val token = epoch; checkSession(token)
        return journal.withLock(databaseId) { mutex.withLock {
            checkSession(token)
            val hash = MdbxOperationJournal.digest(JsonArray(rows.map { row -> buildJsonObject {
                put("ref", row.mdbxNativeRef); put("deleted", row.isDeleted)
            } }).toString())
            var completed: String? = null
            var different = false
            val result = sessions.withMutatingVault(databaseId) { source, vault ->
                checkSession(token); requireMdbxAppReplicaAllowed(source)
                val revision = vault.getVaultRevision()
                val sourceId = MdbxOperationJournal.source(source)
                val pending = journal.readForWrite(databaseId)
                if (pending != null) {
                    check(pending.source == sourceId && pending.vaultId == revision.vaultId)
                    if (vault.getOperationReceipt(pending.operationId) != null) {
                        completed = pending.operationId; different = pending.requestHash != hash
                        return@withMutatingVault publish(readCommitted(source, vault, pending.targets, token), token)
                    }
                    check(pending.requestHash == hash && pending.revisionHash == revisionHash(revision))
                }
                val commands = mutableListOf<MdbxWriteCommand>()
                val targets = rows.map { row ->
                    val ref = requireNotNull(MdbxNativeReference.decode(row.mdbxNativeRef)) { "Reload MDBX entry before editing" }
                    val summary = requireNotNull(vault.getObjectSummary(ref.objectId))
                    ref.requireCurrent(databaseId, revision.vaultId, summary)
                    require(summary.objectTypeId == "login")
                    if (summary.deleted != row.isDeleted) commands += if (row.isDeleted)
                        MdbxWriteCommand.DeleteEntry(ref.objectId, summary.collectionId)
                    else MdbxWriteCommand.RestoreEntry(ref.objectId, summary.collectionId)
                    MdbxOperationJournal.Target("password", row.id, ref.objectId)
                }
                require(targets.map { it.objectId }.distinct().size == targets.size)
                if (commands.isNotEmpty()) {
                    val commandHash = MdbxOperationJournal.digest(commands.joinToString("\n"))
                    val operation = pending ?: MdbxOperationJournal.Pending(sourceId, revision.vaultId, hash,
                        UUID.randomUUID().toString(), targets, revisionHash(revision), commandHash)
                    check(operation.targets == targets && operation.commandsHash == commandHash)
                    if (pending == null) journal.writePrepared(databaseId, operation)
                    val request = currentCoroutineContext()
                    journal.commit(databaseId, operation, pending == null, { request.ensureActive(); checkSession(token) }) {
                        vault.commitNativeOperation(revision, "monica-password-trash", commands, operationId = operation.operationId)
                    }
                    completed = operation.operationId
                }
                publish(readCommitted(source, vault, targets, token), token)
            }
            val refreshed = completed?.let { id -> journal.finish(sessions, databaseId, id, { checkSession(token) }) { source, vault, pending ->
                publish(readCommitted(source, vault, pending.targets, token), token)
            } } ?: result
            check(!different) { "Previous MDBX save recovered; reopen the editor" }
            refreshed
        } }
    }

    suspend fun load(owner: PasswordEntry): PasswordEntry = journal.withLock(requireNotNull(owner.mdbxDatabaseId)) { mutex.withLock {
        val token = epoch; checkSession(token)
        val databaseId = requireNotNull(owner.mdbxDatabaseId)
        if (journal.readForWrite(databaseId) != null) sessions.withMutatingVault(databaseId) { source, vault ->
            checkSession(token)
            journal.readForWrite(databaseId)?.let { operation ->
                require(operation.source == MdbxOperationJournal.source(source) && operation.vaultId == vault.info().vaultId)
                if (vault.getOperationReceipt(operation.operationId) != null) {
                    publish(readCommitted(source, vault, operation.targets, token), token)
                    checkSession(token); journal.complete(databaseId, operation.operationId)
                }
            }
        }
        val loaded = sessions.withNativeReadVault(databaseId) { source, vault ->
            checkSession(token)
            requireMdbxAppReplicaAllowed(source)
            val before = vault.listBranches()
            val groupRevision = vault.getVaultRevision()
            val indexEpoch = MdbxPasswordGroupIndex.epoch()
            val vaultId = groupRevision.vaultId
            val root = Mdbx2VaultSessionExecutor.rootProjectId(vaultId)
            val original = readObject(vault, physicalId(vault, vaultId, owner.identity()))
            val primary = MdbxPasswordEditorPayload.decode(original, owner, root, security::encryptData, ::decrypt)
            val group = primary.passwordGroupId
            val details = mutableListOf(original)
            if (!group.isNullOrBlank()) {
                val members = MdbxPasswordGroupIndex.members(source, groupRevision, group)
                val candidates = members ?: run {
                    val relations = mutableListOf<MdbxPasswordGroupIndex.Relation>()
                    val matching = linkedSetOf<String>()
                    for (summary in readMdbxNativeBrowser(vault).objects.values) {
                        if (summary.type != "login") continue
                        currentCoroutineContext().ensureActive()
                        checkSession(token)
                        val value = if (summary.id == original.summary.id) JsonPrimitive(group) else {
                            Json.parseToJsonElement(vault.readObjectPayload(summary)).jsonObject["password_group_id"]
                        }
                        if (value?.jsonPrimitive?.contentOrNull == group) matching += summary.id
                        relations += MdbxPasswordGroupIndex.Relation(summary.id, summary.version, value)
                    }
                    check(groupRevision == vault.getVaultRevision()) { "MDBX group changed; reload" }
                    MdbxPasswordGroupIndex.completeRelations(source, groupRevision, relations, indexEpoch)
                    matching
                }
                for (objectId in candidates) {
                    if (objectId == original.summary.id) continue
                    currentCoroutineContext().ensureActive()
                    checkSession(token)
                    val detail = readObject(vault, objectId)
                    val payload = Json.parseToJsonElement(detail.payload).jsonObject
                    check(payload["password_group_id"]?.jsonPrimitive?.contentOrNull == group) { "MDBX group changed; reload" }
                    details += detail
                }
                check(groupRevision == vault.getVaultRevision()) { "MDBX group changed; reload" }
            }
            val knownIds = db.mdbxPasswordProjections(databaseId, vault, vaultId, details.mapTo(mutableSetOf()) { it.summary.id })
            val result = details.map { detail ->
                val local = knownIds[detail.summary.id] ?: PasswordEntry(title = "", website = "", username = "", password = "", mdbxDatabaseId = databaseId)
                val decoded = MdbxPasswordEditorPayload.decode(detail, local, root, security::encryptData, ::decrypt).copy(
                    mdbxNativeRef = MdbxNativeReference.from(databaseId, vaultId, detail.summary).encode())
                MdbxPasswordEditorPayload.fields(detail, decoded.id) // Reject unsupported fields before publishing the form.
                Baseline(decoded, detail, vaultId, before, source)
            }
            check(frontier(before) == frontier(vault.listBranches())) { "MDBX changed during editor load" }
            checkSession(token)
            result
        }
        checkSession(token)
        db.withTransaction {
            checkSession(token)
            loaded.forEach { baseline ->
                val id = if (baseline.entry.id == 0L) db.passwordEntryDao().insertPasswordEntry(baseline.entry)
                    else baseline.entry.id.also { db.passwordEntryDao().updatePasswordEntry(baseline.entry) }
                val value = baseline.copy(entry = baseline.entry.copy(id = id))
                db.customFieldDao().replaceFieldsForEntry(id, MdbxPasswordEditorPayload.fields(value.detail, id).map { it.copy(id = 0) })
                publishState(token) { baselines[id] = value }
            }
            checkSession(token)
        }
        checkSession(token)
        if (owner.id != 0L) requireNotNull(baselines[owner.id]).entry
        else baselines.values.single { it.detail.summary.id == loaded.first().detail.summary.id }.entry
    } }

    private fun revisionHash(revision: MdbxVaultRevision) = MdbxOperationJournal.digest(
        JsonArray((listOf(revision.vaultId) + revision.branches.sortedBy { it.branchId }.flatMap {
            listOf(it.branchId, it.headCommitId)
        }).map(::JsonPrimitive)).toString())

    /** Read current native state on every recovery, including edits made after our commit. */
    private suspend fun readCommitted(source: LocalMdbxDatabase, vault: MdbxVault,
        targets: List<MdbxOperationJournal.Target>, token: Long): Projection {
        val revision = vault.getVaultRevision()
        val known = db.mdbxPasswordProjections(source.id, vault, revision.vaultId, targets.mapTo(mutableSetOf()) { it.objectId },
            targets.filter { it.roomId != 0L }.associate { it.roomId to it.objectId })
        val removed = mutableListOf<Long>()
        val saved = targets.mapNotNull { target ->
            require(target.kind == "password")
            val previous = known[target.objectId]
            val summary = requireNotNull(vault.getObjectSummary(target.objectId))
            if (summary.deleted) { previous?.let { removed += it.id }; null }
            else (previous ?: PasswordEntry(title = "", website = "", username = "", password = "", mdbxDatabaseId = source.id)) to
                readObject(vault, target.objectId)
        }
        check(revision == vault.getVaultRevision()); checkSession(token)
        return Projection(source.id, saved, removed, revision.vaultId, revision.branches, source)
    }

    suspend fun saveLocally(databaseId: Long, rows: List<Pair<PasswordEntry, List<CustomFieldDraft>>>,
        removedIds: List<Long> = emptyList()): List<PasswordEntry> =
        MdbxPublicationBoundary.local { save(databaseId, rows, removedIds) }

    suspend fun save(databaseId: Long, rows: List<Pair<PasswordEntry, List<CustomFieldDraft>>>,
        removedIds: List<Long> = emptyList()): List<PasswordEntry> = saveChecked(databaseId, rows, removedIds, null)

    suspend fun publishEmbeddedContent(entryId: Long, commit: DeferredEmbeddedContentSave.Commit) {
        val owner = requireNotNull(entry(entryId))
        val draft = owner.copy(password = security.decryptData(owner.password), boundNoteId = commit.boundNoteId)
        saveChecked(requireNotNull(owner.mdbxDatabaseId), listOf(draft to commit.fields), emptyList(), commit.assets)
    }

    // Adding the copied files advances the vault revision. Accept only those additions to the
    // reviewed login, and require the native bytes referenced by every pending field to exist.
    private fun verifyEmbeddedAssets(before: MdbxNativeObjectDetail, now: MdbxNativeObjectDetail,
        assets: List<EmbeddedWalletContent.Asset>) {
        check(before.summary == now.summary && before.payload == now.payload) { "MDBX login changed before publishing copied content" }
        val present = now.attachmentRecords
        check(present.containsAll(before.attachmentRecords)) { "An existing MDBX attachment changed" }
        val expected = assets.associateBy { it.name }
        check(expected.size == assets.size && (present - before.attachmentRecords.toSet()).all { it.fileName in expected })
        for (asset in assets) {
            val file = present.singleOrNull { it.fileName == asset.name }
            check(file != null && file.size == asset.size && file.sha256.equals(asset.sha256, ignoreCase = true) &&
                file.mimeType == asset.mimeType) { "Copied MDBX attachment is missing or changed" }
        }
    }

    private suspend fun saveChecked(databaseId: Long, rows: List<Pair<PasswordEntry, List<CustomFieldDraft>>>,
        removedIds: List<Long>, embeddedAssets: List<EmbeddedWalletContent.Asset>?): List<PasswordEntry> {
        val token = epoch; checkSession(token)
        val requestedSource = withContext(Dispatchers.IO) {
            MdbxOperationJournal.source(checkNotNull(db.localMdbxDatabaseDao().getDatabaseById(databaseId)))
        }
        return journal.withLock(databaseId) { mutex.withLock {
        checkSession(token); currentCoroutineContext().ensureActive()
        require(rows.isNotEmpty() && rows.size + removedIds.size <= 256)
        require(rows.map { it.first.id }.filter { it != 0L }.distinct().size == rows.count { it.first.id != 0L })
        require(removedIds.distinct().size == removedIds.size && removedIds.none { id -> rows.any { it.first.id == id } })
        val requestHash = MdbxOperationJournal.digest(buildJsonObject {
            put("rows", JsonArray(rows.map { (draft, fields) -> buildJsonObject {
                put("id", draft.id); put("title", draft.title); put("folder", draft.mdbxFolderId)
                put("payload", Json.parseToJsonElement(MdbxPasswordEditorPayload.encode(null, null, draft, fields,
                    ::decrypt, draft.boundNoteId?.toString())))
            } }))
            put("removed", JsonArray(removedIds.map(::JsonPrimitive)))
        }.toString())
        val requestContext = currentCoroutineContext()
        var completed: String? = null
        var recoveredDifferentRequest = false
        val result = sessions.withMutatingVault(databaseId) { source, vault ->
            requestContext.ensureActive(); checkSession(token); requireMdbxAppReplicaAllowed(source)
            val revision = vault.getVaultRevision()
            val sourceId = MdbxOperationJournal.source(source)
            check(sourceId == requestedSource) { "MDBX source changed while the save was waiting" }
            val previous = journal.readForWrite(databaseId)
            if (previous != null) {
                check(previous.source == sourceId && previous.vaultId == revision.vaultId) { "MDBX source changed; preserve pending save" }
                if (vault.getOperationReceipt(previous.operationId) != null) {
                    completed = previous.operationId
                    recoveredDifferentRequest = previous.requestHash != requestHash
                    return@withMutatingVault null
                }
                check(previous.requestHash == requestHash && previous.revisionHash == revisionHash(revision)) {
                    "MDBX save outcome is unresolved; reopen its original source"
                }
            }
            val existing = (rows.map { it.first.id } + removedIds).filter { it != 0L }.distinct().map { id ->
                requireNotNull(baselines[id]) { "Reload the MDBX entry before editing" }
            }
            require(existing.all { it.entry.mdbxDatabaseId == databaseId })
            val vaultId = revision.vaultId
            val expected = existing.firstOrNull()?.branches ?: revision.branches
            check(existing.all { it.vaultId == vaultId && sameSource(it.source, source) && frontier(it.branches) == frontier(expected) })
            if (embeddedAssets.isNullOrEmpty()) {
                check(frontier(revision.branches) == frontier(expected)) { "MDBX changed; reload before saving" }
            } else check(rows.size == 1 && existing.size == 1 && removedIds.isEmpty())
            val root = Mdbx2VaultSessionExecutor.rootProjectId(vaultId)
            // A new password must be readable through the same device profile used by
            // revealObjectWithLimits. Check before creating the recovery journal or committing.
            val destinations = rows.mapNotNull { (draft, _) ->
                if (draft.id == 0L) draft.mdbxFolderId?.takeIf(String::isNotBlank) ?: root else null
            }.distinct()
            for (folder in destinations) vault.requireReadablePasswordDestination(root, folder)
            val commands = mutableListOf<MdbxWriteCommand>()
            val targets = rows.mapIndexed { index, (draft, fields) ->
                require(draft.keepassDatabaseId == null && draft.bitwardenVaultId == null && draft.mdbxDatabaseId == databaseId)
                val baseline = baselines[draft.id]
                val original = baseline?.detail
                if (original != null) {
                    val now = readObject(vault, original.summary.id)
                    if (embeddedAssets != null) verifyEmbeddedAssets(original, now, embeddedAssets)
                    else check(now == original) { "MDBX entry changed" }
                }
                val id = original?.summary?.id ?: previous?.targets?.get(index)?.objectId ?: UUID.randomUUID().toString()
                val folder = draft.mdbxFolderId?.takeIf(String::isNotBlank) ?: root
                if (folder == root && vault.getCollectionSummary(root) == null && commands.none { it is MdbxWriteCommand.CreateProject })
                    commands += MdbxWriteCommand.CreateProject(root, Mdbx2VaultSessionExecutor.ROOT_PROJECT_TITLE)
                else check(folder == root || vault.getCollectionSummary(folder)?.deleted == false) { "MDBX destination is unavailable" }
                val noteId = if (draft.boundNoteId != null && (baseline == null || draft.boundNoteId != baseline.entry.boundNoteId)) {
                    val note = requireNotNull(db.secureItemDao().getItemById(draft.boundNoteId))
                    require(note.mdbxDatabaseId == databaseId && note.itemType == ItemType.NOTE && !note.isDeleted)
                    (MdbxNativeReference.decode(note.mdbxNativeRef)?.objectId ?: mdbx2PhysicalEntryId(vaultId, mdbxSecureItemObjectId(note))).also {
                        val summary = requireNotNull(vault.getObjectSummary(it)); require(summary.objectTypeId == "note" && !summary.deleted)
                    }
                } else null
                val payload = MdbxPasswordEditorPayload.encode(original, baseline?.entry, draft, fields, ::decrypt, noteId)
                require(payload.toByteArray(Charsets.UTF_8).size <= 1024 * 1024)
                if (original == null) commands += MdbxWriteCommand.CreateEntry(id, folder, "login", draft.title, payload)
                else {
                    if (original.summary.collectionId != folder) commands += MdbxWriteCommand.MoveEntry(id, original.summary.collectionId, folder)
                    if (original.summary.title != draft.title || Json.parseToJsonElement(original.payload) != Json.parseToJsonElement(payload))
                        commands += MdbxWriteCommand.UpdateEntry(id, folder, "login", draft.title, payload)
                }
                MdbxOperationJournal.Target("password", draft.id, id)
            } + removedIds.map { id ->
                val old = requireNotNull(baselines[id]).detail
                check(readObject(vault, old.summary.id) == old)
                commands += MdbxWriteCommand.DeleteEntry(old.summary.id, old.summary.collectionId)
                MdbxOperationJournal.Target("password", id, old.summary.id)
            }
            require(targets.map { it.objectId }.distinct().size == targets.size)
            requestContext.ensureActive(); checkSession(token)
            if (commands.isNotEmpty()) {
                val commandHash = MdbxOperationJournal.digest(commands.joinToString("\n"))
                val operation = previous ?: MdbxOperationJournal.Pending(sourceId, vaultId, requestHash, UUID.randomUUID().toString(),
                    targets, revisionHash(revision), commandHash)
                check(operation.targets == targets && operation.commandsHash == commandHash)
                if (previous == null) journal.writePrepared(databaseId, operation)
                journal.commit(databaseId, operation, previous == null, { requestContext.ensureActive(); checkSession(token) }) {
                    vault.commitNativeOperation(revision, "native-password-editor", commands, operationId = operation.operationId)
                }
                requestContext.ensureActive(); checkSession(token)
                // Read back once, after transport finalization and verification of the receipt.
                completed = operation.operationId
                null
            } else publish(readCommitted(source, vault, targets, token), token)
        }
        // The external-file executor must also return successfully before acknowledging recovery.
        val refreshed = completed?.let { operationId -> journal.finish(sessions, databaseId, operationId, { checkSession(token) }) { source, vault, pending ->
            publish(readCommitted(source, vault, pending.targets, token), token)
        } } ?: checkNotNull(result)
        check(!recoveredDifferentRequest) { "Previous MDBX save recovered; reopen the editor" }
        refreshed
    } }
    }

    private suspend fun publish(projection: Projection, token: Long): List<PasswordEntry> = withContext(NonCancellable) {
        val result = mutableListOf<PasswordEntry>()
        val newBaselines = mutableMapOf<Long, Baseline>()
        checkSession(token)
        db.withTransaction {
            checkSession(token)
            projection.saved.forEach { (draft, detail) ->
                val root = Mdbx2VaultSessionExecutor.rootProjectId(projection.vaultId)
                val previous = baselines[draft.id]?.entry
                val projectionBase = previous?.copy(
                    categoryId = draft.categoryId, boundNoteId = draft.boundNoteId,
                    customIconType = draft.customIconType, customIconValue = draft.customIconValue,
                    customIconUpdatedAt = draft.customIconUpdatedAt, ssoRefEntryId = draft.ssoRefEntryId,
                    updatedAt = java.util.Date()) ?: draft
                val decoded = MdbxPasswordEditorPayload.decode(detail, projectionBase, root, security::encryptData, ::decrypt).copy(
                    mdbxNativeRef = MdbxNativeReference.from(projection.databaseId, projection.vaultId, detail.summary).encode())
                val id = if (draft.id == 0L) db.passwordEntryDao().insertPasswordEntry(decoded)
                    else draft.id.also { db.passwordEntryDao().updatePasswordEntry(decoded) }
                val entry = decoded.copy(id = id)
                db.customFieldDao().replaceFieldsForEntry(id, MdbxPasswordEditorPayload.fields(detail, id).map { it.copy(id = 0) })
                newBaselines[id] = Baseline(entry, detail, projection.vaultId, projection.branches, projection.source)
                result += entry
            }
            projection.removed.forEach { id ->
                db.passwordEntryDao().getPasswordEntryById(id)?.let { db.passwordEntryDao().updatePasswordEntry(it.copy(isDeleted = true, deletedAt = java.util.Date())) }
            }
            checkSession(token)
        }
        publishState(token) {
            baselines.putAll(newBaselines)
            projection.removed.forEach(baselines::remove)
            baselines.replaceAll { _, baseline -> if (baseline.entry.mdbxDatabaseId == projection.databaseId)
                baseline.copy(branches = projection.branches) else baseline }
        }
        checkSession(token)
        result
    }
}

internal fun physicalId(vault: MdbxVault, vaultId: String, row: MdbxPasswordIdentity): String {
    MdbxNativeReference.decode(row.mdbxNativeRef)?.let { return it.objectId }
    val replica = row.replicaGroupId
    // Older projections can carry a non-canonical UUID. A logical password: ID
    // is never a UUID and does not need a JNI lookup or an exception per row.
    if (replica != null && ':' !in replica) {
        val uuid = runCatching { UUID.fromString(replica) }.getOrNull()
        if (uuid != null && (uuid.toString() == replica || vault.getObjectSummary(replica) != null)) return replica
    }
    return mdbx2PhysicalEntryId(vaultId, mdbxPasswordObjectId(row.id, replica))
}

/** Include tombstones when reconciling IDs, but only fetch the selected full rows. */
internal suspend fun PasswordDatabase.mdbxPasswordProjections(databaseId: Long, vault: MdbxVault, vaultId: String,
    objectIds: Set<String>, expectedIds: Map<Long, String> = emptyMap()): Map<String, PasswordEntry> = withTransaction {
    val dao = passwordEntryDao()
    val matches = mutableMapOf<String, Long>()
    for (row in dao.getMdbxPasswordIdentities(databaseId)) {
        val objectId = physicalId(vault, vaultId, row)
        expectedIds[row.id]?.let { require(it == objectId) { "MDBX password identity changed" } }
        if (objectId in objectIds) {
            require(matches.put(objectId, row.id) == null) { "Ambiguous MDBX password projection" }
        }
    }
    val rows = matches.values.chunked(500).flatMap { dao.getPasswordsByIds(it) }.associateBy { it.id }
    matches.mapValues { rows.getValue(it.value) }
}
