package takagi.ru.monica.repository

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.data.*
import takagi.ru.monica.passkey.PasskeyPrivateKeyStore
import takagi.ru.monica.passkey.PasskeyTransferMaterial
import takagi.ru.monica.security.SecurityManager
import java.util.UUID

/** A durable outer operation owns target confirmation, source deletion and its retained result. */
internal class PasskeyMdbxTransfer(private val context: Context) {
    private val db = PasswordDatabase.getDatabase(context)
    private val security = SecurityManager(context)
    private val sessions = Mdbx2VaultSessionExecutor(context, db.localMdbxDatabaseDao(), security)
    private val native = Mdbx2Repository(context, db.localMdbxDatabaseDao(), security,
        passwordEntryDao = db.passwordEntryDao(), secureItemDao = db.secureItemDao(), customFieldDao = db.customFieldDao())
    private val editor = MdbxNativePasskeyEditor(context, db, security)
    private val intents = PasskeyTransferIntentStore(db, security)
    private val recovery = PasskeyTransferNativeRecovery(context, security, sessions)
    private val lock = MdbxOperationJournal(context, security, "passkey-transfer")

    suspend fun hasPending(targetId: Long): Boolean = lock.withLock(0) { intents.pending(targetId).isNotEmpty() }

    suspend fun resumePending(targetId: Long) {
        val pending = lock.withLock(0) { intents.pending(targetId) }
        pending.forEach {
            transfer(it.recordId, it.targetId, it.folder, it.copy, expectedOperation = it.operationId, acknowledgeResult = true)
        }
    }

    suspend fun acknowledge(recordId: Long, targetId: Long, folder: String?, copy: Boolean, operationId: String) {
        val authorize = sessions.userWriteAuthorization(targetId)
        lock.withLock(0) {
            authorize()
            val intent = checkNotNull(intents.byOperation(operationId))
            check(intent.requestKey == PasskeyTransferIntent.key(recordId, targetId, folder, copy) && intent.completed)
            intents.save(intent.copy(acknowledged = true))
        }
    }

    suspend fun transfer(recordId: Long, targetId: Long, folder: String?, copy: Boolean,
        expectedOperation: String? = null, acknowledgeResult: Boolean = false, afterStage: suspend (String) -> Unit = {}): PasskeyEntry = withContext(Dispatchers.IO) {
        val targetAuthorized = sessions.userWriteAuthorization(targetId)
        lock.withLock(0) {
            targetAuthorized()
            val key = PasskeyTransferIntent.key(recordId, targetId, folder, copy)
            var intent = if (expectedOperation == null) intents.find(key) else intents.byOperation(expectedOperation)
            check(expectedOperation == null || (intent?.operationId == expectedOperation && intent.requestKey == key)) { "Transfer recovery changed; refresh and retry" }
            check(intent?.rejected != true) { "This operation was rejected before native entry; start a new transfer" }
            check(intent?.completed != true || expectedOperation != null) {
                "This transfer already completed; use its recovery operation to acknowledge completion before a new action"
            }
            if (intent == null) {
                val source = requireNotNull(db.passkeyDao().getPasskeyByRecordId(recordId)) { "Passkey source is unavailable" }
                takagi.ru.monica.bitwarden.service.BitwardenTransferGuard.requirePortable(context, source)
                require(source.boundPasswordId == null && source.syncStatus != "REFERENCE") {
                    "Transfer the complete bound entry; a reference alone cannot be transferred"
                }
                require(source.keepassDatabaseId == null && (copy || source.bitwardenVaultId == null)) {
                    "This provider cannot safely move an independent Passkey to MDBX; the source was retained"
                }
                if (source.mdbxDatabaseId == targetId) {
                    require(!copy) { "This database already contains the Passkey" }
                    val loaded = native.loadNativePasskey(source)
                    val ref = requireNotNull(MdbxNativeReference.decode(loaded.mdbxNativeRef))
                    val summary = native.nativeBrowser(targetId).objects.getValue(ref.objectId)
                    check(summary.revision == ref.revision)
                    native.managerBatch.move(targetId, listOf(summary), folder)
                    return@withLock native.loadNativePasskey(loaded)
                }
                val value = capture(source, copy)
                val capturedSource = if (source.mdbxDatabaseId == null) source else
                    checkNotNull(db.passkeyDao().getPasskeyByRecordId(recordId)).also {
                        val ref = checkNotNull(MdbxNativeReference.decode(it.mdbxNativeRef))
                        check(ref.objectId == value.summary.id && ref.revision == value.summary.revision)
                    }
                try {
                    val sourceBinding = source.mdbxDatabaseId?.let { id ->
                        sessions.withNativeReadVault(id) { row, vault ->
                            check(value.sourceIdentity == MdbxOperationJournal.source(row))
                            check(vault.getObjectSummary(value.summary.id)?.nativeBrowserSummary() == value.summary)
                            Triple(value.sourceIdentity, vault.info().vaultId, mdbxManagerResultDigest(vault, value.summary.id))
                        }
                    }
                    val operationId = UUID.randomUUID().toString()
                    intent = sessions.withNativeReadVault(targetId) { row, vault ->
                        targetAuthorized()
                        // Known duplicates/schema/key/relationship restrictions do not create an orphan intent.
                        prepareMdbxManagerCopy(vault, value, folder, mutableMapOf(),
                            UUID.nameUUIDFromBytes("$operationId:copy:0".toByteArray()).toString())
                        PasskeyTransferIntent(operationId, recordId, targetId, folder, copy,
                            PasskeyTransferIntent.rowDigest(capturedSource), source.mdbxDatabaseId,
                            sourceBinding?.first, sourceBinding?.second, value.summary.id.takeIf { sourceBinding != null },
                            value.summary.collectionId.takeIf { sourceBinding != null }, value.summary.revision.takeIf { sourceBinding != null },
                            sourceBinding?.third, MdbxOperationJournal.source(row), vault.info().vaultId, nativeEntered = false)
                    }.also { intents.save(it) }
                } finally { value.clear() }
            }
            var current = checkNotNull(intent)
            val sourceAuthorized = current.sourceId?.let { sessions.userWriteAuthorization(it) }
            fun authorize() { targetAuthorized(); sourceAuthorized?.invoke() }
            authorize()
            if (current.targetReceipt == null) {
                // Only the pre-commit stage still needs a live source. Never recapture a tombstone on recovery.
                val source = requireNotNull(db.passkeyDao().getPasskeyByRecordId(recordId)) { "Unconfirmed transfer source missing; recovery retained" }
                check(PasskeyTransferIntent.rowDigest(source) == current.sourceRowDigest) { "Transfer source changed; recovery retained" }
                val value = capture(source, copy)
                try {
                    if (current.sourceId != null) {
                        check(value.sourceIdentity == current.sourceIdentity && value.summary.id == current.sourceObjectId &&
                            value.summary.revision == current.sourceRevision) { "Transfer source changed; recovery retained" }
                    }
                    sessions.withNativeReadVault(targetId) { row, vault ->
                        authorize(); check(MdbxOperationJournal.source(row) == current.targetIdentity && vault.info().vaultId == current.targetVaultId)
                    }
                    try {
                        native.managerBatch.copy(targetId, listOf(value), folder, mutableMapOf(), current.operationId,
                            beforeNative = {
                                authorize(); current = current.copy(nativeEntered = true); intents.save(current)
                            }) { receipt ->
                        authorize()
                        check(receipt.operationId == current.operationId)
                        current = current.copy(targetReceipt = receipt)
                        intents.save(current)
                        }
                    } catch (failure: Throwable) {
                        // A durable never-entered marker plus an absent exact receipt proves this operation did not write.
                        // An absent targetReceipt alone does not: entered/unknown outcomes remain recoverable.
                        if (!current.nativeEntered) {
                            try {
                                sessions.withNativeReadVault(targetId) { row, vault ->
                                    authorize()
                                    check(MdbxOperationJournal.source(row) == current.targetIdentity && vault.info().vaultId == current.targetVaultId)
                                    check(vault.getOperationReceipt(current.operationId) == null)
                                    intents.save(current.copy(completed = true, acknowledged = true, rejected = true))
                                }
                            } catch (_: Throwable) { /* Preserve the unresolved intent if proof or authorization is unavailable. */ }
                        }
                        throw failure
                    }
                } finally { value.clear() }
            }
            afterStage("target-committed")
            val ids = checkNotNull(current.targetReceipt).targets.filter { it.kind == "copy" }.map { it.objectId }
            val projected = recovery.withTarget(current) { target, vault ->
                authorize()
                db.withTransaction {
                    val existing = db.passkeyDao().getPasskeyByRecordId(recordId)
                    if (current.sourceId == null) {
                        if (current.localSourceDeleted) check(existing == null) { "The local source was restored; old transfer retained" }
                        else check(existing != null && PasskeyTransferIntent.rowDigest(existing) == current.sourceRowDigest) {
                            "The local source changed; recovery retained"
                        }
                    }
                    val result = editor.projectTransferred(target, vault, ids, ::authorize).single()
                    afterStage("target-projected")
                    if (!copy && current.sourceId == null && !current.localSourceDeleted) {
                        db.passkeyDao().deleteByRecordId(recordId)
                        current = current.copy(localSourceDeleted = true)
                    }
                    current = current.copy(projectedId = result.id)
                    // This encrypted receipt commits atomically with the local source deletion and target projection.
                    authorize(); intents.save(current); result
                }
            }
            if (!copy && current.sourceId == null) afterStage("source-room-committed")
            if (!copy && current.sourceId != null) {
                recovery.deleteSource(current, ::authorize) { afterStage("source-native-committed") }
                db.withTransaction {
                    authorize()
                    db.passkeyDao().getPasskeyByRecordId(recordId)?.let { row ->
                        check(PasskeyTransferIntent.rowDigest(row) == current.sourceRowDigest && row.mdbxDatabaseId == current.sourceId &&
                            MdbxNativeReference.decode(row.mdbxNativeRef)?.objectId == current.sourceObjectId) {
                            "Source projection was replaced; recovery retained"
                        }
                        db.passkeyDao().deleteByRecordId(recordId)
                    }
                    intents.save(current)
                }
                afterStage("source-room-committed")
            }
            recovery.finish(current, ::authorize)
            afterStage("target-journal-retired")
            authorize(); intents.save(current.copy(completed = true))
            afterStage("completed-retained")
            // Keep the business lock through acknowledgment so a later same-key operation is never acknowledged here.
            if (acknowledgeResult) { authorize(); intents.save(current.copy(completed = true, acknowledged = true)) }
            projected
        }
    }

    private suspend fun capture(source: PasskeyEntry, copy: Boolean): MdbxManagerObject {
        val sourceId = source.mdbxDatabaseId
        if (sourceId != null) {
            val loaded = native.loadNativePasskey(source)
            val ref = requireNotNull(MdbxNativeReference.decode(loaded.mdbxNativeRef))
            return native.managerCapture(sourceId, ref.objectId).also {
                check(it.summary.revision == ref.revision) { "The source changed; retry the transfer" }
            }.copy(retainIdentity = !copy, copyOperationIdentity = true)
        }
        val material = PasskeyTransferMaterial.requirePortable(source, PasskeyPrivateKeyStore.resolve(context, source.privateKeyAlias))
        return MdbxManagerObject(MdbxNativeObjectSummary("local-passkey:${source.id}", "local", "passkey",
            source.rpName.ifBlank { source.rpId }, 1u, MdbxOperationJournal.digest(source.toString())),
            MdbxPasskeyPayload.encode(null, null, source, { material }, null, false), emptyList(), emptyList(), copyOperationIdentity = true)
    }
}
