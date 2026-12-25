package takagi.ru.monica.repository

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import takagi.ru.monica.data.*
import takagi.ru.monica.util.TotpDataResolver
import takagi.ru.monica.security.WalletExpiryInventory
import takagi.ru.monica.security.WalletExpiryRecord
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*
import java.util.Date
import java.util.UUID

/** Native commits own the data. Room writes below are replaceable projections, never compensation. */
internal class MdbxNativeSecureEditor(context: Context, private val db: PasswordDatabase,
    private val security: SecurityManager) {
    private val sessions = Mdbx2VaultSessionExecutor(context, db.localMdbxDatabaseDao(), security)
    private val journal = MdbxOperationJournal(context, security)
    private fun decrypt(value: String) = security.decryptDataIfMonicaCiphertext(value)
    private fun authorization(): () -> Unit {
        val generation = SecurityManager.dataReadGeneration.value
        val lock = SessionManager.lockGeneration.value
        val foreground = Mdbx2NativeReadSessions.foregroundGeneration
        return {
            check(SessionManager.isUnlocked.value && Mdbx2NativeReadSessions.isForeground &&
                generation == SecurityManager.dataReadGeneration.value && lock == SessionManager.lockGeneration.value &&
                foreground == Mdbx2NativeReadSessions.foregroundGeneration) { "MDBX editor session expired" }
        }.also { it() }
    }
    private fun physicalId(vault: MdbxVault, item: SecureItem): String {
        MdbxNativeReference.decode(item.mdbxNativeRef)?.let { return it.objectId }
        val alias = mdbxSecureItemObjectId(item)
        return if (runCatching { UUID.fromString(alias) }.isSuccess && vault.getObjectSummary(alias) != null) alias
            else mdbx2PhysicalEntryId(vault.info().vaultId, alias)
    }
    private fun read(vault: MdbxVault, id: String): Pair<MdbxObjectSummary, JsonObject> {
        val summary = requireNotNull(vault.getObjectSummary(id)) { "MDBX object is unavailable" }
        require(summary.payloadSchemaVersion == 1u) { "This MDBX object schema is read-only" }
        val record = vault.revealObjectWithLimits(id, MdbxObjectDisclosureLimits(1024uL * 1024uL)).`object`
            ?: throw MdbxDisclosureDeniedException()
        check(record.objectId == summary.objectId && record.collectionId == summary.collectionId &&
            record.objectTypeId == summary.objectTypeId && record.payloadSchemaVersion == summary.payloadSchemaVersion &&
            record.deleted == summary.deleted && record.title == summary.title)
        return summary to Json.parseToJsonElement(record.payloadJson).jsonObject
    }
    private suspend fun decode(vault: MdbxVault, databaseId: Long, id: String, base: SecureItem?,
        protectProjection: (String) -> String = security::encryptData): SecureItem {
        val metadata = requireNotNull(vault.getObjectSummary(id))
        if (metadata.deleted) {
            // Tombstones are not a secret-disclosure capability. Retain the last encrypted
            // projection for trash presentation; restoration reads authoritative data afterward.
            return requireNotNull(base) { "Deleted MDBX object has no local projection" }.copy(
                title = metadata.title, isDeleted = true, deletedAt = base.deletedAt ?: Date(),
                mdbxFolderId = metadata.collectionId, replicaGroupId = id,
                mdbxNativeRef = MdbxNativeReference.from(databaseId, vault.info().vaultId, metadata).encode())
        }
        val (summary, payload) = read(vault, id)
        val type = when (summary.objectTypeId) {
            "note" -> ItemType.NOTE; "totp" -> ItemType.TOTP; "card" -> ItemType.BANK_CARD
            "document-ref" -> ItemType.DOCUMENT; "billing-address" -> ItemType.BILLING_ADDRESS
            "payment-account" -> ItemType.PAYMENT_ACCOUNT
            else -> error("Unsupported MDBX object type")
        }
        require(base == null || base.itemType == type)
        val row = base ?: SecureItem(itemType = type, title = summary.title, itemData = "")
        var decoded = MdbxSecurePayload.decode(payload, row, protectProjection).copy(
            title = summary.title, replicaGroupId = id, mdbxDatabaseId = databaseId,
            mdbxFolderId = summary.collectionId,
            mdbxNativeRef = MdbxNativeReference.from(databaseId, vault.info().vaultId, summary).encode(),
            isDeleted = summary.deleted, deletedAt = if (summary.deleted) row.deletedAt ?: Date() else null,
            keepassDatabaseId = null, bitwardenVaultId = null,
            createdAt = payload["created_at"]?.jsonPrimitive?.longOrNull?.let(::Date) ?: row.createdAt)
        if (type == ItemType.TOTP) {
            val target = payload["bound_password_entry_id"]?.jsonPrimitive?.contentOrNull
            val local = target?.let {
                db.passwordEntryDao().getByMdbxDatabaseIdSync(databaseId).singleOrNull { password ->
                    MdbxNativeReference.decode(password.mdbxNativeRef)?.objectId == target ||
                        password.replicaGroupId == target || mdbxPasswordObjectId(password) == target
                }?.id
            }
            val data = Json.parseToJsonElement(decrypt(decoded.itemData)).jsonObject
            decoded = decoded.copy(itemData = security.encryptData(JsonObject(data +
                ("boundPasswordId" to (local?.let(::JsonPrimitive) ?: JsonNull))).toString()))
        }
        return decoded
    }
    /** Security analysis is a pure native read: no journal replay, Room updates or sync writes. */
    internal suspend fun readWalletExpiries(databaseId: Long, items: List<SecureItem>): WalletExpiryInventory {
        val active = authorization()
        val scope = "mdbx_$databaseId"
        return sessions.withNativeReadVault(databaseId) { source, vault ->
            requireMdbxAppReplicaAllowed(source)
            val vaultId = vault.info().vaultId
            val revision = vault.getVaultRevision()
            val records = mutableListOf<WalletExpiryRecord>()
            var incomplete = false
            for (item in items) {
                currentCoroutineContext().ensureActive()
                active()
                try {
                    require(item.mdbxDatabaseId == databaseId && item.itemType in setOf(ItemType.BANK_CARD, ItemType.DOCUMENT))
                    item.mdbxNativeRef?.let {
                        val ref = requireNotNull(MdbxNativeReference.decode(it))
                        require(ref.vaultId == vaultId && ref.databaseId == databaseId)
                    }
                    val fresh = decode(vault, databaseId, physicalId(vault, item), item) { it }
                    if (fresh.isDeleted || fresh.isArchived) continue
                    val record = WalletExpiryRecord.read(fresh, scope) { it }
                    if (record == null) incomplete = true else records += record
                } catch (cancelled: CancellationException) { throw cancelled }
                  catch (_: Exception) { incomplete = true }
            }
            active()
            check(revision == vault.getVaultRevision())
            WalletExpiryInventory(records, if (incomplete) setOf(scope) else emptySet())
        }
    }

    suspend fun load(item: SecureItem): SecureItem = journal.withLock(requireNotNull(item.mdbxDatabaseId)) { loadLocked(item) }
    private suspend fun loadLocked(item: SecureItem): SecureItem = withContext(Dispatchers.IO) {
        val active = authorization(); val databaseId = requireNotNull(item.mdbxDatabaseId)
        sessions.withMutatingVault(databaseId) { source, vault ->
            active(); requireMdbxAppReplicaAllowed(source)
            recover(source, vault, active)
            val revision = vault.getVaultRevision()
            val decoded = decode(vault, databaseId, physicalId(vault, item), item)
            check(revision == vault.getVaultRevision()); active()
            db.withTransaction { active(); db.secureItemDao().updateItem(decoded); active() }
            active(); decoded
        }
    }
    private suspend fun project(source: LocalMdbxDatabase, vault: MdbxVault,
        targets: List<MdbxOperationJournal.Target>, active: () -> Unit): List<SecureItem> {
        val revision = vault.getVaultRevision()
        val known = db.secureItemDao().getByMdbxDatabaseIdSync(source.id)
        val rows = targets.map { target ->
            if (target.kind == "secure-order") {
                val row = known.single { it.id == target.roomId }
                check(!row.isDeleted && physicalId(vault, row) == target.objectId)
                val (_, payload) = readForOrder(vault, target.objectId, row)
                return@map row.copy(sortOrder = orderOf(payload))
            }
            require(target.kind == "secure")
            val matches = known.filter { it.id == target.roomId && target.roomId != 0L ||
                MdbxNativeReference.decode(it.mdbxNativeRef)?.objectId == target.objectId || it.replicaGroupId == target.objectId }
            require(matches.size <= 1) { "Ambiguous MDBX projection identity" }
            decode(vault, source.id, target.objectId, matches.singleOrNull())
        }
        check(revision == vault.getVaultRevision()); active()
        val result = db.withTransaction {
            active()
            rows.mapIndexed { index, row ->
                if (targets[index].kind == "secure-order") {
                    val current = requireNotNull(db.secureItemDao().getItemById(row.id))
                    check(current == known.single { it.id == row.id })
                    db.secureItemDao().updateSortOrder(row.id, row.sortOrder)
                    row
                } else if (row.id == 0L) row.copy(id = db.secureItemDao().insertItem(row))
                else row.also { db.secureItemDao().updateItem(it) }
            }.also { active() }
        }
        active(); return result
    }
    private suspend fun recover(source: LocalMdbxDatabase, vault: MdbxVault, active: () -> Unit): Boolean {
        val pending = journal.readForWrite(source.id) ?: return false
        check(pending.source == MdbxOperationJournal.source(source) && pending.vaultId == vault.info().vaultId) {
            "MDBX source changed; preserve the pending operation for recovery"
        }
        val receipt = vault.getOperationReceipt(pending.operationId) ?: return false
        check(receipt.item.operationId == pending.operationId)
        project(source, vault, pending.targets, active)
        active(); journal.complete(source.id, pending.operationId)
        return true
    }
    suspend fun save(items: List<SecureItem>): List<SecureItem> = journal.withLock(requireNotNull(items.first().mdbxDatabaseId)) { saveLocked(items) }
    suspend fun reorder(items: List<SecureItem>) {
        val saved = journal.withLock(requireNotNull(items.first().mdbxDatabaseId)) {
            saveLocked(items, orderOnly = true)
        }
        check(saved.map { it.id to it.sortOrder } == items.map { it.id to it.sortOrder }) {
            "MDBX sort order changed during recovery"
        }
    }

    private fun orderOf(payload: JsonObject): Int =
        payload["sort_order"]?.let { value ->
            require(value is JsonPrimitive && !value.isString)
            requireNotNull(value.intOrNull) { "Unsupported MDBX sort order" }
        } ?: 0

    private fun readForOrder(vault: MdbxVault, id: String, row: SecureItem): Pair<MdbxObjectSummary, JsonObject> {
        val (summary, payload) = read(vault, id)
        require(!summary.deleted && summary.objectTypeId == MdbxSecurePayload.type(row))
        require(payload["kind"] == null || payload["kind"] == JsonPrimitive(row.itemType.name.lowercase()))
        for (flag in listOf("bitwarden_mode", "keepass_mode")) {
            require(payload[flag] == null || payload[flag] == JsonPrimitive(false))
        }
        return summary to payload
    }

    // List rows can predate this process. Revalidate their identity against both Room
    // and the unlocked vault in the current session, without granting edit authority.
    private fun requireProjectedTotpRevision(
        ref: MdbxNativeReference, databaseId: Long, vaultId: String, summary: MdbxObjectSummary
    ) {
        require(ref.type == "totp" && ref.schema == 1 && !summary.deleted)
        require(ref.sameRevision(MdbxNativeReference.from(databaseId, vaultId, summary)))
    }

    // In 336 a create could commit, fail disclosure, then be projected by a sync. Only
    // acknowledge that exact receipt if the user is trashing the same projected revision.
    private suspend fun acknowledgeProjectedTotpCreate(
        source: LocalMdbxDatabase, vault: MdbxVault, pending: MdbxOperationJournal.Pending,
        items: List<SecureItem>, active: () -> Unit
    ): Boolean {
        val item = items.singleOrNull() ?: return false
        if (!item.isDeleted || item.itemType != ItemType.TOTP || item.id <= 0L) return false
        val ref = MdbxNativeReference.decode(item.mdbxNativeRef) ?: return false
        val target = pending.targets.singleOrNull() ?: return false
        if (!pending.nativeStarted || pending.tree != null ||
            target != MdbxOperationJournal.Target("secure", 0L, ref.objectId) ||
            pending.source != MdbxOperationJournal.source(source) || pending.vaultId != vault.info().vaultId) return false
        val receipt = vault.getOperationReceipt(pending.operationId)?.item ?: return false
        if (receipt.operationId != pending.operationId || receipt.commitId != ref.revision) return false
        val summary = requireNotNull(vault.getObjectSummary(ref.objectId))
        requireProjectedTotpRevision(ref, source.id, pending.vaultId, summary)
        require(!summary.deleted && summary.objectTypeId == "totp")
        val row = db.secureItemDao().getByMdbxDatabaseIdSync(source.id).single {
            it.replicaGroupId == ref.objectId || MdbxNativeReference.decode(it.mdbxNativeRef)?.objectId == ref.objectId
        }
        require(row.id == item.id && !row.isDeleted && row.itemType == ItemType.TOTP && row.mdbxNativeRef == item.mdbxNativeRef)
        active()
        journal.complete(source.id, pending.operationId)
        return true
    }

    private suspend fun saveLocked(items: List<SecureItem>, orderOnly: Boolean = false): List<SecureItem> = withContext(Dispatchers.IO) {
        require(items.isNotEmpty() && items.size <= 256)
        val databaseId = requireNotNull(items.first().mdbxDatabaseId)
        require(items.all { it.mdbxDatabaseId == databaseId && it.keepassDatabaseId == null && it.bitwardenVaultId == null })
        val active = authorization(); val request = currentCoroutineContext()
        var completedOperation: String? = null
        var recoveredDifferentRequest = false
        val saved = sessions.withMutatingVault(databaseId) { source, vault ->
            active(); request.ensureActive(); requireMdbxAppReplicaAllowed(source)
            val sourceId = MdbxOperationJournal.source(source)
            val revision = vault.getVaultRevision()
            val vaultId = revision.vaultId
            val requestHash = MdbxOperationJournal.digest(JsonArray(items.map { item -> buildJsonObject {
                if (orderOnly) {
                    put("order_object", physicalId(vault, item))
                    put("room", item.id)
                    put("order", item.sortOrder)
                    return@buildJsonObject
                }
                put("id", item.id); put("ref", item.mdbxNativeRef); put("title", item.title)
                put("folder", item.mdbxFolderId); put("deleted", item.isDeleted)
                if (item.isDeleted && item.itemType == ItemType.TOTP && item.mdbxNativeRef != null) {
                    put("operation", "trash-totp")
                    return@buildJsonObject
                }
                put("payload", Json.parseToJsonElement(MdbxSecurePayload.encode(null, null, item, ::decrypt)))
                if (item.itemType == ItemType.TOTP) put("local_binding", TotpDataResolver.storedProjectBinding(decrypt(item.itemData)))
            } }).toString())
            val previous = journal.readForWrite(databaseId)?.takeUnless { pending ->
                !orderOnly && acknowledgeProjectedTotpCreate(source, vault, pending, items, active)
            }
            if (previous != null) {
                check(previous.source == sourceId && previous.vaultId == vaultId) { "MDBX pending operation belongs to another source" }
                if (vault.getOperationReceipt(previous.operationId) != null) {
                    val result = project(source, vault, previous.targets, active)
                    recoveredDifferentRequest = previous.requestHash != requestHash
                    completedOperation = previous.operationId
                    return@withMutatingVault result
                }
                // No receipt only describes this copy. Never reinterpret it as permission to
                // create another object or write onto an unrelated/newer frontier.
                check(previous.requestHash == requestHash && previous.revisionHash == revisionHash(revision)) {
                    "MDBX save outcome is unresolved; preserve the operation and reopen its original source"
                }
            }
            val commands = mutableListOf<MdbxWriteCommand>()
            val root = Mdbx2VaultSessionExecutor.rootProjectId(vaultId)
            val targets = items.mapIndexed { index, item ->
                if (orderOnly) {
                    require(item.id > 0 && !item.isDeleted)
                    val id = physicalId(vault, item)
                    MdbxNativeReference.decode(item.mdbxNativeRef)?.let { ref ->
                        require(ref.databaseId == databaseId && ref.vaultId == vaultId && ref.type == MdbxSecurePayload.type(item))
                    }
                    val (summary, payload) = readForOrder(vault, id, item)
                    if (orderOf(payload) != item.sortOrder) {
                        val updated = JsonObject(payload + ("sort_order" to JsonPrimitive(item.sortOrder))).toString()
                        require(updated.toByteArray(Charsets.UTF_8).size <= 1024 * 1024)
                        commands += MdbxWriteCommand.UpdateEntry(id, summary.collectionId, summary.objectTypeId, summary.title, updated)
                    }
                    return@mapIndexed MdbxOperationJournal.Target("secure-order", item.id, id)
                }
                val ref = MdbxNativeReference.decode(item.mdbxNativeRef)
                require(item.id == 0L || ref != null) { "Reload the MDBX entry before editing" }
                val id = ref?.objectId ?: previous?.targets?.get(index)?.objectId ?: UUID.randomUUID().toString()
                val metadata = ref?.let { requireNotNull(vault.getObjectSummary(id)) }
                if (metadata?.deleted == true) {
                    ref.requireCurrent(databaseId, vaultId, metadata)
                    // Restore the original payload and relationships without reconstructing them
                    // from trash fields. Editing resumes only after this native restore succeeds.
                    if (!item.isDeleted) {
                        vault.requireReadablePasswordDestination(root, metadata.collectionId)
                        commands += MdbxWriteCommand.RestoreEntry(id, metadata.collectionId)
                    }
                    return@mapIndexed MdbxOperationJournal.Target("secure", item.id, id)
                }
                // A confirmed trash operation needs only a current native reference. Never
                // reconstruct an inaccessible secret from the Room projection to delete it.
                if (item.isDeleted && item.itemType == ItemType.TOTP && metadata != null) {
                    requireProjectedTotpRevision(ref, databaseId, vaultId, metadata)
                    require(item.id > 0)
                    val row = requireNotNull(db.secureItemDao().getItemById(item.id))
                    require(row.mdbxDatabaseId == databaseId && row.itemType == ItemType.TOTP &&
                        row.mdbxNativeRef == item.mdbxNativeRef && !row.isDeleted)
                    commands += MdbxWriteCommand.DeleteEntry(id, metadata.collectionId)
                    return@mapIndexed MdbxOperationJournal.Target("secure", item.id, id)
                }
                val old = ref?.let { read(vault, id) }
                old?.let { ref.requireCurrent(databaseId, vaultId, it.first) }
                require(old == null || old.first.objectTypeId == MdbxSecurePayload.type(item))
                val baseline = old?.let { decode(vault, databaseId, id, item) }
                val folder = item.mdbxFolderId?.takeUnless { it.isBlank() || it == "root" } ?: root
                if (old == null || old.first.collectionId != folder) {
                    vault.requireReadablePasswordDestination(root, folder)
                }
                if (vault.getCollectionSummary(folder) == null && folder == root) {
                    if (commands.none { it is MdbxWriteCommand.CreateProject }) commands += MdbxWriteCommand.CreateProject(root, Mdbx2VaultSessionExecutor.ROOT_PROJECT_TITLE)
                } else check(vault.getCollectionSummary(folder)?.deleted == false) { "MDBX destination is unavailable" }
                val oldBinding = baseline?.takeIf { it.itemType == ItemType.TOTP }?.let { TotpDataResolver.storedProjectBinding(decrypt(it.itemData)) }
                val newBinding = item.takeIf { it.itemType == ItemType.TOTP }?.let { TotpDataResolver.storedProjectBinding(decrypt(it.itemData)) }
                val bindingChanged = oldBinding != newBinding
                val target = if (newBinding != null && (baseline == null || bindingChanged)) {
                    val password = requireNotNull(db.passwordEntryDao().getPasswordEntryById(newBinding))
                    require(password.mdbxDatabaseId == databaseId && !password.isDeleted)
                    (MdbxNativeReference.decode(password.mdbxNativeRef)?.objectId ?: mdbx2PhysicalEntryId(vaultId, mdbxPasswordObjectId(password))).also {
                        val summary = requireNotNull(vault.getObjectSummary(it)); require(!summary.deleted && summary.objectTypeId == "login")
                    }
                } else null
                val payload = MdbxSecurePayload.encode(old?.second, baseline, item, ::decrypt, target, bindingChanged)
                require(payload.toByteArray(Charsets.UTF_8).size <= 1024 * 1024)
                if (old == null) {
                    require(!item.isDeleted)
                    commands += MdbxWriteCommand.CreateEntry(id, folder, MdbxSecurePayload.type(item), item.title, payload)
                } else {
                    if (old.first.deleted && !item.isDeleted) commands += MdbxWriteCommand.RestoreEntry(id, old.first.collectionId)
                    if (old.first.collectionId != folder) commands += MdbxWriteCommand.MoveEntry(id, old.first.collectionId, folder)
                    if (old.first.title != item.title || old.second != Json.parseToJsonElement(payload))
                        commands += MdbxWriteCommand.UpdateEntry(id, folder, old.first.objectTypeId, item.title, payload)
                    if (!old.first.deleted && item.isDeleted) commands += MdbxWriteCommand.DeleteEntry(id, folder)
                }
                MdbxOperationJournal.Target("secure", item.id, id)
            }
            require(targets.map { it.objectId }.distinct().size == targets.size)
            check(vault.getVaultRevision() == revision); active(); request.ensureActive()
            if (commands.isNotEmpty()) {
                val commandHash = MdbxOperationJournal.digest(commands.joinToString("\n"))
                val pending = previous ?: MdbxOperationJournal.Pending(sourceId, vaultId, requestHash, UUID.randomUUID().toString(),
                    targets, revisionHash(revision), commandHash)
                check(pending.targets == targets && pending.commandsHash == commandHash)
                if (previous == null) journal.writePrepared(databaseId, pending)
                journal.commit(databaseId, pending, previous == null, { active(); request.ensureActive() }) {
                    vault.commitNativeOperation(revision, "monica-secure-edit", commands, operationId = pending.operationId)
                }
                active(); request.ensureActive()
                val result = project(source, vault, targets, active)
                active(); completedOperation = pending.operationId
                result
            } else project(source, vault, targets, active)
        }
        // External publication runs in the executor's finally block. Keep the receipt until
        // that returns too, so a reported publication failure cannot duplicate a new object.
        val refreshed = completedOperation?.let { operationId -> journal.finish(sessions, databaseId, operationId, active) { source, vault, pending ->
            project(source, vault, pending.targets, active)
        } } ?: saved
        check(!recoveredDifferentRequest) { "Previous MDBX save recovered; reopen the editor" }
        refreshed
    }
    private fun revisionHash(revision: MdbxVaultRevision) = MdbxOperationJournal.digest(
        Json.encodeToString(listOf(revision.vaultId) + revision.branches.sortedBy { it.branchId }.flatMap { listOf(it.branchId, it.headCommitId) }))
}
