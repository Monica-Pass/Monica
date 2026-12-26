package takagi.ru.monica.bitwarden.service

import androidx.room.withTransaction
import java.security.MessageDigest
import java.util.Base64
import kotlinx.serialization.json.*
import takagi.ru.monica.bitwarden.api.BitwardenApiFactory
import takagi.ru.monica.bitwarden.api.CipherApiResponse
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey
import takagi.ru.monica.data.*
import takagi.ru.monica.data.bitwarden.BitwardenPendingOperation as Op
import takagi.ru.monica.data.bitwarden.BitwardenVault

/** Persist only a digest of the randomized encrypted request. A lost response can be
 * reconciled with exactly one authenticated document, including intentional copies. */
internal class BitwardenCreateReceipts(private val db: PasswordDatabase) {
    private val dao = db.bitwardenPendingOperationDao()

    companion object {
        fun kind(item: SecureItem) = if (item.itemType == ItemType.BANK_CARD) Op.ITEM_TYPE_CARD else item.itemType.name

        fun fingerprint(account: String, wire: JsonObject, wrappingKeyId: String? = null): String {
            val doc = BitwardenCipherDocument.canonicalForExport(wire)
            require(doc["encryptedFor"]?.jsonPrimitive?.contentOrNull.let { it == null || it == account })
            val sealed = BitwardenSealedCipher.isSealedData(doc["data"])
            val identity = doc.getValue(if (sealed) "data" else "name").jsonPrimitive
            require(identity.isString && identity.content.isNotBlank())
            // Sync may reorder keys, change casing, add empty collections and mirror the first URI.
            fun stable(value: JsonElement): JsonElement = when (value) {
                is JsonObject -> JsonObject(value.entries.filterNot { it.value == JsonNull ||
                    (it.value is JsonArray && it.value.jsonArray.isEmpty()) }.associate { it.key.lowercase() to stable(it.value) }.toSortedMap())
                is JsonArray -> JsonArray(value.map(::stable))
                else -> value
            }
            val payload = doc.filterKeys { it in setOf("type", "folderId", "name", "notes", "login", "card", "identity",
                "secureNote", "sshKey", "fields", "favorite", "reprompt", "key", "archivedDate", "passwordHistory", "encryptedByKeyId") ||
                (sealed && it == "data") }.toMutableMap()
            // Reconstruct the same digest older builds stored, without altering server data.
            if (sealed && wrappingKeyId != null && payload["encryptedByKeyId"].let { it == null || it == JsonNull }) {
                payload["encryptedByKeyId"] = JsonPrimitive(wrappingKeyId)
            }
            (payload["login"] as? JsonObject)?.let { login ->
                val first = (login["uris"] as? JsonArray)?.firstOrNull()?.jsonObject?.get("uri")
                if (login["uri"] == first) payload["login"] = JsonObject(login - "uri")
            }
            val input = JsonArray(listOf(JsonPrimitive(account), stable(JsonObject(payload))))
            return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(input.toString().toByteArray()))
        }

        fun acknowledge(sent: SecureItem, current: SecureItem, id: String, revision: String, attachmentsOk: Boolean): SecureItem {
            check(current.id == sent.id && current.itemType == sent.itemType && current.bitwardenVaultId == sent.bitwardenVaultId &&
                !current.isDeleted && current.bitwardenCipherId == null) { "Create target moved, deleted or already bound" }
            val changed = current != sent
            return current.copy(bitwardenCipherId = id, bitwardenRevisionDate = revision,
                bitwardenLocalModified = changed || !attachmentsOk,
                syncStatus = if (changed) "PENDING" else if (attachmentsOk) "SYNCED" else "FAILED")
        }
    }

    suspend fun begin(vault: BitwardenVault, row: Long, kind: String, wire: JsonObject,
        stillCurrent: suspend () -> Boolean): Long = db.withTransaction {
        check(stillCurrent()) { "Pending item changed" }
        check(!dao.hasCreateReceipt(vault.id, row, kind)) {
            "Previous creation awaiting confirmation"
        }
        val account = wire.getValue("encryptedFor").jsonPrimitive.content
        val payload = buildJsonObject { put("receipt", fingerprint(account, wire)) }
        dao.insert(Op(vaultId = vault.id, entryId = row, itemType = kind, operationType = "CONFIRM_CREATE",
            targetType = Op.TARGET_CIPHER, payloadJson = payload.toString(), status = Op.STATUS_IN_PROGRESS))
    }

    suspend fun <T> send(id: Long?, post: suspend () -> T): T = try {
        post()
    } catch (e: java.io.IOException) {
        if (id != null && (e is java.net.UnknownHostException || e is java.net.ConnectException ||
                e is BitwardenApiFactory.UnsentCipherTimeout)) dao.cancel(id)
        throw e
    }

    suspend fun rejected(id: Long, code: Int) {
        // A timeout or a proxy failure cannot tell us whether the upstream committed.
        if (code in setOf(400, 401, 403, 404, 405, 413, 415, 422, 429)) dao.cancel(id)
    }

    suspend fun finish(id: Long) = dao.markCompleted(id)

    // A matching ciphertext with ambiguous ownership must not be imported as a second local row.
    data class Matches(val unique: Map<String, Op>, val deferred: Set<String>)

    suspend fun matches(vault: BitwardenVault, snapshot: BitwardenDownloadSnapshot, vaultKey: SymmetricCryptoKey): Matches {
        val pending = dao.pendingCreateReceipts(vault.id)
        if (pending.isEmpty()) return Matches(emptyMap(), emptySet())
        val incomplete = snapshot.unreadable.any { it.first == SyncIssueKind.CIPHER }
        val byDigest = pending.groupBy { op ->
            runCatching { Json.parseToJsonElement(op.payloadJson).jsonObject.getValue("receipt").jsonPrimitive.content }.getOrNull()
        }
        val wrappingKeyId = if (vaultKey.verifiedAccountId == snapshot.response.profile.id)
            BitwardenCipherKeyResolver.legacyWrappingKeyId(vaultKey) else null
        val found = mutableMapOf<String, MutableList<String>>()
        for (cipher in snapshot.response.ciphers) {
            if (!cipher.organizationId.isNullOrBlank() || cipher.deletedDate != null || cipher.edit == false ||
                cipher.viewPassword == false || cipher.revisionDate.isBlank() || !BitwardenCipherDocument.canProject(cipher)) continue
            val digest = runCatching { fingerprint(snapshot.response.profile.id, requireNotNull(cipher.sourceDocument), wrappingKeyId) }.getOrNull() ?: continue
            if (digest in byDigest) found.getOrPut(digest) { mutableListOf() }.add(cipher.id)
        }
        val unique = mutableMapOf<String, Op>()
        val deferred = mutableSetOf<String>()
        for ((digest, ids) in found) {
            val op = byDigest.getValue(digest).singleOrNull()
            if (incomplete || op == null || ids.size != 1) deferred.addAll(ids)
            else unique[ids.single()] = op
        }
        return Matches(unique, deferred)
    }

    /** Only after an explicit retry and a fresh authenticated read under the vault sync mutex.
     * A matching document (including trash or duplicates) keeps the receipt for normal reconciliation. */
    suspend fun retrySecureCreate(
        vault: BitwardenVault, operationId: Long, row: Long, snapshot: BitwardenDownloadSnapshot,
        vaultKey: SymmetricCryptoKey, current: () -> Boolean,
    ) {
        check(current() && snapshot.response.profile.id == vault.userId)
        check(snapshot.unreadable.none { it.first == SyncIssueKind.CIPHER })
        check(snapshot.cipherIds.isNotEmpty() || db.bitwardenVaultDao().countProjectedCipherIds(vault.id) == 0)
        val op = dao.pendingCreateReceipts(vault.id).single { it.id == operationId && it.entryId == row }
        val saved = Json.parseToJsonElement(op.payloadJson).jsonObject.getValue("receipt").jsonPrimitive.content
        check(Base64.getDecoder().decode(saved).size == 32)
        val account = snapshot.response.profile.id
        val hint = if (vaultKey.verifiedAccountId == account) BitwardenCipherKeyResolver.legacyWrappingKeyId(vaultKey) else null
        for (cipher in snapshot.response.ciphers) {
            if (!cipher.organizationId.isNullOrBlank()) continue
            val source = requireNotNull(cipher.sourceDocument)
            if (fingerprint(account, source, hint) == saved) return
            // An invalid envelope can change the digest of the very item we are looking for.
            // Do not infer absence from a sealed document that this account cannot open.
            if (BitwardenSealedCipher.isSealed(cipher)) {
                check(current() && !cipher.key.isNullOrBlank())
                BitwardenCipherKeyResolver.withCipherKey(cipher, vaultKey, "CreateReadback") { key ->
                    BitwardenCipherDocument.project(cipher, key)
                }
            }
        }
        db.withTransaction {
            val item = requireNotNull(db.secureItemDao().getItemById(row))
            check(item.bitwardenVaultId == vault.id && !item.isDeleted && item.bitwardenCipherId == null && kind(item) == op.itemType)
            check(current() && dao.getById(operationId) == op)
            dao.cancel(operationId)
            check(current())
        }
    }

    /** Inside the authenticated download transaction. A recovered row stays dirty so that
     * edits made offline and unfinished attachment uploads are reconciled by the update path. */
    suspend fun bind(op: Op, cipher: CipherApiResponse) {
        check(dao.getById(op.id) == op)
        val row = requireNotNull(op.entryId)
        when (op.itemType) {
            Op.ITEM_TYPE_PASSWORD -> {
                val entries = db.passwordEntryDao()
                val item = requireNotNull(entries.getPasswordEntryById(row))
                check(cipher.type == 5 && item.loginType.equals(takagi.ru.monica.data.model.LOGIN_TYPE_SSH_KEY, true) && item.bitwardenVaultId == op.vaultId && item.bitwardenCipherId == null && !item.isDeleted)
                entries.update(item.copy(bitwardenCipherId = cipher.id, bitwardenRevisionDate = cipher.revisionDate,
                    bitwardenCipherType = 5, bitwardenLocalModified = true))
            }
            Op.ITEM_TYPE_PASSKEY -> {
                val keys = db.passkeyDao()
                val item = requireNotNull(keys.getPasskeyByRecordId(row))
                check(cipher.type == 1 && item.bitwardenVaultId == op.vaultId && item.bitwardenCipherId == null && item.syncStatus != "REFERENCE")
                keys.update(item.copy(bitwardenCipherId = cipher.id, syncStatus = "PENDING"))
            }
            else -> {
                val items = db.secureItemDao()
                val item = requireNotNull(items.getItemById(row))
                check(item.bitwardenVaultId == op.vaultId && kind(item) == op.itemType)
                // An older client may already have downloaded this cipher as a separate row.
                // Keep both rows and the receipt until the user clears the synced cache.
                check(items.getByBitwardenCipherIdInVault(op.vaultId, cipher.id) == null) {
                    "Create conflict: cipher already bound to another local item"
                }
                items.update(acknowledge(item, item, cipher.id, cipher.revisionDate, false).copy(syncStatus = "PENDING"))
            }
        }
        finish(op.id)
    }
}
