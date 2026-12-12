package takagi.ru.monica.bitwarden.service

import org.json.JSONArray
import org.json.JSONObject
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.bitwarden.BitwardenPendingOperation

/** A deliberate new copy may match a login that already belonged to another row before
 * this transfer. Only those known IDs can be excluded from recovery of this specific POST. */
internal object BitwardenTransferredLoginCreate {
    private const val PRIOR = "transferPriorCipherIds"

    suspend fun remember(db: PasswordDatabase, vaultId: Long, entryId: Long, title: String) {
        val before = db.passwordEntryDao().knownBitwardenCipherIdsWithTitle(vaultId, title)
        if (before.isEmpty()) return
        db.bitwardenPendingOperationDao().insert(BitwardenPendingOperation(
            vaultId = vaultId, entryId = entryId, operationType = BitwardenPendingOperation.OP_CREATE,
            targetType = BitwardenPendingOperation.TARGET_CIPHER,
            payloadJson = JSONObject().put(PRIOR, JSONArray(before)).toString()
        ))
    }

    fun priorIds(payload: String): Set<String> {
        // Older queued creates do not carry this field.
        val metadata = runCatching { JSONObject(payload) }.getOrNull() ?: return emptySet()
        if (!metadata.has(PRIOR)) return emptySet()
        val ids = metadata.getJSONArray(PRIOR)
        return (0 until ids.length()).mapTo(mutableSetOf()) { ids.getString(it) }
    }
}
