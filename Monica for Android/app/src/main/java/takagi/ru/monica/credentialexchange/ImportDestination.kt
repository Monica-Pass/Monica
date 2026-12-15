package takagi.ru.monica.credentialexchange

import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.SecureItem
import java.util.UUID

enum class ImportDestinationKind { LOCAL, KEEPASS, MDBX, BITWARDEN }

data class ImportDestination(val kind: ImportDestinationKind, val databaseId: Long = 0) {
    init { require(if (kind == ImportDestinationKind.LOCAL) databaseId == 0L else databaseId > 0) }
    val key: String get() = "${kind.name}:$databaseId"
    val keepassId get() = databaseId.takeIf { kind == ImportDestinationKind.KEEPASS }
    val mdbxId get() = databaseId.takeIf { kind == ImportDestinationKind.MDBX }
    val bitwardenId get() = databaseId.takeIf { kind == ImportDestinationKind.BITWARDEN }

    fun eligibleExchange(decoded: CxfCredentialCodec.Decoded): CxfCredentialCodec.Decoded {
        if (kind != ImportDestinationKind.BITWARDEN) return decoded
        val skipped = decoded.skipped.toMutableMap()
        val items = decoded.items.map { item ->
            item.copy(passkeys = item.passkeys.filter { key ->
                val fields = key.blobs?.fields.orEmpty()
                val reason = when {
                    "hmacCredentials" in fields && "credBlob" in fields && "largeBlob" in fields -> CxfCredentialCodec.SkipReason.BW_PRF_CRED_LARGE
                    "hmacCredentials" in fields && "credBlob" in fields -> CxfCredentialCodec.SkipReason.BW_PRF_CRED
                    "hmacCredentials" in fields && "largeBlob" in fields -> CxfCredentialCodec.SkipReason.BW_PRF_LARGE
                    "credBlob" in fields && "largeBlob" in fields -> CxfCredentialCodec.SkipReason.BW_CRED_LARGE
                    "hmacCredentials" in fields -> CxfCredentialCodec.SkipReason.BW_PRF
                    "credBlob" in fields -> CxfCredentialCodec.SkipReason.BW_CRED
                    "largeBlob" in fields -> CxfCredentialCodec.SkipReason.BW_LARGE
                    key.algorithm == PasskeyEntry.ALGORITHM_RS256 -> CxfCredentialCodec.SkipReason.BW_RS256
                    key.algorithm == PasskeyEntry.ALGORITHM_EDDSA -> CxfCredentialCodec.SkipReason.BW_EDDSA
                    key.algorithm !in takagi.ru.monica.passkey.PasskeyAlgorithms.bitwardenCurves -> CxfCredentialCodec.SkipReason.BW_OTHER_ALGORITHM
                    else -> return@filter true
                }
                skipped[reason] = (skipped[reason] ?: 0) + 1
                false
            })
        }
        return decoded.copy(items = items, skipped = skipped)
    }

    fun contains(entry: PasswordEntry) = matches(entry.keepassDatabaseId, entry.mdbxDatabaseId, entry.bitwardenVaultId)
    fun contains(entry: SecureItem) = matches(entry.keepassDatabaseId, entry.mdbxDatabaseId, entry.bitwardenVaultId)
    fun contains(entry: PasskeyEntry) = matches(entry.keepassDatabaseId, entry.mdbxDatabaseId, entry.bitwardenVaultId)

    private fun matches(keepass: Long?, mdbx: Long?, bitwarden: Long?) =
        keepass == keepassId && mdbx == mdbxId && bitwarden == bitwardenId

    /** Source record and provider identifiers must never become the new record's identity. */
    fun password(entry: PasswordEntry) = entry.copy(
        id = 0, keepassDatabaseId = keepassId, keepassGroupPath = null,
        keepassEntryUuid = keepassId?.let { UUID.randomUUID().toString() }, keepassGroupUuid = null,
        mdbxDatabaseId = mdbxId, mdbxFolderId = null, mdbxNativeRef = null,
        bitwardenVaultId = bitwardenId, bitwardenCipherId = null, bitwardenFolderId = null,
        bitwardenRevisionDate = null, bitwardenLocalModified = bitwardenId != null,
        categoryId = null,
        replicaGroupId = mdbxId?.let { "password:${UUID.randomUUID()}" },
        boundNoteId = null, passkeyBindings = "", ssoRefEntryId = null,
    )

    fun supportsWalletItem(type: ItemType) = bitwardenId == null ||
        type in setOf(ItemType.TOTP, ItemType.NOTE, ItemType.BANK_CARD, ItemType.DOCUMENT)

    fun secureItem(entry: SecureItem) = entry.copy(
        id = 0, keepassDatabaseId = keepassId, keepassGroupPath = null,
        keepassEntryUuid = keepassId?.let { UUID.randomUUID().toString() }, keepassGroupUuid = null,
        mdbxDatabaseId = mdbxId, mdbxFolderId = null, mdbxNativeRef = null,
        bitwardenVaultId = bitwardenId, bitwardenCipherId = null, bitwardenFolderId = null,
        bitwardenRevisionDate = null, bitwardenLocalModified = bitwardenId != null,
        bitwardenArchiveIntent = null,
        syncStatus = if (bitwardenId != null) "PENDING" else "NONE",
        categoryId = null,
        replicaGroupId = mdbxId?.let {
            takagi.ru.monica.repository.mdbxSecureItemObjectId(entry.copy(id = 0, replicaGroupId = null, mdbxNativeRef = null))
                .substringBefore(':') + ":${UUID.randomUUID()}"
        },
    )

    fun passkey(entry: PasskeyEntry) = entry.copy(
        id = 0, keepassDatabaseId = keepassId, keepassGroupPath = null,
        mdbxDatabaseId = mdbxId, mdbxFolderId = null, mdbxNativeRef = null,
        bitwardenVaultId = bitwardenId, bitwardenCipherId = null, bitwardenFolderId = null,
        syncStatus = if (bitwardenId != null) "PENDING" else "NONE",
        passkeyMode = if (keepassId != null) PasskeyEntry.MODE_KEEPASS_COMPAT else PasskeyEntry.MODE_BW_COMPAT,
        categoryId = null,
    )

    companion object {
        val Local = ImportDestination(ImportDestinationKind.LOCAL)
        fun fromKey(key: String): ImportDestination = runCatching {
            ImportDestination(ImportDestinationKind.valueOf(key.substringBefore(':')), key.substringAfter(':').toLong())
        }.getOrDefault(Local)
    }
}

data class ImportDestinationOption(
    val destination: ImportDestination,
    val title: String,
    val subtitle: String,
    val available: Boolean = true,
)
