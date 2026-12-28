package takagi.ru.monica.data

import androidx.room.withTransaction
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import takagi.ru.monica.passkey.PasskeyCredentialIdCodec
import takagi.ru.monica.security.SessionManager

internal suspend fun checkTrashAccess(generation: Long) {
    currentCoroutineContext().ensureActive()
    check(SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation)
}

internal fun PasskeyEntry.canTrashLocally() = bitwardenVaultId == null && bitwardenCipherId == null &&
    keepassDatabaseId == null && mdbxDatabaseId == null && mdbxNativeRef == null &&
    id > 0 && credentialId.isNotBlank() && syncStatus != "REFERENCE"

private fun bindings(raw: String) = if (raw.isBlank()) JSONArray() else JSONArray(raw)

private fun credential(value: String) = PasskeyCredentialIdCodec.normalize(value) ?: value

/** Remove exactly the matching inline reference. Keep unknown fields and unrelated credentials. */
internal suspend fun PasswordDatabase.trashPasskey(expected: PasskeyEntry, generation: Long) = withTransaction {
    checkTrashAccess(generation)
    val keys = passkeyDao()
    check(expected.canTrashLocally() && keys.getPasskeyByRecordId(expected.id) == expected)
    val passwords = passwordEntryDao()
    var detached: String? = null
    expected.boundPasswordId?.let { id ->
        val owner = checkNotNull(passwords.getPasswordEntryById(id))
        check(owner.isLocalOnlyEntry())
        val list = bindings(owner.passkeyBindings)
        val kept = JSONArray()
        for (i in 0 until list.length()) {
            val ref = list.getJSONObject(i)
            if (credential(ref.getString("credentialId")) == credential(expected.credentialId)) {
                check(detached == null)
                detached = JSONObject().put("ownerCreated", owner.createdAt.time).put("ref", ref).toString()
            } else kept.put(ref)
        }
        if (detached != null) passwords.updatePasskeyBindings(id, kept.toString())
        else detached = JSONObject().put("ownerCreated", owner.createdAt.time).toString()
    }
    check(keys.archiveCredential(expected.id, System.currentTimeMillis(), detached) == 1)
    checkTrashAccess(generation)
}

internal suspend fun PasswordDatabase.restorePasskey(id: Long, time: Long, generation: Long) = withTransaction {
    checkTrashAccess(generation)
    val keys = passkeyDao()
    val row = checkNotNull(keys.trashedById(id))
    check(row.trashedAt == time && row.canTrashLocally())
    val target = credential(row.credentialId)
    check(keys.getAllPasskeysSync().none { it.canTrashLocally() && credential(it.credentialId) == target })
    val passwords = passwordEntryDao()
    row.boundPasswordId?.let { ownerId ->
        val owner = passwords.getPasswordEntryById(ownerId)
        if (owner != null) {
            check(owner.isLocalOnlyEntry())
            row.trashBinding?.let { raw ->
                val saved = JSONObject(raw)
                check(owner.createdAt.time == saved.getLong("ownerCreated"))
                val list = bindings(owner.passkeyBindings)
                check((0 until list.length()).none { credential(list.getJSONObject(it).getString("credentialId")) == target })
                val ref = saved.optJSONObject("ref")
                if (ref != null) {
                    check(credential(ref.getString("credentialId")) == target)
                    passwords.updatePasskeyBindings(ownerId, list.put(ref).toString())
                }
            }
        }
    }
    check(keys.restore(id, time) == 1)
    if (row.boundPasswordId != null && passwords.getPasswordEntryById(row.boundPasswordId) == null) {
        keys.updateBoundPasswordIdByRecordId(id, null)
    }
    checkTrashAccess(generation)
}

internal suspend fun PasswordDatabase.purgePasskey(id: Long, time: Long, generation: Long) = withTransaction {
    checkTrashAccess(generation)
    val row = checkNotNull(passkeyDao().trashedById(id))
    check(row.canTrashLocally() && passkeyDao().purge(id, time) == 1)
    checkTrashAccess(generation)
    row
}

/** A synthetic reference has no independent credential. Only detach its exact local binding. */
internal suspend fun PasswordDatabase.detachReference(row: PasskeyEntry, generation: Long) = withTransaction {
    checkTrashAccess(generation)
    check(row.syncStatus == "REFERENCE" && row.privateKeyAlias.isBlank() && row.publicKey.isBlank())
    val owner = checkNotNull(passwordEntryDao().getPasswordEntryById(checkNotNull(row.boundPasswordId)))
    check(owner.isLocalOnlyEntry() && !owner.isDeleted)
    val refs = bindings(owner.passkeyBindings)
    val kept = JSONArray()
    for (i in 0 until refs.length()) {
        val ref = refs.getJSONObject(i)
        if (credential(ref.getString("credentialId")) != credential(row.credentialId)) kept.put(ref)
    }
    check(kept.length() + 1 == refs.length())
    passwordEntryDao().updatePasskeyBindings(owner.id, kept.toString())
    checkTrashAccess(generation)
}
