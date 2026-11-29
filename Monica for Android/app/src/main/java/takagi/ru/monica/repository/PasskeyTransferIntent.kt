package takagi.ru.monica.repository

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.data.PasskeyTransferState
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.security.SecurityManager

@Serializable
internal data class PasskeyTransferIntent(
    val operationId: String, val recordId: Long, val targetId: Long, val folder: String?, val copy: Boolean,
    val sourceRowDigest: String, val sourceId: Long?, val sourceIdentity: String?, val sourceVaultId: String?,
    val sourceObjectId: String?, val sourceCollectionId: String?, val sourceRevision: String?, val sourceDigest: String?,
    val targetIdentity: String, val targetVaultId: String,
    val targetReceipt: MdbxOperationJournal.Pending? = null,
    val localSourceDeleted: Boolean = false, val projectedId: Long? = null, val completed: Boolean = false,
    val acknowledged: Boolean = false, val nativeEntered: Boolean = true, val rejected: Boolean = false,
    val version: Int = 1,
) {
    val requestKey: String get() = key(recordId, targetId, folder, copy)
    companion object {
        fun key(recordId: Long, targetId: Long, folder: String?, copy: Boolean) =
            MdbxOperationJournal.digest(Json.encodeToString(listOf(recordId.toString(), targetId.toString(), folder, copy.toString())))
        // Native reference lifecycle tokens are projection state, not source content.
        fun rowDigest(row: PasskeyEntry) = MdbxOperationJournal.digest(row.copy(mdbxNativeRef = null).toString())
    }
}

internal class PasskeyTransferIntentStore(private val db: PasswordDatabase, private val security: SecurityManager) {
    private fun decode(row: PasskeyTransferState): PasskeyTransferIntent =
        Json.decodeFromString<PasskeyTransferIntent>(security.decryptData(row.encryptedIntent)).also {
            check(it.version == 1 && it.operationId == row.operationId && (if (it.acknowledged) "ack:${it.operationId}" else it.requestKey) == row.requestKey &&
                it.targetId == row.targetDatabaseId && it.acknowledged == row.completed) { "Transfer recovery identity changed" }
            java.util.UUID.fromString(it.operationId)
        }
    suspend fun byOperation(id: String) = db.passkeyTransferStateDao().byOperation(id)?.let(::decode)
    suspend fun find(key: String) = db.passkeyTransferStateDao().find(key)?.let(::decode)
    suspend fun pending(targetId: Long) = db.passkeyTransferStateDao().pending(targetId).map(::decode)
    suspend fun save(intent: PasskeyTransferIntent) {
        val encoded = Json.encodeToString(intent)
        check(encoded.length <= 256 * 1024)
        db.passkeyTransferStateDao().save(PasskeyTransferState(intent.operationId, if (intent.acknowledged) "ack:${intent.operationId}" else intent.requestKey, intent.targetId,
            intent.acknowledged, security.encryptData(encoded)))
    }
}
