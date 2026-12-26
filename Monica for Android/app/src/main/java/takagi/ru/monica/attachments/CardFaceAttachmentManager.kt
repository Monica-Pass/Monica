package takagi.ru.monica.attachments

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import takagi.ru.monica.attachments.facade.AttachmentFacade
import takagi.ru.monica.attachments.model.AttachmentError
import takagi.ru.monica.attachments.model.AttachmentOwner
import takagi.ru.monica.attachments.model.AttachmentSource
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.bitwarden.service.BitwardenTransferGuard
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.model.CardFaceAttachment
import takagi.ru.monica.data.model.CardFaceConfig
import takagi.ru.monica.data.model.CardWalletDataCodec
import takagi.ru.monica.keepass.KeePassSecureItemUpdateExecutor
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import java.util.Date

internal fun shouldCleanupPreviousCardFaceAttachment(
    candidateFileName: String,
    newFileName: String?,
    previousAttachmentName: String?,
    ownerBackendChanged: Boolean
): Boolean {
    val matchesTarget = candidateFileName == newFileName ||
        (!previousAttachmentName.isNullOrBlank() && candidateFileName == previousAttachmentName)
    if (!matchesTarget) return false
    // Backend migration only forgets the stale local row for the old backend.
    if (ownerBackendChanged) return true
    // Never delete non-managed user attachments when replacing or clearing a card face.
    return CardFaceAttachment.isManagedFileName(candidateFileName)
}

/**
 * Stores the encrypted image referenced by a secure item's [CardFaceConfig].
 *
 * The metadata stays in itemData while this class routes the image through the existing attachment
 * backend (local/MDBX mirror, KeePass binary, or Bitwarden attachment).
 */
class CardFaceAttachmentManager(
    private val repository: SecureItemRepository,
    private val attachmentFacade: AttachmentFacade?,
    private val bitwardenRepository: BitwardenRepository?
) {
    fun requireUploadAllowed(bitwardenVaultId: Long?) {
        if (bitwardenVaultId != null && bitwardenRepository?.isVaultPremium(bitwardenVaultId) != true) {
            throw AttachmentError.PremiumRequired
        }
    }

    /** Save only the face on an existing owner. Never serialize the editor's other drafts. */
    internal suspend fun saveExistingFace(
        expected: SecureItem,
        config: CardFaceConfig?,
        imageBytes: ByteArray?,
        security: SecurityManager,
        context: Context?,
        keepass: KeePassSecureItemUpdateExecutor? = null,
    ): SecureItem {
        val generation = SessionManager.lockGeneration.value
        val vaultId = expected.bitwardenVaultId
        val vaultGeneration = vaultId?.let { requireNotNull(bitwardenRepository).getVaultSessionGeneration(it) }
        fun checkSession() {
            check(SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation)
            if (vaultId != null) {
                check(bitwardenRepository != null && bitwardenRepository.isVaultUnlocked(vaultId) &&
                    bitwardenRepository.getVaultSessionGeneration(vaultId) == vaultGeneration)
            }
        }
        fun payload(item: SecureItem) = Json.parseToJsonElement(
            security.decryptDataIfMonicaCiphertext(item.itemData)
        ).jsonObject
        checkSession()
        val original = payload(expected)
        suspend fun readOwner(): SecureItem {
            checkSession()
            val item = requireNotNull(repository.getItemById(expected.id))
            check(!item.isDeleted && item.itemType == expected.itemType &&
                item.keepassDatabaseId == expected.keepassDatabaseId && item.keepassEntryUuid == expected.keepassEntryUuid &&
                item.bitwardenVaultId == vaultId && item.bitwardenCipherId == expected.bitwardenCipherId &&
                item.mdbxDatabaseId == expected.mdbxDatabaseId)
            check(item.mdbxDatabaseId == null || (expected.mdbxNativeRef != null && item.mdbxNativeRef == expected.mdbxNativeRef))
            check(payload(item) == original)
            return item
        }
        var owner = readOwner()
        BitwardenTransferGuard.requirePortable(context, owner, vaultId, copy = false)
        val oldName = CardWalletDataCodec.parseEmbeddedCardFace(original)?.imageAttachmentName
        val newName = config?.imageAttachmentName
        val fields = original.toMutableMap()
        fields.remove("card_face")
        if (config == null) fields.remove("cardFace")
        else fields["cardFace"] = Json.parseToJsonElement(CardWalletDataCodec.encodeCardFaceConfig(config))
        val encrypted = security.encryptDataLegacyCompat(JsonObject(fields).toString())

        // New artwork has its own UUID. Keep the previous image readable until the owner commits.
        if (imageBytes != null) {
            require(newName != null && newName != oldName && CardFaceAttachment.isManagedFileName(newName))
            requireUploadAllowed(vaultId)
            checkSession()
            update(owner.id, config, imageBytes, previousAttachmentName = null, staging = true).getOrThrow()
            owner = readOwner()
        } else {
            require(newName == null || newName == oldName)
        }
        val changed = owner.copy(
            itemData = encrypted,
            updatedAt = Date(),
            bitwardenLocalModified = vaultId != null || owner.bitwardenLocalModified,
            syncStatus = if (vaultId != null) "PENDING" else owner.syncStatus,
        )
        checkSession()
        if (owner.keepassDatabaseId != null) {
            requireNotNull(keepass).syncUpdatedItem(owner, changed, repository::updateItem).getOrThrow()
        } else {
            repository.updateItem(changed)
        }
        checkSession()
        if (oldName != null && oldName != newName && vaultId == null && CardFaceAttachment.isManagedFileName(oldName)) {
            // Cleanup is best-effort once the new face is committed. Bitwarden cleans up on sync.
            update(owner.id, null, null, oldName)
        }
        vaultId?.let { bitwardenRepository?.requestLocalMutationSync(it) }
        val saved = requireNotNull(repository.getItemById(owner.id))
        checkSession()
        check(!saved.isDeleted && CardWalletDataCodec.parseEmbeddedCardFace(payload(saved)) ==
            CardWalletDataCodec.parseEmbeddedCardFace(JsonObject(fields)))
        return saved
    }

    suspend fun update(
        secureItemId: Long,
        config: CardFaceConfig?,
        imageBytes: ByteArray?,
        previousAttachmentName: String?,
        sourceItemId: Long? = null,
        ownerBackendChanged: Boolean = false,
        staging: Boolean = false,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        var copiedBytes: ByteArray? = null
        try {
        runCatching {
            val facade = requireNotNull(attachmentFacade) { "Attachment storage is unavailable" }
            val item = requireNotNull(repository.getItemById(secureItemId)) { "Secure item no longer exists" }
            val owner = AttachmentOwner.secureItem(secureItemId)
            val newName = config?.imageAttachmentName
            if (imageBytes == null && newName != null && sourceItemId != null && sourceItemId != secureItemId &&
                facade.list(owner).none { it.fileName == newName }
            ) {
                copiedBytes = readImage(sourceItemId, newName)
            }
            val bytesToSave = imageBytes ?: copiedBytes
            if (bytesToSave == null && (newName != null || previousAttachmentName.isNullOrBlank())) {
                return@runCatching Unit
            }

            if (bytesToSave != null && newName != null) requireUploadAllowed(item.bitwardenVaultId)
            val keepassContext = item.keepassDatabaseId?.let { databaseId ->
                item.keepassEntryUuid
                    ?.takeIf(String::isNotBlank)
                    ?.let { entryUuid -> AttachmentFacade.KeePassContext(databaseId, entryUuid) }
            }
            val bitwardenVault = item.bitwardenVaultId?.let { vaultId ->
                bitwardenRepository?.getAllVaultsFlow()?.first()?.firstOrNull { it.id == vaultId }
            }
            val bitwardenContext = bitwardenVault?.let { vault ->
                item.bitwardenCipherId
                    ?.takeIf(String::isNotBlank)
                    ?.let { cipherId ->
                        bitwardenRepository?.fetchAttachmentCipherSnapshot(vault, cipherId)?.context
                    }
                    ?: bitwardenRepository?.getAttachmentBitwardenContext(vault, item.bitwardenCipherId)
            }
            try {
                if (bytesToSave != null && newName != null) {
                    require(CardFaceAttachment.isValidAttachmentName(newName)) {
                        "Invalid card-face attachment name"
                    }
                    val source = when {
                        bitwardenContext?.isOnline == true -> AttachmentSource.BITWARDEN
                        keepassContext != null -> AttachmentSource.KEEPASS
                        else -> AttachmentSource.LOCAL
                    }
                    val saved = facade.addInlineAttachment(
                        AttachmentFacade.InlineUploadRequest(
                            owner = owner,
                            source = source,
                            fileName = newName,
                            mimeType = CardFaceAttachment.mimeTypeFor(newName, bytesToSave),
                            bytes = bytesToSave,
                            isPlusActivated = true,
                            bitwardenPremium = bitwardenVault?.let { vault ->
                                bitwardenRepository?.isVaultPremium(vault.id) == true
                            } ?: true,
                            bitwardenContext = bitwardenContext,
                            keepassContext = keepassContext,
                            kdbxSoftLimitAccepted = true
                        )
                    )

                    // When Bitwarden is offline, keep the old remote attachment until the pending
                    // local image has been promoted successfully by the next sync.
                    val cleanupDeferredToBitwardenSync = bitwardenVault != null &&
                        source == AttachmentSource.LOCAL && !ownerBackendChanged
                    if (!cleanupDeferredToBitwardenSync) {
                        facade.list(owner)
                            .filterNot { it.id == saved.id }
                            .groupBy { it.fileName }
                            .values.mapNotNull { it.singleOrNull() }
                            .filter { attachment ->
                                shouldCleanupPreviousCardFaceAttachment(
                                    candidateFileName = attachment.fileName,
                                    newFileName = newName,
                                    previousAttachmentName = previousAttachmentName,
                                    ownerBackendChanged = ownerBackendChanged
                                )
                            }
                            .forEach { old ->
                                // KeePass replaces a binary by name. Deleting the old row remotely
                                // after a retry would also delete the image we have just saved.
                                if (ownerBackendChanged ||
                                    (old.sourceEnum == AttachmentSource.KEEPASS &&
                                        saved.sourceEnum == AttachmentSource.KEEPASS && old.fileName == newName)
                                ) {
                                    facade.forgetLocalAttachment(old.id)
                                } else {
                                    facade.deleteAttachment(
                                        attachmentId = old.id,
                                        bitwardenContext = bitwardenContext,
                                        keepassContext = keepassContext
                                    )
                                }
                            }
                    }

                    if (staging) return@runCatching Unit
                    if (item.bitwardenVaultId != null && source == AttachmentSource.LOCAL) {
                        repository.updateItem(
                            item.copy(
                                bitwardenLocalModified = true,
                                syncStatus = "PENDING",
                                updatedAt = Date()
                            )
                        )
                    }
                    item.bitwardenVaultId?.let { bitwardenRepository?.requestLocalMutationSync(it) }
                } else if (newName == null && !previousAttachmentName.isNullOrBlank()) {
                    val shouldDeletePrevious = shouldCleanupPreviousCardFaceAttachment(
                        candidateFileName = previousAttachmentName,
                        newFileName = null,
                        previousAttachmentName = previousAttachmentName,
                        ownerBackendChanged = ownerBackendChanged
                    )
                    if (shouldDeletePrevious) {
                        if (bitwardenVault == null || ownerBackendChanged) {
                            facade.list(owner)
                                .singleOrNull { it.fileName == previousAttachmentName }
                                ?.let { old ->
                                    if (ownerBackendChanged) {
                                        facade.forgetLocalAttachment(old.id)
                                    } else {
                                        facade.deleteAttachment(
                                            attachmentId = old.id,
                                            bitwardenContext = bitwardenContext,
                                            keepassContext = keepassContext
                                        )
                                    }
                                }
                        } else {
                            repository.updateItem(
                                item.copy(
                                    bitwardenLocalModified = true,
                                    syncStatus = "PENDING",
                                    updatedAt = Date()
                                )
                            )
                        }
                    }
                    item.bitwardenVaultId?.let { bitwardenRepository?.requestLocalMutationSync(it) }
                }
                Unit
            } finally {
                bitwardenContext?.wrappingKey?.clear()
            }
        }.onFailure { if (it is CancellationException) throw it }
        } finally {
            copiedBytes?.fill(0)
        }
    }

    /** Read before moving an owner, while its source backend identity is still valid. */
    suspend fun readImage(secureItemId: Long, fileName: String): ByteArray = withContext(Dispatchers.IO) {
        val facade = requireNotNull(attachmentFacade)
        val item = requireNotNull(repository.getItemById(secureItemId))
        val attachment = facade.list(AttachmentOwner.secureItem(secureItemId))
            .singleOrNull { it.fileName == fileName }
            ?: error("Card face attachment is unavailable")
        val keepass = item.keepassDatabaseId?.let { databaseId ->
            item.keepassEntryUuid?.takeIf(String::isNotBlank)?.let {
                AttachmentFacade.KeePassContext(databaseId, it)
            }
        }
        val vault = item.bitwardenVaultId?.let { id ->
            bitwardenRepository?.getAllVaultsFlow()?.first()?.firstOrNull { it.id == id }
        }
        val bitwarden = vault?.let {
            item.bitwardenCipherId?.takeIf(String::isNotBlank)?.let { cipherId ->
                bitwardenRepository?.fetchAttachmentCipherSnapshot(vault, cipherId)?.context
            } ?: bitwardenRepository?.getAttachmentBitwardenContext(vault, item.bitwardenCipherId)
        }
        try {
            facade.readAttachmentBytes(attachment.id, 25 * 1024 * 1024, bitwarden, keepass)
        } finally {
            bitwarden?.wrappingKey?.clear()
        }
    }
}
