package takagi.ru.monica.repository

import uniffi.mdbx_ffi.*
import java.util.UUID
import java.security.MessageDigest
import kotlinx.serialization.json.*

internal data class MdbxManagerAsset(val name: String, val mime: String?, val content: ByteArray, val id: String? = null)
internal data class MdbxManagerObject(val summary: MdbxNativeObjectSummary, val payload: String,
    val assets: List<MdbxManagerAsset>, val labels: List<MdbxObjectLabelRecord>, val retainIdentity: Boolean = false, val sourceIdentity: String? = null, val copyOperationIdentity: Boolean = false) {
    fun clear() = assets.forEach { it.content.fill(0) }
}

/** Explicit v1 confirmation encoding. Includes actual asset bytes and native identity/revision. */
internal fun mdbxManagerResultDigest(vault: MdbxVault, id: String): String {
    val value = captureMdbxManagerObject(vault, id)
    fun strings(parts: List<String?>) = JsonArray(parts.map { it?.let(::JsonPrimitive) ?: JsonNull })
    try {
        val summary = value.summary
        val fields = listOf(JsonPrimitive(1), strings(listOf(summary.id, summary.collectionId, summary.type,
            summary.title, summary.version.toString(), summary.revision)), JsonPrimitive(value.payload),
            JsonArray(value.assets.sortedBy { it.id }.map { strings(listOf(it.id, it.name, it.mime,
                takagi.ru.monica.data.NativeApiTokenAssets.digest(it.content))) }),
            JsonArray(value.labels.sortedBy { it.labelId }.map { strings(listOf(it.labelId, it.collectionId,
                it.name, it.payloadJson, it.payloadSchemaVersion.toString())) }))
        return MdbxOperationJournal.digest(JsonArray(fields).toString())
    } finally { value.clear() }
}

internal fun managerPayloadInFolder(payload: String, folder: String?): String {
    val value = Json.parseToJsonElement(payload) as? JsonObject ?: return payload
    if ("monica_entry_id" !in value && "mdbx_folder_id" !in value) return payload
    return JsonObject(value + ("mdbx_folder_id" to (folder?.let(::JsonPrimitive) ?: JsonNull))).toString()
}

internal fun captureMdbxManagerObject(vault: MdbxVault, id: String): MdbxManagerObject {
    val revision = vault.getVaultRevision()
    val current = requireNotNull(vault.getObjectSummary(id)).also { check(!it.deleted) }
    // External relations cannot be guessed when crossing vaults. A same-vault move never needs disclosure.
    check(vault.listObjectRelationsFrom(id, null).none { !it.deleted } &&
        vault.listObjectRelationsTo(id, null).none { !it.deleted }) { "This entry has native object relations; move it within this database to retain them." }
    val record = vault.revealObjectWithLimits(id, MdbxObjectDisclosureLimits(4uL * 1024uL * 1024uL)).`object`
        ?: error("This entry is locked by the database disclosure policy.")
    val assets = mutableListOf<MdbxManagerAsset>()
    try {
        val attachments = vault.listAttachments(current.collectionId, id).filterNot { it.deleted }
        require(attachments.sumOf { it.originalSize.toLong() } <= 64L * 1024 * 1024) { "Attachments exceed the safe transfer limit (64 MiB per entry)." }
        attachments.forEach { attachment ->
            val bytes = vault.readAttachmentContent(attachment.attachmentId, 64uL * 1024uL * 1024uL)
            assets += MdbxManagerAsset(attachment.fileName, attachment.mediaType, bytes, attachment.attachmentId)
            check(bytes.size.toULong() == attachment.originalSize)
        }
        val labels = vault.listObjectLabelAssignments(id).filterNot { it.deleted }.map { assignment ->
            vault.revealObjectLabel(assignment.labelId).label ?: error("An entry label could not be read.")
        }
        check(vault.getVaultRevision() == revision) { "MDBX changed during transfer read" }
        return MdbxManagerObject(current.nativeBrowserSummary(), record.payloadJson, assets, labels)
    } catch (error: Throwable) { assets.forEach { it.content.fill(0) }; throw error }
}

internal fun copyMdbxManagerObject(vault: MdbxVault, source: MdbxManagerObject, folderId: String?, groups: MutableMap<String, String> = mutableMapOf()): String =
    copyMdbxManagerObjectAtomic(vault, source, folderId, groups)

internal fun managerCopyIdentity(vaultId: String, source: MdbxManagerObject, operationId: String): String {
    if (source.retainIdentity) return source.summary.id
    if (source.copyOperationIdentity) return UUID.nameUUIDFromBytes("passkey-transfer:$operationId".toByteArray()).toString()
    val payload = Json.parseToJsonElement(source.payload) as? JsonObject
    val logical = payload?.get("monica_entry_id")?.jsonPrimitive?.contentOrNull
    return if (source.summary.type == "passkey" && !logical.isNullOrBlank()) mdbx2PhysicalEntryId(vaultId, logical)
        else UUID.nameUUIDFromBytes("manager-copy:$operationId".toByteArray()).toString()
}

/** One native copy includes its root, object, labels and immutable attachments. */
internal fun copyMdbxManagerObjectAtomic(vault: MdbxVault, source: MdbxManagerObject, folderId: String?,
    groups: MutableMap<String, String> = mutableMapOf(), operationId: String = UUID.randomUUID().toString(),
    expectedRevision: MdbxVaultRevision? = null): String {
    val id = managerCopyIdentity(vault.info().vaultId, source, operationId)
    if (vault.getOperationReceipt(operationId) != null) {
        check(vault.getObjectSummary(id) != null)
        return id
    }
    return commitMdbxManagerCopy(vault, prepareMdbxManagerCopy(vault, source, folderId, groups, operationId, expectedRevision), operationId)
}

internal data class MdbxManagerCopyPlan(val id: String, val target: String, val expected: MdbxManagerObject,
    val revision: MdbxVaultRevision, val commands: List<MdbxWriteCommand>, val assets: List<MdbxAttachmentBatchCommand>)

internal fun prepareMdbxManagerCopy(vault: MdbxVault, source: MdbxManagerObject, folderId: String?,
    groups: MutableMap<String, String>, operationId: String, expectedRevision: MdbxVaultRevision? = null,
    verifyExisting: Boolean = false): MdbxManagerCopyPlan {
    if (source.summary.version != 1u) {
        val unknown = Json.parseToJsonElement(source.payload) as? JsonObject
        check(unknown == null || listOf("monica_entry_id", "room_id", "category_id", "password_group_id", "mdbx_folder_id")
            .none { it in unknown }) { "This future Monica schema cannot be safely reidentified; the source was retained." }
    }
    val revision = expectedRevision ?: vault.getVaultRevision()
    val id = managerCopyIdentity(revision.vaultId, source, operationId)
    val target = folderId ?: Mdbx2VaultSessionExecutor.rootProjectId(revision.vaultId)
    val createRoot = folderId == null && vault.getCollectionSummary(target) == null
    check(createRoot || vault.getCollectionSummary(target)?.deleted == false) { "The destination folder no longer exists." }
    check(verifyExisting || vault.getObjectSummary(id) == null) { "This credential already exists in the destination." }
    val parsed = Json.parseToJsonElement(source.payload) as? JsonObject
    if (source.summary.type == "passkey") {
        require(source.summary.version == 1u) { "This Passkey schema is read-only for transfer" }
        val payload = requireNotNull(parsed)
        require(payload["key_status"] == null || payload["key_status"] == JsonPrimitive("portable")) {
            "The native Passkey is not declared portable"
        }
        val base = takagi.ru.monica.data.PasskeyEntry(credentialId = "", rpId = "", rpName = "", userId = "",
            userName = "", userDisplayName = "", publicKey = "", privateKeyAlias = "", publicKeyAlgorithm = -7)
        val key = MdbxPasskeyPayload.decode(payload, base)
        takagi.ru.monica.passkey.PasskeyTransferMaterial.requirePortable(key, key.privateKeyAlias)
        val credential = requireNotNull(payload["credential_id"]?.jsonPrimitive?.contentOrNull)
        fun normalized(value: String) = takagi.ru.monica.passkey.PasskeyCredentialIdCodec.normalize(value) ?: value
        readMdbxNativeBrowser(vault).objects.values.filter { it.type == "passkey" && (!verifyExisting || it.id != id) }.forEach { existing ->
            val other = Json.parseToJsonElement(readMdbxNativeObject(vault, existing.id).payload).jsonObject
            require(normalized(other["credential_id"]?.jsonPrimitive?.contentOrNull.orEmpty()) != normalized(credential)) {
                "Target already contains this Passkey"
            }
        }
    }
    val identityPayload = if (parsed == null || source.summary.version != 1u) source.payload else {
        check(listOf("bound_note_entry_id", "bound_password_entry_id", "bound_note_room_id", "passkey_bindings").all {
            val value = parsed[it]
            value == null || value == JsonNull || (value is JsonPrimitive && value.contentOrNull.isNullOrBlank()) || (value is JsonArray && value.isEmpty())
        }) { "This entry references other records. Move it within its database to retain references." }
        val patch = mutableMapOf<String, JsonElement>()
        parsed["monica_entry_id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let { logical ->
            patch["monica_entry_id"] = JsonPrimitive(if (source.retainIdentity || source.summary.type == "passkey") logical else id)
        }
        if ("room_id" in parsed) patch["room_id"] = JsonPrimitive(0)
        if ("category_id" in parsed) patch["category_id"] = JsonNull
        parsed["password_group_id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }?.let { group ->
            patch["password_group_id"] = JsonPrimitive(if (source.retainIdentity) group else groups.getOrPut(group) {
                UUID.nameUUIDFromBytes("manager-group:$operationId:$group".toByteArray()).toString()
            })
        }
        managerPayloadInFolder(JsonObject(parsed + patch).toString(), folderId)
    }
    fun key(kind: String, index: Int) = UUID.nameUUIDFromBytes("$operationId:$kind:$index".toByteArray()).toString()
    val attachmentIds=source.assets.mapIndexedNotNull { index,asset -> asset.id?.let {
        it to if(source.retainIdentity) it else key("attachment",index)
    } }.toMap()
    val payload=remapMdbxAttachmentReferences(identityPayload,source.summary.type,source.summary.version,attachmentIds)
    val commands = buildList {
        if (createRoot) add(MdbxWriteCommand.CreateProject(target, Mdbx2VaultSessionExecutor.ROOT_PROJECT_TITLE))
        add(MdbxWriteCommand.CreateObject(id, target, source.summary.type, source.summary.title, payload, source.summary.version))
        source.labels.forEachIndexed { index, label ->
            val labelId = if (source.retainIdentity) label.labelId else key("label", index)
            val existing = vault.listObjectLabels(target).firstOrNull { it.labelId == labelId }
            if (existing == null) {
                add(MdbxWriteCommand.CreateObjectLabel(labelId, target, label.name, label.payloadJson, label.payloadSchemaVersion))
            } else {
                val record = vault.revealObjectLabel(labelId).label
                check(!existing.deleted && record != null && record.collectionId == target &&
                    record.name == label.name && record.payloadJson == label.payloadJson &&
                    record.payloadSchemaVersion == label.payloadSchemaVersion) { "Target label differs; source retained" }
            }
            add(MdbxWriteCommand.AssignObjectLabel(key("assignment", index), id, labelId))
        }
    }
    val assets = source.assets.mapIndexed { index, asset ->
        MdbxAttachmentBatchCommand.Create(if (source.retainIdentity) requireNotNull(asset.id) else key("attachment", index), target, id, asset.name, asset.mime, asset.content)
    }
    return MdbxManagerCopyPlan(id, target, source.copy(payload = payload), revision, commands, assets)
}

internal fun commitMdbxManagerCopy(vault: MdbxVault, plan: MdbxManagerCopyPlan, operationId: String): String {
    vault.commitNativeOperation(plan.revision, "manager-copy-entry", plan.commands, plan.assets, operationId,
        mdbxExternalWriteLimits(),externalContent=true)
    verifyMdbxManagerObject(vault, plan.id, plan.expected, plan.target)
    return plan.id
}

internal fun verifyMdbxManagerObject(vault: MdbxVault, id: String, expected: MdbxManagerObject, folderId: String) {
    val actual = captureMdbxManagerObject(vault, id)
    try {
        check(actual.summary.collectionId == folderId && actual.summary.type == expected.summary.type &&
            actual.summary.version == expected.summary.version && actual.summary.title == expected.summary.title &&
            Json.parseToJsonElement(actual.payload) == Json.parseToJsonElement(expected.payload)) { "The copied entry did not pass verification. The source was retained." }
        fun assets(value: MdbxManagerObject) = value.assets.map {
            listOf(it.name, it.mime.orEmpty(), MessageDigest.getInstance("SHA-256").digest(it.content).joinToString("") { byte -> "%02x".format(byte) })
        }.sortedBy { it.joinToString("\u0000") }
        check(assets(actual) == assets(expected)) { "Attachment verification failed. The source was retained." }
        fun labels(value: MdbxManagerObject) = value.labels.map { listOf(it.name, it.payloadJson, it.payloadSchemaVersion.toString()) }.sortedBy { it.joinToString("\u0000") }
        check(labels(actual) == labels(expected)) { "Label verification failed. The source was retained." }
    } finally { actual.clear() }
}

internal fun moveMdbxManagerObject(vault: MdbxVault, expected: MdbxNativeObjectSummary, folderId: String?) {
    val revision = vault.getVaultRevision()
    val current = requireNotNull(vault.getObjectSummary(expected.id))
    check(current.nativeBrowserSummary() == expected && !current.deleted) { "The source changed. Refresh and try again." }
    val target = folderId ?: Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
    if (current.collectionId == target) return
    val createRoot = folderId == null && vault.getCollectionSummary(target) == null
    check(createRoot || vault.getCollectionSummary(target)?.deleted == false) { "The destination folder no longer exists." }
    val commands = buildList {
            if (createRoot) add(MdbxWriteCommand.CreateProject(target, Mdbx2VaultSessionExecutor.ROOT_PROJECT_TITLE))
            add(MdbxWriteCommand.MoveEntry(expected.id, current.collectionId, target))
            if (expected.version == 1u) {
                val payload = vault.revealObjectWithLimits(expected.id, MdbxObjectDisclosureLimits(4uL * 1024uL * 1024uL)).`object`!!.payloadJson
                val updated = managerPayloadInFolder(payload, folderId)
                if (updated != payload) add(MdbxWriteCommand.UpdateEntry(expected.id, target, expected.type, expected.title, updated))
            }
        }
    vault.commitNativeOperation(revision, "manager-move-entry", commands)
}
