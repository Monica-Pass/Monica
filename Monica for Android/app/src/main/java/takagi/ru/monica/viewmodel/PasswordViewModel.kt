package takagi.ru.monica.viewmodel

import takagi.ru.monica.repository.ReviewedBitwardenNotes
import takagi.ru.monica.ui.prepareRootProjects

import takagi.ru.monica.data.isRemoteSource

import takagi.ru.monica.data.explicitPasswordGroupId
import takagi.ru.monica.data.passwordProjectKey
import takagi.ru.monica.data.model.storageScopeKey
import takagi.ru.monica.utils.StringResolver

import takagi.ru.monica.R

import android.content.Context
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import takagi.ru.monica.bitwarden.BitwardenMutationStateHelper
import takagi.ru.monica.bitwarden.cache.BitwardenOfflineSecretCache
import takagi.ru.monica.bitwarden.service.BitwardenSyncSnapshotPreviewParser
import takagi.ru.monica.bitwarden.service.BitwardenWriteMapping
import takagi.ru.monica.attachments.AttachmentContainer
import takagi.ru.monica.attachments.model.AttachmentSource
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.domain.entrymapping.EntryFieldMappingRegistry
import takagi.ru.monica.domain.entrymapping.MonicaLocalWriteMapping
import takagi.ru.monica.domain.provider.BitwardenPasswordProvider
import takagi.ru.monica.domain.provider.DefaultPasswordProvider
import takagi.ru.monica.domain.provider.KeePassPasswordProvider
import takagi.ru.monica.domain.provider.PasswordCommandStateFactory
import takagi.ru.monica.domain.provider.PasswordProviderRegistry
import takagi.ru.monica.domain.provider.PasswordSource
import takagi.ru.monica.domain.provider.MdbxPasswordProvider
import takagi.ru.monica.keepass.KeePassPasswordCreateExecutor
import takagi.ru.monica.keepass.KeePassWriteMapping
import takagi.ru.monica.keepass.KeePassCrossDatabaseTransfer
import takagi.ru.monica.keepass.KeePassPasswordUpdateExecutor
import takagi.ru.monica.keepass.KeePassPasswordDeleteExecutor
import takagi.ru.monica.keepass.KeePassTotpProjectionMatcher
import takagi.ru.monica.data.Category
import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.CustomFieldDraft
import takagi.ru.monica.data.LocalKeePassDatabaseDao
import takagi.ru.monica.data.KeePassStorageLocation
import takagi.ru.monica.data.resolvedActiveFilePath
import takagi.ru.monica.data.resolvedActiveStorageLocation
import takagi.ru.monica.data.PasswordOwnership
import takagi.ru.monica.data.PasswordArchiveSyncMeta
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.model.PasswordTags
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.data.PasswordHistoryEntry
import takagi.ru.monica.data.PasswordHistoryManager
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.SecureItemOwnership
import takagi.ru.monica.data.bitwarden.BitwardenPendingOperation
import takagi.ru.monica.data.resolveOwnership
import takagi.ru.monica.data.writeOperationAvailability
import takagi.ru.monica.data.passwordWriteAvailability
import takagi.ru.monica.repository.KeePassCompatibilityBridge
import takagi.ru.monica.repository.KeePassWorkspaceRepository
import takagi.ru.monica.repository.CustomFieldRepository
import takagi.ru.monica.repository.MdbxStoredFolderEntry
import takagi.ru.monica.repository.MdbxPasswordEditorWriteMapping
import takagi.ru.monica.repository.MdbxPasswordFolderMoveCancelledException
import takagi.ru.monica.repository.MdbxPasswordFolderMovePartialException
import takagi.ru.monica.repository.MdbxWriteMapping
import takagi.ru.monica.repository.MdbxNativeCommitStateUnknownException
import takagi.ru.monica.repository.PasswordMoveBindingRestoreFailure
import takagi.ru.monica.repository.PasswordMoveBindingRestoreResult
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.repository.hasSameMoveBinding
import takagi.ru.monica.repository.requireNativeMdbxEditorWriteWithinLimit
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.steam.data.SteamExternalMaFileContract
import takagi.ru.monica.repository.asMdbxBatchCopy
import takagi.ru.monica.repository.asMdbxBatchMove
import takagi.ru.monica.repository.findMdbxReplicaTargetConflictIds
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.util.PasswordPattern
import takagi.ru.monica.data.SearchFieldRow
import takagi.ru.monica.data.model.TotpData
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.utils.KeePassCustomFieldData
import takagi.ru.monica.utils.KeePassEntryData
import takagi.ru.monica.utils.KeePassKdbxService
import takagi.ru.monica.utils.KeePassUriPermissionState
import takagi.ru.monica.utils.keePassUriPermissionState
import takagi.ru.monica.utils.KeePassSecureItemData
import takagi.ru.monica.utils.buildKeePassPathKey
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.data.model.applyToPasswordEntry
import takagi.ru.monica.data.model.toStorageTarget
import takagi.ru.monica.ui.model.SecretValueState
import takagi.ru.monica.ui.model.plainValueOrEmpty
import takagi.ru.monica.ui.password.PasswordMoveAbortedSourcesPreservedException
import takagi.ru.monica.ui.password.PasswordMoveRollbackIncompleteException
import takagi.ru.monica.ui.password.PasswordMoveSourceDeleteFailedException
import takagi.ru.monica.ui.password.PasswordMoveSourceDeleteGate
import takagi.ru.monica.ui.password.PasswordRebindingMoveOutcome
import takagi.ru.monica.ui.password.collectPasswordMappingDegradationReport
import takagi.ru.monica.ui.password.confirmSourceDeletionOrAbort
import takagi.ru.monica.ui.password.finishRebindingPasswordMoveWithVerifiedSourceDelete
import takagi.ru.monica.domain.entrymapping.BitwardenTarget
import takagi.ru.monica.domain.entrymapping.MdbxTarget
import takagi.ru.monica.domain.entrymapping.MonicaLocalTarget
import takagi.ru.monica.domain.entrymapping.VaultWriteTarget
import takagi.ru.monica.sync.SyncDiagnostics
import takagi.ru.monica.sync.SyncItemKind
import takagi.ru.monica.sync.SyncMode
import takagi.ru.monica.sync.SyncPriority
import takagi.ru.monica.sync.SyncRequest
import takagi.ru.monica.sync.SyncTarget
import takagi.ru.monica.sync.SyncTaskRunner
import takagi.ru.monica.sync.SyncTrigger
import takagi.ru.monica.util.TotpDataResolver
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.asContextElement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Date
import java.net.URI
import java.util.Locale
import java.util.UUID

import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.bitwarden.sync.syncForUserVisibleRequest
import takagi.ru.monica.data.bitwarden.BitwardenFolder

sealed class CategoryFilter {
    object All : CategoryFilter()
    object Archived : CategoryFilter()
    object Local : CategoryFilter() // Pure local view (Monica)
    object LocalOnly : CategoryFilter() // Local entries that have no matching item in Bitwarden
    object Starred : CategoryFilter()
    object Uncategorized : CategoryFilter()
    object LocalStarred : CategoryFilter()
    object LocalUncategorized : CategoryFilter()
    data class Custom(val categoryId: Long) : CategoryFilter()
    data class KeePassDatabase(val databaseId: Long) : CategoryFilter()
    data class KeePassGroupFilter(
        val databaseId: Long,
        val groupPath: String,
        val groupUuid: String? = null
    ) : CategoryFilter()
    data class KeePassDatabaseStarred(val databaseId: Long) : CategoryFilter()
    data class KeePassDatabaseUncategorized(val databaseId: Long) : CategoryFilter()
    data class MdbxDatabase(val databaseId: Long) : CategoryFilter()
    data class MdbxFolderFilter(val databaseId: Long, val folderId: String) : CategoryFilter()
    data class BitwardenVault(val vaultId: Long) : CategoryFilter()
    data class BitwardenFolderFilter(val folderId: String, val vaultId: Long) : CategoryFilter()
    data class BitwardenVaultStarred(val vaultId: Long) : CategoryFilter()
    data class BitwardenVaultUncategorized(val vaultId: Long) : CategoryFilter()
}

internal class PasswordArchiveFilterController {
    private var returnFilter: CategoryFilter? = null

    fun open(currentFilter: CategoryFilter): CategoryFilter {
        if (currentFilter !is CategoryFilter.Archived) {
            returnFilter = currentFilter
        }
        return CategoryFilter.Archived
    }

    fun close(): CategoryFilter {
        val target = returnFilter ?: CategoryFilter.All
        returnFilter = null
        return target
    }

    fun clear() {
        returnFilter = null
    }
}

sealed class BitwardenRecoveryResult {
    object Success : BitwardenRecoveryResult()
    data class Error(val message: String) : BitwardenRecoveryResult()
    data class EmptyVaultBlocked(val reason: String) : BitwardenRecoveryResult()
}

data class BitwardenSyncRawHistoryItem(
    val id: Long,
    val operation: String,
    val endpoint: String,
    val payloadSource: String,
    val payloadDigest: String,
    val responseCode: Int?,
    val success: Boolean,
    val capturedAt: Long,
    val payload: String?,
    val preview: BitwardenSyncSnapshotPreview? = null
)

internal data class MdbxSecureItemBatchResult(
    val successCount: Int,
    val failedCount: Int,
    val createdIds: List<Long> = emptyList()
)

private const val PASSWORD_SCROLL_LOG_TAG = "PasswordScrollDebug"

data class PasswordCredentialDraft(
    val username: String = "",
    val password: String = "",
    val authenticatorKey: String = "",
    val customIconValue: String? = null,
    val customIconUpdatedAt: Long? = null,
    val notes: String = "",
    val boundNoteId: Long? = null,
    val email: String = "",
    val phone: String = "",
    val addressLine: String = "",
    val city: String = "",
    val state: String = "",
    val zipCode: String = "",
    val country: String = "",
    val creditCardNumber: String = "",
    val creditCardHolder: String = "",
    val creditCardExpiry: String = "",
    val creditCardCVV: String = "",
    val passkeyBindings: String = "",
    val sshKeyData: String = "",
    val customFields: List<CustomFieldDraft> = emptyList()
)

data class KeePassPermissionRepairRequest(
    val databaseId: Long,
    val entry: PasswordEntry
)

data class SavedPasswordCredential(
    val credentialIndex: Int,
    val firstPasswordId: Long,
    val savedPasswordIds: List<Long>,
    val replicaGroupId: String
)

data class EditedPasswordCredentialSavePlan(
    val existingCredential: PasswordCredentialDraft,
    val newCredentials: List<PasswordCredentialDraft>
)

internal fun buildEditedPasswordCredentialSavePlan(
    originalIds: List<Long>,
    credentials: List<PasswordCredentialDraft>
): EditedPasswordCredentialSavePlan? {
    if (originalIds.size != 1 || credentials.size <= 1) return null
    return EditedPasswordCredentialSavePlan(
        existingCredential = credentials.first(),
        newCredentials = credentials.drop(1)
    )
}

internal fun mergePasswordCredentialCustomFields(
    commonFields: List<CustomFieldDraft>,
    credentialFields: List<CustomFieldDraft>
): List<CustomFieldDraft> {
    val credentialTitles = credentialFields
        .mapNotNull { field ->
            field.title.trim().takeIf { it.isNotEmpty() }?.lowercase(Locale.ROOT)
        }
        .toSet()
    return commonFields.filterNot { field ->
        field.title.trim().lowercase(Locale.ROOT) in credentialTitles
    } + credentialFields
}

internal fun buildIndependentPasswordCredentialTemplates(
    commonEntry: PasswordEntry,
    credentials: List<PasswordCredentialDraft>,
    replicaGroupIdFactory: () -> String = { "password:${UUID.randomUUID()}" }
): List<PasswordEntry> = credentials.map { credential ->
    commonEntry.copy(
        id = 0,
        username = credential.username.trim(),
        password = credential.password.trim(),
        authenticatorKey = credential.authenticatorKey,
        customIconValue = credential.customIconValue ?: commonEntry.customIconValue,
        customIconUpdatedAt = credential.customIconUpdatedAt ?: commonEntry.customIconUpdatedAt,
        notes = credential.notes,
        boundNoteId = credential.boundNoteId,
        email = credential.email,
        phone = credential.phone,
        addressLine = credential.addressLine,
        city = credential.city,
        state = credential.state,
        zipCode = credential.zipCode,
        country = credential.country,
        creditCardNumber = credential.creditCardNumber,
        creditCardHolder = credential.creditCardHolder,
        creditCardExpiry = credential.creditCardExpiry,
        creditCardCVV = credential.creditCardCVV,
        passkeyBindings = credential.passkeyBindings,
        sshKeyData = credential.sshKeyData,
        keepassEntryUuid = null,
        keepassGroupUuid = null,
        bitwardenCipherId = null,
        bitwardenRevisionDate = null,
        bitwardenLocalModified = false,
        replicaGroupId = replicaGroupIdFactory()
    )
}

private data class KeePassCustomFieldFingerprint(
    val title: String,
    val value: String,
    val isProtected: Boolean,
    val sortOrder: Int
)

private data class PasswordEntriesFilterRequest(
    val searching: Boolean,
    val generation: Long?,
    val filter: CategoryFilter,
)
private const val PASSWORD_SCROLL_DEBUG_LOGS_ENABLED = false

/**
 * ViewModel for password management
 */
class PasswordViewModel internal constructor(
    private val repository: PasswordRepository,
    private val securityManager: SecurityManager,
    private val secureItemRepository: SecureItemRepository? = null,
    private val customFieldRepository: CustomFieldRepository? = null,
    context: Context? = null,
    private val localKeePassDatabaseDao: LocalKeePassDatabaseDao? = null,
    private val strings: StringResolver,
    private val runStartupMaintenance: Boolean = true,
) : ViewModel() {
    private val decryptLock = Any()
    private val appContext: Context? = context?.applicationContext
    private val mdbxPasswordEditor by lazy {
        appContext?.let { takagi.ru.monica.repository.MdbxPasswordEditor(it,
            takagi.ru.monica.data.PasswordDatabase.getDatabase(it), securityManager) }
    }
    private var bitwardenEditorAuthorization: takagi.ru.monica.bitwarden.service.BitwardenEditorAuthorization? = null
    private var bitwardenEditorHistoryStore: takagi.ru.monica.bitwarden.service.BitwardenPasswordHistoryStore? = null
    fun beginNativePasswordEditor(isRequestAuthorized: (() -> Boolean)? = null): AutoCloseable {
        bitwardenEditorAuthorization?.close()
        val authorization = if (isRequestAuthorized != null) appContext?.let {
            takagi.ru.monica.bitwarden.service.BitwardenEditorAuthorization(it, securityManager, isRequestAuthorized)
        } else null
        bitwardenEditorAuthorization = authorization
        bitwardenEditorHistoryStore = authorization?.let { scope ->
            takagi.ru.monica.bitwarden.service.BitwardenPasswordHistoryStore(requireNotNull(appContext), editorAuthorization = scope)
        }
        val native = mdbxPasswordEditor?.begin(isRequestAuthorized)
        // Keep the revoked store attached until a fresh editor starts: late callbacks
        // must fail rather than fall back to a subsequently unlocked main session.
        return AutoCloseable { authorization?.close(); native?.close() }
    }
    private val defaultBitwardenPasswordHistoryStore by lazy {
        appContext?.let { takagi.ru.monica.bitwarden.service.BitwardenPasswordHistoryStore(it) }
    }
    private data class BitwardenSaveStore(val value: takagi.ru.monica.bitwarden.service.BitwardenPasswordHistoryStore?)
    private val bitwardenOperationStore = ThreadLocal<BitwardenSaveStore>()
    private val bitwardenPasswordHistoryStore: takagi.ru.monica.bitwarden.service.BitwardenPasswordHistoryStore?
        get() {
            bitwardenOperationStore.get()?.let { return it.value }
            return bitwardenEditorHistoryStore ?: defaultBitwardenPasswordHistoryStore
        }

    // Freeze the request at dispatch, including suspension before the Room transaction.
    // A replacement editor must never authorize an older queued save.
    private fun bitwardenSaveContext() = bitwardenOperationStore.asContextElement(
        BitwardenSaveStore(bitwardenPasswordHistoryStore))

    private suspend fun requirePasswordSaveTarget(source: PasswordEntry, target: StorageTarget) {
        val vaultId = (target as? StorageTarget.Bitwarden)?.vaultId
        if (vaultId != null && vaultId == source.bitwardenVaultId) {
            // Same-vault edits keep the source document. Use the editor session captured at
            // dispatch so an authenticated autofill update does not require a global unlock.
            val store = requireNotNull(bitwardenPasswordHistoryStore)
            store.prepareEditorVault(vaultId)
            store.captureSession(vaultId)
        } else {
            takagi.ru.monica.bitwarden.service.BitwardenTransferGuard.requirePortable(
                appContext, source, vaultId, copy = false
            )
        }
    }

    private val _keepassPermissionRepairRequests = MutableSharedFlow<KeePassPermissionRepairRequest>(extraBufferCapacity = 1)
    val keepassPermissionRepairRequests: SharedFlow<KeePassPermissionRepairRequest> =
        _keepassPermissionRepairRequests.asSharedFlow()

    private fun showKeePassWritePermissionError() {
        appContext?.let { app ->
            Toast.makeText(
                app,
                app.getString(takagi.ru.monica.R.string.keepass_write_permission_delete_error),
                Toast.LENGTH_LONG
            ).show()
        }
    }
    private val bitwardenSnapshotPreviewParser = BitwardenSyncSnapshotPreviewParser()

    companion object {
        private const val SAVED_FILTER_ALL = "all"
        private const val SAVED_FILTER_ARCHIVED = "archived"
        private const val SAVED_FILTER_LOCAL = "local"
        private const val SAVED_FILTER_LOCAL_ONLY = "local_only"
        private const val SAVED_FILTER_STARRED = "starred"
        private const val SAVED_FILTER_UNCATEGORIZED = "uncategorized"
        private const val SAVED_FILTER_LOCAL_STARRED = "local_starred"
        private const val SAVED_FILTER_LOCAL_UNCATEGORIZED = "local_uncategorized"
        private const val SAVED_FILTER_CUSTOM = "custom"
        private const val SAVED_FILTER_KEEPASS_DATABASE = "keepass_database"
        private const val SAVED_FILTER_KEEPASS_GROUP = "keepass_group"
        private const val SAVED_FILTER_KEEPASS_DATABASE_STARRED = "keepass_database_starred"
        private const val SAVED_FILTER_KEEPASS_DATABASE_UNCATEGORIZED = "keepass_database_uncategorized"
        private const val SAVED_FILTER_BITWARDEN_VAULT = "bitwarden_vault"
        private const val SAVED_FILTER_BITWARDEN_FOLDER = "bitwarden_folder"
        private const val SAVED_FILTER_BITWARDEN_VAULT_STARRED = "bitwarden_vault_starred"
        private const val SAVED_FILTER_BITWARDEN_VAULT_UNCATEGORIZED = "bitwarden_vault_uncategorized"
        private const val SAVED_FILTER_MDBX_DATABASE = "mdbx_database"
        private const val SAVED_FILTER_MDBX_FOLDER = "mdbx_folder"
        private const val MONICA_MANUAL_STACK_GROUP_FIELD_TITLE = "__monica_manual_stack_group"
        private const val MONICA_NO_STACK_FIELD_TITLE = "__monica_no_stack"
        private const val MONICA_KEEPASS_ARCHIVE_ROOT_GROUP_NAME = ".Monica"
        private const val MONICA_KEEPASS_ARCHIVE_GROUP_NAME = "Archive"
        private const val PASSWORD_HISTORY_LIMIT = 10
    }

    enum class ManualStackMode {
        STACK,
        AUTO_STACK,
        NEVER_STACK
    }
    
    private val passwordHistoryManager: PasswordHistoryManager? = context?.let { PasswordHistoryManager(it) }
    private val settingsManager: takagi.ru.monica.utils.SettingsManager? = context?.let { takagi.ru.monica.utils.SettingsManager(it) }
    private val bitwardenRepository: BitwardenRepository? = context?.let { BitwardenRepository.getInstance(it.applicationContext) }
    private val bitwardenOfflineSecretCache: BitwardenOfflineSecretCache? = context?.applicationContext?.let {
        BitwardenOfflineSecretCache(it, securityManager)
    }
    private val keepassBridge = if (context != null && localKeePassDatabaseDao != null) {
        KeePassCompatibilityBridge(
            KeePassWorkspaceRepository(
                context = context.applicationContext,
                dao = localKeePassDatabaseDao,
                securityManager = securityManager
            )
        )
    } else {
        null
    }
    internal val monicaKeePassStore = if (context != null && localKeePassDatabaseDao != null) {
        takagi.ru.monica.keepass.KeePassMonicaPasswordStore(
            KeePassKdbxService(context.applicationContext, localKeePassDatabaseDao, securityManager), securityManager,
            prepareProjects = ::prepareRootProjects,
        ).also { store ->
            repository.monicaKeePassStore = store
            AttachmentContainer.bindOriginalKeePassStore(store)
            secureItemRepository?.bindMonicaKeePassStore(store)
            viewModelScope.launch {
                combine(SessionManager.lockGeneration, KeePassKdbxService.nativeLockVersions) { _, _ -> Unit }
                    .collect { store.discardRevoked() }
            }
        }
    } else null
    private val keepassPasswordDeleteExecutor = KeePassPasswordDeleteExecutor(keepassBridge)
    private val keepassPasswordCreateExecutor = KeePassPasswordCreateExecutor(keepassBridge)
    private val keepassPasswordUpdateExecutor = KeePassPasswordUpdateExecutor(keepassBridge)
    private val defaultPasswordProvider = DefaultPasswordProvider(
        decodePassword = ::decodePasswordOrNull,
        encryptPassword = securityManager::encryptData
    )
    private val passwordCommandStateFactory = PasswordCommandStateFactory()
    private val passwordProviderRegistry = PasswordProviderRegistry(
        providers = listOf(
            KeePassPasswordProvider(
                decodePassword = ::decodePasswordOrNull,
                encryptPassword = securityManager::encryptData
            ),
            MdbxPasswordProvider(
                decodePassword = ::decodePasswordOrNull,
                encryptPassword = securityManager::encryptData
            ),
            BitwardenPasswordProvider(
                decodePassword = ::decodePasswordOrNull,
                encryptPassword = securityManager::encryptData,
                loadOfflineCachedSecret = ::loadBitwardenOfflineCachedSecret,
                rememberOfflineCachedSecret = ::rememberBitwardenOfflineCachedSecret
            )
        ),
        fallbackProvider = defaultPasswordProvider
    )

    /**
     * 条目字段映射注册中心（U6/R1）：生产四个写目标映射的唯一装配点，与
     * [passwordProviderRegistry] 同为 VM 内 val 构造（随 VM 实例实例化，无独立单例，
     * 见 KTD-1）。复制漏斗的降级报告收集与语义结局查询经
     * [entryFieldMappingRegistry.requireMappingFor] 驱动，不在调用方做格式分发。
     */
    internal val entryFieldMappingRegistry: EntryFieldMappingRegistry = EntryFieldMappingRegistry(
        listOf(
            KeePassWriteMapping,
            MdbxWriteMapping,
            MdbxPasswordEditorWriteMapping,
            BitwardenWriteMapping,
            MonicaLocalWriteMapping,
        )
    )

    private fun decryptStoredSensitiveValue(value: String): String {
        return runCatching {
            securityManager.decryptDataIfMonicaCiphertext(value)
        }.getOrDefault(value)
    }

    private fun looksLikeStoredSensitiveCiphertext(value: String): Boolean {
        return securityManager.looksLikeMonicaCiphertext(value)
    }

    private fun encodeStoredSensitiveValueForCopy(originalValue: String?, plainValue: String): String {
        return if (!originalValue.isNullOrBlank() && looksLikeStoredSensitiveCiphertext(originalValue)) {
            securityManager.encryptDataLegacyCompat(plainValue)
        } else {
            plainValue
        }
    }

    private fun encodeStoredSensitiveValueForNewWrite(plainValue: String): String {
        if (plainValue.isBlank()) return plainValue
        return securityManager.encryptDataLegacyCompat(plainValue)
    }

    private fun encodeAuthenticatorKeyForStorage(value: String): String {
        if (value.isBlank()) return ""
        val plainValue = decryptStoredSensitiveValue(value)
        return encodeStoredSensitiveValueForNewWrite(plainValue)
    }

    private fun parseStoredTotpData(item: SecureItem): TotpData? {
        return TotpDataResolver.parseStoredItemData(
            itemData = item.itemData,
            fallbackIssuer = item.title,
            decryptIfNeeded = ::decryptStoredSensitiveValue
        )
    }

    private fun parseStoredAuthenticatorKey(
        password: PasswordEntry,
        fallbackIssuer: String = password.website.takeIf { it.isNotBlank() } ?: password.title,
        fallbackAccountName: String = password.username.takeIf { it.isNotBlank() } ?: password.title
    ): TotpData? {
        return TotpDataResolver.fromAuthenticatorKey(
            rawKey = decryptStoredSensitiveValue(password.authenticatorKey),
            fallbackIssuer = fallbackIssuer,
            fallbackAccountName = fallbackAccountName
        )
    }
    
    // Trash settings
    private val trashSettings = settingsManager?.settingsFlow?.map { 
        it.trashEnabled to it.trashAutoDeleteDays 
    }?.stateIn(viewModelScope, SharingStarted.Eagerly, true to 30)

    // Smart Deduplication setting
    private val smartDeduplicationEnabled = settingsManager?.settingsFlow?.map { 
        it.smartDeduplicationEnabled 
    }?.stateIn(viewModelScope, SharingStarted.Eagerly, true) ?: kotlinx.coroutines.flow.MutableStateFlow(true)
    internal val passwordTagFields = customFieldRepository?.observePasswordTagFields() ?: flowOf(emptyList<CustomField>())

    // Cache only type metadata for the list; decoding runs off the UI thread and never writes data.
    val contentBlockTypes = (customFieldRepository?.observeContentBlockFields()
        ?: kotlinx.coroutines.flow.flowOf(emptyList<CustomField>()))
        .map { fields -> takagi.ru.monica.data.model.buildPasswordContentTypeIndex(fields) }
        .flowOn(kotlinx.coroutines.Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()
    
    private val _categoryFilter = MutableStateFlow<CategoryFilter>(CategoryFilter.All)
    private val nativeKeePassReaders = mutableMapOf<Long, Int>()
    val categoryFilter = _categoryFilter.asStateFlow()
    private val archiveFilterController = PasswordArchiveFilterController()

    private val _mdbxFoldersByDatabase = MutableStateFlow<Map<Long, List<MdbxStoredFolderEntry>>>(emptyMap())
    val mdbxFoldersByDatabase: StateFlow<Map<Long, List<MdbxStoredFolderEntry>>> =
        _mdbxFoldersByDatabase.asStateFlow()

    private val _expandedGroups = MutableStateFlow<Set<String>>(emptySet())
    val expandedGroups: StateFlow<Set<String>> = _expandedGroups.asStateFlow()

    fun toggleExpandedGroup(groupKey: String) {
        _expandedGroups.value = if (_expandedGroups.value.contains(groupKey)) {
            _expandedGroups.value - groupKey
        } else {
            _expandedGroups.value + groupKey
        }
    }

    fun clearExpandedGroups() {
        _expandedGroups.value = emptySet()
    }

    private val _fastScrollRequestKey = MutableStateFlow(0)
    val fastScrollRequestKey: StateFlow<Int> = _fastScrollRequestKey.asStateFlow()
    private val _fastScrollProgress = MutableStateFlow(0f)
    val fastScrollProgress: StateFlow<Float> = _fastScrollProgress.asStateFlow()
    private val _passwordListScrollIndex = MutableStateFlow(0)
    val passwordListScrollIndex: StateFlow<Int> = _passwordListScrollIndex.asStateFlow()
    private val _passwordListScrollOffset = MutableStateFlow(0)
    val passwordListScrollOffset: StateFlow<Int> = _passwordListScrollOffset.asStateFlow()
    private val _passwordListScrollAnchorKey = MutableStateFlow<String?>(null)
    val passwordListScrollAnchorKey: StateFlow<String?> = _passwordListScrollAnchorKey.asStateFlow()

    private val categoriesSource = repository.getAllCategories()
        .distinctUntilChanged()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), replay = 1)
    val categoriesReady: StateFlow<Boolean> = categoriesSource
        .map { true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val categories = categoriesSource
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    
    private val _isAuthenticated = MutableStateFlow(false)
    val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()
    private var hasLoggedDecryptAuthStateWarning = false

    init {
        restoreLastCategoryFilter()
        observeInvalidCustomCategoryFilter()
    }
    
    fun getBitwardenFolders(vaultId: Long): Flow<List<BitwardenFolder>> {
        return repository.getBitwardenFoldersByVaultId(vaultId)
    }

    fun getMdbxFolders(databaseId: Long): Flow<List<MdbxStoredFolderEntry>> {
        return mdbxFoldersByDatabase.map { foldersByDatabase ->
            foldersByDatabase[databaseId].orEmpty()
        }.distinctUntilChanged()
    }

    fun refreshMdbxFolders(databaseId: Long) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    repository.listMdbxFolders(databaseId)
                }
            }.onSuccess { folders ->
                _mdbxFoldersByDatabase.value = _mdbxFoldersByDatabase.value + (databaseId to folders)
            }.onFailure { error ->
                Log.w("PasswordViewModel", "Failed to refresh MDBX folders for database $databaseId", error)
            }
        }
    }

    fun requestFastScroll(progress: Float) {
        val safeProgress = progress.coerceIn(0f, 1f)
        val nextRequestKey = _fastScrollRequestKey.value + 1
        _fastScrollProgress.value = safeProgress
        _fastScrollRequestKey.value = nextRequestKey
        if (PASSWORD_SCROLL_DEBUG_LOGS_ENABLED) {
            Log.d(
                PASSWORD_SCROLL_LOG_TAG,
                "source=v1_request_fast_scroll progress=$safeProgress requestKey=$nextRequestKey"
            )
        }
    }

    fun updateFastScrollProgress(progress: Float) {
        _fastScrollProgress.value = progress.coerceIn(0f, 1f)
    }

    fun updatePasswordListScrollPosition(
        index: Int,
        offset: Int,
        anchorKey: String? = null,
        source: String = "unknown"
    ) {
        val safeIndex = index.coerceAtLeast(0)
        val safeOffset = offset.coerceAtLeast(0)
        val previousIndex = _passwordListScrollIndex.value
        val previousOffset = _passwordListScrollOffset.value
        val previousAnchorKey = _passwordListScrollAnchorKey.value
        val indexChanged = previousIndex != safeIndex
        val offsetChanged = previousOffset != safeOffset
        val anchorChanged = previousAnchorKey != anchorKey
        if (indexChanged) {
            _passwordListScrollIndex.value = safeIndex
        }
        if (offsetChanged) {
            _passwordListScrollOffset.value = safeOffset
        }
        if (anchorChanged) {
            _passwordListScrollAnchorKey.value = anchorKey
        }
        if (PASSWORD_SCROLL_DEBUG_LOGS_ENABLED && (indexChanged || offsetChanged || anchorChanged)) {
            Log.d(
                PASSWORD_SCROLL_LOG_TAG,
                "source=$source old=$previousIndex/$previousOffset anchor=$previousAnchorKey new=$safeIndex/$safeOffset anchor=$anchorKey"
            )
        }
    }

    private val searchTerms = searchQuery.map { it.trim() }.distinctUntilChanged()

    private val passwordFlowSharingStarted = SharingStarted.WhileSubscribed(5000)

    // Room invalidation trackers are relatively expensive on large vaults.
    // Share the two raw tables across filtered, decrypted and metadata-only consumers.
    private val rawAllPasswordsSource: SharedFlow<List<PasswordEntry>> =
        repository.getAllPasswordEntries().shareIn(
            scope = viewModelScope,
            started = passwordFlowSharingStarted,
            replay = 1,
        )

    private val rawArchivedPasswordsSource: SharedFlow<List<PasswordEntry>> =
        repository.getArchivedEntries().shareIn(
            scope = viewModelScope,
            started = passwordFlowSharingStarted,
            replay = 1,
        )

    /** Invalidate the covered detail on a change to this project, including an encrypted password-only edit. */
    internal suspend fun awaitDetailRowsChange(selected: PasswordEntry, shown: List<PasswordEntry>) {
        val key = selected.passwordProjectKey()
        val expected = shown.associateBy { it.id }
        rawAllPasswordsSource.map { rows -> rows.filter { it.passwordProjectKey() == key }.associateBy { it.id } != expected }
            .flowOn(Dispatchers.Default).first { it }
    }

    internal fun filterNativeListRows(
        rows: List<PasswordEntry>, scope: takagi.ru.monica.keepass.KeePassPasswordNativeScope, query: String,
    ): List<PasswordEntry> {
        val store = monicaKeePassStore ?: return emptyList()
        val scoped = store.filterScope(rows, scope)
        val term = query.trim().lowercase()
        if (term.isEmpty()) return scoped
        return scoped.filter { row ->
            term in row.title.lowercase() || term in row.username.lowercase() || term in row.website.lowercase() ||
                term in row.appName.lowercase() || term in row.appPackageName.lowercase() ||
                store.tags(row.id).any { it.contains(term, ignoreCase = true) } ||
                store.fields(row.id).any { field ->
                    !field.title.startsWith("monica.", ignoreCase = true) &&
                        (term in field.title.lowercase() || (!field.isProtected && term in field.value.lowercase()))
                }
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    internal fun nativeListSearch(
        rows: List<PasswordEntry>,
        snapshot: takagi.ru.monica.keepass.KeePassMonicaPasswordStore.Snapshot? = null,
    ): Flow<List<PasswordEntry>> {
        val generation = snapshot?.appGeneration ?: SessionManager.lockGeneration.value
        fun isCurrent() = SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation &&
            (snapshot == null || monicaKeePassStore?.isPublished(snapshot) == true)
        return combine(
            searchTerms, SessionManager.isUnlocked, SessionManager.lockGeneration,
            KeePassKdbxService.nativeLockVersions, monicaKeePassStore?.presentationSnapshots ?: flowOf(emptyMap()),
        ) { term, _, _, _, _ ->
            if (isCurrent()) term.isNotEmpty() else null
        }.distinctUntilChanged().flatMapLatest { searching ->
            when (searching) {
                true -> searchRows(rows, generation)
                false -> flowOf(rows)
                null -> flowOf(emptyList())
            }
        }.flowOn(Dispatchers.Default).map { matches ->
            // Recheck on the receiving side of the dispatcher buffer.
            if (isCurrent()) matches else emptyList()
        }
    }

    private fun nativeSearchFields(rows: List<PasswordEntry>): List<SearchFieldRow> = buildList {
        val store = monicaKeePassStore ?: return@buildList
        for (row in rows) {
            if (!takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(row.id)) continue
            store.tags(row.id).forEach { tag -> add(SearchFieldRow(row.id, "", tag)) }
            store.fields(row.id).forEach { field ->
                if (!field.title.startsWith("monica.", ignoreCase = true)) {
                    add(SearchFieldRow(row.id, field.title, if (field.isProtected) "" else field.value))
                }
            }
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun searchRows(
        rows: List<PasswordEntry>, generation: Long, previewMainFields: Boolean = false,
    ): Flow<List<PasswordEntry>> = flow {
        val snapshot = PasswordSearchSnapshot.prepare(rows)
        val native = nativeSearchFields(rows)
        val roomIds = rows.mapNotNull { it.id.takeIf { id -> id > 0 } }
        val fields = (customFieldRepository?.observeSearchRows(roomIds) ?: flowOf(emptyList()))
            .catch { error ->
                if (error is kotlinx.coroutines.CancellationException) throw error
                Log.w("PasswordViewModel", "Custom field search unavailable: ${error.javaClass.simpleName}")
                emit(emptyList())
            }.mapLatest { PasswordSearchSnapshot.fields(if (native.isEmpty()) it else it + native) }
        // A sync transaction can delay the first custom-field read. Publish known matches
        // immediately, but only report no results once all searchable fields are available.
        val available: Flow<Map<Long, List<String>>?> = fields
        val updates = if (previewMainFields) available.onStart { emit(null) } else available
        emitAll(updates.distinctUntilChanged().transformLatest { values ->
            coroutineScope {
                // The first keystroke can use Kotlin immediately. A new field snapshot,
                // scope or session cancels both the packer and its query collector.
                val packing = values?.let { async(Dispatchers.Default) { snapshot.prepareNative(it) } }
                emitAll(searchTerms.filter { it.isNotEmpty() }.mapLatest { term ->
                    val native = packing?.takeIf { it.isCompleted }?.await()
                    val matches = snapshot.filter(rows, values.orEmpty(), term, native)
                    when {
                        !SessionManager.isUnlocked.value || generation != SessionManager.lockGeneration.value -> emptyList()
                        term != searchQuery.value.trim() -> null
                        values == null && matches.isEmpty() -> null
                        else -> matches
                    }
                }.filterNotNull())
            }
        })
    }

    private val passwordEntriesSource: Flow<List<PasswordEntry>> = combine(
        searchTerms.map { it.isNotEmpty() }.distinctUntilChanged(),
        _categoryFilter, SessionManager.isUnlocked, SessionManager.lockGeneration,
    ) { searching, filter, unlocked, generation ->
        PasswordEntriesFilterRequest(searching, if (searching && unlocked) generation else null, filter)
    }
        .distinctUntilChanged()
        .flatMapLatest { request ->
            val searching = request.searching
            val filter = request.filter
            val localCategoryIdsInScope =
                (filter as? CategoryFilter.Custom)?.categoryId?.let(::setOf).orEmpty()
            val nativeScope = takagi.ru.monica.keepass.KeePassPasswordNativeScope.from(filter)
            val baseFlow: Flow<List<PasswordEntry>> = if (searching && request.generation == null) {
                flowOf(emptyList())
            } else if (nativeScope != null && monicaKeePassStore != null) {
                val scoped = monicaKeePassStore.rows(nativeScope.databaseId).map { rows ->
                    monicaKeePassStore.filterScope(rows, nativeScope)
                }.catch { error ->
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    Log.w("PasswordViewModel", "KeePass original-vault read failed: ${error.javaClass.simpleName}")
                    emit(emptyList())
                }
                if (!searching) scoped else scoped.flatMapLatest { searchRows(it, checkNotNull(request.generation)) }
            } else if (searching) {
                val source = if (filter is CategoryFilter.Archived) rawArchivedPasswordsSource else rawAllPasswordsSource
                val scoped = source.map { rows ->
                    if (filter is CategoryFilter.LocalOnly) filterLocalOnlyComparedToBitwarden(rows)
                    else applyCategoryFilterInMemory(rows, filter, localCategoryIdsInScope)
                }
                // Sync status updates can invalidate Room without changing the searchable rows.
                val mdbx = filter is CategoryFilter.MdbxDatabase || filter is CategoryFilter.MdbxFolderFilter
                // KeePass tags and fields live outside PasswordEntry and can change independently.
                val changes = scoped.distinctUntilChanged { old, new ->
                    old == new && new.none { it.keepassDatabaseId != null }
                }
                changes.flatMapLatest {
                    searchRows(it, checkNotNull(request.generation), previewMainFields = mdbx)
                }
            } else {

                when (filter) {
                    is CategoryFilter.All -> rawAllPasswordsSource
                    is CategoryFilter.Archived -> rawArchivedPasswordsSource
                    is CategoryFilter.Local -> rawAllPasswordsSource.map { list ->
                        list.filter { it.isLocalOnlyEntry() }
                    }
                    is CategoryFilter.LocalOnly -> rawAllPasswordsSource.map { list ->
                        filterLocalOnlyComparedToBitwarden(list)
                    }
                    is CategoryFilter.Starred -> repository.getFavoritePasswordEntries()
                    is CategoryFilter.Uncategorized -> repository.getUncategorizedPasswordEntries()
                    is CategoryFilter.LocalStarred -> rawAllPasswordsSource.map { list ->
                        list.filter { it.isLocalOnlyEntry() && it.isFavorite }
                    }
                    is CategoryFilter.LocalUncategorized -> rawAllPasswordsSource.map { list ->
                        list.filter { it.isLocalOnlyEntry() && it.categoryId == null }
                    }
                    is CategoryFilter.Custom -> rawAllPasswordsSource.map { list ->
                        val categoryIds = localCategoryIdsInScope.ifEmpty { setOf(filter.categoryId) }
                        list.filter { entry ->
                            entry.isLocalOnlyEntry() && entry.categoryId in categoryIds
                        }
                    }
                    is CategoryFilter.KeePassDatabase -> repository.getPasswordEntriesByKeePassDatabase(filter.databaseId)
                    is CategoryFilter.KeePassGroupFilter -> repository.getPasswordEntriesByKeePassGroup(
                        filter.databaseId,
                        filter.groupPath,
                        filter.groupUuid
                    )
                    is CategoryFilter.KeePassDatabaseStarred -> rawAllPasswordsSource.map { list ->
                        list.filter { it.keepassDatabaseId == filter.databaseId && it.isFavorite }
                    }
                    is CategoryFilter.KeePassDatabaseUncategorized -> rawAllPasswordsSource.map { list ->
                        list.filter { it.keepassDatabaseId == filter.databaseId && it.keepassGroupPath.isNullOrBlank() }
                    }
                    is CategoryFilter.BitwardenVault -> repository.getPasswordEntriesByBitwardenVault(filter.vaultId)
                    is CategoryFilter.BitwardenFolderFilter -> repository.getPasswordEntriesByBitwardenFolder(
                        filter.vaultId,
                        filter.folderId
                    )
                    is CategoryFilter.BitwardenVaultStarred -> rawAllPasswordsSource.map { list ->
                        list.filter { it.bitwardenVaultId == filter.vaultId && it.isFavorite }
                    }
                    is CategoryFilter.BitwardenVaultUncategorized -> rawAllPasswordsSource.map { list ->
                        list.filter { it.bitwardenVaultId == filter.vaultId && it.bitwardenFolderId == null }
                    }
                    is CategoryFilter.MdbxDatabase -> rawAllPasswordsSource.map { list ->
                        list.filter { it.mdbxDatabaseId == filter.databaseId }
                    }
                    is CategoryFilter.MdbxFolderFilter -> rawAllPasswordsSource.map { list ->
                        list.filter { it.matchesMdbxFolder(filter.databaseId, filter.folderId) }
                    }
                }
            }
            // Combine with settings for smart deduplication logic
            combine(baseFlow, smartDeduplicationEnabled) { entries, smartDedupe ->
                // Dedupe logic:
                // 1. If searching, or explicit Local/KeePass/Bitwarden filter -> NO dedupe (show raw data).
                // 2. If "All" or other categories -> Apply Smart Dedupe if enabled.
                val isExplicitSourceView = when (filter) {
                    is CategoryFilter.BitwardenVault -> true
                    is CategoryFilter.BitwardenFolderFilter -> true // Explicit folder view
                    is CategoryFilter.KeePassDatabase -> true
                    is CategoryFilter.KeePassGroupFilter -> true
                    is CategoryFilter.KeePassDatabaseStarred -> true
                    is CategoryFilter.KeePassDatabaseUncategorized -> true
                    is CategoryFilter.Local -> true // Local view shows all local entries
                    is CategoryFilter.LocalOnly -> true
                    is CategoryFilter.LocalStarred -> true
                    is CategoryFilter.LocalUncategorized -> true
                    is CategoryFilter.BitwardenVaultStarred -> true
                    is CategoryFilter.BitwardenVaultUncategorized -> true
                    is CategoryFilter.MdbxDatabase -> true
                    is CategoryFilter.MdbxFolderFilter -> true
                    else -> false
                }
                
                // Smart dedupe is only for non-search "All" view and does not mutate source data.
                val shouldDedupe = !searching && !isExplicitSourceView && smartDedupe && filter is CategoryFilter.All
                val shouldKeepRawDisplay = searching || isExplicitSourceView
                
                if (shouldKeepRawDisplay) return@combine entries
                filterPasswordDisplayCandidates(entries) { candidates ->
                    val filtered = if (shouldDedupe) dedupeSmart(candidates) else candidates
                    filterGhostEntriesForDisplay(dedupeExactEntries(filtered))
                }
            }
        }
        .flowOn(kotlinx.coroutines.Dispatchers.Default)
    private val sharedPasswordEntriesSource: SharedFlow<List<PasswordEntry>> =
        passwordEntriesSource.shareIn(
            scope = viewModelScope,
            started = passwordFlowSharingStarted,
            replay = 1,
        )
    val passwordEntriesReady: StateFlow<Boolean> = sharedPasswordEntriesSource
        .map { true }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )
    val passwordEntries: StateFlow<List<PasswordEntry>> = sharedPasswordEntriesSource
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val allPasswordsSource: Flow<List<PasswordEntry>> = rawAllPasswordsSource
        .map { entries ->
            entries.map { entry ->
                entry.copy(password = inspectSecretState(entry).plainValueOrEmpty())
            }
        }
        .flowOn(kotlinx.coroutines.Dispatchers.Default)
    private val sharedAllPasswordsSource: SharedFlow<List<PasswordEntry>> =
        allPasswordsSource.shareIn(
            scope = viewModelScope,
            started = passwordFlowSharingStarted,
            replay = 1,
        )
    val allPasswordsReady: StateFlow<Boolean> = sharedAllPasswordsSource
        .map { true }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )
    val allPasswords: StateFlow<List<PasswordEntry>> = sharedAllPasswordsSource
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Lightweight stream for list metadata/lookup use-cases.
    // Keep password blank to avoid redundant decrypt work and avoid exposing ciphertext to UI consumers.
    private val allPasswordsForUiSource: Flow<List<PasswordEntry>> = rawAllPasswordsSource
        // Equal Room snapshots need no new metadata copies. Keep this downstream
        // of the raw source so search/custom-field refresh notifications are retained.
        .distinctUntilChanged()
        .map { entries ->
            entries.map { entry ->
                if (entry.password.isEmpty()) entry else entry.copy(password = "")
            }
        }
        .flowOn(kotlinx.coroutines.Dispatchers.Default)
    private val sharedAllPasswordsForUiSource: SharedFlow<List<PasswordEntry>> =
        allPasswordsForUiSource.shareIn(
            scope = viewModelScope,
            started = passwordFlowSharingStarted,
            replay = 1,
        )
    val allPasswordsForUiReady: StateFlow<Boolean> = sharedAllPasswordsForUiSource
        .map { true }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )
    val allPasswordsForUi: StateFlow<List<PasswordEntry>> = sharedAllPasswordsForUiSource
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Startup repair and offline-secret warming are important, but neither is required
    // to produce the first password-list frame. Defer them until the primary list
    // metadata and categories have emitted once, then give the UI a short settling
    // window before starting CPU/I/O-heavy maintenance.
    init {
        if (runStartupMaintenance) viewModelScope.launch {
            val ready = combine(passwordEntriesReady, allPasswordsForUiReady, categoriesReady) { entries, lookup, categories ->
                entries && lookup && categories
            }
            val foreground = ProcessLifecycleOwner.get().lifecycle.currentStateFlow.map { it == Lifecycle.State.RESUMED }
            runPasswordMaintenanceWhenReady(ready, foreground, SessionManager.isUnlocked, SessionManager.lockGeneration) { generation ->
                withContext(Dispatchers.IO) {
                    try {
                        val entries = repository.getAllPasswordEntries().first()
                        val detached = repairLegacyDetachedKeePassEntries(entries, generation)
                        val current = if (detached) repository.getAllPasswordEntries().first() else entries
                        val refresh = repairLegacyOwnershipConflicts(current, generation)
                        val warm = if (refresh) repository.getAllPasswordEntries().first() else current
                        withContext(Dispatchers.Default) { warmupBitwardenOfflineSecretCache(warm, generation) }
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        Log.w("PasswordViewModel", "Deferred password maintenance failed", error)
                    }
                }
            }
        }
    }

    // Lightweight archive stream for Vault V2. Password contents stay out of list state.
    private val archivedPasswordsForUiSource: Flow<List<PasswordEntry>> = rawArchivedPasswordsSource
        .distinctUntilChanged()
        .map { entries ->
            entries.map { entry ->
                if (entry.password.isEmpty()) entry else entry.copy(password = "")
            }
        }
        .flowOn(kotlinx.coroutines.Dispatchers.Default)
    private val sharedArchivedPasswordsForUiSource: SharedFlow<List<PasswordEntry>> =
        archivedPasswordsForUiSource.shareIn(
            scope = viewModelScope,
            started = passwordFlowSharingStarted,
            replay = 1,
        )
    val archivedPasswordsForUiReady: StateFlow<Boolean> = sharedArchivedPasswordsForUiSource
        .map { true }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )
    val archivedPasswordsForUi: StateFlow<List<PasswordEntry>> = sharedArchivedPasswordsForUiSource
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val archivedPasswords: StateFlow<List<PasswordEntry>> = rawArchivedPasswordsSource
        .map { entries ->
            entries.map { entry ->
                entry.copy(password = inspectSecretState(entry).plainValueOrEmpty())
            }
        }
        .flowOn(kotlinx.coroutines.Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    /**
     * Smart display deduplication for the "All" view.
     *
     * Only rows with an explicit replica/source identity are collapsed. A
     * normal local row is an independent record, so identical title/account/
     * website/password values must remain visible as separate items.
     */
    private fun dedupeSmart(entries: List<PasswordEntry>): List<PasswordEntry> {
        if (entries.size <= 1) return entries

        val indexById = entries.mapIndexed { index, entry -> entry.id to index }.toMap()
        val accountGroups = entries.groupBy { buildDedupeKey(it) }
        val deduped = mutableListOf<PasswordEntry>()

        for ((_, groupEntries) in accountGroups) {
            if (groupEntries.size <= 1) {
                deduped.addAll(groupEntries)
                continue
            }

            val decrypted = groupEntries.map { entry ->
                entry to runCatching { securityManager.decryptData(entry.password) }.getOrNull()
            }

            // Only collapse rows that carry an explicit source identity. A
            // normal local row has no such identity, and two local rows may be
            // intentionally identical; keeping one here made a second entry
            // look as if it had overwritten the first one.
            deduped += dedupePasswordDisplayRows(decrypted, ::pickBestEntry)
        }

        return deduped.sortedBy { indexById[it.id] ?: Int.MAX_VALUE }
    }

    private fun applyCategoryFilterInMemory(
        entries: List<PasswordEntry>,
        filter: CategoryFilter,
        localCategoryIdsInScope: Set<Long> = emptySet(),
    ): List<PasswordEntry> {
        return when (filter) {
            is CategoryFilter.All -> entries
            is CategoryFilter.Archived -> entries
            is CategoryFilter.Local -> entries.filter { it.isLocalOnlyEntry() }
            is CategoryFilter.LocalOnly -> entries // handled separately because it needs full dataset comparison
            is CategoryFilter.Starred -> entries.filter { it.isFavorite }
            is CategoryFilter.Uncategorized -> entries.filter { it.categoryId == null }
            is CategoryFilter.LocalStarred -> entries.filter { it.isLocalOnlyEntry() && it.isFavorite }
            is CategoryFilter.LocalUncategorized -> entries.filter { it.isLocalOnlyEntry() && it.categoryId == null }
            is CategoryFilter.Custom -> {
                val categoryIds = localCategoryIdsInScope.ifEmpty { setOf(filter.categoryId) }
                entries.filter { it.categoryId in categoryIds && it.isLocalOnlyEntry() }
            }
            is CategoryFilter.KeePassDatabase -> entries.filter { it.keepassDatabaseId == filter.databaseId }
            is CategoryFilter.KeePassGroupFilter -> entries.filter {
                takagi.ru.monica.ui.KeePassGroupFilterIdentity(
                    databaseId = filter.databaseId,
                    groupPath = filter.groupPath,
                    groupUuid = filter.groupUuid
                ).matches(
                    itemDatabaseId = it.keepassDatabaseId,
                    itemGroupPath = it.keepassGroupPath,
                    itemGroupUuid = it.keepassGroupUuid
                )
            }
            is CategoryFilter.KeePassDatabaseStarred -> entries.filter {
                it.keepassDatabaseId == filter.databaseId && it.isFavorite
            }
            is CategoryFilter.KeePassDatabaseUncategorized -> entries.filter {
                it.keepassDatabaseId == filter.databaseId && it.keepassGroupPath.isNullOrBlank()
            }
            is CategoryFilter.BitwardenVault -> entries.filter { it.bitwardenVaultId == filter.vaultId }
            is CategoryFilter.BitwardenFolderFilter -> entries.filter {
                it.bitwardenVaultId == filter.vaultId && it.bitwardenFolderId == filter.folderId
            }
            is CategoryFilter.BitwardenVaultStarred -> entries.filter {
                it.bitwardenVaultId == filter.vaultId && it.isFavorite
            }
            is CategoryFilter.BitwardenVaultUncategorized -> entries.filter {
                it.bitwardenVaultId == filter.vaultId && it.bitwardenFolderId == null
            }
            is CategoryFilter.MdbxDatabase -> entries.filter { it.mdbxDatabaseId == filter.databaseId }
            is CategoryFilter.MdbxFolderFilter -> entries.filter {
                it.matchesMdbxFolder(filter.databaseId, filter.folderId)
            }
        }
    }

    private fun PasswordEntry.matchesMdbxFolder(databaseId: Long, folderId: String): Boolean {
        if (mdbxDatabaseId != databaseId) return false
        val normalizedFolderId = folderId.trim()
        val explicitFolderId = mdbxFolderId?.trim().orEmpty()
        if (normalizedFolderId.equals("root", ignoreCase = true)) {
            return explicitFolderId.isBlank() && categoryId == null
        }
        if (explicitFolderId.isNotBlank()) {
            return explicitFolderId == normalizedFolderId
        }
        val categoryIdFromFolder = normalizedFolderId
            .removePrefix("category:")
            .takeIf { it != normalizedFolderId }
            ?.toLongOrNull()
        return categoryIdFromFolder != null && categoryId == categoryIdFromFolder
    }

    private fun filterGhostEntriesForDisplay(entries: List<PasswordEntry>): List<PasswordEntry> {
        val ghostIds = findGhostDisplayIds(
            entries = entries,
            idOf = PasswordEntry::id,
            groupKeyOf = ::buildGhostGroupKey,
            isPasswordMode = { entry ->
                entry.loginType.equals("PASSWORD", ignoreCase = true)
            },
            shouldFilterGhost = { entry ->
                !entry.isLocalOnlyEntry() || entry.hasOwnershipConflict()
            },
            resolveSecret = { entry -> inspectSecretState(entry).plainValueOrEmpty() },
        )
        if (ghostIds.isEmpty()) return entries
        return entries.filterNot { it.id in ghostIds }
    }

    /**
     * Collapse exact duplicated entries caused by repeated sync/import records.
     * We keep one best row for each identical source+account+password signature.
     */
    private fun dedupeExactEntries(entries: List<PasswordEntry>): List<PasswordEntry> {
        if (entries.size <= 1) return entries

        val indexById = entries.mapIndexed { index, entry -> entry.id to index }.toMap()
        val deduped = entries
            .groupBy { buildExactDisplayKey(it) }
            .values
            .mapNotNull { pickBestEntry(it) }

        return deduped.sortedBy { indexById[it.id] ?: Int.MAX_VALUE }
    }

    private fun buildExactDisplayKey(entry: PasswordEntry): String {
        val stableIdentity = passwordDisplayStableIdentityKey(entry)
        // The replica group may contain intentional same-target multi-password
        // siblings. The smart path handles cross-target replicas; this exact
        // fallback must keep each persisted sibling visible.
        val sourceKey = if (stableIdentity.isNullOrBlank() || stableIdentity.startsWith("replica:")) {
            "row:${entry.id}"
        } else {
            stableIdentity
        }

        return listOf(
            sourceKey,
            normalizeComparableText(entry.title),
            normalizeComparableText(entry.username),
            normalizeWebsiteForGhostGrouping(entry.website),
            entry.password
        ).joinToString("|")
    }

    private fun buildGhostGroupKey(entry: PasswordEntry): String {
        val sourceKey = when (val ownership = entry.resolveOwnership()) {
            is PasswordOwnership.Conflict ->
                "conflict:${entry.keepassDatabaseId}:${entry.bitwardenVaultId}:${entry.keepassEntryUuid.orEmpty()}:${entry.bitwardenCipherId.orEmpty()}"
            is PasswordOwnership.Bitwarden ->
                if (!entry.bitwardenCipherId.isNullOrBlank()) {
                    "bw:${ownership.vaultId}:${entry.bitwardenCipherId}"
                } else {
                    "bw-local:${ownership.vaultId}:${entry.bitwardenFolderId.orEmpty()}"
                }
            is PasswordOwnership.KeePass ->
                "kp:${ownership.databaseId}:${entry.keepassGroupPath.orEmpty()}"
            is PasswordOwnership.Mdbx ->
                "mdbx:${ownership.databaseId}"
            PasswordOwnership.MonicaLocal -> "local"
        }

        val title = normalizeComparableText(entry.title)
        val username = normalizeComparableText(entry.username)
        val website = normalizeWebsiteForGhostGrouping(entry.website)
        return "$sourceKey|$title|$website|$username"
    }

    private fun normalizeWebsiteForGhostGrouping(value: String): String {
        val raw = value.trim()
        if (raw.isEmpty()) return ""
        return raw
            .lowercase(Locale.ROOT)
            .removePrefix("http://")
            .removePrefix("https://")
            .removePrefix("www.")
            .trimEnd('/')
    }

    private fun pickBestEntry(candidates: List<PasswordEntry>): PasswordEntry? {
        return candidates.maxWithOrNull(
            compareBy<PasswordEntry> { it.notes.length }
                .thenBy { it.website.length }
                .thenBy { it.username.length }
                .thenBy { if (it.isFavorite) 1 else 0 }
                .thenBy { if (it.hasOwnershipConflict()) 2 else if (!it.isLocalOnlyEntry()) 1 else 0 }
                .thenBy { it.updatedAt.time }
        )
    }

    private data class BitwardenComparableSignature(
        val username: String,
        val title: String,
        val domain: String
    )

    /**
     * "Local only" means:
     * 1) not a KeePass item
     * 2) not an already-synced Bitwarden cipher
     * 3) no matching item exists in any Bitwarden vault
     */
    private fun filterLocalOnlyComparedToBitwarden(entries: List<PasswordEntry>): List<PasswordEntry> {
        if (entries.isEmpty()) return emptyList()

        val bitwardenIndexByUsername = entries
            .asSequence()
            .filter { it.keepassDatabaseId == null && it.bitwardenVaultId != null && it.bitwardenCipherId != null }
            .map {
                BitwardenComparableSignature(
                    username = normalizeComparableText(it.username),
                    title = normalizeComparableText(it.title),
                    domain = extractComparableDomain(it.website)
                )
            }
            .filter { it.username.isNotBlank() && (it.title.isNotBlank() || it.domain.isNotBlank()) }
            .groupBy { it.username }

        return entries.filter { entry ->
            isLocalOnlyComparedToBitwarden(entry, bitwardenIndexByUsername)
        }
    }

    private fun isLocalOnlyComparedToBitwarden(
        entry: PasswordEntry,
        bitwardenIndexByUsername: Map<String, List<BitwardenComparableSignature>>
    ): Boolean {
        if (!entry.isLocalOnlyEntry()) return false
        if (entry.bitwardenCipherId != null) return false

        val username = normalizeComparableText(entry.username)
        if (username.isBlank()) return true

        val domain = extractComparableDomain(entry.website)
        val title = normalizeComparableText(entry.title)
        if (domain.isBlank() && title.isBlank()) return true

        val candidates = bitwardenIndexByUsername[username] ?: return true
        val matched = candidates.any { candidate ->
            (domain.isNotBlank() && domain == candidate.domain) ||
                (title.isNotBlank() && title == candidate.title)
        }
        return !matched
    }

    private fun normalizeComparableText(value: String): String {
        return value.trim().lowercase(Locale.ROOT)
    }


    private fun extractComparableDomain(value: String): String {
        val raw = value.trim()
        if (raw.isEmpty()) return ""

        return runCatching {
            val withScheme = if (raw.contains("://")) raw else "https://$raw"
            val host = URI(withScheme).host?.lowercase(Locale.ROOT)?.removePrefix("www.") ?: ""
            if (host.isNotBlank()) host else raw
                .lowercase(Locale.ROOT)
                .removePrefix("http://")
                .removePrefix("https://")
                .removePrefix("www.")
                .substringBefore('/')
        }.getOrElse {
            raw.lowercase(Locale.ROOT)
                .removePrefix("http://")
                .removePrefix("https://")
                .removePrefix("www.")
                .substringBefore('/')
        }.trim()
    }

    private fun buildDedupeKey(entry: PasswordEntry): String {
        val title = normalizeDedupeText(entry.title)
        val username = normalizeDedupeText(entry.username)
        val website = normalizeWebsiteForDedupe(entry.website)
        return "$title|$username|$website"
    }

    private fun normalizeDedupeText(value: String): String {
        return value.trim().lowercase(Locale.ROOT)
    }

    private fun normalizeWebsiteForDedupe(value: String): String {
        val raw = value.trim()
        if (raw.isEmpty()) return ""

        return runCatching {
            val withScheme = if (raw.contains("://")) raw else "https://$raw"
            val uri = URI(withScheme)
            val host = (uri.host ?: "").lowercase(Locale.ROOT).removePrefix("www.")
            if (host.isEmpty()) return@runCatching raw.lowercase(Locale.ROOT).trimEnd('/')

            val port = uri.port
            val hostWithPort = if (port == -1 || port == 80 || port == 443) host else "$host:$port"
            val path = (uri.path ?: "").trim().trimEnd('/').lowercase(Locale.ROOT)
            if (path.isBlank()) hostWithPort else "$hostWithPort$path"
        }.getOrElse {
            raw.lowercase(Locale.ROOT)
                .removePrefix("http://")
                .removePrefix("https://")
                .removePrefix("www.")
                .trimEnd('/')
        }
    }

    private fun decryptForDisplay(encryptedPassword: String): String {
        return decodePasswordOrNull(encryptedPassword).orEmpty()
    }

    fun inspectSecretState(entry: PasswordEntry): SecretValueState {
        if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(entry.id)) {
            val current = monicaKeePassStore?.get(entry.id) ?: return SecretValueState.Unreadable(passwordProviderRegistry.sourceOf(entry))
            return if (current.password.isEmpty()) SecretValueState.Empty else SecretValueState.Available(current.password)
        }
        return passwordProviderRegistry.inspectSecret(entry)
    }

    /** Details retain only a safe error category from the same read, with no retry or key probing. */
    fun inspectDetailSecretState(entry: PasswordEntry): SecretValueState {
        if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(entry.id) ||
            passwordProviderRegistry.sourceOf(entry) != PasswordSource.Local) return inspectSecretState(entry)
        var reason = takagi.ru.monica.ui.model.PasswordReadFailure.UNKNOWN
        val decoded = decodePasswordOrNull(entry.password) { error ->
            reason = takagi.ru.monica.ui.model.PasswordReadFailure.from(error)
        }
        return when (decoded) {
            null -> SecretValueState.Unreadable(PasswordSource.Local, reason)
            "" -> SecretValueState.Empty
            else -> SecretValueState.Available(decoded)
        }
    }

    fun hasOwnershipConflict(entry: PasswordEntry): Boolean = entry.hasOwnershipConflict()

    internal suspend fun readPasswordDetail(id: Long): takagi.ru.monica.repository.PasswordDetailSnapshot? {
        if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(id)) return monicaKeePassStore?.detail(id)
        repository.readMdbxPasswordDetail(id)?.let { return it }
        val entry = getRawPasswordEntryById(id) ?: return null
        return takagi.ru.monica.repository.PasswordDetailSnapshot(entry, getCustomFieldsByEntryIdSync(id))
    }
    internal suspend fun readMdbxPasswordDetailGroup(
        primary: takagi.ru.monica.repository.PasswordDetailSnapshot,
        onVerifiedMembers: ((List<takagi.ru.monica.repository.PasswordDetailSnapshot>) -> Unit)? = null,
    ) =
        repository.readMdbxPasswordDetailGroup(primary, onVerifiedMembers)

    suspend fun getRawPasswordEntryById(id: Long, forEdit: Boolean = false): PasswordEntry? {
        if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(id)) return monicaKeePassStore?.get(id, forEdit)
        mdbxPasswordEditor?.takeIf { it.isOpen }?.let { editor ->
            if (!forEdit) editor.entry(id)?.let { return it }
            repository.getMdbxEditorIdentity(id)?.let { return editor.load(it) }
        }
        val entry = repository.getPasswordEntryById(id) ?: return null
        return normalizeLegacyOwnershipMetadata(entry)
    }

    internal class GeneratorAnalysis(val pattern: PasswordPattern, val isCurrent: () -> Boolean)

    /** Analyze only while the generator is collecting. Never send stored secrets to Compose. */
    internal fun generatorPattern(): Flow<GeneratorAnalysis?> {
        val keepass = if (appContext != null && localKeePassDatabaseDao != null) {
            KeePassKdbxService(appContext, localKeePassDatabaseDao, securityManager)
        } else null
        val vaults = bitwardenRepository?.getAllVaultsFlow()?.map { accounts ->
            accounts.filterNot { it.isLocked }.map { it.id }.toSet()
        }?.distinctUntilChanged() ?: flowOf(emptySet())
        return combine(
            repository.getAllPasswordEntries().distinctUntilChanged(), vaults,
            KeePassKdbxService.nativeLockVersions, SessionManager.lockGeneration, SecurityManager.dataReadGeneration,
        ) { entries, unlockedVaults, locks, generation, keys ->
            val jobContext = currentCoroutineContext()
            fun current() = SessionManager.isUnlocked.value &&
                generation == SessionManager.lockGeneration.value && keys == SecurityManager.dataReadGeneration.value &&
                locks == KeePassKdbxService.nativeLockVersions.value
            if (!current()) return@combine null
            val sessions = unlockedVaults.filter { bitwardenRepository?.isVaultUnlocked(it) == true }
                .associateWith { bitwardenRepository?.getVaultSessionGeneration(it) }
            val values = entries.asSequence().takeWhile {
                jobContext.ensureActive()
                current()
            }.filter { entry ->
                !entry.isArchived && !entry.isDeleted && !entry.hasOwnershipConflict() &&
                    entry.loginType == "PASSWORD" && entry.bitwardenCipherType == 1 &&
                    (entry.bitwardenVaultId == null || entry.bitwardenVaultId in sessions) &&
                    (entry.keepassDatabaseId == null || keepass?.isDatabaseUnlocked(entry.keepassDatabaseId) == true)
            }.mapNotNull { entry ->
                (inspectSecretState(entry) as? SecretValueState.Available)?.value
            }
            val pattern = PasswordPattern.analyze(values)
            val analysis = GeneratorAnalysis(pattern) {
                current() && sessions.all { (id, stamp) ->
                    bitwardenRepository?.isVaultUnlocked(id) == true &&
                        bitwardenRepository.getVaultSessionGeneration(id) == stamp
                }
            }
            analysis.takeIf { it.isCurrent() }
        }.flowOn(Dispatchers.IO)
    }

    /** Read-only suggestion snapshot: never normalize ownership or expose encrypted values to UI. */
    suspend fun getGeneratorSuggestionValues(
        username: Boolean,
        isAccessible: (PasswordEntry) -> Boolean,
    ): List<String> = withContext(Dispatchers.IO) {
        if (!SessionManager.isUnlocked.value) return@withContext emptyList()
        val values = repository.getAllPasswordEntries().first()
            .filter { !it.isDeleted && !it.isArchived && !it.hasOwnershipConflict() && isAccessible(it) }
            .mapNotNull { entry ->
                if (username) entry.username
                else (inspectSecretState(entry) as? SecretValueState.Available)?.value
            }
        if (SessionManager.isUnlocked.value) values else emptyList()
    }

    suspend fun getRawActivePasswordEntries(): List<PasswordEntry> {
        val native = mdbxPasswordEditor?.entries().orEmpty().associateBy { it.id }
        val entries = repository.getAllPasswordEntries().first().map { native[it.id] ?: it }
        val normalizedEntries = ArrayList<PasswordEntry>(entries.size)
        entries.forEach { entry ->
            normalizedEntries += normalizeLegacyOwnershipMetadata(entry)
        }
        return normalizedEntries
    }

    suspend fun getSecretValueStates(ids: List<Long>): Map<Long, SecretValueState> {
        return repository.getPasswordsByIds(ids).associate { entry ->
            entry.id to inspectSecretState(entry)
        }
    }

    suspend fun getBitwardenVaultCacheRiskSummary(vaultId: Long): BitwardenRepository.VaultCacheRiskSummary {
        val repositoryInstance = bitwardenRepository
            ?: throw IllegalStateException("Bitwarden repository unavailable")
        return repositoryInstance.getVaultCacheRiskSummary(vaultId)
    }

    suspend fun clearBitwardenVaultLocalCache(
        vaultId: Long,
        mode: BitwardenRepository.CacheClearMode
    ): BitwardenRepository.CacheClearResult {
        val repositoryInstance = bitwardenRepository
            ?: throw IllegalStateException("Bitwarden repository unavailable")
        val beforeEntryIds = repositoryInstance.getPasswordEntries(vaultId)
            .mapTo(linkedSetOf()) { it.id }
        val result = repositoryInstance.clearVaultLocalCache(vaultId, mode)
        if (beforeEntryIds.isNotEmpty()) {
            val afterEntryIds = repositoryInstance.getPasswordEntries(vaultId)
                .asSequence()
                .map { it.id }
                .toHashSet()
            beforeEntryIds
                .filterNot(afterEntryIds::contains)
                .forEach { entryId ->
                    bitwardenOfflineSecretCache?.clear(entryId)
                }
        }
        return result
    }

    private fun decodePasswordOrNull(rawPassword: String): String? = decodePasswordOrNull(rawPassword) {}

    private fun decodePasswordOrNull(rawPassword: String, onFailure: (Exception) -> Unit): String? {
        if (rawPassword.isEmpty()) return ""
        return try {
            unwrapPasswordLayersForDisplay(rawPassword)
        } catch (error: Exception) {
            onFailure(error)
            val forcedReauth = securityManager.handleVaultDecryptFailure(error)
            if (forcedReauth) {
                _isAuthenticated.value = false
            }
            if (!hasLoggedDecryptAuthStateWarning) {
                Log.w(
                    "PasswordViewModel",
                    "Skip decrypt due to auth/key state: ${error.message}, forcedReauth=$forcedReauth"
                )
                hasLoggedDecryptAuthStateWarning = true
            }
            null
        }
    }

    private fun loadBitwardenOfflineCachedSecret(entry: PasswordEntry): String? {
        return bitwardenOfflineSecretCache?.recall(entry)
    }

    private fun rememberBitwardenOfflineCachedSecret(entry: PasswordEntry, plainSecret: String) {
        if (plainSecret.isBlank()) return
        bitwardenOfflineSecretCache?.remember(entry, plainSecret)
    }

    suspend fun clearBitwardenOfflineSecretCacheForVault(vaultId: Long): Int {
        val cache = bitwardenOfflineSecretCache ?: return 0
        val entries = bitwardenRepository?.getPasswordEntries(vaultId).orEmpty()
        entries.forEach { entry -> cache.clear(entry.id) }
        return entries.size
    }

    private suspend fun warmupBitwardenOfflineSecretCache(entries: List<PasswordEntry>, generation: Long) {
        val cache = bitwardenOfflineSecretCache ?: return
        val context = currentCoroutineContext()
        entries.forEach { entry ->
            if (!entry.hasBitwardenCipherBinding() || entry.password.isBlank()) return@forEach
            context.ensureActive()
            if (!SessionManager.isUnlocked.value || generation != SessionManager.lockGeneration.value) return
            val decoded = decodePasswordOrNull(entry.password)
            if (!decoded.isNullOrBlank()) {
                context.ensureActive()
                if (!SessionManager.isUnlocked.value || generation != SessionManager.lockGeneration.value) return
                cache.remember(entry, decoded)
            }
        }
    }

    private suspend fun repairLegacyDetachedKeePassEntries(entries: List<PasswordEntry>, generation: Long): Boolean {
        val candidates = entries.filter { isLegacyDetachedKeePassEntry(it) }
        if (candidates.isEmpty()) return false

        val detached = commitLocalPasswordSave(generation) {
            val staleIds = candidates.mapNotNull { entry ->
                entry.id.takeIf { repository.readPasswordHistoryOwner(it) == entry && isLegacyDetachedKeePassEntry(entry) }
            }
            staleIds.chunked(500).forEach { repository.updateKeePassDatabaseForPasswords(it, null) }
            staleIds.size
        }
        Log.i(
            "PasswordViewModel",
            "Detached legacy KeePass-local password bindings: count=$detached"
        )
        return true
    }

    private suspend fun repairLegacyOwnershipConflicts(entries: List<PasswordEntry>, generation: Long): Boolean {
        var repairedCount = 0
        var refresh = false

        entries.forEach { entry ->
            if (!entry.hasOwnershipConflict()) return@forEach
            currentCoroutineContext().ensureActive()
            // The initial scan may have suspended for many rows. Compare the Room
            // snapshot before writing and keep native vault work outside Room.
            val nativeKeePass = takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(entry.id)
            val normalized = if (entry.mdbxDatabaseId != null || nativeKeePass) {
                val current = if (nativeKeePass) repository.getPasswordEntryById(entry.id)
                    else repository.readPasswordHistoryOwner(entry.id)
                check(SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation)
                if (current == entry) normalizeLegacyOwnershipConflictEntry(entry) else null
            } else commitLocalPasswordSave(generation) {
                if (repository.readPasswordHistoryOwner(entry.id) == entry) normalizeLegacyOwnershipConflictEntry(entry)
                else null
            }
            if (normalized != entry) refresh = true
            if (normalized != null && normalized != entry) repairedCount++
        }

        if (repairedCount > 0) {
            Log.i(
                "PasswordViewModel",
                "Repaired legacy ownership conflicts: count=$repairedCount"
            )
        }
        return refresh
    }

    private suspend fun normalizeLegacyOwnershipMetadata(entry: PasswordEntry): PasswordEntry {
        val keePassNormalized = normalizeLegacyDetachedKeePassEntry(entry)
        return normalizeLegacyOwnershipConflictEntry(keePassNormalized)
    }

    private suspend fun normalizeLegacyOwnershipConflictEntry(entry: PasswordEntry): PasswordEntry {
        if (!entry.hasOwnershipConflict()) return entry

        val hasKeePassIdentity =
            !entry.keepassEntryUuid.isNullOrBlank() ||
                !entry.keepassGroupUuid.isNullOrBlank() ||
                !entry.keepassGroupPath.isNullOrBlank()

        val hasBitwardenIdentity =
            !entry.bitwardenCipherId.isNullOrBlank() ||
                !entry.bitwardenRevisionDate.isNullOrBlank() ||
                entry.bitwardenLocalModified

        val normalized = when {
            hasBitwardenIdentity && !hasKeePassIdentity -> entry.clearKeePassBindingOnly()
            hasKeePassIdentity && !hasBitwardenIdentity -> entry.clearBitwardenBindingOnly()
            !hasKeePassIdentity && !hasBitwardenIdentity &&
                entry.keepassGroupPath.isNullOrBlank() &&
                entry.bitwardenFolderId.isNullOrBlank() -> {
                entry.clearKeePassBindingOnly().clearBitwardenBindingOnly()
            }

            else -> entry
        }

        if (normalized == entry) return entry

        repository.updatePasswordEntry(normalized)
        return repository.getPasswordEntryById(entry.id) ?: normalized
    }

    private fun PasswordEntry.clearKeePassBindingOnly(): PasswordEntry {
        return copy(
            keepassDatabaseId = null,
            keepassGroupPath = null,
            keepassEntryUuid = null,
            keepassGroupUuid = null
        )
    }

    private fun PasswordEntry.clearBitwardenBindingOnly(): PasswordEntry {
        return copy(
            bitwardenVaultId = null,
            bitwardenCipherId = null,
            bitwardenFolderId = null,
            bitwardenRevisionDate = null,
            bitwardenLocalModified = false
        )
    }

    private suspend fun normalizeLegacyDetachedKeePassEntry(entry: PasswordEntry): PasswordEntry {
        if (!isLegacyDetachedKeePassEntry(entry)) return entry
        repository.updateKeePassDatabaseForPasswords(listOf(entry.id), null)
        return repository.getPasswordEntryById(entry.id) ?: entry.copy(
            keepassDatabaseId = null,
            keepassGroupPath = null,
            keepassEntryUuid = null,
            keepassGroupUuid = null
        )
    }

    private suspend fun isLegacyDetachedKeePassEntry(entry: PasswordEntry): Boolean {
        val keepassDatabaseId = entry.keepassDatabaseId ?: return false
        if (entry.bitwardenVaultId != null || !entry.bitwardenCipherId.isNullOrBlank()) return false
        if (entry.categoryId != null) return true

        val keepassDatabaseExists = localKeePassDatabaseDao
            ?.getDatabaseById(keepassDatabaseId) != null
        if (keepassDatabaseExists) return false

        return entry.keepassEntryUuid.isNullOrBlank() && entry.keepassGroupUuid.isNullOrBlank()
    }

    private fun shouldPreserveUnreadableBitwardenPassword(
        existing: PasswordEntry?,
        incomingPassword: String
    ): Boolean {
        if (existing == null || incomingPassword.isNotEmpty()) return false
        if (existing.bitwardenVaultId == null || existing.bitwardenCipherId.isNullOrBlank()) return false
        if (existing.password.isBlank()) return false
        val secretState = inspectSecretState(existing)
        return secretState is SecretValueState.Unreadable && secretState.source is PasswordSource.Bitwarden
    }

    private fun resolvePasswordForUpdate(
        existing: PasswordEntry?,
        pendingEntry: PasswordEntry,
        incomingPassword: String
    ): String {
        return passwordProviderRegistry.resolvePasswordForStorage(
            existingEntry = existing,
            pendingEntry = pendingEntry,
            incomingPassword = incomingPassword
        )
    }

    /**
     * Historical data may contain nested encrypted payloads (ciphertext saved as plaintext, then encrypted again).
     * Try a few rounds and stop once value is stable.
     */
    private fun unwrapPasswordLayersForDisplay(value: String): String {
        var current = value
        repeat(3) { layer ->
            if (layer > 0 && securityManager.looksLikeMonicaCiphertext(current)) {
                // A successfully decrypted secret may itself start with C2|/V2|/MDK|.
                // Only attempt a legacy second layer when it has an actual GCM payload.
                // The stored outer layer must still decrypt successfully; its failure is never hidden.
                val payload = runCatching { android.util.Base64.decode(current.substringAfter('|'), android.util.Base64.DEFAULT) }.getOrNull()
                if (payload == null || payload.size < 28) return current
            }
            val decrypted = synchronized(decryptLock) {
                securityManager.decryptData(current)
            }
            if (decrypted == current) return current
            current = decrypted
        }
        return current
    }

    private suspend fun decodeHistoryPasswordForDisplay(entry: PasswordHistoryEntry): String {
        val parent = repository.readPasswordHistoryOwner(entry.entryId)
        val vaultId = parent?.bitwardenVaultId
        if (vaultId != null) {
            val store = requireNotNull(bitwardenPasswordHistoryStore)
            val session = store.captureSession(vaultId)
            check(entry.password.startsWith("MDK|")) { "Bitwarden password history requires MDK protection" }
            val decoded = securityManager.decryptData(entry.password)
            check(store.isSessionCurrent(session)) { "History session changed" }
            return decoded
        }
        val decoded = decryptForDisplay(entry.password)
        if (decoded.isEmpty()) return ""
        val stableEncoded = securityManager.encryptDataLegacyCompat(decoded)
        if (stableEncoded != entry.password) repository.updatePasswordHistoryPassword(entry.id, stableEncoded)
        return decoded
    }

    internal fun holdNativeKeePassRead(databaseId: Long, refresh: Boolean = true): AutoCloseable {
        monicaKeePassStore?.activate(databaseId, true)
        if (refresh && monicaKeePassStore?.resumeList(databaseId) == null) viewModelScope.launch(Dispatchers.IO) {
            runCatching { monicaKeePassStore?.refresh(databaseId) }.onFailure {
                Log.w("PasswordViewModel", "KeePass original-vault refresh failed: ${it.javaClass.simpleName}")
            }
        }
        synchronized(nativeKeePassReaders) {
            nativeKeePassReaders[databaseId] = (nativeKeePassReaders[databaseId] ?: 0) + 1
        }
        return AutoCloseable {
            synchronized(nativeKeePassReaders) {
                val remaining = (nativeKeePassReaders[databaseId] ?: 1) - 1
                if (remaining > 0) nativeKeePassReaders[databaseId] = remaining
                else {
                    nativeKeePassReaders.remove(databaseId)
                    monicaKeePassStore?.activate(databaseId, false)
                }
            }
        }
    }

    internal fun holdNativeKeePassEntryRead(entryId: Long): AutoCloseable? =
        monicaKeePassStore?.get(entryId)?.keepassDatabaseId?.let { databaseId ->
            val read = holdNativeKeePassRead(databaseId)
            AutoCloseable { read.close(); refreshKeePassOverviewAfterNativeRead(databaseId, leavingScreen = true) }
        }

    internal fun nativeKeePassDatabaseId(entryId: Long): Long? = monicaKeePassStore?.databaseId(entryId)

    private fun syncKeePassDatabase(databaseId: Long, forceRefresh: Boolean = false, bypassThrottle: Boolean = false) {
        if (monicaKeePassStore != null && (synchronized(nativeKeePassReaders) { databaseId in nativeKeePassReaders } ||
                takagi.ru.monica.keepass.KeePassPasswordNativeScope.from(_categoryFilter.value)?.databaseId == databaseId)) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching {
                    if (forceRefresh) {
                        reloadNativeKeePassFile(databaseId)
                    } else {
                        monicaKeePassStore.refresh(databaseId)
                    }
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    Log.w("PasswordViewModel", "KeePass original-vault refresh failed: ${error.javaClass.simpleName}")
                }
            }
            return
        }
        val requestId = SyncDiagnostics.nextTaskId("kp-password")
        viewModelScope.launch {
            SyncTaskRunner.request(
                request = SyncRequest(
                    requestId = requestId,
                    target = SyncTarget.KeePassCompatibilityIndex(
                        databaseId = databaseId,
                        itemTypes = setOf(SyncItemKind.PASSWORD, SyncItemKind.TOTP)
                    ),
                    trigger = if (forceRefresh) SyncTrigger.MANUAL else SyncTrigger.PAGE_VISIBLE,
                    createdAtMillis = System.currentTimeMillis(),
                    priority = if (forceRefresh) SyncPriority.MANUAL else SyncPriority.PAGE_VISIBLE,
                    mode = if (forceRefresh) SyncMode.FOREGROUND else SyncMode.SILENT,
                    throttleMs = if (forceRefresh || bypassThrottle) 0L else 30_000L
                )
            ) {
                syncKeePassDatabaseNow(
                    databaseId = databaseId,
                    forceRefresh = forceRefresh,
                    taskId = requestId
                )
            }
        }
    }

    private suspend fun syncKeePassDatabaseNow(
        databaseId: Long,
        forceRefresh: Boolean,
        taskId: String
    ) {
        val target = "keepass:password:$databaseId"
        val trigger = if (forceRefresh) "PASSWORD_MANUAL_REFRESH" else "PASSWORD_FILTER_ENTER"
        SyncDiagnostics.queued(taskId, target, trigger, detail = "forceRefresh=$forceRefresh")
        val bridge = keepassBridge ?: run {
            SyncDiagnostics.skipped(taskId, target, trigger, "bridge_unavailable", detail = "forceRefresh=$forceRefresh")
            return
        }
        val startedAt = SyncDiagnostics.start(taskId, target, trigger, detail = "forceRefresh=$forceRefresh")
        try {
            if (forceRefresh) {
                bridge.syncLegacyRemoteDatabase(databaseId)
                    .onFailure { error ->
                        Log.w("PasswordViewModel", "KeePass remote refresh failed before projection for databaseId=$databaseId", error)
                    }
                KeePassKdbxService.invalidateProcessCache(databaseId)
            }
            val passwordDecision = bridge.legacyProjectionRefreshDecision(
                databaseId = databaseId,
                kind = takagi.ru.monica.keepass.KeePassProjectionKind.PASSWORD,
                forceRefresh = forceRefresh
            ).getOrThrow()
            val totpDecision = bridge.legacyProjectionRefreshDecision(
                databaseId = databaseId,
                kind = takagi.ru.monica.keepass.KeePassProjectionKind.TOTP,
                forceRefresh = forceRefresh
            ).getOrThrow()
            if (!passwordDecision.needsRefresh && !totpDecision.needsRefresh) {
                SyncDiagnostics.skipped(taskId, target, trigger, "native_revision_unchanged", startedAt)
                return
            }
            repeat(2) {
                val snapshot = bridge
                    .loadLegacyWorkspace(databaseId, allowedSecureItemTypes = setOf(ItemType.TOTP))
                    .getOrNull()
                    ?: run {
                        SyncDiagnostics.skipped(taskId, target, trigger, "workspace_unavailable", startedAt)
                        return
                    }
                if (applyKeePassWorkspaceSnapshot(
                        databaseId, snapshot, passwordDecision.needsRefresh, totpDecision.needsRefresh
                    )) {
                    SyncDiagnostics.success(
                        taskId = taskId, target = target, trigger = trigger, startedAt = startedAt,
                        detail = "passwords=${snapshot.passwords.size} secureItems=${snapshot.secureItems.size}"
                    )
                    return
                }
            }
            SyncDiagnostics.skipped(taskId, target, trigger, "native_revision_changed", startedAt)
        } catch (error: Exception) {
            SyncDiagnostics.failed(taskId, target, trigger, startedAt, error)
            Log.w("PasswordViewModel", "KeePass sync failed for databaseId=$databaseId", error)
            throw error
        }
    }

    private suspend fun refreshAllKeePassDatabases() {
        val dao = localKeePassDatabaseDao ?: return
        dao.getAllDatabasesSync().forEach { database ->
            syncKeePassDatabase(database.id, forceRefresh = false)
        }
    }

    fun refreshKeePassFromSourceForCurrentContext() {
        val current = _categoryFilter.value
        val activeDatabaseId = when (current) {
            is CategoryFilter.KeePassDatabase -> current.databaseId
            is CategoryFilter.KeePassGroupFilter -> current.databaseId
            is CategoryFilter.KeePassDatabaseStarred -> current.databaseId
            is CategoryFilter.KeePassDatabaseUncategorized -> current.databaseId
            else -> null
        }
        val resolvedDatabaseId = activeDatabaseId ?: return
        syncKeePassDatabase(resolvedDatabaseId, forceRefresh = true)
    }

    fun syncKeePassDatabaseForVisibleVault(databaseId: Long, forceRefresh: Boolean = false) {
        KeePassKdbxService.markDatabaseActive(databaseId)
        syncKeePassDatabase(databaseId, forceRefresh = forceRefresh)
    }

    internal fun prepareKeePassPasswordEdit(databaseId: Long) {
        if (appContext == null || localKeePassDatabaseDao == null || !SessionManager.isUnlocked.value) return
        val generation = SessionManager.lockGeneration.value
        viewModelScope.launch(Dispatchers.IO) {
            if (SessionManager.lockGeneration.value != generation) return@launch
            try {
                KeePassKdbxService(appContext, localKeePassDatabaseDao, securityManager).prepareDrivePasswordEdit(databaseId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Offline editing stays available. The durable upload performs its own checks.
            }
        }
    }

    internal suspend fun reloadNativeKeePassFile(databaseId: Long) {
        val store = requireNotNull(monicaKeePassStore)
        if (localKeePassDatabaseDao?.getDatabaseById(databaseId)?.isRemoteSource() == true) {
            store.reload(databaseId) { requireNotNull(keepassBridge).syncLegacyRemoteDatabase(databaseId).getOrThrow() }
        } else {
            store.reload(databaseId)
        }
    }

    internal fun refreshKeePassOverviewAfterNativeRead(databaseId: Long, leavingScreen: Boolean = false) {
        // Other native destinations observe the published revision. Explicit requests from
        // the native manager must still reload changes made outside the password store.
        if (leavingScreen && monicaKeePassStore != null && (synchronized(nativeKeePassReaders) { databaseId in nativeKeePassReaders } ||
                takagi.ru.monica.keepass.KeePassPasswordNativeScope.from(_categoryFilter.value)?.databaseId == databaseId)) return
        if (!takagi.ru.monica.security.SessionManager.isUnlocked.value) return
        if (appContext == null || localKeePassDatabaseDao == null ||
            !KeePassKdbxService(appContext, localKeePassDatabaseDao, securityManager).isDatabaseUnlocked(databaseId)) return
        syncKeePassDatabase(databaseId, bypassThrottle = true)
    }

    internal suspend fun applyKeePassWorkspaceSnapshot(
        databaseId: Long,
        snapshot: takagi.ru.monica.utils.KeePassWorkspaceSnapshot,
        refreshPasswords: Boolean,
        refreshTotp: Boolean
    ): Boolean {
        val bridge = keepassBridge ?: return false
        val revision = snapshot.sessionRevision ?: return false
        // Prepare the expensive comparisons without claiming either the KDBX mutation lock
        // or Room's writer. The bridge checks the native revision before publishing.
        val passwords = if (refreshPasswords) prepareKeePassProjection(databaseId, snapshot.passwords) else null
        return bridge.applyCurrentLegacyProjection(databaseId, revision) {
            val kinds = mutableSetOf<takagi.ru.monica.keepass.KeePassProjectionKind>()
            if (passwords != null) {
                upsertKeePassEntries(databaseId, passwords)
                kinds += takagi.ru.monica.keepass.KeePassProjectionKind.PASSWORD
            }
            if (refreshTotp) {
                syncKeePassTotpEntries(databaseId, snapshot.secureItems)
                kinds += takagi.ru.monica.keepass.KeePassProjectionKind.TOTP
            }
            bridge.markLegacyProjectionIndexed(databaseId, revision, kinds)
        }
    }

    private class PreparedKeePassPassword(
        val previousCiphertext: String?,
        val ciphertext: String,
        val samePlaintext: Boolean,
    )

    private fun prepareKeePassPassword(item: KeePassEntryData, existing: PasswordEntry?): PreparedKeePassPassword {
        val normalizedPassword = normalizeIncomingKeePassPassword(item.password)
        val existingPlainPassword = existing?.let { decryptForDisplay(it.password) }.orEmpty()
        // Reuse only ciphertext that already has the protection encryptData would
        // choose. Legacy/V2 values still migrate; C2 must migrate when a master
        // password is enabled so password recovery never loses those values.
        val canReusePassword = existing != null && normalizedPassword.isNotBlank() &&
            normalizedPassword == existingPlainPassword &&
            (existing.password.startsWith("MDK|") ||
                (existing.password.startsWith("C2|") && !securityManager.isMasterPasswordSet()))
        val encryptedPassword = if (canReusePassword) {
            requireNotNull(existing).password
        } else if (existing != null && normalizedPassword.isBlank()) {
            if (existingPlainPassword.isNotBlank()) {
                Log.w(
                    "PasswordViewModel",
                    "Skip KeePass blank-password overwrite for entryId=${existing.id}, title=${existing.title}"
                )
                existing.password
            } else {
                securityManager.encryptData(normalizedPassword)
            }
        } else {
            securityManager.encryptData(normalizedPassword)
        }
        val importedPlainPassword = if (existing != null && encryptedPassword == existing.password) {
            existingPlainPassword
        } else {
            normalizedPassword
        }
        return PreparedKeePassPassword(existing?.password, encryptedPassword, importedPlainPassword == existingPlainPassword)
    }

    private class KeePassProjection(
        val entries: List<KeePassEntryData>,
        val passwords: List<PreparedKeePassPassword>,
        val rawCount: Int,
        val activeBefore: Int,
        val checkGeneration: () -> Unit,
    )

    private suspend fun prepareKeePassProjection(databaseId: Long, entries: List<KeePassEntryData>) =
        withContext(Dispatchers.IO) {
            val generation = SecurityManager.dataReadGeneration.value
            val lock = SessionManager.lockGeneration.value
            val nativeLock = KeePassKdbxService.nativeLockVersions.value[databaseId]
            fun checkGeneration() {
                check(generation == SecurityManager.dataReadGeneration.value && lock == SessionManager.lockGeneration.value &&
                    nativeLock == KeePassKdbxService.nativeLockVersions.value[databaseId]) {
                    "KeePass projection authorization changed"
                }
            }
            val incoming = entries.filter { shouldImportKeePassPasswordEntry(it) }
            val active = repository.getPasswordEntriesByKeePassDatabaseSync(databaseId)
            val activeByUuid = active.associateBy { it.keepassEntryUuid }
            val prepared = incoming.map { item ->
                currentCoroutineContext().ensureActive()
                checkGeneration()
                prepareKeePassPassword(item, item.entryUuid?.let(activeByUuid::get))
            }
            KeePassProjection(incoming, prepared, entries.size, active.size, ::checkGeneration)
        }

    private suspend fun upsertKeePassEntries(databaseId: Long, projection: KeePassProjection) = repository.applyKeePassProjection {
        projection.checkGeneration()
        val incomingEntries = projection.entries
        val activeBefore = projection.activeBefore
        val recycleIncomingCount = incomingEntries.count { it.isInRecycleBin }
        val incomingKeys = incomingEntries
            .asSequence()
            .map { buildKeePassSyncKey(it) }
            .toSet()
        Log.i(
            "PasswordViewModel",
            "KeePass password upsert begin: databaseId=$databaseId, " +
                "raw=${projection.rawCount}, importable=${incomingEntries.size}, " +
                "incomingRecycle=$recycleIncomingCount, activeBefore=$activeBefore, " +
                "uniqueKeys=${incomingKeys.size}"
        )

        // A cold projection has no rows to reconcile. Check under the writer lock so even
        // a concurrent insert or a recycled UUID forces the ordinary identity resolution.
        val cold = activeBefore == 0 && incomingKeys.size == incomingEntries.size &&
            incomingEntries.all { !it.entryUuid.isNullOrBlank() && it.monicaLocalId == null } &&
            !repository.hasKeePassRows(databaseId)
        val inserts = ArrayList<PasswordEntry>()
        incomingEntries.forEachIndexed { index, item ->
            currentCoroutineContext().ensureActive()
            val hasStableKeePassUuid = !item.entryUuid.isNullOrBlank()
            val isRemoteConflictReplica = isRemoteConflictReplicaTitle(item.title)
            val existingByUuid = item.entryUuid
                ?.takeIf { !cold && it.isNotBlank() }
                ?.let { repository.getPasswordEntryByKeePassUuid(databaseId, it) }
            val existingById = if (isRemoteConflictReplica) {
                null
            } else {
                item.monicaLocalId?.let { repository.getPasswordEntryById(it) }
            }
            val existing = when {
                existingByUuid != null -> existingByUuid
                existingById != null && existingById.keepassDatabaseId == databaseId -> existingById
                hasStableKeePassUuid -> null
                else -> repository.getDuplicateEntryInKeePass(
                    databaseId = databaseId,
                    title = item.title,
                    username = item.username,
                    website = item.url,
                    groupPath = item.groupPath
                )
            }
            val sourceDates = takagi.ru.monica.keepass.resolveKeePassEntryDates(item.createdAtMillis, item.updatedAtMillis, existing?.createdAt, existing?.updatedAt)
            // Recheck the selected row inside the transaction, including duplicate UUIDs,
            // recycled entries and legacy ID matches that may differ from the snapshot.
            val password = projection.passwords[index].takeIf { it.previousCiphertext == existing?.password }
                ?: prepareKeePassPassword(item, existing)
            val encryptedPassword = password.ciphertext
            if (existing != null) {
                val isInRecycleBin = item.isInRecycleBin
                val updated = existing.copy(
                    title = item.title,
                    username = item.username,
                    password = encryptedPassword,
                    website = item.url,
                    notes = item.notes,
                    appPackageName = item.appPackageName,
                    appName = item.appName,
                    email = item.email,
                    phone = item.phone,
                    addressLine = item.addressLine,
                    city = item.city,
                    state = item.state,
                    zipCode = item.zipCode,
                    country = item.country,
                    creditCardNumber = item.creditCardNumber,
                    creditCardHolder = item.creditCardHolder,
                    creditCardExpiry = item.creditCardExpiry,
                    creditCardCVV = item.creditCardCVV,
                    keepassDatabaseId = databaseId,
                    keepassGroupPath = item.groupPath,
                    keepassEntryUuid = item.entryUuid,
                    keepassGroupUuid = item.groupUuid,
                    sshKeyData = item.sshKeyData,
                    authenticatorKey = encodeAuthenticatorKeyForStorage(item.authenticatorKey),
                    loginType = item.loginType,
                    ssoProvider = item.ssoProvider,
                    ssoRefEntryId = item.ssoRefEntryId,
                    wifiMetadata = item.wifiMetadata,
                    isDeleted = isInRecycleBin,
                    deletedAt = if (isInRecycleBin) (existing.deletedAt ?: Date()) else null,
                    createdAt = sourceDates.first,
                    updatedAt = sourceDates.second
                )
                val presented = updated.withKeePassPresentation(item)
                if (!existing.matchesKeePassImport(presented, password.samePlaintext)) {
                    repository.updatePasswordEntry(presented)
                }
                saveKeePassCustomFields(existing.id, item)
            } else {
                val isInRecycleBin = item.isInRecycleBin
                val newEntry = PasswordEntry(
                    title = item.title,
                    username = item.username,
                    password = encryptedPassword,
                    website = item.url,
                    notes = item.notes,
                    appPackageName = item.appPackageName,
                    appName = item.appName,
                    email = item.email,
                    phone = item.phone,
                    addressLine = item.addressLine,
                    city = item.city,
                    state = item.state,
                    zipCode = item.zipCode,
                    country = item.country,
                    creditCardNumber = item.creditCardNumber,
                    creditCardHolder = item.creditCardHolder,
                    creditCardExpiry = item.creditCardExpiry,
                    creditCardCVV = item.creditCardCVV,
                    createdAt = sourceDates.first,
                    updatedAt = sourceDates.second,
                    keepassDatabaseId = databaseId,
                    keepassGroupPath = item.groupPath,
                    keepassEntryUuid = item.entryUuid,
                    keepassGroupUuid = item.groupUuid,
                    sshKeyData = item.sshKeyData,
                    authenticatorKey = encodeAuthenticatorKeyForStorage(item.authenticatorKey),
                    loginType = item.loginType,
                    ssoProvider = item.ssoProvider,
                    ssoRefEntryId = item.ssoRefEntryId,
                    wifiMetadata = item.wifiMetadata,
                    isDeleted = isInRecycleBin,
                    deletedAt = if (isInRecycleBin) Date() else null
                )
                val presented = newEntry.withKeePassPresentation(item)
                if (cold) {
                    inserts += presented
                } else {
                    val insertedId = repository.insertPasswordEntry(presented)
                    if (item.customFields.isNotEmpty()) saveKeePassCustomFields(insertedId, item)
                }
            }
        }

        if (cold) {
            projection.checkGeneration()
            val ids = repository.insertPasswordEntries(inserts)
            incomingEntries.forEachIndexed { index, item ->
                if (item.customFields.isNotEmpty()) saveKeePassCustomFields(ids[index], item)
            }
        }
        val staleCount = if (cold) 0 else reconcileKeePassEntries(databaseId, incomingKeys)
        val activeAfter = if (cold) inserts.size - recycleIncomingCount
            else repository.getPasswordEntriesByKeePassDatabaseSync(databaseId).size
        projection.checkGeneration()
        Log.i(
            "PasswordViewModel",
            "KeePass password upsert end: databaseId=$databaseId, " +
                "raw=${projection.rawCount}, importable=${incomingEntries.size}, " +
                "incomingRecycle=$recycleIncomingCount, staleRemoved=$staleCount, " +
                "activeBefore=$activeBefore, activeAfter=$activeAfter"
        )
    }

    private fun PasswordEntry.withKeePassPresentation(source: KeePassEntryData): PasswordEntry {
        val fields = source.monicaPresentation
        return copy(
            isFavorite = fields["MonicaIsFavorite"]?.toBooleanStrictOrNull() ?: isFavorite,
            isArchived = fields["MonicaIsArchived"]?.toBooleanStrictOrNull() ?: isArchived,
            sortOrder = fields["MonicaSortOrder"]?.toIntOrNull() ?: sortOrder,
            categoryId = if ("MonicaCategoryId" in fields) fields["MonicaCategoryId"]?.toLongOrNull() else categoryId,
            isGroupCover = fields["MonicaIsGroupCover"]?.toBooleanStrictOrNull() ?: isGroupCover,
            passwordGroupId = if ("MonicaPasswordGroupId" in fields) fields["MonicaPasswordGroupId"]?.takeIf(String::isNotBlank) else passwordGroupId,
            replicaGroupId = if ("MonicaReplicaGroupId" in fields) fields["MonicaReplicaGroupId"]?.takeIf(String::isNotBlank) else replicaGroupId,
            customIconType = fields["MonicaCustomIconType"] ?: customIconType,
            customIconValue = if ("MonicaCustomIconValue" in fields) fields["MonicaCustomIconValue"]?.takeIf(String::isNotBlank) else customIconValue,
            boundNoteId = if ("MonicaBoundNoteId" in fields) fields["MonicaBoundNoteId"]?.toLongOrNull() else boundNoteId,
            passkeyBindings = fields["MonicaPasskeyBindings"] ?: passkeyBindings,
        )
    }

    private fun PasswordEntry.matchesKeePassImport(
        imported: PasswordEntry,
        samePlaintext: Boolean
    ): Boolean {
        return copy(password = "", authenticatorKey = "") ==
            imported.copy(password = "", authenticatorKey = "") &&
            samePlaintext &&
            decryptStoredSensitiveValue(authenticatorKey) == decryptStoredSensitiveValue(imported.authenticatorKey)
    }

    private suspend fun saveKeePassCustomFields(entryId: Long, item: KeePassEntryData) {
        val fieldRepository = customFieldRepository ?: return
        val fields = item.customFields.map { field ->
            CustomField(
                entryId = entryId,
                title = field.title,
                value = field.value,
                isProtected = field.isProtected,
                sortOrder = field.sortOrder
            )
        }
        if (fieldRepository.getFieldsByEntryIdSync(entryId).matchesKeePassCustomFields(fields)) {
            return
        }
        fieldRepository.saveFieldsForEntries(mapOf(entryId to fields))
    }

    private fun List<CustomField>.matchesKeePassCustomFields(imported: List<CustomField>): Boolean {
        return toKeePassCustomFieldFingerprints() == imported.toKeePassCustomFieldFingerprints()
    }

    private fun List<CustomField>.toKeePassCustomFieldFingerprints(): List<KeePassCustomFieldFingerprint> {
        return mapIndexed { index, field ->
            KeePassCustomFieldFingerprint(
                title = field.title,
                value = field.value,
                isProtected = field.isProtected,
                sortOrder = index
            )
        }
    }


    private suspend fun resolveKeePassCustomFieldsForSync(
        entryId: Long,
        customFieldsOverride: List<CustomFieldDraft>?,
        preserveStoredFields: Boolean = false,
    ): List<KeePassCustomFieldData> {
        customFieldsOverride?.let { drafts ->
            return drafts
                .filter { preserveStoredFields || it.shouldPersist() }
                .mapIndexed { index, field ->
                    KeePassCustomFieldData(
                        title = field.title,
                        value = field.value,
                        isProtected = field.isProtected,
                        sortOrder = index
                    )
                }
        }

        if (entryId <= 0) return emptyList()
        val fieldRepository = customFieldRepository ?: return emptyList()
        return fieldRepository.getFieldsByEntryIdSync(entryId)
            .filter { it.title.isNotBlank() && it.value.isNotBlank() }
            .sortedWith(compareBy<CustomField> { it.sortOrder }.thenBy { it.id })
            .mapIndexed { index, field ->
                KeePassCustomFieldData(
                    title = field.title,
                    value = field.value,
                    isProtected = field.isProtected,
                    sortOrder = index
                )
            }
    }

    private suspend fun syncKeePassTotpEntries(
        databaseId: Long,
        snapshots: List<KeePassSecureItemData>? = null
    ) {
        val secureRepo = secureItemRepository ?: return

        val resolvedSnapshots = snapshots ?: keepassBridge
            ?.readLegacySecureItems(databaseId, setOf(ItemType.TOTP))
            ?.getOrThrow()
            ?: return

        val existingTotp = secureRepo.getItemsByType(ItemType.TOTP).first()
        val claimedProjectionIds = mutableSetOf<Long>()
        resolvedSnapshots.forEach { snapshot ->
            val incoming = snapshot.item
            val existingByUuid = incoming.keepassEntryUuid
                ?.takeIf { it.isNotBlank() }
                ?.let { entryUuid -> secureRepo.getItemByKeePassUuid(databaseId, entryUuid) }
            val existingBySource = snapshot.sourceMonicaId
                ?.takeIf { it > 0 }
                ?.let { sourceId -> secureRepo.getItemById(sourceId) }
                ?.takeIf { it.itemType == ItemType.TOTP }
            val incomingIdentityKey = parseStoredTotpData(incoming)?.let(::buildTotpCopyIdentityKey)
            val existing = KeePassTotpProjectionMatcher.findExistingProjection(
                databaseId = databaseId,
                incoming = incoming,
                existingTotp = existingTotp,
                existingByUuid = existingByUuid,
                existingBySource = existingBySource,
                incomingIdentityKey = incomingIdentityKey,
                identityKeyOf = { candidate -> parseStoredTotpData(candidate)?.let(::buildTotpCopyIdentityKey) },
                claimedProjectionIds = claimedProjectionIds,
            )
            existing?.let { claimedProjectionIds += it.id }

                if (existing == null) {
                    secureRepo.insertItem(incoming)
                } else {
                    val isInRecycleBin = snapshot.isInRecycleBin
                    val updated = existing.copy(
                        title = incoming.title,
                        notes = incoming.notes,
                        itemData = incoming.itemData,
                        isFavorite = incoming.isFavorite,
                        imagePaths = incoming.imagePaths,
                        keepassDatabaseId = incoming.keepassDatabaseId,
                        keepassGroupPath = incoming.keepassGroupPath,
                        keepassEntryUuid = incoming.keepassEntryUuid,
                        keepassGroupUuid = incoming.keepassGroupUuid,
                        isDeleted = isInRecycleBin,
                        deletedAt = if (isInRecycleBin) (existing.deletedAt ?: Date()) else null,
                        createdAt = incoming.createdAt.takeIf { it.time > 0 } ?: existing.createdAt,
                        updatedAt = incoming.updatedAt.takeIf { it.time > 0 } ?: existing.updatedAt
                    )
                    if (!existing.matchesKeePassSecureItemImport(updated)) {
                        secureRepo.updateItem(updated)
                    }
                }
        }
    }

    private fun SecureItem.matchesKeePassSecureItemImport(imported: SecureItem): Boolean {
        return copy(itemData = "") == imported.copy(itemData = "") &&
            decryptStoredSensitiveValue(itemData) == decryptStoredSensitiveValue(imported.itemData)
    }

    private fun normalizeIncomingKeePassPassword(raw: String): String {
        if (raw.isBlank()) return raw
        var current = raw
        repeat(3) {
            val decrypted = runCatching {
                synchronized(decryptLock) {
                    securityManager.decryptData(current)
                }
            }.getOrNull() ?: return current
            if (decrypted == current) return current
            current = decrypted
        }
        return current
    }

    private fun shouldImportKeePassPasswordEntry(item: KeePassEntryData): Boolean {
        if (SteamExternalMaFileContract.isMarked(item.customFields.map { it.title to it.value })) {
            // Steam maFile entries are owned by the Steam page and remain in the KDBX file.
            // Keeping a Room mirror would expose the same authenticator as a normal password.
            return false
        }
        // KeePass 纯模板条目已在解析层过滤。
        // 这里保留“只有标题”的真实条目，避免误伤用户手工维护的极简记录。
        return item.title.isNotBlank() ||
            item.username.isNotBlank() ||
            item.password.isNotBlank() ||
            item.url.isNotBlank() ||
            item.notes.isNotBlank()
    }

    private fun isRemoteConflictReplicaTitle(title: String): Boolean {
        return title.contains("[远端冲突副本]")
    }

    private fun buildKeePassSyncKey(
        title: String,
        username: String,
        website: String,
        groupPath: String?
    ): String {
        val normalizedTitle = title.trim().lowercase(Locale.ROOT)
        val normalizedUsername = username.trim().lowercase(Locale.ROOT)
        val normalizedWebsite = normalizeWebsiteForDedupe(website)
        val normalizedGroup = groupPath?.trim().orEmpty()
        return "$normalizedGroup|$normalizedTitle|$normalizedUsername|$normalizedWebsite"
    }

    private fun buildKeePassSyncKey(item: KeePassEntryData): String {
        val entryUuid = item.entryUuid?.trim().orEmpty()
        if (entryUuid.isNotEmpty()) {
            return "uuid:${entryUuid.lowercase(Locale.ROOT)}"
        }
        return buildKeePassSyncKey(item.title, item.username, item.url, item.groupPath)
    }

    private fun buildKeePassSyncKey(entry: PasswordEntry): String {
        val entryUuid = entry.keepassEntryUuid?.trim().orEmpty()
        if (entryUuid.isNotEmpty()) {
            return "uuid:${entryUuid.lowercase(Locale.ROOT)}"
        }
        return buildKeePassSyncKey(entry.title, entry.username, entry.website, entry.keepassGroupPath)
    }

    private suspend fun reconcileKeePassEntries(databaseId: Long, incomingKeys: Set<String>): Int {
        val localEntries = repository.getPasswordEntriesByKeePassDatabaseSync(databaseId)
        if (localEntries.isEmpty()) return 0

        val grouped = localEntries.groupBy { entry -> buildKeePassSyncKey(entry) }

        val keepIds = mutableSetOf<Long>()
        grouped.forEach { (key, candidates) ->
            if (key !in incomingKeys) return@forEach
            val keep = candidates.maxWithOrNull(
                compareBy<PasswordEntry> { if (decryptForDisplay(it.password).isNotBlank()) 1 else 0 }
                    .thenBy { it.updatedAt.time }
                    .thenBy { it.id }
            ) ?: candidates.first()
            keepIds += keep.id
        }

        val stale = localEntries.filter { entry ->
            val key = buildKeePassSyncKey(entry)
            key !in incomingKeys || entry.id !in keepIds
        }

        stale.forEach { repository.deletePasswordEntry(it) }
        if (stale.isNotEmpty()) {
            Log.i(
                "PasswordViewModel",
                "KeePass password reconcile removed stale active rows: databaseId=$databaseId, " +
                    "localActive=${localEntries.size}, incomingKeys=${incomingKeys.size}, stale=${stale.size}"
            )
        }
        return stale.size
    }
    
    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setCategoryFilter(filter: CategoryFilter) {
        if (filter is CategoryFilter.Archived) {
            openArchiveView()
            return
        }
        archiveFilterController.clear()
        applyCategoryFilter(filter, persist = true)
    }

    fun openArchiveView() {
        val archiveFilter = archiveFilterController.open(_categoryFilter.value)
        applyCategoryFilter(archiveFilter, persist = false)
    }

    fun closeArchiveView() {
        applyCategoryFilter(archiveFilterController.close(), persist = true)
    }

    private fun applyCategoryFilter(filter: CategoryFilter, persist: Boolean) {
        _categoryFilter.value = filter
        if (persist) {
            persistCategoryFilter(filter)
        }
        when (filter) {
            is CategoryFilter.KeePassDatabase -> {
                KeePassKdbxService.markDatabaseActive(filter.databaseId)
            }
            is CategoryFilter.KeePassGroupFilter -> {
                KeePassKdbxService.markDatabaseActive(filter.databaseId)
            }
            is CategoryFilter.KeePassDatabaseStarred -> {
                KeePassKdbxService.markDatabaseActive(filter.databaseId)
            }
            is CategoryFilter.KeePassDatabaseUncategorized -> {
                KeePassKdbxService.markDatabaseActive(filter.databaseId)
            }
            else -> KeePassKdbxService.trimInactiveCaches()
        }
    }

    private fun restoreLastCategoryFilter() {
        val manager = settingsManager ?: return
        viewModelScope.launch {
            runCatching { manager.settingsFlow.first() }
                .onSuccess { settings ->
                    if (_categoryFilter.value !is CategoryFilter.All) return@onSuccess
                    val restoredFilter = decodeSavedCategoryFilter(settings)
                    val sanitizedFilter = sanitizeRestoredCategoryFilter(restoredFilter)
                    if (sanitizedFilter != restoredFilter) {
                        applyCategoryFilter(CategoryFilter.All, persist = true)
                    } else {
                        applyCategoryFilter(sanitizedFilter, persist = false)
                    }
                }
                .onFailure { error ->
                    Log.w("PasswordViewModel", "Failed to restore last category filter", error)
                }
        }
    }

    private suspend fun sanitizeRestoredCategoryFilter(filter: CategoryFilter): CategoryFilter {
        if (filter is CategoryFilter.Custom) {
            return if (repository.getCategoryById(filter.categoryId) == null) {
                CategoryFilter.All
            } else {
                filter
            }
        }

        val keepassDatabaseId = when (filter) {
            is CategoryFilter.KeePassDatabase -> filter.databaseId
            is CategoryFilter.KeePassGroupFilter -> filter.databaseId
            is CategoryFilter.KeePassDatabaseStarred -> filter.databaseId
            is CategoryFilter.KeePassDatabaseUncategorized -> filter.databaseId
            else -> null
        } ?: return filter

        val dao = localKeePassDatabaseDao ?: return CategoryFilter.All
        return if (dao.getDatabaseById(keepassDatabaseId) == null) CategoryFilter.All else filter
    }

    private fun observeInvalidCustomCategoryFilter() {
        viewModelScope.launch {
            combine(_categoryFilter, categories) { filter, categoryList ->
                filter to categoryList
            }.collectLatest { (filter, categoryList) ->
                val customFilter = filter as? CategoryFilter.Custom ?: return@collectLatest
                if (categoryList.any { it.id == customFilter.categoryId }) return@collectLatest

                val existsInDb = repository.getCategoryById(customFilter.categoryId) != null
                if (!existsInDb &&
                    _categoryFilter.value is CategoryFilter.Custom &&
                    (_categoryFilter.value as CategoryFilter.Custom).categoryId == customFilter.categoryId
                ) {
                    applyCategoryFilter(CategoryFilter.All, persist = true)
                }
            }
        }
    }

    private fun decodeSavedCategoryFilter(settings: takagi.ru.monica.data.AppSettings): CategoryFilter {
        val type = settings.lastPasswordCategoryFilterType.lowercase(Locale.ROOT)
        return when (type) {
            SAVED_FILTER_ALL -> CategoryFilter.All
            SAVED_FILTER_ARCHIVED -> CategoryFilter.Archived
            SAVED_FILTER_LOCAL -> CategoryFilter.Local
            SAVED_FILTER_LOCAL_ONLY -> CategoryFilter.LocalOnly
            SAVED_FILTER_STARRED -> CategoryFilter.Starred
            SAVED_FILTER_UNCATEGORIZED -> CategoryFilter.Uncategorized
            SAVED_FILTER_LOCAL_STARRED -> CategoryFilter.LocalStarred
            SAVED_FILTER_LOCAL_UNCATEGORIZED -> CategoryFilter.LocalUncategorized
            SAVED_FILTER_CUSTOM -> settings.lastPasswordCategoryFilterPrimaryId
                ?.let { CategoryFilter.Custom(it) }
                ?: CategoryFilter.All
            SAVED_FILTER_KEEPASS_DATABASE -> settings.lastPasswordCategoryFilterPrimaryId
                ?.let { CategoryFilter.KeePassDatabase(it) }
                ?: CategoryFilter.All
            SAVED_FILTER_KEEPASS_DATABASE_STARRED -> settings.lastPasswordCategoryFilterPrimaryId
                ?.let { CategoryFilter.KeePassDatabaseStarred(it) }
                ?: CategoryFilter.All
            SAVED_FILTER_KEEPASS_DATABASE_UNCATEGORIZED -> settings.lastPasswordCategoryFilterPrimaryId
                ?.let { CategoryFilter.KeePassDatabaseUncategorized(it) }
                ?: CategoryFilter.All
            SAVED_FILTER_KEEPASS_GROUP -> {
                val databaseId = settings.lastPasswordCategoryFilterPrimaryId
                val groupPath = settings.lastPasswordCategoryFilterText
                if (databaseId != null && !groupPath.isNullOrBlank()) {
                    CategoryFilter.KeePassGroupFilter(
                        databaseId = databaseId,
                        groupPath = groupPath,
                        groupUuid = settings.lastPasswordCategoryFilterGroupUuid
                    )
                } else {
                    CategoryFilter.All
                }
            }
            SAVED_FILTER_BITWARDEN_VAULT -> settings.lastPasswordCategoryFilterPrimaryId
                ?.let { CategoryFilter.BitwardenVault(it) }
                ?: CategoryFilter.All
            SAVED_FILTER_BITWARDEN_VAULT_STARRED -> settings.lastPasswordCategoryFilterPrimaryId
                ?.let { CategoryFilter.BitwardenVaultStarred(it) }
                ?: CategoryFilter.All
            SAVED_FILTER_BITWARDEN_VAULT_UNCATEGORIZED -> settings.lastPasswordCategoryFilterPrimaryId
                ?.let { CategoryFilter.BitwardenVaultUncategorized(it) }
                ?: CategoryFilter.All
            SAVED_FILTER_BITWARDEN_FOLDER -> {
                val vaultId = settings.lastPasswordCategoryFilterSecondaryId
                    ?: settings.lastPasswordCategoryFilterPrimaryId
                val folderId = settings.lastPasswordCategoryFilterText
                if (vaultId != null && !folderId.isNullOrBlank()) {
                    CategoryFilter.BitwardenFolderFilter(folderId, vaultId)
                } else {
                    CategoryFilter.All
                }
            }
            SAVED_FILTER_MDBX_DATABASE -> settings.lastPasswordCategoryFilterPrimaryId
                ?.let { CategoryFilter.MdbxDatabase(it) }
                ?: CategoryFilter.All
            SAVED_FILTER_MDBX_FOLDER -> {
                val databaseId = settings.lastPasswordCategoryFilterPrimaryId
                    ?: settings.lastPasswordCategoryFilterSecondaryId
                val folderId = settings.lastPasswordCategoryFilterText
                if (databaseId != null && !folderId.isNullOrBlank()) {
                    CategoryFilter.MdbxFolderFilter(databaseId, folderId)
                } else {
                    CategoryFilter.All
                }
            }
            else -> CategoryFilter.All
        }
    }

    private fun persistCategoryFilter(filter: CategoryFilter) {
        val manager = settingsManager ?: return
        viewModelScope.launch {
            runCatching {
                when (filter) {
                    is CategoryFilter.All -> manager.updateLastPasswordCategoryFilter(
                        type = SAVED_FILTER_ALL
                    )
                    is CategoryFilter.Archived -> Unit
                    is CategoryFilter.Local -> manager.updateLastPasswordCategoryFilter(
                        type = SAVED_FILTER_LOCAL
                    )
                    is CategoryFilter.LocalOnly -> manager.updateLastPasswordCategoryFilter(
                        type = SAVED_FILTER_LOCAL_ONLY
                    )
                    is CategoryFilter.Starred -> manager.updateLastPasswordCategoryFilter(
                        type = SAVED_FILTER_STARRED
                    )
                    is CategoryFilter.Uncategorized -> manager.updateLastPasswordCategoryFilter(
                        type = SAVED_FILTER_UNCATEGORIZED
                    )
                    is CategoryFilter.LocalStarred -> manager.updateLastPasswordCategoryFilter(
                        type = SAVED_FILTER_LOCAL_STARRED
                    )
                    is CategoryFilter.LocalUncategorized -> manager.updateLastPasswordCategoryFilter(
                        type = SAVED_FILTER_LOCAL_UNCATEGORIZED
                    )
                    is CategoryFilter.Custom -> manager.updateLastPasswordCategoryFilter(
                        type = SAVED_FILTER_CUSTOM,
                        primaryId = filter.categoryId
                    )
                    is CategoryFilter.KeePassDatabase -> manager.updateLastPasswordCategoryFilter(
                        type = SAVED_FILTER_KEEPASS_DATABASE,
                        primaryId = filter.databaseId
                    )
                    is CategoryFilter.KeePassDatabaseStarred -> manager.updateLastPasswordCategoryFilter(
                        type = SAVED_FILTER_KEEPASS_DATABASE_STARRED,
                        primaryId = filter.databaseId
                    )
                    is CategoryFilter.KeePassDatabaseUncategorized -> manager.updateLastPasswordCategoryFilter(
                        type = SAVED_FILTER_KEEPASS_DATABASE_UNCATEGORIZED,
                        primaryId = filter.databaseId
                    )
                    is CategoryFilter.KeePassGroupFilter -> manager.updateLastPasswordCategoryFilter(
                        type = SAVED_FILTER_KEEPASS_GROUP,
                        primaryId = filter.databaseId,
                        text = filter.groupPath,
                        groupUuid = filter.groupUuid
                    )
                    is CategoryFilter.BitwardenVault -> manager.updateLastPasswordCategoryFilter(
                        type = SAVED_FILTER_BITWARDEN_VAULT,
                        primaryId = filter.vaultId
                    )
                    is CategoryFilter.BitwardenVaultStarred -> manager.updateLastPasswordCategoryFilter(
                        type = SAVED_FILTER_BITWARDEN_VAULT_STARRED,
                        primaryId = filter.vaultId
                    )
                    is CategoryFilter.BitwardenVaultUncategorized -> manager.updateLastPasswordCategoryFilter(
                        type = SAVED_FILTER_BITWARDEN_VAULT_UNCATEGORIZED,
                        primaryId = filter.vaultId
                    )
                    is CategoryFilter.BitwardenFolderFilter -> manager.updateLastPasswordCategoryFilter(
                        type = SAVED_FILTER_BITWARDEN_FOLDER,
                        secondaryId = filter.vaultId,
                        text = filter.folderId
                    )
                    is CategoryFilter.MdbxDatabase -> manager.updateLastPasswordCategoryFilter(
                        type = SAVED_FILTER_MDBX_DATABASE,
                        primaryId = filter.databaseId
                    )
                    is CategoryFilter.MdbxFolderFilter -> manager.updateLastPasswordCategoryFilter(
                        type = SAVED_FILTER_MDBX_FOLDER,
                        primaryId = filter.databaseId,
                        text = filter.folderId
                    )
                }
            }.onFailure { error ->
                Log.w("PasswordViewModel", "Failed to persist category filter", error)
            }
        }
    }

    fun addCategory(name: String, onResult: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = repository.insertCategory(Category(name = name))
            onResult(id)
        }
    }

    suspend fun ensureLocalCategoryAwait(name: String): Long = withContext(Dispatchers.IO) {
        val normalizedName = name.trim()
        require(normalizedName.isNotBlank()) { "Category name is blank" }
        repository.getAllCategories().first()
            .firstOrNull { category ->
                category.mdbxDatabaseId == null &&
                    category.name.equals(normalizedName, ignoreCase = true)
            }
            ?.id
            ?: repository.insertCategory(Category(name = normalizedName))
    }

    suspend fun listMdbxFoldersAwait(databaseId: Long): List<MdbxStoredFolderEntry> =
        withContext(Dispatchers.IO) { repository.listMdbxFolders(databaseId) }

    suspend fun ensureMdbxFolderPathAwait(
        databaseId: Long,
        parentFolderId: String?,
        segments: List<String>
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            var currentParentId = parentFolderId?.takeIf { it.isNotBlank() } ?: "root"
            val folders = repository.listMdbxFolders(databaseId).toMutableList()
            segments.map(String::trim).filter(String::isNotBlank).forEach { segment ->
                val existing = folders.firstOrNull { folder ->
                    normalizeMdbxTransferParent(folder.parentFolderId) ==
                        normalizeMdbxTransferParent(currentParentId) &&
                        folder.name.equals(segment, ignoreCase = true)
                }
                val resolved = existing ?: repository.createMdbxFolder(
                    databaseId = databaseId,
                    name = segment,
                    parentFolderId = currentParentId
                ) ?: throw IllegalStateException("MDBX repository unavailable")
                if (existing == null) folders += resolved
                currentParentId = resolved.folderId
            }
            currentParentId
        }.also { result ->
            if (result.isSuccess) refreshMdbxFolders(databaseId)
        }
    }

    fun createMdbxFolder(
        databaseId: Long,
        name: String,
        parentFolderId: String? = "root",
        onResult: (Result<MdbxStoredFolderEntry>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    repository.createMdbxFolder(databaseId, name, parentFolderId)
                        ?: throw IllegalStateException("MDBX repository unavailable")
                }
            }
            refreshMdbxFolders(databaseId)
            onResult(result)
        }
    }

    fun updateCategory(category: Category) {
        viewModelScope.launch {
            repository.updateCategory(category)
        }
    }

    fun deleteMdbxFolder(
        databaseId: Long,
        folderId: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { repository.deleteMdbxFolder(databaseId, folderId) }
            }
            if (result.isSuccess) refreshMdbxFolders(databaseId)
            onResult(result)
        }
    }

    internal suspend fun updateCategoriesAwait(categories: List<Category>) {
        categories.forEach { category -> repository.updateCategory(category) }
    }

    fun deleteCategory(category: Category) {
        viewModelScope.launch {
            repository.deleteCategory(category)
            if (_categoryFilter.value is CategoryFilter.Custom && (_categoryFilter.value as CategoryFilter.Custom).categoryId == category.id) {
                applyCategoryFilter(CategoryFilter.All, persist = true)
            }
        }
    }

    internal suspend fun deleteCategoriesAwait(categories: List<Category>) {
        if (categories.isEmpty()) return
        categories.forEach { category -> repository.deleteCategory(category) }
        val deletedIds = categories.mapTo(mutableSetOf(), Category::id)
        val selectedCategoryId = (_categoryFilter.value as? CategoryFilter.Custom)?.categoryId
        if (selectedCategoryId in deletedIds) {
            applyCategoryFilter(CategoryFilter.All, persist = true)
        }
    }

    internal suspend fun getAllActiveSecureItemsAwait(): List<SecureItem> =
        secureItemRepository?.getAllItems()?.first()?.filterNot(SecureItem::isDeleted).orEmpty()

    internal suspend fun getInactiveCategoryReferencesAwait(
        categoryIds: Set<Long>,
    ): Int {
        if (categoryIds.isEmpty()) return 0
        val archivedPasswords = repository.getArchivedEntries().first()
            .count { entry -> entry.categoryId in categoryIds }
        val deletedPasswords = repository.getDeletedEntries()
            .count { entry -> entry.categoryId in categoryIds }
        val deletedSecureItems = secureItemRepository?.getDeletedItemsSync()
            ?.count { item -> item.categoryId in categoryIds }
            ?: 0
        val archivedSecureItems = secureItemRepository?.getAllItemsIncludingArchived()?.first()
            ?.count { item -> item.isArchived && item.categoryId in categoryIds } ?: 0
        return archivedPasswords + deletedPasswords + deletedSecureItems + archivedSecureItems
    }

    internal suspend fun copyLocalOnlySecureItemsToMonicaCategoryBatch(
        items: List<SecureItem>,
        categoryId: Long?,
    ): MdbxSecureItemBatchResult {
        val secureRepository = secureItemRepository
            ?: return MdbxSecureItemBatchResult(successCount = 0, failedCount = items.size)
        if (items.isEmpty()) return MdbxSecureItemBatchResult(0, 0)
        val localItems = items.filter { item ->
            !item.isDeleted &&
                item.keepassDatabaseId == null &&
                item.bitwardenVaultId == null &&
                item.mdbxDatabaseId == null
        }
        if (localItems.isEmpty()) {
            return MdbxSecureItemBatchResult(successCount = 0, failedCount = items.size)
        }
        return runCatching {
            val now = Date()
            val copies = localItems.map { source ->
                source.copy(
                    id = 0,
                    categoryId = categoryId,
                    keepassDatabaseId = null,
                    keepassGroupPath = null,
                    keepassEntryUuid = null,
                    keepassGroupUuid = null,
                    mdbxDatabaseId = null,
                    mdbxFolderId = null,
                    bitwardenVaultId = null,
                    bitwardenCipherId = null,
                    bitwardenFolderId = null,
                    bitwardenRevisionDate = null,
                    bitwardenLocalModified = false,
                    syncStatus = "NONE",
                    replicaGroupId = null,
                    isDeleted = false,
                    deletedAt = null,
                    createdAt = now,
                    updatedAt = now,
                )
            }
            val ids = secureRepository.insertItems(copies)
            MdbxSecureItemBatchResult(
                successCount = ids.size,
                failedCount = (items.size - ids.size).coerceAtLeast(0),
                createdIds = ids,
            )
        }.getOrElse { error ->
            Log.e("PasswordViewModel", "Local secure-item category copy failed", error)
            MdbxSecureItemBatchResult(successCount = 0, failedCount = items.size)
        }
    }
    
    fun updateCategorySortOrder(categories: List<Category>) {
        viewModelScope.launch {
            categories.forEachIndexed { index, category ->
                repository.updateCategorySortOrder(category.id, index)
            }
        }
    }

    fun movePasswordsToCategory(ids: List<Long>, categoryId: Long?) {
        viewModelScope.launch {
            movePasswordsToCategoryAwait(ids, categoryId)
        }
    }

    private fun PasswordEntry.moveBindingToMonicaCategory(categoryId: Long?) = copy(
        categoryId = categoryId,
        keepassDatabaseId = null,
        keepassGroupPath = null,
        keepassEntryUuid = null,
        keepassGroupUuid = null,
        bitwardenVaultId = null,
        bitwardenCipherId = null,
        bitwardenFolderId = null,
        bitwardenRevisionDate = null,
        bitwardenLocalModified = false,
    )

    suspend fun movePasswordsToCategoryAwait(
        ids: List<Long>,
        categoryId: Long?,
        sourceDeleteGate: PasswordMoveSourceDeleteGate? = null
    ) {
        if (ids.isEmpty()) return
        val nativeIds = ids.filter(takagi.ru.monica.keepass.KeePassMonicaPasswordStore::isUiId)
        if (nativeIds.isNotEmpty()) {
            moveKeePassPasswordsToMonicaCategoryAwait(nativeIds, categoryId, sourceDeleteGate).getOrThrow()
            movePasswordsToCategoryAwait(ids - nativeIds.toSet(), categoryId, sourceDeleteGate)
            return
        }
        val entries = repository.getPasswordsByIds(ids)
        // U7/R8 确认点：本流将删除的 KDBX 源之前确认降级；取消 → 中止（尚未执行任何变更）。
        confirmPasswordMoveSourceDeletionOrThrow(sourceDeleteGate, entries, MonicaLocalTarget, "category move")
        val targetEntries = entries.map { it.moveBindingToMonicaCategory(categoryId) }
        repository.updatePasswordMoveBindings(targetEntries, entries)
        // Moving a password to a Monica category must stay local-only.
        // Category linkage may be used by other sync workflows, but it must not
        // silently convert password ownership during a local move action.
        // U7/R-C：删源收尾——再核验 + 按流回滚 + 失败浮现（此前返回值被忽略）。
        finishCategoryMoveSourceDeletion(entries, targetEntries)
    }

    /** U7/R-C：rebind 收尾结局 → 结果面类型化异常（中止 = 双保留；删源失败 = 双保留）。 */
    private suspend fun finishCategoryMoveSourceDeletion(entries: List<PasswordEntry>,
        targetEntries: List<PasswordEntry>) {
        val outcome = finishRebindingPasswordMoveWithVerifiedSourceDelete(
            restoreOriginals = { repository.restorePasswordMoveBindingsBestEffort(entries, targetEntries) },
            verifySourcesFreshForDeletion = {
                passwordMoveSourcesFreshForDeletion(entries, targetEntries)
            },
            deleteSources = { deleteMovedKeePassPasswordSources(entries, "category") },
        )
        requireRebindingMoveClosedOrThrow(
            outcome,
            abortedMessage = "Category move aborted before KeePass source deletion; originals preserved",
            deleteFailedMessage = "KeePass source delete failed after category move; originals preserved",
        )
    }

    /**
     * U7/R8 确认点：任何源删除（含原库直移 callee 的内嵌删源）之前，按注册中心目标映射
     * 声明计算降级报告并经门确认。降级为空 → 直达；取消或门缺失且报告非空 → 中止
     * （调用点保证此刻尚未执行任何变更，源天然保留）。
     */
    private suspend fun confirmPasswordMoveSourceDeletionOrThrow(
        sourceDeleteGate: PasswordMoveSourceDeleteGate?,
        sources: List<PasswordEntry>,
        writeTarget: VaultWriteTarget,
        flowTag: String,
    ) {
        if (writeTarget != BitwardenTarget) sources.forEach { takagi.ru.monica.bitwarden.service.BitwardenTransferGuard.requirePortable(appContext, it) }
        val confirmed = collectPasswordMoveMappingDegradationReport(sources, writeTarget)
            .let { report -> sourceDeleteGate.confirmSourceDeletionOrAbort(report) }
        if (!confirmed) {
            throw PasswordMoveAbortedSourcesPreservedException(
                "$flowTag cancelled before source deletion; originals preserved"
            )
        }
    }

    private suspend fun collectPasswordMoveMappingDegradationReport(
        sources: List<PasswordEntry>,
        writeTarget: VaultWriteTarget,
    ) = collectPasswordMappingDegradationReport(this, writeTarget, sources)

    /** U7/R-C：rebind 收尾结局 → 结果面类型化异常（中止 = 双保留；删源失败 = 双保留）。 */
    private fun requireRebindingMoveClosedOrThrow(
        outcome: PasswordRebindingMoveOutcome,
        abortedMessage: String,
        deleteFailedMessage: String,
    ) {
        when (outcome) {
            PasswordRebindingMoveOutcome.SOURCE_DELETED -> Unit
            PasswordRebindingMoveOutcome.ABORTED_SOURCES_PRESERVED ->
                throw PasswordMoveAbortedSourcesPreservedException(abortedMessage)
            PasswordRebindingMoveOutcome.SOURCE_DELETE_FAILED ->
                throw PasswordMoveSourceDeleteFailedException(deleteFailedMessage)
        }
    }

    /**
     * U7/R-C 删源前再核验（既有先例 `check(store.get(source.id) == source)`）：
     * 会话有效 + 每条源行仍存在且符合本流预期的移动后绑定（检测确认窗口内的
     * 并发改写/自动锁定漂移）。
     */
    private suspend fun passwordMoveSourcesFreshForDeletion(
        entries: List<PasswordEntry>,
        expectedMovedEntries: List<PasswordEntry>,
    ): Boolean {
        if (!SessionManager.isUnlocked.value) return false
        val expectedById = expectedMovedEntries.associateBy(PasswordEntry::id)
        val byId = repository.getPasswordsByIds(entries.map(PasswordEntry::id)).associateBy(PasswordEntry::id)
        return entries.all { entry ->
            val current = byId[entry.id] ?: return@all false
            val expected = expectedById[entry.id] ?: return@all false
            current.hasSameMoveBinding(expected)
        }
    }

    suspend fun moveKeePassPasswordsToMonicaCategoryAwait(
        ids: List<Long>,
        categoryId: Long?,
        sourceDeleteGate: PasswordMoveSourceDeleteGate? = null
    ): Result<Int> {
        if (ids.isEmpty()) return Result.success(0)
        return try {
            val entries = repository.getPasswordsByIds(ids)
            val keepassEntries = entries.filter { it.keepassDatabaseId != null }
            if (keepassEntries.isEmpty()) {
                Result.success(0)
            } else {
                // U7/R8 确认点：原库直移 callee 删源内嵌，确认必须先于该分支。
                confirmPasswordMoveSourceDeletionOrThrow(sourceDeleteGate, keepassEntries, MonicaLocalTarget, "KeePass move to Monica local")

                val nativeEntries = keepassEntries.filter { takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(it.id) }
                if (nativeEntries.isNotEmpty()) {
                    transferOriginalKeePassPasswords(nativeEntries) { buildMonicaLocalCopy(it, categoryId) }
                    val remaining = keepassEntries - nativeEntries.toSet()
                    val moved = nativeEntries.size +
                        moveKeePassPasswordsToMonicaCategoryAwait(remaining.map { it.id }, categoryId, sourceDeleteGate).getOrThrow()
                    Result.success(moved)
                } else {
                    val targetEntries = keepassEntries.map { it.moveBindingToMonicaCategory(categoryId) }
                    repository.updatePasswordMoveBindings(targetEntries, keepassEntries)

                    // U7/R-C：删源收尾——再核验 + 按流回滚（此前仅布尔检查、无还原）。
                    val outcome = finishRebindingPasswordMoveWithVerifiedSourceDelete(
                        restoreOriginals = { repository.restorePasswordMoveBindingsBestEffort(keepassEntries, targetEntries) },
                        verifySourcesFreshForDeletion = {
                            passwordMoveSourcesFreshForDeletion(keepassEntries, targetEntries)
                        },
                        deleteSources = { deleteMovedKeePassPasswordSources(keepassEntries, "monica_local") },
                    )
                    requireRebindingMoveClosedOrThrow(
                        outcome,
                        abortedMessage = "Move to Monica local aborted before KeePass source deletion; originals preserved",
                        deleteFailedMessage = "KeePass source cleanup failed after moving password to Monica local; originals preserved",
                    )
                    Result.success(keepassEntries.size)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }
    
    fun movePasswordsToKeePassDatabase(ids: List<Long>, databaseId: Long?) {
        viewModelScope.launch {
            movePasswordsToKeePassDatabaseAwait(ids, databaseId)
        }
    }

    suspend fun movePasswordsToKeePassDatabaseAwait(ids: List<Long>, databaseId: Long?) {
        if (ids.isEmpty()) return
        if (databaseId != null && !canWriteKeePassDatabase(databaseId)) {
            Log.w("PasswordViewModel", "movePasswordsToKeePassDatabase blocked because KeePass target is unavailable")
            return
        }
        movePasswordsToKeePassInternal(
            ids = ids,
            buildUpdatedEntry = { entry ->
                if (databaseId == null) {
                    entry.copy(
                        keepassDatabaseId = null,
                        keepassGroupPath = null,
                        keepassEntryUuid = null,
                        keepassGroupUuid = null,
                        bitwardenVaultId = null,
                        bitwardenFolderId = null,
                        bitwardenCipherId = null,
                        bitwardenRevisionDate = null,
                        bitwardenLocalModified = false,
                        updatedAt = Date()
                    )
                } else {
                    KeePassCrossDatabaseTransfer.bindPasswordToTarget(
                        entry = entry,
                        databaseId = databaseId,
                        groupPath = null
                    ).copy(updatedAt = Date())
                }
            }
        )
    }

    fun movePasswordsToKeePassGroup(ids: List<Long>, databaseId: Long, groupPath: String) {
        viewModelScope.launch {
            movePasswordsToKeePassGroupAwait(ids, databaseId, groupPath)
        }
    }

    suspend fun movePasswordsToKeePassGroupAwait(ids: List<Long>, databaseId: Long, groupPath: String) {
        if (ids.isEmpty()) return
        if (!canWriteKeePassDatabase(databaseId)) {
            Log.w("PasswordViewModel", "movePasswordsToKeePassGroup blocked because KeePass target is unavailable")
            return
        }
        movePasswordsToKeePassInternal(
            ids = ids,
            buildUpdatedEntry = { entry ->
                KeePassCrossDatabaseTransfer.bindPasswordToTarget(
                    entry = entry,
                    databaseId = databaseId,
                    groupPath = groupPath
                ).copy(updatedAt = Date())
            }
        )
    }

    /**
     * Updates only Monica's searchable Room projection after the raw KDBX move
     * has already completed in [LocalKeePassViewModel]. This must not write the
     * KDBX again, otherwise a lossless native move can be replaced by a second
     * projection-built entry with a different UUID.
     */
    suspend fun finalizePasswordsWrittenToKeePassAwait(
        targetEntryUuidsByPasswordId: Map<Long, String>,
        databaseId: Long,
        groupPath: String?
    ) {
        if (targetEntryUuidsByPasswordId.isEmpty()) return
        val entries = repository.getPasswordsByIds(targetEntryUuidsByPasswordId.keys.toList())
        val native = entries.filter { takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(it.id) }
        if (native.isNotEmpty()) {
            val store = requireNotNull(monicaKeePassStore)
            (native.mapNotNull { it.keepassDatabaseId } + databaseId).distinct().forEach { store.refresh(it) }
            val target = store.refresh(databaseId)
            native.filter { it.isArchived }.forEach { source ->
                val uuid = targetEntryUuidsByPasswordId.getValue(source.id)
                val row = target.rows.single { it.keepassEntryUuid == uuid }
                store.save(databaseId, listOf(row.copy(isArchived = false, archivedAt = null)), emptyMap())
            }
        }
        (entries - native.toSet()).forEach { entry ->
            val targetEntryUuid = targetEntryUuidsByPasswordId[entry.id]
                ?: return@forEach

            if (entry.hasBitwardenCipherBinding()) {
                takagi.ru.monica.bitwarden.service.BitwardenTransferGuard.requirePortable(appContext, entry, copy = false)
                val vaultId = entry.bitwardenVaultId
                    ?: throw IllegalStateException("Bitwarden vault binding is missing")
                val cipherId = entry.bitwardenCipherId
                    ?.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("Bitwarden cipher binding is missing")
                val queueResult = bitwardenRepository?.queueTransferredCipherDelete(
                    vaultId = vaultId,
                    cipherId = cipherId,
                    entryId = entry.id,
                    reviewedRevision = entry.bitwardenRevisionDate
                ) ?: Result.failure(IllegalStateException(strings.get(R.string.entry_message_bitwarden_unavailable)))
                if (queueResult.isFailure) {
                    throw queueResult.exceptionOrNull()
                        ?: IllegalStateException(strings.get(R.string.bitwarden_message_delete_queue_failed))
                }
            }

            val updatedEntry = KeePassCrossDatabaseTransfer
                .bindPasswordProjectionAfterNativeMove(
                    entry = entry,
                    databaseId = databaseId,
                    groupPath = groupPath,
                    targetEntryUuid = targetEntryUuid
                )
                .copy(updatedAt = Date())
            repository.updatePasswordEntry(updatedEntry)

            if (entry.mdbxDatabaseId != null) {
                appContext?.let { context ->
                    runCatching {
                        AttachmentContainer.facade(context).removeAttachmentsFromMdbxSource(entry)
                    }.onFailure { error ->
                        Log.e(
                            "PasswordViewModel",
                            "Failed to remove MDBX attachment mirrors after KeePass move: ${error.message}"
                        )
                    }
                }
            }
        }
    }

    fun movePasswordsToMdbxDatabase(ids: List<Long>, databaseId: Long?, folderId: String? = null) {
        viewModelScope.launch {
            movePasswordsToMdbxDatabaseAwait(ids, databaseId, folderId)
        }
    }

    suspend fun movePasswordsToMdbxDatabaseAwait(
        ids: List<Long>,
        databaseId: Long?,
        folderId: String? = null,
        sourceDeleteGate: PasswordMoveSourceDeleteGate? = null
    ) {
        if (ids.isEmpty()) return
        val targetId = databaseId ?: return
        movePasswordsToMdbxFoldersAwait(
            databaseId = targetId,
            folderIdsByPasswordId = ids.associateWith { folderId },
            sourceDeleteGate = sourceDeleteGate
        )
    }

    suspend fun preflightMdbxFolderMoveAwait(
        entries: List<PasswordEntry>,
        databaseId: Long,
        folderIdsByPasswordId: Map<Long, String?>,
    ) {
        if (entries.isEmpty()) return
        val transfer = MdbxListTransfer(requireNotNull(appContext))
        val target = takagi.ru.monica.credentialexchange.ImportDestination(
            takagi.ru.monica.credentialexchange.ImportDestinationKind.MDBX, databaseId)
        val crossStore = entries.filter { it.mdbxDatabaseId != databaseId }
        val preflight = transfer.preflight(crossStore, target, folderIdsByPasswordId)
        if (preflight.failures.isNotEmpty()) {
            throw PasswordMoveAbortedSourcesPreservedException(
                "MDBX move aborted by preflight; originals preserved"
            )
        }
    }

    suspend fun movePasswordsToMdbxFoldersAwait(
        databaseId: Long,
        folderIdsByPasswordId: Map<Long, String?>,
        sourceDeleteGate: PasswordMoveSourceDeleteGate? = null
    ) {
        if (folderIdsByPasswordId.isEmpty()) return
        val entries = repository.getPasswordsByIds(folderIdsByPasswordId.keys.toList())
        check(entries.size == folderIdsByPasswordId.size) { "The selection changed; refresh and try again" }
        var sameVault = entries.filter { it.mdbxDatabaseId == databaseId }
        var crossStore = entries.filter { it.mdbxDatabaseId != databaseId }
        val transfer = MdbxListTransfer(requireNotNull(appContext))
        val target = takagi.ru.monica.credentialexchange.ImportDestination(
            takagi.ru.monica.credentialexchange.ImportDestinationKind.MDBX, databaseId)
        val preflight = transfer.preflight(crossStore, target, folderIdsByPasswordId)
        if (preflight.failures.isNotEmpty()) {
            throw PasswordMoveAbortedSourcesPreservedException(
                "MDBX move aborted by preflight; originals preserved"
            )
        }
        // U7/R8 确认点：跨库部分经校验式可移植传输复制，删源内嵌于传输；确认必须先于
        // 任何变更。同库改夹不删源，不入门。
        confirmPasswordMoveSourceDeletionOrThrow(sourceDeleteGate, crossStore, MdbxTarget, "MDBX move")
        val archivedIds = entries.filter { it.isArchived }.map { it.id }.toSet()
        val archivedByDatabase = entries.filter { it.isArchived && it.mdbxDatabaseId != null }
            .groupBy { requireNotNull(it.mdbxDatabaseId) }
            .mapValues { (_, values) -> values.map { it.id }.toSet() }
        val archivedNonMdbxIds = entries.filter { it.isArchived && it.mdbxDatabaseId == null }
            .map { it.id }.toSet()
        val expectedEntries = entries.associateBy { it.id }
        var sameVaultCompleted = 0
        var completedIds: Set<Long> = emptySet()
        suspend fun transferCrossStoreAndMerge() {
            try {
                transfer.transfer(crossStore, target, folderIdsByPasswordId,
                    onPasswordCommitted = { completedIds = completedIds + it },
                    onPasswordUncertain = { completedIds = completedIds + it })
            } catch (error: PasswordMovePartialSourcesException) {
                if (sameVaultCompleted <= 0) throw error
                throw PasswordMovePartialSourcesException(
                    completed = error.completed + sameVaultCompleted,
                    total = error.total + sameVaultCompleted,
                    sourceDeleteFailed = error.sourceDeleteFailed,
                    cause = error,
                    sourceDeleted = error.sourceDeleted,
                    sourceTotal = error.sourceTotal,
                )
            } catch (error: PasswordMoveAbortedSourcesPreservedException) {
                if (sameVaultCompleted <= 0) throw error
                throw PasswordMovePartialSourcesException(
                    completed = sameVaultCompleted,
                    total = entries.size,
                    sourceDeleteFailed = false,
                    cause = error,
                    sourceDeleted = 0,
                    sourceTotal = crossStore.size,
                )
            } catch (error: PasswordMoveSourceDeleteFailedException) {
                if (sameVaultCompleted <= 0) throw error
                throw PasswordMovePartialSourcesException(
                    completed = sameVaultCompleted,
                    total = entries.size,
                    sourceDeleteFailed = true,
                    cause = error,
                    sourceDeleted = 0,
                    sourceTotal = crossStore.size,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (unknown: MdbxNativeCommitStateUnknownException) {
                throw unknown
            } catch (error: Exception) {
                if (sameVaultCompleted <= 0) throw error
                throw PasswordMovePartialSourcesException(
                    completed = sameVaultCompleted,
                    total = entries.size,
                    sourceDeleteFailed = false,
                    cause = error,
                    sourceDeleted = 0,
                    sourceTotal = crossStore.size,
                )
            }
        }
        try {
            try {
                if (archivedIds.isNotEmpty()) {
                    unarchivePasswordsAwait(archivedIds.toList())
                    val refreshed = repository.getPasswordsByIds(entries.map { it.id })
                    check(refreshed.size == entries.size) { "The selection changed; refresh and try again" }
                    sameVault = refreshed.filter { it.mdbxDatabaseId == databaseId }
                    crossStore = refreshed.filter { it.mdbxDatabaseId != databaseId }
                }
                if (sameVault.isNotEmpty()) {
                    sameVaultCompleted = repository.moveMdbxPasswordsToFolder(sameVault, databaseId, folderIdsByPasswordId)
                    completedIds = sameVault.map { it.id }.toSet()
                    if (crossStore.isEmpty()) transfer.refreshAfterCommit(databaseId)
                }
                transferCrossStoreAndMerge()
            } catch (cancelled: MdbxPasswordFolderMoveCancelledException) {
                sameVaultCompleted = cancelled.completed
                completedIds = cancelled.completedIds
                throw cancelled
            } catch (error: MdbxPasswordFolderMovePartialException) {
                completedIds = error.completedIds
                if (error.completed <= 0) {
                    throw PasswordMoveAbortedSourcesPreservedException(error.message.orEmpty())
                }
                if (error.completed == error.total) {
                    // Every native same-vault group committed; only Room bookkeeping failed.
                    // Continue the remaining cross-store and supplementary work instead of
                    // turning a fully committed password selection into an early batch abort.
                    sameVaultCompleted = error.completed
                    Log.w("PasswordViewModel", "MDBX move projection bookkeeping failed after commit")
                    if (crossStore.isEmpty()) {
                        transfer.refreshAfterCommit(databaseId)
                        return
                    }
                    transferCrossStoreAndMerge()
                    return
                }
                throw PasswordMovePartialSourcesException(
                    completed = error.completed,
                    total = entries.size,
                    sourceDeleteFailed = false,
                    cause = error,
                    sourceDeleted = 0,
                    sourceTotal = crossStore.size,
                )
            }
        } catch (cancelled: CancellationException) {
            val rollback = withContext(NonCancellable) {
                restoreMdbxMoveArchivesByDatabase(transfer, archivedByDatabase, completedIds, expectedEntries, archivedNonMdbxIds)
            }
            if (!rollback.isComplete) cancelled.addSuppressed(PasswordMoveRollbackIncompleteException(rollback))
            throw cancelled
        } catch (error: Exception) {
            val rollback = withContext(NonCancellable) {
                restoreMdbxMoveArchivesByDatabase(transfer, archivedByDatabase, completedIds, expectedEntries, archivedNonMdbxIds)
            }
            if (!rollback.isComplete) {
                val incomplete = PasswordMoveRollbackIncompleteException(rollback)
                incomplete.addSuppressed(error)
                throw incomplete
            }
            throw error
        }
    }

    private suspend fun refreshAndRestoreMdbxMoveArchives(
        transfer: MdbxListTransfer,
        databaseId: Long,
        ids: Set<Long>,
        expectedEntries: Map<Long, PasswordEntry>,
    ): PasswordMoveBindingRestoreResult {
        try {
            transfer.refresh(databaseId)
        } catch (_: CancellationException) {
            // The outer failure path already rethrows cancellation after restoration.
        } catch (error: Exception) {
            Log.w("PasswordViewModel", "MDBX move projection refresh failed: ${error.javaClass.simpleName}")
        }
        return restoreMdbxMoveArchives(ids, expectedEntries)
    }

    private suspend fun restoreMdbxMoveArchives(
        ids: Set<Long>,
        expectedEntries: Map<Long, PasswordEntry>,
    ): PasswordMoveBindingRestoreResult =
        restorePasswordMoveArchivesBestEffort(
            ids = ids,
            expectedEntries = expectedEntries,
            load = repository::getPasswordEntryById,
            archive = ::archiveSingleEntry,
        )

    suspend fun moveMdbxPasswordsToMonicaCategoryAwait(
        entries: List<PasswordEntry>,
        categoryId: Long?,
        sourceDeleteGate: PasswordMoveSourceDeleteGate? = null
    ) {
        val transfer = MdbxListTransfer(requireNotNull(appContext))
        val target = takagi.ru.monica.credentialexchange.ImportDestination.Local
        entries.forEach { require(it.mdbxDatabaseId != null) }
        val preflight = transfer.preflight(entries, target,
            entries.associate { it.id to categoryId?.let { category -> "folder:$category" } })
        if (preflight.failures.isNotEmpty()) {
            throw PasswordMoveAbortedSourcesPreservedException(
                "MDBX move to Monica local aborted by preflight; originals preserved"
            )
        }
        // U7/R8 确认点：同上的可移植传输（删源内嵌）；Monica 本地目标当前零提示类结局。
        confirmPasswordMoveSourceDeletionOrThrow(sourceDeleteGate, entries, MonicaLocalTarget, "MDBX move to Monica local")
        val archivedByDatabase = entries.filter { it.isArchived }
            .groupBy { requireNotNull(it.mdbxDatabaseId) }
            .mapValues { (_, values) -> values.map { it.id }.toSet() }
        val expectedEntries = entries.associateBy { it.id }
        var transferEntries = entries
        val committedIds = mutableSetOf<Long>()
        try {
            if (archivedByDatabase.isNotEmpty()) {
                unarchivePasswordsAwait(archivedByDatabase.values.flatten().toList())
                val refreshed = repository.getPasswordsByIds(entries.map { it.id })
                check(refreshed.size == entries.size) { "The selection changed; refresh and try again" }
                transferEntries = refreshed
            }
            transfer.transfer(transferEntries, target,
                transferEntries.associate { it.id to categoryId?.let { category -> "folder:$category" } },
                onPasswordCommitted = { committedIds += it },
                onPasswordUncertain = { committedIds += it })
        } catch (cancelled: CancellationException) {
            val rollback = withContext(NonCancellable) {
                restoreMdbxMoveArchivesByDatabase(transfer, archivedByDatabase, committedIds, expectedEntries)
            }
            if (!rollback.isComplete) cancelled.addSuppressed(PasswordMoveRollbackIncompleteException(rollback))
            throw cancelled
        } catch (error: Exception) {
            val rollback = withContext(NonCancellable) {
                restoreMdbxMoveArchivesByDatabase(transfer, archivedByDatabase, committedIds, expectedEntries)
            }
            if (!rollback.isComplete) {
                val incomplete = PasswordMoveRollbackIncompleteException(rollback)
                incomplete.addSuppressed(error)
                throw incomplete
            }
            throw error
        }
    }

    private suspend fun restoreMdbxMoveArchivesByDatabase(
        transfer: MdbxListTransfer,
        archivedByDatabase: Map<Long, Set<Long>>,
        committedIds: Set<Long>,
        expectedEntries: Map<Long, PasswordEntry>,
        archivedNonMdbxIds: Set<Long> = emptySet(),
    ): PasswordMoveBindingRestoreResult {
        val restored = mutableListOf<Long>()
        val alreadyRestored = mutableListOf<Long>()
        val failures = mutableListOf<PasswordMoveBindingRestoreFailure>()
        archivedByDatabase.forEach { (databaseId, ids) ->
            val result = refreshAndRestoreMdbxMoveArchives(transfer, databaseId, ids - committedIds, expectedEntries)
            restored += result.restoredEntryIds
            alreadyRestored += result.alreadyRestoredEntryIds
            failures += result.failures
        }
        val other = restoreMdbxMoveArchives(archivedNonMdbxIds - committedIds, expectedEntries)
        restored += other.restoredEntryIds
        alreadyRestored += other.alreadyRestoredEntryIds
        failures += other.failures
        return PasswordMoveBindingRestoreResult(restored, alreadyRestored, failures)
    }


    private suspend fun movePasswordsToKeePassInternal(
        ids: List<Long>,
        buildUpdatedEntry: (PasswordEntry) -> PasswordEntry
    ) {
        val entries = repository.getPasswordsByIds(ids)
        entries.forEach { takagi.ru.monica.bitwarden.service.BitwardenTransferGuard.requirePortable(appContext, it) }
        entries.forEach { entry ->
            val updatedEntry = buildUpdatedEntry(entry)
            if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(entry.id)) {
                val targetId = updatedEntry.keepassDatabaseId
                if (targetId == null) transferOriginalKeePassPasswords(listOf(entry)) { buildMonicaLocalCopy(it, updatedEntry.categoryId) }
                else if (targetId == entry.keepassDatabaseId) requireNotNull(monicaKeePassStore).save(targetId, listOf(updatedEntry), emptyMap())
                else requireNotNull(monicaKeePassStore).moveToDatabase(entry, targetId, updatedEntry.keepassGroupPath)
                return@forEach
            }
            val customFields = resolveKeePassCustomFieldsForSync(
                entryId = entry.id,
                customFieldsOverride = null
            )
            val keepassSync = keepassPasswordUpdateExecutor.syncUpdatedEntry(
                existingEntry = entry,
                updatedEntry = updatedEntry,
                resolvePassword = { candidate ->
                    decodePasswordOrNull(candidate.password) ?: candidate.password
                },
                customFields = customFields,
                persistUpdate = { persistedEntry ->
                    repository.updatePasswordEntry(persistedEntry)
                }
            )
            if (keepassSync.isFailure) {
                Log.e(
                    "PasswordViewModel",
                    "KeePass password move failed before local update: ${keepassSync.exceptionOrNull()?.message}"
                )
                return@forEach
            }

            if (entry.hasBitwardenCipherBinding()) {
                val vaultId = entry.bitwardenVaultId
                val cipherId = entry.bitwardenCipherId
                if (vaultId == null || cipherId.isNullOrBlank()) return@forEach

                val queueResult = bitwardenRepository?.queueTransferredCipherDelete(
                    vaultId = vaultId,
                    cipherId = cipherId,
                    entryId = entry.id,
                    reviewedRevision = entry.bitwardenRevisionDate
                ) ?: Result.failure(IllegalStateException(strings.get(R.string.entry_message_bitwarden_unavailable)))
                if (queueResult.isFailure) {
                    throw queueResult.exceptionOrNull()
                        ?: IllegalStateException(strings.get(R.string.bitwarden_message_delete_queue_failed))
                }
            }
            if (entry.mdbxDatabaseId != null) {
                appContext?.let { context ->
                    runCatching {
                        AttachmentContainer.facade(context).removeAttachmentsFromMdbxSource(entry)
                    }.onFailure { error ->
                        Log.e(
                            "PasswordViewModel",
                            "Failed to remove MDBX attachment mirrors after KeePass move: ${error.message}"
                        )
                    }
                }
            }
        }
    }

    fun movePasswordsToBitwardenFolder(ids: List<Long>, vaultId: Long, folderId: String) {
        viewModelScope.launch {
            movePasswordsToBitwardenFolderAwait(ids, vaultId, folderId)
        }
    }

    suspend fun movePasswordsToBitwardenFolderAwait(
        ids: List<Long>,
        vaultId: Long,
        folderId: String,
        sourceDeleteGate: PasswordMoveSourceDeleteGate? = null
    ) {
        if (ids.isEmpty()) return
        val entries = repository.getPasswordsByIds(ids)
        check(entries.none { it.isDeleted } && entries.map { it.id }.toSet() == ids.toSet()) {
            strings.get(R.string.transfer_binding_changed)
        }
        // U7/R8 确认点：原库直移 callee 删源内嵌，确认必须先于该分支。
        entries.forEach { takagi.ru.monica.bitwarden.service.BitwardenTransferGuard.requirePortable(appContext, it, vaultId, copy = false) }
        confirmPasswordMoveSourceDeletionOrThrow(sourceDeleteGate, entries, BitwardenTarget, "Bitwarden move")
        val native = entries.filter { takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(it.id) }
        if (native.isNotEmpty()) {
            transferOriginalKeePassPasswords(native) { source -> buildMonicaLocalCopy(source, null).copy(
                bitwardenVaultId = vaultId, bitwardenFolderId = folderId) }
            movePasswordsToBitwardenFolderAwait(
                ids = ids - native.map { it.id }.toSet(),
                vaultId = vaultId,
                folderId = folderId,
                sourceDeleteGate = sourceDeleteGate
            )
            return
        }
        val now = Date()
        val targetEntries = entries.map { entry ->
            val keepExistingCipher = entry.bitwardenVaultId == vaultId &&
                !entry.bitwardenCipherId.isNullOrBlank()
            entry.copy(
                categoryId = null,
                keepassDatabaseId = null,
                keepassGroupPath = null,
                keepassEntryUuid = null,
                keepassGroupUuid = null,
                mdbxDatabaseId = null,
                mdbxFolderId = null,
                bitwardenVaultId = vaultId,
                bitwardenCipherId = entry.bitwardenCipherId.takeIf { keepExistingCipher },
                bitwardenFolderId = folderId,
                bitwardenRevisionDate = entry.bitwardenRevisionDate.takeIf { keepExistingCipher },
                bitwardenLocalModified = keepExistingCipher,
                replicaGroupId = null,
                isArchived = false,
                archivedAt = null,
                updatedAt = now
            )
        }
        val reviewedNotes = sourceDeleteGate?.reviewedNotes
        if (reviewedNotes != null && entries.any { reviewedNotes.covers(it.id) }) {
            // Only a local rebind (or a folder change in this account). No external source
            // to delete: commit the reviewed fields and ownership together or neither.
            check(entries.all { it.isLocalOnlyEntry() || it.bitwardenVaultId == vaultId &&
                it.keepassDatabaseId == null && it.mdbxDatabaseId == null }) { strings.get(R.string.transfer_binding_changed) }
            reviewedNotes.write(entries, vaultId) {
                repository.updatePasswordMoveBindings(targetEntries, entries)
                entries.map { it.id }
            }
            bitwardenRepository?.requestLocalMutationSync(vaultId)
            return
        }
        repository.updatePasswordMoveBindings(targetEntries, entries)
        // U7/R-C：删源收尾——再核验 + 按流回滚 + 失败浮现（此前返回值被忽略）。
        val outcome = finishRebindingPasswordMoveWithVerifiedSourceDelete(
            restoreOriginals = { repository.restorePasswordMoveBindingsBestEffort(entries, targetEntries) },
            verifySourcesFreshForDeletion = {
                passwordMoveSourcesFreshForDeletion(entries, targetEntries)
            },
            deleteSources = { deleteMovedKeePassPasswordSources(entries, "bitwarden") },
        )
        requireRebindingMoveClosedOrThrow(
            outcome,
            abortedMessage = "Bitwarden move aborted before source deletion; originals preserved",
            deleteFailedMessage = "KeePass source delete failed after Bitwarden move; originals preserved",
        )
        bitwardenRepository?.requestLocalMutationSync(vaultId)
    }

    private suspend fun deleteMovedKeePassPasswordSources(
        entries: List<PasswordEntry>,
        target: String
    ): Boolean {
        val keepassEntries = entries.filter { it.keepassDatabaseId != null }
        if (keepassEntries.isEmpty()) return true
        check(keepassEntries.none { takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(it.id) }) {
            "Original KeePass sources require verified destination copies before deletion"
        }
        val attachmentsReady = runCatching {
            materializeMovedKeePassAttachments(keepassEntries)
        }.onFailure { error ->
            Log.e(
                "PasswordViewModel",
                "KeePass source delete blocked after password move to $target because attachments are not local-safe: ${error.message}"
            )
        }.isSuccess
        if (!attachmentsReady) return false

        val deleted = keepassPasswordDeleteExecutor.deleteBatch(
            entries = keepassEntries,
            useRecycleBin = false
        )
        if (!deleted) {
            Log.e(
                "PasswordViewModel",
                "KeePass source delete failed after password move to $target; target data was kept"
            )
        }
        return deleted
    }

    private suspend fun deleteMovedBitwardenPasswordSources(
        entries: List<PasswordEntry>,
        target: String
    ): Boolean {
        val repositoryInstance = bitwardenRepository ?: return entries.none { it.hasBitwardenCipherBinding() }
        val sourceEntries = entries.filter(PasswordEntry::hasBitwardenCipherBinding)
        if (sourceEntries.isEmpty()) return true
        appContext?.let { context ->
            val attachmentRepository = AttachmentContainer.repository(context)
            sourceEntries.forEach { entry ->
                attachmentRepository.convertSourceToLocal(
                    passwordId = entry.id,
                    fromSource = AttachmentSource.BITWARDEN
                )
            }
        }
        val affectedVaultIds = linkedSetOf<Long>()
        sourceEntries.forEach { entry ->
            val vaultId = entry.bitwardenVaultId ?: return@forEach
            val cipherId = entry.bitwardenCipherId?.takeIf(String::isNotBlank) ?: return@forEach
            val result = repositoryInstance.queueTransferredCipherDelete(
                vaultId = vaultId,
                cipherId = cipherId,
                entryId = entry.id,
                reviewedRevision = entry.bitwardenRevisionDate
            )
            if (result.isFailure) {
                Log.e(
                    "PasswordViewModel",
                    "Bitwarden source delete could not be queued after move to $target: ${result.exceptionOrNull()?.message}"
                )
                return false
            }
            affectedVaultIds += vaultId
        }
        affectedVaultIds.forEach(repositoryInstance::requestLocalMutationSync)
        return true
    }

    private suspend fun materializeMovedKeePassAttachments(entries: List<PasswordEntry>) {
        if (entries.isEmpty()) return
        val context = appContext ?: return
        val facade = AttachmentContainer.facade(context)
        val attachmentRepository = AttachmentContainer.repository(context)
        entries.forEach { entry ->
            val databaseId = entry.keepassDatabaseId ?: return@forEach
            val entryUuid = entry.keepassEntryUuid
            if (entryUuid.isNullOrBlank()) {
                val hasKeePassAttachments = attachmentRepository
                    .listByParentAndSource(entry.id, AttachmentSource.KEEPASS)
                    .isNotEmpty()
                if (hasKeePassAttachments) {
                    throw IllegalStateException("KeePass attachment transfer requires entry uuid")
                }
                return@forEach
            }
            facade.materializeKeePassAttachmentsForLocal(
                passwordId = entry.id,
                databaseId = databaseId,
                entryUuid = entryUuid
            )
        }
    }
    
    fun authenticate(password: String): Boolean {
        val isValid = securityManager.unlockVaultWithPassword(password)
        _isAuthenticated.value = isValid
        if (isValid) {
            securityManager.markVaultAuthenticated()
        }
        return isValid
    }

    /**
     * Restore only the UI-level authenticated flag.
     *
     * SessionManager and runtime unlock state must already be valid before this
     * is called. This method must not create or extend an unlock window.
     */
    fun restoreAuthenticatedUiState() {
        if (!_isAuthenticated.value) {
            _isAuthenticated.value = true
        }
    }

    /**
     * Backward-compatible wrapper for old call sites.
     */
    fun restoreAuthenticatedSession() {
        restoreAuthenticatedUiState()
    }

    /**
     * Developer bypass only affects UI state and must not mark the app session unlocked.
     */
    fun markAuthenticatedForBypass() {
        restoreAuthenticatedUiState()
    }
    
    fun setMasterPassword(password: String): Boolean {
        if (!securityManager.setMasterPassword(password)) return false
        _isAuthenticated.value = true
        securityManager.markVaultAuthenticated()
        return true
    }
    
    fun isMasterPasswordSet(): Boolean {
        return securityManager.isMasterPasswordSet()
    }
    
    fun logout() {
        _isAuthenticated.value = false
        SessionManager.markLocked()
    }
    
    fun addPasswordEntry(entry: PasswordEntry, onResult: (Long) -> Unit = {}) {
        addPasswordEntryWithResult(
            entry = entry,

        ) { id ->
            if (id != null) {
                onResult(id)
            }
        }
    }

    fun addPasswordEntryWithResult(
        entry: PasswordEntry,

        skipCategoryBinding: Boolean = false,
        passwordAlreadyEncrypted: Boolean = false,
        onEntryPersisted: (suspend (persistedId: Long) -> Unit)? = null,
        onResult: (Long?) -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val id = withContext(Dispatchers.IO) {
                    createPasswordEntryInternal(
                        entry = entry,

                        skipCategoryBinding = skipCategoryBinding,
                        passwordAlreadyEncrypted = passwordAlreadyEncrypted,
                        onEntryPersisted = onEntryPersisted,
                        localCommit = true
                    )
                }
                onResult(id)
            } catch (cancellation: kotlin.coroutines.cancellation.CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                // 评审 F2：创建失败必须完成回调（null = 该条失败）——否则复制漏斗的
                // CompletableDeferred await 永久挂起；失败经结果面按计数呈现。
                Log.e("PasswordViewModel", "addPasswordEntry failed", error)
                onResult(null)
            }
        }
    }

    private suspend fun createPasswordEntryInternal(
        entry: PasswordEntry,

        skipCategoryBinding: Boolean = false,
        passwordAlreadyEncrypted: Boolean = false,
        customFieldsOverride: List<CustomFieldDraft>? = null,
        preserveStoredFields: Boolean = false,
        onEntryPersisted: (suspend (persistedId: Long) -> Unit)? = null,
        localCommit: Boolean = false
    ): Long? {
        if (entry.mdbxDatabaseId != null && entry.keepassDatabaseId == null && entry.bitwardenVaultId == null &&
            mdbxPasswordEditor?.isOpen == true) {
            val editor = requireNotNull(mdbxPasswordEditor)
            val rows = listOf(entry.copy(id = 0L,
                password = if (passwordAlreadyEncrypted) securityManager.decryptData(entry.password) else entry.password)
                to customFieldsOverride.orEmpty())
            return (if (localCommit) editor.saveLocally(entry.mdbxDatabaseId, rows)
                else editor.save(entry.mdbxDatabaseId, rows)).single().id
        }
        if (entry.keepassDatabaseId != null && entry.mdbxDatabaseId == null && entry.bitwardenVaultId == null &&
            monicaKeePassStore != null && synchronized(nativeKeePassReaders) { entry.keepassDatabaseId in nativeKeePassReaders }) {
            return runCatching {
                val plain = if (passwordAlreadyEncrypted) securityManager.decryptData(entry.password) else entry.password
                requireNotNull(monicaKeePassStore).save(entry.keepassDatabaseId, listOf(entry.copy(id = 0L, password = plain)),
                    mapOf(0L to customFieldsOverride.orEmpty())).single().id
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                Log.w("PasswordViewModel", "KeePass original-vault create failed: ${error.javaClass.simpleName}")
                null
            }
        }
        val boundEntry = (if (skipCategoryBinding) entry else applyCategoryBinding(entry)).let { candidate ->
            // 只在"纯 KeePass 新建"场景下补 entryUuid；若 candidate 同时绑定了 Bitwarden vault，
            // 说明 keepassDatabaseId 其实是 applyCategoryBinding 根据当前 UI 过滤误塞进去的，
            // 继续补 UUID 会让 entry 同时拥有 concrete KeePass + concrete Bitwarden 绑定，
            // resolveOwnership 会判为 Conflict 导致 normalizePasswordInsert 后续 block 整个创建。
            if (candidate.keepassDatabaseId != null &&
                candidate.keepassEntryUuid.isNullOrBlank() &&
                candidate.bitwardenVaultId == null
            ) {
                candidate.copy(keepassEntryUuid = UUID.randomUUID().toString())
            } else {
                candidate
            }
        }
        val normalizedBoundEntry = BitwardenMutationStateHelper.normalizePasswordInsert(boundEntry)
        if (normalizedBoundEntry.hasOwnershipConflict()) {
            Log.w(
                "PasswordViewModel",
                "Blocked password create because of ownership conflict"
            )
            return null
        }
        val encryptedEntry = normalizedBoundEntry.copy(
            // 复制已有条目（batch copy / cross-container）的 password 字段已经是 Monica SecurityManager
            // 加密过的密文，不需要再加密一次，否则解密时会多出一层导致显示乱码或用不了。
            password = if (passwordAlreadyEncrypted) {
                normalizedBoundEntry.password
            } else {
                securityManager.encryptData(normalizedBoundEntry.password)
            },
            authenticatorKey = encodeAuthenticatorKeyForStorage(normalizedBoundEntry.authenticatorKey),
            createdAt = Date(),
            updatedAt = Date()
        )
        val id = keepassPasswordCreateExecutor.create(
            localEntry = encryptedEntry,
            syncEntry = normalizedBoundEntry,
            // 复制物化挂点（KTD-5/U6）：随 insertPasswordEntry 在 Room 提交相位内转发；
            // 未传挂点时保持单参插入（普通新建路径不变）。
            insertEntry = { candidate ->
                repository.insertPasswordEntry(candidate, onEntryPersisted)
            },
            rollbackEntry = repository::deletePasswordEntryById,
            resolvePassword = { if (passwordAlreadyEncrypted) securityManager.decryptData(it.password) else it.password },
            customFields = resolveKeePassCustomFieldsForSync(
                entryId = 0,
                customFieldsOverride = customFieldsOverride,
                preserveStoredFields = preserveStoredFields,
            )
        ) ?: return null
        if (customFieldsOverride == null) {
            normalizedBoundEntry.bitwardenVaultId?.let { vaultId ->
                bitwardenRepository?.requestLocalMutationSync(vaultId)
            }
        }


        return id
    }

    suspend fun copyPasswordToMonicaLocal(
        entry: PasswordEntry,
        categoryId: Long?
    ): Long? {
        requireTransferableOriginalReferences(entry)
        takagi.ru.monica.bitwarden.service.BitwardenTransferGuard.requirePortable(appContext, entry)
        val newId = createPasswordEntryInternal(
            entry = buildMonicaLocalCopy(entry, categoryId),

            skipCategoryBinding = true,
            // 源条目的 password 已经是 Monica SecurityManager 加密过的密文，直接复用
            passwordAlreadyEncrypted = !takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(entry.id),
            onEntryPersisted = { persistedId ->
                materializeEntryCopySideTables(sourceId = entry.id, targetId = persistedId)
            }
        )
        return newId
    }

    internal suspend fun copyPasswordForBatch(source: PasswordEntry,
        target: takagi.ru.monica.ui.components.UnifiedMoveCategoryTarget,
        gate: PasswordMoveSourceDeleteGate? = null): Long? = withContext(Dispatchers.IO) {
        try {
            val copy = buildEncryptedPasswordCopy(source, target)
            val fields = getCustomFieldsByEntryIdSync(source.id)
            suspend fun insert() = createPasswordEntryInternal(copy, skipCategoryBinding = true,
                passwordAlreadyEncrypted = true, customFieldsOverride = fields.map(CustomFieldDraft::fromCustomField),
                preserveStoredFields = true,
                onEntryPersisted = { newId ->
                    if (fields.isNotEmpty()) requireNotNull(customFieldRepository).saveFieldsForEntries(
                        mapOf(newId to fields.map { it.copy(id = 0, entryId = newId) }))
                    materializeEntryHistoryRowsCopy(source.id, newId)
                }, localCommit = true)
            val notes = gate?.reviewedNotes?.takeIf { it.covers(source.id) }
            val id = if (notes == null) insert() else notes.write(listOf(source), requireNotNull(copy.bitwardenVaultId)) {
                listOf(requireNotNull(insert()))
            }.single()
            if (id != null) copy.bitwardenVaultId?.let { bitwardenRepository?.requestLocalMutationSync(it) }
            id
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("PasswordViewModel", "Batch copy failed: ${error.javaClass.simpleName}")
            null
        }
    }

    /**
     * 复制侧表物化（KTD-5 / U6）：把源条目的自定义字段行与密码历史行复制到新条目 id 上，
     * 供 [PasswordRepository.insertPasswordEntry] / `insertPasswordEntries` 的物化挂点在
     * Room 提交相位内调用（行落库之后、镜像读出之前），使 MDBX 载荷构建与 Bitwarden
     * cipher 构建按新 id 读到真实侧表数据。
     *
     * - 字段行保真：保留 title/value/isProtected/sortOrder（本地和跨库复制均保留空值字段）；源为 KDBX 原库条目时经 store 读取字段。
     * - 历史行保真：Room 历史行密文与 lastUsedAt 原样随行（R11：不解密）。KDBX 原库
     *   历史不在 Room，不物化——按语义归位表该来源维持复制提示（Notice）。
     * - sourceId == targetId（rebind 移动保持原 id）时跳过；镜像失败时物化行随
     *   rollbackRoom 级联清除（ForeignKey.CASCADE），零孤儿。
     *
     * 可见性 internal：PBM 复制漏斗把它作为 Bitwarden 单条复制的挂点传入
     * （经 addPasswordEntryWithResultAwait 的 onEntryPersisted）。
     */
    internal suspend fun materializeEntryCopySideTables(sourceId: Long, targetId: Long) {
        materializeEntryCustomFieldsCopy(sourceId, targetId)
        materializeEntryHistoryRowsCopy(sourceId, targetId)
    }

    /** 字段行保真复制（含空值字段，保序）；源读取经 [getCustomFieldsByEntryIdSync]（KDBX 原库条目走 store）。 */
    private suspend fun materializeEntryCustomFieldsCopy(sourceId: Long, targetId: Long) {
        if (sourceId <= 0 || targetId <= 0 || sourceId == targetId) return
        val fieldRepository = customFieldRepository ?: return
        val fields = getCustomFieldsByEntryIdSync(sourceId)
            .sortedWith(compareBy<CustomField> { it.sortOrder }.thenBy { it.id })
            .mapIndexed { index, field ->
                field.copy(
                    id = 0,
                    entryId = targetId,
                    sortOrder = index
                )
            }
        if (fields.isNotEmpty()) {
            fieldRepository.saveFieldsForEntries(mapOf(targetId to fields))
        }
    }

    /** 历史行保真复制：Room 行密文与 lastUsedAt 原样随行（KDBX 原库历史不在 Room，不物化）。 */
    private suspend fun materializeEntryHistoryRowsCopy(sourceId: Long, targetId: Long) {
        if (sourceId <= 0 || targetId <= 0 || sourceId == targetId) return
        repository.getPasswordHistoryByEntryIdSync(sourceId).forEach { row ->
            repository.insertPasswordHistory(row.copy(id = 0, entryId = targetId))
        }
    }

    internal suspend fun buildEncryptedPasswordCopy(source: PasswordEntry, target: takagi.ru.monica.ui.components.UnifiedMoveCategoryTarget): PasswordEntry {
        requireTransferableOriginalReferences(source)
        takagi.ru.monica.bitwarden.service.BitwardenTransferGuard.requirePortable(appContext, source)
        val copied = takagi.ru.monica.ui.buildCopiedEntryForTarget(source, target)
        return if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(source.id))
            copied.copy(password = securityManager.encryptData(source.password)) else copied
    }

    private suspend fun transferOriginalKeePassPasswords(entries: List<PasswordEntry>, target: (PasswordEntry) -> PasswordEntry) {
        entries.forEach(::requireTransferableOriginalReferences)
        val store = requireNotNull(monicaKeePassStore)
        check(entries.none { store.hasOriginalHistory(it.id) }) {
            "Original-vault history cannot be fully preserved in this destination; use a copy to retain the source"
        }
        val transferRevisions = store.requireTransfer(entries, removeSource = true)
        val created = mutableListOf<Long>()
        try {
            entries.forEach { source ->
                check(store.get(source.id) == source) { "KeePass selection changed; reload before moving" }
                val sourceFields = store.fields(source.id)
                val fields = sourceFields.map(CustomFieldDraft::fromCustomField)
                // 字段保存随物化挂点提前到 Room 提交相位内、镜像写出之前（U6/KTD-5）：
                // 修复此前"字段保存晚于 mirror 写出"导致目标载荷 custom_fields 为空。
                // 挂点内先登记回滚 id 再保存字段：保存抛出仍由既有 catch 按原顺序
                // 回滚（含当前条目），明文校验与回滚语义保持不变。
                var registeredByHook = false
                val id = createPasswordEntryInternal(target(source).copy(id = 0L),
                    skipCategoryBinding = true, passwordAlreadyEncrypted = false, customFieldsOverride = fields,
                    preserveStoredFields = true,
                    onEntryPersisted = { newId ->
                        registeredByHook = true
                        created += newId
                        if (sourceFields.isNotEmpty()) requireNotNull(customFieldRepository).saveFieldsForEntries(
                            mapOf(newId to sourceFields.map { it.copy(id = 0, entryId = newId) }))
                    })
                    ?: error("Destination password could not be saved; source retained")
                // 挂点未触达的创建分支（编辑器会话/原库直写）沿用旧登记时机。
                if (!registeredByHook) created += id
                val saved = requireNotNull(repository.getPasswordEntryById(id))
                check(getCustomFieldsByEntryIdSync(id).matchesKeePassCustomFields(sourceFields)) {
                    "Destination custom fields differ; source retained"
                }
                copyProjectCredentialAttachments(source, saved)
                check(inspectSecretState(saved).plainValueOrEmpty() == source.password) { "Destination password validation failed; source retained" }
            }
        } catch (error: Throwable) {
            withContext(NonCancellable) { created.asReversed().forEach { runCatching { rollbackPasswordTransferTargetAwait(it) } } }
            throw error
        }
        // Once every target is verified, retain them if source removal fails so neither copy is lost.
        store.delete(entries, recycle = false, transferRevisions = transferRevisions)
        created.mapNotNull { repository.getPasswordEntryById(it)?.bitwardenVaultId }.distinct()
            .forEach { bitwardenRepository?.requestLocalMutationSync(it) }
    }

    private fun requireTransferableOriginalReferences(entry: PasswordEntry) {
        if (!takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(entry.id)) return
        requireNotNull(monicaKeePassStore).requireTransfer(listOf(entry), removeSource = false)
        check(listOfNotNull(entry.ssoRefEntryId, entry.boundNoteId).none(takagi.ru.monica.keepass.KeePassMonicaPasswordStore::isUiId)) {
            "Original-vault links require destination references before this item can be copied or moved"
        }
    }

    suspend fun rollbackPasswordTransferTargetAwait(entryId: Long) {
        val entry = repository.getPasswordEntryById(entryId) ?: return
        if (entry.keepassDatabaseId != null) {
            check(keepassPasswordDeleteExecutor.deleteBatch(
                entries = listOf(entry),
                useRecycleBin = false
            )) { "KeePass transfer target rollback failed" }
        }
        val vaultId = entry.bitwardenVaultId
        val cipherId = entry.bitwardenCipherId
        if (vaultId != null && !cipherId.isNullOrBlank()) {
            bitwardenRepository?.queueCipherDelete(
                vaultId = vaultId,
                cipherId = cipherId,
                entryId = entry.id
            )?.getOrThrow()
        }
        appContext?.let { context ->
            runCatching { AttachmentContainer.facade(context).purgeByPassword(entryId) }
        }
        repository.deletePasswordEntryById(entryId)
        vaultId?.let { bitwardenRepository?.requestLocalMutationSync(it) }
    }

    suspend fun moveBitwardenPasswordToMonicaLocal(
        entry: PasswordEntry,
        categoryId: Long?
    ): Result<Long> {
        val newId = try {
            takagi.ru.monica.bitwarden.service.BitwardenTransferGuard.requirePortable(appContext, entry, copy = false)
            copyPasswordToMonicaLocal(entry, categoryId)
        }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (error: Exception) { return Result.failure(error) }
            ?: return Result.failure(IllegalStateException(strings.get(R.string.entry_message_local_copy_failed)))

        val facade = appContext?.let(AttachmentContainer::facade)
        if (facade != null) {
            val attachmentCount = facade.listByPassword(entry.id).size
            if (attachmentCount > 0) {
                val copiedCount = runCatching {
                    facade.cloneAttachmentsToNewParent(entry.id, newId)
                }.getOrElse { error ->
                    runCatching { facade.purgeByPassword(newId) }
                    repository.deletePasswordEntryById(newId)
                    return Result.failure(error)
                }
                if (copiedCount != attachmentCount) {
                    runCatching { facade.purgeByPassword(newId) }
                    repository.deletePasswordEntryById(newId)
                    return Result.failure(IllegalStateException(strings.get(R.string.entry_message_attachments_incomplete)))
                }
            }
        }

        val vaultId = entry.bitwardenVaultId
        val cipherId = entry.bitwardenCipherId
        if (vaultId != null && !cipherId.isNullOrBlank()) {
            val queueResult = runCatching { repository.commitLocalPasswordSave {
                val context = requireNotNull(appContext)
                val current = requireNotNull(repository.getPasswordEntryById(entry.id))
                check(current == entry) { strings.get(R.string.transfer_binding_changed) }
                takagi.ru.monica.bitwarden.service.BitwardenTransferGuard.requirePortable(context, current)
                ReviewedBitwardenNotes.restoreReturnedLink(context, newId)
                requireNotNull(bitwardenRepository).queueTransferredCipherDelete(vaultId, cipherId, entry.id,
                    reviewedRevision = requireNotNull(current.bitwardenRevisionDate)).getOrThrow()
            } }
            if (queueResult.isFailure) {
                if (facade != null) runCatching { facade.purgeByPassword(newId) }
                repository.deletePasswordEntryById(newId)
                (queueResult.exceptionOrNull() as? CancellationException)?.let { throw it }
                return Result.failure(
                    queueResult.exceptionOrNull() ?: IllegalStateException(strings.get(R.string.bitwarden_message_delete_queue_failed))
                )
            }
        }

        if (facade != null) {
            runCatching { facade.purgeByPassword(entry.id) }
                .onFailure { error ->
                    Log.w(
                        "PasswordViewModel",
                        "Bitwarden source attachment cache cleanup failed after a safe clone: ${error.message}"
                    )
                }
        }
        repository.deletePasswordEntry(entry)
        repository.deleteArchiveSyncMeta(entry.id)
        return Result.success(newId)
    }

    private fun buildMonicaLocalCopy(
        entry: PasswordEntry,
        categoryId: Long?
    ): PasswordEntry {
        return entry.copy(
            id = 0,
            categoryId = categoryId,
            keepassDatabaseId = null,
            keepassGroupPath = null,
            keepassEntryUuid = null,
            keepassGroupUuid = null,
            mdbxDatabaseId = null,
            mdbxFolderId = null,
            bitwardenVaultId = null,
            bitwardenCipherId = null,
            bitwardenFolderId = null,
            bitwardenRevisionDate = null,
            bitwardenLocalModified = false,
            replicaGroupId = null,
            isArchived = false,
            archivedAt = null,
            isDeleted = false,
            deletedAt = null
        )
    }

    fun addSecureItem(item: SecureItem) {
        viewModelScope.launch {
            secureItemRepository?.insertItem(item)
        }
    }
    
    
    fun updatePasswordEntry(entry: PasswordEntry) {
        viewModelScope.launch(bitwardenSaveContext()) {
            updatePasswordEntryInternal(entry)
        }
    }

    fun updateBoundNoteId(id: Long, noteId: Long?) {
        viewModelScope.launch(bitwardenSaveContext()) {
            repository.getPasswordEntryById(id)?.let { entry ->
                val resolvedNoteId = if (noteId != null && entry.mdbxDatabaseId != null) {
                    val note = secureItemRepository?.getItemById(noteId)
                    if (note != null && note.itemType == ItemType.NOTE) {
                        secureItemRepository.ensureMdbxCopyForBinding(
                            source = note,
                            databaseId = entry.mdbxDatabaseId
                        ).id
                    } else {
                        noteId
                    }
                } else {
                    noteId
                }
                updatePasswordEntryInternal(entry.copy(boundNoteId = resolvedNoteId))
            }
        }
    }

    private suspend fun updatePasswordEntryInternal(
        entry: PasswordEntry,
        customFieldsOverride: List<CustomFieldDraft>? = null,
        skipCategoryBinding: Boolean = false
    ): Boolean {
        if (entry.mdbxDatabaseId != null && mdbxPasswordEditor?.entry(entry.id) != null) {
            return runCatching {
                requireNotNull(mdbxPasswordEditor).saveLocally(entry.mdbxDatabaseId,
                    listOf(entry to (customFieldsOverride ?: mdbxPasswordEditor?.fields(entry.id)?.map(CustomFieldDraft::fromCustomField).orEmpty())))
                true
            }.getOrElse { if (it is CancellationException) throw it; false }
        }
        if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(entry.id)) {
            return runCatching {
                requireNotNull(monicaKeePassStore).save(requireNotNull(entry.keepassDatabaseId), listOf(entry),
                    customFieldsOverride?.let { mapOf(entry.id to it) }.orEmpty())
                true
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                Log.w("PasswordViewModel", "KeePass original-vault save failed: ${error.javaClass.simpleName}")
                false
            }
        }
        // 获取旧数据用于对比
        val oldEntry = repository.getPasswordEntryById(entry.id)
        
        // 应用分类绑定
        val boundEntry = if (skipCategoryBinding) entry else applyCategoryBinding(entry)
        if (boundEntry.hasOwnershipConflict()) {
            Log.w(
                "PasswordViewModel",
                "Blocked password update because of ownership conflict: entryId=${boundEntry.id}"
            )
            return false
        }
        val entryToUpdate = if (boundEntry.bitwardenVaultId != null) {
            boundEntry.copy(bitwardenLocalModified = true)
        } else {
            boundEntry
        }
        
        val historySession = entryToUpdate.bitwardenVaultId?.let {
            requireNotNull(bitwardenPasswordHistoryStore).run { prepareEditorVault(it); captureSession(it) }
        }
        val oldPassword = oldEntry?.let { decryptForDisplay(it.password) } ?: ""
        val resolvedPassword = resolvePasswordForUpdate(
            existing = oldEntry,
            pendingEntry = entryToUpdate,
            incomingPassword = entryToUpdate.password
        )
        val newPassword = decryptForDisplay(resolvedPassword)
        val persistedEntry = entryToUpdate.copy(
            password = resolvedPassword,
            authenticatorKey = encodeAuthenticatorKeyForStorage(entryToUpdate.authenticatorKey),
            updatedAt = Date()
        )

        var storedWithBitwardenHistory = false
        val keepassSync = keepassPasswordUpdateExecutor.syncUpdatedEntry(
            existingEntry = oldEntry,
            updatedEntry = persistedEntry,
            resolvePassword = { entryToUpdate.password },
            customFields = resolveKeePassCustomFieldsForSync(
                entryId = entryToUpdate.id,
                customFieldsOverride = customFieldsOverride
            ),
            persistUpdate = { updated ->
                if (historySession != null) check(requireNotNull(bitwardenPasswordHistoryStore).isSessionCurrent(historySession)) {
                    "History session changed while editing"
                }
                storedWithBitwardenHistory = if (oldEntry != null && updated.bitwardenVaultId != null) {
                    val store = requireNotNull(bitwardenPasswordHistoryStore)
                    if (oldEntry.keepassDatabaseId == null && oldEntry.mdbxDatabaseId == null && oldEntry.bitwardenVaultId == null) {
                        store.persistLocalTransfer(oldEntry, updated, oldPassword, requireNotNull(historySession))
                    } else store.persistPasswordTransition(oldEntry, updated, oldPassword, historySession)
                } else false
                if (!storedWithBitwardenHistory) repository.updatePasswordEntry(updated)
            }
        )
        if (keepassSync.isFailure) {
            Log.e(
                "PasswordViewModel",
                "KeePass password update failed before local update: ${keepassSync.exceptionOrNull()?.message}"
            )
            return false
        }

        if (oldEntry != null && !storedWithBitwardenHistory && oldPassword.isNotEmpty() && oldPassword != newPassword) {
            savePasswordHistorySnapshot(entryToUpdate.id, oldPassword)
        }

        if (customFieldsOverride == null) {
            entryToUpdate.bitwardenVaultId?.let { vaultId ->
                bitwardenRepository?.requestLocalMutationSync(vaultId)
            }
        }
        
        return true
    }

    private suspend fun savePasswordHistorySnapshot(entryId: Long, plainPassword: String) {
        if (plainPassword.isEmpty()) return
        val owner = repository.getPasswordEntryById(entryId)
        if (owner?.bitwardenVaultId != null) {
            check(requireNotNull(bitwardenPasswordHistoryStore).captureSnapshot(entryId, plainPassword))
            return
        }

        val latestHistory = repository.getPasswordHistoryByEntryIdSync(entryId).firstOrNull()
        val latestPassword = latestHistory?.let { decryptForDisplay(it.password) }
        if (latestPassword == plainPassword) return

        repository.insertPasswordHistory(
            PasswordHistoryEntry(
                entryId = entryId,
                password = securityManager.encryptDataLegacyCompat(plainPassword),
                lastUsedAt = Date()
            )
        )
        repository.trimPasswordHistory(entryId, PASSWORD_HISTORY_LIMIT)
    }
    
    fun deletePasswordEntry(entry: PasswordEntry) {
        viewModelScope.launch {
            val trashEnabled = trashSettings?.value?.first ?: true
            val commandPolicy = passwordProviderRegistry.commandPolicy(entry)
            val keepassId = entry.keepassDatabaseId
            val bitwardenVaultId = entry.bitwardenVaultId
            val bitwardenCipherId = entry.bitwardenCipherId
            val isBitwardenCipher = bitwardenVaultId != null && commandPolicy.usesRemoteDeleteQueue
            Log.i(
                "PasswordViewModel",
                "Delete requested: id=${entry.id}, title=${entry.title}, keepassId=$keepassId, trashEnabled=$trashEnabled, bitwardenCipher=$isBitwardenCipher"
            )

            if (isBitwardenCipher) {
                handleBitwardenQueuedDelete(
                    entry = entry,
                    vaultId = bitwardenVaultId!!,
                    cipherId = bitwardenCipherId!!,
                    commandPolicy = commandPolicy
                )
                return@launch
            }

            if (keepassId != null && !canWriteKeePassDatabase(keepassId)) {
                _keepassPermissionRepairRequests.tryEmit(
                    KeePassPermissionRepairRequest(databaseId = keepassId, entry = entry)
                )
                if (_keepassPermissionRepairRequests.subscriptionCount.value == 0) {
                    showKeePassWritePermissionError()
                }
                return@launch
            }
              
            if (keepassId != null) {
                deletePasswordEntriesBatch(listOf(entry))
            } else if (trashEnabled) {
                moveEntryToTrashLocalOnly(entry, commandPolicy)
            } else {
                permanentlyDeleteEntry(entry)
            }
        }
    }

    suspend fun deletePasswordEntriesBatch(
        entries: List<PasswordEntry>,
        onProgress: ((processed: Int, total: Int) -> Unit)? = null
    ): Int {
        if (entries.isEmpty()) return 0
        val native = entries.filter { takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(it.id) }
        if (native.isNotEmpty()) {
            return runCatching {
                requireNotNull(monicaKeePassStore).delete(native, trashSettings?.value?.first ?: true)
                val count = native.size + deletePasswordEntriesBatch(entries - native.toSet(), onProgress)
                onProgress?.invoke(count, entries.size)
                count
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                Log.w("PasswordViewModel", "KeePass original-vault deletion failed: ${error.javaClass.simpleName}")
                0
            }
        }

        val trashEnabled = trashSettings?.value?.first ?: true
        var deletedCount = 0
        var processedCount = 0
        val totalCount = entries.size
        onProgress?.invoke(processedCount, totalCount)
        val keepassTargets = mutableListOf<
            Pair<PasswordEntry, takagi.ru.monica.domain.provider.PasswordCommandPolicy>
        >()
        val localTargets = mutableListOf<
            Pair<PasswordEntry, takagi.ru.monica.domain.provider.PasswordCommandPolicy>
        >()

        entries.forEach { entry ->
            val commandPolicy = passwordProviderRegistry.commandPolicy(entry)
            val bitwardenVaultId = entry.bitwardenVaultId
            val bitwardenCipherId = entry.bitwardenCipherId
            val isBitwardenCipher = bitwardenVaultId != null && commandPolicy.usesRemoteDeleteQueue

            if (entry.keepassDatabaseId != null && !isBitwardenCipher) {
                keepassTargets += entry to commandPolicy
            } else {
                val deleted = if (isBitwardenCipher) {
                    if (!bitwardenCipherId.isNullOrBlank()) {
                        handleBitwardenQueuedDelete(
                            entry = entry,
                            vaultId = bitwardenVaultId!!,
                            cipherId = bitwardenCipherId,
                            commandPolicy = commandPolicy
                        )
                    } else {
                        false
                    }
                } else {
                    localTargets += entry to commandPolicy
                    true
                }
                if (deleted && isBitwardenCipher) {
                    deletedCount++
                    processedCount++
                    onProgress?.invoke(processedCount, totalCount)
                } else if (!isBitwardenCipher) {
                    // Local deletes are flushed below through repository batch APIs so MDBX gets one commit per vault.
                } else {
                    processedCount++
                    onProgress?.invoke(processedCount, totalCount)
                }
            }
        }

        if (localTargets.isNotEmpty()) {
            val appliedCount = applyLocalDeleteBatch(localTargets, trashEnabled)
            deletedCount += appliedCount
            // The native transaction commits as a batch; report that boundary once.
            processedCount += localTargets.size
            onProgress?.invoke(processedCount, totalCount)
        }

        if (keepassTargets.isEmpty()) return deletedCount

        keepassTargets
            .groupBy { it.first.keepassDatabaseId }
            .values
            .forEach { groupedEntries ->
                // KDBX saves always encode the whole database. Splitting into rows/chunks
                // repeats the expensive KDF and exposes partially updated lists.
                val remoteDeleted = keepassPasswordDeleteExecutor.deleteBatch(
                    entries = groupedEntries.map { it.first },
                    useRecycleBin = trashEnabled
                )
                if (remoteDeleted) {
                    deletedCount += withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
                        applyLocalDeleteBatch(groupedEntries, trashEnabled)
                    }
                } else {
                    appContext?.let {
                        Toast.makeText(it, R.string.keepass_delete_failed_reload, Toast.LENGTH_LONG).show()
                    }
                    Log.e("PasswordViewModel", "KeePass batch delete failed; preserved local rows")
                }
                processedCount += groupedEntries.size
                onProgress?.invoke(processedCount, totalCount)
            }

        return deletedCount
    }

    private suspend fun handleBitwardenQueuedDelete(
        entry: PasswordEntry,
        vaultId: Long,
        cipherId: String,
        commandPolicy: takagi.ru.monica.domain.provider.PasswordCommandPolicy
    ): Boolean {
        val queueResult = bitwardenRepository?.queueCipherDelete(
            vaultId = vaultId,
            cipherId = cipherId,
            entryId = entry.id
        )
        if (queueResult?.isFailure == true) {
            Log.e(
                "PasswordViewModel",
                "Queue Bitwarden delete failed: ${queueResult.exceptionOrNull()?.message}"
            )
            return false
        }
        if (!keepassPasswordDeleteExecutor.delete(entry, useRecycleBin = true)) return false

        val tombstone = passwordCommandStateFactory.createQueuedDeleteTombstone(
            entry = entry,
            now = Date(),
            commandPolicy = commandPolicy
        )
        repository.updatePasswordEntry(tombstone)
        repository.deleteArchiveSyncMeta(entry.id)

        Log.i("PasswordViewModel", "Delete queued as tombstone: id=${entry.id}")
        return true
    }

    private suspend fun applyLocalDeleteBatch(
        entries: List<Pair<PasswordEntry, takagi.ru.monica.domain.provider.PasswordCommandPolicy>>,
        trashEnabled: Boolean
    ): Int {
        if (entries.isEmpty()) return 0
        val originalEntries = entries.map { it.first }
        if (trashEnabled) {
            val now = Date()
            val softDeletedEntries = entries.map { (entry, commandPolicy) ->
                passwordCommandStateFactory.createSoftDeletedEntry(
                    entry = entry,
                    now = now,
                    commandPolicy = commandPolicy
                )
            }
            repository.updatePasswordEntries(softDeletedEntries)
            repository.deleteArchiveSyncMeta(originalEntries.map { it.id })
            originalEntries.forEach { entry ->

                Log.i("PasswordViewModel", "Delete moved to trash: id=${entry.id}")
            }
        } else {
            repository.deletePasswordEntries(originalEntries)
            repository.deleteArchiveSyncMeta(originalEntries.map { it.id })
            originalEntries.forEach { entry ->

                Log.i("PasswordViewModel", "Delete permanently removed: id=${entry.id}")
            }
        }
        return originalEntries.size
    }

    private suspend fun moveEntryToTrashLocalOnly(
        entry: PasswordEntry,
        commandPolicy: takagi.ru.monica.domain.provider.PasswordCommandPolicy
    ) {
        val softDeletedEntry = passwordCommandStateFactory.createSoftDeletedEntry(
            entry = entry,
            now = Date(),
            commandPolicy = commandPolicy
        )
        repository.updatePasswordEntry(softDeletedEntry)
        repository.deleteArchiveSyncMeta(entry.id)

        Log.i("PasswordViewModel", "Delete moved to trash: id=${entry.id}")
    }

    private suspend fun permanentlyDeleteEntry(entry: PasswordEntry) {
        if (!keepassPasswordDeleteExecutor.delete(entry, useRecycleBin = false)) {
            showKeePassWritePermissionError()
            return
        }

        permanentlyDeleteEntryLocalOnly(entry)
    }

    private suspend fun permanentlyDeleteEntryLocalOnly(entry: PasswordEntry) {
        repository.deletePasswordEntry(entry)
        repository.deleteArchiveSyncMeta(entry.id)

        Log.i("PasswordViewModel", "Delete permanently removed: id=${entry.id}")
    }
    
    fun toggleFavorite(id: Long, isFavorite: Boolean) {
        viewModelScope.launch {
            if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(id)) {
                getRawPasswordEntryById(id)?.let { updatePasswordEntryInternal(it.copy(isFavorite = isFavorite), skipCategoryBinding = true) }
                return@launch
            }
            repository.toggleFavorite(id, isFavorite)
        }
    }

    fun archivePassword(id: Long) {
        viewModelScope.launch {
            archivePasswordsInternal(listOf(id))
        }
    }

    fun archivePasswords(ids: List<Long>) {
        viewModelScope.launch {
            archivePasswordsInternal(ids)
        }
    }

    fun unarchivePassword(id: Long) {
        viewModelScope.launch {
            unarchivePasswordsInternal(listOf(id))
        }
    }

    fun unarchivePasswords(ids: List<Long>) {
        viewModelScope.launch {
            unarchivePasswordsAwait(ids)
        }
    }

    private suspend fun archivePasswordsAwait(ids: List<Long>) {
        archivePasswordsInternal(ids)
    }

    suspend fun unarchivePasswordsAwait(ids: List<Long>) {
        unarchivePasswordsInternal(ids)
    }

    private suspend fun archivePasswordsInternal(ids: List<Long>) {
        if (ids.isEmpty()) return
        val entries = repository.getPasswordsByIds(ids)
            .filter { !it.isDeleted }
        entries.forEach { entry ->
            archiveSingleEntry(entry)
        }
    }

    private suspend fun unarchivePasswordsInternal(ids: List<Long>) {
        if (ids.isEmpty()) return
        val entries = repository.getPasswordsByIds(ids)
            .filter { !it.isDeleted }
        entries.forEach { entry ->
            unarchiveSingleEntry(entry)
        }
    }

    private suspend fun archiveSingleEntry(entry: PasswordEntry) {
        if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(entry.id)) {
            check(updatePasswordEntryInternal(entry.copy(isArchived = true, archivedAt = Date()), skipCategoryBinding = true))
            return
        }
        if (entry.isArchived || entry.isDeleted) return

        val now = Date()
        val commandPolicy = passwordProviderRegistry.commandPolicy(entry)
        val providerType = commandPolicy.archiveProviderType
        val keepassDatabaseId = entry.keepassDatabaseId

        var archivedEntry = passwordCommandStateFactory.createArchivedEntry(
            entry = entry,
            now = now,
            commandPolicy = commandPolicy
        )
        repository.updatePasswordEntry(archivedEntry)

        val archiveResult = archiveEntryByProvider(
            entry = archivedEntry,
            keepassDatabaseId = keepassDatabaseId,
            providerType = providerType
        )
        archivedEntry = archiveResult.entry

        repository.upsertArchiveSyncMeta(buildArchiveSyncMeta(
            entry = entry,
            providerType = providerType,
            keepassDatabaseId = keepassDatabaseId,
            syncStatus = archiveResult.syncStatus,
            lastError = archiveResult.lastError
        ))
    }

    private suspend fun unarchiveSingleEntry(entry: PasswordEntry) {
        if (!entry.isArchived || entry.isDeleted) return
        if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(entry.id)) {
            check(updatePasswordEntryInternal(entry.copy(isArchived = false, archivedAt = null), skipCategoryBinding = true))
            return
        }
        if (!entry.isArchived || entry.isDeleted) return

        val now = Date()
        val archiveMeta = repository.getArchiveSyncMeta(entry.id)
        val commandPolicy = passwordProviderRegistry.commandPolicy(entry)
        val providerType = archiveMeta?.providerType ?: commandPolicy.archiveProviderType
        val keepassDatabaseId = entry.keepassDatabaseId

        var unarchivedEntry = passwordCommandStateFactory.createUnarchivedEntry(
            entry = entry,
            now = now,
            commandPolicy = commandPolicy
        )
        repository.updatePasswordEntry(unarchivedEntry)

        val unarchiveResult = unarchiveEntryByProvider(
            entry = unarchivedEntry,
            archiveMeta = archiveMeta,
            keepassDatabaseId = keepassDatabaseId,
            providerType = providerType
        )
        unarchivedEntry = unarchiveResult.entry

        repository.upsertArchiveSyncMeta(buildUnarchiveSyncMeta(
            entry = entry,
            archiveMeta = archiveMeta,
            providerType = providerType,
            keepassDatabaseId = keepassDatabaseId,
            syncStatus = unarchiveResult.syncStatus,
            lastError = unarchiveResult.lastError
        ))
    }

    private data class ArchiveOperationResult(
        val entry: PasswordEntry,
        val syncStatus: String,
        val lastError: String?
    )

    private suspend fun archiveEntryByProvider(
        entry: PasswordEntry,
        keepassDatabaseId: Long?,
        providerType: String
    ): ArchiveOperationResult {
        if (providerType != PasswordArchiveSyncMeta.PROVIDER_KEEPASS_GROUP) {
            return ArchiveOperationResult(
                entry = entry,
                syncStatus = defaultArchiveSyncStatus(providerType),
                lastError = null
            )
        }

        val targetArchivePath = ensureKeePassArchiveGroupPath(keepassDatabaseId)
        if (targetArchivePath == null) {
            return ArchiveOperationResult(
                entry = entry,
                syncStatus = PasswordArchiveSyncMeta.STATUS_FAILED,
                lastError = "KeePass archive group unavailable"
            )
        }
        val moveResult = moveKeePassEntryGroupPath(entry = entry, targetGroupPath = targetArchivePath)
        if (moveResult.isFailure) {
            return ArchiveOperationResult(
                entry = entry,
                syncStatus = PasswordArchiveSyncMeta.STATUS_FAILED,
                lastError = moveResult.exceptionOrNull()?.message ?: "KeePass archive move failed"
            )
        }

        val archivedEntry = entry.copy(keepassGroupPath = targetArchivePath, updatedAt = Date())
        repository.updatePasswordEntry(archivedEntry)
        return ArchiveOperationResult(
            entry = archivedEntry,
            syncStatus = PasswordArchiveSyncMeta.STATUS_SYNCED,
            lastError = null
        )
    }

    private suspend fun unarchiveEntryByProvider(
        entry: PasswordEntry,
        archiveMeta: PasswordArchiveSyncMeta?,
        keepassDatabaseId: Long?,
        providerType: String
    ): ArchiveOperationResult {
        if (providerType != PasswordArchiveSyncMeta.PROVIDER_KEEPASS_GROUP) {
            return ArchiveOperationResult(
                entry = entry,
                syncStatus = defaultArchiveSyncStatus(providerType),
                lastError = null
            )
        }

        val preferredPath = archiveMeta?.originKeePassGroupPath
        val restorePath = resolveKeePassRestorePathOrRoot(keepassDatabaseId, preferredPath)
        val moveResult = moveKeePassEntryGroupPath(entry = entry, targetGroupPath = restorePath)
        if (moveResult.isFailure) {
            return ArchiveOperationResult(
                entry = entry,
                syncStatus = PasswordArchiveSyncMeta.STATUS_FAILED,
                lastError = moveResult.exceptionOrNull()?.message ?: "KeePass unarchive move failed"
            )
        }

        val restoredEntry = entry.copy(keepassGroupPath = restorePath, updatedAt = Date())
        repository.updatePasswordEntry(restoredEntry)
        val lastError = if (preferredPath != null && preferredPath != restorePath) {
            "Origin group missing, restored to root"
        } else {
            null
        }
        return ArchiveOperationResult(
            entry = restoredEntry,
            syncStatus = PasswordArchiveSyncMeta.STATUS_SYNCED,
            lastError = lastError
        )
    }

    private fun defaultArchiveSyncStatus(providerType: String): String {
        return if (providerType == PasswordArchiveSyncMeta.PROVIDER_LOCAL) {
            PasswordArchiveSyncMeta.STATUS_SYNCED
        } else {
            PasswordArchiveSyncMeta.STATUS_PENDING
        }
    }

    private fun buildArchiveSyncMeta(
        entry: PasswordEntry,
        providerType: String,
        keepassDatabaseId: Long?,
        syncStatus: String,
        lastError: String?
    ): PasswordArchiveSyncMeta {
        return PasswordArchiveSyncMeta(
            entryId = entry.id,
            providerType = providerType,
            originKeePassDatabaseId = keepassDatabaseId,
            originKeePassGroupPath = entry.keepassGroupPath,
            originBitwardenFolderId = entry.bitwardenFolderId,
            syncStatus = syncStatus,
            lastError = lastError,
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun buildUnarchiveSyncMeta(
        entry: PasswordEntry,
        archiveMeta: PasswordArchiveSyncMeta?,
        providerType: String,
        keepassDatabaseId: Long?,
        syncStatus: String,
        lastError: String?
    ): PasswordArchiveSyncMeta {
        return PasswordArchiveSyncMeta(
            entryId = entry.id,
            providerType = providerType,
            originKeePassDatabaseId = archiveMeta?.originKeePassDatabaseId ?: keepassDatabaseId,
            originKeePassGroupPath = archiveMeta?.originKeePassGroupPath,
            originBitwardenFolderId = archiveMeta?.originBitwardenFolderId ?: entry.bitwardenFolderId,
            syncStatus = syncStatus,
            lastError = lastError,
            updatedAt = System.currentTimeMillis()
        )
    }

    private suspend fun moveKeePassEntryGroupPath(
        entry: PasswordEntry,
        targetGroupPath: String?
    ): Result<Unit> {
        val databaseId = entry.keepassDatabaseId
            ?: return Result.failure(IllegalStateException("No KeePass database bound"))
        val bridge = keepassBridge
            ?: return Result.failure(IllegalStateException("KeePass bridge unavailable"))

        return bridge.updateLegacyPasswordEntry(
            databaseId = databaseId,
            entry = entry.copy(keepassGroupPath = targetGroupPath),
            resolvePassword = { resolvePlainPasswordForKeePass(it.password) },
            customFields = resolveKeePassCustomFieldsForSync(
                entryId = entry.id,
                customFieldsOverride = null
            )
        )
    }

    private suspend fun ensureKeePassArchiveGroupPath(databaseId: Long?): String? {
        val resolvedDatabaseId = databaseId ?: return null
        val bridge = keepassBridge ?: return null

        val rootPath = buildKeePassPathKey(null, MONICA_KEEPASS_ARCHIVE_ROOT_GROUP_NAME)
        val archivePath = buildKeePassPathKey(rootPath, MONICA_KEEPASS_ARCHIVE_GROUP_NAME)

        var groups = bridge.listLegacyGroups(resolvedDatabaseId).getOrElse { return null }

        if (groups.none { it.path == rootPath }) {
            val rootResult = bridge.createLegacyGroup(
                databaseId = resolvedDatabaseId,
                groupName = MONICA_KEEPASS_ARCHIVE_ROOT_GROUP_NAME
            )
            if (rootResult.isFailure) return null
            groups = bridge.listLegacyGroups(resolvedDatabaseId).getOrElse { return null }
        }

        if (groups.none { it.path == archivePath }) {
            val archiveResult = bridge.createLegacyGroup(
                databaseId = resolvedDatabaseId,
                groupName = MONICA_KEEPASS_ARCHIVE_GROUP_NAME,
                parentPath = rootPath
            )
            if (archiveResult.isFailure) return null
        }

        return archivePath
    }

    private suspend fun resolveKeePassRestorePathOrRoot(
        databaseId: Long?,
        preferredPath: String?
    ): String? {
        if (databaseId == null) return preferredPath
        if (preferredPath.isNullOrBlank()) return null
        val bridge = keepassBridge ?: return null

        val groups = bridge.listLegacyGroups(databaseId).getOrNull() ?: return null
        return groups.firstOrNull { it.path == preferredPath }?.path
    }

    private fun resolvePlainPasswordForKeePass(storedPassword: String): String {
        if (storedPassword.isBlank()) return ""
        return try {
            decryptForDisplay(storedPassword)
        } catch (_: Exception) {
            storedPassword
        }
    }
    
    fun toggleGroupCover(id: Long, website: String, isGroupCover: Boolean) {
        viewModelScope.launch {
            if (isGroupCover) {
                // 设置为封面,会自动清除该分组的其他封面
                repository.setGroupCover(id, website)
            } else {
                // 取消封面
                repository.updateGroupCoverStatus(id, false)
            }
        }
    }
    
    fun updateSortOrders(items: List<Pair<Long, Int>>) {
        viewModelScope.launch {
            repository.updateSortOrders(items)
        }
    }

    /**
     * 更新绑定的验证器密钥
     */
    fun updateAuthenticatorKey(id: Long, authenticatorKey: String) {
        viewModelScope.launch {
            repository.updateAuthenticatorKey(id, encodeAuthenticatorKeyForStorage(authenticatorKey))
        }
    }

    /**
     * 更新绑定的通行密钥元数据
     */
    fun updatePasskeyBindings(id: Long, passkeyBindings: String) {
        viewModelScope.launch {
            repository.updatePasskeyBindings(id, passkeyBindings)
        }
    }
    
    suspend fun getPasswordEntryById(id: Long): PasswordEntry? {
        return getRawPasswordEntryById(id)?.let { entry ->
            entry.copy(password = inspectSecretState(entry).plainValueOrEmpty())
        }
    }

    fun prepareNativeEditorSiblings(primaryId: Long, entryIds: List<Long>): Boolean =
        if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(primaryId))
            monicaKeePassStore?.prepareEditorSiblings(primaryId, entryIds) == true else true

    suspend fun recoverUnreadableBitwardenEntry(entryId: Long): BitwardenRecoveryResult {
        val entry = repository.getPasswordEntryById(entryId)
            ?: return BitwardenRecoveryResult.Error("Entry not found")
        val vaultId = entry.bitwardenVaultId
            ?: return BitwardenRecoveryResult.Error("Entry is not backed by Bitwarden")
        if (entry.bitwardenCipherId.isNullOrBlank()) {
            return BitwardenRecoveryResult.Error("Entry has no Bitwarden cipher binding")
        }
        val repositoryInstance = bitwardenRepository
            ?: return BitwardenRecoveryResult.Error("Bitwarden repository unavailable")

        return when (val result = repositoryInstance.syncForUserVisibleRequest(
            vaultId = vaultId,
            requestIdPrefix = "bw-password-recover-vault"
        )) {
            is BitwardenRepository.SyncResult.Success -> BitwardenRecoveryResult.Success
            is BitwardenRepository.SyncResult.Error -> BitwardenRecoveryResult.Error(result.message)
            is BitwardenRepository.SyncResult.EmptyVaultBlocked -> {
                BitwardenRecoveryResult.EmptyVaultBlocked(result.reason)
            }
        }
    }

    /**
     * Report-only history presence. Room rows retain ciphertext; native KeePass uses an
     * empty marker so non-password history is counted without reading historical secrets.
     * The marker is never passed to a destination writer.
     */
    suspend fun getPasswordHistoryRowsForMappingReport(entryId: Long): List<PasswordHistoryEntry> {
        if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(entryId)) {
            return if (requireNotNull(monicaKeePassStore).hasOriginalHistory(entryId)) {
                listOf(PasswordHistoryEntry(entryId = entryId, password = "", lastUsedAt = Date(0)))
            } else emptyList()
        }
        return repository.getPasswordHistoryByEntryIdSync(entryId)
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun getPasswordHistoryFlow(passwordId: Long): Flow<List<PasswordHistoryEntry>> {
        if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(passwordId))
            return monicaKeePassStore?.history(passwordId) ?: flowOf(emptyList())
        val ownerFlow = appContext?.let {
            takagi.ru.monica.data.PasswordDatabase.getDatabase(it).passwordHistoryDao().observeOwningEntry(passwordId)
        } ?: flow { emit(repository.readPasswordHistoryOwner(passwordId)) }
        return ownerFlow.flatMapLatest { owner ->
            if (owner == null) return@flatMapLatest flowOf(emptyList())
            val vaultId = owner.bitwardenVaultId
            val vaultGeneration = if (vaultId != null) {
                bitwardenRepository?.getVaultSessionGenerationFlow(vaultId) ?: flowOf(0L)
            } else flowOf(0L)
            combine(repository.getPasswordHistoryByEntryId(passwordId), SessionManager.isUnlocked,
                SessionManager.lockGeneration, vaultGeneration) { entries, unlocked, globalGeneration, accountGeneration ->
                if (!unlocked || SessionManager.lockGeneration.value != globalGeneration) return@combine emptyList()
                val store = bitwardenPasswordHistoryStore
                val session = if (vaultId != null) {
                    if (store == null || bitwardenRepository?.isVaultUnlocked(vaultId) != true) return@combine emptyList()
                    runCatching { store.captureSession(vaultId) }.getOrNull()?.takeIf { it.vaultGeneration == accountGeneration }
                        ?: return@combine emptyList()
                } else null
                val decoded = try {
                    entries.mapNotNull { entry ->
                        val password = decodeHistoryPasswordForDisplay(entry)
                        if (password.isEmpty()) null else entry.copy(password = password)
                    }
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Exception) {
                    Log.w("PasswordViewModel", "History decryption failed: ${error.javaClass.simpleName}")
                    return@combine emptyList()
                }
                if (!SessionManager.isUnlocked.value || SessionManager.lockGeneration.value != globalGeneration ||
                    repository.readPasswordHistoryOwner(passwordId) != owner ||
                    (session != null && store?.isSessionCurrent(session) != true)) emptyList() else decoded
            }
        }.flowOn(Dispatchers.IO)
    }

    /**
     * 为附件下载提供 [takagi.ru.monica.attachments.facade.AttachmentFacade.BitwardenContext]。
     *
     * 返回 null 表示 vault 未解锁或会话无效。
     */
    suspend fun getAttachmentBitwardenContext(
        vault: BitwardenVault,
        cipherId: String?
    ): takagi.ru.monica.attachments.facade.AttachmentFacade.BitwardenContext? {
        return bitwardenRepository?.getAttachmentBitwardenContext(vault, cipherId)
    }

    fun getBitwardenSyncRawHistoryFlow(
        vaultId: Long,
        cipherId: String
    ): Flow<List<BitwardenSyncRawHistoryItem>> {
        if (cipherId.isBlank()) return flowOf(emptyList())
        return repository.getBitwardenSyncRawRecords(vaultId, cipherId)
            .map { entries ->
                entries.map { entry ->
                    val payload = decodePasswordOrNull(entry.payloadCipherText)
                    BitwardenSyncRawHistoryItem(
                        id = entry.id,
                        operation = entry.operation,
                        endpoint = entry.endpoint,
                        payloadSource = entry.payloadSource,
                        payloadDigest = entry.payloadDigest,
                        responseCode = entry.responseCode,
                        success = entry.success,
                        capturedAt = entry.capturedAt,
                        payload = payload,
                        preview = bitwardenSnapshotPreviewParser.parse(
                            payload = payload,
                            symmetricKey = bitwardenRepository?.getCachedSymmetricKey(vaultId)
                        )
                    )
                }.filter { it.payloadSource == "SYNC_RESPONSE" }
            }
            .flowOn(Dispatchers.IO)
    }

    fun deletePasswordHistoryEntry(historyId: Long, vaultId: Long? = null) {
        val generation = SessionManager.lockGeneration.value
        val historySession = if (vaultId != null) runCatching { bitwardenPasswordHistoryStore?.captureSession(vaultId) }.getOrNull() ?: return else null
        viewModelScope.launch {
            if (!SessionManager.isUnlocked.value || generation != SessionManager.lockGeneration.value ||
                historySession != null && bitwardenPasswordHistoryStore?.isSessionCurrent(historySession) != true) return@launch
            if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(historyId)) {
                runCatching { requireNotNull(monicaKeePassStore).deleteHistory(historyId) }.onFailure {
                    if (it is CancellationException) throw it
                    Log.w("PasswordViewModel", "KeePass original-vault history deletion failed: ${it.javaClass.simpleName}")
                }
                return@launch
            }
            val row = appContext?.let {
                takagi.ru.monica.data.PasswordDatabase.getDatabase(it).passwordHistoryDao().getById(historyId)
            }
            val parent = row?.let { repository.getPasswordEntryById(it.entryId) }
            try {
                if (bitwardenPasswordHistoryStore?.deleteHistory(historyId, historySession) == true) {
                    parent?.bitwardenVaultId?.let { bitwardenRepository?.requestLocalMutationSync(it) }
                } else repository.deletePasswordHistoryById(historyId)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                Log.w("PasswordViewModel", "Bitwarden history deletion failed: ${error.javaClass.simpleName}")
                appContext?.let { Toast.makeText(it, strings.get(R.string.save_failed), Toast.LENGTH_SHORT).show() }
            }
        }
    }

    fun clearPasswordHistory(entryId: Long, vaultId: Long? = null) {
        val generation = SessionManager.lockGeneration.value
        val historySession = if (vaultId != null) runCatching { bitwardenPasswordHistoryStore?.captureSession(vaultId) }.getOrNull() ?: return else null
        viewModelScope.launch {
            if (!SessionManager.isUnlocked.value || generation != SessionManager.lockGeneration.value ||
                historySession != null && bitwardenPasswordHistoryStore?.isSessionCurrent(historySession) != true) return@launch
            if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(entryId)) {
                runCatching { requireNotNull(monicaKeePassStore).clearHistory(entryId) }.onFailure {
                    if (it is CancellationException) throw it
                    Log.w("PasswordViewModel", "KeePass original-vault history clear failed: ${it.javaClass.simpleName}")
                }
                return@launch
            }
            val parent = repository.getPasswordEntryById(entryId)
            try {
                if (bitwardenPasswordHistoryStore?.clear(entryId, historySession) == true) {
                    parent?.bitwardenVaultId?.let { bitwardenRepository?.requestLocalMutationSync(it) }
                } else repository.clearPasswordHistory(entryId)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                Log.w("PasswordViewModel", "Bitwarden history clear failed: ${error.javaClass.simpleName}")
                appContext?.let { Toast.makeText(it, strings.get(R.string.save_failed), Toast.LENGTH_SHORT).show() }
            }
        }
    }

    /**
     * Get linked TOTP data for a password entry
     */
    /** Read-only fallback for passwords whose OTP has no separate authenticator item. */
    fun resolvePasswordDetailAuthenticator(entry: PasswordEntry): TotpData? {
        if (entry.authenticatorKey.isBlank()) return null
        val raw = runCatching { securityManager.decryptDataIfMonicaCiphertext(entry.authenticatorKey) }
            .getOrNull() ?: return null
        return TotpDataResolver.fromAuthenticatorKey(raw, entry.title, entry.username)
            ?.takeIf { it.secret.isNotBlank() }
    }

    fun getLinkedTotpFlow(passwordId: Long): Flow<TotpData?> {
        val itemFlow = secureItemRepository?.getItemsByType(ItemType.TOTP) ?: return flowOf(null)
        return combine(itemFlow, repository.getAllPasswordEntries()) { items, passwords ->
            val boundPassword = passwords.firstOrNull { it.id == passwordId }
            val candidates = items.mapNotNull { item ->
                val data = parseStoredTotpData(item)
                if (data?.boundPasswordId == passwordId) item to data else null
            }
            val preferred = if (boundPassword?.mdbxDatabaseId != null) {
                candidates.firstOrNull { (item, _) ->
                    item.mdbxDatabaseId == boundPassword.mdbxDatabaseId
                }
            } else {
                candidates.firstOrNull { (item, _) ->
                    item.mdbxDatabaseId == null
                }
            } ?: candidates.firstOrNull()
            preferred?.second
        }.flowOn(Dispatchers.Default)
    }

    private fun normalizeMdbxTransferParent(parentFolderId: String?): String =
        parentFolderId?.takeIf { it.isNotBlank() } ?: "root"

    internal suspend fun copySecureItemsToMdbxBatch(items: List<SecureItem>, databaseId: Long, folderId: String?) =
        transferSecureItemsToMdbx(items, databaseId, folderId, copy = true)

    internal suspend fun moveSecureItemsToMdbxBatch(items: List<SecureItem>, databaseId: Long, folderId: String?) =
        transferSecureItemsToMdbx(items, databaseId, folderId, copy = false)

    private suspend fun transferSecureItemsToMdbx(items: List<SecureItem>, databaseId: Long, folderId: String?, copy: Boolean): MdbxSecureItemBatchResult {
        if (items.isEmpty()) return MdbxSecureItemBatchResult(0, 0)
        val secureRepository = requireNotNull(secureItemRepository)
        val transfer = MdbxListTransfer(requireNotNull(appContext))
        val target = takagi.ru.monica.credentialexchange.ImportDestination(
            takagi.ru.monica.credentialexchange.ImportDestinationKind.MDBX, databaseId)
        val conflicts = if (copy) emptySet() else findMdbxReplicaTargetConflictIds(items,
            secureRepository.getAllItemsIncludingArchived().first(), databaseId, folderId)
        val transferable = items.filter { it.id !in conflicts }
        val preflight = transfer.preflight(transferable, target, folderId, copy)
        if (preflight.failures.isNotEmpty()) {
            Log.w("PasswordViewModel", "MDBX secure-item batch preflight rejected the selection")
            return MdbxSecureItemBatchResult(0, items.size)
        }
        var success = 0
        val same = items.filter { !copy && it.mdbxDatabaseId == databaseId && it.id !in conflicts }
        if (same.isNotEmpty()) {
            try {
                val current = same.map { requireNotNull(secureRepository.getItemById(it.id)) }
                secureRepository.updateItems(current.map { it.copy(mdbxFolderId = folderId, categoryId = null) })
                success += same.size
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (unknown: MdbxNativeCommitStateUnknownException) { throw unknown }
            catch (failure: Exception) { Log.w("PasswordViewModel", "Native folder move failed: ${failure.javaClass.simpleName}") }
        }
        items.filter { it.id !in conflicts && it !in same }.forEach { source ->
            try { transfer.item(source, target, folderId, copy); success++ }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (unknown: MdbxNativeCommitStateUnknownException) { throw unknown }
            catch (failure: Exception) { Log.w("PasswordViewModel", "Verified MDBX transfer failed: ${failure.javaClass.simpleName}") }
        }
        return MdbxSecureItemBatchResult(success, items.size - success)
    }

    private fun prepareSecureItemDataForMdbx(item: SecureItem, isCopy: Boolean): String? {
        return when (item.itemType) {
            ItemType.PASSWORD -> null
            ItemType.TOTP -> {
                val totpData = parseStoredTotpData(item) ?: return null
                val detachedData = TotpDataResolver.normalizeTotpData(totpData).copy(
                    boundPasswordId = null,
                    categoryId = null,
                    keepassDatabaseId = null
                )
                val plainValue = Json.encodeToString(detachedData)
                if (isCopy) {
                    encodeStoredSensitiveValueForNewWrite(plainValue)
                } else {
                    encodeStoredSensitiveValueForCopy(item.itemData, plainValue)
                }
            }

            ItemType.BANK_CARD,
            ItemType.DOCUMENT,
            ItemType.BILLING_ADDRESS,
            ItemType.PAYMENT_ACCOUNT -> if (isCopy) {
                encodeStoredSensitiveValueForNewWrite(decryptStoredSensitiveValue(item.itemData))
            } else {
                item.itemData
            }

            ItemType.NOTE -> item.itemData
        }
    }

    private fun ItemType.toBitwardenPendingItemTypeOrNull(): String? = when (this) {
        ItemType.PASSWORD -> null
        ItemType.TOTP -> BitwardenPendingOperation.ITEM_TYPE_TOTP
        ItemType.BANK_CARD -> BitwardenPendingOperation.ITEM_TYPE_CARD
        ItemType.DOCUMENT -> BitwardenPendingOperation.ITEM_TYPE_DOCUMENT
        ItemType.BILLING_ADDRESS -> BitwardenPendingOperation.ITEM_TYPE_BILLING_ADDRESS
        ItemType.PAYMENT_ACCOUNT -> BitwardenPendingOperation.ITEM_TYPE_PAYMENT_ACCOUNT
        ItemType.NOTE -> BitwardenPendingOperation.ITEM_TYPE_NOTE
    }

    /**
     * 复制绑定 TOTP 到新密码（U6 口径声明）。
     *
     * 通道口径（语义归位表"绑定 SecureItem / Passkey 反向引用"行）：
     * - 本函数仅服务 MDBX 目标复制（`newPassword.mdbxDatabaseId == null` 即跳过，
     *   见下 MDBX-only 守卫）；KeePass/Monica 本地/Bitwarden 目标复制不克隆绑定 TOTP，
     *   条目上 authenticatorKey 仍随基础字段通道随行。
     * - 跨库移动由 `DatabaseManagerRepository.preflightTransfer` 在确认与写入前安全拒绝
     *   无法随迁的绑定关系；复制不删源，因此源库反向引用继续有效。
     * - 同库改夹保留 Room id 与原生身份，不需要重绑；本函数只在复制产生新 MDBX 密码后
     *   把绑定 TOTP 克隆到目标库并改绑到新密码 id。
     */
    suspend fun copyBoundTotpsForPasswordCopies(idPairs: List<Pair<Long, Long>>): Int {
        val secureRepository = secureItemRepository ?: return 0
        if (idPairs.isEmpty()) return 0

        val sourceIds = idPairs.map { it.first }.distinct()
        val newIds = idPairs.map { it.second }.distinct()
        val sourcePasswords = repository.getPasswordsByIds(sourceIds).associateBy { it.id }
        val newPasswords = repository.getPasswordsByIds(newIds).associateBy { it.id }
        val storedTotps = secureRepository.getItemsByType(ItemType.TOTP)
            .first()
            .mapNotNull { item ->
                val data = parseStoredTotpData(item)
                    ?: return@mapNotNull null
                item to data
            }

        val copiedNewPasswordIds = mutableSetOf<Long>()
        val pendingCopies = mutableListOf<BoundTotpPendingCopy>()
        idPairs.forEach { (sourceId, newId) ->
            val sourcePassword = sourcePasswords[sourceId] ?: return@forEach
            val newPassword = newPasswords[newId] ?: return@forEach
            if (newPassword.mdbxDatabaseId == null || !copiedNewPasswordIds.add(newId)) {
                return@forEach
            }

            val sourceTotp = resolveBoundTotpCopySource(
                sourcePassword = sourcePassword,
                storedTotps = storedTotps
            ) ?: return@forEach

            runCatching {
                val now = Date()
                val normalizedData = TotpDataResolver.normalizeTotpData(sourceTotp.data).copy(
                    boundPasswordId = newPassword.id,
                    categoryId = null,
                    keepassDatabaseId = null
                )
                if (normalizedData.secret.isBlank()) return@runCatching

                val copiedItem = sourceTotp.item?.copy(
                    id = 0,
                    title = sourceTotp.title,
                    notes = sourceTotp.notes,
                    itemData = encodeStoredSensitiveValueForCopy(
                        sourceTotp.item.itemData,
                        Json.encodeToString(normalizedData)
                    ),
                    categoryId = null,
                    keepassDatabaseId = null,
                    keepassGroupPath = null,
                    keepassEntryUuid = null,
                    keepassGroupUuid = null,
                    mdbxDatabaseId = newPassword.mdbxDatabaseId,
                    mdbxFolderId = newPassword.mdbxFolderId,
                    bitwardenVaultId = null,
                    bitwardenCipherId = null,
                    bitwardenFolderId = null,
                    bitwardenRevisionDate = null,
                    bitwardenLocalModified = false,
                    syncStatus = "NONE",
                    replicaGroupId = null,
                    isDeleted = false,
                    deletedAt = null,
                    createdAt = now,
                    updatedAt = now
                ) ?: SecureItem(
                    itemType = ItemType.TOTP,
                    title = sourceTotp.title,
                    notes = sourceTotp.notes,
                    itemData = Json.encodeToString(normalizedData),
                    isFavorite = false,
                    categoryId = null,
                    mdbxDatabaseId = newPassword.mdbxDatabaseId,
                    mdbxFolderId = newPassword.mdbxFolderId,
                    createdAt = now,
                    updatedAt = now
                )

                val authenticatorPayload = TotpDataResolver.toStoredPayload(sourceTotp.title, normalizedData)
                pendingCopies += BoundTotpPendingCopy(
                    targetPassword = newPassword,
                    item = copiedItem,
                    authenticatorPayload = authenticatorPayload
                )
            }.onFailure { error ->
                Log.w(
                    "PasswordViewModel",
                    "Failed to copy bound TOTP for password copy $sourceId -> $newId: ${error.message}"
                )
            }
        }
        if (pendingCopies.isEmpty()) return 0

        val createdIds = runCatching {
            secureRepository.insertItems(pendingCopies.map(BoundTotpPendingCopy::item))
        }.getOrElse { error ->
            Log.w(
                "PasswordViewModel",
                "Failed to batch-copy ${pendingCopies.size} bound TOTP items: ${error.message}"
            )
            return 0
        }
        check(createdIds.size == pendingCopies.size) {
            "Bound TOTP batch copy returned an incomplete ID list"
        }
        val passwordAuthenticatorUpdates = pendingCopies.mapNotNull { pending ->
            pending.authenticatorPayload
                .takeIf(String::isNotBlank)
                ?.takeIf {
                    decryptStoredSensitiveValue(pending.targetPassword.authenticatorKey) != it
                }
                ?.let { authenticatorPayload ->
                    pending.targetPassword.copy(
                        authenticatorKey = encodeAuthenticatorKeyForStorage(authenticatorPayload),
                        updatedAt = Date()
                    )
                }
        }
        runCatching {
            repository.updatePasswordEntries(passwordAuthenticatorUpdates)
        }.onFailure { error ->
            Log.w(
                "PasswordViewModel",
                "Failed to batch-update ${passwordAuthenticatorUpdates.size} copied password authenticator payloads: ${error.message}"
            )
        }
        return createdIds.size
    }

    private data class BoundTotpCopySource(
        val item: SecureItem?,
        val data: TotpData,
        val title: String,
        val notes: String
    )

    private data class BoundTotpPendingCopy(
        val targetPassword: PasswordEntry,
        val item: SecureItem,
        val authenticatorPayload: String
    )

    private fun resolveBoundTotpCopySource(
        sourcePassword: PasswordEntry,
        storedTotps: List<Pair<SecureItem, TotpData>>
    ): BoundTotpCopySource? {
        val passwordTotpData = parseStoredAuthenticatorKey(sourcePassword)?.copy(
            boundPasswordId = sourcePassword.id,
            categoryId = sourcePassword.categoryId
        )
        val passwordTotpKey = passwordTotpData?.let(::buildTotpCopyIdentityKey)

        val candidates = storedTotps.filter { (_, data) -> data.boundPasswordId == sourcePassword.id }
        val preferredStored = candidates.firstOrNull { (item, data) ->
            item.mdbxDatabaseId == sourcePassword.mdbxDatabaseId &&
                item.bitwardenVaultId == sourcePassword.bitwardenVaultId &&
                (passwordTotpKey == null || buildTotpCopyIdentityKey(data) == passwordTotpKey)
        } ?: candidates.firstOrNull { (_, data) ->
            passwordTotpKey != null && buildTotpCopyIdentityKey(data) == passwordTotpKey
        } ?: candidates.firstOrNull()

        if (preferredStored != null) {
            val (item, data) = preferredStored
            return BoundTotpCopySource(
                item = item,
                data = data,
                title = item.title,
                notes = item.notes
            )
        }

        return passwordTotpData?.let { data ->
            BoundTotpCopySource(
                item = null,
                data = data,
                title = sourcePassword.title,
                notes = strings.get(R.string.entry_message_from_password, sourcePassword.title)
            )
        }
    }

    private fun buildTotpCopyIdentityKey(data: TotpData): String {
        val normalized = TotpDataResolver.normalizeTotpData(data)
        return listOf(
            normalized.otpType.name,
            normalized.secret,
            normalized.algorithm.uppercase(Locale.ROOT),
            normalized.digits.toString(),
            normalized.period.toString(),
            normalized.counter.toString()
        ).joinToString("|")
    }
    
    /**
     * Verify master password
     */
    fun verifyMasterPassword(password: String): Boolean {
        return securityManager.verifyMasterPassword(password)
    }
    
    /**
     * Reset all application data - used for forgot password scenario
     * Supports selective clearing of different data categories
     */
    fun resetAllData(
        clearPasswords: Boolean = true,
        clearTotp: Boolean = true,
        clearDocuments: Boolean = true,
        clearBankCards: Boolean = true,
        clearGeneratorHistory: Boolean = true
    ) {
        // Reject before deleting any category when the canonical password document is
        // the installation's only unlock path. The UI explains the backup requirement.
        if (securityManager.isPasswordRecoveryMode) return
        viewModelScope.launch {
            try {
                // Clear selected data categories
                if (clearPasswords) {
                    repository.deleteAllPasswordEntries()
                }
                
                if (secureItemRepository != null) {
                    if (clearTotp) {
                        secureItemRepository.deleteAllTotpEntries()
                    }
                    
                    if (clearDocuments) {
                        secureItemRepository.deleteAllDocuments()
                    }
                    
                    if (clearBankCards) {
                        secureItemRepository.deleteAllBankCards()
                    }
                }
                
                if (clearGeneratorHistory && passwordHistoryManager != null) {
                    passwordHistoryManager.clearHistory()
                }
                
                // Always clear security data when resetting
                securityManager.clearSecurityData()
                
                // Reset authentication state
                _isAuthenticated.value = false
            } catch (e: Exception) {
                // Handle error - log it
                Log.e("PasswordViewModel", "Error clearing data", e)
            }
        }
    }
    
    /**
     * Change master password
     * 修改主密码并重新加密所有数据
     */
    fun changePassword(currentPassword: String, newPassword: String) {
        viewModelScope.launch {
            // Changing the wrapping password keeps the same MDK. Rewriting every
            // item is unnecessary and could overwrite a concurrent edit or sync.
            val saved = withContext(Dispatchers.IO) {
                securityManager.resetMasterPassword(currentPassword, newPassword)
            }
            if (saved) _isAuthenticated.value = true
        }
    }
    
    /**
     * Save security questions
     * 保存密保问题
     */
    fun saveSecurityQuestions(questions: List<Pair<String, String>>) {
        viewModelScope.launch {
            // TODO: 保存到DataStore或数据库
            // 答案应该加密存储
            questions.forEach { (question, answer) ->
                val encryptedAnswer = securityManager.encryptData(answer.lowercase())
                // 存储 question 和 encryptedAnswer
            }
        }
    }

    fun updateAppAssociationByWebsite(website: String, packageName: String, appName: String) {
        viewModelScope.launch {
            repository.updateAppAssociationByWebsite(website, packageName, appName)
        }
    }

    fun updateAppAssociationByTitle(title: String, packageName: String, appName: String) {
        viewModelScope.launch {
            repository.updateAppAssociationByTitle(title, packageName, appName)
        }
    }

    // ==========================================
    // Grouping Helpers
    // ==========================================

    private fun getPasswordInfoKey(entry: PasswordEntry): String {
        return "${entry.title}|${entry.website}|${entry.username}|${entry.notes}|${entry.appPackageName}|${entry.appName}"
    }

    private fun applyCategoryBinding(entry: PasswordEntry): PasswordEntry {
        val filterBoundEntry = when (val filter = _categoryFilter.value) {
            is CategoryFilter.KeePassDatabase -> {
                if (entry.keepassDatabaseId == null) entry.copy(keepassDatabaseId = filter.databaseId) else entry
            }
            is CategoryFilter.KeePassDatabaseStarred -> {
                if (entry.keepassDatabaseId == null) entry.copy(keepassDatabaseId = filter.databaseId) else entry
            }
            is CategoryFilter.KeePassDatabaseUncategorized -> {
                if (entry.keepassDatabaseId == null) entry.copy(keepassDatabaseId = filter.databaseId) else entry
            }
            is CategoryFilter.MdbxDatabase -> {
                if (entry.mdbxDatabaseId == null) entry.copy(mdbxDatabaseId = filter.databaseId) else entry
            }
            is CategoryFilter.KeePassGroupFilter -> {
                if (entry.keepassDatabaseId == null) {
                    entry.copy(
                        keepassDatabaseId = filter.databaseId,
                        keepassGroupPath = entry.keepassGroupPath ?: filter.groupPath
                    )
                } else if (entry.keepassGroupPath.isNullOrBlank()) {
                    entry.copy(keepassGroupPath = filter.groupPath)
                } else {
                    entry
                }
            }
            else -> entry
        }

        // Password category assignment should not silently change storage
        // ownership for local Monica items. Only entries that already belong to
        // Bitwarden may inherit/update folder linkage from a linked category.

        val categoryId = filterBoundEntry.categoryId ?: return filterBoundEntry
        val category = categories.value.find { it.id == categoryId } ?: return filterBoundEntry

        // KeePass 条目保持独立，不参与 Bitwarden 自动绑定
        if (filterBoundEntry.keepassDatabaseId != null) return filterBoundEntry

        val alreadyBitwardenOwned = filterBoundEntry.bitwardenVaultId != null ||
            !filterBoundEntry.bitwardenCipherId.isNullOrBlank()
        if (!alreadyBitwardenOwned) {
            return filterBoundEntry.copy(
                bitwardenVaultId = null,
                bitwardenFolderId = null,
                bitwardenLocalModified = false
            )
        }

        // 分类未绑定 Bitwarden：清理“待上传”绑定（已同步条目保持映射不动）
        if (category.bitwardenVaultId == null || category.bitwardenFolderId == null) {
            return if (filterBoundEntry.bitwardenCipherId == null) {
                filterBoundEntry.copy(
                    bitwardenVaultId = null,
                    bitwardenFolderId = null,
                    bitwardenLocalModified = false
                )
            } else {
                filterBoundEntry
            }
        }
        
        // 自动绑定到分类关联的 Bitwarden 文件夹
        return filterBoundEntry.copy(
            bitwardenVaultId = category.bitwardenVaultId,
            bitwardenFolderId = category.bitwardenFolderId,
            // 如果是已同步的条目，且文件夹改变了，标记为本地修改
            bitwardenLocalModified = if (filterBoundEntry.bitwardenCipherId != null && filterBoundEntry.bitwardenFolderId != category.bitwardenFolderId) true else filterBoundEntry.bitwardenLocalModified
        )
    }

    /**
     * Save a group of passwords.
     * Updates existing entries to preserve IDs (and TOTP links), creates new ones if needed,
     * and deletes removed ones.
     * The callback receives the ID of the first password (for TOTP binding).
     */
    fun saveGroupedPasswords(
        originalIds: List<Long>,
        commonEntry: PasswordEntry, // Contains common info and ONE password (ignored)
        passwords: List<String>,
        customFields: List<CustomFieldDraft> = emptyList(), // 自定义字段
        onComplete: (firstPasswordId: Long?) -> Unit = {}
    ) {
        val expectedLocalGeneration = SessionManager.lockGeneration.value
        viewModelScope.launch(bitwardenSaveContext()) {
            val firstPasswordId = withContext(Dispatchers.IO) {
                saveGroupedPasswordsInternal(
                    originalIds = originalIds,
                    requestedEntry = commonEntry,
                    passwords = passwords,
                    requestedCustomFields = customFields,
                    skipCategoryBinding = false,
                    expectedLocalGeneration = expectedLocalGeneration
                )
            }
            onComplete(firstPasswordId)
        }
    }

    fun savePasswordsAcrossTargets(
        originalIds: List<Long>,
        commonEntry: PasswordEntry,
        passwords: List<String>,
        targets: List<StorageTarget>,
        customFields: List<CustomFieldDraft> = emptyList(),
        onCompleteWithIds: (firstPasswordId: Long?, savedPasswordIds: List<Long>) -> Unit = { _, _ -> },
        embeddedContentSave: takagi.ru.monica.data.model.DeferredEmbeddedContentSave? = null,
        projectCredentials: List<takagi.ru.monica.data.model.ProjectCredentialGroup.Group>? = null,
        onComplete: (firstPasswordId: Long?) -> Unit = {}
    ) {
        val expectedLocalGeneration = SessionManager.lockGeneration.value
        viewModelScope.launch(bitwardenSaveContext()) {
            if (projectCredentials != null) {
                // Acquire before Room: native/cross-storage saves use the same project lock.
                projectCredentialSaveMutex.lock()
                val result = try {
                    val localOnly = targets.isNotEmpty() && targets.all { it is StorageTarget.MonicaLocal } &&
                        originalIds.all { repository.getPasswordEntryById(it)?.isLocalOnlyEntry() == true }
                    if (localOnly) {
                        // A legacy project can contain several accounts. Commit all of them under
                        // the same transaction and lock generation, including their custom fields.
                        commitLocalPasswordSave(expectedGeneration = expectedLocalGeneration) {
                            check(originalIds.all { repository.getPasswordEntryById(it)?.isLocalOnlyEntry() == true })
                            saveProjectCredentials(originalIds, commonEntry, projectCredentials, targets, customFields, embeddedContentSave)
                                .also { check(it.size == targets.distinctBy(StorageTarget::stableKey).size) { "Incomplete local project save" } }
                        }
                    } else saveProjectCredentials(originalIds, commonEntry, projectCredentials, targets, customFields, embeddedContentSave)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    Log.e("PasswordViewModel", "Project credential save failed; local transaction rolled back")
                    emptyList()
                } finally {
                    projectCredentialSaveMutex.unlock()
                }
                onComplete(result.firstOrNull())
                onCompleteWithIds(result.firstOrNull(), result)
                return@launch
            }
            val requestedTargetKeys = targets.distinctBy(StorageTarget::stableKey)
                .map(StorageTarget::stableKey)
            val saveResult = try {
                withContext(Dispatchers.IO) {
                    val save: suspend () -> PasswordSaveAcrossTargetsResult = save@ {
                        val distinctTargets = targets.distinctBy(StorageTarget::stableKey)
                        if (distinctTargets.isEmpty()) {
                            Log.w("PasswordViewModel", "savePasswordsAcrossTargets blocked because target list is empty")
                            return@save PasswordSaveAcrossTargetsResult(null, emptyList())
                        }
                        if (!canWriteKeePassTargets(distinctTargets)) {
                            Log.w(
                                "PasswordViewModel",
                                "savePasswordsAcrossTargets blocked because a KeePass target is unavailable targets=$requestedTargetKeys"
                            )
                            return@save PasswordSaveAcrossTargetsResult(null, emptyList())
                        }

                        originalIds.mapNotNull { getRawPasswordEntryById(it) }.forEach { source ->
                            distinctTargets.forEach { target ->
                                requirePasswordSaveTarget(source, target)
                            }
                        }
                        val currentEntry = originalIds.firstOrNull()?.let { getRawPasswordEntryById(it) }
                        val replicaGroupId = currentEntry?.replicaGroupId
                            ?.takeIf { it.isNotBlank() }
                            ?: commonEntry.replicaGroupId?.takeIf { it.isNotBlank() }
                            ?: UUID.randomUUID().toString()
                        val selectedTargetKeys = distinctTargets
                            .map(StorageTarget::stableKey)
                            .toSet()
                        // A new UUID has no previous destinations to match or retire.
                        val freshReplica = originalIds.isEmpty() && commonEntry.replicaGroupId.isNullOrBlank()
                        val allEntries = if (freshReplica) emptyList() else repository.getActiveSaveCandidates(originalIds, replicaGroupId)
                        val originalEntries = originalIds.mapNotNull { id ->
                            allEntries.firstOrNull { it.id == id }
                        }
                        val existingReplicasByKey = allEntries
                            .filter {
                                it.replicaGroupId == replicaGroupId &&
                                    !it.isDeleted &&
                                    !it.isArchived
                            }
                            .groupBy { it.toStorageTarget().stableKey }
                        val currentEntryTarget = currentEntry?.toStorageTarget()
                        val currentTarget = currentEntryTarget
                            ?.takeIf { it.stableKey in selectedTargetKeys }
                            ?: distinctTargets.first()
                        val currentTargetOriginalIds = originalEntries
                            .filter {
                                it.toStorageTarget().stableKey == currentTarget.stableKey
                            }
                            .map { it.id }
                            .ifEmpty {
                                existingReplicasByKey[currentTarget.stableKey]
                                    .orEmpty()
                                    .sortedBy { it.id }
                                    .map { it.id }
                            }
                            .ifEmpty {
                                if (currentEntryTarget?.stableKey in selectedTargetKeys && currentEntry != null) {
                                    listOf(currentEntry.id)
                                } else {
                                    emptyList()
                                }
                            }

                        val onlyLocalFolders = distinctTargets.all { it is StorageTarget.MonicaLocal }
                        val updatedCurrentEntry = currentTarget.applyToPasswordEntry(
                            commonEntry,
                            replicaGroupId = replicaGroupId
                        ).let { entry ->
                            // A replica set can contain several distinct local projects.
                            val existing = currentEntry?.takeIf { it.isLocalOnlyEntry() && it.id in currentTargetOriginalIds }
                            if (onlyLocalFolders && existing != null)
                                entry.copy(passwordGroupId = existing.explicitPasswordGroupId() ?: entry.passwordGroupId)
                            else entry
                        }
                        val initialId = saveGroupedPasswordsInternal(
                            originalIds = currentTargetOriginalIds.ifEmpty { originalIds },
                            requestedEntry = updatedCurrentEntry,
                            passwords = passwords,
                            requestedCustomFields = customFields,
                            skipCategoryBinding = true,
                            embeddedContentSave = embeddedContentSave,
                            expectedLocalGeneration = expectedLocalGeneration
                        )

                        if (initialId == null) {
                            Log.e(
                                "PasswordViewModel",
                                "savePasswordsAcrossTargets failed current target=${currentTarget.stableKey} originalIds=$originalIds targets=$requestedTargetKeys"
                            )
                            return@save PasswordSaveAcrossTargetsResult(null, emptyList())
                        }
                        val savedTargetFirstIds = mutableListOf(initialId)

                        distinctTargets
                            .filter { target ->
                                target.stableKey != currentTarget.stableKey &&
                                    target.stableKey in selectedTargetKeys
                            }
                            .forEach { target ->
                                val existingTargetIds = existingReplicasByKey[target.stableKey]
                                    .orEmpty()
                                    .sortedBy { it.id }
                                    .map { it.id }
                                val replicaEntry = target.applyToPasswordEntry(
                                    commonEntry,
                                    replicaGroupId = replicaGroupId
                                ).let { entry ->
                                    if (onlyLocalFolders) entry.copy(passwordGroupId = existingReplicasByKey[target.stableKey]
                                        ?.firstOrNull()?.explicitPasswordGroupId() ?: UUID.randomUUID().toString())
                                    else entry
                                }
                                val createdId = saveGroupedPasswordsInternal(
                                    originalIds = existingTargetIds,
                                    requestedEntry = replicaEntry,
                                    passwords = passwords,
                                    requestedCustomFields = customFields,
                                    skipCategoryBinding = true,
                                    embeddedContentSave = embeddedContentSave,
                                    expectedLocalGeneration = expectedLocalGeneration
                                )
                                if (createdId == null) {
                                    Log.e(
                                        "PasswordViewModel",
                                        "savePasswordsAcrossTargets skipped failed target=${target.stableKey}"
                                    )
                                } else {
                                    savedTargetFirstIds += createdId
                                }
                            }

                        val activeReplicas = if (freshReplica) emptyList() else repository.getActiveSaveCandidates(emptyList(), replicaGroupId)
                            .filter {
                                it.replicaGroupId == replicaGroupId &&
                                    !it.isDeleted &&
                                    !it.isArchived
                            }
                        val staleReplicas = activeReplicas.filter {
                            it.toStorageTarget().stableKey !in selectedTargetKeys
                        }
                        if (staleReplicas.isNotEmpty()) {
                            if (distinctTargets.size == 1 && originalIds.isNotEmpty()) {
                                repository.deletePasswordEntries(staleReplicas)
                                Log.i(
                                    "PasswordViewModel",
                                    "Moved edited password entry by removing ${staleReplicas.size} old storage replicas: ids=${staleReplicas.map { it.id }}"
                                )
                            } else {
                                Log.w(
                                    "PasswordViewModel",
                                    "Preserving ${staleReplicas.size} existing password replicas not present in the edited target selection: ids=${staleReplicas.map { it.id }}"
                                )
                            }
                        }

                        PasswordSaveAcrossTargetsResult(
                            firstPasswordId = initialId,
                            savedPasswordIds = savedTargetFirstIds.distinct()
                        )
                    }
                    // Fresh local copies into multiple folders must not lose earlier destinations
                    // when a later field write fails. Existing cross-provider replicas stay separate.
                    if (originalIds.isEmpty() && commonEntry.replicaGroupId.isNullOrBlank() &&
                        targets.isNotEmpty() && targets.all { it is StorageTarget.MonicaLocal }) {
                        commitLocalPasswordSave(expectedGeneration = expectedLocalGeneration) {
                            save().also { result ->
                                check(result.firstPasswordId != null &&
                                    result.savedPasswordIds.size == targets.distinctBy(StorageTarget::stableKey).size) {
                                    "Incomplete local password create"
                                }
                            }
                        }
                    } else save()
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.e(
                    "PasswordViewModel",
                    "savePasswordsAcrossTargets crashed originalIds=$originalIds targets=$requestedTargetKeys error=${e::class.java.simpleName}: ${e.message}",
                    e
                )
                PasswordSaveAcrossTargetsResult(null, emptyList())
            }

            onComplete(saveResult.firstPasswordId)
            onCompleteWithIds(saveResult.firstPasswordId, saveResult.savedPasswordIds)
        }
    }

    fun saveCredentialsAcrossTargets(
        commonEntry: PasswordEntry,
        credentials: List<PasswordCredentialDraft>,
        targets: List<StorageTarget>,
        customFields: List<CustomFieldDraft> = emptyList(),
        embeddedContentSave: takagi.ru.monica.data.model.DeferredEmbeddedContentSave? = null,
        onComplete: (List<SavedPasswordCredential>) -> Unit = {}
    ) {
        val expectedLocalGeneration = SessionManager.lockGeneration.value
        viewModelScope.launch(bitwardenSaveContext()) {
            val distinctTargets = targets.distinctBy(StorageTarget::stableKey)
            val normalizedCredentials = credentials.map {
                it.copy(
                    username = it.username.trim(),
                    password = it.password.trim()
                )
            }
            val result = try {
                withContext(Dispatchers.IO) {
                    if (distinctTargets.isEmpty() || normalizedCredentials.isEmpty()) {
                        emptyList()
                    } else if (!canWriteKeePassTargets(distinctTargets)) {
                        Log.w(
                            "PasswordViewModel",
                            "saveCredentialsAcrossTargets blocked because a KeePass target is unavailable"
                        )
                        emptyList()
                    } else {
                        saveIndependentCredentialsInternal(
                            commonEntry = commonEntry,
                            credentials = normalizedCredentials,
                            targets = distinctTargets,
                            customFields = customFields,
                            embeddedContentSave = embeddedContentSave,
                            expectedLocalGeneration = expectedLocalGeneration
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(
                    "PasswordViewModel",
                    "saveCredentialsAcrossTargets crashed credentials=${normalizedCredentials.size} targets=${distinctTargets.map(StorageTarget::stableKey)}",
                    e
                )
                emptyList()
            }
            onComplete(result)
        }
    }

    private suspend fun saveIndependentCredentialsInternal(
        commonEntry: PasswordEntry,
        credentials: List<PasswordCredentialDraft>,
        targets: List<StorageTarget>,
        customFields: List<CustomFieldDraft>,
        embeddedContentSave: takagi.ru.monica.data.model.DeferredEmbeddedContentSave? = null,
        expectedLocalGeneration: Long = SessionManager.lockGeneration.value
    ): List<SavedPasswordCredential> {
        return if (targets.all { it is StorageTarget.MonicaLocal }) {
            commitLocalPasswordSave(expectedGeneration = expectedLocalGeneration) {
                saveIndependentCredentialContents(commonEntry, credentials, targets, customFields, embeddedContentSave, expectedLocalGeneration)
            }
        } else saveIndependentCredentialContents(commonEntry, credentials, targets, customFields, embeddedContentSave, expectedLocalGeneration)
    }

    private suspend fun saveIndependentCredentialContents(
        commonEntry: PasswordEntry,
        credentials: List<PasswordCredentialDraft>,
        targets: List<StorageTarget>,
        customFields: List<CustomFieldDraft>,
        embeddedContentSave: takagi.ru.monica.data.model.DeferredEmbeddedContentSave? = null,
        expectedLocalGeneration: Long = SessionManager.lockGeneration.value
    ): List<SavedPasswordCredential> {
        val templates = buildIndependentPasswordCredentialTemplates(commonEntry, credentials)
        val savedCredentials = mutableListOf<SavedPasswordCredential>()
        val allCreatedIds = mutableListOf<Long>()

        try {
        templates.forEachIndexed { credentialIndex, credentialTemplate ->
            val replicaGroupId = requireNotNull(credentialTemplate.replicaGroupId)
            val savedIds = mutableListOf<Long>()
            val credentialCustomFields = mergePasswordCredentialCustomFields(
                commonFields = customFields,
                credentialFields = credentials[credentialIndex].customFields
            )
            targets.forEach { target ->
                val targetEntry = target.applyToPasswordEntry(
                    credentialTemplate,
                    replicaGroupId = replicaGroupId
                )
                val savedId = saveGroupedPasswordsInternal(
                    originalIds = emptyList(),
                    requestedEntry = targetEntry,
                    passwords = listOf(credentialTemplate.password),
                    requestedCustomFields = credentialCustomFields,
                    skipCategoryBinding = true,
                    embeddedContentSave = embeddedContentSave,
                    expectedLocalGeneration = expectedLocalGeneration
                )
                if (savedId == null) {
                    Log.e(
                        "PasswordViewModel",
                        "Independent credential save failed credential=$credentialIndex target=${target.stableKey}"
                    )
                    rollbackIndependentCredentialCreates(allCreatedIds)
                    return emptyList()
                }
                savedIds += savedId
                allCreatedIds += savedId
            }
            savedCredentials += SavedPasswordCredential(
                credentialIndex = credentialIndex,
                firstPasswordId = savedIds.first(),
                savedPasswordIds = savedIds.distinct(),
                replicaGroupId = replicaGroupId
            )
        }

        return savedCredentials
        } catch (e: Exception) {
            rollbackIndependentCredentialCreates(allCreatedIds)
            throw e
        }
    }

    private suspend fun rollbackIndependentCredentialCreates(createdIds: List<Long>) {
        withContext(NonCancellable) {
            createdIds.asReversed().forEach { createdId ->
                runCatching { rollbackPasswordTransferTargetAwait(createdId) }
                    .onFailure { rollbackError ->
                        Log.e(
                            "PasswordViewModel",
                            "Independent credential rollback failed entryId=$createdId",
                            rollbackError
                        )
                    }
            }
        }
    }

    private data class PasswordSaveAcrossTargetsResult(
        val firstPasswordId: Long?,
        val savedPasswordIds: List<Long>
    )

    private suspend fun canWriteKeePassTargets(targets: List<StorageTarget>): Boolean {
        val dao = localKeePassDatabaseDao ?: return true
        return targets.all { target ->
            val keepassTarget = target as? StorageTarget.KeePass ?: return@all true
            val database = dao.getDatabaseById(keepassTarget.databaseId) ?: return@all false
            val availability = if (targets.size == 1 && monicaKeePassStore != null) {
                database.passwordWriteAvailability()
            } else database.writeOperationAvailability()
            database.canWriteExternally() && availability.canOperate
        }
    }

    private suspend fun canWriteKeePassDatabase(databaseId: Long): Boolean {
        val dao = localKeePassDatabaseDao ?: return true
        val database = dao.getDatabaseById(databaseId) ?: return false
        return database.canWriteExternally() && database.writeOperationAvailability().canOperate
    }

    private fun takagi.ru.monica.data.LocalKeePassDatabase.canWriteExternally(): Boolean {
        if (resolvedActiveStorageLocation() == KeePassStorageLocation.INTERNAL) return true
        val resolver = appContext?.contentResolver ?: return false
        return resolver.keePassUriPermissionState(Uri.parse(resolvedActiveFilePath())) == KeePassUriPermissionState.READ_WRITE
    }

    private val projectCredentialSaveMutex = kotlinx.coroutines.sync.Mutex()

    /** Uses real encrypted password rows, sharing only an explicit project identity. */
    private suspend fun saveProjectCredentials(
        originalIds: List<Long>, commonEntry: PasswordEntry,
        groups: List<takagi.ru.monica.data.model.ProjectCredentialGroup.Group>, targets: List<StorageTarget>,
        commonFields: List<CustomFieldDraft>, embeddedContentSave: takagi.ru.monica.data.model.DeferredEmbeddedContentSave?
    ): List<Long> = withContext(Dispatchers.IO) {
        val created = mutableListOf<Long>()
        val changed = mutableListOf<Pair<PasswordEntry, List<CustomFieldDraft>>>()
        var destinationsCommitted = false
        var nativeBatchCommitted = false
        val nativeRemoved = mutableSetOf<Long>()
        try {
            val rows = takagi.ru.monica.data.model.ProjectCredentialGroup.rows(groups)
            val destinations = targets.distinctBy(StorageTarget::stableKey)
            check(destinations.isNotEmpty() && canWriteKeePassTargets(destinations))
            val original = originalIds.map { requireNotNull(getRawPasswordEntryById(it)) }
            check(original.none { it.isDeleted || it.hasOwnershipConflict() })
            original.forEach { source -> destinations.forEach { target ->
                requirePasswordSaveTarget(source, target)
            } }
            val existingProject = original.firstOrNull()?.explicitPasswordGroupId() ?: commonEntry.explicitPasswordGroupId()
            val projectId = existingProject ?: UUID.randomUUID().toString()
            val replicaId = original.firstOrNull()?.replicaGroupId ?: projectId
            // A new project has no previous members or attachments to reconcile.
            val all = if (originalIds.isEmpty() && existingProject == null) emptyList()
            else repository.getAllPasswordEntries().first().filter {
                !it.isDeleted && !it.isArchived && (it.explicitPasswordGroupId() == projectId ||
                    it.replicaGroupId == replicaId || it.id in originalIds)
            }
            val fieldsById = all.associate { entry -> entry.id to getCustomFieldsByEntryIdSync(entry.id).map(CustomFieldDraft::fromCustomField) }
            // Reject future metadata before making any write.
            all.forEach { entry ->
                val fields = fieldsById[entry.id].orEmpty()
                check(fields.none { it.title == takagi.ru.monica.data.model.ProjectCredentialGroup.FIELD } ||
                    takagi.ru.monica.data.model.ProjectCredentialGroup.read(fields) != null)
            }
            // Every synced member must retain its API type even when downloaded before the owner.
            fun memberFields(index: Int, id: Long?): List<CustomFieldDraft> {
                if (index == 0) return commonFields
                val fields = fieldsById[id].orEmpty()
                if (!commonEntry.isApiKeyEntry()) return fields
                return fields.filterNot { takagi.ru.monica.data.model.ApiKeyEntryFields.owns(it.title) } +
                    commonFields.filter { takagi.ru.monica.data.model.ApiKeyEntryFields.owns(it.title) }
            }
            val saved = mutableSetOf<Long>()
            val owners = mutableListOf<Long>()
            val assignedProjects = mutableMapOf<String, MutableSet<String>>()
            // Validate every direct MDBX editor batch before any destination can write.
            destinations.filterIsInstance<StorageTarget.Mdbx>().forEach { target ->
                val scopeRows = all.filter { it.toStorageTarget().storageScopeKey() == target.storageScopeKey() }
                val exactRows = scopeRows.filter { it.toStorageTarget().stableKey == target.stableKey }
                val targetRows = exactRows.ifEmpty {
                    if (destinations.count { it.storageScopeKey() == target.storageScopeKey() } == 1) scopeRows else emptyList()
                }
                val originals = rows.map { row -> targetRows.firstOrNull { it.id == row.password.originalEntryId }
                    ?: targetRows.singleOrNull {
                        takagi.ru.monica.data.model.ProjectCredentialGroup.read(fieldsById[it.id].orEmpty())?.passwordId == row.password.id
                    }
                }
                val removed = targetRows.filter { it.id in originalIds && it.id !in originals.mapNotNull { old -> old?.id } }
                requireNativeMdbxEditorWriteWithinLimit(rows.size, removed.size)
            }
            for (target in destinations) {
                val scopeRows = all.filter { it.toStorageTarget().storageScopeKey() == target.storageScopeKey() && it.id !in saved }
                val exactRows = scopeRows.filter { it.toStorageTarget().stableKey == target.stableKey }
                val targetRows = exactRows.ifEmpty {
                    if (destinations.count { it.storageScopeKey() == target.storageScopeKey() } == 1) scopeRows else emptyList()
                }
                // Copies into two folders in the same database are separate projects. Reusing
                // one row twice both loses the first folder and duplicates credential metadata.
                val usedProjects = assignedProjects.getOrPut(target.storageScopeKey()) { mutableSetOf() }
                val preferredProject = targetRows.firstOrNull()?.explicitPasswordGroupId() ?: projectId
                val targetProjectId = if (preferredProject in usedProjects) UUID.randomUUID().toString() else preferredProject
                usedProjects += targetProjectId
                if (target is StorageTarget.Mdbx) {
                    val editor = requireNotNull(mdbxPasswordEditor)
                    val originals = rows.map { row -> targetRows.firstOrNull { it.id == row.password.originalEntryId }
                        ?: targetRows.singleOrNull {
                            takagi.ru.monica.data.model.ProjectCredentialGroup.read(fieldsById[it.id].orEmpty())?.passwordId == row.password.id
                        }
                    }
                    val finalFields = rows.mapIndexed { index, row ->
                        takagi.ru.monica.data.model.ProjectCredentialGroup.put(
                            memberFields(index, originals[index]?.id ?: row.password.originalEntryId),
                            row.metadata.forProject(targetProjectId))
                    }
                    val batch = rows.mapIndexed { index, row ->
                        val existing = originals[index]
                        val entry = target.applyToPasswordEntry(commonEntry.copy(id = existing?.id ?: 0L,
                            passwordGroupId = targetProjectId, username = row.username, password = row.password.value,
                            authenticatorKey = row.otp, createdAt = existing?.createdAt ?: Date()),
                            replicaGroupId = existing?.replicaGroupId)
                        entry to if (index == 0 && embeddedContentSave != null)
                            embeddedContentSave.initialFields(finalFields[index], fieldsById[existing?.id].orEmpty()) else finalFields[index]
                    }
                    val removed = targetRows.filter { it.id in originalIds && it.id !in originals.mapNotNull { old -> old?.id } }.map { it.id }
                    requireNativeMdbxEditorWriteWithinLimit(rows.size, removed.size)
                    val committed = if (destinations.size == 1) editor.saveLocally(target.databaseId, batch, removed)
                        else editor.save(target.databaseId, batch, removed)
                    nativeBatchCommitted = true
                    nativeRemoved += removed
                    committed.forEachIndexed { index, entry ->
                        saved += entry.id
                        if (originals[index] == null) created += entry.id
                    }
                    val owner = committed.first()
                    embeddedContentSave?.record(owner.id, finalFields.first(), owner.boundNoteId)
                    owners += owner.id
                    continue
                }
                val nativeTarget = target as? StorageTarget.KeePass
                if (nativeTarget != null && monicaKeePassStore != null &&
                    (targetRows.any { takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(it.id) } ||
                        synchronized(nativeKeePassReaders) { nativeTarget.databaseId in nativeKeePassReaders })) {
                    check(targetRows.all { takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(it.id) })
                    val originals = rows.map { row -> targetRows.firstOrNull { it.id == row.password.originalEntryId }
                        ?: targetRows.singleOrNull {
                            takagi.ru.monica.data.model.ProjectCredentialGroup.read(fieldsById[it.id].orEmpty())?.passwordId == row.password.id
                        }
                    }
                    val finalFields = rows.mapIndexed { index, row ->
                        val existing = originals[index]
                        if (existing != null) {
                            val metadata = takagi.ru.monica.data.model.ProjectCredentialGroup.read(fieldsById[existing.id].orEmpty())
                            check(row.password.metadata == null || (metadata?.passwordId == row.password.id && metadata.groupId == row.metadata.groupId))
                            val secret = inspectSecretState(existing)
                            check(secret is SecretValueState.Available || secret == SecretValueState.Empty)
                        }
                        takagi.ru.monica.data.model.ProjectCredentialGroup.put(
                            memberFields(index, existing?.id ?: row.password.originalEntryId),
                            row.metadata.forProject(targetProjectId))
                    }
                    val batch = rows.mapIndexed { index, row ->
                        val existing = originals[index]
                        val entry = target.applyToPasswordEntry(commonEntry.copy(
                            id = existing?.id ?: 0L, keepassEntryUuid = existing?.keepassEntryUuid,
                            keepassGroupUuid = existing?.keepassGroupUuid?.takeIf { existing.keepassGroupPath == nativeTarget.groupPath },
                            passwordGroupId = targetProjectId, username = row.username, password = row.password.value,
                            authenticatorKey = row.otp, createdAt = existing?.createdAt ?: Date()), replicaGroupId = replicaId)
                        entry to if (index == 0 && embeddedContentSave != null)
                            embeddedContentSave.initialFields(finalFields[index], fieldsById[existing?.id].orEmpty()) else finalFields[index]
                    }
                    // One file revision for every account, with its own fields even for new id=0 rows.
                    val committed = requireNotNull(monicaKeePassStore).saveCredentialRows(nativeTarget.databaseId, batch)
                    nativeBatchCommitted = true
                    committed.forEachIndexed { index, entry ->
                        saved += entry.id
                        if (originals[index] == null) {
                            created += entry.id
                            rows[index].password.originalEntryId?.let { sourceId -> all.firstOrNull { it.id == sourceId }?.let { source ->
                                copyProjectCredentialAttachments(source, entry)
                            } }
                        }
                    }
                    val owner = committed.first()
                    embeddedContentSave?.record(owner.id, finalFields.first(), owner.boundNoteId)
                    val previousOwner = original.minWithOrNull(compareBy<PasswordEntry> {
                        if (takagi.ru.monica.data.model.ProjectCredentialGroup.read(fieldsById[it.id].orEmpty())?.primary != false) 0 else 1
                    }.thenBy { takagi.ru.monica.data.model.ProjectCredentialGroup.read(fieldsById[it.id].orEmpty())?.passwordOrder ?: 0 }.thenBy { it.id })
                    if (previousOwner != null && previousOwner.id != owner.id &&
                        previousOwner.id !in rows.mapNotNull { it.password.originalEntryId }) {
                        copyProjectCredentialAttachments(previousOwner, owner)
                    }
                    owners += owner.id
                    continue
                }
                for ((index, row) in rows.withIndex()) {
                    val existing = targetRows.firstOrNull { it.id == row.password.originalEntryId }
                        ?: targetRows.singleOrNull {
                            takagi.ru.monica.data.model.ProjectCredentialGroup.read(fieldsById[it.id].orEmpty())?.passwordId == row.password.id
                        }
                    val rowFields = takagi.ru.monica.data.model.ProjectCredentialGroup.put(
                        memberFields(index, existing?.id ?: row.password.originalEntryId), row.metadata.forProject(targetProjectId))
                    val entry = target.applyToPasswordEntry(commonEntry.copy(
                        passwordGroupId = targetProjectId, username = row.username, password = row.password.value,
                        authenticatorKey = row.otp,
                    ), replicaGroupId = replicaId)
                    if (existing != null) {
                        val currentMetadata = takagi.ru.monica.data.model.ProjectCredentialGroup.read(fieldsById[existing.id].orEmpty())
                        check(row.password.metadata == null || (currentMetadata?.passwordId == row.password.id && currentMetadata.groupId == row.metadata.groupId))
                        val secret = inspectSecretState(existing)
                        check(secret is SecretValueState.Available || secret == SecretValueState.Empty)
                        changed += existing.copy(password = secret.plainValueOrEmpty()) to fieldsById[existing.id].orEmpty()
                    }
                    val deferred = if (index == 0) embeddedContentSave else null
                    val id = if (existing != null) {
                        saveGroupedPasswordsInternal(
                            originalIds = listOf(existing.id), requestedEntry = entry,
                            passwords = listOf(row.password.value), requestedCustomFields = rowFields,
                            skipCategoryBinding = true, embeddedContentSave = deferred
                        ) ?: error("Credential row save failed")
                    } else {
                        val initialFields = deferred?.initialFields(rowFields, emptyList()) ?: rowFields
                        val newId = createPasswordEntryInternal(entry.copy(id = 0,
                            replicaGroupId = entry.replicaGroupId.takeIf { entry.mdbxDatabaseId == null }),
                            skipCategoryBinding = true, customFieldsOverride = initialFields)
                            ?: error("Credential row create failed")
                        // Track immediately, including failures while publishing fields or copying assets.
                        created += newId
                        saveCustomFieldsForEntry(newId, initialFields)
                        deferred?.record(newId, rowFields, entry.boundNoteId)
                        row.password.originalEntryId?.let { sourceId ->
                            all.firstOrNull { it.id == sourceId }?.let { source ->
                                copyProjectCredentialAttachments(source, requireNotNull(repository.getPasswordEntryById(newId)))
                            }
                        }
                        newId
                    }
                    saved += id
                    if (index == 0) {
                        val previousOwner = all.filter { it.id in originalIds }.minWithOrNull(
                            compareBy<PasswordEntry> {
                                val meta = takagi.ru.monica.data.model.ProjectCredentialGroup.read(fieldsById[it.id].orEmpty())
                                if (meta?.primary != false) 0 else 1
                            }.thenBy { takagi.ru.monica.data.model.ProjectCredentialGroup.read(fieldsById[it.id].orEmpty())?.passwordOrder ?: 0 }.thenBy { it.id })
                        // Removing the first password must not orphan the project's shared files.
                        if (previousOwner != null && previousOwner.id != id &&
                            previousOwner.id != row.password.originalEntryId && previousOwner.id !in rows.mapNotNull { it.password.originalEntryId }) {
                            copyProjectCredentialAttachments(previousOwner, requireNotNull(repository.getPasswordEntryById(id)))
                        }
                        owners += id
                    }
                }
            }
            // Only remove explicitly deleted rows after every destination has accepted every row.
            val selected = destinations.map { it.stableKey }.toSet()
            val removed = all.filter { it.id in originalIds && it.id !in saved && it.id !in nativeRemoved &&
                (destinations.size == 1 || it.toStorageTarget().stableKey in selected) }
            destinationsCommitted = true
            if (removed.isNotEmpty()) check(deletePasswordEntriesBatch(removed) == removed.size) {
                "Some removed credentials are still retained; reload before retrying"
            }
            owners
        } catch (error: Exception) {
            if (!destinationsCommitted && !nativeBatchCommitted) withContext(NonCancellable) {
                changed.asReversed().forEach { (entry, fields) ->
                    runCatching {
                        check(updatePasswordEntryInternal(entry, customFieldsOverride = fields, skipCategoryBinding = true))
                        saveCustomFieldsForEntry(entry.id, fields)
                    }.onFailure { Log.e("PasswordViewModel", "Credential rollback needs retry; original rows retained") }
                }
                rollbackIndependentCredentialCreates(created)
            }
            if (error is CancellationException) throw error
            Log.e("PasswordViewModel", "Project credential save incomplete; committed destinations retained=$destinationsCommitted")
            emptyList()
        }
    }

    private suspend fun copyProjectCredentialAttachments(source: PasswordEntry, target: PasswordEntry) {
        val context = appContext ?: return
        val facade = AttachmentContainer.facade(context)
        val count = facade.listByPassword(source.id).size
        if (count == 0) return
        val db = takagi.ru.monica.data.PasswordDatabase.getDatabase(context)
        fun keepassContext(entry: PasswordEntry) = entry.keepassDatabaseId?.let { databaseId ->
            entry.keepassEntryUuid?.let { uuid -> takagi.ru.monica.attachments.facade.AttachmentFacade.KeePassContext(databaseId, uuid) }
        }
        suspend fun bitwardenContext(entry: PasswordEntry) = entry.bitwardenVaultId?.let { vaultId ->
            db.bitwardenVaultDao().getVaultById(vaultId)?.let { vault -> getAttachmentBitwardenContext(vault, entry.bitwardenCipherId) }
        }
        val sourceBw = bitwardenContext(source)
        val copied = when {
            target.keepassDatabaseId != null -> facade.copyAttachmentsToKeePassEntry(source.id, target.id,
                target.keepassDatabaseId, requireNotNull(target.keepassEntryUuid), source.keepassDatabaseId,
                source.keepassEntryUuid, sourceBw)
            target.bitwardenVaultId != null -> facade.copyAttachmentsToBitwardenEntry(source.id, target.id,
                requireNotNull(bitwardenContext(target)), sourceBw, keepassContext(source))
            else -> facade.cloneAttachmentsToNewOwner(
                takagi.ru.monica.attachments.model.AttachmentOwner.password(source.id),
                takagi.ru.monica.attachments.model.AttachmentOwner.password(target.id), sourceBw, keepassContext(source))
        }
        check(copied == count) { "All credential attachments must be copied before deleting the source" }
    }

    private suspend fun <T> commitLocalPasswordSave(
        expectedGeneration: Long = SessionManager.lockGeneration.value,
        save: suspend () -> T
    ): T {
        val generation = expectedGeneration
        val wasUnlocked = SessionManager.isUnlocked.value
        fun verifySession() {
            check(SessionManager.lockGeneration.value == generation &&
                (!wasUnlocked || SessionManager.isUnlocked.value)) { "Local password save session changed" }
        }
        return repository.commitLocalPasswordSave {
            currentCoroutineContext().ensureActive()
            verifySession()
            val result = save()
            currentCoroutineContext().ensureActive()
            verifySession()
            result
        }
    }

    private suspend fun saveGroupedPasswordsInternal(
        originalIds: List<Long>,
        requestedEntry: PasswordEntry,
        passwords: List<String>,
        requestedCustomFields: List<CustomFieldDraft> = emptyList(),
        skipCategoryBinding: Boolean,
        embeddedContentSave: takagi.ru.monica.data.model.DeferredEmbeddedContentSave? = null,
        expectedLocalGeneration: Long = SessionManager.lockGeneration.value
    ): Long? {
        val localEntry = requestedEntry.takeIf { it.isLocalOnlyEntry() && it.bitwardenVaultId == null }?.let {
            if (skipCategoryBinding) it else applyCategoryBinding(it).takeIf { bound -> bound.isLocalOnlyEntry() }
        }
        if (localEntry != null && originalIds.all { repository.getPasswordEntryById(it)?.isLocalOnlyEntry() == true }) {
            return commitLocalPasswordSave(expectedGeneration = expectedLocalGeneration) {
                // Recheck ownership within the transaction; do not enclose native/provider writes.
                check(originalIds.all { repository.getPasswordEntryById(it)?.isLocalOnlyEntry() == true })
                requireNotNull(saveGroupedPasswordContents(originalIds, localEntry, passwords,
                    requestedCustomFields, skipCategoryBinding = true, embeddedContentSave = embeddedContentSave)) {
                    "Incomplete local password save"
                }
            }
        }
        val vaultId = requestedEntry.bitwardenVaultId
        if (originalIds.isNotEmpty() && vaultId != null && requestedEntry.keepassDatabaseId == null &&
            requestedEntry.mdbxDatabaseId == null && originalIds.all {
                repository.getPasswordEntryById(it)?.let { source ->
                    source.keepassDatabaseId == null && source.mdbxDatabaseId == null && source.bitwardenVaultId == null
                } == true
            }) {
            val transferEntry = if (skipCategoryBinding) requestedEntry else applyCategoryBinding(requestedEntry)
            check(transferEntry.bitwardenVaultId == vaultId && transferEntry.keepassDatabaseId == null &&
                transferEntry.mdbxDatabaseId == null) { "Transfer destination changed" }
            return commitLocalPasswordSave(expectedGeneration = expectedLocalGeneration) {
                requireNotNull(bitwardenPasswordHistoryStore).commitLocalCreate(vaultId) {
                    check(originalIds.all {
                        repository.getPasswordEntryById(it)?.let { source ->
                            source.keepassDatabaseId == null && source.mdbxDatabaseId == null && source.bitwardenVaultId == null
                        } == true
                    }) { "Transfer source ownership changed" }
                    requireNotNull(saveGroupedPasswordContents(originalIds, transferEntry, passwords,
                        requestedCustomFields, skipCategoryBinding = true, embeddedContentSave = embeddedContentSave)) {
                        "Incomplete local Bitwarden transfer"
                    }
                }
            }
        }
        if (originalIds.isEmpty() && vaultId != null && requestedEntry.keepassDatabaseId == null &&
            requestedEntry.mdbxDatabaseId == null) {
            // A failed field save used to lose the inserted ID before the caller could
            // track it for rollback. Sync could also observe that incomplete row.
            check(requestedEntry.id == 0L && requestedEntry.bitwardenCipherId.isNullOrEmpty()) {
                "Pending create must not reference an existing Bitwarden item"
            }
            val saved = requireNotNull(bitwardenPasswordHistoryStore).commitPendingLoginCreate(vaultId, expectedLocalGeneration) {
                requireNotNull(saveGroupedPasswordContents(originalIds, requestedEntry, passwords,
                    requestedCustomFields, skipCategoryBinding, embeddedContentSave, pendingBitwardenCreate = true)) {
                    "Incomplete Bitwarden local create"
                }
            }
            bitwardenRepository?.requestLocalMutationSync(vaultId)
            return saved
        }
        return saveGroupedPasswordContents(originalIds, requestedEntry, passwords,
            requestedCustomFields, skipCategoryBinding, embeddedContentSave)
    }

    private suspend fun saveGroupedPasswordContents(
        originalIds: List<Long>,
        requestedEntry: PasswordEntry,
        passwords: List<String>,
        requestedCustomFields: List<CustomFieldDraft>,
        skipCategoryBinding: Boolean,
        embeddedContentSave: takagi.ru.monica.data.model.DeferredEmbeddedContentSave?,
        pendingBitwardenCreate: Boolean = false,
    ): Long? {
        requestedEntry.mdbxDatabaseId?.let { databaseId ->
            val editor = requireNotNull(mdbxPasswordEditor)
            val source = originalIds.firstOrNull()?.let { requireNotNull(editor.entry(it)) }
            val previous = source?.let { editor.fields(it.id)?.map(CustomFieldDraft::fromCustomField) }.orEmpty()
            val finalFields = embeddedContentSave?.initialFields(requestedCustomFields, previous) ?: requestedCustomFields
            val values = passwords.ifEmpty { listOf("") }
            val groupId = source?.passwordGroupId ?: requestedEntry.passwordGroupId ?: if (values.size > 1) UUID.randomUUID().toString() else null
            val rows = values.mapIndexed { index, value ->
                val original = originalIds.getOrNull(index)?.let { requireNotNull(editor.entry(it)) }
                requestedEntry.copy(id = original?.id ?: 0L, password = value,
                    replicaGroupId = original?.replicaGroupId, passwordGroupId = groupId,
                    createdAt = original?.createdAt ?: Date()) to
                    if (index == 0) finalFields else original?.let { editor.fields(it.id)?.map(CustomFieldDraft::fromCustomField) }.orEmpty()
            }
            val committed = editor.saveLocally(databaseId, rows, originalIds.drop(values.size))
            committed.firstOrNull()?.let { embeddedContentSave?.record(it.id, requestedCustomFields, requestedEntry.boundNoteId) }
            return committed.firstOrNull()?.id
        }
        val nativeDatabaseId = requestedEntry.keepassDatabaseId
        val originalsAreNative = originalIds.isNotEmpty() && originalIds.all { takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(it) }
        val nativeCreation = originalIds.isEmpty() && synchronized(nativeKeePassReaders) { nativeDatabaseId in nativeKeePassReaders }
        if (nativeDatabaseId != null && monicaKeePassStore != null && (originalsAreNative || nativeCreation)) {
            return runCatching {
                val source = originalIds.firstOrNull()?.let { requireNotNull(requireNotNull(monicaKeePassStore).get(it)) }
                val previous = source?.let { requireNotNull(monicaKeePassStore).fields(it.id).map(CustomFieldDraft::fromCustomField) }.orEmpty()
                val finalFields = embeddedContentSave?.initialFields(requestedCustomFields, previous) ?: requestedCustomFields
                val values = passwords.ifEmpty { listOf("") }
                val groupId = source?.passwordGroupId ?: requestedEntry.passwordGroupId ?: if (values.size > 1) UUID.randomUUID().toString() else null
                val rows = values.mapIndexed { index, value ->
                    val original = originalIds.getOrNull(index)?.let { requireNotNull(requireNotNull(monicaKeePassStore).get(it)) }
                    requestedEntry.copy(id = original?.id ?: 0L, password = value,
                        keepassEntryUuid = original?.keepassEntryUuid,
                        keepassGroupUuid = original?.keepassGroupUuid?.takeIf { original.keepassGroupPath == requestedEntry.keepassGroupPath },
                        passwordGroupId = groupId,
                        createdAt = original?.createdAt ?: Date())
                }
                val saved = requireNotNull(monicaKeePassStore).save(nativeDatabaseId, rows,
                    mapOf((rows.firstOrNull()?.id ?: 0L) to finalFields), originalIds.drop(values.size))
                saved.firstOrNull()?.also { embeddedContentSave?.record(it.id, requestedCustomFields, requestedEntry.boundNoteId) }?.id
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                Log.w("PasswordViewModel", "KeePass original-vault form save failed: ${error.javaClass.simpleName}")
                null
            }
        }
        val previousId = originalIds.firstOrNull()
        val previousFields = if (embeddedContentSave?.hasPending(requestedCustomFields) == true && previousId != null)
            getCustomFieldsByEntryIdSync(previousId).map { CustomFieldDraft(id = it.id, title = it.title, value = it.value, isProtected = it.isProtected) }
            else emptyList()
        val customFields = embeddedContentSave?.initialFields(requestedCustomFields, previousFields) ?: requestedCustomFields
        val commonEntry = if (embeddedContentSave?.replacesNote(requestedCustomFields) == true)
            requestedEntry.copy(boundNoteId = previousId?.let { repository.getPasswordEntryById(it)?.boundNoteId }) else requestedEntry
        var firstId: Long? = null
        val normalizedPasswords = if (customFields.any { it.title == takagi.ru.monica.data.model.ProjectCredentialGroup.FIELD } || commonEntry.loginType.uppercase(java.util.Locale.ROOT) in
            takagi.ru.monica.data.model.TemplateCredentialDraft.types) passwords else passwords.map { it.trim() }
        val normalizedInput = normalizedPasswords.filter { it.isNotEmpty() }
        val preservedUnreadablePasswords = if (normalizedInput.isEmpty() && originalIds.isNotEmpty()) {
            originalIds.mapNotNull { id ->
                val existing = repository.getPasswordEntryById(id) ?: return@mapNotNull null
                if (shouldPreserveUnreadableBitwardenPassword(existing, "")) "" else null
            }
        } else {
            emptyList()
        }
        val hasPreservedUnreadablePassword = preservedUnreadablePasswords.isNotEmpty()

        val effectivePasswords = when {
            normalizedInput.isNotEmpty() -> normalizedInput
            commonEntry.loginType.equals("SSO", ignoreCase = true) -> listOf("")
            hasPreservedUnreadablePassword -> preservedUnreadablePasswords
            else -> listOf("")
        }

        val boundCommonEntry = if (skipCategoryBinding) {
            commonEntry
        } else {
            applyCategoryBinding(commonEntry)
        }

        val explicitGroupId = boundCommonEntry.explicitPasswordGroupId()
            ?: originalIds.firstOrNull()?.let { repository.getPasswordEntryById(it)?.explicitPasswordGroupId() }
            ?: UUID.randomUUID().toString()
        val groupedCommonEntry = boundCommonEntry.copy(passwordGroupId = explicitGroupId)
        val pendingMdbxCreates = mutableListOf<Pair<Int, PasswordEntry>>()
        effectivePasswords.forEachIndexed { index, password ->
            if (index < originalIds.size) {
                val id = originalIds[index]
                if (index == 0) firstId = id
                val draftEntry = groupedCommonEntry.copy(
                    id = id,
                    password = password
                )
                val existingEntry = repository.getPasswordEntryById(id)
                val updatedEntry = existingEntry?.copy(
                    title = draftEntry.title,
                    website = draftEntry.website,
                    username = draftEntry.username,
                    password = draftEntry.password,
                    notes = draftEntry.notes,
                    isFavorite = draftEntry.isFavorite,
                    appPackageName = draftEntry.appPackageName,
                    appName = draftEntry.appName,
                    email = draftEntry.email,
                    phone = draftEntry.phone,
                    addressLine = draftEntry.addressLine,
                    city = draftEntry.city,
                    state = draftEntry.state,
                    zipCode = draftEntry.zipCode,
                    country = draftEntry.country,
                    creditCardNumber = draftEntry.creditCardNumber,
                    creditCardHolder = draftEntry.creditCardHolder,
                    creditCardExpiry = draftEntry.creditCardExpiry,
                    creditCardCVV = draftEntry.creditCardCVV,
                    categoryId = draftEntry.categoryId,
                    boundNoteId = draftEntry.boundNoteId,
                    keepassDatabaseId = draftEntry.keepassDatabaseId,
                    keepassGroupPath = draftEntry.keepassGroupPath,
                    mdbxDatabaseId = draftEntry.mdbxDatabaseId,
                    mdbxFolderId = draftEntry.mdbxFolderId,
                    authenticatorKey = draftEntry.authenticatorKey,
                    passkeyBindings = draftEntry.passkeyBindings,
                    sshKeyData = draftEntry.sshKeyData,
                    loginType = draftEntry.loginType,
                    ssoProvider = draftEntry.ssoProvider,
                    ssoRefEntryId = draftEntry.ssoRefEntryId,
                    // MDBX membership is separate from each password's native object identity.
                    replicaGroupId = if (draftEntry.mdbxDatabaseId != null) {
                        existingEntry.replicaGroupId.takeIf { existingEntry.mdbxDatabaseId == draftEntry.mdbxDatabaseId }
                    } else draftEntry.replicaGroupId,
                    passwordGroupId = draftEntry.passwordGroupId,
                    bitwardenVaultId = draftEntry.bitwardenVaultId,
                    bitwardenFolderId = draftEntry.bitwardenFolderId,
                    customIconType = draftEntry.customIconType,
                    customIconValue = draftEntry.customIconValue,
                    customIconUpdatedAt = draftEntry.customIconUpdatedAt
                ) ?: draftEntry
                val entryCustomFields = if (index == 0) customFields else emptyList()
                val updated = updatePasswordEntryInternal(
                    entry = updatedEntry,
                    customFieldsOverride = entryCustomFields,
                    skipCategoryBinding = skipCategoryBinding
                )
                if (!updated) {
                    Log.e(
                        "PasswordViewModel",
                        "saveGroupedPasswords aborted due to password update failure entryId=$id target=${draftEntry.toStorageTarget().stableKey}"
                    )
                    return null
                }
            } else {
                val newEntry = groupedCommonEntry.copy(
                    id = 0,
                    replicaGroupId = groupedCommonEntry.replicaGroupId.takeIf { groupedCommonEntry.mdbxDatabaseId == null },
                    password = password
                )
                if (newEntry.isPureMdbxCreateTarget()) {
                    pendingMdbxCreates += index to newEntry
                } else {
                    val entryCustomFields = if (index == 0) customFields else emptyList()
                    val newId = createPasswordEntryInternal(
                        entry = newEntry,

                        skipCategoryBinding = skipCategoryBinding,
                        customFieldsOverride = entryCustomFields
                    )
                    if (newId == null) {
                        Log.e("PasswordViewModel", "saveGroupedPasswords aborted due to KeePass write failure")
                        if (groupedCommonEntry.isLocalOnlyEntry()) return null
                        return firstId ?: originalIds.firstOrNull()
                    }
                    if (index == 0) firstId = newId
                }
            }
        }

        if (pendingMdbxCreates.isNotEmpty()) {
            val createdIds = createMdbxPasswordEntriesBatch(pendingMdbxCreates.map { it.second })
            if (createdIds.size != pendingMdbxCreates.size) {
                Log.e("PasswordViewModel", "saveGroupedPasswords aborted due to MDBX batch insert mismatch")
                return firstId ?: originalIds.firstOrNull()
            }
            pendingMdbxCreates.forEachIndexed { createdIndex, (passwordIndex, _) ->
                if (passwordIndex == 0) firstId = createdIds[createdIndex]
            }
        }

        if (originalIds.size > effectivePasswords.size) {
            val toDelete = originalIds.subList(effectivePasswords.size, originalIds.size)
            val entriesToDelete = toDelete.mapNotNull { id -> repository.getPasswordEntryById(id) }
            if (entriesToDelete.isNotEmpty()) {
                deletePasswordEntriesBatch(entriesToDelete)
            }
        }

        firstId?.let { entryId ->
            if (pendingBitwardenCreate) {
                check(originalIds.isEmpty() && boundCommonEntry.bitwardenVaultId != null &&
                    boundCommonEntry.bitwardenCipherId.isNullOrEmpty())
                // No previous field/history exists on this new row. Keep the same shared
                // field encoding as the normal editor; the outer transaction owns all rows.
                val valid = customFields.filter { it.title.isNotBlank() && (!it.isPreset || it.value.isNotEmpty()) }
                val dao = takagi.ru.monica.data.PasswordDatabase.getDatabase(requireNotNull(appContext)).customFieldDao()
                dao.replaceFieldsForEntry(entryId, valid.mapIndexed { index, draft ->
                    draft.copy(value = securityManager.decryptDataIfMonicaCiphertext(draft.value)).toCustomField(entryId, index)
                })
            } else saveCustomFieldsForEntry(entryId, customFields)
            embeddedContentSave?.record(entryId, requestedCustomFields, requestedEntry.boundNoteId)
        }

        return firstId
    }

    private fun PasswordEntry.isPureMdbxCreateTarget(): Boolean =
        mdbxDatabaseId != null &&
            keepassDatabaseId == null &&
            bitwardenVaultId == null

    private suspend fun createMdbxPasswordEntriesBatch(entries: List<PasswordEntry>): List<Long> {
        if (entries.isEmpty()) return emptyList()
        val encryptedEntries = entries.map { entry ->
            val normalizedEntry = BitwardenMutationStateHelper.normalizePasswordInsert(entry)
            if (normalizedEntry.hasOwnershipConflict()) {
                Log.w("PasswordViewModel", "Blocked MDBX batch create because of ownership conflict")
                return emptyList()
            }
            normalizedEntry.copy(
                password = securityManager.encryptData(normalizedEntry.password),
                authenticatorKey = encodeAuthenticatorKeyForStorage(normalizedEntry.authenticatorKey),
                createdAt = Date(),
                updatedAt = Date()
            )
        }
        return repository.insertPasswordEntries(encryptedEntries)
    }

    /**
     * MDBX 批量复制（已加密密文直存，U6/KTD-5 在原生优先写入下的形态）。
     *
     * MDBX 行不经 Room 提交相位：副本没有编辑器基线，载荷又在原生提交时定型，所以
     * 源条目的自定义字段按位取自 [sourceEntries]、随草稿显式传入，由原生编辑器分批提交
     * 写出；Room 投影（含字段行）在提交后由原生状态重建。副本的 id 已归零，不能拿副本
     * 当源去读侧表。密码历史对 MDBX 是提示类结局，不随副本物化（进入复制汇总提示）。
     * 条目与返回的 id 按位对应，所在批次失败的位置为 0。
     *
     * 归属冲突（ownership conflict）不再静默整批失败为空列表：检测到冲突即抛出
     * [IllegalStateException]（未插入任何行，调用方既有 catch 会把失败浮现到结果面），
     * 避免零提示的全部失败。全部批次都被拒绝时同样上抛（见仓库层）。
     */
    suspend fun createMdbxPasswordEntriesBatchAlreadyEncrypted(
        entries: List<PasswordEntry>,
        sourceEntries: List<PasswordEntry>,
    ): List<Long> {
        require(entries.size == sourceEntries.size) {
            "MDBX batch copy requires one source entry per copied entry"
        }
        if (entries.isEmpty()) return emptyList()
        val encryptedEntries = entries.map { entry ->
            val normalizedEntry = BitwardenMutationStateHelper.normalizePasswordInsert(entry)
            if (normalizedEntry.hasOwnershipConflict()) {
                Log.w("PasswordViewModel", "Blocked MDBX batch copy because of ownership conflict")
                throw IllegalStateException("MDBX batch copy blocked by entry ownership conflict")
            }
            normalizedEntry.copy(
                password = normalizedEntry.password,
                authenticatorKey = encodeAuthenticatorKeyForStorage(normalizedEntry.authenticatorKey),
                createdAt = Date(),
                updatedAt = Date()
            )
        }
        // 字段按副本的标识配对：两条内容相同的副本可能来自不同的源，不能按值查找。
        val sourceFields = java.util.IdentityHashMap<PasswordEntry, List<CustomFieldDraft>>()
        encryptedEntries.zip(sourceEntries).forEach { (copied, source) ->
            sourceFields[copied] = mdbxCopyFieldDrafts(source.id)
        }
        return repository.insertNativeMdbxPasswordCopies(encryptedEntries) { copied ->
            sourceFields[copied].orEmpty()
        }
    }

    /**
     * 复制到 MDBX 的字段草稿：保留 title/value/isProtected，按 (sortOrder, id) 保序；
     * 空标题字段不写出（与 `custom_fields` 载荷通道的既有口径一致）。
     */
    private suspend fun mdbxCopyFieldDrafts(sourceId: Long): List<CustomFieldDraft> =
        getCustomFieldsByEntryIdSync(sourceId)
            .filter { it.title.isNotBlank() }
            .sortedWith(compareBy<CustomField> { it.sortOrder }.thenBy { it.id })
            .map { CustomFieldDraft.fromCustomField(it).copy(id = 0) }
    
    // =============== 自定义字段相关方法 ===============
    
    /**
     * 获取指定密码条目的自定义字段（Flow）
     */
    fun getCustomFieldsByEntryId(entryId: Long): Flow<List<CustomField>> {
        if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(entryId)) return monicaKeePassStore?.fieldsFlow(entryId) ?: flowOf(emptyList())
        return customFieldRepository?.getFieldsByEntryId(entryId) ?: flowOf(emptyList())
    }
    
    /**
     * 获取指定密码条目的自定义字段（同步版本）
     */
    suspend fun getCustomFieldsByEntryIdSync(entryId: Long): List<CustomField> {
        if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(entryId)) {
            val store = requireNotNull(monicaKeePassStore) { "KeePass source is unavailable" }
            check(store.get(entryId) != null) { "KeePass source is unavailable" }
            return store.fields(entryId)
        }
        mdbxPasswordEditor?.fields(entryId)?.let { return it }
        return customFieldRepository?.getFieldsByEntryIdSync(entryId) ?: emptyList()
    }

    /** Resolve only at generation time. Missing secrets stay unavailable, never become empty passwords. */
    suspend fun readQrTemplateValues(entryId: Long): takagi.ru.monica.data.model.PasswordQrTemplate.Values {
        val entry = requireNotNull(getRawPasswordEntryById(entryId))
        check(!entry.isDeleted && !entry.hasOwnershipConflict())
        val password = when (val secret = inspectSecretState(entry)) {
            is SecretValueState.Available -> secret.value
            SecretValueState.Empty -> ""
            else -> null
        }
        val fields = getCustomFieldsByEntryIdSync(entryId).filterNot { it.title.startsWith("monica.") }.map { field ->
            field.title to runCatching { securityManager.decryptDataIfMonicaCiphertext(field.value) }.getOrNull()
        }
        return takagi.ru.monica.data.model.PasswordQrTemplate.values(entry, password, fields)
    }

    private val qrTemplateSaveMutex = kotlinx.coroutines.sync.Mutex()

    /** Append to the latest field set through the ordinary native-write path. Never save rendered text. */
    suspend fun appendPasswordQrTemplate(entryId: Long, block: takagi.ru.monica.data.model.PasswordContentBlocks.Block) {
        require(block.kind == takagi.ru.monica.data.model.PasswordContentBlocks.Kind.QR_CODE)
        qrTemplateSaveMutex.lock()
        try {
            check(customFieldRepository != null)
            val entry = requireNotNull(getRawPasswordEntryById(entryId))
            check(!entry.isDeleted && !entry.hasOwnershipConflict())
            val secret = inspectSecretState(entry)
            check(secret is SecretValueState.Available || secret == SecretValueState.Empty)
            val existing = getCustomFieldsByEntryIdSync(entryId).map { field ->
                CustomFieldDraft(id = field.id, title = field.title,
                    value = securityManager.decryptDataIfMonicaCiphertext(field.value), isProtected = field.isProtected)
            }
            val previous = takagi.ru.monica.data.model.PasswordContentBlocks.read(existing).firstOrNull {
                it.token == takagi.ru.monica.data.model.PasswordContentBlocks.token(block.id)
            }
            check(previous == null || previous.block?.raw == block.raw) { "Template changed; reopen before saving" }
            val fields = takagi.ru.monica.data.model.EntryContentFields.withOrder(
                takagi.ru.monica.data.model.PasswordContentBlocks.put(existing, block),
                (takagi.ru.monica.data.model.EntryContentFields.order(existing) +
                    takagi.ru.monica.data.model.PasswordContentBlocks.read(existing).map { it.token } +
                    listOf("AUTHENTICATOR", "PAYMENT", "CUSTOM_FIELDS", "ATTACHMENTS", "NOTES", "CONTACT", "ADDRESS") +
                    takagi.ru.monica.data.model.PasswordContentBlocks.token(block.id)).distinct())
            // Editing a detail item must retain its owner even if the list has another database filter.
            check(updatePasswordEntryInternal(entry.copy(password = secret.plainValueOrEmpty()),
                customFieldsOverride = fields, skipCategoryBinding = true))
            saveCustomFieldsForEntry(entryId, fields)
        } finally { qrTemplateSaveMutex.unlock() }
    }
    
    /**
     * 保存密码条目的自定义字段
     * 同时更新密码条目的 updatedAt 以触发同步
     */
    /** Called only after every attachment referenced by the final metadata was uploaded. */
    suspend fun publishEmbeddedContent(entryId: Long, commit: takagi.ru.monica.data.model.DeferredEmbeddedContentSave.Commit) {
        mdbxPasswordEditor?.takeIf { it.entry(entryId) != null }?.let {
            it.publishEmbeddedContent(entryId, commit)
            return
        }
        if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(entryId)) {
            requireNotNull(monicaKeePassStore).publishEmbeddedContent(entryId, commit)
            return
        }
        val entry = requireNotNull(getPasswordEntryById(entryId)).copy(boundNoteId = commit.boundNoteId)
        // Assets already belong to this saved destination. A changed list filter must not move it.
        check(updatePasswordEntryInternal(entry, customFieldsOverride = commit.fields, skipCategoryBinding = true)) {
            "Unable to publish complete copied content"
        }
        saveCustomFieldsForEntry(entryId, commit.fields)
    }

    suspend fun saveCustomFieldsForEntry(entryId: Long, fields: List<CustomFieldDraft>) {
        mdbxPasswordEditor?.entry(entryId)?.let { entry ->
            requireNotNull(mdbxPasswordEditor).save(requireNotNull(entry.mdbxDatabaseId),
                listOf(entry.copy(password = securityManager.decryptData(entry.password)) to fields))
            return
        }
        if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(entryId)) {
            val entry = requireNotNull(monicaKeePassStore?.get(entryId))
            val tagField = fields.singleOrNull(PasswordTags::owns)
            val tagsChanged = tagField != null && PasswordTags.decode(tagField.value) != monicaKeePassStore.tags(entryId)
            val submitted = fields.filterNot { it === tagField }.map { Triple(it.title, it.value, it.isProtected) }
            if (tagsChanged || monicaKeePassStore.fields(entryId).map { Triple(it.title, it.value, it.isProtected) } != submitted) {
                monicaKeePassStore.save(requireNotNull(entry.keepassDatabaseId), listOf(entry), mapOf(entryId to fields))
            }
            return
        }
        val fieldOwner = repository.getPasswordEntryById(entryId)
        if (fieldOwner?.bitwardenVaultId != null && fieldOwner.bitwardenCipherType == 1 &&
            !fieldOwner.loginType.equals("ssh_key", true)) {
            val store = requireNotNull(bitwardenPasswordHistoryStore)
            store.prepareEditorVault(requireNotNull(fieldOwner.bitwardenVaultId))
            val session = store.captureSession(requireNotNull(fieldOwner.bitwardenVaultId))
            check(store.persistHiddenFieldTransition(fieldOwner, fields, session))
            bitwardenRepository?.requestLocalMutationSync(requireNotNull(fieldOwner.bitwardenVaultId))
            return
        }
        customFieldRepository?.saveFieldsForEntry(entryId, fields)

        val updatedAt = java.util.Date()
        val entry = repository.getPasswordEntryById(entryId)
        val bitwardenVaultId = entry?.bitwardenVaultId
        if (entry != null && bitwardenVaultId != null) {
            repository.updatePasswordEntry(
                entry.copy(
                    bitwardenLocalModified = true,
                    updatedAt = updatedAt
                )
            )
            // 字段已经写入 Room 后再请求同步，避免后台任务读取到旧字段列表。
            bitwardenRepository?.requestLocalMutationSync(bitwardenVaultId)
        } else if (entry?.mdbxDatabaseId != null) {
            // The first native write precedes the Room custom-field replacement.
            // Commit the final field set before reporting save success, including removals.
            repository.updatePasswordEntry(entry.copy(updatedAt = updatedAt))
        } else {
            // 更新密码条目的 updatedAt 以确保 WebDAV 同步能检测到自定义字段的变化
            repository.updatePasswordUpdatedAt(entryId, updatedAt)
        }
    }

    internal fun indexedKeePassPasskeyUuids(
        passwords: List<PasswordEntry>,
        passkeys: List<PasskeyEntry>,
    ): Flow<Map<Long, String>> = customFieldRepository?.let { fields ->
        SessionManager.isUnlocked.flatMapLatest { unlocked ->
            if (unlocked) fields.indexedKeePassPasskeyUuids(passwords, passkeys) else flowOf(emptyMap())
        }.catch { error ->
            if (error is CancellationException) throw error
            Log.w("PasswordViewModel", "KeePass passkey index unavailable: ${error.javaClass.simpleName}")
            emit(emptyMap())
        }.flowOn(Dispatchers.Default)
    } ?: flowOf(emptyMap())

    /** Search only the supplied visible rows. Native KeePass fields come from its open snapshot. */
    internal suspend fun vaultAccountRemarks(ids: List<Long>): Map<Long, String> {
        if (ids.isEmpty() || !SessionManager.isUnlocked.value) return emptyMap()
        val generation = SessionManager.lockGeneration.value
        val (native, room) = ids.distinct().partition(takagi.ru.monica.keepass.KeePassMonicaPasswordStore::isUiId)
        val remarks = customFieldRepository?.accountRemarks(room).orEmpty() +
            monicaKeePassStore?.accountRemarks(native).orEmpty()
        return remarks.takeIf { SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation }.orEmpty()
    }

    /**
     * 批量获取多个条目的自定义字段（用于列表显示优化）
     */
    suspend fun getCustomFieldsByEntryIds(entryIds: List<Long>, stackOnly: Boolean = false): Map<Long, List<CustomField>> {
        val native = entryIds.filter { takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(it) }
        val titles = if (stackOnly) listOf(MONICA_MANUAL_STACK_GROUP_FIELD_TITLE, MONICA_NO_STACK_FIELD_TITLE) else null
        return customFieldRepository?.getFieldsByEntryIds(entryIds - native.toSet(), titles).orEmpty() +
            native.associateWith { monicaKeePassStore?.fields(it).orEmpty() } +
            entryIds.mapNotNull { id -> mdbxPasswordEditor?.fields(id)?.let { id to it } }.toMap()
    }

    /**
     * 为选中的密码条目应用同一个手动堆叠分组。
     * 使用内部自定义字段持久化，优先级高于自动堆叠规则。
     *
     * @return 实际写入的条目数量
     */
    suspend fun applyManualStack(entryIds: List<Long>): Int {
        return applyManualStackMode(entryIds, ManualStackMode.STACK)
    }

    /**
     * 设置选中条目的堆叠模式：
     * STACK: 写入同一手动堆叠组
     * AUTO_STACK: 清除手动堆叠/不堆叠标记，回归自动堆叠
     * NEVER_STACK: 标记为永不参与堆叠
     */
    suspend fun applyManualStackMode(entryIds: List<Long>, mode: ManualStackMode): Int {
        val validIds = entryIds.distinct().filter { it > 0L }
        if (validIds.isEmpty()) return 0

        val stackGroupId = if (mode == ManualStackMode.STACK) UUID.randomUUID().toString() else null
        val nativeIds = validIds.filter(takagi.ru.monica.keepass.KeePassMonicaPasswordStore::isUiId)
        if (nativeIds.isNotEmpty()) {
            requireNotNull(monicaKeePassStore).applyManualStackMode(nativeIds, stackGroupId, mode == ManualStackMode.NEVER_STACK)
        }
        val storedIds = validIds - nativeIds.toSet()
        val existingFieldsByEntry = getCustomFieldsByEntryIds(storedIds)

        storedIds.forEach { entryId ->
            val keptFields = existingFieldsByEntry[entryId]
                .orEmpty()
                .asSequence()
                .filterNot {
                    it.title == MONICA_MANUAL_STACK_GROUP_FIELD_TITLE ||
                        it.title == MONICA_NO_STACK_FIELD_TITLE
                }
                .map { field ->
                    CustomFieldDraft(
                        title = field.title,
                        value = field.value,
                        isProtected = field.isProtected
                    )
                }
                .toMutableList()

            when (mode) {
                ManualStackMode.STACK -> {
                    keptFields += CustomFieldDraft(
                        title = MONICA_MANUAL_STACK_GROUP_FIELD_TITLE,
                        value = stackGroupId.orEmpty(),
                        isProtected = false
                    )
                }
                ManualStackMode.NEVER_STACK -> {
                    keptFields += CustomFieldDraft(
                        title = MONICA_NO_STACK_FIELD_TITLE,
                        value = "1",
                        isProtected = false
                    )
                }
                ManualStackMode.AUTO_STACK -> Unit
            }

            saveCustomFieldsForEntry(entryId, keptFields)
        }

        return validIds.size
    }
    
    /**
     * 搜索包含指定关键词的条目ID（通过自定义字段搜索）
     */
    suspend fun searchEntryIdsByCustomFieldContent(query: String): List<Long> {
        return customFieldRepository?.searchEntryIdsByFieldContent(query) ?: emptyList()
    }
}
