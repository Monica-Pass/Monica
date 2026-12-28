package takagi.ru.monica.bitwarden.service

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive

import android.util.Base64
import takagi.ru.monica.bitwarden.sync.SyncItemType
import java.security.KeyStore

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import takagi.ru.monica.bitwarden.api.*
import takagi.ru.monica.attachments.AttachmentContainer
import takagi.ru.monica.attachments.facade.AttachmentFacade
import takagi.ru.monica.attachments.model.AttachmentOwner
import takagi.ru.monica.attachments.model.AttachmentSource
import takagi.ru.monica.bitwarden.BitwardenVaultPremiumStore
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey
import takagi.ru.monica.bitwarden.mapper.*
import takagi.ru.monica.data.*
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.data.model.BankCardData
import takagi.ru.monica.data.model.CardWalletDataCodec
import takagi.ru.monica.data.model.CardFaceAttachment
import takagi.ru.monica.data.model.DocumentData
import takagi.ru.monica.data.model.DocumentType
import takagi.ru.monica.data.model.NoteData
import takagi.ru.monica.data.model.OtpType
import takagi.ru.monica.data.model.SecureCustomField
import takagi.ru.monica.data.model.SecureCustomFieldType
import takagi.ru.monica.data.model.TotpData
import takagi.ru.monica.data.model.formatForDisplay
import takagi.ru.monica.domain.entrymapping.BitwardenTarget
import takagi.ru.monica.domain.entrymapping.EntryFieldRole
import takagi.ru.monica.domain.entrymapping.MappingDegradation
import takagi.ru.monica.notes.domain.NoteContentCodec
import takagi.ru.monica.passkey.PasskeyPrivateKeyStore
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.util.TotpDataResolver
import java.util.Date
import java.security.MessageDigest

/**
 * 多类型 Cipher 上传处理器
 * 
 * 负责将本地创建的各类条目上传到 Bitwarden 服务器
 * 支持所有类型：Password, TOTP, Card, Note, Document, Passkey
 */
class CipherUploadProcessor(
    private val context: Context,
    private val apiManager: BitwardenApiManager = BitwardenApiManager(),
    private val sessionIsActive: ((Long, SymmetricCryptoKey) -> Boolean)? = null,
    private val transportIsActive: ((BitwardenVault) -> Boolean)? = null,
    private val degradationSink: BitwardenMappingDegradationSink? = null,
) {
    private fun readCreatedCipher(wire: JsonObject, body: okhttp3.ResponseBody): CipherApiResponse {
        val source = BitwardenCipherDocument.read(body)
        val created = BitwardenCipherDocument.decode(source)
        check(created.type == wire.getValue("type").jsonPrimitive.int) { "Create response type mismatch" }
        check(created.organizationId.isNullOrBlank()) { "Create response has unexpected owner" }
        check(created.deletedDate == null) { "Created cipher is deleted" }
        check(created.revisionDate.isNotBlank()) { "Create response missing revision" }
        check(created.edit != false && created.viewPassword != false) { "Created cipher has restricted access" }
        if (BitwardenSealedCipher.isSealedData(wire["data"])) {
            check(BitwardenCipherDocument.confirmsCreate(wire, source)) { "Sealed create response differs from request" }
            check(BitwardenCipherDocument.canProject(created)) { "Invalid sealed create response format" }
        }
        return created
    }

    private val cipherSourceStore = BitwardenCipherSourceStore(context)
    private fun requireActive(vault: BitwardenVault, key: SymmetricCryptoKey) {
        check(sessionIsActive?.invoke(vault.id, key) != false && transportIsActive?.invoke(vault) != false) { "Vault session changed; local data retained" }
    }

    companion object {
        private const val TAG = "CipherUploadProcessor"
        private val passkeyUpdateMutex = Mutex()
        private const val CARD_FACE_FIELD_NAME = "Monica Card Face"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private val CIPHER_STRING_PATTERN =
            Regex("^[0-9]+\\.[A-Za-z0-9+/_=-]+\\|[A-Za-z0-9+/_=-]+(?:\\|[A-Za-z0-9+/_=-]+)?$")
        private val LEGACY_MONICA_FIELD_NAMES = setOf(
            "monicalocalid",
            "monicasecureitemid",
            "monicaitemtype",
            "monicaitemdata",
            "monicaimagepaths",
            "monicaisfavorite"
        )
        private val LEGACY_CARD_FIELD_NAMES = setOf(
            "monica_bank_name",
            "monica_bank_branch",
            "monica_card_type",
            "monica_billing_address",
            "monica_nickname",
            "monica_valid_from_month",
            "monica_valid_from_year",
            "monica_pin",
            "monica_iban",
            "monica_swift_bic",
            "monica_routing_number",
            "monica_account_number",
            "monica_branch_code",
            "monica_currency",
            "monica_customer_service_phone"
        )
        private val READABLE_CARD_FIELD_NAMES = setOf(
            "bank name",
            "bank branch",
            "cardholder first name",
            "cardholder middle name",
            "cardholder last name",

            "card type",
            "billing address",
            "nickname",
            "valid from month",
            "valid from year",
            "pin",
            "iban",
            "swift/bic",
            "routing number",
            "account number",
            "branch code",
            "currency",
            "customer service phone",
            "monica card face",
            "monica_card_face"
        )
        private val DOCUMENT_RESERVED_FIELD_NAMES = setOf(
            "monica_document_type",
            "monica_full_name",
            "monica_wallet_template",
            "monica_wallet_fields",
            "monica_boarding_pass",
            "monica_wallet_number",
            "monica_district",
            "monica_home_email",
            "monica_home_phone",
            "monica_work_email",
            "monica_work_phone",

            "monica_issue_date",
            "monica_expiry_date",
            "monica_issued_by",
            "monica_nationality",
            "monica_additional_info",
            "monica card face",
            "monica_card_face"
        )
    }
    
    private val database = PasswordDatabase.getDatabase(context)
    private val receipts = BitwardenCreateReceipts(database)
    private val passwordEntryDao = database.passwordEntryDao()
    private val secureItemDao = database.secureItemDao()
    private val passkeyDao = database.passkeyDao()
    private val securityManager = SecurityManager(context.applicationContext)
    
    private val json = Json { 
        ignoreUnknownKeys = true 
        encodeDefaults = true
    }

    init {

    }
    
    /**
     * 上传单个 SecureItem 到 Bitwarden
     */
    suspend fun uploadSecureItem(
        vault: BitwardenVault,
        item: SecureItem,
        accessToken: String,
        symmetricKey: SymmetricCryptoKey
    ): UploadItemResult {
        return try {
            val unpreparedRequest = walletRequest(item, symmetricKey)
                ?: return UploadItemResult.Error("Unsupported item type: ${item.itemType}")
            val vaultApi = apiManager.getVaultApi(vault)
            val request = BitwardenCipherUploadProtocol.create(unpreparedRequest,
                BitwardenCipherUploadProtocol.userId(vault, vaultApi, accessToken), symmetricKey)
            val wire = BitwardenSealedCipher.create(request, symmetricKey)
            val requestPayload = wire.toString()
            
            requireActive(vault, symmetricKey)
            val receipt = receipts.begin(vault, item.id, BitwardenCreateReceipts.kind(item), wire) {
                !item.isDeleted && item.bitwardenVaultId == vault.id && item.bitwardenCipherId == null && secureItemDao.getItemById(item.id) == item
            }
            val response = receipts.send(receipt) { vaultApi.createCipherSource("Bearer $accessToken", wire) }
            
            if (!response.isSuccessful) {
                receipts.rejected(receipt, response.code())
                captureRawExchange(
                    vaultId = vault.id,
                    operation = "upload_secure_item_create",
                    method = "POST",
                    endpoint = "/ciphers",
                    requestBody = requestPayload,
                    responseCode = response.code(),
                    responseBody = runCatching { response.errorBody()?.string() }.getOrNull(),
                    success = false,
                    error = "create cipher failed: ${response.code()}"
                )
                return UploadItemResult.Error("Create cipher failed: ${response.code()}")
            }
            
            val createdCipher = response.body()?.let { readCreatedCipher(wire, it) }
            if (createdCipher == null) {
                captureRawExchange(
                    vaultId = vault.id,
                    operation = "upload_secure_item_create",
                    method = "POST",
                    endpoint = "/ciphers",
                    requestBody = requestPayload,
                    responseCode = response.code(),
                    responseBody = null,
                    success = false,
                    error = "create cipher returned empty body"
                )
                return UploadItemResult.Error("Empty response")
            }

            captureRawExchange(
                vaultId = vault.id,
                operation = "upload_secure_item_create",
                method = "POST",
                endpoint = "/ciphers",
                requestBody = requestPayload,
                responseCode = response.code(),
                responseBody = runCatching { json.encodeToString(createdCipher) }.getOrNull(),
                success = true
            )
            
            val cardFaceAttachmentResult = syncManagedCardFaceAttachment(
                vault = vault,
                item = item,
                cipher = createdCipher,
                accessToken = accessToken,
                vaultKey = symmetricKey,
                phase = SyncIssuePhase.CREATE,
            )
            database.withTransaction {
                requireActive(vault, symmetricKey)
                val current = requireNotNull(secureItemDao.getItemById(item.id))
                check(current.bitwardenVaultId == vault.id) { "Create target account changed" }
                val updated = BitwardenCreateReceipts.acknowledge(item, current, createdCipher.id,
                    createdCipher.revisionDate, cardFaceAttachmentResult.isSuccess)
                secureItemDao.update(updated)
                if (BitwardenCipherDocument.confirmsCreate(wire, requireNotNull(createdCipher.sourceDocument))) {
                    cipherSourceStore.accept(vault.copy(userId = requireNotNull(request.encryptedFor)), createdCipher, updated.bitwardenRevisionDate)
                }
                receipts.finish(receipt)
                requireActive(vault, symmetricKey)
            }

            if (cardFaceAttachmentResult.isFailure) {
                return UploadItemResult.Error("Card face attachment upload failed")
            }
            
            android.util.Log.d(TAG, "Uploaded SecureItem ${item.id} as cipher ${createdCipher.id}")
            UploadItemResult.Success(createdCipher.id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            captureRawExchange(
                vaultId = vault.id,
                operation = "upload_secure_item_create",
                method = "POST",
                endpoint = "/ciphers",
                requestBody = null,
                responseCode = null,
                responseBody = null,
                success = false,
                error = e.message ?: "unknown"
            )
            android.util.Log.e(TAG, "Upload SecureItem failed: ${e.message}", e)
            UploadItemResult.Error(e.message ?: "Unknown error")
        }
    }

    /**
     * 更新单个 SecureItem 到 Bitwarden
     */
    suspend fun updateSecureItem(
        vault: BitwardenVault,
        item: SecureItem,
        cipherId: String,
        accessToken: String,
        symmetricKey: SymmetricCryptoKey,
        refreshConflict: Boolean = false,
    ): UploadItemResult = BitwardenConflictResolution.mutex(vault.id, cipherId).withLock {
        try {
            val api = apiManager.getVaultApi(vault)
            val baseline = fetchCipherForFieldMerge(api, accessToken, cipherId)
                ?: return@withLock UploadItemResult.Error("Cannot read cipher before update; local changes retained")
            requireActive(vault, symmetricKey)
            check(baseline.id == cipherId && item.bitwardenVaultId == vault.id && item.bitwardenCipherId == cipherId)
            if (refreshConflict || baseline.deletedDate != null || !BitwardenCipherRevisionGuard.matches(item.bitwardenRevisionDate, baseline.revisionDate)) {
                BitwardenConflictStore(context).record(item, baseline)
                return@withLock UploadItemResult.Error("Remote cipher changed; review the saved conflict before uploading", savedConflict = true)
            }
            BitwardenCipherOwnership.requireWritable(baseline, cipherId)
            val key = BitwardenCipherKeyResolver.resolveRemoteCipherKey(api, accessToken, baseline, symmetricKey)
            try {
                updateSecureItemWithKey(vault, item, cipherId, accessToken, key, symmetricKey, BitwardenCipherDocument.project(baseline, key))
            } finally { key.clear() }
        } catch (error: CancellationException) { throw error }
        catch (error: Exception) {
            UploadItemResult.Error("Cipher update deferred; local changes retained (${error.javaClass.simpleName})")
        }
    }

    internal suspend fun updateSecureItemWithKey(
        vault: BitwardenVault, item: SecureItem, cipherId: String, accessToken: String,
        symmetricKey: SymmetricCryptoKey, userKey: SymmetricCryptoKey, baselineCipher: CipherApiResponse,
        resolution: BitwardenConflictResolution? = null,
    ): UploadItemResult {
        return try {
            BitwardenCipherFieldValidator.validate(baselineCipher, symmetricKey)
            val unpreparedRequest = walletRequest(item, symmetricKey)
                ?: return UploadItemResult.Error("Unsupported item type: ${item.itemType}")

            val vaultApi = apiManager.getVaultApi(vault)
            val mergedRequest = mergeRequestWithCipherBaseline(unpreparedRequest, baselineCipher, symmetricKey)
            val accountId = BitwardenCipherUploadProtocol.userId(vault, vaultApi, accessToken)
            val updateRequest = BitwardenCipherOwnership.preserve(mergedRequest.toUpdateRequest(), baselineCipher).let {
                BitwardenCipherUploadProtocol.update(it,
                    accountId, symmetricKey, baselineCipher.login)
            }.let { BitwardenPasswordHistory.prepare(it, baselineCipher, symmetricKey).request }
            val document = BitwardenCipherDocument.update(
                requireNotNull(baselineCipher.sourceDocument) { "Complete cipher source unavailable" }, updateRequest, symmetricKey,
                archiveIntent = (if (resolution != null) item.isArchived else item.bitwardenArchiveIntent)?.let { archived ->
                    if (archived) kotlinx.serialization.json.JsonPrimitive(requireNotNull(item.archivedAt).toInstant().toString())
                    else kotlinx.serialization.json.JsonNull
                }, historyIntent = updateRequest.passwordHistory,
                passwordRevisionDateIntent = updateRequest.login?.passwordRevisionDate)
            val requestPayload = document.toString()
            if (secureItemDao.getItemById(item.id) != item) {
                return UploadItemResult.Error("Newer local changes are still pending")
            }
            resolution?.checkBeforeWrite()
            requireActive(vault, userKey)
            val response = vaultApi.updateCipherSource(
                authorization = "Bearer $accessToken",
                cipherId = cipherId,
                cipher = document
            )

            if (!response.isSuccessful) {
                captureRawExchange(
                    vaultId = vault.id,
                    operation = "upload_secure_item_update",
                    method = "PUT",
                    endpoint = "/ciphers/$cipherId",
                    requestBody = requestPayload,
                    responseCode = response.code(),
                    responseBody = runCatching { response.errorBody()?.string() }.getOrNull(),
                    success = false,
                    error = "update cipher failed: ${response.code()}"
                )
                val rejected = resolution == null && response.code() in listOf(400, 409, 412)
                val saved = rejected && BitwardenConflictResolution.recordRejectedUpdate(vaultApi, accessToken, baselineCipher) { latest ->
                    database.withTransaction {
                        requireActive(vault, userKey)
                        val current = requireNotNull(secureItemDao.getItemById(item.id))
                        check(current.bitwardenVaultId == vault.id && current.bitwardenCipherId == cipherId && current.bitwardenLocalModified == true)
                        BitwardenConflictStore(context).record(current, latest)
                        requireActive(vault, userKey)
                    }
                }
                return UploadItemResult.Error("Update cipher failed: ${response.code()}",
                    savedConflict = saved, revisionRejected = rejected && !saved)
            }

            val updatedCipher = response.body()?.let { BitwardenCipherDocument.decode(BitwardenCipherDocument.read(it)) }
            require(updatedCipher == null || (updatedCipher.id == cipherId && updatedCipher.revisionDate.isNotBlank())) {
                "Unexpected cipher acknowledgment"
            }
            if (updatedCipher == null) {
                captureRawExchange(
                    vaultId = vault.id,
                    operation = "upload_secure_item_update",
                    method = "PUT",
                    endpoint = "/ciphers/$cipherId",
                    requestBody = requestPayload,
                    responseCode = response.code(),
                    responseBody = null,
                    success = false,
                    error = "update cipher returned empty body"
                )
                return UploadItemResult.Error("Empty response")
            }

            require(BitwardenCipherDocument.confirms(document, requireNotNull(updatedCipher.sourceDocument))) {
                "Cipher acknowledgment did not retain uploaded content"
            }
            if (resolution != null) {
                check(updatedCipher.deletedDate == null &&
                    !BitwardenCipherRevisionGuard.matches(resolution.serverRevision, updatedCipher.revisionDate))
                resolution.checkBeforeWrite()
            }

            captureRawExchange(
                vaultId = vault.id,
                operation = "upload_secure_item_update",
                method = "PUT",
                endpoint = "/ciphers/$cipherId",
                requestBody = requestPayload,
                responseCode = response.code(),
                responseBody = runCatching { json.encodeToString(updatedCipher) }.getOrNull(),
                success = true
            )

            val cardFaceAttachmentResult = syncManagedCardFaceAttachment(
                vault = vault,
                item = item,
                cipher = updatedCipher,
                accessToken = accessToken,
                vaultKey = userKey,
                phase = SyncIssuePhase.UPDATE,
            )
            database.withTransaction {
                requireActive(vault, userKey)
                resolution?.checkBeforeWrite()
                val latest = secureItemDao.getItemById(item.id)
                if (resolution != null) check(latest == item && cardFaceAttachmentResult.isSuccess)
                if (latest == item) {
                    secureItemDao.update(item.copy(
                        bitwardenRevisionDate = updatedCipher.revisionDate,
                        bitwardenArchiveIntent = null,
                        bitwardenLocalModified = cardFaceAttachmentResult.isFailure,
                        syncStatus = if (cardFaceAttachmentResult.isSuccess) "SYNCED" else "FAILED"
                    ))
                } else if (latest != null && latest.bitwardenVaultId == vault.id &&
                    latest.bitwardenCipherId == cipherId && latest.bitwardenRevisionDate == item.bitwardenRevisionDate) {
                    secureItemDao.update(latest.copy(bitwardenRevisionDate = updatedCipher.revisionDate))
                }
                cipherSourceStore.accept(vault.copy(userId = accountId), updatedCipher, secureItemDao.getItemById(item.id)?.bitwardenRevisionDate)
                resolution?.complete(keepLocal = true)
            }

            if (cardFaceAttachmentResult.isFailure) {
                return UploadItemResult.Error("Card face attachment upload failed")
            }


            UploadItemResult.Success(updatedCipher.id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: IllegalArgumentException) {
            captureRawExchange(
                vaultId = vault.id,
                operation = "upload_secure_item_update",
                method = "PUT",
                endpoint = "/ciphers/$cipherId",
                requestBody = null,
                responseCode = null,
                responseBody = null,
                success = false,
                error = e.message ?: "invalid payload"
            )
            android.util.Log.w(
                TAG,
                "Skip SecureItem update to avoid payload pollution: ${e.message}"
            )
            UploadItemResult.Error(e.message ?: "Invalid secure item payload")
        } catch (e: Exception) {
            captureRawExchange(
                vaultId = vault.id,
                operation = "upload_secure_item_update",
                method = "PUT",
                endpoint = "/ciphers/$cipherId",
                requestBody = null,
                responseCode = null,
                responseBody = null,
                success = false,
                error = e.message ?: "unknown"
            )
            android.util.Log.e(TAG, "Update SecureItem failed: ${e.message}", e)
            UploadItemResult.Error(e.message ?: "Unknown error")
        }
    }

    private suspend fun syncManagedCardFaceAttachment(
        vault: BitwardenVault,
        item: SecureItem,
        cipher: CipherApiResponse,
        accessToken: String,
        vaultKey: SymmetricCryptoKey,
        phase: SyncIssuePhase,
    ): Result<Unit> {
        if (item.itemType != ItemType.BANK_CARD && item.itemType != ItemType.DOCUMENT) {
            return Result.success(Unit)
        }
        val fileName = when (item.itemType) {
            ItemType.BANK_CARD -> parseBankCardData(item).cardFace?.imageAttachmentName
            ItemType.DOCUMENT -> parseDocumentData(item).cardFace?.imageAttachmentName
            else -> null
        }
            ?.takeIf(CardFaceAttachment::isValidAttachmentName)
        val facade = AttachmentContainer.facade(context.applicationContext)
        val owner = AttachmentOwner.secureItem(item.id)
        val allAttachments = facade.list(owner)
        val hasManagedAttachments = allAttachments.any { attachment ->
            CardFaceAttachment.isManagedFileName(attachment.fileName)
        }
        val matches = allAttachments.filter { it.fileName == fileName }
        val pending = matches.singleOrNull()?.takeIf { it.sourceEnum == AttachmentSource.LOCAL }
        if (matches.size > 1 && matches.any { it.sourceEnum == AttachmentSource.LOCAL }) {
            return Result.failure(IllegalStateException("Ambiguous card-face attachment"))
        }
        if (!hasManagedAttachments && pending == null) return Result.success(Unit)
        if (pending != null && !BitwardenVaultPremiumStore.isPremium(context, vault.id)) {
            // U5：门禁判断与跳过行为保留，只补降级记录（不含附件文件名/内容）。
            degradationSink?.onDegradation(
                vault.id,
                phase,
                MappingDegradation(
                    entryId = item.id,
                    entryTitle = item.title,
                    role = EntryFieldRole.ATTACHMENT,
                    target = BitwardenTarget,
                ),
            )
            return Result.failure(IllegalStateException("Bitwarden attachment entitlement unavailable"))
        }

        return runCatching {
            val effectiveKey = BitwardenCipherKeyResolver.resolveRemoteCipherKey(
                apiManager.getVaultApi(vault), accessToken, cipher, vaultKey)
            try {
                val targetContext = AttachmentFacade.BitwardenContext(
                    vaultApi = apiManager.getVaultApi(vault),
                    httpClient = apiManager.getOkHttpClient(vault),
                    accessToken = accessToken,
                    cipherId = cipher.id,
                    wrappingKey = effectiveKey,
                    isOnline = true,
                    clientForUrl = { raw -> requireActive(vault, vaultKey); apiManager.getTransferClient(vault, raw) },
                    requireCurrent = { requireActive(vault, vaultKey) },
                    withPublication = { action ->
                        val scope = BitwardenRememberedTwoFactorStore.scope(
                            takagi.ru.monica.bitwarden.BitwardenVaultIdentity.normalizeServerUrl(vault.serverUrl),
                            takagi.ru.monica.bitwarden.BitwardenVaultIdentity.canonicalizeEmail(vault.email))
                        BitwardenAuthSessionGate.inspect(scope) {
                            PasswordDatabase.getDatabase(context).withTransaction {
                                requireActive(vault, vaultKey)
                                action()
                                requireActive(vault, vaultKey)
                            }
                        }
                    },
                )
                if (pending != null) {
                    facade.promoteLocalAttachmentsToBitwarden(
                        owner = owner,
                        targetContext = targetContext,
                        fileNames = setOf(pending.fileName),
                        attachmentIds = setOf(pending.id)
                    )
                }
                facade.list(owner)
                    .groupBy { it.fileName }
                    .values.mapNotNull { it.singleOrNull() }
                    .filter { attachment ->
                        CardFaceAttachment.isManagedFileName(attachment.fileName) &&
                            (fileName == null || attachment.fileName != fileName)
                    }
                    .forEach { stale ->
                        facade.deleteAttachment(
                            attachmentId = stale.id,
                            bitwardenContext = targetContext
                        )
                    }
            } finally { effectiveKey.clear() }
        }
    }
    
    /**
     * 上传 Passkey 元数据到 Bitwarden
     */
    private suspend fun markCreateFailed(sent: PasskeyEntry, vault: BitwardenVault, key: SymmetricCryptoKey) {
        database.withTransaction {
            if (sessionIsActive?.invoke(vault.id, key) != false && transportIsActive?.invoke(vault) != false &&
                passkeyDao.getPasskeyByRecordId(sent.id) == sent) passkeyDao.markFailedByRecordId(sent.id)
        }
    }

    suspend fun uploadPasskey(
        vault: BitwardenVault,
        passkey: PasskeyEntry,
        accessToken: String,
        symmetricKey: SymmetricCryptoKey
    ): UploadItemResult {
        return try {
            suspend fun fail(message: String): UploadItemResult {
                markCreateFailed(passkey, vault, symmetricKey)
                return UploadItemResult.Error(message)
            }

            if (!canSyncPasskeyToBitwarden(passkey)) {
                return fail("Legacy passkey cannot be synced to Bitwarden")
            }

            val normalizedPasskey = normalizePasskeyForUpload(passkey)
            val mapper = PasskeyMapper()
            val request = mapper.toCreateRequest(normalizedPasskey, normalizedPasskey.bitwardenFolderId)
            if (request.login?.fido2Credentials.isNullOrEmpty()) {
                return fail(
                    "Passkey key material is missing or invalid; cannot sync as FIDO2 credential"
                )
            }
            
            // 加密请求
            val encryptedRequest = BitwardenCipherUploadProtocol.create(encryptCipherRequest(request, symmetricKey),
                BitwardenCipherUploadProtocol.userId(vault, apiManager.getVaultApi(vault), accessToken), symmetricKey)
            val wire = BitwardenSealedCipher.create(encryptedRequest, symmetricKey)
            val requestPayload = wire.toString()
            
            val vaultApi = apiManager.getVaultApi(vault)
            requireActive(vault, symmetricKey)
            val receipt = receipts.begin(vault, passkey.id, takagi.ru.monica.data.bitwarden.BitwardenPendingOperation.ITEM_TYPE_PASSKEY, wire) {
                passkey.bitwardenVaultId == vault.id && passkey.bitwardenCipherId == null && passkeyDao.getPasskeyByRecordId(passkey.id) == passkey
            }
            val response = receipts.send(receipt) { vaultApi.createCipherSource("Bearer $accessToken", wire) }
            
            if (!response.isSuccessful) {
                receipts.rejected(receipt, response.code())
                captureRawExchange(
                    vaultId = vault.id,
                    operation = "upload_passkey_create",
                    method = "POST",
                    endpoint = "/ciphers",
                    requestBody = requestPayload,
                    responseCode = response.code(),
                    responseBody = runCatching { response.errorBody()?.string() }.getOrNull(),
                    success = false,
                    error = "create cipher failed: ${response.code()}"
                )
                return fail("Create cipher failed: ${response.code()}")
            }
            
            val createdCipher = response.body()?.let { readCreatedCipher(wire, it) }
            if (createdCipher == null) {
                captureRawExchange(
                    vaultId = vault.id,
                    operation = "upload_passkey_create",
                    method = "POST",
                    endpoint = "/ciphers",
                    requestBody = requestPayload,
                    responseCode = response.code(),
                    responseBody = null,
                    success = false,
                    error = "create cipher returned empty body"
                )
                return fail("Empty response")
            }

            captureRawExchange(
                vaultId = vault.id,
                operation = "upload_passkey_create",
                method = "POST",
                endpoint = "/ciphers",
                requestBody = requestPayload,
                responseCode = response.code(),
                responseBody = runCatching { json.encodeToString(createdCipher) }.getOrNull(),
                success = true
            )
            if (!BitwardenSealedCipher.isSealed(createdCipher) && createdCipher.login?.fido2Credentials.isNullOrEmpty()) {
                return fail("Server created cipher without FIDO2 credential")
            }
            
            // 更新本地 Passkey
            database.withTransaction {
                requireActive(vault, symmetricKey)
                val latest = requireNotNull(passkeyDao.getPasskeyByRecordId(passkey.id))
                check(latest.bitwardenVaultId == vault.id && latest.bitwardenCipherId == null &&
                    latest.credentialId == passkey.credentialId && latest.syncStatus != "REFERENCE")
                passkeyDao.update(latest.copy(bitwardenCipherId = createdCipher.id,
                    syncStatus = if (latest == passkey) "SYNCED" else "PENDING"))
                receipts.finish(receipt)
                requireActive(vault, symmetricKey)
            }
            
            android.util.Log.d(TAG, "Uploaded Passkey as cipher")
            UploadItemResult.Success(createdCipher.id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            markCreateFailed(passkey, vault, symmetricKey)
            captureRawExchange(
                vaultId = vault.id,
                operation = "upload_passkey_create",
                method = "POST",
                endpoint = "/ciphers",
                requestBody = null,
                responseCode = null,
                responseBody = null,
                success = false,
                error = e.message ?: "unknown"
            )
            android.util.Log.e(TAG, "Upload Passkey failed: ${e.message}", e)
            UploadItemResult.Error(e.message ?: "Unknown error")
        }
    }

    /**
     * 更新已存在的 Passkey Cipher（用于修复历史兼容字段）
     */
    suspend fun updatePasskey(
        vault: BitwardenVault,
        passkey: PasskeyEntry,
        cipherId: String,
        accessToken: String,
        symmetricKey: SymmetricCryptoKey,
        remove: Boolean = false,
        checkAccess: () -> Unit = {}
    ): UploadItemResult = passkeyUpdateMutex.withLock {
        suspend fun fail(message: String): UploadItemResult {
            if (remove) return UploadItemResult.Error(message)
            database.withTransaction {
                if (passkeyDao.getPasskeyByRecordId(passkey.id) == passkey) {
                    passkeyDao.markFailedByRecordId(passkey.id)
                }
            }
            return UploadItemResult.Error(message)
        }
        try {
            require(passkey.bitwardenVaultId == vault.id && passkey.bitwardenCipherId == cipherId) {
                "Passkey ownership changed"
            }
            if (!canSyncPasskeyToBitwarden(passkey)) return@withLock fail("Passkey cannot be synced to Bitwarden")
            val api = BitwardenApiFactory.createVaultApi(
                baseUrl = apiManager.environment(vault).api.toString(),
                okHttpClient = apiManager.getOkHttpClient(vault).newBuilder()
                    .retryOnConnectionFailure(false).followRedirects(false).followSslRedirects(false).build()
            )
            suspend fun fetch(): kotlinx.serialization.json.JsonObject {
                val response = api.getCipherDocument("Bearer $accessToken", cipherId)
                check(response.isSuccessful) { "Read passkey source failed: ${response.code()}" }
                return response.body() ?: error("Empty passkey source")
            }
            checkAccess()
            val original = fetch()
            checkAccess()
            val folderChange = if (remove) null else takagi.ru.monica.passkey.PasskeyCipherFolderIntent.pending(context, passkey)
            val source = json.decodeFromString<CipherApiResponse>(original.toString())
            BitwardenCipherOwnership.requireWritable(source, cipherId)
            check(source.viewPassword != false)
            val encryptionAccount = BitwardenCipherUploadProtocol.userId(vault, api, accessToken)
            val ownerKey = BitwardenCipherKeyResolver.resolveRemoteCipherKey(api, accessToken, source.copy(key = null), symmetricKey)
            val request = try {
                BitwardenCipherUploadProtocol.documentAccount(PasskeyCipherUpdate.build(original, normalizePasskeyForUpload(passkey), cipherId, symmetricKey, folderChange,
                    source.organizationId?.let { mapOf(it to ownerKey) }.orEmpty(), remove), encryptionAccount)
            } finally { ownerKey.clear() }
            if (passkeyDao.getPasskeyByRecordId(passkey.id) != passkey) {
                return@withLock UploadItemResult.Error("Passkey changed during upload; retry with the latest version")
            }
            // lastKnownRevisionDate rejects concurrent remote updates; never retry a stale PUT.
            try {
                checkAccess()
                val response = api.updateCipherDocument("Bearer $accessToken", cipherId, request)
                if (!response.isSuccessful) return@withLock fail("Update passkey conflict or failure: ${response.code()}")
            } catch (_: IOException) {
                // A lost response may follow a committed update. Read back once before deciding;
                // do not resend a replacement document or create another credential.
            }
            checkAccess()
            val actual = fetch()
            checkAccess()
            if (!PasskeyCipherUpdate.confirms(request, actual)) {
                return@withLock fail("Passkey update could not be verified; local data retained")
            }
            val unchanged = database.withTransaction {
                if (passkeyDao.getPasskeyByRecordId(passkey.id) == passkey) {
                    checkAccess()
                    if (remove) {
                        passkeyDao.deleteByRecordId(passkey.id)
                        checkAccess()
                    } else {
                        takagi.ru.monica.passkey.PasskeyCipherFolderIntent.complete(context, passkey, folderChange)
                        passkeyDao.markSyncedByRecordId(passkey.id, cipherId)
                    }
                    true
                } else false
            }
            if (unchanged && remove) {
                takagi.ru.monica.repository.PasskeyRepository(passkeyDao, context = context)
                    .cleanupDeletedPasskey(passkey)
            }
            if (unchanged) UploadItemResult.Success(cipherId)
            else UploadItemResult.Error("Newer local passkey edits are still pending")
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // No decrypted payloads, credentials or key material in diagnostics.
            android.util.Log.w(TAG, "Passkey update preserved local data: ${error.javaClass.simpleName}")
            fail("Passkey update failed; local data retained (${error.javaClass.simpleName})")
        }
    }

    private fun normalizePasskeyForUpload(passkey: PasskeyEntry): PasskeyEntry {
        val normalizedKey = PasskeyPrivateKeyStore.normalizeForBitwardenUpload(
            context = context,
            keyReferenceOrMaterial = passkey.privateKeyAlias
        )
            ?: return passkey
        return if (normalizedKey == passkey.privateKeyAlias) {
            passkey
        } else {
            passkey.copy(privateKeyAlias = normalizedKey)
        }
    }
    
    /**
     * 批量上传待同步的 SecureItems
     */
    suspend fun uploadPendingSecureItems(
        vault: BitwardenVault,
        accessToken: String,
        symmetricKey: SymmetricCryptoKey,
        issues: BitwardenSyncIssues.Session? = null
    ): BatchUploadResult {
        val pending = secureItemDao.getLocalEntriesPendingUpload(vault.id)
        
        if (pending.isEmpty()) {
            return BatchUploadResult(uploaded = 0, failed = 0, total = 0)
        }
        
        var uploaded = 0
        var failed = 0
        
        // Count failed uploads here, but let the pull settle uncertain POSTs before reporting them.
        val operations = database.bitwardenPendingOperationDao()
        val receiptsByItem = operations.pendingCreateReceipts(vault.id).associateBy { it.entryId to it.itemType }
        val awaiting = mutableSetOf<Long>()
        val errors = mutableMapOf<SecureItem, String>()
        for (item in pending) {
            val receipt = receiptsByItem[item.id to BitwardenCreateReceipts.kind(item)]
            if (receipt != null) {
                awaiting += receipt.id
                failed++
                continue
            }
            when (val result = uploadSecureItem(vault, item, accessToken, symmetricKey)) {
                is UploadItemResult.Success -> uploaded++
                is UploadItemResult.Error -> {
                    failed++
                    errors[item] = result.message
                }
            }
        }
        if (errors.isNotEmpty()) {
            val unconfirmed = operations.pendingCreateReceipts(vault.id).associateBy { it.entryId to it.itemType }
            for ((item, message) in errors) {
                val receipt = unconfirmed[item.id to BitwardenCreateReceipts.kind(item)]
                if (receipt != null) awaiting += receipt.id
                else issues?.record("secure-item:${item.id}", SyncIssueKind.CIPHER,
                    SyncIssuePhase.CREATE, SyncIssueReason.from(message), item.title)
            }
        }
        
        return BatchUploadResult(uploaded = uploaded, failed = failed, total = pending.size, awaitingCreates = awaiting)
    }

    /**
     * 批量上传已修改的 SecureItems（已有 cipherId）
     */
    suspend fun uploadModifiedSecureItems(
        vault: BitwardenVault,
        accessToken: String,
        symmetricKey: SymmetricCryptoKey,
        issues: BitwardenSyncIssues.Session? = null
    ): BatchUploadResult {
        val modifiedItems = secureItemDao.getLocalModifiedEntries(vault.id)
            .filter { !it.bitwardenCipherId.isNullOrBlank() }

        if (modifiedItems.isEmpty()) {
            return BatchUploadResult(uploaded = 0, failed = 0, total = 0)
        }

        var uploaded = 0
        var failed = 0
        val conflictIds = mutableSetOf<String>()
        val revisionRejectedIds = mutableSetOf<String>()
        val store = BitwardenConflictStore(context)

        for (item in modifiedItems) {
            val cipherId = item.bitwardenCipherId
            if (cipherId.isNullOrBlank()) {
                failed++
                issues?.record("secure-item:${item.id}", SyncIssueKind.CIPHER, SyncIssuePhase.UPDATE, SyncIssueReason.PENDING_PARENT, item.title)
                continue
            }
            val result = try {
                requireActive(vault, symmetricKey)
                val conflict = database.bitwardenConflictBackupDao().latestUnresolved(vault.id, cipherId)
                val check = store.beforeUpload(conflict) { store.matchesLocal(it, item) }
                if (check == BitwardenConflictStore.UploadCheck.WAIT_FOR_CHOICE) {
                    conflictIds += cipherId
                    issues?.recordConflict(cipherId, SyncIssuePhase.UPDATE, item.title)
                    continue
                }
                updateSecureItem(vault, item, cipherId, accessToken, symmetricKey,
                    refreshConflict = check == BitwardenConflictStore.UploadCheck.REFRESH_SNAPSHOTS)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                UploadItemResult.Error(error.javaClass.simpleName)
            }
            when (result) {
                is UploadItemResult.Success -> uploaded++
                is UploadItemResult.Error -> {
                    if (result.savedConflict) {
                        conflictIds += cipherId
                        issues?.recordConflict(cipherId, SyncIssuePhase.UPDATE, item.title)
                        continue
                    }
                    if (result.revisionRejected) revisionRejectedIds += cipherId
                    failed++
                    issues?.record(item.bitwardenCipherId ?: "secure-item:${item.id}", SyncIssueKind.CIPHER,
                        SyncIssuePhase.UPDATE, SyncIssueReason.from(result.message), item.title)
                }
            }
        }

        return BatchUploadResult(uploaded = uploaded, failed = failed, total = modifiedItems.size,
            conflictCipherIds = conflictIds, revisionRejectedIds = revisionRejectedIds)
    }
    
    /**
     * 批量上传待同步的 Passkeys
     */
    suspend fun uploadPendingPasskeys(
        vault: BitwardenVault,
        accessToken: String,
        symmetricKey: SymmetricCryptoKey,
        issues: BitwardenSyncIssues.Session? = null
    ): BatchUploadResult {
        val pending = passkeyDao.getLocalEntriesPendingUpload(vault.id)
            .filter(::canSyncPasskeyToBitwarden)
            .toMutableList()
        val vaultPasswordIds = passwordEntryDao.getEntriesByVaultId(vault.id).map { it.id }
        if (vaultPasswordIds.isNotEmpty()) {
            val boundCandidates = passkeyDao.getByBoundPasswordIds(vaultPasswordIds)
                .filter { passkey ->
                    canSyncPasskeyToBitwarden(passkey) &&
                    passkey.syncStatus != "REFERENCE" &&
                        passkey.bitwardenCipherId.isNullOrBlank() &&
                        passkey.bitwardenVaultId != vault.id
                }

            boundCandidates.forEach { candidate ->
                val reassigned = candidate.copy(
                    bitwardenVaultId = vault.id,
                    syncStatus = "PENDING"
                )
                passkeyDao.update(reassigned)
                pending.add(reassigned)
            }
        }

        val uniquePending = pending.distinctBy { passkey ->
            passkey.id.takeIf { it > 0L }?.let { recordId ->
                "record:$recordId"
            } ?: listOf(
                passkey.credentialId,
                passkey.rpId,
                passkey.userName,
                passkey.userDisplayName,
                passkey.boundPasswordId?.toString().orEmpty(),
                passkey.privateKeyAlias,
                passkey.bitwardenCipherId.orEmpty()
            ).joinToString("|")
        }
        if (uniquePending.isEmpty()) {
            return BatchUploadResult(uploaded = 0, failed = 0, total = 0)
        }
        
        var uploaded = 0
        var failed = 0
        
        for (passkey in uniquePending) {
            val result = uploadPasskey(vault, passkey, accessToken, symmetricKey)
            when (result) {
                is UploadItemResult.Success -> uploaded++
                is UploadItemResult.Error -> {
                    failed++
                    issues?.record(passkey.bitwardenCipherId ?: "passkey:${passkey.id}", SyncIssueKind.PASSKEY,
                        SyncIssuePhase.CREATE, SyncIssueReason.from(result.message), passkey.rpName)
                }
            }
        }

        return BatchUploadResult(uploaded = uploaded, failed = failed, total = uniquePending.size)
    }

    /**
     * 批量更新已同步的 Passkeys（修复 counter / userHandle 等字段）
     */
    suspend fun uploadModifiedPasskeys(
        vault: BitwardenVault,
        accessToken: String,
        symmetricKey: SymmetricCryptoKey,
        issues: BitwardenSyncIssues.Session? = null
    ): BatchUploadResult {
        val candidates = passkeyDao.getByBitwardenVaultId(vault.id)
            .filter { passkey ->
                canSyncPasskeyToBitwarden(passkey) &&
                passkey.syncStatus != "REFERENCE" &&
                    (passkey.syncStatus == "PENDING" || passkey.syncStatus == "FAILED") &&
                    !passkey.bitwardenCipherId.isNullOrBlank() &&
                    passkey.privateKeyAlias.isNotBlank()
            }

        if (candidates.isEmpty()) {
            return BatchUploadResult(uploaded = 0, failed = 0, total = 0)
        }

        var uploaded = 0
        var failed = 0

        for (passkey in candidates) {
            val cipherId = passkey.bitwardenCipherId
            if (cipherId.isNullOrBlank()) {
                failed++
                issues?.record("passkey:${passkey.id}", SyncIssueKind.PASSKEY, SyncIssuePhase.UPDATE, SyncIssueReason.PENDING_PARENT, passkey.rpName)
                continue
            }
            val result = updatePasskey(vault, passkey, cipherId, accessToken, symmetricKey)
            when (result) {
                is UploadItemResult.Success -> uploaded++
                is UploadItemResult.Error -> {
                    failed++
                    issues?.record(passkey.bitwardenCipherId ?: "passkey:${passkey.id}", SyncIssueKind.PASSKEY,
                        SyncIssuePhase.UPDATE, SyncIssueReason.from(result.message), passkey.rpName)
                }
            }
        }

        return BatchUploadResult(uploaded = uploaded, failed = failed, total = candidates.size)
    }

    private fun canSyncPasskeyToBitwarden(passkey: PasskeyEntry): Boolean {
        return passkey.passkeyMode == PasskeyEntry.MODE_BW_COMPAT
    }

    private suspend fun captureRawExchange(
        vaultId: Long,
        operation: String,
        method: String,
        endpoint: String,
        requestBody: String?,
        responseCode: Int?,
        responseBody: String?,
        success: Boolean,
        error: String? = null
    ) {
        runCatching {
            BitwardenSyncForensicsLogger.captureRawExchange(
                context = context,
                vaultId = vaultId,
                operation = operation,
                method = method,
                endpoint = endpoint,
                requestBody = requestBody,
                responseCode = responseCode,
                responseBody = responseBody,
                success = success,
                errorMessage = error
            )
        }.onFailure { captureError ->
            android.util.Log.w(TAG, "Capture raw exchange failed: ${captureError.message}")
        }
    }

    private fun summarizeSensitiveHistoryValue(normalized: String): String {
        val lower = normalized.count { it.isLowerCase() }
        val upper = normalized.count { it.isUpperCase() }
        val digits = normalized.count { it.isDigit() }
        val spaces = normalized.count { it.isWhitespace() }
        val symbols = (normalized.length - lower - upper - digits - spaces).coerceAtLeast(0)
        val lines = normalized.count { it == '\n' } + 1
        val format = detectSensitiveFormat(normalized)
        val pattern = buildClassPattern(normalized)

        return "len=${normalized.length},sha=${shortSha(normalized)},fmt=$format,lines=$lines,mix=u$upper/l$lower/d$digits/s$symbols,pat=$pattern"
    }

    private fun detectSensitiveFormat(value: String): String {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return "empty"
        return when {
            trimmed.startsWith("otpauth://", ignoreCase = true) -> "otpauth"
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> "url"
            trimmed.startsWith("{") && trimmed.endsWith("}") -> "json_like"
            trimmed.contains('@') && !trimmed.contains(' ') -> "email_like"
            trimmed.all { it.isDigit() } -> "digits"
            trimmed.contains("\n") -> "multiline"
            else -> "text"
        }
    }

    private fun buildClassPattern(value: String, maxLen: Int = 24): String {
        val pattern = value.take(maxLen).map { ch ->
            when {
                ch.isUpperCase() -> 'A'
                ch.isLowerCase() -> 'a'
                ch.isDigit() -> '0'
                ch.isWhitespace() -> '_'
                else -> '#'
            }
        }.joinToString("")
        return if (value.length > maxLen) "$pattern..." else pattern
    }

    private fun shortSha(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(value.toByteArray(Charsets.UTF_8))
        return bytes.take(6).joinToString(separator = "") { b -> "%02x".format(b) }
    }

    private fun buildBitwardenItemId(vaultId: Long, cipherId: String): Long {
        return "${vaultId}:$cipherId".hashCode().toLong() and 0x7FFFFFFFL
    }
    
    // ========== 创建各类型 Cipher 请求 ==========
    
    internal fun walletRequest(item: SecureItem, key: SymmetricCryptoKey): CipherCreateRequest? = when (item.itemType) {
        ItemType.TOTP -> createTotpCipherRequest(item, key)
        ItemType.BANK_CARD -> createCardCipherRequest(item, key)
        ItemType.NOTE -> createSecureNoteCipherRequest(item, key)
        ItemType.DOCUMENT -> createIdentityCipherRequest(item, key)
        else -> null
    }

    private fun createTotpCipherRequest(
        item: SecureItem,
        symmetricKey: SymmetricCryptoKey
    ): CipherCreateRequest {
        val normalizedTotp = TotpDataResolver.normalizeTotpData(parseTotpData(item))
        val totpPayload = TotpDataResolver.toBitwardenPayload(item.title, normalizedTotp)
        
        val crypto = BitwardenCrypto
        
        return CipherCreateRequest(
            type = 1,  // Login with TOTP
            name = crypto.encryptString(item.title, symmetricKey),
            notes = item.notes.takeIf { it.isNotBlank() }?.let { 
                crypto.encryptString(it, symmetricKey) 
            },
            folderId = item.bitwardenFolderId,
            favorite = item.isFavorite,
            login = CipherLoginApiData(
                username = normalizedTotp.accountName.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                totp = crypto.encryptString(totpPayload, symmetricKey),
                uris = normalizedTotp.issuer.takeIf { it.isNotBlank() }?.let {
                    listOf(CipherUriApiData(uri = crypto.encryptString("otpauth://totp/$it", symmetricKey)))
                }
            )
        )
    }

    private fun createCardCipherRequest(
        item: SecureItem,
        symmetricKey: SymmetricCryptoKey
    ): CipherCreateRequest {
        val cardData = parseBankCardData(item)
        
        val crypto = BitwardenCrypto
        
        return CipherCreateRequest(
            type = 3,  // Card
            name = crypto.encryptString(item.title, symmetricKey),
            notes = item.notes.takeIf { it.isNotBlank() }?.let { 
                crypto.encryptString(it, symmetricKey) 
            },
            folderId = item.bitwardenFolderId,
            favorite = item.isFavorite,
            card = CipherCardApiData(
                cardholderName = cardData.cardholderName.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                number = cardData.cardNumber.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                expMonth = cardData.expiryMonth.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                expYear = cardData.expiryYear.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                code = cardData.cvv.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                brand = cardData.brand.ifBlank { cardData.bankName }.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                }
            ),
            fields = buildEncryptedCardFields(cardData, symmetricKey)
        )
    }
    
    private fun createSecureNoteCipherRequest(
        item: SecureItem,
        symmetricKey: SymmetricCryptoKey
    ): CipherCreateRequest {
        val noteData = parseNoteData(item)
        val externalContent = NoteContentCodec.toExternalReadableContent(noteData.content)
        
        val crypto = BitwardenCrypto
        
        return CipherCreateRequest(
            type = 2,  // SecureNote
            name = crypto.encryptString(item.title, symmetricKey),
            notes = crypto.encryptString(externalContent, symmetricKey),
            folderId = item.bitwardenFolderId,
            favorite = item.isFavorite,
            secureNote = CipherSecureNoteApiData(type = 0),
            fields = buildEncryptedFields(
                symmetricKey = symmetricKey,
                reservedFields = emptyList(),
                customFields = BitwardenNoteDetails.encode(
                    NoteData(noteData.content, noteData.tags, noteData.isMarkdown, noteData.customFields), item.notes, externalContent)
            )
        )
    }
    
    private fun createIdentityCipherRequest(
        item: SecureItem,
        symmetricKey: SymmetricCryptoKey
    ): CipherCreateRequest {
        val docData = parseDocumentData(item)
        
        val crypto = BitwardenCrypto
        val identityNumberForLicense = docData.licenseNumber.ifBlank {
            docData.documentNumber.takeIf {
                it.isNotBlank() && docData.documentType == DocumentType.DRIVER_LICENSE
            }.orEmpty()
        }
        val identityNumberForPassport = docData.passportNumber.ifBlank {
            docData.documentNumber.takeIf {
                it.isNotBlank() && docData.documentType == DocumentType.PASSPORT
            }.orEmpty()
        }
        val identityNumberForSsn = docData.ssn.ifBlank {
            docData.documentNumber.takeIf {
                it.isNotBlank() && docData.walletTemplate.isBlank() && (
                    docData.documentType == DocumentType.ID_CARD ||
                        docData.documentType == DocumentType.SOCIAL_SECURITY ||
                        docData.documentType == DocumentType.OTHER
                    )
            }.orEmpty()
        }
        
        return CipherCreateRequest(
            type = 4,  // Identity
            name = crypto.encryptString(item.title, symmetricKey),
            notes = item.notes.takeIf { it.isNotBlank() }?.let { 
                crypto.encryptString(it, symmetricKey) 
            },
            folderId = item.bitwardenFolderId,
            favorite = item.isFavorite,
            identity = CipherIdentityApiData(
                title = docData.title.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                firstName = docData.firstName.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                middleName = docData.middleName.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                lastName = docData.lastName.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                address1 = docData.address1.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                address2 = docData.address2.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                address3 = docData.address3.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                city = docData.city.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                state = docData.stateProvince.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                postalCode = docData.postalCode.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                country = docData.country.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                company = docData.company.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                email = docData.email.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                phone = docData.phone.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                ssn = identityNumberForSsn.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                username = docData.username.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                passportNumber = identityNumberForPassport.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                },
                licenseNumber = identityNumberForLicense.takeIf { it.isNotBlank() }?.let {
                    crypto.encryptString(it, symmetricKey)
                }
            ),
            fields = buildEncryptedDocumentFields(docData, symmetricKey)
        )
    }

    private fun parseTotpData(item: SecureItem): TotpData {
        return try {
            val appData = TotpDataResolver.parseStoredItemData(
                itemData = item.itemData,
                fallbackIssuer = item.title,
                decryptIfNeeded = securityManager::decryptDataIfMonicaCiphertext
            ) ?: throw IllegalArgumentException("Unable to parse Monica TOTP payload")
            appData
        } catch (_: Exception) {
            try {
                json.decodeFromString(TotpItemData.serializer(), item.itemData).let {
                    TotpData(secret = it.secret, issuer = it.issuer, accountName = it.account,
                        algorithm = it.algorithm, digits = it.digits, period = it.period)
                }
            } catch (_: Exception) {
                throw IllegalArgumentException(
                    "Unsupported TOTP payload for SecureItem#${item.id}; update skipped to prevent data loss"
                )
            }
        }
    }

    private fun parseBankCardData(item: SecureItem): BankCardData {
        return CardWalletDataCodec.parseBankCardData(
            raw = item.itemData,
            decryptIfNeeded = securityManager::decryptDataIfMonicaCiphertext
        )
            ?: throw IllegalArgumentException(
                "Unsupported BANK_CARD payload for SecureItem#${item.id}; update skipped to prevent data loss"
            )
    }

    private fun parseNoteData(item: SecureItem): NoteItemData {
        val plain = securityManager.decryptDataIfMonicaCiphertext(item.itemData)
        return try {
            val appData = json.decodeFromString<NoteData>(plain)
            NoteItemData(
                content = appData.content,
                isMarkdown = appData.isMarkdown,
                tags = appData.tags,
                customFields = appData.customFields
            )
        } catch (_: Exception) {
            try {
                json.decodeFromString(NoteItemData.serializer(), plain)
            } catch (_: Exception) {
                if (item.itemData.isBlank() && item.notes.isNotBlank()) {
                    NoteItemData(content = item.notes)
                } else {
                    throw IllegalArgumentException(
                        "Unsupported NOTE payload for SecureItem#${item.id}; update skipped to prevent data loss"
                    )
                }
            }
        }
    }

    private fun parseDocumentData(item: SecureItem): DocumentData {
        return CardWalletDataCodec.parseDocumentData(
            raw = item.itemData,
            decryptIfNeeded = securityManager::decryptDataIfMonicaCiphertext
        )
            ?: throw IllegalArgumentException(
                "Unsupported DOCUMENT payload for SecureItem#${item.id}; update skipped to prevent data loss"
            )
    }

    private suspend fun fetchCipherForFieldMerge(
        vaultApi: BitwardenVaultApi,
        accessToken: String,
        cipherId: String
    ): CipherApiResponse? {
        return try {
            val response = vaultApi.getCipherSource(
                authorization = "Bearer $accessToken",
                cipherId = cipherId
            )
            if (response.isSuccessful) {
                response.body()?.let { BitwardenCipherDocument.decode(BitwardenCipherDocument.read(it)) }
            } else {
                android.util.Log.w(
                    TAG,
                    "Fetch cipher baseline failed for merge, cipherId=$cipherId, code=${response.code()}"
                )
                null
            }
        } catch (e: Exception) {
            android.util.Log.w(
                TAG,
                "Fetch cipher baseline exception for merge, cipherId=$cipherId, error=${e.message}"
            )
            null
        }
    }

    private fun mergeRequestWithCipherBaseline(
        request: CipherCreateRequest,
        baselineCipher: CipherApiResponse?,
        symmetricKey: SymmetricCryptoKey
    ): CipherCreateRequest {
        if (baselineCipher == null) return request

        val mergedFields = mergeCipherFields(
            localFields = request.fields,
            serverFields = baselineCipher.fields,
            symmetricKey = symmetricKey,
            removeCardStructuredFields = request.type == 3
        )

        return request.copy(fields = mergedFields)
    }

    private fun mergeCipherFields(
        localFields: List<CipherFieldApiData>?,
        serverFields: List<CipherFieldApiData>?,
        symmetricKey: SymmetricCryptoKey,
        removeCardStructuredFields: Boolean
    ): List<CipherFieldApiData>? {
        if (serverFields.isNullOrEmpty()) return localFields

        val merged = localFields.orEmpty().toMutableList()
        val fieldKeys = localFields.orEmpty()
            .map { buildFieldMergeKey(it, symmetricKey) }
            .toMutableSet()

        serverFields
            .filterNot { serverField ->
                removeCardStructuredFields && isInternalOrStructuredCardFieldName(
                    decryptOrPlain(serverField.name, symmetricKey).orEmpty()
                )
            }
            .forEach { serverField ->
            val serverKey = buildFieldMergeKey(serverField, symmetricKey)
            if (fieldKeys.add(serverKey)) {
                merged += serverField
            }
        }

        return merged.ifEmpty { null }
    }

    private fun buildFieldMergeKey(
        field: CipherFieldApiData,
        symmetricKey: SymmetricCryptoKey
    ): String {
        val plainName = decryptOrPlain(field.name, symmetricKey)
            ?.trim()
            .orEmpty()
        return if (plainName.isBlank()) {
            "opaque|${field.type}|${field.linkedId}|${field.name.orEmpty()}|${field.value.orEmpty()}"
        } else {
            "named|${field.type}|${field.linkedId}|$plainName"
        }
    }

    private fun isInternalOrStructuredCardFieldName(name: String): Boolean {
        val normalized = normalizeFieldName(name)
        return normalized in LEGACY_MONICA_FIELD_NAMES ||
            normalized in LEGACY_CARD_FIELD_NAMES ||
            normalized in READABLE_CARD_FIELD_NAMES
    }

    private fun normalizeFieldName(name: String): String {
        return name.trim().lowercase()
    }

    private fun decryptOrPlain(value: String?, symmetricKey: SymmetricCryptoKey): String? {
        if (value.isNullOrBlank()) return value
        if (!CIPHER_STRING_PATTERN.matches(value)) return value
        return runCatching {
            BitwardenCrypto.decryptToString(value, symmetricKey)
        }.getOrNull()
    }

    private fun buildEncryptedDocumentFields(
        docData: DocumentData,
        symmetricKey: SymmetricCryptoKey
    ): List<CipherFieldApiData>? {
        val reserved = buildList {
            add("monica_document_type" to docData.documentType.name)
            add("monica_full_name" to docData.fullName)
            add("monica_wallet_template" to docData.walletTemplate)
            if (docData.walletTemplate.isNotBlank()) add("monica_wallet_number" to docData.documentNumber)
            add("monica_boarding_pass" to takagi.ru.monica.data.model.BoardingPassBarcodeCodec.encode(docData.boardingPassBarcode))
            add("monica_wallet_fields" to kotlinx.serialization.json.JsonObject(docData.walletFields.mapValues { kotlinx.serialization.json.JsonPrimitive(it.value) }).toString())
            add("monica_district" to docData.district)
            add("monica_home_email" to docData.homeEmail)
            add("monica_home_phone" to docData.homePhone)
            add("monica_work_email" to docData.workEmail)
            add("monica_work_phone" to docData.workPhone)

            add("monica_issue_date" to docData.issuedDate)
            add("monica_expiry_date" to docData.expiryDate)
            add("monica_issued_by" to docData.issuedBy)
            add("monica_nationality" to docData.nationality)
            add("monica_additional_info" to docData.additionalInfo)
            docData.cardFace?.let { config ->
                add(CARD_FACE_FIELD_NAME to CardWalletDataCodec.encodeCardFaceConfig(config))
            }
        }
        return buildEncryptedFields(
            symmetricKey = symmetricKey,
            reservedFields = reserved,
            customFields = docData.customFields
                .filterNot { field -> field.label.trim().lowercase() in DOCUMENT_RESERVED_FIELD_NAMES },
            // An explicit empty value distinguishes clearing from pre-extension records.
            includeEmptyReservedFields = setOf("monica_full_name", "monica_wallet_template", "monica_boarding_pass"),
            hiddenReservedFields = setOf("monica_boarding_pass")
        )
    }

    private fun buildEncryptedCardFields(
        cardData: BankCardData,
        symmetricKey: SymmetricCryptoKey
    ): List<CipherFieldApiData>? {
        val billingAddressDisplay = CardWalletDataCodec.parseBillingAddress(cardData.billingAddress)
            .formatForDisplay()
            .ifBlank { cardData.billingAddress }
        val reserved = buildList {
            add("Bank Name" to cardData.bankName)
            add("Bank Branch" to cardData.bankBranch)
            add("Cardholder First Name" to cardData.cardholderFirstName)
            add("Cardholder Middle Name" to cardData.cardholderMiddleName)
            add("Cardholder Last Name" to cardData.cardholderLastName)

            add("Card Type" to cardData.cardType.name)
            add("Billing Address" to billingAddressDisplay)
            add("Nickname" to cardData.nickname)
            add("Valid From Month" to cardData.validFromMonth)
            add("Valid From Year" to cardData.validFromYear)
            add("PIN" to cardData.pin)
            add("IBAN" to cardData.iban)
            add("SWIFT/BIC" to cardData.swiftBic)
            add("Routing Number" to cardData.routingNumber)
            add("Account Number" to cardData.accountNumber)
            add("Branch Code" to cardData.branchCode)
            add("Currency" to cardData.currency)
            add("Customer Service Phone" to cardData.customerServicePhone)
            cardData.cardFace?.let { config ->
                add(CARD_FACE_FIELD_NAME to CardWalletDataCodec.encodeCardFaceConfig(config))
            }
        }
        return buildEncryptedFields(
            symmetricKey = symmetricKey,
            reservedFields = reserved,
            customFields = cardData.customFields,
            excludedCustomFieldNames = LEGACY_MONICA_FIELD_NAMES + LEGACY_CARD_FIELD_NAMES + READABLE_CARD_FIELD_NAMES
        )
    }

    private fun buildEncryptedFields(
        symmetricKey: SymmetricCryptoKey,
        reservedFields: List<Pair<String, String>>,
        customFields: List<SecureCustomField>,
        excludedCustomFieldNames: Set<String> = emptySet(),
        includeEmptyReservedFields: Set<String> = emptySet(),
        hiddenReservedFields: Set<String> = emptySet()
    ): List<CipherFieldApiData>? {
        val crypto = BitwardenCrypto
        val result = mutableListOf<CipherFieldApiData>()

        reservedFields
            .filter { (name, value) -> value.isNotBlank() || name in includeEmptyReservedFields }
            .forEach { (name, value) ->
                result += CipherFieldApiData(
                    name = crypto.encryptString(name, symmetricKey),
                    value = crypto.encryptString(value, symmetricKey),
                    type = if (name in hiddenReservedFields) 1 else 0
                )
            }

        customFields
            .filter { it.isValid() }
            .filterNot { normalizeFieldName(it.label) in excludedCustomFieldNames }
            .forEach { field ->
                result += CipherFieldApiData(
                    name = crypto.encryptString(field.label, symmetricKey),
                    value = crypto.encryptString(field.value, symmetricKey),
                    type = when (field.type) {
                        SecureCustomFieldType.TEXT -> 0
                        SecureCustomFieldType.HIDDEN -> 1
                        SecureCustomFieldType.BOOLEAN -> 2
                    }
                )
            }

        return result.ifEmpty { null }
    }

    private fun CipherCreateRequest.toUpdateRequest(): CipherUpdateRequest {
        return CipherUpdateRequest(
            type = type,
            folderId = folderId,
            name = name,
            notes = notes,
            login = login,
            card = card,
            identity = identity,
            secureNote = secureNote,
            sshKey = sshKey,
            fields = fields,
            favorite = favorite,
            reprompt = reprompt,
            archivedDate = archivedDate
        )
    }
    
    /**
     * 加密 CipherCreateRequest
     */
    private fun encryptCipherRequest(
        request: CipherCreateRequest,
        symmetricKey: SymmetricCryptoKey
    ): CipherCreateRequest {
        val crypto = BitwardenCrypto
        
        fun isEncrypted(value: String?): Boolean {
            if (value.isNullOrBlank()) return false
            if (!CIPHER_STRING_PATTERN.matches(value)) return false
            return runCatching { crypto.parseCipherString(value) }.isSuccess
        }

        fun encryptIfNeeded(value: String?): String? {
            // Optional encrypted fields must be absent or a cipher string, never raw empty text.
            // Whitespace is still user content and must be encrypted without trimming it.
            if (value.isNullOrEmpty()) return null
            return if (isEncrypted(value)) value else crypto.encryptString(value, symmetricKey)
        }
        
        return request.copy(
            name = encryptIfNeeded(request.name) ?: request.name,
            notes = encryptIfNeeded(request.notes),
            login = request.login?.let { login ->
                login.copy(
                    username = encryptIfNeeded(login.username),
                    password = encryptIfNeeded(login.password),
                    totp = encryptIfNeeded(login.totp),
                    uris = login.uris?.map { uri ->
                        uri.copy(
                            uri = encryptIfNeeded(uri.uri)
                        )
                    },
                    fido2Credentials = login.fido2Credentials?.map { fido ->
                        fido.copy(
                            credentialId = encryptIfNeeded(fido.credentialId),
                            keyType = encryptIfNeeded(fido.keyType),
                            keyAlgorithm = encryptIfNeeded(fido.keyAlgorithm),
                            keyCurve = encryptIfNeeded(fido.keyCurve),
                            keyValue = encryptIfNeeded(fido.keyValue),
                            rpId = encryptIfNeeded(fido.rpId),
                            rpName = encryptIfNeeded(fido.rpName),
                            counter = encryptIfNeeded(fido.counter),
                            userHandle = encryptIfNeeded(fido.userHandle),
                            userName = encryptIfNeeded(fido.userName),
                            userDisplayName = encryptIfNeeded(fido.userDisplayName),
                            discoverable = encryptIfNeeded(fido.discoverable),
                            // Bitwarden expects a parseable DateTime here, not a cipher string.
                            creationDate = fido.creationDate
                        )
                    },
                )
            },
            sshKey = request.sshKey?.let { sshKey ->
                sshKey.copy(
                    privateKey = encryptIfNeeded(sshKey.privateKey),
                    publicKey = encryptIfNeeded(sshKey.publicKey),
                    keyFingerprint = encryptIfNeeded(sshKey.keyFingerprint)
                )
            }
        )
    }
}

/**
 * 单项上传结果
 */
sealed class UploadItemResult {
    data class Success(val cipherId: String) : UploadItemResult()
    data class Error(val message: String, val savedConflict: Boolean = false,
        val revisionRejected: Boolean = false) : UploadItemResult()
}

/**
 * 批量上传结果
 */
data class BatchUploadResult(
    val uploaded: Int,
    val failed: Int,
    val total: Int,
    val conflictCipherIds: Set<String> = emptySet(),
    val revisionRejectedIds: Set<String> = emptySet(),
    val awaitingCreates: Set<Long> = emptySet(),
) {
    val success: Boolean get() = failed == 0
}
