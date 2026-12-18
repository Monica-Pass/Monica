package takagi.ru.monica.repository

import androidx.room.withTransaction
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import takagi.ru.monica.attachments.AttachmentContainer
import takagi.ru.monica.attachments.facade.AttachmentFacade
import takagi.ru.monica.attachments.model.AttachmentOwner
import takagi.ru.monica.attachments.model.AttachmentSource
import takagi.ru.monica.credentialexchange.*
import takagi.ru.monica.data.*
import takagi.ru.monica.data.model.PasskeyBindingCodec
import takagi.ru.monica.data.model.isSshKeyEntry
import takagi.ru.monica.keepass.*
import takagi.ru.monica.transfer.*
import takagi.ru.monica.util.TotpDataResolver
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.utils.CustomFieldBackupEntry
import java.util.Date
import java.util.UUID
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.data.bitwarden.BitwardenPendingOperation
import takagi.ru.monica.bitwarden.sync.syncViaCoordinator
import takagi.ru.monica.sync.SyncMode
import takagi.ru.monica.sync.SyncTrigger

internal suspend fun managerLocalRevision(repo: DatabaseManagerRepository): String {
    val passwords = repo.db.passwordEntryDao().getDeviceSyncLocalPasswords().sortedBy { it.id }
    val items = repo.db.secureItemDao().getDeviceSyncLocalItems().sortedBy { it.id }
    val categories = repo.db.categoryDao().getAllCategories().first().filter { it.mdbxDatabaseId == null && it.bitwardenVaultId == null }.sortedBy { it.id }
    val fields = passwords.map { it.id }.chunked(500).flatMap { repo.db.customFieldDao().getFieldsByEntryIds(it) }.sortedBy { it.id }
    val passkeys = repo.db.passkeyDao().getAllPasskeysSync().filter(ImportDestination.Local::contains).sortedBy { it.id }
    val attachments = passwords.map { it.id }.chunked(500).flatMap { repo.db.attachmentDao().getActiveByParents(it) } +
        items.map { it.id }.chunked(500).flatMap { repo.db.attachmentDao().getActiveBySecureItems(it) }
    val bytes = listOf(passwords, items, categories, fields, passkeys, attachments.sortedBy { it.id }).toString().toByteArray()
    return try { java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) } }
    finally { bytes.fill(0) }
}

internal suspend fun managerPreflightPortable(repo: DatabaseManagerRepository, source: DatabaseManagerLocation,
    row: MdbxStructureNode, target: DatabaseManagerLocation, copy: Boolean) {
    when (source.database.kind) {
        ImportDestinationKind.BITWARDEN -> {
            val id = row.id.substringAfter(':').toLongOrNull() ?: error("Unsupported Bitwarden source")
            when {
                row.id.startsWith("password:") -> takagi.ru.monica.bitwarden.service.BitwardenTransferGuard.requirePortable(repo.context, requireNotNull(repo.db.passwordEntryDao().getPasswordEntryById(id)), target.database.bitwardenId, copy)
                row.id.startsWith("item:") -> takagi.ru.monica.bitwarden.service.BitwardenTransferGuard.requirePortable(repo.context, requireNotNull(repo.db.secureItemDao().getItemById(id)), target.database.bitwardenId, copy)
                else -> error("Unsupported Bitwarden transfer source")
            }
        }
        ImportDestinationKind.MDBX -> {
            val value = repo.mdbx.managerCapture(source.database.databaseId, row.id)
            try {
                check(value.summary.version == 1u && value.labels.isEmpty()) { "This native schema or label cannot be transferred losslessly to another format. Choose an MDBX destination." }
                val allowed = setOf("kind", "monica_entry_id", "room_id", "password_group_id", "website", "username", "app_package_name", "app_name",
                    "password_plain", "monica_password_encoding", "notes", "sort_order", "is_favorite", "created_at", "category_id", "mdbx_folder_id", "bound_note_room_id", "bound_note_entry_id",
                    "login_type", "sso_provider", "is_archived", "ssh_key_data", "authenticator_key", "passkey_bindings", "custom_fields", "bitwarden_mode", "keepass_mode",
                    "email", "wifi_metadata", "phone", "address_line", "city", "state", "zip_code", "country", "credit_card_number_plain",
                    "credit_card_holder", "credit_card_expiry", "credit_card_cvv_plain", "item_data", "image_paths", "bound_password_entry_id")
                val raw = JSONObject(value.payload)
                val known = raw.keys().asSequence().all { it in allowed } && (!raw.has("custom_fields") ||
                    raw.optJSONArray("custom_fields")?.let { rows -> (0 until rows.length()).all { index ->
                        val field = rows.optJSONObject(index) ?: return@all false
                        field.keys().asSequence().all { it in setOf("title", "value", "is_protected", "sort_order") } &&
                            field.opt("title") is String && field.opt("value") is String &&
                            (!field.has("is_protected") || field.opt("is_protected") is Boolean)
                    } } == true)
                check(known) { "The entry contains fields unknown to the destination format. Its source is unchanged." }
            } finally { value.clear() }
        }
        ImportDestinationKind.KEEPASS -> {
            val entry = repo.keepass.openNativeBrowser(source.database.databaseId).getOrThrow().entries.single { it.identity.entryUuid.toString() == row.id }
            val walletPayload = entry.kind == KeePassNativeEntryKind.UNKNOWN &&
                entry.field("MonicaItemType")?.rawValue in setOf("BILLING_ADDRESS", "PAYMENT_ACCOUNT") &&
                entry.field("MonicaItemData")?.isProtected == true
            if (entry.kind == KeePassNativeEntryKind.PASSWORD) KeePassPortableFields.requireProjectable(entry)
            check(walletPayload || entry.kind in setOf(KeePassNativeEntryKind.PASSWORD, KeePassNativeEntryKind.TOTP, KeePassNativeEntryKind.NOTE,
                KeePassNativeEntryKind.BANK_CARD, KeePassNativeEntryKind.DOCUMENT)) { "This native entry type requires a KeePass destination." }
            check(entry.history.isEmpty() && entry.customData.isEmpty() && entry.customIcon == null &&
                entry.customIconUuid == null && entry.tags.isEmpty() && entry.times?.expires != true &&
                (entry.autoType == null || entry.autoType == app.keemobile.kotpass.models.AutoTypeData(enabled = true)) &&
                entry.fields.none { it.rawValue.contains("{REF:", true) } &&
                entry.overrideUrl.isEmpty() && entry.foregroundColor == null && entry.backgroundColor == null) {
                "KeePass history or native presentation metadata cannot be represented by this destination. Choose KeePass to preserve it."
            }
        }
        else -> Unit
    }
}

internal fun managerInboundReferenceIndex(vararg indexes: Map<String, Set<String>>): Map<String, Set<String>> {
    val inbound = mutableMapOf<String, MutableSet<String>>()
    indexes.forEach { index ->
        index.forEach { (sourceKey, references) ->
            references.forEach { targetKey -> inbound.getOrPut(targetKey) { mutableSetOf() } += sourceKey }
        }
    }
    return inbound
}

internal suspend fun managerPreflightNativeTransfer(repo: DatabaseManagerRepository,
    source: DatabaseManagerLocation, target: DatabaseManagerLocation, row: MdbxStructureNode) {
    when (source.database.kind) {
        ImportDestinationKind.MDBX -> repo.mdbx.managerCapture(source.database.databaseId, row.id).clear()
        ImportDestinationKind.KEEPASS -> {
            if (source.database == target.database) return
            val entry = repo.keepass.openNativeBrowser(source.database.databaseId).getOrThrow().entries.single {
                it.identity.entryUuid.toString() == row.id
            }
            check(entry.fields.none { it.rawValue.contains("{REF:", true) } &&
                entry.history.none { version -> version.fields.any { it.rawValue.contains("{REF:", true) } }) {
                "This entry references other records. Transfer it within its current database to preserve these references."
            }
        }
        else -> error("Unsupported native transfer")
    }
}

internal suspend fun managerPreflightNativeTransferBindings(repo: DatabaseManagerRepository,
    source: DatabaseManagerLocation, nodes: List<MdbxStructureNode>) {
    val selectedKeys = nodes.filter { it.type == MdbxStructureNodeType.ENTRY }.map { it.id }.toSet()
    if (selectedKeys.isEmpty()) return
    val referenceReason = "This entry references other records. Move it within its database to retain references."
    val references = mutableMapOf<String, MutableSet<String>>()
    val selectedPasswordKeys = mutableSetOf<String>()
    val selectedTotpKeys = mutableSetOf<String>()
    var hasUnreadableTotp = false

    fun reference(value: String?): String? = value?.trim()?.takeIf { it.isNotEmpty() }
    fun payloadReference(payload: JSONObject, key: String): String? {
        val value = payload.opt(key) ?: return null
        if (value == JSONObject.NULL) return null
        return reference(value.toString())
    }
    fun payloadText(payload: JSONObject, key: String): String? {
        val value = payload.opt(key) ?: return null
        if (value == JSONObject.NULL) return null
        return value.toString()
    }
    fun addReference(sourceKey: String?, targetKey: String?) {
        if (sourceKey == null || targetKey == null) return
        references.getOrPut(sourceKey) { mutableSetOf() } += targetKey
    }
    fun addRoomReference(sourceKey: String?, raw: String?, keyByRoomId: Map<Long, String>, unresolved: String,
        zeroIsAbsent: Boolean = true) {
        val value = raw?.trim()
        if (value == null || value.isEmpty() || value == "null" || (zeroIsAbsent && value == "0")) return
        val roomId = value.toLongOrNull()
        addReference(sourceKey, if (roomId == null) unresolved else keyByRoomId[roomId] ?: unresolved)
    }
    fun addPasskeyBindings(sourceKey: String?, raw: String?, passkeyKeyByCredential: Map<String, String>) {
        if (sourceKey == null || raw == null || raw.isBlank()) return
        val bindings = PasskeyBindingCodec.decodeList(raw)
        if (bindings.isEmpty() && raw.trim() != "[]") addReference(sourceKey, "unresolved-passkey")
        else bindings.forEach { binding ->
            addReference(sourceKey, passkeyKeyByCredential[binding.credentialId] ?: "unresolved-passkey")
        }
    }

    when (source.database.kind) {
        ImportDestinationKind.MDBX -> {
            val databaseId = source.database.databaseId
            val storedEntries = repo.mdbx.readStoredEntries(databaseId).filterNot { it.deleted }
            val nativeObjectByLogical = mutableMapOf<String, String>()
            val nativeObjectIds = mutableSetOf<String>()
            val passkeyKeyByCredential = mutableMapOf<String, String>()
            storedEntries.forEach { stored ->
                val native = MdbxNativeReference.decode(stored.nativeRef) ?: return@forEach
                nativeObjectByLogical[stored.entryId] = native.objectId
                nativeObjectIds += native.objectId
                if (stored.entryType == "passkey") {
                    val credential = payloadReference(JSONObject(stored.payloadJson), "credential_id")
                    if (credential != null) passkeyKeyByCredential[credential] = native.objectId
                }
            }
            fun roomKey(logicalId: String?, nativeRef: String?): String? =
                MdbxNativeReference.decode(nativeRef)?.objectId
                    ?: logicalId?.let { nativeObjectByLogical[it] ?: it.takeIf { id -> id in nativeObjectIds } }
            val roomPasswords = repo.db.passwordEntryDao().getAllByMdbxDatabaseIdSync(databaseId)
                .filterNot { it.isDeleted }
            val passwordKeyByRoomId = roomPasswords.mapNotNull { row ->
                roomKey(row.replicaGroupId, row.mdbxNativeRef)?.let { row.id to it }
            }.toMap()
            val roomItems = repo.db.secureItemDao().getAllItemsIncludingArchived().first()
                .filter { it.mdbxDatabaseId == databaseId }
            val itemKeyByRoomId = roomItems.mapNotNull { row ->
                roomKey(row.replicaGroupId, row.mdbxNativeRef)?.let { row.id to it }
            }.toMap()

            storedEntries.forEach { stored ->
                val native = MdbxNativeReference.decode(stored.nativeRef) ?: return@forEach
                val key = native.objectId
                val payload = JSONObject(stored.payloadJson)
                addReference(key, payloadReference(payload, "bound_note_entry_id"))
                addRoomReference(key, payload.opt("bound_note_room_id")?.toString(), itemKeyByRoomId,
                    "unresolved-note", zeroIsAbsent = false)
                addPasskeyBindings(key, payloadText(payload, "passkey_bindings"), passkeyKeyByCredential)
                addReference(key, payloadReference(payload, "bound_password_entry_id"))
                when (stored.entryType) {
                    "login", "password" -> if (key in selectedKeys) selectedPasswordKeys += key
                    "totp" -> {
                        if (key in selectedKeys) selectedTotpKeys += key
                        val itemData = payloadText(payload, "item_data")
                        if (itemData == null || itemData.isBlank()) {
                            hasUnreadableTotp = true
                        } else {
                            val data = try { JSONObject(itemData) } catch (_: Exception) { null }
                            if (data == null) hasUnreadableTotp = true
                            else addRoomReference(key, data.opt("boundPasswordId")?.toString(), passwordKeyByRoomId, "unresolved-password")
                        }
                    }
                    else -> Unit
                }
            }
            roomPasswords.forEach { row ->
                val key = roomKey(row.replicaGroupId, row.mdbxNativeRef) ?: return@forEach
                addRoomReference(key, row.boundNoteId?.toString(), itemKeyByRoomId, "unresolved-note")
                addRoomReference(key, row.ssoRefEntryId?.toString(), passwordKeyByRoomId, "unresolved-password")
                addPasskeyBindings(key, row.passkeyBindings, passkeyKeyByCredential)
            }
            repo.db.passkeyDao().getAllPasskeysSync().filter { it.mdbxDatabaseId == databaseId }.forEach { row ->
                val key = passkeyKeyByCredential[row.credentialId]
                    ?: MdbxNativeReference.decode(row.mdbxNativeRef)?.objectId ?: return@forEach
                addRoomReference(key, row.boundPasswordId?.toString(), passwordKeyByRoomId, "unresolved-password")
            }
        }
        ImportDestinationKind.KEEPASS -> {
            val databaseId = source.database.databaseId
            val native = repo.keepass.openNativeBrowser(databaseId).getOrThrow()
            val passkeyKeyByCredential = native.entries.filter { it.kind == KeePassNativeEntryKind.PASSKEY }
                .mapNotNull { entry ->
                    reference(entry.field(KeePassCompatibilityFieldNames.FIELD_MONICA_PASSKEY_CREDENTIAL_ID)?.rawValue)
                        ?.let { it to entry.identity.entryUuid.toString() }
                }.toMap()
            val roomPasswords = repo.db.passwordEntryDao().getPasswordEntriesByKeePassDatabaseSync(databaseId)
            val passwordKeyByRoomId = roomPasswords.mapNotNull { row ->
                row.keepassEntryUuid?.let { row.id to it }
            }.toMap()
            val roomItems = repo.db.secureItemDao().getByKeePassDatabaseIdSync(databaseId)
            val itemKeyByRoomId = roomItems.mapNotNull { row ->
                row.keepassEntryUuid?.let { row.id to it }
            }.toMap()

            native.entries.filterNot { it.isInRecycleBin }.forEach { entry ->
                val key = entry.identity.entryUuid.toString()
                when (entry.kind) {
                    KeePassNativeEntryKind.PASSWORD -> {
                        if (key in selectedKeys) selectedPasswordKeys += key
                        addReference(key, reference(entry.field(KeePassCompatibilityFieldNames.FIELD_MONICA_SSO_REF_ENTRY_UUID)?.rawValue))
                        addRoomReference(key, entry.field(KeePassCompatibilityFieldNames.FIELD_MONICA_SSO_REF_ENTRY_ID)?.rawValue,
                            passwordKeyByRoomId, "unresolved-password")
                        addReference(key, reference(entry.field(KeePassCompatibilityFieldNames.FIELD_MONICA_BOUND_NOTE_UUID)?.rawValue))
                        addRoomReference(key, entry.field(KeePassCompatibilityFieldNames.FIELD_MONICA_BOUND_NOTE_ID)?.rawValue,
                            itemKeyByRoomId, "unresolved-note")
                        addPasskeyBindings(key, entry.field(KeePassCompatibilityFieldNames.FIELD_MONICA_PASSKEY_BINDINGS)?.rawValue,
                            passkeyKeyByCredential)
                    }
                    KeePassNativeEntryKind.TOTP -> {
                        if (key in selectedKeys) selectedTotpKeys += key
                        val bindingData = listOfNotNull(
                            entry.field(KeePassCompatibilityFieldNames.FIELD_MONICA_ITEM_DATA)?.rawValue,
                            entry.field(KeePassCompatibilityFieldNames.FIELD_MONICA_TOTP_DATA)?.rawValue,
                        )
                        bindingData.forEach { raw ->
                            val data = try { JSONObject(raw) } catch (_: Exception) { null }
                            if (data == null) hasUnreadableTotp = true
                            else addRoomReference(key, data.opt("boundPasswordId")?.toString(), passwordKeyByRoomId, "unresolved-password")
                        }
                    }
                    else -> Unit
                }
            }
            roomPasswords.forEach { row ->
                val key = row.keepassEntryUuid ?: return@forEach
                addRoomReference(key, row.boundNoteId?.toString(), itemKeyByRoomId, "unresolved-note")
                addRoomReference(key, row.ssoRefEntryId?.toString(), passwordKeyByRoomId, "unresolved-password")
                addPasskeyBindings(key, row.passkeyBindings, passkeyKeyByCredential)
            }
            repo.db.passkeyDao().getAllPasskeysSync().filter { it.keepassDatabaseId == databaseId }.forEach { row ->
                val key = passkeyKeyByCredential[row.credentialId] ?: return@forEach
                addRoomReference(key, row.boundPasswordId?.toString(), passwordKeyByRoomId, "unresolved-password")
            }
        }
        else -> error("Unsupported native transfer")
    }

    if (hasUnreadableTotp && (selectedPasswordKeys.isNotEmpty() || selectedTotpKeys.isNotEmpty())) {
        check(false) { referenceReason }
    }
    val inbound = managerInboundReferenceIndex(references)
    selectedKeys.forEach { key ->
        if (references[key].orEmpty().isNotEmpty() || inbound[key].orEmpty().isNotEmpty()) check(false) { referenceReason }
    }
}

internal suspend fun managerPreflightTransferBindings(repo: DatabaseManagerRepository,
    source: DatabaseManagerLocation, target: DatabaseManagerLocation, nodes: List<MdbxStructureNode>,
    snapshot: DatabaseExportSnapshot, copy: Boolean) {
    val selectedKeys = nodes.filter { it.type == MdbxStructureNodeType.ENTRY }.map { it.id }.toSet()
    if (selectedKeys.isEmpty()) return
    // A same-store folder move keeps every Room id and native identity in place.
    if (source.database == target.database && !copy) return
    val crossFormat = source.database.kind != target.database.kind
    val nativeIdentityPreservingMove = !copy && !crossFormat && source.database == target.database &&
        source.database.kind in setOf(ImportDestinationKind.MDBX, ImportDestinationKind.KEEPASS)
    val referenceReason = "This entry references other records. Copy its embedded content first, or use a database with the same format."

    val nativeObjectByLogical = mutableMapOf<String, String>()
    val nativePasskeyObjectByCredential = mutableMapOf<String, String>()
    val nativeBoundPasswordByItemObject = mutableMapOf<String, String>()
    val nativeBoundPasswordByPasskeyObject = mutableMapOf<String, String>()
    val nativeBoundNoteByPasswordObject = mutableMapOf<String, String>()
    val nativeBoundNoteRoomIdByPasswordObject = mutableMapOf<String, Long>()
    if (source.database.kind == ImportDestinationKind.MDBX) {
        repo.mdbx.readStoredEntries(source.database.databaseId).forEach { stored ->
            if (stored.deleted) return@forEach
            val reference = MdbxNativeReference.decode(stored.nativeRef) ?: return@forEach
            nativeObjectByLogical[stored.entryId] = reference.objectId
            val payload = JSONObject(stored.payloadJson)
            when (stored.entryType) {
                "passkey" -> payload.optString("credential_id").takeIf { it.isNotBlank() }?.let {
                    nativePasskeyObjectByCredential[it] = reference.objectId
                    nativeBoundPasswordByPasskeyObject[reference.objectId] = payload.optString("bound_password_entry_id")
                }
                "totp" -> nativeBoundPasswordByItemObject[reference.objectId] = payload.optString("bound_password_entry_id")
                "login", "password" -> {
                    nativeBoundNoteByPasswordObject[reference.objectId] = payload.optString("bound_note_entry_id")
                    nativeBoundNoteRoomIdByPasswordObject[reference.objectId] = payload.optLong("bound_note_room_id", 0L)
                }
            }
        }
    } else if (source.database.kind == ImportDestinationKind.KEEPASS) {
        repo.keepass.openNativeBrowser(source.database.databaseId).getOrThrow().entries
            .filter { it.kind == KeePassNativeEntryKind.PASSKEY }.forEach { entry ->
                val credential = entry.field(KeePassCompatibilityFieldNames.FIELD_MONICA_PASSKEY_CREDENTIAL_ID)?.rawValue
                    ?.takeIf { it.isNotBlank() } ?: return@forEach
                nativePasskeyObjectByCredential[credential] = entry.identity.entryUuid.toString()
            }
    }

    fun passwordKey(value: PasswordEntry): String? = when (source.database.kind) {
        ImportDestinationKind.MDBX -> value.replicaGroupId?.let { nativeObjectByLogical[it] }
        ImportDestinationKind.KEEPASS -> value.keepassEntryUuid
        else -> "password:${value.id}"
    }
    fun itemKey(value: SecureItem): String? = when (source.database.kind) {
        ImportDestinationKind.MDBX -> value.replicaGroupId?.let { nativeObjectByLogical[it] }
        ImportDestinationKind.KEEPASS -> value.keepassEntryUuid
        else -> "item:${value.id}"
    }
    fun passkeyKey(value: PasskeyEntry): String? = when (source.database.kind) {
        ImportDestinationKind.MDBX -> nativePasskeyObjectByCredential[value.credentialId]
        ImportDestinationKind.KEEPASS -> nativePasskeyObjectByCredential[value.credentialId]
        else -> "passkey:${value.id}"
    }

    val walletTarget = target.database.bitwardenId
    check(snapshot.secureItems.none { itemKey(it) in selectedKeys && (!target.database.supportsWalletItem(it.itemType) ||
        (walletTarget != null && source.database != target.database &&
            !takagi.ru.monica.bitwarden.repository.BitwardenRepository.getInstance(repo.context).canTransferWallet(walletTarget, it))) }) {
        repo.context.getString(takagi.ru.monica.R.string.transfer_unsupported_records)
    }

    val passwordKeyByRoomId = snapshot.passwords.mapNotNull { value -> passwordKey(value)?.let { value.id to it } }.toMap()
    val itemKeyByRoomId = snapshot.secureItems.mapNotNull { value -> itemKey(value)?.let { value.id to it } }.toMap()
    val passkeyKeyByRoomId = snapshot.passkeys.mapNotNull { value -> passkeyKey(value)?.let { value.id to it } }.toMap()
    val passkeyKeyByCredential = snapshot.passkeys.mapNotNull { value -> passkeyKey(value)?.let { value.credentialId to it } }.toMap()
    val passwordKeyByNativeObject = snapshot.passwords.mapNotNull { value ->
        val key = passwordKey(value)
        val objectId = value.replicaGroupId?.let { nativeObjectByLogical[it] }
        if (key == null || objectId == null) null else objectId to key
    }.toMap()
    val itemKeyByNativeObject = snapshot.secureItems.mapNotNull { value ->
        val key = itemKey(value)
        val objectId = value.replicaGroupId?.let { nativeObjectByLogical[it] }
        if (key == null || objectId == null) null else objectId to key
    }.toMap()

    val passwordReferences = mutableMapOf<String, MutableSet<String>>()
    val passwordBindingReferences = mutableMapOf<String, MutableSet<String>>()
    val passwordNoteReferences = mutableMapOf<String, MutableSet<String>>()
    val itemReferences = mutableMapOf<String, MutableSet<String>>()
    val passkeyReferences = mutableMapOf<String, MutableSet<String>>()
    fun addReference(index: MutableMap<String, MutableSet<String>>, key: String?, reference: String?) {
        if (key == null || reference.isNullOrBlank()) return
        index.getOrPut(key) { mutableSetOf() } += reference
    }

    snapshot.passwords.filterNot { it.isDeleted }.forEach { value ->
        val key = passwordKey(value) ?: return@forEach
        value.boundNoteId?.let { noteId ->
            val noteKey = itemKeyByRoomId[noteId] ?: "unresolved-note"
            addReference(passwordReferences, key, noteKey)
            addReference(passwordNoteReferences, key, noteKey)
        }
        value.ssoRefEntryId?.let { passwordId ->
            val targetKey = passwordKeyByRoomId[passwordId] ?: "unresolved-password"
            addReference(passwordReferences, key, targetKey)
            addReference(passwordBindingReferences, key, targetKey)
        }
        val bindings = PasskeyBindingCodec.decodeList(value.passkeyBindings)
        if (bindings.isEmpty() && value.passkeyBindings.isNotBlank() && value.passkeyBindings.trim() != "[]") {
            addReference(passwordReferences, key, "unresolved-passkey")
            addReference(passwordBindingReferences, key, "unresolved-passkey")
        } else {
            bindings.forEach { binding ->
                val targetKey = passkeyKeyByCredential[binding.credentialId] ?: "unresolved-passkey"
                addReference(passwordReferences, key, targetKey)
                addReference(passwordBindingReferences, key, targetKey)
            }
        }
    }
    var hasUnreadableTotp = false
    val selectedTotpKeys = mutableSetOf<String>()
    snapshot.secureItems.filter { it.itemType == ItemType.TOTP && !it.isDeleted }.forEach { value ->
        val key = itemKey(value) ?: return@forEach
        if (key in selectedKeys) selectedTotpKeys += key
        val data = TotpDataResolver.parseStoredItemData(value.itemData, fallbackIssuer = value.title,
            decryptIfNeeded = repo.security::decryptDataIfMonicaCiphertext)
        if (data == null) {
            hasUnreadableTotp = true
            return@forEach
        }
        data.boundPasswordId?.let { passwordId ->
            addReference(itemReferences, key, passwordKeyByRoomId[passwordId] ?: "unresolved-password")
        }
    }
    val selectedPasswordKeys = selectedKeys.intersect(passwordKeyByRoomId.values)
    if (hasUnreadableTotp && (selectedPasswordKeys.isNotEmpty() || selectedTotpKeys.isNotEmpty())) {
        check(false) { referenceReason }
    }
    snapshot.passkeys.forEach { value ->
        val key = passkeyKey(value) ?: return@forEach
        value.boundPasswordId?.let { passwordId ->
            addReference(passkeyReferences, key, passwordKeyByRoomId[passwordId] ?: "unresolved-password")
        }
    }

    // MDBX keeps local foreign keys outside the portable item_data projection. Supplement
    // the snapshot graph with those native references; never infer them with JSON SQL.
    nativeBoundNoteByPasswordObject.forEach { (objectId, noteObjectId) ->
        val key = passwordKeyByNativeObject[objectId] ?: return@forEach
        if (noteObjectId.isNotBlank() && noteObjectId != "null") {
            addReference(passwordReferences, key, noteObjectId)
            addReference(passwordNoteReferences, key, noteObjectId)
        }
    }
    nativeBoundNoteRoomIdByPasswordObject.forEach { (objectId, noteRoomId) ->
        val key = passwordKeyByNativeObject[objectId] ?: return@forEach
        if (noteRoomId > 0L) {
            val noteKey = itemKeyByRoomId[noteRoomId] ?: "unresolved-note"
            addReference(passwordReferences, key, noteKey)
            addReference(passwordNoteReferences, key, noteKey)
        }
    }
    nativeBoundPasswordByItemObject.forEach { (objectId, passwordObjectId) ->
        val key = itemKeyByNativeObject[objectId] ?: return@forEach
        if (passwordObjectId.isNotBlank() && passwordObjectId != "null") {
            addReference(itemReferences, key, passwordObjectId)
        }
    }
    nativeBoundPasswordByPasskeyObject.forEach { (objectId, passwordObjectId) ->
        if (passwordObjectId.isNotBlank() && passwordObjectId != "null") {
            addReference(passkeyReferences, objectId, passwordObjectId)
        }
    }
    snapshot.passwords.map { it.id }.chunked(500).flatMap { repo.db.passkeyDao().getByBoundPasswordIds(it) }
        .forEach { value ->
            val key = passkeyKeyByRoomId[value.id] ?: return@forEach
            value.boundPasswordId?.let { passwordId ->
                addReference(passkeyReferences, key, passwordKeyByRoomId[passwordId] ?: "unresolved-password")
            }
        }
    if (source.database.kind == ImportDestinationKind.KEEPASS) {
        repo.db.passkeyDao().getAllPasskeysSync().filter { it.keepassDatabaseId == source.database.databaseId }
            .forEach { value ->
                val key = passkeyKey(value) ?: return@forEach
                value.boundPasswordId?.let { passwordId ->
                    addReference(passkeyReferences, key, passwordKeyByRoomId[passwordId] ?: "unresolved-password")
                }
            }
    }

    val inboundPasswordReferences = managerInboundReferenceIndex(
        itemReferences, passkeyReferences, passwordBindingReferences)
    val inboundNoteReferences = managerInboundReferenceIndex(passwordNoteReferences)
    val selectedNoteKeys = snapshot.secureItems.filter { it.itemType == ItemType.NOTE }
        .mapNotNull { itemKey(it) }.filter { it in selectedKeys }.toSet()

    fun blocked() { check(false) { referenceReason } }
    selectedKeys.forEach { key ->
        val outbound = passwordReferences[key].orEmpty()
        val inbound = inboundPasswordReferences[key].orEmpty()
        if ((outbound.isNotEmpty() || inbound.isNotEmpty()) &&
            (!nativeIdentityPreservingMove || outbound.any { it !in selectedKeys } || inbound.any { it !in selectedKeys })) blocked()
        val boundItem = itemReferences[key].orEmpty()
        if (boundItem.isNotEmpty() &&
            (!nativeIdentityPreservingMove || boundItem.any { it !in selectedKeys })) blocked()
        val boundPasskey = passkeyReferences[key].orEmpty()
        if (boundPasskey.isNotEmpty() &&
            (!nativeIdentityPreservingMove || boundPasskey.any { it !in selectedKeys })) blocked()
        if (key in selectedNoteKeys && !copy) {
            val referencingPasswords = inboundNoteReferences[key].orEmpty()
            if (referencingPasswords.isNotEmpty() &&
                (!nativeIdentityPreservingMove || referencingPasswords.any { it !in selectedKeys })) blocked()
        }
    }
}

internal suspend fun managerMoveLocal(repo: DatabaseManagerRepository, row: MdbxStructureNode, folderId: String?) {
    repo.db.withTransaction {
        check(SessionManager.isUnlocked.value) { "The vault is locked." }
        val id = row.id.substringAfter(':').toLong()
        when (row.id.substringBefore(':')) {
            "password" -> {
                val value = requireNotNull(repo.db.passwordEntryDao().getPasswordEntryById(id))
                check(ImportDestination.Local.contains(value) && !value.isDeleted)
                repo.db.passwordEntryDao().updatePasswordEntry(value.copy(categoryId = repo.localDestinationCategory(folderId)))
            }
            "item" -> {
                val value = requireNotNull(repo.db.secureItemDao().getItemById(id))
                check(ImportDestination.Local.contains(value) && !value.isDeleted)
                repo.db.secureItemDao().updateItem(value.copy(categoryId = repo.localDestinationCategory(folderId)))
            }
            "passkey" -> {
                val value = requireNotNull(repo.db.passkeyDao().getPasskeyByRecordId(id))
                check(ImportDestination.Local.contains(value))
                repo.db.passkeyDao().update(value.copy(categoryId = repo.localDestinationCategory(folderId)))
            }
            else -> error("Unsupported record type")
        }
    }
}

/** Shared backup/import codecs keep extended credentials and attachment handling consistent. */
internal suspend fun managerTransferPortable(repo: DatabaseManagerRepository, source: DatabaseManagerLocation,
    target: DatabaseManagerLocation, row: MdbxStructureNode, copy: Boolean, batch: DatabaseManagerTransferContext) {
    if (source.database == ImportDestination.Local && target.database.kind == ImportDestinationKind.MDBX &&
        row.id.startsWith("passkey:")) {
        val transfer = PasskeyMdbxTransfer(repo.context)
        val recordId = row.id.substringAfter(':').toLong()
        transfer.transfer(recordId, target.database.databaseId, target.folderId, copy, acknowledgeResult = true)
        return
    }
    managerPreflightPortable(repo, source, row, target, copy)
    val appGeneration = SessionManager.lockGeneration.value
    val bw = takagi.ru.monica.bitwarden.repository.BitwardenRepository.getInstance(repo.context)
    val generations = listOfNotNull(source.database.bitwardenId, target.database.bitwardenId).associateWith(bw::getVaultSessionGeneration)
    fun checkSessions() {
        check(SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == appGeneration &&
            generations.all { (id, generation) -> bw.isVaultUnlocked(id) && bw.getVaultSessionGeneration(id) == generation }) {
            "The vault session changed. The source was retained."
        }
    }
    val loader = DatabaseExportSnapshotLoader(repo.context)
    val sourceRevision = repo.browse(source).revision
    val snapshot = batch.portableSnapshot?.takeIf { batch.portableSnapshotRevision == sourceRevision }
        ?: loader.forManager(source.database, BackupPreferences()).also {
            batch.portableSnapshot = it
            batch.portableSnapshotRevision = sourceRevision
        }
    val logicalId = if (source.database.mdbxId != null) {
        JSONObject(repo.mdbx.nativeObject(source.database.databaseId, row.id).payload).optString("monica_entry_id").ifBlank { row.id }
    } else row.id
    fun passwordId(value: PasswordEntry) = when (source.database.kind) {
        ImportDestinationKind.LOCAL, ImportDestinationKind.BITWARDEN -> "password:${value.id}"
        ImportDestinationKind.MDBX -> value.replicaGroupId
        else -> value.keepassEntryUuid
    }
    fun itemId(value: SecureItem) = when (source.database.kind) {
        ImportDestinationKind.LOCAL, ImportDestinationKind.BITWARDEN -> "item:${value.id}"
        ImportDestinationKind.MDBX -> value.replicaGroupId
        else -> value.keepassEntryUuid
    }
    val password = snapshot.passwords.singleOrNull { passwordId(it) == logicalId && !it.isDeleted }
    val historyDao = repo.db.passwordHistoryDao()
    val history = if (password != null && source.database.kind in setOf(ImportDestinationKind.LOCAL, ImportDestinationKind.BITWARDEN))
        historyDao.getHistoryByEntryIdSync(password.id) else emptyList()
    if (history.isNotEmpty()) check(target.database.kind == ImportDestinationKind.LOCAL ||
        (target.database.bitwardenId != null && history.size <= takagi.ru.monica.bitwarden.service.BitwardenPasswordHistory.MAX_ENTRIES)) {
        repo.context.getString(takagi.ru.monica.R.string.transfer_unsupported_records)
    }
    val item = snapshot.secureItems.singleOrNull { itemId(it) == logicalId && !it.isDeleted }
    check(password != null || item != null) { "This type cannot be converted losslessly. Use a destination with the same database format." }
    if (password != null) check(password.boundNoteId == null && password.passkeyBindings.isBlank() && password.ssoRefEntryId == null) {
        "This entry references other records. Copy its embedded content first, or use a database with the same format."
    }
    if (item != null) check(item.imagePaths.isBlank() || item.imagePaths == "[]") {
        "This entry has legacy image references. Convert them to attachments before transferring between formats."
    }
    if (item != null && source.database.keepassId != null) {
        val native = repo.keepass.openNativeBrowser(source.database.databaseId).getOrThrow().entries.single { it.identity.entryUuid.toString() == row.id }
        // Older writers emitted these literal defaults; missing fields now carry the
        // same meaning. Every other native field still requires an exact match.
        val portableFields = repo.kdbx.buildSecureItemEntry(item).fields
        val legacyDefaults = mapOf("MonicaImagePaths" to "", "MonicaIsFavorite" to "false")
        val otp = takagi.ru.monica.keepass.KeePassTotpCodec
        val nativeUri = native.fields.singleOrNull { it.name == otp.FIELD_OTP && it.isProtected }?.rawValue
        val legacyOtpNames = if (item.itemType == ItemType.TOTP && nativeUri != null &&
            portableFields[otp.FIELD_OTP]?.content == nativeUri &&
            native.fields.any { it.name == "MonicaItemData" && it.isProtected }) {
            otp.previousSha2TrayFields(nativeUri).takeIf { profile ->
                profile.all { (name, expected) -> native.fields.any { field ->
                    field.name == name && field.rawValue == expected && field.isProtected == otp.isSecretField(name)
                } }
            }?.keys.orEmpty()
        } else emptySet()
        check(native.fields.all { field ->
            val rebuilt = portableFields[field.name]
            when {
                field.name == "MonicaSecureItemId" -> true // source-local database identity
                rebuilt == null -> field.name in legacyOtpNames || (!field.isProtected && legacyDefaults[field.name] == field.rawValue)
                else -> rebuilt.content == field.rawValue &&
                    (!field.isProtected || rebuilt is app.keemobile.kotpass.models.EntryValue.Encrypted)
            }
        }) {
            "This entry has native fields that cannot be transferred losslessly. Choose a KeePass destination."
        }
    }
    val nativeCapture = if (!copy && source.database.mdbxId != null) repo.mdbx.managerCapture(source.database.databaseId, row.id) else null
    val keepassRevision = if (source.database.keepassId != null) {
        val native = repo.keepass.openNativeBrowser(source.database.databaseId).getOrThrow()
        check(native.sourceRevision.sha256 == sourceRevision) { "The source changed; refresh before transferring." }
        KeePassTransferReferences.requireTransfer(native, setOf(UUID.fromString(row.id)), !copy)
        native.sourceRevision.sha256
    } else null
    val sourceOwner = password?.let { AttachmentOwner.password(it.id) } ?: AttachmentOwner.secureItem(item!!.id)
    val assets = snapshot.attachments.filter { it.owner == sourceOwner }
    item?.let { walletFaceAttachment(it.itemType, it.itemData, repo.security::decryptDataIfMonicaCiphertext) }?.let { name ->
        check(assets.count { it.fileName == name } == 1) {
            repo.context.getString(takagi.ru.monica.R.string.transfer_unsupported_records)
        }
    }
    check(assets.sumOf { it.sizeBytes } <= 64L * 1024 * 1024) { "Attachments exceed the safe transfer limit (64 MiB)." }
    val attachmentBytes = mutableListOf<Pair<ExportAttachment, ByteArray>>()
    var sourceCommitted = false
    try {
        // A later deletion capture must never authorize removing newer data than the copied snapshot.
        check(repo.browse(source).revision == sourceRevision) { "The source changed. Refresh and select again." }
        // Validate all attachment bytes before creating a destination entry.
        assets.forEach { attachmentBytes += it to it.read() }
        val targetFolder = when (target.database.kind) {
            ImportDestinationKind.LOCAL -> repo.localDestinationCategory(target.folderId)?.toString()
            ImportDestinationKind.KEEPASS -> target.folderId?.let { id ->
                repo.keepass.openNativeBrowser(target.database.databaseId).getOrThrow().groups.single { it.identity.groupUuid.toString() == id }.legacyPath
            }
            else -> target.folderId
        }
        val writer = ImportDestinationWriter(repo.context, target.database,
            PasswordRepository(repo.db.passwordEntryDao()), SecureItemRepository(repo.db.secureItemDao()), destinationFolder = targetFolder)
        writer.validate(includesPasswords = password != null)
        val fields = password?.let { snapshot.fields[it.id].orEmpty() }.orEmpty()
        val normalizeLocalSensitiveValues = source.database.kind == ImportDestinationKind.LOCAL
        val mappedPassword = password?.let { original ->
            val mappedGroup = original.passwordGroupId?.let {
                batch.passwordGroups.getOrPut(it) { UUID.randomUUID().toString() }
            }
            original.copy(
                passwordGroupId = mappedGroup,
                password = if (normalizeLocalSensitiveValues)
                    repo.security.encryptData(managerDecryptStoredSensitiveValue(repo, original.password)) else original.password,
                authenticatorKey = if (!normalizeLocalSensitiveValues || original.authenticatorKey.isBlank()) original.authenticatorKey else
                    repo.security.encryptData(managerDecryptStoredSensitiveValue(repo, original.authenticatorKey)),
                creditCardNumber = if (!normalizeLocalSensitiveValues || original.creditCardNumber.isBlank()) original.creditCardNumber else
                    repo.security.encryptData(managerDecryptStoredSensitiveValue(repo, original.creditCardNumber)),
                creditCardCVV = if (!normalizeLocalSensitiveValues || original.creditCardCVV.isBlank()) original.creditCardCVV else
                    repo.security.encryptData(managerDecryptStoredSensitiveValue(repo, original.creditCardCVV)),
            )
        }
        checkSessions()
        suspend fun stage(): Long {
            val id = if (mappedPassword != null) writer.insertPassword(mappedPassword, fields) else writer.insertSecureItem(item!!)
            // DAO order is newest first, with descending IDs breaking ties. Preserve equal-date occurrences.
            history.asReversed().forEach { historyDao.insert(it.copy(id = 0, entryId = id)) }
            fields.forEachIndexed { order, field ->
                repo.db.customFieldDao().insert(CustomField(entryId = id, title = field.title, value = field.value,
                    isProtected = field.isProtected, sortOrder = order))
            }
            if (mappedPassword != null) target.database.bitwardenId?.let { vault ->
                takagi.ru.monica.bitwarden.service.BitwardenTransferredLoginCreate.remember(repo.db, vault, id, mappedPassword.title)
            }
            return id
        }
        // Sync cannot observe a partly staged login or lose the evidence for an intentional duplicate.
        val id = if (target.database.bitwardenId != null) repo.db.withTransaction { stage() } else stage()
        val newOwner = if (password != null) AttachmentOwner.password(id) else AttachmentOwner.secureItem(id)
        // MDBX attachment uploads mirror immediately and require a committed native parent.
        // KeePass uploads are staged locally until the final finish() call instead.
        if (target.database.mdbxId != null && attachmentBytes.isNotEmpty()) {
            writer.finish()
            check(writer.supplementalFailures == 0 && writer.uncommittedPasswordCount == 0 && writer.uncommittedSecureItemCount == 0) {
                "The destination write was incomplete. The source was retained."
            }
        }
        val facade = AttachmentContainer.facade(repo.context)
        val plus = SettingsManager(repo.context).settingsFlow.first().isPlusActivated
        attachmentBytes.forEach { (asset, bytes) ->
            facade.addInlineAttachment(AttachmentFacade.InlineUploadRequest(newOwner, AttachmentSource.LOCAL,
                asset.fileName, asset.mimeType, bytes, plus))
        }
        writer.finish()
        check(writer.supplementalFailures == 0 && writer.uncommittedPasswordCount == 0 && writer.uncommittedSecureItemCount == 0) {
            "The destination write was incomplete. The source was retained."
        }
        checkSessions()
        target.database.bitwardenId?.let { vault ->
            if (!copy) {
                // A pending Room mirror is sufficient for an offline copy but cannot retire a
                // native source. The normal upload path checks the server's create response.
                // Another entry can have a sync issue; only the selected entry's authenticated
                // create acknowledgement below is evidence that it reached this account.
                bw.syncViaCoordinator(vault, "bw-transfer", SyncTrigger.MANUAL, mode = SyncMode.FOREGROUND)
                checkSessions()
                if (password != null) {
                    val ack = requireNotNull(repo.db.passwordEntryDao().getPasswordEntryById(id))
                    check(ack.bitwardenVaultId == vault && !ack.bitwardenLocalModified && !ack.bitwardenCipherId.isNullOrBlank()) {
                        repo.context.getString(takagi.ru.monica.R.string.transfer_sync_before_return)
                    }
                    takagi.ru.monica.bitwarden.service.BitwardenTransferGuard.requirePortable(repo.context, ack)
                } else {
                    val ack = requireNotNull(repo.db.secureItemDao().getItemById(id))
                    check(ack.bitwardenVaultId == vault && !ack.bitwardenLocalModified && !ack.bitwardenCipherId.isNullOrBlank()) {
                        repo.context.getString(takagi.ru.monica.R.string.transfer_sync_before_return)
                    }
                    takagi.ru.monica.bitwarden.service.BitwardenTransferGuard.requirePortable(repo.context, ack)
                }
            }
        }
        val targetSnapshot = loader.forManager(target.database, BackupPreferences())
        val storedPassword = if (password != null) requireNotNull(repo.db.passwordEntryDao().getPasswordEntryById(id)) else null
        val storedItem = if (item != null) requireNotNull(repo.db.secureItemDao().getItemById(id)) else null
        val targetPassword = storedPassword?.let { stored -> targetSnapshot.passwords.singleOrNull {
            when (target.database.kind) {
                ImportDestinationKind.MDBX -> it.replicaGroupId == stored.replicaGroupId
                ImportDestinationKind.KEEPASS -> it.keepassEntryUuid == stored.keepassEntryUuid
                else -> it.id == id
            }
        } }
        val targetItem = storedItem?.let { stored -> targetSnapshot.secureItems.singleOrNull {
            when (target.database.kind) {
                ImportDestinationKind.MDBX -> it.replicaGroupId == stored.replicaGroupId
                ImportDestinationKind.KEEPASS -> it.keepassEntryUuid == stored.keepassEntryUuid
                else -> it.id == id
            }
        } }
        fun plain(value: String) = repo.security.decryptDataIfMonicaCiphertext(value)
        if (password != null) {
            check(targetPassword != null && managerPasswordContent(requireNotNull(mappedPassword), ::plain) == managerPasswordContent(targetPassword, ::plain)) {
                "The destination did not preserve all credential fields. The source was retained."
            }
            val actual = targetSnapshot.fields[targetPassword.id].orEmpty()
            val ruleName = takagi.ru.monica.data.model.PasswordUrlRules.FIELD
            val verified = actual == fields || (target.database.bitwardenId != null && run {
                val sourceRules = fields.filter { it.title == ruleName }
                val ack = actual.singleOrNull { it.title == ruleName }
                ack != null && !ack.isProtected && sourceRules.size <= 1 && sourceRules.none { it.isProtected } &&
                    actual.filterNot { it.title == ruleName } == fields.filterNot { it.title == ruleName } &&
                    takagi.ru.monica.data.model.PasswordUrlRules.decode(ack.value) ==
                        takagi.ru.monica.bitwarden.service.BitwardenLoginUriRules.forUpload(password.website,
                            password.appPackageName, sourceRules.singleOrNull()?.value)
            })
            check(verified) { "Custom field verification failed. The source was retained." }
            if (history.isNotEmpty()) {
                fun contents(rows: List<PasswordHistoryEntry>) = rows.map { plain(it.password) to it.lastUsedAt.time }
                check(contents(historyDao.getHistoryByEntryIdSync(id)) == contents(history)) { "The destination password history differs. The source was retained." }
            }
        } else {
            check(targetItem != null && targetItem.title == item!!.title && targetItem.itemType == item.itemType &&
                walletTransferContentMatches(item.itemType, plain(item.itemData), plain(targetItem.itemData)) &&
                targetItem.notes == item.notes && targetItem.isFavorite == item.isFavorite &&
                targetItem.isArchived == item.isArchived) { "Entry content verification failed. The source was retained." }
        }
        val verifyOwner = targetPassword?.let { AttachmentOwner.password(it.id) } ?: AttachmentOwner.secureItem(targetItem!!.id)
        val copiedAssets = targetSnapshot.attachments.filter { it.owner == verifyOwner }
        check(copiedAssets.size == assets.size) { "Attachment count differs. The source was retained." }
        fun assetKey(name: String, mime: String, bytes: ByteArray) = listOf(name, mime, NativeApiTokenAssets.digest(bytes))
        val expectedAssets = attachmentBytes.map { (asset, bytes) -> assetKey(asset.fileName, asset.mimeType, bytes) }.sortedBy { it.toString() }
        val actualAssets = copiedAssets.map { actual ->
            val bytes = actual.read()
            try { assetKey(actual.fileName, actual.mimeType, bytes) }
            finally { bytes.fill(0) }
        }.sortedBy { it.toString() }
        check(expectedAssets == actualAssets) { "Attachment content differs. The source was retained." }
        checkSessions()
        // Reached only after the destination was written and read back. Once source removal
        // commits, later publication failures must not report that the source was retained.
        if (!copy) {
            currentCoroutineContext().ensureActive()
            try {
                withContext(NonCancellable) {
                    checkSessions()
                    when (source.database.kind) {
                        ImportDestinationKind.BITWARDEN -> {
                            // Queue remote removal only after the independent destination and all
                            // attachment bytes have been read back. This is not a cross-server transaction.
                            check(repo.browse(source).revision == sourceRevision) { "The source changed; both copies were retained." }
                            val cipherId = password?.bitwardenCipherId ?: item?.bitwardenCipherId
                            if (password != null) takagi.ru.monica.bitwarden.service.BitwardenTransferGuard.requirePortable(
                                repo.context, password, target.database.bitwardenId, copy = false)
                            else takagi.ru.monica.bitwarden.service.BitwardenTransferGuard.requirePortable(
                                repo.context, requireNotNull(item), target.database.bitwardenId, copy = false)
                            val type = password?.let { BitwardenPendingOperation.ITEM_TYPE_PASSWORD } ?: when (item!!.itemType) {
                                ItemType.NOTE -> BitwardenPendingOperation.ITEM_TYPE_NOTE
                                ItemType.TOTP -> BitwardenPendingOperation.ITEM_TYPE_TOTP
                                ItemType.BANK_CARD -> BitwardenPendingOperation.ITEM_TYPE_CARD
                                ItemType.DOCUMENT -> BitwardenPendingOperation.ITEM_TYPE_DOCUMENT
                                ItemType.BILLING_ADDRESS -> BitwardenPendingOperation.ITEM_TYPE_BILLING_ADDRESS
                                ItemType.PAYMENT_ACCOUNT -> BitwardenPendingOperation.ITEM_TYPE_PAYMENT_ACCOUNT
                                else -> error("Unsupported Bitwarden source")
                            }
                            takagi.ru.monica.bitwarden.repository.BitwardenRepository.getInstance(repo.context)
                                .queueTransferredCipherDelete(source.database.databaseId, requireNotNull(cipherId), password?.id ?: item!!.id,
                                    type, requireNotNull(password?.bitwardenRevisionDate ?: item?.bitwardenRevisionDate)).getOrThrow()
                        }
                        ImportDestinationKind.MDBX -> repo.mdbx.managerDeleteVerifiedSource(
                            source.database.databaseId,
                            requireNotNull(nativeCapture),
                        ) {
                            sourceCommitted = true
                            batch.onSourceCommitted(row.id)
                        }
                        ImportDestinationKind.KEEPASS -> repo.keepass.deleteNativeEntries(source.database.databaseId, setOf(UUID.fromString(row.id)),
                            KeePassNativeDeleteMode.RECYCLE_BIN, requireNotNull(keepassRevision)).getOrThrow()
                        ImportDestinationKind.LOCAL -> repo.db.withTransaction {
                            if (password != null) {
                                check(repo.db.passwordEntryDao().getPasswordEntryById(password.id) == password) { "The source changed; both copies were retained." }
                                check(historyDao.getHistoryByEntryIdSync(password.id) == history) { "The source history changed; both copies were retained." }
                                val liveFields = repo.db.customFieldDao().getFieldsByEntryIds(listOf(password.id)).sortedBy { it.sortOrder }
                                    .map { CustomFieldBackupEntry(it.title, it.value, it.isProtected) }
                                check(liveFields == fields) { "The source fields changed; both copies were retained." }
                                val liveAssets = repo.db.attachmentDao().getActiveByParent(password.id)
                                check(liveAssets.size == assets.size && liveAssets.all { live -> assets.any {
                                    it.localAttachmentId == live.id && it.sha256Hex == live.sha256Hex && it.fileName == live.fileName && it.sizeBytes == live.sizeBytes
                                } }) { "The source attachments changed; both copies were retained." }
                                repo.db.passwordEntryDao().updatePasswordEntry(password.copy(isDeleted = true, deletedAt = Date()))
                            } else {
                                check(repo.db.secureItemDao().getItemById(item!!.id) == item) { "The source changed; both copies were retained." }
                                val liveAssets = repo.db.attachmentDao().getActiveBySecureItem(item.id)
                                check(liveAssets.size == assets.size && liveAssets.all { live -> assets.any {
                                    it.localAttachmentId == live.id && it.sha256Hex == live.sha256Hex && it.fileName == live.fileName && it.sizeBytes == live.sizeBytes
                                } }) { "The source attachments changed; both copies were retained." }
                                repo.db.secureItemDao().updateItem(item.copy(isDeleted = true, deletedAt = Date()))
                            }
                        }
                        else -> error("Unsupported source")
                    }
                    if (source.database.kind != ImportDestinationKind.MDBX) {
                        sourceCommitted = true
                        batch.onSourceCommitted(row.id)
                    }
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (failure: Exception) {
                if (failure is MdbxNativeCommitStateUnknownException) throw failure
                if (sourceCommitted) throw PortableTransferSourceCommittedException(failure)
                throw PortableTransferSourceRetainedException(failure)
            }
        }
    } finally { attachmentBytes.forEach { it.second.fill(0) }; nativeCapture?.clear() }
}

internal fun managerDecryptStoredSensitiveValue(repo: DatabaseManagerRepository, value: String): String {
    if (value.isBlank()) return value
    var current = value
    repeat(8) {
        val decoded = repo.security.decryptData(current)
        if (decoded == current) {
            check(!repo.security.looksLikeMonicaCiphertext(current)) { "Unresolved local ciphertext" }
            return current
        }
        current = decoded
    }
    check(!repo.security.looksLikeMonicaCiphertext(current) && repo.security.decryptData(current) == current) {
        "Local ciphertext nesting exceeds portable transfer limit"
    }
    return current
}

internal fun managerPasswordContent(value: PasswordEntry, plain: (String) -> String): PasswordEntry = value.copy(
    id = 0, createdAt = Date(0), updatedAt = Date(0), categoryId = null, keepassDatabaseId = null,
    keepassEntryUuid = null, keepassGroupUuid = null, keepassGroupPath = null, mdbxDatabaseId = null, mdbxFolderId = null, mdbxNativeRef = null,
    bitwardenVaultId = null, bitwardenCipherId = null, bitwardenFolderId = null, bitwardenRevisionDate = null,
    // MDBX has no Bitwarden cipher discriminator. SSH type and the full key payload are
    // compared independently below through the unchanged loginType and sshKeyData properties.
    bitwardenCipherType = if (value.bitwardenCipherType == 5 && value.isSshKeyEntry()) 1 else value.bitwardenCipherType,
    bitwardenLocalModified = false, replicaGroupId = null, password = plain(value.password),
    authenticatorKey = plain(value.authenticatorKey), creditCardNumber = plain(value.creditCardNumber), creditCardCVV = plain(value.creditCardCVV),
)
