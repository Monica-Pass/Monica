package takagi.ru.monica.utils

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import takagi.ru.monica.security.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import takagi.ru.monica.credentialexchange.ImportDestinationWriter
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordHistoryEntry
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.passkey.PasskeyPrivateKeyStore
import takagi.ru.monica.util.TotpDataResolver
import takagi.ru.monica.steam.data.SteamAccountRepository
import takagi.ru.monica.steam.data.SteamDatabase
import takagi.ru.monica.transfer.*

data class RestoreApplyStats(
    val passwordImported: Int,
    val passwordSkipped: Int,
    val passwordFailed: Int,
    val secureItemImported: Int,
    val secureItemSkipped: Int,
    val secureItemFailed: Int,
    val passkeyImported: Int,
    val passkeySkipped: Int,
    val passkeyFailed: Int,
    val failedPasswordDetails: List<String>,
    val failedSecureItemDetails: List<String>,
    val steamAccountImported: Int = 0,
    val steamAccountFailed: Int = 0,
    val nativeTokenImported: Int = 0,
    val nativeTokenSkipped: Int = 0,
    val nativeTokenFailed: Int = 0,
    val fieldsWritten: Int = 0,
    val historyWritten: Int = 0,
    val attachmentsWritten: Int = 0,
    val supplementalErrors: Int = 0,
    val secureWrittenByType: Map<String, Int> = emptyMap(),
) {
    fun totalImported(): Int = passwordImported + secureItemImported + passkeyImported + steamAccountImported + nativeTokenImported
}

object BackupRestoreApplier {
    /**
     * 恢复期间抑制「改动后自动同步」：恢复会写入大量行，若因此触发上传，
     * 刚恢复的数据会被整包传回远端，覆盖掉那个可能更完整的备份。
     */
    suspend fun applyRestoreResult(
        context: Context,
        restoreResult: RestoreResult,
        passwordRepository: PasswordRepository,
        secureItemRepository: SecureItemRepository,
        localOnlyDedup: Boolean,
        logTag: String,
        destinationWriter: ImportDestinationWriter? = null,
        progress: TransferProgressReporter = TransferProgressReporter.None,
    ): RestoreApplyStats = ChangeTriggeredBackupScheduler.withoutTriggering {
        val bindingGeneration = SessionManager.lockGeneration.value
        val bindingStartedUnlocked = SessionManager.isUnlocked.value
        try {
            if (destinationWriter == null) {
                val content = restoreResult.content
                val sourceCounts = content.secureItems.groupingBy { it.id }.eachCount()
                val owners = content.portableAttachments.entries.mapNotNull { it.parentSecureItemId } +
                    content.attachments.mapNotNull { it.parentSecureItemId }
                // Check before entering even the replacement transaction: an owner is not
                // recoverable by guessing between source rows or consulting destination ids.
                require(owners.all { sourceCounts[it] == 1 }) {
                    "Backup attachment has a missing or ambiguous secure-item owner"
                }
            }
            destinationWriter?.validate(includesPasswords = restoreResult.content.passwords.isNotEmpty())
            suspend fun apply(): RestoreApplyStats = applyRestoreResultInternal(
                context = context,
                restoreResult = restoreResult,
                passwordRepository = passwordRepository,
                secureItemRepository = secureItemRepository,
                localOnlyDedup = localOnlyDedup || restoreResult.overwriteLocal,
                logTag = logTag,
                destinationWriter = destinationWriter,
                bindingGeneration = bindingGeneration,
                bindingStartedUnlocked = bindingStartedUnlocked,
                progress = progress,
            )
            val stats = if (restoreResult.overwriteLocal) {
                require(destinationWriter == null) { "Local replacement cannot target an external database" }
                require(restoreResult.report.failedItems.isEmpty()) { "Incomplete backup cannot replace local data" }
                val content = restoreResult.content
                require(content.passwords.isNotEmpty() || content.secureItems.isNotEmpty() ||
                    content.passkeys.isNotEmpty() || content.steamMaFiles.isNotEmpty()) { "Empty replacement backup" }
                require(content.nativeTokens.isEmpty()) { "Native tokens require an explicit database destination" }
                LocalBackupReplacement.apply(
                    database = PasswordDatabase.getDatabase(context),
                    steamDatabase = if (content.steamMaFiles.isEmpty()) null else SteamDatabase.getDatabase(context),
                ) {
                    apply().also { progress.report(TransferProgress(TransferPhase.WRITING)) }
                }
            } else apply()
            if (!restoreResult.overwriteLocal) progress.report(TransferProgress(TransferPhase.WRITING))
            destinationWriter?.finish()
            if (destinationWriter == null) stats else stats.copy(
                passwordImported = stats.passwordImported - destinationWriter.uncommittedPasswordCount,
                passwordFailed = stats.passwordFailed + destinationWriter.uncommittedPasswordCount,
                secureItemImported = stats.secureItemImported - destinationWriter.uncommittedSecureItemCount,
                secureItemFailed = stats.secureItemFailed + destinationWriter.uncommittedSecureItemCount,
                passkeyImported = stats.passkeyImported - destinationWriter.uncommittedPasskeyCount,
                passkeyFailed = stats.passkeyFailed + destinationWriter.uncommittedPasskeyCount,
            )
        } catch (error: Throwable) {
            withContext(NonCancellable) { destinationWriter?.discardUncommitted() }
            throw error
        } finally {
            // Staged attachment plaintext must also be removed on unlock/write/cancellation failures.
            restoreResult.content.portableAttachments.close()
        }
    }

    private suspend fun importNativeToken(writer: ImportDestinationWriter?, token: NativeTokenBackup): Int = try {
        if (writer?.insertNativeToken(token) == true) 1 else 0
    } catch (cancelled: CancellationException) { throw cancelled }
    catch (_: Exception) { -1 }

    private suspend fun applyRestoreResultInternal(
        context: Context,
        restoreResult: RestoreResult,
        passwordRepository: PasswordRepository,
        secureItemRepository: SecureItemRepository,
        localOnlyDedup: Boolean,
        logTag: String,
        destinationWriter: ImportDestinationWriter?,
        bindingGeneration: Long,
        bindingStartedUnlocked: Boolean,
        progress: TransferProgressReporter,
    ): RestoreApplyStats {
        var customFieldCount = 0
        var historyCount = 0
        var attachmentRestored = 0
        var supplementalErrors = 0
        fun supplementalFailure() {
            supplementalErrors++
            destinationWriter?.recordSupplementalFailure()
            check(!restoreResult.overwriteLocal) { "Replacement supplemental data could not be restored" }
        }
        val content = restoreResult.content
        val passwords = content.passwords
        val passwordHistory = content.passwordHistory
        val secureItems = content.secureItems
        val passkeys = content.passkeys
        val steamMaFiles = content.steamMaFiles
        val securityManager = SecurityManager(context)
        val total = (passwords.size + secureItems.size + passkeys.size + steamMaFiles.size + content.nativeTokens.size).toLong()
        var processed = 0L
        fun reportItem() = progress.report(TransferProgress(TransferPhase.PREPARING, processed++, total))

        android.util.Log.d(logTag, "===== 开始恢复 =====")
        android.util.Log.d(logTag, "备份中密码数量: ${passwords.size}")
        android.util.Log.d(logTag, "备份中安全项数量: ${secureItems.size}")
        android.util.Log.d(logTag, "备份中通行密钥数量: ${passkeys.size}")
        android.util.Log.d(logTag, "备份中Steam maFile数量: ${steamMaFiles.size}")
        android.util.Log.d(logTag, "Restore report issues: ${restoreResult.report.hasIssues()}")

        val passwordIdMap = mutableMapOf<Long, Long>()
        // Fields are written after references have been remapped. Compare pending fields
        // as well as committed ones when two rows share the same login.
        val newLocalFields = mutableMapOf<Long, List<CustomFieldBackupEntry>>()
        val database = PasswordDatabase.getDatabase(context)
        val sourcePasswordCounts = passwords.groupingBy { it.id }.eachCount()
        val sourceSecureItemCounts = secureItems.groupingBy { it.id }.eachCount()
        val sourceNotes = secureItems.filter { it.itemType == ItemType.NOTE.name }.associateBy { it.id }
        val ordinaryBoundPasswords = mutableMapOf<Long, takagi.ru.monica.data.PasswordEntry>()
        val attachedSecureItemIds = content.portableAttachments.entries.mapNotNull { it.parentSecureItemId }.toSet() +
            content.attachments.mapNotNull { it.parentSecureItemId }
        val relatedSecureItemIds = passwords.mapNotNull { it.boundNoteId }.toSet() + attachedSecureItemIds
        var passwordCount = 0
        var passwordSkipped = 0
        var passwordFailed = 0
        val failedPasswordDetails = mutableListOf<String>()

        passwords.forEach { password ->
            reportItem()
            try {
                if (password.isDeleted && destinationWriter?.acceptsDeletedRecords == false) {
                    passwordSkipped++
                    return@forEach
                }
                val originalId = password.id
                if (destinationWriter == null && password.boundNoteId != null) {
                    require(password.keepassDatabaseId == null && password.mdbxDatabaseId == null &&
                        password.bitwardenVaultId == null) { "Ordinary note binding requires a local password" }
                    require(sourcePasswordCounts[originalId] == 1 &&
                        sourceSecureItemCounts[password.boundNoteId] == 1 &&
                        sourceNotes.containsKey(password.boundNoteId)) {
                        "Bound note is missing, has the wrong type, or has an ambiguous source identity"
                    }
                }
                val snapshot = ImportedPasswordSnapshot(
                        title = password.title,
                        username = password.username,
                        website = password.website,
                        password = password.password,
                        notes = password.notes,
                        email = password.email,
                        phone = password.phone,
                        authenticatorKey = password.authenticatorKey,
                        addressLine = password.addressLine, city = password.city, state = password.state,
                        zipCode = password.zipCode, country = password.country,
                        creditCardNumber = password.creditCardNumber, creditCardHolder = password.creditCardHolder,
                        creditCardExpiry = password.creditCardExpiry, creditCardCVV = password.creditCardCVV,
                    )
                val importedFields = content.customFieldsMap[password.id].orEmpty()
                val existingEntry = if (destinationWriter != null) destinationWriter.findPassword(snapshot, importedFields, isDeleted = password.isDeleted)
                    // Replacement preserves each source identity, including identical logins.
                    // A linked project must also own its password and note during merge.
                    else if (restoreResult.overwriteLocal || password.boundNoteId != null) null
                    else PasswordImportDuplicateResolver.findMatchingEntry(
                        passwordRepository, securityManager, snapshot, localOnlyDedup,
                        includeCandidate = { candidate ->
                            val fields = newLocalFields[candidate.id]
                                ?: database.customFieldDao().getFieldsByEntryIdSync(candidate.id).map {
                                    CustomFieldBackupEntry(it.title, it.value, it.isProtected)
                                }
                            fields == importedFields
                        },
                        deletedOnly = password.isDeleted,
                    )
                if (existingEntry == null) {
                    val encryptedImportedPassword = encryptImportedPasswordForDisplay(
                        password.password, securityManager, logTag,
                        reuseVerifiedMdk = destinationWriter?.destination?.mdbxId != null,
                    )
                    val encryptedImportedAuthenticatorKey = encryptImportedAuthenticatorKey(
                        value = password.authenticatorKey,
                        securityManager = securityManager
                    )

                    val importedEntry = password.copy(
                            id = 0,
                            password = encryptedImportedPassword,
                            authenticatorKey = encryptedImportedAuthenticatorKey,
                            // A backup id is never a valid destination relationship, even briefly.
                            boundNoteId = if (destinationWriter == null) null else password.boundNoteId,
                        )
                    val newId = destinationWriter?.insertPassword(importedEntry, importedFields)
                        ?: passwordRepository.insertPasswordEntry(importedEntry)
                    if (newId > 0) {
                        passwordIdMap[originalId] = newId
                        if (destinationWriter == null && importedFields.isNotEmpty()) {
                            newLocalFields[newId] = importedFields
                        }
                        if (destinationWriter == null && password.boundNoteId != null) {
                            ordinaryBoundPasswords[newId] = password
                        } else passwordCount++
                    } else {
                        passwordFailed++
                        android.util.Log.e(logTag, "Failed to insert password, returned ID <= 0")
                    }
                } else {
                    passwordIdMap[originalId] = existingEntry.id
                    destinationWriter?.trackPassword(existingEntry.id)
                    if (
                        destinationWriter == null &&
                        !password.customIconType.equals("NONE", ignoreCase = true) &&
                        existingEntry.customIconType.equals("NONE", ignoreCase = true)
                    ) {
                        val patchedEntry = existingEntry.copy(
                            customIconType = password.customIconType,
                            customIconValue = password.customIconValue?.let { java.io.File(it).name },
                            customIconUpdatedAt = password.customIconUpdatedAt
                        )
                        passwordRepository.updatePasswordEntry(patchedEntry)
                    }
                    passwordSkipped++
                }
            } catch (e: Exception) {
                if (e is CancellationException || restoreResult.overwriteLocal) {
                    throw e
                }
                passwordFailed++
                val detail = "${password.title} (${password.username}): ${e.message}"
                failedPasswordDetails.add(detail)
                android.util.Log.e(logTag, "Failed to import password: ${e.javaClass.simpleName}")
            }
        }

        passwords.forEach { password ->
            if (password.ssoRefEntryId != null && password.ssoRefEntryId > 0) {
                try {
                    val originalRefId = password.ssoRefEntryId
                    val originalId = password.id
                    val currentId = passwordIdMap[originalId]

                    if (currentId != null && (destinationWriter == null || destinationWriter.isNewPassword(currentId))) {
                        val newRefId = passwordIdMap[originalRefId]
                        val existingEntry = passwordRepository.getPasswordEntryById(currentId)

                        if (existingEntry != null) {
                            if (newRefId != null) {
                                if (newRefId != existingEntry.ssoRefEntryId) {
                                    val updatedEntry = existingEntry.copy(ssoRefEntryId = newRefId)
                                    if (destinationWriter != null) destinationWriter.updateNewPassword(updatedEntry)
                                    else passwordRepository.updatePasswordEntry(updatedEntry)
                                    android.util.Log.d(
                                        logTag,
                                        "Updated ssoRefEntryId from $originalRefId to $newRefId"
                                    )
                                }
                            } else if (existingEntry.ssoRefEntryId != null) {
                                val updatedEntry = existingEntry.copy(ssoRefEntryId = null)
                                if (destinationWriter != null) destinationWriter.updateNewPassword(updatedEntry)
                                else passwordRepository.updatePasswordEntry(updatedEntry)
                                android.util.Log.w(
                                    logTag,
                                    "Cleared invalid ssoRefEntryId $originalRefId (referenced password not found)"
                                )
                            }
                        }
                    }
                } catch (e: Exception) {
                    if (e is CancellationException || restoreResult.overwriteLocal) {
                        throw e
                    }
                    supplementalFailure()
                    android.util.Log.w(logTag, "Failed to update ssoRefEntryId: ${e.javaClass.simpleName}")
                }
            }
        }

        if (content.customFieldsMap.isNotEmpty()) {
            val customFieldDao = PasswordDatabase.getDatabase(context).customFieldDao()
            val restoredFieldIds = mutableSetOf<Long>()

            content.customFieldsMap.forEach { (originalId, fields) ->
                val newId = passwordIdMap[originalId]
                if (newId != null && fields.isNotEmpty() &&
                    (destinationWriter?.isNewPassword(newId) ?: (newId in newLocalFields)) &&
                    restoredFieldIds.add(newId)
                ) {
                    try {
                        fields.forEachIndexed { index, fieldBackup ->
                            val customField = CustomField(
                                id = 0,
                                entryId = newId,
                                title = fieldBackup.title,
                                value = fieldBackup.value,
                                isProtected = fieldBackup.isProtected,
                                sortOrder = index
                            )
                            customFieldDao.insert(customField)
                            customFieldCount++
                        }
                    } catch (e: Exception) {
                        if (e is CancellationException || restoreResult.overwriteLocal) {
                            throw e
                        }
                        supplementalFailure()
                    android.util.Log.w(logTag, "Failed to restore custom fields: ${e.javaClass.simpleName}")
                    }
                }
            }

            if (customFieldCount > 0) {
                android.util.Log.d(logTag, "Restored $customFieldCount custom fields")
            }
        }

        // 附件恢复：优先使用 portable 格式，它会在当前设备重新生成 localPath/wrappedCek；
        // 旧 attachments 格式只作为同机/旧备份兼容 fallback。
        // 对应 spec Requirement 9.5 / 9.6。
        if (content.portableAttachments.isNotEmpty) {
            val attachmentDao = PasswordDatabase.getDatabase(context).attachmentDao()
            var attachmentSkipped = 0
            var attachmentMissingPayload = 0
            var attachmentUnmappedParent = 0
            val now = System.currentTimeMillis()
            content.portableAttachments.entries.forEach { entry ->
                val originalPasswordId = entry.parentPasswordId ?: return@forEach
                val mappedParentId = passwordIdMap[originalPasswordId]
                if (mappedParentId == null) {
                    attachmentUnmappedParent++
                    supplementalFailure()
                    return@forEach
                }
                val payload = content.portableAttachments.payloads[entry.payloadPath]
                if (payload == null || !payload.isFile) {
                    attachmentMissingPayload++
                    supplementalFailure()
                    return@forEach
                }
                val existingForParent = attachmentDao.getAllByParent(mappedParentId)
                val duplicate = existingForParent.any { existing ->
                    existing.fileName == entry.fileName &&
                        existing.sizeBytes == entry.sizeBytes &&
                        existing.sha256Hex != null &&
                        existing.sha256Hex == entry.sha256Hex
                }
                if (duplicate) {
                    attachmentSkipped++
                    return@forEach
                }
                try {
                    val attachment = takagi.ru.monica.attachments.backup.PortableAttachmentBackup
                        .materialize(context, entry, payload, mappedParentId, now)
                    attachmentDao.insert(attachment)
                    attachmentRestored++
                } catch (e: Exception) {
                    supplementalFailure()
                    if (e is CancellationException || restoreResult.overwriteLocal) {
                        throw e
                    }
                    android.util.Log.w(
                        logTag,
                        "Portable attachment restore failed: ${e.javaClass.simpleName}"
                    )
                }
            }
            android.util.Log.d(
                logTag,
                "Restored password portable attachments: restored=$attachmentRestored skipped=$attachmentSkipped missingPayload=$attachmentMissingPayload unmappedParent=$attachmentUnmappedParent"
            )
        } else if (content.attachments.isNotEmpty()) {
            val attachmentDao = PasswordDatabase.getDatabase(context).attachmentDao()
            val storageDir = java.io.File(context.filesDir, "secure_attachments")
            var attachmentSkipped = 0
            var attachmentMissingBlob = 0
            var attachmentUnmappedParent = 0
            val now = System.currentTimeMillis()
            content.attachments.forEach { entry ->
                val originalPasswordId = entry.parentPasswordId ?: return@forEach
                val mappedParentId = passwordIdMap[originalPasswordId]
                if (mappedParentId == null) {
                    attachmentUnmappedParent++
                    supplementalFailure()
                    return@forEach
                }
                val blob = java.io.File(storageDir, entry.localPath)
                if (!blob.isFile) {
                    attachmentMissingBlob++
                    supplementalFailure()
                    return@forEach
                }
                val existingForParent = attachmentDao.getAllByParent(mappedParentId)
                val duplicate = existingForParent.any { existing ->
                    existing.localPath == entry.localPath ||
                        (existing.fileName == entry.fileName &&
                            existing.sizeBytes == entry.sizeBytes &&
                            existing.sha256Hex != null &&
                            existing.sha256Hex == entry.sha256Hex)
                }
                if (duplicate) {
                    attachmentSkipped++
                    return@forEach
                }
                val attachment = with(
                    takagi.ru.monica.attachments.backup.AttachmentBackupCodec
                ) { entry.toAttachment(now) }.copy(parentPasswordId = mappedParentId)
                try {
                    attachmentDao.insert(attachment)
                    attachmentRestored++
                } catch (e: Exception) {
                    supplementalFailure()
                    if (e is CancellationException || restoreResult.overwriteLocal) {
                        throw e
                    }
                    android.util.Log.w(
                        logTag,
                        "Legacy attachment upsert failed: ${e.javaClass.simpleName}"
                    )
                }
            }
            android.util.Log.d(
                logTag,
                "Restored password legacy attachments: restored=$attachmentRestored skipped=$attachmentSkipped missingBlob=$attachmentMissingBlob unmappedParent=$attachmentUnmappedParent"
            )
        }

        if (passwordHistory.isNotEmpty()) {
            passwordHistory.forEach { historyEntry ->
                val mappedEntryId = passwordIdMap[historyEntry.entryId] ?: return@forEach
                if (destinationWriter != null && !destinationWriter.isNewPassword(mappedEntryId)) return@forEach
                try {
                    // The restore owns this Room database. A repository supplied by
                    // a background entry point may not have its optional history DAO.
                    PasswordDatabase.getDatabase(context).passwordHistoryDao().insert(
                        PasswordHistoryEntry(
                            entryId = mappedEntryId,
                            password = encryptImportedPasswordForDisplay(
                                historyEntry.password,
                                securityManager,
                                logTag
                            ),
                            lastUsedAt = java.util.Date(historyEntry.lastUsedAt)
                        )
                    )
                    historyCount++
                } catch (e: Exception) {
                    if (e is CancellationException || restoreResult.overwriteLocal) {
                        throw e
                    }
                    supplementalFailure()
                    android.util.Log.w(
                        logTag,
                        "Failed to restore password history: ${e.javaClass.simpleName}"
                    )
                }
            }

            if (historyCount > 0) {
                android.util.Log.d(logTag, "Restored $historyCount password history entries")
            }
        }

        val secureWritten = mutableMapOf<String, Int>()
        var secureItemCount = 0
        var secureItemSkipped = 0
        var secureItemFailed = 0
        val secureItemIdMap = mutableMapOf<Long, Long>()
        val failedSecureItemDetails = mutableListOf<String>()
        var passkeyCountImported = 0
        var passkeySkipped = 0
        var passkeyFailed = 0
        val json = Json { ignoreUnknownKeys = true }

        secureItems.forEach { exportItem ->
            reportItem()
            try {
                if (exportItem.isDeleted && destinationWriter?.acceptsDeletedRecords == false) {
                    secureItemSkipped++
                    return@forEach
                }
                val itemType = ItemType.valueOf(exportItem.itemType)
                if (destinationWriter != null && !destinationWriter.canImportSecureItem(itemType)) {
                    secureItemSkipped++
                    return@forEach
                }
                // Compare the same representation that is persisted after remapping an OTP binding.
                // Older backups may omit default JSON properties that the parser supplies on save.
                val importedItemData = if (destinationWriter != null && itemType == ItemType.TOTP) {
                    val portable = PortableTotpBackupCodec.encode(exportItem.itemData, exportItem.title,
                        securityManager::decryptDataIfMonicaCiphertext)
                    val data = TotpDataResolver.parseStoredItemData(portable, fallbackIssuer = exportItem.title,
                        decryptIfNeeded = securityManager::decryptDataIfMonicaCiphertext)
                        ?: throw IllegalArgumentException("Unable to parse TOTP data")
                    PortableTotpBackupCodec.withBindings(portable, data.copy(categoryId = null, keepassDatabaseId = null))
                } else exportItem.itemData
                val existingItem = if (destinationWriter == null && itemType != ItemType.TOTP) {
                    OrdinaryRestoreDuplicatePolicy.findMatchingItem(
                        database = database,
                        securityManager = securityManager,
                        incoming = exportItem,
                        hasIncomingRelations = exportItem.id in relatedSecureItemIds ||
                            sourceSecureItemCounts[exportItem.id] != 1,
                    )
                } else secureItemRepository.findDuplicateSecureItem(
                    itemType,
                    importedItemData,
                    exportItem.title,
                    localOnly = localOnlyDedup,
                    includeCandidate = {
                        (destinationWriter == null && (itemType != ItemType.TOTP ||
                            (it.notes == exportItem.notes && it.title == exportItem.title))) ||
                            (destinationWriter != null && destinationWriter.destination.contains(it) && it.notes == exportItem.notes)
                    },
                    requireSamePayload = destinationWriter != null || itemType == ItemType.TOTP,
                    deletedOnly = destinationWriter != null && exportItem.isDeleted
                )

                if (existingItem == null) {
                    var finalItemData = if (itemType == ItemType.TOTP) {
                        PortableTotpBackupCodec.encode(
                            storedItemData = importedItemData,
                            entryTitle = exportItem.title,
                            decryptIfNeeded = securityManager::decryptDataIfMonicaCiphertext
                        )
                    } else {
                        importedItemData
                    }
                    if (itemType == ItemType.TOTP) {
                        try {
                            val totpData = TotpDataResolver.parseStoredItemData(
                                itemData = finalItemData,
                                fallbackIssuer = exportItem.title,
                                decryptIfNeeded = securityManager::decryptDataIfMonicaCiphertext
                            ) ?: throw IllegalArgumentException("Unable to parse TOTP data")
                            if (totpData.boundPasswordId != null && totpData.boundPasswordId != 0L) {
                                val newBoundId = passwordIdMap[totpData.boundPasswordId]
                                if (newBoundId != null) {
                                    val updatedTotpData = totpData.copy(boundPasswordId = newBoundId)
                                    val updatedJson = PortableTotpBackupCodec.withBindings(finalItemData, updatedTotpData)
                                    finalItemData = updatedJson
                                    android.util.Log.d(logTag, "Updated TOTP binding to Password ID $newBoundId")
                                } else if (destinationWriter != null) {
                                    finalItemData = PortableTotpBackupCodec.withBindings(finalItemData, totpData.copy(boundPasswordId = null,
                                        categoryId = null, keepassDatabaseId = null))
                                }
                            }
                        } catch (e: Exception) {
                            // Report this row as failed; never count unreadable OTP data as restored.
                            throw e
                        }
                    }

                    val secureItem = takagi.ru.monica.data.SecureItem(
                        id = 0,
                        itemType = itemType,
                        title = exportItem.title,
                        itemData = encodeSecureItemDataForLocalStorage(
                            itemType = itemType,
                            itemData = finalItemData,
                            securityManager = securityManager
                        ),
                        notes = exportItem.notes,
                        isFavorite = exportItem.isFavorite,
                        sortOrder = exportItem.sortOrder,
                        imagePaths = exportItem.imagePaths,
                        isDeleted = exportItem.isDeleted,
                        deletedAt = exportItem.deletedAt?.let { java.util.Date(it) },
                        isArchived = exportItem.isArchived,
                        archivedAt = exportItem.archivedAt?.let { java.util.Date(it) },
                        createdAt = java.util.Date(exportItem.createdAt),
                        updatedAt = java.util.Date(exportItem.updatedAt),
                        categoryId = exportItem.categoryId
                    )
                    val newId = destinationWriter?.insertSecureItem(secureItem)
                        ?: secureItemRepository.insertItem(secureItem)
                    if (destinationWriter == null) check(newId > 0L) { "Secure item insert returned no row" }
                    if (newId > 0L) {
                        secureItemIdMap[exportItem.id] = newId
                    }
                    secureWritten[itemType.name] = (secureWritten[itemType.name] ?: 0) + 1
                    secureItemCount++
                } else {
                    secureItemIdMap[exportItem.id] = existingItem.id
                    destinationWriter?.trackSecureItem(existingItem.id)
                    secureItemSkipped++
                }
            } catch (e: Exception) {
                if (e is CancellationException || restoreResult.overwriteLocal) {
                    throw e
                }
                secureItemFailed++
                val detail = "${exportItem.title} (${exportItem.itemType}): ${e.message}"
                failedSecureItemDetails.add(detail)
                android.util.Log.e(logTag, "Failed to import secure item: ${e.javaClass.simpleName}")
            }
        }

        // Publish only the successfully mapped NOTE into the newly inserted password. Until
        // this point cancellation or a failed note write leaves an independent, unbound row.
        ordinaryBoundPasswords.forEach { (id, source) ->
            val noteId = secureItemIdMap[requireNotNull(source.boundNoteId)]
            if (noteId == null) {
                currentCoroutineContext().ensureActive()
                val reason = "Bound note was not restored; the new password remains unbound"
                check(!restoreResult.overwriteLocal) { reason }
                passwordFailed++
                failedPasswordDetails.add("${source.title} (${source.username}): $reason")
                return@forEach
            }
            try {
                database.withTransaction {
                    val importingContext = currentCoroutineContext()
                    importingContext.ensureActive()
                    if (!bindingStartedUnlocked) throw CancellationException("Restore note binding was not authorized")
                    val note = requireNotNull(database.secureItemDao().getItemById(noteId))
                    check(note.itemType == ItemType.NOTE) { "Restored relationship is not a note" }
                    val entry = requireNotNull(passwordRepository.getPasswordEntryById(id))
                    check(entry.boundNoteId == null) { "New password binding changed during restore" }
                    check(entry.keepassDatabaseId == null && entry.mdbxDatabaseId == null &&
                        entry.bitwardenVaultId == null) { "New password ownership changed during restore" }
                    val statement = database.openHelper.writableDatabase.compileStatement(
                        "UPDATE password_entries SET boundNoteId = ? WHERE id = ? AND boundNoteId IS NULL " +
                            "AND keepassDatabaseId IS NULL AND mdbx_database_id IS NULL AND bitwarden_vault_id IS NULL " +
                            "AND EXISTS (SELECT 1 FROM secure_items WHERE id = ? AND itemType = 'NOTE')"
                    )
                    statement.use {
                        it.bindLong(1, noteId)
                        it.bindLong(2, id)
                        it.bindLong(3, noteId)
                        // Keep only the single local SQL publication under the session monitor.
                        // Local boundNoteId has no remote mutation/mirror side effects.
                        val published = SessionManager.publishAtGeneration(bindingGeneration) {
                            importingContext.ensureActive()
                            check(it.executeUpdateDelete() == 1) { "New password binding changed during restore" }
                            importingContext.ensureActive()
                            true
                        }
                        if (published != true) throw CancellationException("Restore note binding session changed")
                    }
                    // A lock/cancel while preparing or updating this row rolls back the transaction.
                    if (SessionManager.publishAtGeneration(bindingGeneration) {
                            importingContext.ensureActive()
                            true
                        } != true) throw CancellationException("Restore note binding session changed")
                }
                passwordCount++
            } catch (error: Exception) {
                if (error is CancellationException || restoreResult.overwriteLocal) throw error
                passwordFailed++
                failedPasswordDetails.add("${source.title} (${source.username}): ${error.message}")
                android.util.Log.w(logTag, "Failed to restore password note binding: ${error.javaClass.simpleName}")
            }
        }

        if (destinationWriter != null) passwords.forEach { source ->
            val id = passwordIdMap[source.id] ?: return@forEach
            val noteId = source.boundNoteId?.let(secureItemIdMap::get) ?: return@forEach
            if (destinationWriter.isNewPassword(id)) {
                passwordRepository.getPasswordEntryById(id)?.let { destinationWriter.updateNewPassword(it.copy(boundNoteId = noteId)) }
            }
        }

        if (passkeys.isNotEmpty()) {
            val passkeyDao = PasswordDatabase.getDatabase(context).passkeyDao()
            passkeys.forEach { passkey ->
                reportItem()
                try {
                    if (destinationWriter != null && !destinationWriter.canImportPasskey(passkey)) {
                        passkeySkipped++
                        return@forEach
                    }
                    val existing = if (destinationWriter != null) {
                        destinationWriter.findPasskey(passkey)
                    } else if (localOnlyDedup) {
                        passkeyDao.getLocalPasskeyById(passkey.credentialId)
                    } else {
                        passkeyDao.getPasskeyById(passkey.credentialId)
                    }
                    if (existing == null) {
                        val mappedBoundPasswordId = passkey.boundPasswordId?.let { oldId ->
                            passwordIdMap[oldId]
                        }
                        if (destinationWriter != null) {
                            destinationWriter.insertPasskey(passkey.copy(boundPasswordId = mappedBoundPasswordId))
                        } else {
                            passkeyDao.insert(
                                PasskeyPrivateKeyStore.protectPasskey(
                                    context,
                                    passkey.copy(boundPasswordId = mappedBoundPasswordId)
                                )
                            )
                        }
                        passkeyCountImported++
                    } else {
                        passkeySkipped++
                    }
                } catch (e: Exception) {
                    if (e is CancellationException || restoreResult.overwriteLocal) {
                        throw e
                    }
                    if (e is CancellationException || restoreResult.overwriteLocal) throw e
                    passkeyFailed++
                    android.util.Log.e(
                        logTag,
                        "Failed to import passkey: ${e.javaClass.simpleName}"
                    )
                }
            }
        }

        attachmentRestored += restoreSecureItemAttachments(
            context = context,
            content = content,
            secureItemIdMap = secureItemIdMap,
            logTag = logTag,
            onFailure = { supplementalFailure() }
        )

        var steamAccountImported = 0
        var steamAccountFailed = 0
        if (steamMaFiles.isNotEmpty()) {
            val steamRepository = SteamAccountRepository(
                SteamDatabase.getDatabase(context).steamAccountDao(),
                securityManager
            )
            steamMaFiles.forEach { payload ->
                reportItem()
                try {
                    if (destinationWriter == null) steamRepository.upsertFromMaFile(payload)
                    else destinationWriter.insertSteam(payload)
                    steamAccountImported++
                } catch (e: Exception) {
                    if (e is CancellationException || restoreResult.overwriteLocal) {
                        throw e
                    }
                    if (e is CancellationException || restoreResult.overwriteLocal) throw e
                    steamAccountFailed++
                    android.util.Log.e(
                        logTag,
                        "Failed to import Steam maFile: ${e.javaClass.simpleName}"
                    )
                }
            }
        }

        var nativeTokenImported = 0
        var nativeTokenSkipped = 0
        var nativeTokenFailed = 0
        for (token in content.nativeTokens) {
            reportItem()
            when (importNativeToken(destinationWriter, token)) {
                1 -> nativeTokenImported++
                0 -> nativeTokenSkipped++
                else -> nativeTokenFailed++
            }
        }

        android.util.Log.d(logTag, "===== 导入统计 =====")
        android.util.Log.d(logTag, "成功导入密码: $passwordCount")
        android.util.Log.d(logTag, "跳过重复密码: $passwordSkipped")
        android.util.Log.d(logTag, "导入失败密码: $passwordFailed")
        android.util.Log.d(logTag, "成功导入安全项: $secureItemCount")
        android.util.Log.d(logTag, "跳过重复安全项: $secureItemSkipped")
        android.util.Log.d(logTag, "导入失败安全项: $secureItemFailed")
        android.util.Log.d(logTag, "成功导入通行密钥: $passkeyCountImported")
        android.util.Log.d(logTag, "跳过重复通行密钥: $passkeySkipped")
        android.util.Log.d(logTag, "导入失败通行密钥: $passkeyFailed")
        android.util.Log.d(logTag, "成功导入Steam maFile: $steamAccountImported")
        android.util.Log.d(logTag, "导入失败Steam maFile: $steamAccountFailed")
        android.util.Log.d(logTag, "总计: ${passwordCount + passwordSkipped + passwordFailed} vs 备份中: ${passwords.size}")

        return RestoreApplyStats(
            passwordImported = passwordCount,
            passwordSkipped = passwordSkipped,
            passwordFailed = passwordFailed,
            secureItemImported = secureItemCount,
            secureItemSkipped = secureItemSkipped,
            secureItemFailed = secureItemFailed,
            passkeyImported = passkeyCountImported,
            passkeySkipped = passkeySkipped,
            passkeyFailed = passkeyFailed,
            steamAccountImported = steamAccountImported,
            steamAccountFailed = steamAccountFailed,
            nativeTokenImported = nativeTokenImported,
            nativeTokenSkipped = nativeTokenSkipped,
            nativeTokenFailed = nativeTokenFailed,
            fieldsWritten = customFieldCount,
            historyWritten = historyCount,
            attachmentsWritten = attachmentRestored,
            supplementalErrors = supplementalErrors,
            secureWrittenByType = secureWritten,
            failedPasswordDetails = failedPasswordDetails,
            failedSecureItemDetails = failedSecureItemDetails
        )
    }
}

private suspend fun restoreSecureItemAttachments(
    context: Context,
    content: BackupContent,
    secureItemIdMap: Map<Long, Long>,
    logTag: String,
    onFailure: () -> Unit = {}
): Int {
    val attachmentDao = PasswordDatabase.getDatabase(context).attachmentDao()
    var restored = 0
    var skipped = 0
    var missingPayload = 0
    var unmappedParent = 0
    val now = System.currentTimeMillis()

    if (content.portableAttachments.isNotEmpty) {
        content.portableAttachments.entries.forEach { entry ->
            val originalSecureItemId = entry.parentSecureItemId ?: return@forEach
            val mappedSecureItemId = secureItemIdMap[originalSecureItemId]
            if (mappedSecureItemId == null) {
                unmappedParent++
                onFailure()
                return@forEach
            }
            val payload = content.portableAttachments.payloads[entry.payloadPath]
            if (payload == null || !payload.isFile) {
                missingPayload++
                onFailure()
                return@forEach
            }
            val existing = attachmentDao.getAllBySecureItem(mappedSecureItemId)
            val duplicate = existing.any { attachment ->
                attachment.fileName == entry.fileName &&
                    attachment.sizeBytes == entry.sizeBytes &&
                    attachment.sha256Hex != null &&
                    attachment.sha256Hex == entry.sha256Hex
            }
            if (duplicate) {
                skipped++
                return@forEach
            }
            runCatching {
                takagi.ru.monica.attachments.backup.PortableAttachmentBackup.materialize(
                    context = context,
                    entry = entry,
                    payloadFile = payload,
                    mappedOwner = takagi.ru.monica.attachments.model.AttachmentOwner.secureItem(
                        mappedSecureItemId
                    ),
                    now = now
                )
            }.onSuccess { attachment ->
                attachmentDao.insert(attachment)
                restored++
            }.onFailure { error ->
                if (error is CancellationException) throw error
                onFailure()
                android.util.Log.w(
                    logTag,
                    "Portable secure-item attachment restore failed for ${entry.payloadPath}: ${error.message}"
                )
            }
        }
        content.portableAttachments.payloads.values.distinct().forEach { payload ->
            runCatching { payload.delete() }
        }
    } else if (content.attachments.isNotEmpty()) {
        val storageDir = java.io.File(context.filesDir, "secure_attachments")
        content.attachments.forEach { entry ->
            val originalSecureItemId = entry.parentSecureItemId ?: return@forEach
            val mappedSecureItemId = secureItemIdMap[originalSecureItemId]
            if (mappedSecureItemId == null) {
                unmappedParent++
                onFailure()
                return@forEach
            }
            val blob = java.io.File(storageDir, entry.localPath)
            if (!blob.isFile) {
                missingPayload++
                onFailure()
                return@forEach
            }
            val existing = attachmentDao.getAllBySecureItem(mappedSecureItemId)
            val duplicate = existing.any { attachment ->
                attachment.localPath == entry.localPath ||
                    (attachment.fileName == entry.fileName &&
                        attachment.sizeBytes == entry.sizeBytes &&
                        attachment.sha256Hex != null &&
                        attachment.sha256Hex == entry.sha256Hex)
            }
            if (duplicate) {
                skipped++
                return@forEach
            }
            val attachment = with(takagi.ru.monica.attachments.backup.AttachmentBackupCodec) {
                entry.toAttachment(now)
            }.copy(
                parentPasswordId = null,
                parentSecureItemId = mappedSecureItemId
            )
            runCatching { attachmentDao.insert(attachment) }
                .onSuccess { restored++ }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    onFailure()
                    android.util.Log.w(
                        logTag,
                        "Legacy secure-item attachment restore failed for ${entry.localPath}: ${error.message}"
                    )
                }
        }
    }

    if (restored + skipped + missingPayload + unmappedParent > 0) {
        android.util.Log.d(
            logTag,
            "Restored secure-item attachments: restored=$restored skipped=$skipped missingPayload=$missingPayload unmappedParent=$unmappedParent"
        )
    }
    return restored
}

private fun encodeSecureItemDataForLocalStorage(
    itemType: ItemType,
    itemData: String,
    securityManager: SecurityManager
): String {
    if (itemData.isBlank()) return itemData
    if (
        itemType != ItemType.TOTP &&
        itemType != ItemType.BANK_CARD &&
        itemType != ItemType.DOCUMENT
    ) {
        return itemData
    }
    if (securityManager.looksLikeMonicaCiphertext(itemData)) {
        return itemData
    }
    return securityManager.encryptDataLegacyCompat(itemData)
}

private fun encryptImportedPasswordForDisplay(
    plainPassword: String,
    securityManager: SecurityManager,
    logTag: String,
    reuseVerifiedMdk: Boolean = false,
): String {
    // CSV and exchange readers already wrapped literal passwords, including prefix-like text.
    // Authenticate that envelope with the current key before reusing it for MDBX staging.
    val portablePassword = securityManager.decryptDataIfMonicaCiphertext(plainPassword)
    if (reuseVerifiedMdk && plainPassword.startsWith("MDK|")) return plainPassword
    val primaryEncrypted = securityManager.encryptData(portablePassword)
    val primaryReadable = runCatching { securityManager.decryptData(primaryEncrypted) }
        .getOrNull()
        ?.let { it == portablePassword }
        ?: false
    if (primaryReadable) {
        return primaryEncrypted
    }

    android.util.Log.w(
        logTag,
        "Imported password encrypted payload is not immediately readable; fallback to legacy V1"
    )
    val legacyEncrypted = securityManager.encryptDataLegacyCompat(portablePassword)
    val legacyReadable = runCatching { securityManager.decryptData(legacyEncrypted) }
        .getOrNull()
        ?.let { it == portablePassword }
        ?: false
    return if (legacyReadable) {
        legacyEncrypted
    } else {
        android.util.Log.w(
            logTag,
            "Legacy fallback is still unreadable; keep primary encrypted payload"
        )
        primaryEncrypted
    }
}

private fun encryptImportedAuthenticatorKey(
    value: String,
    securityManager: SecurityManager
): String {
    if (value.isBlank()) return ""
    val plainValue = securityManager.decryptDataIfMonicaCiphertext(value)
    return securityManager.encryptDataLegacyCompat(plainValue)
}
