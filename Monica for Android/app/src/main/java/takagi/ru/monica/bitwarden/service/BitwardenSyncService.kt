package takagi.ru.monica.bitwarden.service


import takagi.ru.monica.bitwarden.BitwardenWireTime
import takagi.ru.monica.R
import takagi.ru.monica.utils.AppLocaleStringResolver
import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import takagi.ru.monica.attachments.AttachmentContainer
import takagi.ru.monica.attachments.model.AttachmentOwner
import takagi.ru.monica.bitwarden.BitwardenVaultPremiumStore
import takagi.ru.monica.bitwarden.api.*
import takagi.ru.monica.bitwarden.BitwardenVaultIdentity
import takagi.ru.monica.bitwarden.mapper.BitwardenSendMapper
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey
import takagi.ru.monica.bitwarden.sync.EmptyVaultProtection
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.model.LOGIN_TYPE_SSH_KEY
import takagi.ru.monica.data.model.LOGIN_TYPE_STEAM_MAFILE
import takagi.ru.monica.data.model.SshKeyData
import takagi.ru.monica.data.model.SshKeyDataCodec
import takagi.ru.monica.data.bitwarden.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.utils.PasswordWebsiteCodec
import takagi.ru.monica.util.TotpDataResolver
import takagi.ru.monica.steam.data.SteamExternalMaFileContract
import java.security.MessageDigest
import java.time.Instant
import java.util.Date

/**
 * Bitwarden 同步服务
 * 
 * 负责:
 * 1. 全量同步 - 首次登录或强制刷新
 * 2. 增量同步 - 基于 revision date 的差异同步
 * 3. 冲突检测和处理
 * 4. 离线操作队列管理
 * 
 * 安全规则:
 * - 同步失败时保留本地数据，不删除
 * - 冲突时优先保留本地修改，并备份服务器版本
 * - 所有数据库操作使用事务
 */
class BitwardenSyncService(
    private val context: Context,
    private val apiManager: BitwardenApiManager = BitwardenApiManager(),
    private val sessionProfileValidator: (suspend (Long, String, ProfileResponse, () -> Boolean) -> Boolean)? = null,
    private val sessionIsActive: ((Long, SymmetricCryptoKey) -> Boolean)? = null,
    private val transportIsActive: ((BitwardenVault) -> Boolean)? = null,
    private val publication: (suspend (BitwardenVault, SymmetricCryptoKey, suspend () -> Unit) -> Unit)? = null,
    degradationSink: BitwardenMappingDegradationSink? = null,
) {
    
    companion object {
        private const val TAG = "BitwardenSyncService"
        private val CIPHER_STRING_PATTERN =
            Regex("^[0-9]+\\.[A-Za-z0-9+/_=-]+\\|[A-Za-z0-9+/_=-]+(?:\\|[A-Za-z0-9+/_=-]+)?$")
    }
    
    private val strings = AppLocaleStringResolver(context)
    private val database = PasswordDatabase.getDatabase(context)
    private val vaultDao = database.bitwardenVaultDao()
    private val folderDao = database.bitwardenFolderDao()
    private val sendDao = BitwardenSendCache(context)
    private val conflictDao = database.bitwardenConflictBackupDao()
    private val receipts = BitwardenCreateReceipts(database)
    private val pendingOpDao = database.bitwardenPendingOperationDao()
    private val passwordEntryDao = database.passwordEntryDao()
    private val customFieldDao = database.customFieldDao()
    private val secureItemDao = database.secureItemDao()
    private val passkeyDao = database.passkeyDao()
    private val securityManager = SecurityManager(context)
    private val passwordCustomFieldSyncState = BitwardenPasswordCustomFieldSyncState(context)
    
    // 多类型 Cipher 同步处理器
    private val cipherSyncProcessor = CipherSyncProcessor(context)
    private val cipherUploadProcessor = CipherUploadProcessor(
        context,
        apiManager,
        sessionIsActive,
        transportIsActive,
        degradationSink,
    )
    private val cipherSourceStore = BitwardenCipherSourceStore(context)
    private val passwordHistoryStore by lazy { BitwardenPasswordHistoryStore(context) }

    internal fun walletTransferRoundTrips(item: SecureItem, key: SymmetricCryptoKey): Boolean {
        val wire = cipherUploadProcessor.walletRequest(item, key) ?: return false
        return cipherSyncProcessor.walletMatchesFreshDownload(item, CipherApiResponse(type = wire.type,
            name = wire.name, notes = wire.notes, login = wire.login, card = wire.card, identity = wire.identity,
            secureNote = wire.secureNote, fields = wire.fields, favorite = wire.favorite, archivedDate = wire.archivedDate), key)
    }

    /** A cached row can look complete even if decoding an unknown card type, template or
     * other reserved field replaced a value with a default. Check the authenticated source. */
    internal fun walletRepresentsSource(item: SecureItem, source: CipherApiResponse, key: SymmetricCryptoKey): Boolean {
        if (!cipherSyncProcessor.walletMatchesFreshDownload(item, source, key)) return false
        fun slotValue(field: CipherFieldApiData): Pair<String, Pair<Int, String>>? {
            val name = BitwardenCustomFieldRecovery.readableValue(field.name, key) ?: return null
            val slot = CipherSyncProcessor.structuredWalletSlot(source.type, name) ?: return null
            val value = requireNotNull(BitwardenCustomFieldRecovery.readableValue(field.value, key))
            return slot to (field.type to value)
        }
        val stored = source.fields.orEmpty().mapNotNull(::slotValue)
        if (stored.isEmpty()) return true
        val generated = cipherUploadProcessor.walletRequest(item, key) ?: return false
        val represented = generated.fields.orEmpty().mapNotNull(::slotValue).toMap()
        return stored.all { (slot, original) ->
            val restored = represented[slot] ?: return@all false
            original == restored || (original.first == restored.first &&
                slot in setOf("monica_wallet_fields", "monica_boarding_pass", "monica card face") &&
                runCatching { Json.parseToJsonElement(original.second) == Json.parseToJsonElement(restored.second) }.getOrDefault(false))
        }
    }

    private suspend fun issueTitle(vault: BitwardenVault, cipher: CipherApiResponse,
        key: SymmetricCryptoKey, organizationKeys: Map<String, SymmetricCryptoKey>): String? {
        if (!BitwardenCipherDocument.canProject(cipher) || cipher.viewPassword == false) return null
        requireActive(vault, key)
        val local = passwordEntryDao.getByBitwardenCipherIdInVault(vault.id, cipher.id)?.title
            ?: secureItemDao.getByBitwardenCipherIdInVault(vault.id, cipher.id)?.title
        if (local != null) return local
        return try {
            BitwardenCipherKeyResolver.withCipherKey(cipher, key, TAG, organizationKeys) { effectiveKey ->
                val name = BitwardenCipherDocument.project(cipher, effectiveKey).name ?: return@withCipherKey null
                takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.decryptToString(name, effectiveKey)
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) { null }
    }

    private fun requireActive(vault: BitwardenVault, key: SymmetricCryptoKey) {
        check(sessionIsActive?.invoke(vault.id, key) != false && transportIsActive?.invoke(vault) != false) { "Vault session changed; local data retained" }
    }

    private suspend fun <T> publishTransport(
        vault: BitwardenVault,
        key: SymmetricCryptoKey,
        requireCurrent: () -> Unit,
        action: suspend () -> T,
    ): T {
        var result: Result<T>? = null
        val transaction: suspend () -> Unit = {
            database.withTransaction {
                currentCoroutineContext().ensureActive()
                requireCurrent()
                result = Result.success(action())
                currentCoroutineContext().ensureActive()
                requireCurrent()
            }
        }
        if (publication == null) transaction() else publication.invoke(vault, key, transaction)
        return checkNotNull(result) { "Sync publication was not executed" }.getOrThrow()
    }

    /** Identity is published after profile/session validation, independently of pull success. */
    internal suspend fun rememberValidatedIdentity(
        vault: BitwardenVault,
        profile: ProfileResponse,
        key: SymmetricCryptoKey,
        requireCurrent: () -> Unit,
    ): BitwardenVault {
        requireCurrent()
        BitwardenCipherUploadProtocol.profileUserId(vault, profile)
        if (sessionProfileValidator == null) key.verifyAccount(profile, requireCurrent)
        val identity = BitwardenVaultIdentity.createProfileIdentity(vault.serverUrl, profile, vault.email)
        fun bind(current: BitwardenVault): BitwardenVault {
            check(current.serverUrl == vault.serverUrl && current.apiUrl == vault.apiUrl &&
                current.identityUrl == vault.identityUrl && current.transportRevision == vault.transportRevision &&
                current.transportSecretRef == vault.transportSecretRef) { "Account transport changed; local data retained" }
            BitwardenCipherUploadProtocol.profileUserId(current, profile)
            return current.copy(email = identity.email, canonicalEmail = identity.canonicalEmail,
                userId = identity.userId, accountKey = identity.accountKey, displayName = identity.displayName)
        }
        val current = requireNotNull(vaultDao.getVaultById(vault.id)) { "Vault unavailable" }
        val bound = bind(current)
        requireCurrent()
        if (bound == current) return bound
        return publishTransport(vault, key, requireCurrent) {
            val latest = requireNotNull(vaultDao.getVaultById(vault.id)) { "Vault unavailable" }
            bind(latest).also { if (it != latest) vaultDao.update(it) }
        }
    }

    // 附件元数据对齐器（只对齐元数据 + 清理本地孤儿缓存，不下载字节）
    private val attachmentReconciler = AttachmentContainer.bitwardenReconciler(context)
    private val attachmentRecovery by lazy { takagi.ru.monica.attachments.executor.BitwardenAttachmentRecoveryStore(context) }
    
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    init {

        runCatching { BitwardenDiagLogger.initialize(context.applicationContext) }
    }

    private data class ParsedLoginUris(
        val website: String = "",
        val appPackageName: String = ""
    )

    private fun normalizeWebsiteKey(rawWebsite: String): String {
        return PasswordWebsiteCodec.normalizeForKey(normalizeBitwardenWebsite(rawWebsite))
    }
    
    /**
     * 执行全量同步
     * 
     * @param vault Vault 配置
     * @param accessToken 访问令牌
     * @param symmetricKey 对称加密密钥
     */
    suspend fun fullSync(
        vault: BitwardenVault,
        accessToken: String,
        symmetricKey: SymmetricCryptoKey,
        issues: BitwardenSyncIssues.Session? = null,
        precedingWriteFailures: Int = 0,
        precedingConflictIds: Set<String> = emptySet(),
        revisionRejectedIds: Set<String> = emptySet(),
        awaitingCreates: Set<Long> = emptySet(),
    ): SyncResult = withContext(Dispatchers.IO) {
        val profileAppGeneration = takagi.ru.monica.security.SessionManager.lockGeneration.value
        val requireCurrent: () -> Unit = {
            requireActive(vault, symmetricKey)
            check(profileAppGeneration == takagi.ru.monica.security.SessionManager.lockGeneration.value) {
                "Sync session changed; local data retained"
            }
        }
        android.util.Log.i(TAG, "Starting full sync for vault ${vault.id}")
        
        var applied: SyncResult.Success? = null
        try {
            requireCurrent()
            val vaultApi = apiManager.getVaultApi(vault)
            val response = downloadBitwardenSync(requireCurrent) {
                vaultApi.syncSource(authorization = "Bearer $accessToken")
            }
            
            requireCurrent()
            if (!response.isSuccessful) {
                val errorPayload = runCatching { response.errorBody()?.string() }.getOrNull()
                captureRawExchange(
                    vaultId = vault.id,
                    operation = "sync_full",
                    method = "GET",
                    endpoint = "/sync?excludeDomains=true",
                    requestBody = null,
                    responseCode = response.code(),
                    responseBody = errorPayload,
                    success = false,
                    error = "sync failed: ${response.code()}"
                )
                return@withContext SyncResult.Error(
                    "Sync failed: ${response.code()}"
                )
            }
            
            val snapshot = response.body()?.let { BitwardenDownloadSnapshot.decode(BitwardenCipherDocument.read(it, sync = true)) }
            if (snapshot == null) {
                captureRawExchange(
                    vaultId = vault.id,
                    operation = "sync_full",
                    method = "GET",
                    endpoint = "/sync?excludeDomains=true",
                    requestBody = null,
                    responseCode = response.code(),
                    responseBody = null,
                    success = false,
                    error = "empty sync response"
                )
                return@withContext SyncResult.Error("Empty sync response")
            }
            val syncResponse = snapshot.response

            requireCurrent()
            val sessionValid = sessionProfileValidator?.invoke(vault.id, accessToken, syncResponse.profile) {
                profileAppGeneration == takagi.ru.monica.security.SessionManager.lockGeneration.value &&
                    sessionIsActive?.invoke(vault.id, symmetricKey) != false && transportIsActive?.invoke(vault) != false
            }
                ?: run {
                    val current = vaultDao.getVaultById(vault.id) ?: return@withContext SyncResult.Error("Vault unavailable")
                    val decision = BitwardenSecurityStampPolicy.compare(current.revisionDate, syncResponse.profile.securityStamp)
                    decision == BitwardenStampDecision.MATCH || decision == BitwardenStampDecision.FIRST_OBSERVATION
                }
            if (!sessionValid) return@withContext SyncResult.Error("Account session changed; local data retained")
            requireCurrent()
            val identifiedVault = rememberValidatedIdentity(vault, syncResponse.profile, symmetricKey, requireCurrent)

            val rawForensicsEnabled = runCatching {
                BitwardenSyncForensicsLogger.isRawCaptureEnabled(context)
            }.getOrDefault(false)
            if (rawForensicsEnabled) {
                captureRawExchange(
                    vaultId = vault.id,
                    operation = "sync_full",
                    method = "GET",
                    endpoint = "/sync?excludeDomains=true",
                    requestBody = null,
                    responseCode = response.code(),
                    responseBody = buildSyncFullRawSummary(syncResponse),
                    success = true
                )
                runCatching {
                    BitwardenSyncForensicsLogger.captureSyncCipherSnapshots(
                        context = context,
                        vaultId = vault.id,
                        ciphers = syncResponse.ciphers
                    )
                }.onFailure { captureError ->
                    android.util.Log.w(TAG, "Capture sync cipher snapshots failed: ${captureError.message}")
                }
            }
            
            // ===== 空 Vault 保护检查 =====
            val serverCipherCount = snapshot.cipherIds.size
            val localCipherCount = vaultDao.countProjectedCipherIds(vault.id)
            val isFirstSync = vault.lastSyncAt == null && localCipherCount == 0
            
            val protectionResult = EmptyVaultProtection.checkSyncAllowed(
                strings = strings,
                vaultId = vault.id,
                localCipherCount = localCipherCount,
                serverCipherCount = serverCipherCount,
                isFirstSync = isFirstSync
            )
            
            when (protectionResult) {
                is EmptyVaultProtection.CheckResult.Blocked -> {
                    android.util.Log.w(TAG, "⚠️ 空 Vault 保护触发: ${protectionResult.reason}")
                    // 发送警告事件
                    EmptyVaultProtection.emitEmptyVaultDetected(
                        vaultId = vault.id,
                        localCount = protectionResult.localCount,
                        serverCount = protectionResult.serverCount
                    )
                    return@withContext SyncResult.EmptyVaultBlocked(
                        localCount = protectionResult.localCount,
                        serverCount = protectionResult.serverCount,
                        reason = protectionResult.reason
                    )
                }
                is EmptyVaultProtection.CheckResult.FirstSyncAllowed -> {
                    android.util.Log.i(TAG, "首次同步，允许空 Vault")
                }
                is EmptyVaultProtection.CheckResult.Allowed -> {
                    android.util.Log.d(TAG, "同步检查通过")
                }
            }
            
            // 额外检查：是否有显著数据丢失风险
            if (EmptyVaultProtection.checkSignificantDataLoss(localCipherCount, serverCipherCount)) {
                android.util.Log.w(TAG, "⚠️ 检测到潜在数据丢失: 本地 $localCipherCount 条 → 服务器 $serverCipherCount 条")
                // 这里不阻止同步，但记录警告
            }
            // ===== 空 Vault 保护检查结束 =====
            
            // 处理同步数据
            requireCurrent()
            val result = processSyncResponse(identifiedVault, snapshot, symmetricKey, issues, requireCurrent,
                precedingWriteFailures, precedingConflictIds, revisionRejectedIds, awaitingCreates)
            if (result is SyncResult.Error) return@withContext result
            applied = result as? SyncResult.Success
            
            // 更新 Vault 同步状态
            val now = System.currentTimeMillis()
            val profileIdentity = BitwardenVaultIdentity.createProfileIdentity(
                serverUrl = vault.serverUrl,
                profile = syncResponse.profile,
                fallbackEmail = vault.email
            )
            publishTransport(vault, symmetricKey, requireCurrent) {
                vaultDao.updateIdentityAndSyncStatus(
                    vaultId = vault.id,
                    email = profileIdentity.email,
                    canonicalEmail = profileIdentity.canonicalEmail,
                    userId = profileIdentity.userId,
                    accountKey = profileIdentity.accountKey,
                    displayName = profileIdentity.displayName,
                    lastSyncAt = now,
                    revisionDate = syncResponse.profile.securityStamp
                )
                requireCurrent()
            }
            requireCurrent()
            // 记录 profile.premium 供附件 UI 判断（批量移动弹窗 / 上传按钮启用态）
            BitwardenVaultPremiumStore.setPremium(
                context = context,
                vaultId = vault.id,
                premium = syncResponse.profile.hasPremium
            )
            
            requireCurrent()
            android.util.Log.i(TAG, "Full sync completed: $result")
            result
            
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Full sync failed; kind=${classifyBitwardenLoginError(e)?.name ?: "UNKNOWN"}")
            SyncResult.Error("Sync failed: ${redactedBitwardenAuthException(e).message}", applied)
        }
    }
    
    /**
     * 处理同步响应数据
     */
    private suspend fun processSyncResponse(
        vault: BitwardenVault,
        snapshot: BitwardenDownloadSnapshot,
        symmetricKey: SymmetricCryptoKey,
        issues: BitwardenSyncIssues.Session? = null,
        requireCurrent: () -> Unit,
        precedingWriteFailures: Int,
        precedingConflictIds: Set<String>,
        revisionRejectedIds: Set<String>,
        awaitingCreates: Set<Long>,
    ): SyncResult {
        requireCurrent()
        val response = snapshot.response
        // Retain newly cached Sends while applying this snapshot, even if already marked clean.
        val syncStartedAtMs = System.currentTimeMillis()
        val forensicsSession = BitwardenSyncForensicsLogger.startSession(
            context = context,
            vaultId = vault.id,
            response = response
        )
        var foldersAdded = 0
        var ciphersAdded = 0
        var ciphersUpdated = 0
        var partialCustomFieldCiphers = 0
        val conflictIds = precedingConflictIds.toMutableSet()
        val confirmedRejections = mutableSetOf<String>()
        var skippedDueToLocalDirty = 0
        var unconfirmedCreates = 0
        fun progress() = SyncResult.Success(foldersAdded, ciphersAdded, ciphersUpdated,
            conflictIds.size, skippedDueToLocalDirty, confirmedRejections.size, unconfirmedCreates)
        var failedOrganizationCiphers = 0
        var failedPersonalCiphers = 0
        var failedOtherRecords = snapshot.unreadable.size
        val formatRejections = java.util.EnumMap<BitwardenCipherDocument.ProjectionRejection, Int>(
            BitwardenCipherDocument.ProjectionRejection::class.java)
        val organizationKeys = runCatching {
            takagi.ru.monica.bitwarden.crypto.BitwardenOrganizationKeys.fromProfile(response.profile, symmetricKey)
        }.getOrNull()
        val forensicsCollector: ((BitwardenSyncForensicsSummary) -> Unit)? =
            if (forensicsSession.enabled) {
                { summary -> BitwardenSyncForensicsLogger.recordCipher(forensicsSession, summary) }
            } else {
                null
            }
        val retainedCipherIds = snapshot.cipherIds.toMutableSet().apply {
            removeAll(snapshot.restrictedCipherIds)
        }

        try {
            snapshot.unreadable.forEach { (kind, id) ->
                issues?.record(id, kind, SyncIssuePhase.DOWNLOAD, SyncIssueReason.UNSUPPORTED)
            }
            // 1. 同步文件夹
            // Read one vault snapshot for large syncs. Changed rows still go through the
            // global ownership check and compare-before-publish inside the transaction.
            val unchangedFolders = if (response.folders.size >= 32) {
                requireCurrent()
                folderDao.getFoldersByVault(vault.id).associateBy { it.bitwardenFolderId }
            } else emptyMap()
            response.folders.forEach { folderApi ->
                try {
                    requireCurrent()
                    val cached = unchangedFolders[folderApi.id]
                    if (cached != null && cached.revisionDate == folderApi.revisionDate &&
                        cached.encryptedName == folderApi.name) return@forEach
                    val existingFolder = folderDao.getFolderByBitwardenId(folderApi.id)
                    check(existingFolder == null || existingFolder.vaultId == vault.id) { "Folder belongs to another vault" }
                    if (existingFolder != null &&
                        existingFolder.revisionDate == folderApi.revisionDate &&
                        existingFolder.encryptedName == folderApi.name
                    ) {
                        return@forEach
                    }

                    val decryptedName = decryptFolderName(folderApi.name, symmetricKey)

                    val replacement = existingFolder?.copy(
                        name = decryptedName,
                        encryptedName = folderApi.name,
                        revisionDate = folderApi.revisionDate,
                        lastSyncedAt = System.currentTimeMillis()
                    ) ?: BitwardenFolder(
                        vaultId = vault.id,
                        bitwardenFolderId = folderApi.id,
                        name = decryptedName,
                        encryptedName = folderApi.name,
                        revisionDate = folderApi.revisionDate
                    )
                    publishTransport(vault, symmetricKey, requireCurrent) {
                        check(folderDao.getFolderByBitwardenId(folderApi.id) == existingFolder) {
                            "Folder changed during sync"
                        }
                        if (existingFolder == null) folderDao.upsert(replacement) else folderDao.update(replacement)
                    }
                    if (existingFolder == null) foldersAdded++
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    requireCurrent()
                    failedOtherRecords++
                    issues?.record(folderApi.id, SyncIssueKind.FOLDER, SyncIssuePhase.DOWNLOAD,
                        SyncIssueReason.from(e.message))
                    android.util.Log.w(TAG, "Failed to sync folder ${folderApi.id}: ${e.message}")
                }
            }

            // 2. 同步 Ciphers (使用新的多类型处理器)
            val recovered = receipts.matches(vault, snapshot, symmetricKey)
            response.ciphers.forEach { cipherApi ->
                suspend fun report(reason: SyncIssueReason, kind: SyncIssueKind = SyncIssueKind.CIPHER) {
                    if (issues != null) issues.record(cipherApi.id, kind, SyncIssuePhase.DOWNLOAD, reason,
                        issueTitle(vault, cipherApi, symmetricKey, organizationKeys?.keys.orEmpty()))
                }
                try {
                    // 使用 CipherSyncProcessor 处理所有类型
                    var unreadableCustomFields = 0
                    val result = database.withTransaction {
                        requireCurrent()
                        if (cipherApi.id in recovered.deferred) {
                            return@withTransaction CipherSyncResult.Skipped("Awaiting create confirmation", CipherSkip.LOCAL_DIRTY)
                        }
                        recovered.unique[cipherApi.id]?.let { receipt ->
                            BitwardenCipherKeyResolver.withCipherKey(cipherApi, symmetricKey, TAG) { key ->
                                BitwardenCipherFieldValidator.validate(BitwardenCipherDocument.project(cipherApi, key), key)
                            }
                            receipts.bind(receipt, cipherApi)
                            cipherSourceStore.accept(vault.copy(userId = response.profile.id), cipherApi, cipherApi.revisionDate)
                            requireCurrent()
                            return@withTransaction CipherSyncResult.Skipped("Recovered create", CipherSkip.LOCAL_DIRTY)
                        }
                        val outcome = cipherSyncProcessor.syncCipherFromServer(
                            vault = vault,
                            cipher = cipherApi,
                            symmetricKey = symmetricKey,
                            forensicsCollector = forensicsCollector,
                            organizationKeys = organizationKeys?.keys.orEmpty(),
                            unreadableCustomFieldsCollector = { unreadableCustomFields = it }
                        )
                        val bound = passwordEntryDao.getByBitwardenCipherIdInVault(vault.id, cipherApi.id)?.bitwardenRevisionDate
                            ?: secureItemDao.getByBitwardenCipherIdInVault(vault.id, cipherApi.id)?.bitwardenRevisionDate
                        requireCurrent()
                        // An unreadable document must not replace the source backing the current projection.
                        if (outcome.isAcceptedProjection() || outcome is CipherSyncResult.Skipped && outcome.kind == CipherSkip.TRASH_CONFIRMED ||
                            !BitwardenCipherRevisionGuard.matches(bound, cipherApi.revisionDate)) {
                            cipherSourceStore.accept(vault.copy(userId = response.profile.id), cipherApi, bound)
                        }
                        currentCoroutineContext().ensureActive()
                        requireCurrent()
                        outcome
                    }
                    requireCurrent()
                    // A deletion only takes effect after the record authenticated and its transaction committed.
                    if (cipherApi.deletedDate != null && result.isAcceptedProjection()) retainedCipherIds.remove(cipherApi.id)
                    if (unreadableCustomFields > 0) {
                        partialCustomFieldCiphers++
                        report(SyncIssueReason.PARTIAL_CUSTOM_FIELDS)
                    }
                    when (result) {
                        is CipherSyncResult.Added -> ciphersAdded++
                        is CipherSyncResult.Updated -> ciphersUpdated++
                        is CipherSyncResult.Conflict -> {
                            conflictIds += cipherApi.id
                            // Only a committed two-sided snapshot can reclassify a rejected PUT.
                            if (cipherApi.id in revisionRejectedIds) confirmedRejections += cipherApi.id
                            issues?.recordConflict(cipherApi.id, SyncIssuePhase.DOWNLOAD,
                                issueTitle(vault, cipherApi, symmetricKey, organizationKeys?.keys.orEmpty()),
                                supersedesUpdate = cipherApi.id in confirmedRejections)
                        }
                        is CipherSyncResult.Skipped -> {
                            if (result.kind == CipherSkip.UNSUPPORTED) {
                                BitwardenCipherDocument.projectionRejection(cipherApi)?.let { reason ->
                                    formatRejections[reason] = (formatRejections[reason] ?: 0) + 1
                                }
                            }
                            when (result.kind) {
                                CipherSkip.UNSUPPORTED, CipherSkip.DECRYPTION -> {
                                    if (cipherApi.organizationId.isNullOrBlank()) failedPersonalCiphers++
                                    else failedOrganizationCiphers++
                                    report(if (result.kind == CipherSkip.UNSUPPORTED) SyncIssueReason.UNSUPPORTED else SyncIssueReason.DECRYPTION)
                                }
                                CipherSkip.LOCAL_DIRTY -> if (cipherApi.id !in conflictIds) skippedDueToLocalDirty++
                                else -> Unit
                            }
                        }
                        is CipherSyncResult.Error -> {
                            report(SyncIssueReason.from(result.message))
                            if (!cipherApi.organizationId.isNullOrBlank()) failedOrganizationCiphers++ else failedPersonalCiphers++
                            android.util.Log.w(TAG, "Cipher sync error: ${result.message}")
                        }
                    }
                    // 附件元数据对齐：Bitwarden 的附件属于 Cipher，可对应密码或安全项。
                    val remoteUnchanged =
                        result is CipherSyncResult.Skipped &&
                            result.kind == CipherSkip.UNCHANGED
                    val shouldReconcileAttachments =
                        result.isAcceptedProjection() && cipherApi.attachments != null &&
                            (!remoteUnchanged || cipherApi.attachments.isNotEmpty())
                    if (shouldReconcileAttachments) {
                        runCatching {
                            val localPassword = passwordEntryDao.getByBitwardenCipherIdInVault(
                                vaultId = vault.id,
                                cipherId = cipherApi.id
                            )
                            val owner = localPassword?.let { AttachmentOwner.password(it.id) }
                                ?: secureItemDao.getByBitwardenCipherIdInVault(
                                    vaultId = vault.id,
                                    cipherId = cipherApi.id
                                )?.let { AttachmentOwner.secureItem(it.id) }
                            if (owner != null) {
                                takagi.ru.monica.attachments.executor.BitwardenAttachmentMutationGate.withLock(context) {
                                val recoveryBinding = takagi.ru.monica.attachments.executor.BitwardenAttachmentRecoveryStore
                                    .binding(vault, cipherApi.id, owner)
                                val pendingUploadIds = attachmentRecovery.protectedRemoteIds(
                                    recoveryBinding, cipherApi.attachments.orEmpty())
                                BitwardenCipherKeyResolver.withCipherKey(
                                    cipher = cipherApi,
                                    vaultKey = symmetricKey,
                                    logTag = TAG,
                                    organizationKeys = organizationKeys?.keys.orEmpty()
                                ) { effectiveKey ->
                                    attachmentReconciler.reconcile(
                                        owner = owner,
                                        remoteAttachments = BitwardenAttachmentMetadataDecoder
                                            .decodeForStorage(cipherApi.attachments.orEmpty(), effectiveKey),
                                        requireCurrent = requireCurrent,
                                        withPublication = { action -> publishTransport(vault, symmetricKey, requireCurrent, action) },
                                        pendingUploadIds = pendingUploadIds,
                                    )
                                }
                                }
                            }
                        }.onFailure { err ->
                            if (err is kotlinx.coroutines.CancellationException) throw err
                            requireCurrent()
                            failedOtherRecords++
                            report(SyncIssueReason.ATTACHMENT, SyncIssueKind.ATTACHMENT)
                            android.util.Log.w(TAG, "Attachment reconcile failed for ${cipherApi.id}: ${err.message}")
                        }
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    requireCurrent()
                    if (!cipherApi.organizationId.isNullOrBlank()) failedOrganizationCiphers++ else failedPersonalCiphers++
                    val mismatchedTitle = e is BitwardenCipherFieldException &&
                        legacyVaultTitle(cipherApi, symmetricKey, e) != null
                    report(if (mismatchedTitle) SyncIssueReason.ITEM_KEY_MISMATCH else SyncIssueReason.from(e.message))
                    if (mismatchedTitle) BitwardenDiagLogger.append("Download: personal login title verified with vault key, item key mismatch")
                    android.util.Log.w(TAG, "Failed to sync cipher ${cipherApi.id}: ${e.message}")
                    BitwardenSyncForensicsLogger.recordCipher(
                        forensicsSession,
                        BitwardenSyncForensicsSummary(
                            cipherId = cipherApi.id,
                            cipherType = cipherApi.type,
                            syncOutcome = "ERROR",
                            deleted = cipherApi.deletedDate != null,
                            revisionMillis = parseRevisionMillis(cipherApi.revisionDate),
                            customFieldCount = cipherApi.fields?.size ?: 0,
                            message = e.message?.take(200)
                        )
                    )
                }
            }

            publishTransport(vault, symmetricKey, requireCurrent) {
                database.pruneMissingBitwardenCiphers(vault.id, retainedCipherIds)
                snapshot.folderIds?.let { keep ->
                    for (removed in folderDao.remoteIds(vault.id).filterNot(keep::contains).chunked(BITWARDEN_DELETE_BATCH)) {
                        folderDao.deleteRemoved(vault.id, removed)
                    }
                }
            }

            failedOtherRecords += syncDownloadedSends(
                vault, snapshot, symmetricKey, issues, syncStartedAtMs, requireCurrent
            )

            requireCurrent()
            BitwardenDiagLogger.append(
                "Bitwarden download result: added=$ciphersAdded, updated=$ciphersUpdated, " +
                    "failedPersonal=$failedPersonalCiphers, failedOrganization=$failedOrganizationCiphers, " +
                    "failedOther=$failedOtherRecords, conflicts=${conflictIds.size}, partialCustomFieldItems=$partialCustomFieldCiphers"
            )
            if (formatRejections.isNotEmpty()) {
                BitwardenDiagLogger.append("Bitwarden format rejections: " +
                    formatRejections.entries.joinToString(",") { "${it.key.name}=${it.value}" })
            }
            if (awaitingCreates.isNotEmpty()) {
                for (receipt in pendingOpDao.pendingCreateReceipts(vault.id)) {
                    if (receipt.id !in awaitingCreates) continue
                    val item = receipt.entryId?.let { secureItemDao.getItemById(it) } ?: continue
                    if (item.bitwardenVaultId != vault.id || item.isDeleted || item.bitwardenCipherId != null) continue
                    unconfirmedCreates++
                    issues?.record("local:secure:${item.id}", SyncIssueKind.CIPHER, SyncIssuePhase.CREATE,
                        SyncIssueReason.AWAITING_CREATE, item.title)
                }
            }
            requireCurrent()
            val failures = failedPersonalCiphers + failedOtherRecords + unconfirmedCreates +
                (precedingWriteFailures - confirmedRejections.size).coerceAtLeast(0)
            val result = when {
                failures > 0 -> SyncResult.Error(strings.get(R.string.bitwarden_sync_incomplete_items,
                    failures + failedOrganizationCiphers), progress())
                failedOrganizationCiphers > 0 -> SyncResult.Error(strings.get(
                    R.string.bitwarden_organization_sync_incomplete, failedOrganizationCiphers), progress())
                else -> progress()
            }
            BitwardenSyncForensicsLogger.finishSession(context, forensicsSession, result)
            return result
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val failure = SyncResult.Error("Sync failed: ${redactedBitwardenAuthException(e).message}", progress())
            BitwardenSyncForensicsLogger.finishSession(context, forensicsSession, failure)
            return failure
        } finally {
            organizationKeys?.close()
        }
    }

    private fun CipherSyncResult.isAcceptedProjection(): Boolean =
        this is CipherSyncResult.Added || this is CipherSyncResult.Updated ||
            this is CipherSyncResult.Skipped && kind == CipherSkip.UNCHANGED

    private suspend fun syncDownloadedSends(
        vault: BitwardenVault,
        snapshot: BitwardenDownloadSnapshot,
        symmetricKey: SymmetricCryptoKey,
        issues: BitwardenSyncIssues.Session?,
        syncStartedAtMs: Long,
        requireCurrent: () -> Unit,
    ): Int {
        var failed = 0
        var synced = 0
        for (send in snapshot.response.sends.orEmpty()) {
            val reason = try {
                if (syncSend(vault, send, symmetricKey, requireCurrent)) {
                    synced++
                    continue
                }
                SyncIssueReason.DECRYPTION
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SyncIssueReason.from(e.message)
            }
            // A revoked publication must abort the snapshot before recording a
            // per-Send failure or pruning any previously cached envelopes.
            requireCurrent()
            failed++
            issues?.record(send.id, SyncIssueKind.SEND, SyncIssuePhase.DOWNLOAD, reason)
        }
        requireCurrent()
        snapshot.sendIds?.let { ids ->
            sendDao.deleteNotInCaptured(
                vault, ids, syncStartedAtMs, requireCurrent,
                withPublication = { action -> publishTransport(vault, symmetricKey, requireCurrent, action) },
            )
        }
        if (synced > 0) android.util.Log.i(TAG, "Sends synced: $synced")
        return failed
    }

    private suspend fun syncSend(
        vault: BitwardenVault,
        sendApi: SendApiResponse,
        symmetricKey: SymmetricCryptoKey,
        requireCurrent: () -> Unit,
    ): Boolean {
        requireCurrent()
        val mapped = BitwardenSendMapper.mapApiToEntity(
            vaultId = vault.id,
            serverUrl = vault.serverUrl,
            api = sendApi,
            vaultKey = symmetricKey,
            environment = apiManager.environment(vault),
        ) ?: return false

        val existing = sendDao.identity(vault.id, mapped.bitwardenSendId)
        val now = System.currentTimeMillis()
        val entity = if (existing == null) {
            mapped.copy(
                createdAt = now,
                updatedAt = now,
                lastSyncedAt = now,
                // 服务器返回了这条 Send，说明已对账完成
                isDirty = false
            )
        } else {
            mapped.copy(
                id = existing.id,
                createdAt = existing.createdAt,
                updatedAt = now,
                lastSyncedAt = now,
                // 一旦服务器确认这条 send，本地 dirty 标记失效
                isDirty = false
            )
        }
        requireCurrent()
        sendDao.upsertCaptured(entity, vault, requireCurrent,
            withPublication = { action -> publishTransport(vault, symmetricKey, requireCurrent, action) })
        requireCurrent()
        return true
    }
    
    /**
     * 同步单个 Cipher
     */
    private suspend fun syncCipher(
        vault: BitwardenVault,
        cipherApi: CipherApiResponse,
        symmetricKey: SymmetricCryptoKey
    ): CipherSyncResult {
        // 只处理 Login 类型的 Cipher (类型 1)
        if (cipherApi.type != 1) {
            return CipherSyncResult.Skipped("Only login ciphers are supported")
        }
        
        // 跳过已删除的 Cipher
        if (cipherApi.deletedDate != null) {
            return CipherSyncResult.Skipped("Cipher is deleted")
        }
        
        // 查找本地是否存在此 Cipher
        val existingEntry = passwordEntryDao.getByBitwardenCipherIdInVault(vault.id, cipherApi.id)
        
        if (existingEntry == null) {
            // 新建条目
            val newEntry = cipherToPasswordEntry(vault, cipherApi, symmetricKey)
            if (newEntry != null) {
                passwordEntryDao.insert(newEntry)
                return CipherSyncResult.Added
            } else {
                return CipherSyncResult.Error("Failed to convert cipher")
            }
        } else {
            // 检查是否有本地修改
            if (existingEntry.bitwardenLocalModified) {
                // 检测冲突
                if (!BitwardenCipherRevisionGuard.matches(existingEntry.bitwardenRevisionDate, cipherApi.revisionDate)) {
                    // 版本冲突 - 创建备份
                    createConflictBackup(
                        vault = vault,
                        entry = existingEntry,
                        serverCipher = cipherApi,
                        conflictType = BitwardenConflictBackup.TYPE_CONCURRENT_EDIT
                    )
                    return CipherSyncResult.Conflict
                }
            }
            
            // 更新条目
            val updatedEntry = updatePasswordEntryFromCipher(
                existingEntry, vault.id, cipherApi, symmetricKey
            )
            if (updatedEntry != null) {
                passwordEntryDao.update(updatedEntry)
                return CipherSyncResult.Updated
            } else {
                return CipherSyncResult.Error("Failed to update entry")
            }
        }
    }
    
    /**
     * 将 Cipher 转换为 PasswordEntry
     */
    private fun cipherToPasswordEntry(
        vault: BitwardenVault,
        cipher: CipherApiResponse,
        symmetricKey: SymmetricCryptoKey
    ): PasswordEntry? {
        try {
            val login = cipher.login ?: return null
            
            // 解密字段
            val name = decryptString(cipher.name, symmetricKey) ?: "Untitled"
            val username = decryptString(login.username, symmetricKey) ?: ""
            val decryptedPassword = decryptString(login.password, symmetricKey)
            if (!login.password.isNullOrBlank() && decryptedPassword == null) {
                android.util.Log.w(TAG, "Skip cipher ${cipher.id}: password decrypt failed")
                return null
            }
            val password = decryptedPassword ?: ""
            val notes = decryptString(cipher.notes, symmetricKey) ?: ""
            val totp = decryptString(login.totp, symmetricKey) ?: ""
            val parsedUris = parseLoginUris(login.uris, symmetricKey)
            val customFields = parsePasswordCustomFieldMap(cipher.fields, symmetricKey)
            val isSteamMaFileEntry = SteamExternalMaFileContract.isMarked(
                customFields.entries.map { it.key to it.value }
            )
            val encryptedPassword = encryptBitwardenPasswordForOfflineDisplay(password, cipher.id)
            val sshKeyData = buildSshKeyDataFromCustomFields(customFields)
            
            return PasswordEntry(
                title = name,
                website = parsedUris.website,
                username = username,
                password = encryptedPassword,
                notes = notes,
                authenticatorKey = encodeBitwardenTotpForLocalStorage(totp),
                appPackageName = customFields["monica_app_package"]
                    ?: customFields["appPackageName"]
                    ?: parsedUris.appPackageName,
                appName = customFields["monica_app_name"]
                    ?: customFields["appName"]
                    ?: "",
                email = customFields["monica_email"]
                    ?: customFields["email"]
                    ?: "",
                phone = customFields["monica_phone"]
                    ?: customFields["phone"]
                    ?: "",
                addressLine = customFields["monica_address_line"]
                    ?: customFields["addressLine"]
                    ?: customFields["address"]
                    ?: "",
                city = customFields["monica_city"] ?: customFields["city"] ?: "",
                state = customFields["monica_state"] ?: customFields["state"] ?: "",
                zipCode = customFields["monica_zip_code"]
                    ?: customFields["zipCode"]
                    ?: "",
                country = customFields["monica_country"] ?: customFields["country"] ?: "",
                passkeyBindings = customFields["monica_passkey_bindings"].orEmpty(),
                // KTD-7 读回补键：新增写通道 WIFI / SSO 的既有读函数补键（R2 边界内）。
                wifiMetadata = customFields["monica_wifi_data"] ?: "",
                ssoProvider = customFields["monica_sso_provider"] ?: "",
                sshKeyData = sshKeyData,
                loginType = when {
                    takagi.ru.monica.data.model.ApiKeyEntryFields.isApiKey(customFields) -> takagi.ru.monica.data.model.ApiKeyEntryFields.TYPE
                    takagi.ru.monica.data.model.GpgEntryFields.isGpg(customFields) -> "GPG_KEY"
                    isSteamMaFileEntry -> LOGIN_TYPE_STEAM_MAFILE
                    // monica_login_type 是 Monica 写出侧的权威记录；SSO 值只出自非 SSH 分支。
                    customFields["monica_login_type"] == "SSO" -> "SSO"
                    customFields["monica_login_type"] == "API_TOKEN" -> "API_TOKEN"
                    customFields["monica_login_type"] == takagi.ru.monica.data.model.LOGIN_TYPE_BARCODE -> takagi.ru.monica.data.model.LOGIN_TYPE_BARCODE
                    sshKeyData.isNotBlank() -> LOGIN_TYPE_SSH_KEY
                    else -> "PASSWORD"
                },
                isFavorite = cipher.favorite,
                createdAt = Date(),
                updatedAt = Date(),
                // Bitwarden 关联字段
                bitwardenVaultId = vault.id,
                bitwardenCipherId = cipher.id,
                bitwardenFolderId = cipher.folderId,
                bitwardenRevisionDate = cipher.revisionDate,
                bitwardenCipherType = cipher.type,
                bitwardenLocalModified = false
            ).withBitwardenEmojiIcon(BitwardenEmojiIcon.readWire(cipher.fields, symmetricKey))
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Failed to convert cipher: ${e.message}")
            return null
        }
    }
    
    /**
     * 从 Cipher 更新 PasswordEntry
     */
    private fun updatePasswordEntryFromCipher(
        entry: PasswordEntry,
        vaultId: Long,
        cipher: CipherApiResponse,
        symmetricKey: SymmetricCryptoKey
    ): PasswordEntry? {
        try {
            val login = cipher.login ?: return null
            
            val name = decryptString(cipher.name, symmetricKey) ?: entry.title
            val username = decryptString(login.username, symmetricKey) ?: entry.username
            val decryptedPassword = decryptString(login.password, symmetricKey)
            val encryptedPassword = decryptedPassword?.let {
                encryptBitwardenPasswordForOfflineDisplay(it, cipher.id)
            } ?: entry.password
            val notes = decryptString(cipher.notes, symmetricKey) ?: entry.notes
            val remoteTotp = decryptString(login.totp, symmetricKey)
            val storedTotp = remoteTotp?.let(::encodeBitwardenTotpForLocalStorage) ?: entry.authenticatorKey
            val parsedUris = parseLoginUris(login.uris, symmetricKey)
            val customFields = parsePasswordCustomFieldMap(cipher.fields, symmetricKey)
            val isSteamMaFileEntry = SteamExternalMaFileContract.isMarked(
                customFields.entries.map { it.key to it.value }
            )
            val remoteAppPackage = customFields["monica_app_package"]
                ?: customFields["appPackageName"]
                ?: parsedUris.appPackageName
            val remoteAppName = customFields["monica_app_name"]
                ?: customFields["appName"]
                ?: ""
            val remoteEmail = customFields["monica_email"]
                ?: customFields["email"]
                ?: ""
            val remotePhone = customFields["monica_phone"]
                ?: customFields["phone"]
                ?: ""
            val remoteAddress = customFields["monica_address_line"]
                ?: customFields["addressLine"]
                ?: customFields["address"]
                ?: ""
            val remoteCity = customFields["monica_city"] ?: customFields["city"] ?: ""
            val remoteState = customFields["monica_state"] ?: customFields["state"] ?: ""
            val remoteZip = customFields["monica_zip_code"]
                ?: customFields["zipCode"]
                ?: ""
            val remoteCountry = customFields["monica_country"] ?: customFields["country"] ?: ""
            val remotePasskeyBindings = customFields["monica_passkey_bindings"].orEmpty()
            val remoteSshKeyData = buildSshKeyDataFromCustomFields(customFields)
            
            return entry.copy(
                title = name,
                website = if (entry.isApiKeyEntry() || takagi.ru.monica.data.model.ApiKeyEntryFields.isApiKey(customFields))
                    parsedUris.website else parsedUris.website.ifBlank { entry.website },
                username = username,
                password = encryptedPassword,
                notes = notes,
                authenticatorKey = storedTotp,
                appPackageName = remoteAppPackage.ifBlank { entry.appPackageName },
                appName = remoteAppName.ifBlank { entry.appName },
                email = remoteEmail.ifBlank { entry.email },
                phone = remotePhone.ifBlank { entry.phone },
                addressLine = remoteAddress.ifBlank { entry.addressLine },
                city = remoteCity.ifBlank { entry.city },
                state = remoteState.ifBlank { entry.state },
                zipCode = remoteZip.ifBlank { entry.zipCode },
                country = remoteCountry.ifBlank { entry.country },
                passkeyBindings = remotePasskeyBindings.ifBlank { entry.passkeyBindings },
                sshKeyData = remoteSshKeyData.ifBlank { entry.sshKeyData },
                loginType = when {
                    takagi.ru.monica.data.model.ApiKeyEntryFields.isApiKey(customFields) -> takagi.ru.monica.data.model.ApiKeyEntryFields.TYPE
                    takagi.ru.monica.data.model.GpgEntryFields.isGpg(customFields) -> "GPG_KEY"
                    isSteamMaFileEntry -> LOGIN_TYPE_STEAM_MAFILE
                    remoteSshKeyData.isNotBlank() -> LOGIN_TYPE_SSH_KEY
                    customFields["monica_login_type"] == "API_TOKEN" -> "API_TOKEN"
                    customFields["monica_login_type"] == takagi.ru.monica.data.model.LOGIN_TYPE_BARCODE -> takagi.ru.monica.data.model.LOGIN_TYPE_BARCODE
                    entry.loginType.equals(LOGIN_TYPE_STEAM_MAFILE, ignoreCase = true) -> "PASSWORD"
                    else -> entry.loginType
                },
                isFavorite = cipher.favorite,
                updatedAt = Date(),
                bitwardenVaultId = vaultId,
                bitwardenFolderId = cipher.folderId,
                bitwardenRevisionDate = cipher.revisionDate,
                bitwardenLocalModified = false
            ).withBitwardenEmojiIcon(BitwardenEmojiIcon.readWire(cipher.fields, symmetricKey))
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Failed to update entry from cipher: ${e.message}")
            return null
        }
    }
    
    /**
     * 创建冲突备份
     */
    private suspend fun createConflictBackup(
        vault: BitwardenVault,
        entry: PasswordEntry,
        serverCipher: CipherApiResponse,
        conflictType: String
    ) {
        BitwardenConflictStore(context).record(entry, serverCipher)
    }
    
    /**
     * 解密文件夹名称
     */
    private fun decryptFolderName(encrypted: String?, key: SymmetricCryptoKey): String {
        if (encrypted.isNullOrBlank()) return "Unnamed Folder"
        return takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.decryptToString(encrypted, key)
    }
    
    /**
     * 解密字符串
     */
    private fun decryptString(encrypted: String?, key: SymmetricCryptoKey): String? {
        if (encrypted.isNullOrBlank()) return null
        return try {
            takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.decryptToString(encrypted, key)
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * 处理待处理的操作队列
     */
    internal data class PendingWrites(
        val completed: Int,
        val failed: Int,
        val attemptedCreates: Set<Long>,
        val attemptedUpdates: Set<Long>,
        val conflictCipherIds: Set<String>,
        val revisionRejectedIds: Set<String>,
    )

    internal suspend fun processPendingOperations(
        vault: BitwardenVault,
        accessToken: String,
        symmetricKey: SymmetricCryptoKey,
        issues: BitwardenSyncIssues.Session? = null
    ): PendingWrites = withContext(Dispatchers.IO) {
        val unconfirmed = pendingOpDao.getUnconfirmedPasswordCreateIds(vault.id)
        val attemptedCreates = unconfirmed.toMutableSet()
        val attemptedUpdates = mutableSetOf<Long>()
        val conflictIds = mutableSetOf<String>()
        val revisionRejectedIds = mutableSetOf<String>()
        var deferredUpdates = 0
        unconfirmed.forEach { issues?.record("password:$it", SyncIssueKind.CIPHER, SyncIssuePhase.CREATE, SyncIssueReason.REJECTED) }
        val pendingOps = pendingOpDao.getRunnableOperationsByVault(vault.id)
        var processed = 0
        if (pendingOps.isNotEmpty()) {
            android.util.Log.i(
                TAG,
                "Processing ${pendingOps.size} pending operations for vault ${vault.id}"
            )
        }
        
        for (op in pendingOps) {
            fun report(reason: SyncIssueReason) = issues?.record(op.bitwardenCipherId ?: "${op.itemType}:${op.entryId ?: op.id}",
                SyncIssueKind.CIPHER, when(op.operationType) {
                    BitwardenPendingOperation.OP_CREATE -> SyncIssuePhase.CREATE
                    BitwardenPendingOperation.OP_DELETE -> SyncIssuePhase.DELETE
                    BitwardenPendingOperation.OP_RESTORE -> SyncIssuePhase.RESTORE
                    else -> SyncIssuePhase.UPDATE
                }, reason)
            try {
                if (op.operationType == BitwardenPendingOperation.OP_DELETE) {
                    android.util.Log.i(
                        TAG,
                        "Process delete op: vault=${vault.id}, itemType=${op.itemType}, entryId=${op.entryId}, cipherId=${op.bitwardenCipherId}"
                    )
                }
                var failureReason = SyncIssueReason.REJECTED
                val success = when (op.operationType) {
                    BitwardenPendingOperation.OP_CREATE -> {
                        if (op.entryId == null || op.itemType != BitwardenPendingOperation.ITEM_TYPE_PASSWORD ||
                            op.targetType != BitwardenPendingOperation.TARGET_CIPHER || !attemptedCreates.add(op.entryId)) {
                            false
                        } else {
                            val result = processCreateOperation(vault, op, accessToken, symmetricKey)
                            failureReason = if (result.authRequired) SyncIssueReason.AUTHENTICATION else result.reason
                            result.success
                        }
                    }
                    BitwardenPendingOperation.OP_UPDATE -> {
                        val entry = op.entryId?.let { passwordEntryDao.getPasswordEntryById(it) }
                        val cipherId = entry?.bitwardenCipherId
                        if (entry == null || entry.bitwardenVaultId != vault.id || cipherId.isNullOrBlank() ||
                            (op.bitwardenCipherId != null && op.bitwardenCipherId != cipherId)) {
                            false
                        } else {
                            attemptedUpdates += entry.id
                            val result = uploadPasswordUpdate(vault, entry, cipherId, accessToken, symmetricKey)
                            if (result.revisionRejected) revisionRejectedIds += cipherId
                            if (result.savedConflict) {
                                conflictIds += cipherId
                                issues?.recordConflict(cipherId, SyncIssuePhase.UPDATE, entry.title)
                                deferredUpdates++
                                continue
                            }
                            result.success
                        }
                    }
                    BitwardenPendingOperation.OP_DELETE -> processDeleteOperation(vault, op, accessToken)
                    BitwardenPendingOperation.OP_RESTORE -> processRestoreOperation(vault, op, accessToken)
                    else -> false
                }
                
                if (success) {
                    pendingOpDao.markCompleted(op.id)
                    processed++
                    if (op.operationType == BitwardenPendingOperation.OP_DELETE) {
                        android.util.Log.i(TAG, "Delete op completed: opId=${op.id}, cipherId=${op.bitwardenCipherId}")
                    }
                } else {
                    report(failureReason)
                    pendingOpDao.updateStatus(op.id, BitwardenPendingOperation.STATUS_FAILED)
                    if (op.operationType == BitwardenPendingOperation.OP_DELETE) {
                        android.util.Log.w(TAG, "Delete op failed: opId=${op.id}, cipherId=${op.bitwardenCipherId}")
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                report(SyncIssueReason.from(e.message))
                android.util.Log.e(TAG, "Failed to process operation ${op.id}: ${e.message}")
                pendingOpDao.updateStatus(
                    id = op.id,
                    status = BitwardenPendingOperation.STATUS_FAILED,
                    lastError = e.message
                )
            }
        }
        
        PendingWrites(processed, pendingOps.size - processed - deferredUpdates + unconfirmed.size,
            attemptedCreates, attemptedUpdates, conflictIds, revisionRejectedIds)
    }
    
    private suspend fun processCreateOperation(
        vault: BitwardenVault,
        op: BitwardenPendingOperation,
        accessToken: String,
        symmetricKey: SymmetricCryptoKey
    ): UploadAttemptResult {
        val entryId = op.entryId ?: return UploadAttemptResult(false)
        val entry = passwordEntryDao.getPasswordEntryById(entryId) ?: return UploadAttemptResult(false)
        if (entry.bitwardenVaultId != vault.id) return UploadAttemptResult(false)
        if (!entry.bitwardenCipherId.isNullOrBlank()) return UploadAttemptResult(true)
        val readback = reconcilePendingPasswordUploadsFromRemote(vault, accessToken, symmetricKey, listOf(entry),
            previouslyOwnedIds = BitwardenTransferredLoginCreate.priorIds(op.payloadJson))
        val current = passwordEntryDao.getPasswordEntryById(entryId) ?: return UploadAttemptResult(false)
        if (current.bitwardenVaultId != vault.id) return UploadAttemptResult(false)
        if (!current.bitwardenCipherId.isNullOrBlank()) return UploadAttemptResult(true)
        if (current !in readback.mayCreate) return UploadAttemptResult(false, reason = readback.reason(entryId))
        return uploadLocalEntry(vault, current, accessToken, symmetricKey)
    }
    
    private suspend fun uploadPasswordUpdate(
        vault: BitwardenVault,
        entry: PasswordEntry,
        cipherId: String,
        accessToken: String,
        symmetricKey: SymmetricCryptoKey
    ): UploadAttemptResult {
        requireActive(vault, symmetricKey)
        val conflict = conflictDao.latestUnresolved(vault.id, cipherId)
        val store = BitwardenConflictStore(context)
        val check = store.beforeUpload(conflict) { store.matchesLocal(it, entry) }
        if (check == BitwardenConflictStore.UploadCheck.WAIT_FOR_CHOICE) {
            return UploadAttemptResult(false, reason = SyncIssueReason.CONFLICT, savedConflict = true)
        }
        return updateRemoteCipher(vault, entry, cipherId, accessToken, symmetricKey,
            refreshConflict = check == BitwardenConflictStore.UploadCheck.REFRESH_SNAPSHOTS)
    }
    
    private suspend fun processDeleteOperation(
        vault: BitwardenVault,
        op: BitwardenPendingOperation,
        accessToken: String
    ): Boolean {
        val cipherId = op.bitwardenCipherId ?: return false
        val payload = org.json.JSONObject(op.payloadJson)
        if (payload.has("transferRevision")) {
            val expected = BitwardenWireTime.parse(payload.getString("transferRevision"))
            val fetched = apiManager.getVaultApi(vault).getCipherSource("Bearer $accessToken", cipherId)
            if (!fetched.isSuccessful) {
                fetched.errorBody()?.close()
                return fetched.code() == 404
            }
            val current = BitwardenCipherDocument.decode(BitwardenCipherDocument.read(fetched.body() ?: return false))
            if (current.id != cipherId) return false
            if (!current.deletedDate.isNullOrBlank()) return true
            if (current.revisionDate?.let(BitwardenWireTime::parse) != expected) return false
        }
        return deleteRemoteCipher(vault, cipherId, accessToken)
    }

    private suspend fun processRestoreOperation(
        vault: BitwardenVault,
        op: BitwardenPendingOperation,
        accessToken: String
    ): Boolean {
        val cipherId = op.bitwardenCipherId ?: return false
        return restoreRemoteCipher(vault, cipherId, accessToken)
    }
    
    // ========== 上传本地条目到 Bitwarden ==========
    
    /**
     * 上传本地创建的条目到 Bitwarden 服务器
     * 用于处理在 Monica 本地创建但标记为 Bitwarden 存储的条目
     */
    suspend fun uploadLocalEntries(
        vault: BitwardenVault,
        accessToken: String,
        symmetricKey: SymmetricCryptoKey,
        issues: BitwardenSyncIssues.Session? = null,
        alreadyAttemptedCreates: Set<Long> = emptySet(),
    ): UploadResult = withContext(Dispatchers.IO) {
        android.util.Log.i(TAG, "Checking for local entries to upload for vault ${vault.id}")

        val repairedCount = passwordEntryDao.markHistoricalPendingBitwardenUploads(vault.id)
        if (repairedCount > 0) {
            val line = "$TAG repairHistoricalPendingUploads: vaultId=${vault.id}, repaired=$repairedCount"
            android.util.Log.i(TAG, line)
            BitwardenDiagLogger.append(line)
        }
        
        val entriesToUpload = passwordEntryDao.getLocalEntriesPendingUpload(vault.id)
            .filterNot { it.id in alreadyAttemptedCreates }
        val unconfirmed = if (entriesToUpload.isEmpty()) emptySet() else pendingOpDao.getUnconfirmedPasswordCreateIds(vault.id).toSet()
        val readback = reconcilePendingPasswordUploadsFromRemote(vault, accessToken, symmetricKey,
            entriesToUpload.filterNot { it.id in unconfirmed })

        var uploaded = 0
        var failed = 0
        var authRequiredFailures = 0

        if (entriesToUpload.isNotEmpty()) {
            android.util.Log.i(TAG, "Found ${entriesToUpload.size} password entries to upload")
        }

        for (entry in entriesToUpload) {
            val current = passwordEntryDao.getPasswordEntryById(entry.id) ?: continue
            if (current.bitwardenVaultId != vault.id || !current.bitwardenCipherId.isNullOrBlank()) continue
            if (current != entry || entry !in readback.mayCreate) {
                // A missing/ambiguous readback cannot authorize another possibly duplicate POST.
                failed++
                issues?.record("password:${entry.id}", SyncIssueKind.CIPHER, SyncIssuePhase.CREATE,
                    readback.reason(entry.id), entry.title)
                continue
            }
            try {
                val result = uploadLocalEntry(vault, entry, accessToken, symmetricKey)
                if (result.success) {
                    uploaded++
                } else {
                    failed++
                    issues?.record(entry.bitwardenCipherId ?: "password:${entry.id}", SyncIssueKind.CIPHER,
                        SyncIssuePhase.CREATE, if (result.authRequired) SyncIssueReason.AUTHENTICATION else result.reason, entry.title)
                    if (result.authRequired) {
                        authRequiredFailures++
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Failed to upload entry ${entry.id}: ${e.message}")
                if (e is kotlinx.coroutines.CancellationException) throw e
                failed++
                issues?.record(entry.bitwardenCipherId ?: "password:${entry.id}", SyncIssueKind.CIPHER,
                    SyncIssuePhase.CREATE, SyncIssueReason.from(e.javaClass.simpleName + " " + e.message), entry.title)
                if (isMdkUnavailableException(e)) {
                    authRequiredFailures++
                }
            }
        }
        
        // 同步上传 SecureItems
        val secureResult = cipherUploadProcessor.uploadPendingSecureItems(vault, accessToken, symmetricKey, issues)
        uploaded += secureResult.uploaded
        failed += secureResult.failed

        // 同步上传 Passkeys（仅新增）
        val passkeyResult = cipherUploadProcessor.uploadPendingPasskeys(vault, accessToken, symmetricKey, issues)
        uploaded += passkeyResult.uploaded
        failed += passkeyResult.failed

        android.util.Log.i(
            TAG,
            "Upload complete: $uploaded uploaded, $failed failed (password + secure items + passkeys)"
        )
        UploadResult.Success(
            uploaded = uploaded,
            failed = failed,
            authRequiredFailures = authRequiredFailures,
            awaitingCreates = secureResult.awaitingCreates
        )
    }

    /**
     * 上传本地已修改的 Bitwarden 条目（已有 cipherId）
     * 用于处理在 Monica 中编辑过的 Bitwarden 密码条目
     */
    suspend fun uploadModifiedEntries(
        vault: BitwardenVault,
        accessToken: String,
        symmetricKey: SymmetricCryptoKey,
        issues: BitwardenSyncIssues.Session? = null,
        alreadyAttemptedUpdates: Set<Long> = emptySet(),
    ): UploadResult = withContext(Dispatchers.IO) {
        android.util.Log.i(TAG, "Checking for modified entries to upload for vault ${vault.id}")

        val modifiedEntries = passwordEntryDao
            .getEntriesWithPendingBitwardenSync(vault.id)
            .filter { !it.bitwardenCipherId.isNullOrBlank() && it.id !in alreadyAttemptedUpdates }

        var uploaded = 0
        var failed = 0
        var authRequiredFailures = 0
        val conflictIds = mutableSetOf<String>()
        val revisionRejectedIds = mutableSetOf<String>()

        if (modifiedEntries.isNotEmpty()) {
            android.util.Log.i(TAG, "Found ${modifiedEntries.size} modified password entries to upload")
        }

        for (entry in modifiedEntries) {
            try {
                val cipherId = entry.bitwardenCipherId
                if (cipherId.isNullOrBlank()) {
                    failed++
                    continue
                }
                val result = uploadPasswordUpdate(vault, entry, cipherId, accessToken, symmetricKey)
                if (result.success) {
                    uploaded++
                } else if (result.savedConflict) {
                    conflictIds += cipherId
                    issues?.recordConflict(cipherId, SyncIssuePhase.UPDATE, entry.title)
                } else {
                    if (result.revisionRejected) revisionRejectedIds += cipherId
                    failed++
                    issues?.record(entry.bitwardenCipherId ?: "password:${entry.id}", SyncIssueKind.CIPHER,
                        SyncIssuePhase.UPDATE, if (result.authRequired) SyncIssueReason.AUTHENTICATION else result.reason, entry.title)
                    if (result.authRequired) {
                        authRequiredFailures++
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Failed to upload modified entry ${entry.id}: ${e.message}")
                if (e is kotlinx.coroutines.CancellationException) throw e
                failed++
                issues?.record(entry.bitwardenCipherId ?: "password:${entry.id}", SyncIssueKind.CIPHER,
                    SyncIssuePhase.UPDATE, SyncIssueReason.from(e.javaClass.simpleName + " " + e.message), entry.title)
                if (isMdkUnavailableException(e)) {
                    authRequiredFailures++
                }
            }
        }

        // 同步上传已修改的 SecureItems
        val secureResult = cipherUploadProcessor.uploadModifiedSecureItems(vault, accessToken, symmetricKey, issues)
        uploaded += secureResult.uploaded
        failed += secureResult.failed
        conflictIds += secureResult.conflictCipherIds
        revisionRejectedIds += secureResult.revisionRejectedIds

        // 同步更新已存在的 Passkeys（修复历史 counter / userHandle 兼容）
        val passkeyResult = cipherUploadProcessor.uploadModifiedPasskeys(vault, accessToken, symmetricKey, issues)
        uploaded += passkeyResult.uploaded
        failed += passkeyResult.failed

        failed += takagi.ru.monica.credentialexchange.BitwardenImportAttachmentQueue(context)
            .flush(vault, accessToken, symmetricKey, apiManager, issues)
        android.util.Log.i(TAG, "Modified upload complete: $uploaded uploaded, $failed failed, ${conflictIds.size} conflicts")
        UploadResult.Success(
            uploaded = uploaded,
            failed = failed,
            authRequiredFailures = authRequiredFailures,
            conflictCipherIds = conflictIds,
            revisionRejectedIds = revisionRejectedIds,
        )
    }
    
    /**
     * 上传单个本地条目到 Bitwarden
     */
    private suspend fun uploadLocalEntry(
        vault: BitwardenVault,
        entry: PasswordEntry,
        accessToken: String,
        symmetricKey: SymmetricCryptoKey
    ): UploadAttemptResult {
        val latestEntry = passwordEntryDao.getPasswordEntryById(entry.id) ?: return UploadAttemptResult(false)
        if (latestEntry.bitwardenVaultId != vault.id) return UploadAttemptResult(false)
        if (!latestEntry.bitwardenCipherId.isNullOrBlank()) {
            android.util.Log.i(
                TAG,
                "Skip uploadLocalEntry for ${entry.id}: entry already bound to cipher ${latestEntry.bitwardenCipherId}"
            )
            return UploadAttemptResult(success = true)
        }

        if (latestEntry != entry) return UploadAttemptResult(false)

        // 构建加密的 Cipher 请求
        val initialRequest = BitwardenCipherUploadProtocol.create(
            passwordEntryToCipherRequest(latestEntry, symmetricKey),
            BitwardenCipherUploadProtocol.userId(vault, apiManager.getVaultApi(vault), accessToken), symmetricKey
        )
        val historyPlan = if (initialRequest.type == 1 && !latestEntry.loginType.equals("ssh_key", true))
            passwordHistoryStore.prepareCreate(latestEntry, initialRequest, symmetricKey) else null
        val createRequest = historyPlan?.request ?: initialRequest
        val wire = BitwardenSealedCipher.create(createRequest, symmetricKey)
        val requestPayload = wire.toString()

        try {
            val vaultApi = apiManager.getVaultApi(vault)
            requireActive(vault, symmetricKey)
            if (historyPlan != null && !passwordHistoryStore.isCurrent(historyPlan)) return UploadAttemptResult(false)
            val receipt = if (createRequest.type == 5) receipts.begin(vault, entry.id,
                BitwardenPendingOperation.ITEM_TYPE_PASSWORD, wire) {
                !latestEntry.isDeleted && passwordEntryDao.getPasswordEntryById(latestEntry.id) == latestEntry
            } else null
            val response = receipts.send(receipt) { vaultApi.createCipherSource("Bearer $accessToken", wire) }

            if (!response.isSuccessful) {
                receipt?.let { receipts.rejected(it, response.code()) }
                val errorPayload = runCatching { response.errorBody()?.string() }.getOrNull()
                captureRawExchange(
                    vaultId = vault.id,
                    operation = "upload_password_create",
                    method = "POST",
                    endpoint = "/ciphers",
                    requestBody = requestPayload,
                    responseCode = response.code(),
                    responseBody = errorPayload,
                    success = false,
                    error = "create cipher failed: ${response.code()} ${response.message()}"
                )
                appendPasswordUploadFailureLog(
                    vaultId = vault.id,
                    operation = "create",
                    entry = latestEntry,
                    cipherId = null,
                    responseCode = response.code(),
                    errorPayload = errorPayload,
                    throwable = null
                )
                android.util.Log.e(TAG, "Create cipher failed: ${response.code()} ${response.message()}")
                return UploadAttemptResult(success = false, reason = SyncIssueReason.from(response.code().toString()))
            }

            val createdCipher = response.body()?.let { BitwardenCipherDocument.decode(BitwardenCipherDocument.read(it)) }
            if (createdCipher == null) {
                captureRawExchange(
                    vaultId = vault.id,
                    operation = "upload_password_create",
                    method = "POST",
                    endpoint = "/ciphers",
                    requestBody = requestPayload,
                    responseCode = response.code(),
                    responseBody = null,
                    success = false,
                    error = "create cipher returned empty body"
                )
                appendPasswordUploadFailureLog(
                    vaultId = vault.id,
                    operation = "create",
                    entry = latestEntry,
                    cipherId = null,
                    responseCode = response.code(),
                    errorPayload = "empty-body",
                    throwable = null
                )
                return UploadAttemptResult(success = false)
            }

            require(createdCipher.id.isNotBlank() && createdCipher.type == createRequest.type && createdCipher.revisionDate.isNotBlank()) {
                "Unexpected cipher creation acknowledgment"
            }
            val confirmed = BitwardenCipherDocument.confirmsCreate(wire, requireNotNull(createdCipher.sourceDocument))
            // A byte-identical sealed echo confirms the complete history. The temporary history projection
            // remains encrypted under the same key used by prepareCreate; never store it as the server source.
            val sealed = BitwardenSealedCipher.isSealedData(wire["data"])
            val historyConfirmed = if (sealed) confirmed else
                BitwardenCipherDocument.confirmsCreatedHistory(createRequest.passwordHistory, createdCipher.passwordHistory)
            // A partial or normalized-away payload can acknowledge the server ID, but cannot
            // authorize a projection-based transfer. A later accepted pull can establish it.
            val confirmsSource = createdCipher.deletedDate == null && createdCipher.edit != false &&
                createdCipher.viewPassword != false && createdCipher.organizationId.isNullOrBlank() &&
                BitwardenCipherDocument.canProject(createdCipher) &&
                confirmed
            captureRawExchange(
                vaultId = vault.id,
                operation = "upload_password_create",
                method = "POST",
                endpoint = "/ciphers",
                requestBody = requestPayload,
                responseCode = response.code(),
                responseBody = runCatching { json.encodeToString(createdCipher) }.getOrNull(),
                success = true
            )

            // 更新本地条目，添加服务器返回的 cipherId 和 revisionDate
            database.withTransaction {
                requireActive(vault, symmetricKey)
                if (historyPlan != null) check(passwordHistoryStore.isSessionCurrent(historyPlan.session)) { "History session changed" }
                val current = passwordEntryDao.getPasswordEntryById(latestEntry.id)
                if (current != null && !current.isDeleted && current.bitwardenVaultId == vault.id && current.bitwardenCipherId == null) {
                    val unchanged = historyConfirmed && current == latestEntry && (historyPlan == null || passwordHistoryStore.isCurrent(historyPlan))
                    passwordEntryDao.update(current.copy(
                        bitwardenCipherId = createdCipher.id,
                        bitwardenCipherType = createdCipher.type,
                        bitwardenRevisionDate = createdCipher.revisionDate,
                        bitwardenLocalModified = !unchanged
                    ))
                    if (historyPlan != null) {
                        if (historyConfirmed) passwordHistoryStore.acknowledgeCreate(historyPlan,
                            if (sealed) createdCipher.copy(passwordHistory = createRequest.passwordHistory) else createdCipher,
                            symmetricKey, unchanged)
                        else passwordHistoryStore.retainUnconfirmedCreate(historyPlan, createdCipher)
                    }
                    receipt?.let { receipts.finish(it) }
                    if (unchanged && confirmsSource) {
                        cipherSourceStore.accept(vault.copy(userId = requireNotNull(createRequest.encryptedFor)), createdCipher, createdCipher.revisionDate)
                        requireActive(vault, symmetricKey)
                    }
                }
            }
            check(historyConfirmed) { "Cipher creation acknowledgment did not retain uploaded history; local history retained" }
            passwordCustomFieldSyncState.markInitialized(vault.id, createdCipher.id)

            android.util.Log.d(TAG, "Successfully uploaded entry ${entry.id} as cipher ${createdCipher.id}")
            return UploadAttemptResult(success = true)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            captureRawExchange(
                vaultId = vault.id,
                operation = "upload_password_create",
                method = "POST",
                endpoint = "/ciphers",
                requestBody = requestPayload,
                responseCode = null,
                responseBody = null,
                success = false,
                error = e.message ?: "unknown"
            )
            appendPasswordUploadFailureLog(
                vaultId = vault.id,
                operation = "create",
                entry = latestEntry,
                cipherId = null,
                responseCode = null,
                errorPayload = null,
                throwable = e
            )
            android.util.Log.e(TAG, "Upload entry failed: ${e.message}", e)
            return UploadAttemptResult(
                success = false,
                authRequired = isMdkUnavailableException(e), reason = SyncIssueReason.from(e.javaClass.simpleName + " " + e.message)
            )
        }
    }
    
    /**
     * 更新远程 Cipher
     */
    private suspend fun updateRemoteCipher(
        vault: BitwardenVault,
        entry: PasswordEntry,
        cipherId: String,
        accessToken: String,
        symmetricKey: SymmetricCryptoKey,
        refreshConflict: Boolean,
    ): UploadAttemptResult = BitwardenConflictResolution.mutex(vault.id, cipherId).withLock {
        try {
            val api = apiManager.getVaultApi(vault)
            requireActive(vault, symmetricKey)
            val response = api.getCipherSource("Bearer $accessToken", cipherId)
            if (!response.isSuccessful) return@withLock UploadAttemptResult(success = false, reason = SyncIssueReason.from(response.code().toString()))
            val baseline = response.body()?.let { BitwardenCipherDocument.decode(BitwardenCipherDocument.read(it)) }
                ?: return@withLock UploadAttemptResult(success = false)
            requireActive(vault, symmetricKey)
            check(baseline.id == cipherId && entry.bitwardenVaultId == vault.id && entry.bitwardenCipherId == cipherId)
            if (refreshConflict || baseline.deletedDate != null || !BitwardenCipherRevisionGuard.matches(entry.bitwardenRevisionDate, baseline.revisionDate)) {
                BitwardenConflictStore(context).record(entry, baseline)
                return@withLock UploadAttemptResult(success = false, reason = SyncIssueReason.CONFLICT, savedConflict = true)
            }
            BitwardenCipherOwnership.requireWritable(baseline, cipherId)
            val key = BitwardenCipherKeyResolver.resolveRemoteCipherKey(api, accessToken, baseline, symmetricKey)
            try {
                updateRemoteCipherWithKey(vault, entry, cipherId, accessToken, key, BitwardenCipherDocument.project(baseline, key), symmetricKey)
            } finally { key.clear() }
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            android.util.Log.w(TAG, "Cipher update deferred: ${if (error is BitwardenCipherFieldException) error.message else error.javaClass.simpleName}")
            UploadAttemptResult(success = false, authRequired = isMdkUnavailableException(error), reason = SyncIssueReason.from(error.javaClass.simpleName + " " + error.message))
        }
    }

    /** The repository holds the vault and cipher locks and has checked the reviewed server document. */
    internal suspend fun uploadConflictChoice(
        vault: BitwardenVault, accessToken: String, sessionKey: SymmetricCryptoKey,
        remote: CipherApiResponse, effectiveKey: SymmetricCryptoKey, resolution: BitwardenConflictResolution,
        passwordConflict: Boolean,
    ): SyncIssueReason? {
        BitwardenCipherOwnership.requireWritable(remote, remote.id)
        val baseline = BitwardenCipherDocument.project(remote, effectiveKey)
        resolution.checkBeforeWrite()
        return if (passwordConflict) {
            val result = updateRemoteCipherWithKey(vault, requireNotNull(resolution.password()), remote.id, accessToken,
                effectiveKey, baseline, sessionKey, resolution)
            when {
                result.success -> null
                result.authRequired -> SyncIssueReason.AUTHENTICATION
                else -> result.reason
            }
        } else {
            when (val result = cipherUploadProcessor.updateSecureItemWithKey(vault, requireNotNull(resolution.secure()), remote.id,
                accessToken, effectiveKey, sessionKey, baseline, resolution)) {
                is UploadItemResult.Success -> null
                is UploadItemResult.Error -> SyncIssueReason.from(result.message)
            }
        }
    }

    private suspend fun updateRemoteCipherWithKey(
        vault: BitwardenVault, entry: PasswordEntry, cipherId: String, accessToken: String,
        symmetricKey: SymmetricCryptoKey, baselineCipher: CipherApiResponse, sessionKey: SymmetricCryptoKey,
        resolution: BitwardenConflictResolution? = null,
    ): UploadAttemptResult {
        // Check before merging fields or preparing history, which can mutate local snapshots.
        BitwardenCustomFieldRecovery.requireReadableForUpdate(baselineCipher.fields, symmetricKey)
        BitwardenCipherFieldValidator.validate(baselineCipher, symmetricKey)
        val vaultApi = apiManager.getVaultApi(vault)
        val customFieldsInitialized = passwordCustomFieldSyncState.isInitialized(vault.id, cipherId)
        val mergedFields = baselineCipher?.let { baseline ->
            mergeCipherFieldsPreservingUnknown(
                entry = entry,
                remoteFields = baseline.fields,
                symmetricKey = symmetricKey,
                initialized = customFieldsInitialized
            )
        }

        // 上传请求已经通过 profile 解析出 accountId；本地 accept 必须用同一个值，
        // 否则 vault.userId 为空时会在服务器接受 PUT 之后抛 Missing source account identity。
        val accountId = BitwardenCipherUploadProtocol.userId(vault, vaultApi, accessToken)
        val updateRequest = BitwardenCipherOwnership.preserve(passwordEntryToCipherUpdateRequest(
            entry = entry,
            symmetricKey = symmetricKey,
            mergedFields = mergedFields
        ), baselineCipher).let {
            BitwardenCipherUploadProtocol.update(it, accountId, symmetricKey, baselineCipher.login)
        }
        val historyPlan = if (entry.bitwardenCipherType == 1 && !entry.loginType.equals("ssh_key", true))
            passwordHistoryStore.prepare(entry, baselineCipher, updateRequest, symmetricKey, resolution = resolution) else null
        val historyRequest = historyPlan?.prepared?.request ?: BitwardenPasswordHistory.prepare(
            updateRequest, baselineCipher, symmetricKey).request
        val archiveMeta = database.passwordArchiveSyncMetaDao().getByEntryId(entry.id)
        val archivePending = archiveMeta?.providerType == takagi.ru.monica.data.PasswordArchiveSyncMeta.PROVIDER_BITWARDEN_NATIVE &&
            archiveMeta.syncStatus != takagi.ru.monica.data.PasswordArchiveSyncMeta.STATUS_SYNCED
        val archiveIntent = if (archivePending || resolution != null) kotlinx.serialization.json.JsonPrimitive(toBitwardenArchivedDate(entry)) else null
        val document = BitwardenCipherDocument.update(
            requireNotNull(baselineCipher.sourceDocument) { "Complete cipher source unavailable" }, historyRequest, symmetricKey, archiveIntent,
            historyIntent = historyRequest.passwordHistory, passwordRevisionDateIntent = historyRequest.login?.passwordRevisionDate)
        val requestPayload = document.toString()

        try {
            if (passwordEntryDao.getPasswordEntryById(entry.id) != entry ||
                historyPlan != null && !passwordHistoryStore.isCurrent(historyPlan)) {
                return UploadAttemptResult(success = false)
            }
            if (archivePending && database.passwordArchiveSyncMetaDao().getByEntryId(entry.id) != archiveMeta) {
                return UploadAttemptResult(success = false)
            }
            resolution?.checkBeforeWrite()
            requireActive(vault, sessionKey)
            val response = vaultApi.updateCipherSource(
                authorization = "Bearer $accessToken",
                cipherId = cipherId,
                cipher = document
            )

            if (!response.isSuccessful) {
                val errorPayload = runCatching { response.errorBody()?.string() }.getOrNull()
                captureRawExchange(
                    vaultId = vault.id,
                    operation = "upload_password_update",
                    method = "PUT",
                    endpoint = "/ciphers/$cipherId",
                    requestBody = requestPayload,
                    responseCode = response.code(),
                    responseBody = errorPayload,
                    success = false,
                    error = "update cipher failed: ${response.code()}"
                )
                appendPasswordUploadFailureLog(
                    vaultId = vault.id,
                    operation = "update",
                    entry = entry,
                    cipherId = cipherId,
                    responseCode = response.code(),
                    errorPayload = errorPayload,
                    throwable = null
                )
                android.util.Log.e(TAG, "Update cipher failed: ${response.code()}")
                val rejected = resolution == null && response.code() in listOf(400, 409, 412)
                val saved = rejected && BitwardenConflictResolution.recordRejectedUpdate(vaultApi, accessToken, baselineCipher) { latest ->
                    database.withTransaction {
                        requireActive(vault, sessionKey)
                        val current = requireNotNull(passwordEntryDao.getPasswordEntryById(entry.id))
                        check(current.bitwardenVaultId == vault.id && current.bitwardenCipherId == cipherId && current.bitwardenLocalModified)
                        BitwardenConflictStore(context).record(current, latest)
                        requireActive(vault, sessionKey)
                    }
                }
                return UploadAttemptResult(success = false, reason = SyncIssueReason.from(response.code().toString()),
                    savedConflict = saved, revisionRejected = rejected && !saved)
            }

            val updatedCipher = response.body()?.let { BitwardenCipherDocument.decode(BitwardenCipherDocument.read(it)) }
            require(updatedCipher == null || (updatedCipher.id == cipherId && updatedCipher.revisionDate.isNotBlank())) {
                "Unexpected cipher acknowledgment"
            }
            if (updatedCipher == null) {
                captureRawExchange(
                    vaultId = vault.id,
                    operation = "upload_password_update",
                    method = "PUT",
                    endpoint = "/ciphers/$cipherId",
                    requestBody = requestPayload,
                    responseCode = response.code(),
                    responseBody = null,
                    success = false,
                    error = "update cipher returned empty body"
                )
                appendPasswordUploadFailureLog(
                    vaultId = vault.id,
                    operation = "update",
                    entry = entry,
                    cipherId = cipherId,
                    responseCode = response.code(),
                    errorPayload = "empty-body",
                    throwable = null
                )
                return UploadAttemptResult(success = false)
            }

            require(BitwardenCipherDocument.confirms(document, requireNotNull(updatedCipher.sourceDocument))) {
                "Cipher acknowledgment did not retain uploaded content"
            }
            if (resolution != null) check(updatedCipher.deletedDate == null &&
                !BitwardenCipherRevisionGuard.matches(resolution.serverRevision, updatedCipher.revisionDate))

            captureRawExchange(
                vaultId = vault.id,
                operation = "upload_password_update",
                method = "PUT",
                endpoint = "/ciphers/$cipherId",
                requestBody = requestPayload,
                responseCode = response.code(),
                responseBody = runCatching { json.encodeToString(updatedCipher) }.getOrNull(),
                success = true
            )

            database.withTransaction {
                requireActive(vault, sessionKey)
                resolution?.checkBeforeWrite()
                val latest = passwordEntryDao.getPasswordEntryById(entry.id)
                val historyUnchanged = historyPlan == null || passwordHistoryStore.isCurrent(historyPlan)
                if (resolution != null) check(latest == entry && historyUnchanged &&
                    database.passwordArchiveSyncMetaDao().getByEntryId(entry.id) == archiveMeta)
                if (historyPlan != null) passwordHistoryStore.acknowledge(historyPlan,
                    BitwardenCipherDocument.project(updatedCipher, symmetricKey), symmetricKey)
                if (latest == entry && historyUnchanged) {
                    passwordEntryDao.update(entry.copy(
                        bitwardenRevisionDate = updatedCipher.revisionDate,
                        bitwardenLocalModified = false
                    ))
                    if (archivePending && database.passwordArchiveSyncMetaDao().getByEntryId(entry.id) == archiveMeta) {
                        database.passwordArchiveSyncMetaDao().upsert(requireNotNull(archiveMeta).copy(
                            syncStatus = takagi.ru.monica.data.PasswordArchiveSyncMeta.STATUS_SYNCED, lastError = null))
                    }
                } else if (latest != null && latest.bitwardenVaultId == vault.id &&
                    latest.bitwardenCipherId == cipherId && latest.bitwardenRevisionDate == entry.bitwardenRevisionDate) {
                    // A newer local edit is based on the upload just acknowledged. Keep it pending.
                    passwordEntryDao.update(latest.copy(bitwardenRevisionDate = updatedCipher.revisionDate, bitwardenLocalModified = true))
                }
                cipherSourceStore.accept(vault.copy(userId = accountId), updatedCipher, passwordEntryDao.getPasswordEntryById(entry.id)?.bitwardenRevisionDate)
                resolution?.complete(keepLocal = true)
            }
            passwordCustomFieldSyncState.markInitialized(vault.id, cipherId)

            return UploadAttemptResult(success = true)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            captureRawExchange(
                vaultId = vault.id,
                operation = "upload_password_update",
                method = "PUT",
                endpoint = "/ciphers/$cipherId",
                requestBody = requestPayload,
                responseCode = null,
                responseBody = null,
                success = false,
                error = e.message ?: "unknown"
            )
            appendPasswordUploadFailureLog(
                vaultId = vault.id,
                operation = "update",
                entry = entry,
                cipherId = cipherId,
                responseCode = null,
                errorPayload = null,
                throwable = e
            )
            android.util.Log.e(TAG, "Update remote cipher failed: ${e.message}", e)
            return UploadAttemptResult(
                success = false,
                authRequired = isMdkUnavailableException(e), reason = SyncIssueReason.from(e.javaClass.simpleName + " " + e.message)
            )
        }
    }

    private data class UploadAttemptResult(
        val success: Boolean,
        val authRequired: Boolean = false,
        val reason: SyncIssueReason = SyncIssueReason.REJECTED,
        val savedConflict: Boolean = false,
        val revisionRejected: Boolean = false,
    )

    private fun isMdkUnavailableException(error: Throwable?): Boolean {
        var current = error
        while (current != null) {
            val message = current.message?.lowercase().orEmpty()
            if (message.contains("mdk not available")) {
                return true
            }
            current = current.cause
        }
        return false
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

    private fun buildSyncFullRawSummary(response: SyncResponse): String {
        return json.encodeToString(
            SyncFullRawSummary(
                profileIdDigest = response.profile.id.takeIf { it.isNotBlank() }?.let { shortSha(it) },
                emailDigest = response.profile.email.takeIf { it.isNotBlank() }?.let { shortSha(it.lowercase()) },
                premium = response.profile.hasPremium,
                folderCount = response.folders.size,
                cipherCount = response.ciphers.size,
                activeCipherCount = response.ciphers.count { it.deletedDate == null },
                collectionCount = response.collections?.size ?: 0,
                policyCount = response.policies?.size ?: 0,
                sendCount = response.sends?.size ?: 0
            )
        )
    }
    
    /**
     * 删除远程 Cipher
     */
    private suspend fun deleteRemoteCipher(
        vault: BitwardenVault,
        cipherId: String,
        accessToken: String
    ): Boolean {
        try {
            val vaultApi = apiManager.getVaultApi(vault)
            val response = vaultApi.deleteCipher(
                authorization = "Bearer $accessToken",
                cipherId = cipherId
            )
             
            return response.isSuccessful || response.code() == 404
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Delete remote cipher failed: ${e.message}", e)
            return false
        }
    }

    private suspend fun restoreRemoteCipher(
        vault: BitwardenVault,
        cipherId: String,
        accessToken: String
    ): Boolean {
        try {
            val vaultApi = apiManager.getVaultApi(vault)
            val response = vaultApi.restoreCipher(
                authorization = "Bearer $accessToken",
                cipherId = cipherId
            )

            return response.isSuccessful || response.code() == 400 || response.code() == 404
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Restore remote cipher failed: ${e.message}", e)
            return false
        }
    }
    
    /**
     * 将 PasswordEntry 转换为加密的 CipherCreateRequest
     *
     * 新 SSH 密钥创建原生 Type 5；已有 Type 1 兼容条目在更新时保持原类型。
     */
    private suspend fun passwordEntryToCipherRequest(
        entry: PasswordEntry,
        symmetricKey: SymmetricCryptoKey
    ): CipherCreateRequest {
        val crypto = takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
        if (entry.loginType.equals(LOGIN_TYPE_SSH_KEY, ignoreCase = true)) {
            return takagi.ru.monica.bitwarden.mapper.BitwardenSshKeyMapper.create(
                entry = entry,
                key = symmetricKey,
                fields = buildEncryptedPasswordCustomFields(entry, symmetricKey),
                archivedDate = toBitwardenArchivedDate(entry)
            )
        }

        val plainPassword = resolvePlainPasswordForBitwardenUpload(entry.password, entry.id)
        
        // 加密各个字段
        val encryptedName = crypto.encryptString(entry.title, symmetricKey)
        val encryptedNotes = if (entry.notes.isNotBlank()) {
            crypto.encryptString(entry.notes, symmetricKey)
        } else null
        
        // 构建 Login 数据
        val loginData = CipherLoginApiData(
            username = if (entry.username.isNotBlank()) {
                crypto.encryptString(entry.username, symmetricKey)
            } else null,
            password = if (plainPassword.isNotBlank()) {
                crypto.encryptString(plainPassword, symmetricKey)
            } else null,
            passwordRevisionDate = if (plainPassword.isNotBlank()) {
                java.time.Instant.ofEpochMilli(System.currentTimeMillis()).toString()
            } else null,
            totp = if (entry.authenticatorKey.isNotBlank()) {
                crypto.encryptString(resolveBitwardenTotpPayload(entry), symmetricKey)
            } else null,
            uris = buildEncryptedLoginUris(entry, symmetricKey) ?: emptyList(),
            fido2Credentials = emptyList()
        )
        
        return CipherCreateRequest(
            type = 1, // Login type
            folderId = entry.bitwardenFolderId,
            name = encryptedName,
            notes = encryptedNotes,
            login = loginData,
            fields = buildEncryptedPasswordCustomFields(entry, symmetricKey),
            favorite = entry.isFavorite,
            archivedDate = toBitwardenArchivedDate(entry)
        )
    }
    
    /**
     * 将 PasswordEntry 转换为加密的 CipherUpdateRequest
     */
    private suspend fun passwordEntryToCipherUpdateRequest(
        entry: PasswordEntry,
        symmetricKey: SymmetricCryptoKey,
        mergedFields: List<CipherFieldApiData>? = null
    ): CipherUpdateRequest {
        val crypto = takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
        if (entry.loginType.equals(LOGIN_TYPE_SSH_KEY, ignoreCase = true)) {
            return takagi.ru.monica.bitwarden.mapper.BitwardenSshKeyMapper.update(
                entry = entry,
                key = symmetricKey,
                fields = mergedFields ?: buildEncryptedPasswordCustomFields(entry, symmetricKey),
                archivedDate = toBitwardenArchivedDate(entry)
            )
        }

        val plainPassword = resolvePlainPasswordForBitwardenUpload(entry.password, entry.id)
        
        val encryptedName = crypto.encryptString(entry.title, symmetricKey)
        val encryptedNotes = if (entry.notes.isNotBlank()) {
            crypto.encryptString(entry.notes, symmetricKey)
        } else null
        
        val loginData = CipherLoginApiData(
            username = if (entry.username.isNotBlank()) {
                crypto.encryptString(entry.username, symmetricKey)
            } else null,
            password = if (plainPassword.isNotBlank()) {
                crypto.encryptString(plainPassword, symmetricKey)
            } else null,
            passwordRevisionDate = if (plainPassword.isNotBlank()) {
                java.time.Instant.now().toString()
            } else null,
            totp = if (entry.authenticatorKey.isNotBlank()) {
                crypto.encryptString(resolveBitwardenTotpPayload(entry), symmetricKey)
            } else null,
            uris = buildEncryptedLoginUris(entry, symmetricKey) ?: emptyList(),
            fido2Credentials = emptyList()
        )
        
        return CipherUpdateRequest(
            type = 1,
            folderId = entry.bitwardenFolderId,
            name = encryptedName,
            notes = encryptedNotes,
            login = loginData,
            fields = mergedFields ?: buildEncryptedPasswordCustomFields(entry, symmetricKey),
            favorite = entry.isFavorite,
            archivedDate = toBitwardenArchivedDate(entry)
        )
    }

    private fun readPlainAuthenticatorKey(entry: PasswordEntry): String =
        resolvePlainStoredSensitiveValueForBitwardenUpload(
            storedValue = entry.authenticatorKey,
            entryId = entry.id,
            fieldName = "authenticatorKey"
        )

    private fun resolveBitwardenTotpPayload(entry: PasswordEntry, plainAuthenticatorKey: String = readPlainAuthenticatorKey(entry)): String {
        return TotpDataResolver.fromAuthenticatorKey(
            rawKey = plainAuthenticatorKey,
            fallbackIssuer = entry.website,
            fallbackAccountName = entry.username
        )?.let { resolved ->
            TotpDataResolver.toBitwardenPayload(entry.title, resolved)
        } ?: plainAuthenticatorKey
    }

    private fun toBitwardenArchivedDate(entry: PasswordEntry): String? {
        if (!entry.isArchived) return null
        val archiveDate = entry.archivedAt ?: entry.updatedAt
        return runCatching {
            Instant.ofEpochMilli(archiveDate.time).toString()
        }.getOrNull()
    }

    private fun parseRevisionMillis(revisionDate: String?): Long? {
        if (revisionDate.isNullOrBlank()) return null
        return runCatching { BitwardenWireTime.parse(revisionDate).toEpochMilli() }.getOrNull()
    }

    private suspend fun mergeCipherFieldsPreservingUnknown(
        entry: PasswordEntry,
        remoteFields: List<CipherFieldApiData>?,
        symmetricKey: SymmetricCryptoKey,
        initialized: Boolean
    ): List<CipherFieldApiData>? {
        val remoteApiFields = remoteFields.orEmpty()
        val remotePlainFields = remoteApiFields.map { field ->
            BitwardenPlainCustomField(
                name = decryptOrPlain(field.name, symmetricKey)?.let { if (field.type == BitwardenEmojiIcon.BOOLEAN_TYPE) it else it.trim() },
                value = decryptOrPlain(field.value, symmetricKey),
                type = field.type,
                linkedId = field.linkedId
            )
        }
        BitwardenEmojiIcon.read(remotePlainFields) // Reject ambiguous marker sets before mutating either side.
        val localUserFields = loadPasswordCustomFields(entry.id)
        val outgoingUserFields = if (initialized) {
            localUserFields
        } else {
            BitwardenPasswordCustomFieldAdapter.mergeIncoming(
                local = localUserFields,
                remote = BitwardenPasswordCustomFieldAdapter.extractUserFields(remotePlainFields),
                sameRevision = true
            ).fields
        }
        if (outgoingUserFields != localUserFields) {
            replacePasswordCustomFields(entry.id, outgoingUserFields)
        }

        val localFields = buildEncryptedPasswordCustomFields(
            entry = entry,
            symmetricKey = symmetricKey,
            userFieldsOverride = outgoingUserFields
        ).orEmpty()
        val localSystemFieldNames = buildPasswordSystemFields(entry)
            .filterNot { it.type == BitwardenEmojiIcon.BOOLEAN_TYPE }.mapTo(linkedSetOf()) { it.name }
        val preservedIndexes = BitwardenPasswordCustomFieldAdapter.remoteIndexesToPreserveForUpload(
            remote = remotePlainFields,
            local = outgoingUserFields,
            localSystemFieldNames = localSystemFieldNames,
            replaceEmoji = BitwardenEmojiIcon.hasLocalChoice(entry),
            initialized = initialized
        )
        val preservedRemote = remoteApiFields.filterIndexed { index, _ -> index in preservedIndexes }

        return (preservedRemote + localFields).ifEmpty { null }
    }

    private suspend fun buildEncryptedLoginUris(
        entry: PasswordEntry,
        symmetricKey: SymmetricCryptoKey
    ): List<CipherUriApiData>? {
        val crypto = takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
        val nativeFields = customFieldDao.getFieldsByEntryIdSync(entry.id)
            .filter { it.title == takagi.ru.monica.data.model.PasswordUrlRules.FIELD }
        require(nativeFields.size <= 1) { "Ambiguous URL matching metadata" }
        val nativeField = nativeFields.singleOrNull()
        return BitwardenLoginUriRules.forUpload(entry.website, entry.appPackageName,
            nativeField?.value?.let(securityManager::decryptDataIfMonicaCiphertext)).map {
            CipherUriApiData(uri = crypto.encryptString(it.url, symmetricKey), match = BitwardenLoginUriRules.match(it.mode))
        }.ifEmpty { null }
    }

    private fun normalizeBitwardenWebsite(rawWebsite: String): String {
        val trimmed = rawWebsite.trim()
        if (trimmed.isBlank()) return trimmed
        return if (
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("androidapp://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    private class CreateReadback(
        val mayCreate: Set<PasswordEntry> = emptySet(),
        private val uncertain: Set<Long> = emptySet(),
        private val failure: SyncIssueReason = SyncIssueReason.REJECTED,
    ) {
        fun reason(id: Long) = if (id in uncertain) SyncIssueReason.DECRYPTION else failure
    }

    private suspend fun reconcilePendingPasswordUploadsFromRemote(
        vault: BitwardenVault,
        accessToken: String,
        symmetricKey: SymmetricCryptoKey,
        pendingEntries: List<PasswordEntry>,
        previouslyOwnedIds: Set<String> = emptySet()
    ): CreateReadback {
        if (pendingEntries.isEmpty()) return CreateReadback()
        fun deferAll(reason: SyncIssueReason): CreateReadback {
            BitwardenDiagLogger.append("Password create readback deferred: reason=$reason, pending=${pendingEntries.size}")
            return CreateReadback(failure = reason)
        }
        val appGeneration = takagi.ru.monica.security.SessionManager.lockGeneration.value
        fun requireCurrent() {
            requireActive(vault, symmetricKey)
            check(appGeneration == takagi.ru.monica.security.SessionManager.lockGeneration.value) {
                "Sync session changed; local data retained"
            }
        }
        return try {
            requireCurrent()
            val response = downloadBitwardenSync(::requireCurrent) {
                apiManager.getVaultApi(vault).syncSource(authorization = "Bearer $accessToken")
            }
            if (!response.isSuccessful) {
                response.errorBody()?.close()
                return deferAll(SyncIssueReason.from(response.code().toString()))
            }
            val syncResponse = response.body()?.let { BitwardenCipherDocument.decodeCreateReadback(BitwardenCipherDocument.read(it, sync = true)) }
                ?: return deferAll(SyncIssueReason.UNSUPPORTED)
            val sessionValid = sessionProfileValidator?.invoke(vault.id, accessToken, syncResponse.profile) {
                appGeneration == takagi.ru.monica.security.SessionManager.lockGeneration.value &&
                    sessionIsActive?.invoke(vault.id, symmetricKey) != false && transportIsActive?.invoke(vault) != false
            } ?: BitwardenSecurityStampPolicy.compare(vaultDao.getVaultById(vault.id)?.revisionDate, syncResponse.profile.securityStamp).let {
                it == BitwardenStampDecision.MATCH || it == BitwardenStampDecision.FIRST_OBSERVATION
            }
            if (!sessionValid) return deferAll(SyncIssueReason.AUTHENTICATION)
            val identifiedVault = rememberValidatedIdentity(vault, syncResponse.profile, symmetricKey, ::requireCurrent)
            requireCurrent()
            // Decode the remote list once. Keep only digest keys and encrypted rows in this sync.
            val byContent = mutableMapOf<String, MutableList<CipherApiResponse>>()
            val pendingLogins = pendingEntries.filterNot { it.loginType.equals(LOGIN_TYPE_SSH_KEY, true) }
            val uncertain = mutableSetOf<Long>()
            var unreadable = 0
            if (pendingLogins.isNotEmpty()) {
                for (cipher in syncResponse.ciphers) {
                    if (cipher.type != 1 || cipher.deletedDate != null || !cipher.organizationId.isNullOrBlank() || cipher.id in previouslyOwnedIds) continue
                    currentCoroutineContext().ensureActive()
                    requireCurrent()
                    require(cipher.id.isNotBlank() && BitwardenCipherDocument.canProject(cipher))
                    BitwardenCipherOwnership.requireWritable(cipher, cipher.id)
                    BitwardenCipherKeyResolver.withCipherKey(cipher, symmetricKey, TAG) { key ->
                        val projected = BitwardenCipherDocument.project(cipher, key)
                        try {
                            val fingerprint = BitwardenCipherFieldValidator.at("login") { remoteLoginFingerprint(projected, key) }
                            byContent.getOrPut(fingerprint) { mutableListOf() }.add(cipher)
                        } catch (error: BitwardenCipherFieldException) {
                            unreadable++
                            val legacyTitle = legacyVaultTitle(cipher, symmetricKey, error)
                            deferPossibleMatches(projected, key, legacyTitle, pendingLogins, uncertain)
                        }
                    }
                }
            }
            if (unreadable > 0) {
                BitwardenDiagLogger.append("Password create readback: unreadable=$unreadable, deferred=${uncertain.size}")
            }
            val mayCreate = mutableSetOf<PasswordEntry>()
            for (entry in pendingEntries) {
                currentCoroutineContext().ensureActive()
                requireCurrent()
                if (entry.id in uncertain) continue
                val current = passwordEntryDao.getPasswordEntryById(entry.id) ?: continue
                if (current != entry || current.bitwardenVaultId != vault.id || !current.bitwardenCipherId.isNullOrBlank()) continue
                if (current.loginType.equals(LOGIN_TYPE_SSH_KEY, true)) {
                    mayCreate += current // Native SSH uses the exact encrypted receipt journal, never a type-1 login.
                    continue
                }
                val matches = localLoginFingerprints(current).flatMap { byContent[it].orEmpty() }
                if (matches.size > 1) continue
                if (matches.isEmpty()) {
                    mayCreate += current
                    continue
                }
                val matched = matches.single()
                val historySession = passwordHistoryStore.captureSession(vault.id)
                BitwardenCipherKeyResolver.withCipherKey(matched, symmetricKey, TAG) { key ->
                    val matched = BitwardenCipherDocument.project(matched, key)
                    database.withTransaction {
                        requireCurrent()
                        check(passwordEntryDao.getPasswordEntryById(current.id) == current) { "Pending entry changed" }
                        // A distinct local row already owns this remote identity.
                        if (passwordEntryDao.getByBitwardenCipherIdInVault(vault.id, matched.id) != null) return@withTransaction false
                        val localFields = loadPasswordCustomFields(current.id)
                        val remoteFields = BitwardenLoginUriRules.fromRemote(BitwardenPasswordCustomFieldAdapter.extractUserFields(
                            matched.fields.orEmpty().map { field -> BitwardenPlainCustomField(
                                name = decryptOrPlain(field.name, key)?.trim(), value = decryptOrPlain(field.value, key),
                                type = field.type, linkedId = field.linkedId) }
                        ), matched.login?.uris, key)
                        val ruleName = takagi.ru.monica.data.model.PasswordUrlRules.FIELD
                        val localRule = localFields.filter { it.name == ruleName }.also { require(it.size <= 1) }.singleOrNull()
                        val remoteRule = remoteFields.single { it.name == ruleName }
                        val desiredRule = localRule?.copy(value = takagi.ru.monica.data.model.PasswordUrlRules.encode(
                            requireNotNull(takagi.ru.monica.data.model.PasswordUrlRules.decode(localRule.value)), native = true)) ?: remoteRule
                        val rulesPending = desiredRule.value != remoteRule.value
                        val merge = BitwardenPasswordCustomFieldAdapter.mergeIncoming(
                            local = localFields.filterNot { it.name == ruleName },
                            remote = remoteFields.filterNot { it.name == ruleName }, sameRevision = true)
                        val localIcon = BitwardenEmojiIcon.fromEntry(current)
                        val remoteIcon = BitwardenEmojiIcon.readWire(matched.fields, key)
                        if (localIcon != null && remoteIcon != null && localIcon != remoteIcon) return@withTransaction false
                        val iconPending = BitwardenEmojiIcon.hasLocalChoice(current) && localIcon != remoteIcon
                        val rebound = (if (iconPending) current else current.withBitwardenEmojiIcon(remoteIcon)).copy(bitwardenCipherId = matched.id, bitwardenFolderId = matched.folderId,
                            bitwardenRevisionDate = matched.revisionDate, bitwardenCipherType = matched.type,
                            bitwardenLocalModified = true, updatedAt = Date())
                        passwordEntryDao.update(rebound)
                        replacePasswordCustomFields(current.id, merge.fields + desiredRule)
                        val historyPending = passwordHistoryStore.reconcileRebound(current.id, matched, key, historySession)
                        passwordEntryDao.update(rebound.copy(bitwardenLocalModified = merge.needsUpload || rulesPending || historyPending || iconPending))
                        cipherSourceStore.accept(identifiedVault, matched, matched.revisionDate)
                        currentCoroutineContext().ensureActive()
                        requireCurrent()
                        true
                    }
                }.also { rebound -> if (rebound) passwordCustomFieldSyncState.markInitialized(vault.id, matched.id) }
            }
            currentCoroutineContext().ensureActive()
            requireCurrent()
            CreateReadback(mayCreate, uncertain)
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (error: Exception) {
            deferAll(if (error is java.io.IOException) SyncIssueReason.NETWORK else SyncIssueReason.from(error.message))
        }
    }

    // Some legacy servers retained the wrapped item key after a vault-key login edit. Only
    // inspect a personal title after the envelope opened and its authenticated field failed.
    // This is diagnostic evidence, never a replacement key for projection, binding or writes.
    private fun legacyVaultTitle(
        cipher: CipherApiResponse,
        vaultKey: SymmetricCryptoKey,
        error: BitwardenCipherFieldException,
    ): String? {
        if (error.fieldPath != "name" || error.category != "MAC" || cipher.type != 1 ||
            !cipher.organizationId.isNullOrBlank() || cipher.deletedDate != null || cipher.viewPassword == false ||
            !vaultKey.isLegacy || cipher.key?.startsWith("2.") != true || cipher.name?.startsWith("2.") != true ||
            BitwardenSealedCipher.isSealed(cipher)) return null
        return try {
            BitwardenCipherFieldValidator.at("name") { decryptReconciliationField(cipher.name, vaultKey) }
        } catch (_: BitwardenCipherFieldException) { null }
    }

    // A partial read can only rule out a match. Never use it to bind a remote ID or write local data.
    private fun deferPossibleMatches(
        cipher: CipherApiResponse,
        key: SymmetricCryptoKey,
        legacyTitle: String?,
        pending: List<PasswordEntry>,
        uncertain: MutableSet<Long>,
    ) {
        fun verified(value: String?): String? {
            if (value.isNullOrEmpty()) return null
            return try {
                BitwardenCipherFieldValidator.at("login") { decryptReconciliationField(value, key) }
            } catch (_: BitwardenCipherFieldException) { null }
        }
        val title = legacyTitle ?: verified(cipher.name)
        val username = verified(cipher.login?.username)
        val notes = verified(cipher.notes)
        for (entry in pending) {
            if (title != null && title != entry.title) continue
            if (username != null && username != entry.username) continue
            if (notes != null && notes != entry.notes) continue
            uncertain += entry.id
        }
    }

    // A failed comparison read must defer another create, never become an empty/nonmatching field.
    private fun decryptReconciliationField(value: String?, key: SymmetricCryptoKey): String? =
        value?.let { if (it.isEmpty()) "" else takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.decryptToString(it, key) }

    private fun loginFingerprint(title: String, username: String, password: String, notes: String, otp: String,
        favorite: Boolean?, folder: String?, app: String, urls: List<String>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        fun add(value: String?) {
            val bytes = value?.toByteArray(Charsets.UTF_8)
            digest.update(java.nio.ByteBuffer.allocate(4).putInt(bytes?.size ?: -1).array())
            if (bytes != null) try { digest.update(bytes) } finally { bytes.fill(0) }
        }
        add(title); add(username); add(password); add(notes); add(otp); add(favorite?.toString()); add(folder?.ifEmpty { null }); add(app.trim())
        urls.forEach(::add)
        return java.util.Base64.getEncoder().encodeToString(digest.digest())
    }

    private fun remoteLoginFingerprint(cipher: CipherApiResponse, symmetricKey: SymmetricCryptoKey): String {
        val login = requireNotNull(cipher.login) { "Personal login readback is incomplete" }
        val remoteTitle = requireNotNull(BitwardenCipherFieldValidator.at("name") {
            decryptReconciliationField(cipher.name, symmetricKey)
        }) {
            "Personal login readback has no title"
        }
        val remoteUsername = decryptReconciliationField(login.username, symmetricKey).orEmpty()
        val remotePassword = decryptReconciliationField(login.password, symmetricKey).orEmpty()
        val remoteNotes = decryptReconciliationField(cipher.notes, symmetricKey).orEmpty()
        val remoteTotp = decryptReconciliationField(login.totp, symmetricKey).orEmpty()
        val remoteUris = parseLoginUris(login.uris, symmetricKey, strict = true)
        val remoteAppPackage = remoteUris.appPackageName.trim()
        val remoteWebsites = PasswordWebsiteCodec.parse(remoteUris.website)
            .filter { it.isNotBlank() }
            .map(::normalizeWebsiteKey)
            .distinct()
        return loginFingerprint(remoteTitle, remoteUsername, remotePassword, remoteNotes, remoteTotp,
            cipher.favorite, cipher.folderId, remoteAppPackage, remoteWebsites)
    }

    // Only veto a new create. Matching login fields cannot prove that attachments, history,
    // passkeys or custom fields are covered, so never merge records or retire a source here.
    internal suspend fun hasTransferCollision(vaultId: Long, incoming: List<PasswordEntry>): Boolean {
        val candidates = incoming.filterNot { it.loginType.equals(LOGIN_TYPE_SSH_KEY, true) }
        if (candidates.isEmpty()) return false
        val proposed = hashSetOf<String>()
        val titles = candidates.mapTo(hashSetOf()) { it.title }
        for (entry in candidates) {
            currentCoroutineContext().ensureActive()
            if (localLoginFingerprints(entry).any { !proposed.add(it) }) return true
        }
        return passwordEntryDao.getByBitwardenVaultId(vaultId).any { existing ->
            currentCoroutineContext().ensureActive()
            existing.title in titles && !existing.loginType.equals(LOGIN_TYPE_SSH_KEY, true) &&
                localLoginFingerprints(existing).any(proposed::contains)
        }
    }

    private fun localLoginFingerprints(entry: PasswordEntry): Set<String> {
        val localWebsites = PasswordWebsiteCodec.parse(entry.website)
            .filter { it.isNotBlank() }
            .map(::normalizeWebsiteKey)
            .distinct()
        val localPassword = resolvePlainPasswordForBitwardenUpload(entry.password, entry.id)
        // A default otpauth URI uploads as Base32. Older copies may retain the original URI.
        // Look up both forms so two different matching records are still treated as ambiguous.
        val original = readPlainAuthenticatorKey(entry)
        val uploaded = resolveBitwardenTotpPayload(entry, original)
        fun fingerprint(otp: String) = loginFingerprint(entry.title, entry.username, localPassword, entry.notes, otp,
            entry.isFavorite, entry.bitwardenFolderId, entry.appPackageName, localWebsites)
        return if (original == uploaded) setOf(fingerprint(original)) else setOf(fingerprint(original), fingerprint(uploaded))
    }

    private fun appendPasswordUploadFailureLog(
        vaultId: Long,
        operation: String,
        entry: PasswordEntry,
        cipherId: String?,
        responseCode: Int?,
        errorPayload: String?,
        throwable: Throwable?
    ) {
        val summary = buildString {
            append(TAG)
            append(" passwordUploadFailure")
            append(": vaultId=")
            append(vaultId)
            append(", op=")
            append(operation)
            append(", entryId=")
            append(entry.id)
            append(", cipherId=")
            append(cipherId ?: "pending")
            append(", hasFolder=")
            append(!entry.bitwardenFolderId.isNullOrBlank())
            append(", website=")
            append(
                PasswordWebsiteCodec.parse(entry.website)
                    .filter { it.isNotBlank() }
                    .map(::normalizeBitwardenWebsite)
                    .joinToString(", ")
                    .take(120)
            )
            responseCode?.let {
                append(", code=")
                append(it)
            }
            errorPayload?.takeIf { it.isNotBlank() }?.let {
                append(", errorPayload=")
                append(it.take(240))
            }
            throwable?.let {
                append(", exception=")
                append(it.javaClass.simpleName)
                append(":")
                append(it.message?.take(180) ?: "unknown")
            }
        }
        BitwardenDiagLogger.append(summary)
    }

    private suspend fun buildEncryptedPasswordCustomFields(
        entry: PasswordEntry,
        symmetricKey: SymmetricCryptoKey,
        userFieldsOverride: List<MonicaPlainCustomField>? = null
    ): List<CipherFieldApiData>? {
        val crypto = takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
        val userFields = userFieldsOverride ?: loadPasswordCustomFields(entry.id)
        val fields = buildPasswordSystemFields(entry) + userFields
            .filter { it.name.isNotBlank() }
            .map { field ->
                PasswordPlainUploadField(
                    name = field.name,
                    value = field.value,
                    type = if (field.isProtected) {
                        BitwardenPasswordCustomFieldAdapter.TYPE_HIDDEN
                    } else {
                        BitwardenPasswordCustomFieldAdapter.TYPE_TEXT
                    }
                )
            }

        return fields.map { field ->
            CipherFieldApiData(
                name = crypto.encryptString(field.name, symmetricKey),
                value = crypto.encryptString(field.value, symmetricKey),
                type = field.type
            )
        }.ifEmpty { null }
    }

    private suspend fun loadPasswordCustomFields(entryId: Long): List<MonicaPlainCustomField> {
        if (entryId <= 0L) return emptyList()
        return customFieldDao.getFieldsByEntryIdSync(entryId).map { field ->
            MonicaPlainCustomField(
                name = field.title,
                value = field.value,
                isProtected = field.isProtected
            )
        }
    }

    private suspend fun replacePasswordCustomFields(
        entryId: Long,
        fields: List<MonicaPlainCustomField>
    ) {
        if (entryId <= 0L) return
        val existing = loadPasswordCustomFields(entryId)
        if (existing == fields) return

        customFieldDao.replaceFieldsForEntry(
            entryId = entryId,
            newFields = fields.mapIndexed { index, field ->
                takagi.ru.monica.data.CustomField(
                    entryId = entryId,
                    title = field.name,
                    value = field.value,
                    isProtected = field.isProtected,
                    sortOrder = index
                )
            }
        )
    }

    private fun parseLoginUris(
        uris: List<CipherUriApiData>?,
        symmetricKey: SymmetricCryptoKey,
        strict: Boolean = false,
    ): ParsedLoginUris {
        if (uris.isNullOrEmpty()) return ParsedLoginUris()

        val websites = linkedSetOf<String>()
        var appPackageName = ""
        uris.forEach { uriData ->
            val uri = (if (strict) decryptReconciliationField(uriData.uri, symmetricKey)
                else decryptString(uriData.uri, symmetricKey)) ?: return@forEach
            when {
                uri.startsWith("androidapp://", ignoreCase = true) -> {
                    if (appPackageName.isBlank()) {
                        appPackageName = uri.removePrefix("androidapp://")
                    }
                }
                else -> websites += normalizeBitwardenWebsite(uri)
            }
        }
        return ParsedLoginUris(
            website = PasswordWebsiteCodec.encode(websites.toList()),
            appPackageName = appPackageName
        )
    }

    private fun parsePasswordCustomFieldMap(
        fields: List<CipherFieldApiData>?,
        symmetricKey: SymmetricCryptoKey
    ): Map<String, String> {
        if (fields.isNullOrEmpty()) return emptyMap()
        return buildMap {
            fields.forEach { field ->
                val name = decryptOrPlain(field.name, symmetricKey).orEmpty().trim()
                if (name.isBlank()) return@forEach
                val value = decryptOrPlain(field.value, symmetricKey).orEmpty()
                put(name, value)
            }
        }
    }

    private fun decryptOrPlain(value: String?, key: SymmetricCryptoKey): String? {
        if (value.isNullOrBlank()) return null
        val decrypted = decryptString(value, key)
        if (decrypted != null) return decrypted
        if (looksLikeCipherString(value)) return null
        return value
    }

    private fun looksLikeCipherString(value: String): Boolean {
        return CIPHER_STRING_PATTERN.matches(value)
    }

    private fun buildSshKeyDataFromCustomFields(fields: Map<String, String>): String {
        // 1. 先按字段名匹配（Monica 自己上传的格式）
        val publicKey = fields.findSshField(
            "monica_ssh_public_key",
            "publicKey",
            "public_key",
            "public key",
            "public-key",
            "ssh public key",
            "ssh_public_key"
        )
        val privateKey = fields.findSshField(
            "monica_ssh_private_key",
            "privateKey",
            "private_key",
            "private key",
            "private-key",
            "ssh private key",
            "ssh_private_key"
        )
        val fingerprint = fields.findSshField(
            "monica_ssh_fingerprint",
            "keyFingerprint",
            "key_fingerprint",
            "key fingerprint",
            "key-fingerprint",
            "fingerprint",
            "ssh fingerprint",
            "ssh_fingerprint"
        )

        // 2. 如果按名称没找到，尝试按值的内容特征识别（兼容 Bitwarden 等第三方客户端）
        val resolvedPublicKey = publicKey.ifBlank { fields.findValueByContent(::looksLikeSshPublicKey) }
        val resolvedPrivateKey = privateKey.ifBlank { fields.findValueByContent(::looksLikeSshPrivateKey) }
        val resolvedFingerprint = fingerprint.ifBlank { fields.findValueByContent(::looksLikeSshFingerprint) }

        val algorithm = fields.findSshField("monica_ssh_algorithm", "algorithm", "key type", "key-type", "keyType")
            .ifBlank { inferSshAlgorithm(resolvedPublicKey) }

        return SshKeyDataCodec.encode(
            SshKeyData(
                algorithm = algorithm,
                keySize = fields["monica_ssh_key_size"]?.toIntOrNull() ?: 0,
                publicKeyOpenSsh = resolvedPublicKey,
                privateKeyOpenSsh = resolvedPrivateKey,
                fingerprintSha256 = resolvedFingerprint,
                comment = fields["monica_ssh_comment"].orEmpty(),
                format = fields["monica_ssh_format"].orEmpty().ifBlank { SshKeyData.FORMAT_OPENSSH }
            )
        )
    }

    private fun looksLikeSshPublicKey(value: String): Boolean {
        val trimmed = value.trimStart()
        return trimmed.startsWith("ssh-rsa ") ||
            trimmed.startsWith("ssh-ed25519 ") ||
            trimmed.startsWith("ecdsa-sha2-") ||
            trimmed.startsWith("ssh-dss ")
    }

    private fun looksLikeSshPrivateKey(value: String): Boolean {
        val trimmed = value.trimStart()
        return trimmed.startsWith("-----BEGIN") &&
            (trimmed.contains("PRIVATE KEY") || trimmed.contains("OPENSSH"))
    }

    private fun looksLikeSshFingerprint(value: String): Boolean {
        val trimmed = value.trim()
        return trimmed.startsWith("SHA256:") ||
            trimmed.startsWith("MD5:") ||
            (trimmed.length in 40..50 && trimmed.all { it.isLetterOrDigit() || it == '+' || it == '/' || it == '=' })
    }

    private fun Map<String, String>.findValueByContent(predicate: (String) -> Boolean): String {
        return values.firstOrNull { it.isNotBlank() && predicate(it) }.orEmpty()
    }

    private fun Map<String, String>.findSshField(vararg names: String): String {
        names.firstNotNullOfOrNull { this[it]?.takeIf(String::isNotBlank) }?.let { return it }
        val normalizedNames = names.map { normalizeSshFieldName(it) }.toSet()
        return entries.firstOrNull { (name, value) ->
            value.isNotBlank() && normalizeSshFieldName(name) in normalizedNames
        }?.value.orEmpty()
    }

    private fun normalizeSshFieldName(name: String): String {
        return name.filter { it.isLetterOrDigit() }.lowercase()
    }

    private fun inferSshAlgorithm(publicKey: String): String {
        return when {
            publicKey.startsWith("ssh-rsa") -> SshKeyData.ALGORITHM_RSA
            publicKey.startsWith("ssh-ed25519") -> SshKeyData.ALGORITHM_ED25519
            else -> ""
        }
    }

    /**
     * Resolve local stored password to plain text before uploading to Bitwarden.
     *
     * Local DB stores encrypted payloads. If we upload that payload directly,
     * it will be encrypted again by Bitwarden and eventually show as "garbled" text.
     */
    private fun resolvePlainPasswordForBitwardenUpload(storedPassword: String, entryId: Long): String {
        if (storedPassword.isBlank()) return ""

        var candidate = storedPassword
        repeat(3) {
            val decrypted = try {
                securityManager.decryptData(candidate)
            } catch (e: Exception) {
                // For prefixed payloads, decrypt failure means auth/key state is invalid.
                // Failing closed avoids uploading ciphertext as if it were plaintext.
                if (
                    candidate.startsWith("MDK|") ||
                    candidate.startsWith("V2|") ||
                    candidate.startsWith("C2|")
                ) {
                    throw IllegalStateException(
                        "Cannot decrypt local password for Bitwarden upload, entryId=$entryId",
                        e
                    )
                }
                return candidate
            }

            if (decrypted == candidate) {
                return candidate
            }
            candidate = decrypted
        }
        return candidate
    }

    private fun resolvePlainStoredSensitiveValueForBitwardenUpload(
        storedValue: String,
        entryId: Long,
        fieldName: String
    ): String {
        if (storedValue.isBlank()) return ""
        if (!securityManager.looksLikeMonicaCiphertext(storedValue)) return storedValue

        return runCatching { securityManager.decryptData(storedValue) }.getOrElse { error ->
            throw IllegalStateException(
                "Cannot decrypt local $fieldName for Bitwarden upload, entryId=$entryId",
                error
            )
        }
    }

    private fun encodeBitwardenTotpForLocalStorage(totpPayload: String): String {
        if (totpPayload.isBlank()) return ""
        return securityManager.encryptDataLegacyCompat(totpPayload)
    }

    /**
     * Bitwarden 密码需要支持“服务器暂时不可用时的本地查看”。
     * 若主路径加密后的密文当前无法立即读回，则降级为兼容密文，避免详情页出现空密码。
     */
    private fun encryptBitwardenPasswordForOfflineDisplay(
        plainPassword: String,
        cipherId: String
    ): String {
        val primaryEncrypted = securityManager.encryptData(plainPassword)
        val primaryReadable = runCatching { securityManager.decryptData(primaryEncrypted) }
            .getOrNull()
            ?.let { it == plainPassword }
            ?: false
        if (primaryReadable) {
            return primaryEncrypted
        }

        android.util.Log.w(
            TAG,
            "Bitwarden password payload is not immediately readable; fallback to legacy V1, cipherId=$cipherId"
        )

        val legacyEncrypted = securityManager.encryptDataLegacyCompat(plainPassword)
        val legacyReadable = runCatching { securityManager.decryptData(legacyEncrypted) }
            .getOrNull()
            ?.let { it == plainPassword }
            ?: false

        return if (legacyReadable) {
            legacyEncrypted
        } else {
            android.util.Log.w(
                TAG,
                "Legacy fallback is still unreadable; keep primary encrypted payload, cipherId=$cipherId"
            )
            primaryEncrypted
        }
    }
}

@Serializable
private data class SyncFullRawSummary(
    val schemaVersion: Int = 1,
    val rawResponseOmitted: Boolean = true,
    val reason: String = "sync_full success response can be very large; per-cipher snapshots are captured separately",
    val profileIdDigest: String? = null,
    val emailDigest: String? = null,
    val premium: Boolean = false,
    val folderCount: Int = 0,
    val cipherCount: Int = 0,
    val activeCipherCount: Int = 0,
    val collectionCount: Int = 0,
    val policyCount: Int = 0,
    val sendCount: Int = 0
)

// ========== 同步结果 ==========

sealed class SyncResult {
    data class Success(
        val foldersAdded: Int,
        val ciphersAdded: Int,
        val ciphersUpdated: Int,
        val conflictsDetected: Int,
        val skippedDueToLocalDirty: Int,
        val confirmedWriteConflicts: Int = 0,
        val unconfirmedCreates: Int = 0,
    ) : SyncResult()
    
    data class Error(val message: String, val partial: Success? = null) : SyncResult()
    
    /**
     * 空 Vault 保护阻止了同步
     */
    data class EmptyVaultBlocked(
        val localCount: Int,
        val serverCount: Int,
        val reason: String
    ) : SyncResult()
}

enum class CipherSkip { OTHER, UNCHANGED, LOCAL_DIRTY, UNSUPPORTED, DECRYPTION, TRASH_CONFIRMED }

sealed class CipherSyncResult {
    object Added : CipherSyncResult()
    object Updated : CipherSyncResult()
    object Conflict : CipherSyncResult()
    data class Skipped(val reason: String, val kind: CipherSkip = CipherSkip.OTHER) : CipherSyncResult()
    data class Error(val message: String) : CipherSyncResult()
}

sealed class UploadResult {
    data class Success(
        val uploaded: Int,
        val failed: Int,
        val authRequiredFailures: Int = 0,
        val conflictCipherIds: Set<String> = emptySet(),
        val revisionRejectedIds: Set<String> = emptySet(),
        val awaitingCreates: Set<Long> = emptySet(),
    ) : UploadResult()
    data class Error(val message: String) : UploadResult()
}
