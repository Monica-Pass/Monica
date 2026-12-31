package takagi.ru.monica.viewmodel

import takagi.ru.monica.sync.VaultSyncReporter
import takagi.ru.monica.sync.VaultSyncStep
import takagi.ru.monica.repository.MdbxPasskeyPayload

import takagi.ru.monica.repository.readMdbxSshKeyData
import takagi.ru.monica.data.ApiTokenPayload
import takagi.ru.monica.data.NativeApiToken
import takagi.ru.monica.data.NativeApiTokenSummary
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import takagi.ru.monica.R
import takagi.ru.monica.utils.StringResolver
import takagi.ru.monica.utils.LocaleHelper
import takagi.ru.monica.utils.StartupLanguageCache
import takagi.ru.monica.attachments.data.AttachmentDao
import takagi.ru.monica.attachments.model.Attachment
import takagi.ru.monica.attachments.model.AttachmentDownloadState
import takagi.ru.monica.attachments.model.AttachmentOwner
import takagi.ru.monica.attachments.model.AttachmentSource
import takagi.ru.monica.attachments.storage.AttachmentStorage
import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.CustomFieldDao
import takagi.ru.monica.data.MdbxPasswordReferenceUpdate
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.LocalMdbxDatabaseDao
import takagi.ru.monica.data.MdbxCapability
import takagi.ru.monica.data.MdbxRemoteSource
import takagi.ru.monica.data.MdbxRemoteSourceDao
import takagi.ru.monica.data.MdbxEngineType
import takagi.ru.monica.data.isUsable
import takagi.ru.monica.data.isUnsupportedGlitter
import takagi.ru.monica.data.MdbxSourceType
import takagi.ru.monica.data.MdbxStorageLocation
import takagi.ru.monica.data.MdbxSyncStatus
import takagi.ru.monica.data.MdbxSyncStateStore
import takagi.ru.monica.data.MdbxTigaMode
import takagi.ru.monica.repository.MdbxClientModePolicy
import takagi.ru.monica.data.MdbxUnlockMethod
import takagi.ru.monica.data.resolvedActiveFilePath
import takagi.ru.monica.data.supports
import takagi.ru.monica.data.isRemoteSource
import takagi.ru.monica.data.PasskeyDao
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.passkey.PasskeyPrivateKeyStore
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.PasswordEntryDao
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.SecureItemDao
import takagi.ru.monica.mdbx.MdbxDiagLogger
import takagi.ru.monica.repository.MdbxConflictResolution
import takagi.ru.monica.repository.MdbxConflictSummary
import takagi.ru.monica.repository.MdbxCommitDiff
import takagi.ru.monica.repository.MdbxDeltaSummary
import takagi.ru.monica.repository.MdbxApplyResult
import takagi.ru.monica.repository.MdbxBenchmarkResult
import takagi.ru.monica.repository.MdbxHealthRepairApplyResult
import takagi.ru.monica.repository.MdbxHealthRepairBlocker
import takagi.ru.monica.repository.MdbxHealthRepairChoice
import takagi.ru.monica.repository.MdbxHealthRepairDecision
import takagi.ru.monica.repository.MdbxHealthRepairItem
import takagi.ru.monica.repository.MdbxHealthRepairPlan
import takagi.ru.monica.repository.MdbxHealthRepairStatus
import takagi.ru.monica.repository.MdbxSnapshotSummary
import takagi.ru.monica.repository.MdbxStoredAttachment
import takagi.ru.monica.repository.MdbxStoredVaultEntry
import takagi.ru.monica.repository.MdbxUnknownEntry
import takagi.ru.monica.repository.MdbxAttachmentCekPayload
import takagi.ru.monica.repository.MdbxStructurePreview
import takagi.ru.monica.repository.MdbxSyncBundle
import takagi.ru.monica.repository.MdbxVaultCredential
import takagi.ru.monica.repository.MdbxVaultCrypto
import takagi.ru.monica.repository.readMdbxKeyFileBytes
import takagi.ru.monica.repository.MdbxVaultDiagnostics
import takagi.ru.monica.repository.MdbxVaultStore
import takagi.ru.monica.repository.Mdbx2Repository
import takagi.ru.monica.repository.Mdbx2RemoteSyncCoordinator
import takagi.ru.monica.repository.Mdbx2RemoteSyncReport
import takagi.ru.monica.repository.Mdbx2RepositorySyncSessionProvider
import takagi.ru.monica.repository.Mdbx2VaultSessionExecutor
import takagi.ru.monica.repository.MdbxMigrationLifecycle
import takagi.ru.monica.repository.MdbxMigrationPlan
import takagi.ru.monica.repository.MdbxMigrationPlanner
import takagi.ru.monica.repository.MdbxMigrationPreview
import takagi.ru.monica.repository.MdbxMigrationVerification
import takagi.ru.monica.repository.MdbxRepository
import takagi.ru.monica.repository.MdbxNativeReference
import takagi.ru.monica.repository.MdbxRepositoryRouter
import takagi.ru.monica.repository.MdbxProjectionRevisionGate
import takagi.ru.monica.repository.toPreview
import takagi.ru.monica.repository.Mdbx2NativeReadSessions
import takagi.ru.monica.repository.MdbxOperationJournal
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.DriveOpenSession
import takagi.ru.monica.webdav.canResumeMdbxUpload
import takagi.ru.monica.workers.MdbxAutoSyncPreferences
import takagi.ru.monica.sync.SyncDiagnostics
import takagi.ru.monica.sync.SyncMode
import takagi.ru.monica.sync.SyncNetworkPolicy
import takagi.ru.monica.sync.SyncPriority
import takagi.ru.monica.sync.SyncRequest
import takagi.ru.monica.sync.SyncTarget
import takagi.ru.monica.sync.SyncTaskAwaitResult
import takagi.ru.monica.sync.SyncTaskRunner
import takagi.ru.monica.sync.SyncTrigger
import takagi.ru.monica.utils.FileSourceEntry
import takagi.ru.monica.utils.WebDavKeePassFileSource
import takagi.ru.monica.utils.GoogleDriveFiles
import takagi.ru.monica.utils.GoogleDriveMdbxRemoteTransport
import takagi.ru.monica.utils.GoogleMdbxBinding
import takagi.ru.monica.utils.OneDriveAuthManager
import takagi.ru.monica.utils.OneDriveKeePassFileSource
import takagi.ru.monica.utils.OneDriveMdbxFileSource
import takagi.ru.monica.utils.WebDavMdbxFileSource
import takagi.ru.monica.utils.MdbxRemoteTransport
import takagi.ru.monica.utils.MdbxRemoteSyncPaths
import takagi.ru.monica.utils.WebDavMdbxRemoteTransport
import takagi.ru.monica.utils.OneDriveMdbxRemoteTransport
import takagi.ru.monica.util.TotpDataResolver
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.text.Normalizer
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.system.measureTimeMillis
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal sealed interface MdbxSnapshotCreationPlan {
    data class Create(val fullSnapshot: Boolean) : MdbxSnapshotCreationPlan
    data object ConfirmFullSnapshot : MdbxSnapshotCreationPlan
}

internal fun planMdbxSnapshotCreation(
    requestedFullSnapshot: Boolean,
    engineRequiresFullSnapshot: Boolean,
    currentHeadCommitId: String?,
    latestSnapshotBaseCommitId: String?
): MdbxSnapshotCreationPlan {
    if (requestedFullSnapshot) {
        return MdbxSnapshotCreationPlan.Create(fullSnapshot = true)
    }
    val unchangedSinceLatestSnapshot =
        !currentHeadCommitId.isNullOrBlank() &&
            currentHeadCommitId == latestSnapshotBaseCommitId
    if (unchangedSinceLatestSnapshot) {
        return MdbxSnapshotCreationPlan.ConfirmFullSnapshot
    }
    return MdbxSnapshotCreationPlan.Create(
        fullSnapshot = engineRequiresFullSnapshot
    )
}

class MdbxViewModel(
    application: Application,
    private val databaseDao: LocalMdbxDatabaseDao,
    private val remoteSourceDao: MdbxRemoteSourceDao,
    private val passwordEntryDao: PasswordEntryDao,
    private val secureItemDao: SecureItemDao,
    private val passkeyDao: PasskeyDao,
    private val attachmentDao: AttachmentDao,
    private val customFieldDao: CustomFieldDao,
    private val securityManager: SecurityManager,
    private val backgroundOnly: Boolean = false
) : AndroidViewModel(application) {

    suspend fun reorderDatabaseDisplay(ids: List<Long>) = withContext(Dispatchers.IO) {
        databaseDao.reorderDisplay(ids)
    }

    private val context: Context get() = getApplication()
    internal val driveSelection by lazy { takagi.ru.monica.utils.DriveSelectionDownload(context, viewModelScope) }
    private val strings = StringResolver { id, arguments ->
        val localizedContext = LocaleHelper.setLocale(context, StartupLanguageCache.read(context))
        if (arguments.isEmpty()) localizedContext.getString(id)
        else localizedContext.getString(id, *arguments)
    }
    private val roomDatabase by lazy { PasswordDatabase.getDatabase(context.applicationContext) }
    private val attachmentStorage by lazy { AttachmentStorage(context.applicationContext) }
    private val legacyVaultStore = MdbxVaultStore(
        context.applicationContext,
        databaseDao,
        securityManager,
        remoteSourceDao,
        passwordEntryDao,
        secureItemDao,
        customFieldDao
    )
    private val mdbx2Repository = Mdbx2Repository(
        context = context.applicationContext,
        databaseDao = databaseDao,
        securityManager = securityManager,
        passwordEntryDao = passwordEntryDao,
        secureItemDao = secureItemDao,
        customFieldDao = customFieldDao
    )
    suspend fun listNativeApiTokens(databaseId: Long) = mdbx2Repository.listNativeApiTokens(databaseId)

    internal val nativeApiTokenList by lazy {
        NativeApiTokenListStore(
            viewModelScope,
            captureAuthorization = { takagi.ru.monica.repository.mdbxAttachmentAuthorization() },
            read = mdbx2Repository::listNativeApiTokens,
        )
    }

    /** Existing list metadata can paint the destination before authorized payload disclosure. */
    internal fun cachedNativeApiTokenSummary(databaseId: Long, entryId: String): NativeApiTokenSummary? {
        if (!SessionManager.isUnlocked.value) return null
        val source = allDatabases.value.firstOrNull { it.id == databaseId }?.nativeApiTokenSource()
            ?: return null
        return nativeApiTokenList.state.value.rowsFor(source).firstOrNull { it.entryId == entryId }
    }

    suspend fun readNativeApiToken(summary: NativeApiTokenSummary) = mdbx2Repository.readNativeApiToken(summary)

    suspend fun readNativeApiToken(databaseId: Long, entryId: String) =
        mdbx2Repository.readNativeApiToken(databaseId, entryId)

    suspend fun readNativeApiTokenAttachment(token: NativeApiToken, attachmentId: String) =
        mdbx2Repository.readNativeApiTokenAttachment(token, attachmentId)

    suspend fun deleteNativeApiToken(original: NativeApiToken) {
        mdbx2Repository.deleteNativeApiToken(original)
        nativeApiTokenList.invalidate(original.summary.databaseId)
    }

    suspend fun deleteNativeApiToken(summary: NativeApiTokenSummary) {
        deleteNativeApiToken(readNativeApiToken(summary.databaseId, summary.entryId))
    }

    suspend fun setNativeApiTokenFavorite(summary: NativeApiTokenSummary, favorite: Boolean) {
        val current = readNativeApiToken(summary.databaseId, summary.entryId)
        saveNativeApiToken(summary.databaseId, current, current.summary.title, current.payload,
            current.summary.collectionId, isFavorite = favorite)
    }

    suspend fun nativeApiTokenFolders(databaseId: Long) = mdbx2Repository.listFolders(databaseId)

    internal suspend fun nativeBrowser(databaseId: Long) = mdbx2Repository.nativeBrowser(databaseId)
    internal suspend fun exportCompleteMdbxBackup(databaseId: Long, uri: Uri,
        expectedSource: String, authorize: () -> Unit) {
        withContext(Dispatchers.IO) {
            authorize()
            check(MdbxOperationJournal.source(
                checkNotNull(databaseDao.getDatabaseById(databaseId))) == expectedSource)
            context.contentResolver.openOutputStream(uri, "wt")?.use { output ->
                mdbx2Repository.exportCompleteBackup(databaseId, output, expectedSource, authorize)
            } ?: error("Unable to write the selected backup")
        }
    }

    fun restoreCompleteMdbxBackup(uri: Uri, password: String, method: MdbxUnlockMethod, keyFile: MdbxKeyFileSelection?) {
        viewModelScope.launch {
            _operationState.value = OperationState.Loading(strings.get(R.string.webdav_restore_backup_title))
            try {
                withContext(Dispatchers.IO) {
                    require(method != MdbxUnlockMethod.DEVICE_KEY)
                    val authorize = takagi.ru.monica.repository.mdbxAttachmentAuthorization()
                    val credential = buildCredential(method, password, keyFile)
                    var restored: File? = null
                    var id: Long? = null
                    try {
                        val file = context.contentResolver.openInputStream(uri)?.use {
                            mdbx2Repository.restoreCompleteBackup(it, credential)
                        } ?: error("Unable to read the selected backup")
                        restored = file
                        val mode = mdbx2Repository.validateVaultFile(file, credential)
                        authorize()
                        id = databaseDao.insertDatabase(LocalMdbxDatabase(
                            name = (queryDisplayName(uri) ?: "MDBX").removeSuffix(".zip"),
                            filePath = file.absolutePath, workingCopyPath = file.absolutePath, cacheCopyPath = file.absolutePath,
                            storageLocation = MdbxStorageLocation.INTERNAL.name, sourceType = MdbxSourceType.LOCAL_INTERNAL.name,
                            engineType = MdbxEngineType.RUST_MDBX2.name, tigaMode = mode.name,
                            encryptedPassword = protectMdbxCredential(mode, credential), unlockMethod = method.storedValue,
                            kdfProfile = "argon2id-mdbx2", keyFileName = keyFile?.name, keyFileUri = keyFile?.uri,
                            keyFileFingerprint = keyFile?.fingerprint, isOfflineAvailable = true,
                            lastSyncStatus = MdbxSyncStatus.LOCAL_ONLY.name))
                        importEntriesFromVault(id)
                        authorize()
                    } catch (error: Throwable) {
                        id?.let { runCatching { clearImportedEntries(it) }; databaseDao.deleteDatabaseById(it) }
                        restored?.let { mdbx2Repository.deleteOwnedVaultFile(it) }
                        throw error
                    } finally { credential.keyFileBytes?.fill(0); credential.deviceKeyBytes?.fill(0) }
                }
                _operationState.value = OperationState.Success(strings.get(R.string.import_data_success))
            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch (_: Exception) { _operationState.value = OperationState.Error(strings.get(R.string.import_data_error)) }
        }
    }
    internal suspend fun nativeObject(databaseId: Long, entryId: String) = mdbx2Repository.nativeObject(databaseId, entryId)
    internal suspend fun createNativeFolder(databaseId: Long, name: String, parentId: String?) {
        mdbx2Repository.createFolder(databaseId, name, parentId)
        refreshAfterNativeManagement(databaseId)
    }
    internal suspend fun renameNativeFolder(databaseId: Long, folderId: String, name: String) {
        mdbx2Repository.renameFolder(databaseId, folderId, name)
        refreshAfterNativeManagement(databaseId)
    }
    internal suspend fun moveNativeFolder(databaseId: Long, folderId: String, parentId: String?) {
        mdbx2Repository.moveFolder(databaseId, folderId, parentId)
        refreshAfterNativeManagement(databaseId)
    }
    internal suspend fun renameNativeObject(databaseId: Long,
        expected: takagi.ru.monica.repository.MdbxNativeObjectSummary, name: String) {
        mdbx2Repository.renameNativeObject(databaseId, expected, name)
        importEntriesFromVault(databaseId)
        refreshAfterNativeManagement(databaseId)
    }
    internal suspend fun refreshManagerProjection(databaseId: Long) {
        importEntriesFromVault(databaseId)
        refreshAfterNativeManagement(databaseId)
    }

    private suspend fun refreshAfterNativeManagement(databaseId: Long) {
        nativeApiTokenList.invalidate(databaseId)
        invalidateMdbxViewCaches(databaseId)
        refreshSingleVaultState(databaseId)
    }

    suspend fun transferNativeApiToken(summary: NativeApiTokenSummary, targetDatabaseId: Long,
        targetFolderId: String?, copy: Boolean): NativeApiTokenSummary = try {
        mdbx2Repository.transferNativeApiToken(summary, targetDatabaseId, targetFolderId, copy)
    } finally {
        nativeApiTokenList.invalidate(summary.databaseId)
        nativeApiTokenList.invalidate(targetDatabaseId)
    }

    suspend fun saveNativeApiToken(
        databaseId: Long, original: NativeApiToken?, title: String, payload: String, collectionId: String?,
        isFavorite: Boolean = original?.summary?.isFavorite ?: false,
        metadata: String = original?.extras?.payload ?: takagi.ru.monica.data.ApiTokenMetadata.empty(),
        uploads: List<takagi.ru.monica.data.NativeApiTokenUpload> = emptyList(),
        removedAttachmentIds: Set<String> = emptySet(),
        createdEntryId: String? = null,
    ): NativeApiTokenSummary = mdbx2Repository.saveNativeApiToken(databaseId, original, title, payload, collectionId, isFavorite, metadata,
        uploads = uploads, removedAttachmentIds = removedAttachmentIds, createdEntryId = createdEntryId)
        .also { nativeApiTokenList.invalidate(databaseId) }

    private val vaultStore: MdbxRepository = MdbxRepositoryRouter(
        databaseDao = databaseDao,
        legacyRepository = legacyVaultStore,
        rustRepository = mdbx2Repository
    )

    private val mdbx2SyncStateStore by lazy {
        MdbxSyncStateStore(roomDatabase.mdbxSyncStateDao())
    }
    private val mdbx2RemoteSyncCoordinator by lazy {
        Mdbx2RemoteSyncCoordinator(
            rootDirectory = File(context.filesDir, "mdbx2-sync"),
            sessions = Mdbx2RepositorySyncSessionProvider(mdbx2Repository),
            stateStore = mdbx2SyncStateStore
        )
    }

    private val _allDatabasesLoaded = MutableStateFlow(false)
    val allDatabasesLoaded: StateFlow<Boolean> = _allDatabasesLoaded.asStateFlow()

    val allDatabases: StateFlow<List<LocalMdbxDatabase>> = databaseDao.getAllDatabases()
        .onEach { databases ->
            _allDatabasesLoaded.value = true
            _activeMdbxDatabaseId.value?.let { id ->
                if (databases.none { it.id == id && it.isUsable }) forgetActiveMdbxDatabaseIf(id)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val availableDatabases: StateFlow<List<LocalMdbxDatabase>> = allDatabases
        .map { databases -> databases.filter { it.isUsable } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        if (!backgroundOnly) viewModelScope.launch(Dispatchers.IO) {
            normalizeExistingRemoteVaultNames()
        }
    }

    private val _operationState = MutableStateFlow<OperationState>(OperationState.Idle)
    val operationState: StateFlow<OperationState> = _operationState.asStateFlow()

    private val _migrationState = MutableStateFlow<MdbxMigrationState>(MdbxMigrationState.Hidden)
    val migrationState: StateFlow<MdbxMigrationState> = _migrationState.asStateFlow()

    private val _conflictCounts = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val conflictCounts: StateFlow<Map<Long, Int>> = _conflictCounts.asStateFlow()

    private val _pendingSyncCounts = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val pendingSyncCounts: StateFlow<Map<Long, Int>> = _pendingSyncCounts.asStateFlow()

    private val _pendingImports = MutableStateFlow<Set<Long>>(emptySet())
    val pendingImports = _pendingImports.asStateFlow()

    suspend fun refreshPendingImport(databaseId: Long) {
        val authorize = takagi.ru.monica.repository.mdbxAttachmentAuthorization()
        val pending = withContext(Dispatchers.IO) {
            takagi.ru.monica.credentialexchange.MdbxImportResumeStore(context).list(databaseId).isNotEmpty()
        }
        kotlinx.coroutines.currentCoroutineContext().ensureActive(); authorize()
        _pendingImports.value = if (pending) _pendingImports.value + databaseId else _pendingImports.value - databaseId
    }

    suspend fun resumeImport(databaseId: Long) {
        // A click can race with lock/background revocation before its coroutine starts.
        val authorize = runCatching { takagi.ru.monica.repository.mdbxAttachmentAuthorization() }
            .getOrNull() ?: return
        if (_operationState.value is OperationState.Loading) return
        val loading = OperationState.Loading(strings.get(R.string.import_data))
        _operationState.value = loading
        try {
            takagi.ru.monica.credentialexchange.ImportDestinationWriter.resumePending(context, databaseId)
            kotlinx.coroutines.currentCoroutineContext().ensureActive(); authorize()
            refreshPendingImport(databaseId)
            refreshSingleVaultState(databaseId)
            kotlinx.coroutines.currentCoroutineContext().ensureActive(); authorize()
            if (_operationState.value === loading)
                _operationState.value = OperationState.Success(strings.get(R.string.import_data_success))
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (_operationState.value === loading && runCatching { authorize() }.isSuccess)
                _operationState.value = OperationState.Error(strings.get(R.string.import_data_error))
        } finally {
            // Leaving the detail page cancels its scope. Keep the durable intent retryable.
            if (_operationState.value === loading) _operationState.value = OperationState.Idle
        }
    }

    private val _vaultDiagnostics = MutableStateFlow<Map<Long, MdbxVaultDiagnostics>>(emptyMap())
    val vaultDiagnostics: StateFlow<Map<Long, MdbxVaultDiagnostics>> =
        _vaultDiagnostics.asStateFlow()

    private val _conflictDialogState =
        MutableStateFlow<MdbxConflictDialogState>(MdbxConflictDialogState.Hidden)
    val conflictDialogState: StateFlow<MdbxConflictDialogState> =
        _conflictDialogState.asStateFlow()

    private val _deltaDialogState =
        MutableStateFlow<MdbxDeltaDialogState>(MdbxDeltaDialogState.Hidden)
    val deltaDialogState: StateFlow<MdbxDeltaDialogState> =
        _deltaDialogState.asStateFlow()

    private val _advancedDialogState =
        MutableStateFlow<MdbxAdvancedDialogState>(MdbxAdvancedDialogState.Hidden)
    val advancedDialogState: StateFlow<MdbxAdvancedDialogState> =
        _advancedDialogState.asStateFlow()

    private val _healthRepairState =
        MutableStateFlow<MdbxHealthRepairState>(MdbxHealthRepairState.Hidden)
    val healthRepairState: StateFlow<MdbxHealthRepairState> =
        _healthRepairState.asStateFlow()
    private var healthRepairJob: Job? = null

    private val activeVaultPrefs =
        context.applicationContext.getSharedPreferences(ACTIVE_VAULT_PREFS_NAME, Context.MODE_PRIVATE)
    private val _activeMdbxDatabaseId = MutableStateFlow(
        activeVaultPrefs.getLong(ACTIVE_VAULT_ID_KEY, NO_ACTIVE_VAULT_ID)
            .takeIf { it > 0L }
    )
    val activeMdbxDatabaseId: StateFlow<Long?> = _activeMdbxDatabaseId.asStateFlow()
    private var activePreloadJob: Job? = null
    private var activePreloadDatabaseId: Long? = null
    private val activePreloadCompletedAt = ConcurrentHashMap<Long, Long>()
    private val deltaHistoryCache = ConcurrentHashMap<Long, CachedDeltaHistory>()
    private val structurePreviewCache =
        ConcurrentHashMap<SnapshotStructureCacheKey, MdbxStructurePreview>()

    private companion object {
        // Page preload and the sync worker use different ViewModels for the same Room rows.
        private val projectionLocks = ConcurrentHashMap<Long, Mutex>()
        private val projectionRevisionGate = MdbxProjectionRevisionGate().also { gate ->
            Mdbx2NativeReadSessions.onRevoke(gate::clear)
        }
        const val ACTIVE_VAULT_PREFS_NAME = "mdbx_active_vault"
        const val ACTIVE_VAULT_ID_KEY = "last_active_mdbx_database_id"
        const val NO_ACTIVE_VAULT_ID = -1L
        const val ACTIVE_PRELOAD_MIN_INTERVAL_MS = 2_000L
        const val VISIBLE_MDBX_AUTO_SYNC_THROTTLE_MS = 15_000L
    }

    private data class CachedDeltaHistory(
        val deltas: List<MdbxDeltaSummary>,
        val snapshots: List<MdbxSnapshotSummary>
    )

    private data class SnapshotStructureCacheKey(
        val databaseId: Long,
        val snapshotId: String
    )

    internal suspend fun findRegisteredDatabase(databaseId: Long): LocalMdbxDatabase? =
        databaseDao.getDatabaseById(databaseId)

    internal suspend fun isVaultAvailable(databaseId: Long): Boolean =
        findRegisteredDatabase(databaseId)?.isUsable == true

    fun activateMdbxDatabase(databaseId: Long, fromList: Boolean = false) {
        viewModelScope.launch {
            val database = withContext(Dispatchers.IO) { databaseDao.getDatabaseById(databaseId) }
            if (database?.isUsable != true) {
                forgetActiveMdbxDatabaseIf(databaseId)
                return@launch
            }
            if (_activeMdbxDatabaseId.value != databaseId) {
                _activeMdbxDatabaseId.value = databaseId
                activeVaultPrefs.edit().putLong(ACTIVE_VAULT_ID_KEY, databaseId).apply()
            }
            withContext(Dispatchers.IO) { databaseDao.updateLastAccessedTime(databaseId) }
            // Visible external vaults project once after merging. A concurrent management
            // preload would scan the entire vault twice and compete with the first save.
            if (fromList && database.sourceTypeEnum == MdbxSourceType.LOCAL_EXTERNAL &&
                database.engineTypeEnum == MdbxEngineType.RUST_MDBX2) return@launch
            preloadActiveMdbxDatabase(databaseId)
        }
    }

    internal suspend fun saveNativeObject(databaseId: Long, original: takagi.ru.monica.repository.MdbxNativeObjectDetail?,
        title: String, type: String, payload: String, uploads: List<takagi.ru.monica.data.NativeApiTokenUpload> = emptyList(),
        removedAttachmentIds: Set<String> = emptySet(), targetCollectionId: String? = null): String =
        mdbx2Repository.saveNativeObjectLocally(databaseId, original, title, type, payload, uploads, removedAttachmentIds, targetCollectionId)

    internal suspend fun publishExternalEdits(databaseId: Long): Boolean {
        val authorize = takagi.ru.monica.repository.mdbxAttachmentAuthorization()
        val database = checkNotNull(databaseDao.getDatabaseById(databaseId))
        return takagi.ru.monica.repository.MdbxExternalPublicationQueue(context, databaseDao, securityManager)
            .drain(database, authorize)
    }

    internal suspend fun deleteNativeObject(databaseId: Long, original: takagi.ru.monica.repository.MdbxNativeObjectDetail) =
        mdbx2Repository.deleteNativeObject(databaseId, original)

    internal suspend fun readNativeAttachment(databaseId: Long, original: takagi.ru.monica.repository.MdbxNativeObjectDetail, attachmentId: String): ByteArray =
        mdbx2Repository.readNativeAttachment(databaseId, original, attachmentId)

    fun forgetActiveMdbxDatabaseIf(databaseId: Long) {
        if (_activeMdbxDatabaseId.value == databaseId) {
            _activeMdbxDatabaseId.value = null
            activeVaultPrefs.edit().remove(ACTIVE_VAULT_ID_KEY).apply()
            activePreloadJob?.cancel()
            activePreloadJob = null
            activePreloadDatabaseId = null
            activePreloadCompletedAt.remove(databaseId)
        }
    }

    fun preloadActiveMdbxDatabase(databaseId: Long) {
        val runningJob = activePreloadJob
        if (runningJob?.isActive == true && activePreloadDatabaseId == databaseId) {
            return
        }
        val now = System.currentTimeMillis()
        val hasCachedPreloadState =
            _vaultDiagnostics.value.containsKey(databaseId) && deltaHistoryCache.containsKey(databaseId)
        val lastCompletedAt = activePreloadCompletedAt[databaseId] ?: 0L
        if (hasCachedPreloadState && now - lastCompletedAt < ACTIVE_PRELOAD_MIN_INTERVAL_MS) {
            return
        }
        activePreloadJob?.cancel()
        activePreloadDatabaseId = databaseId
        activePreloadJob = viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            MdbxDiagLogger.append("[MDBX][activePreload] start databaseId=$databaseId")
            try {
                var deltas: List<MdbxDeltaSummary> = emptyList()
                var snapshots: List<MdbxSnapshotSummary> = emptyList()
                val diagnostic = withContext(Dispatchers.IO) {
                    val database = databaseDao.getDatabaseById(databaseId)
                        ?: return@withContext null
                    if (!database.isUsable) return@withContext null
                    if (database.engineTypeEnum == MdbxEngineType.RUST_MDBX2) {
                        importEntriesFromVault(database.id)
                    }
                    val diagnostic = vaultStore.getVaultDiagnostics(database.id)
                    deltas = vaultStore.listDeltaHistory(database.id)
                    snapshots = vaultStore.listSnapshots(database.id)
                    diagnostic
                }
                if (diagnostic == null) {
                    forgetActiveMdbxDatabaseIf(databaseId)
                    MdbxDiagLogger.append("[MDBX][activePreload] missing databaseId=$databaseId")
                    return@launch
                }
                if (_activeMdbxDatabaseId.value != databaseId) {
                    MdbxDiagLogger.append("[MDBX][activePreload] discarded databaseId=$databaseId active=${_activeMdbxDatabaseId.value ?: "-"}")
                    return@launch
                }
                applyVaultDiagnostic(databaseId, diagnostic)
                updateDeltaHistoryCache(databaseId, deltas, snapshots)
                activePreloadCompletedAt[databaseId] = System.currentTimeMillis()
                MdbxDiagLogger.append(
                    "[MDBX][activePreload] success databaseId=$databaseId deltas=${deltas.size} snapshots=${snapshots.size} elapsedMs=${System.currentTimeMillis() - startedAt}"
                )
            } catch (e: Exception) {
                MdbxDiagLogger.append(
                    "[MDBX][activePreload] failure databaseId=$databaseId error=${e::class.java.simpleName}:${e.message}"
                )
            } finally {
                if (activePreloadDatabaseId == databaseId) {
                    activePreloadDatabaseId = null
                }
            }
        }
    }

    // --- WebDAV connection ---

    suspend fun testWebDavConnection(
        serverUrl: String,
        username: String,
        password: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val source = WebDavMdbxFileSource(serverUrl, username, password, strings = strings)
        source.testConnection()
    }

    suspend fun listWebDavDirectory(
        serverUrl: String,
        username: String,
        password: String,
        path: String? = null
    ): Result<List<FileSourceEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val source = WebDavMdbxFileSource(serverUrl, username, password, strings = strings)
            source.listDirectory(path)
        }
    }

    suspend fun readSelectedKeyFile(uri: Uri): Result<MdbxKeyFileSelection> =
        withContext(Dispatchers.IO) {
            runCatching {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readMdbxKeyFileBytes() }
                    ?: throw IllegalArgumentException("Unable to read selected MDBX key file")
                MdbxKeyFileSelection(
                    uri = uri.toString(),
                    name = queryDisplayName(uri) ?: uri.lastPathSegment ?: "mdbx.key",
                    fingerprint = MdbxVaultCrypto.fingerprint(bytes),
                    bytes = bytes
                )
            }
        }

    suspend fun writeGeneratedKeyFile(targetUri: Uri): Result<MdbxKeyFileSelection> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bytes = MdbxVaultCrypto.generateKeyFileBytes()
                context.contentResolver.openOutputStream(targetUri, "wt")?.use { output ->
                    output.write(bytes)
                } ?: throw IllegalArgumentException("Unable to write MDBX key file")
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        targetUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                }
                MdbxKeyFileSelection(
                    uri = targetUri.toString(),
                    name = queryDisplayName(targetUri) ?: "monica-mdbx.key",
                    fingerprint = MdbxVaultCrypto.fingerprint(bytes),
                    bytes = bytes
                )
            }
        }

    // --- Vault lifecycle ---

    fun createLocalVault(
        name: String,
        masterPassword: String,
        unlockMethod: MdbxUnlockMethod,
        keyFile: MdbxKeyFileSelection?,
        tigaMode: MdbxTigaMode,
        description: String?,
        customDirectoryUri: Uri? = null,
        engineType: MdbxEngineType = MdbxEngineType.RUST_MDBX2
    ) {
        if (engineType != MdbxEngineType.RUST_MDBX2) {
            _operationState.value = OperationState.Error(strings.get(R.string.mdbx_legacy_creation_disabled))
            return
        }
        viewModelScope.launch {
            _operationState.value = OperationState.Loading("Creating local MDBX vault...")
            val requestedName = name.trim()
            MdbxDiagLogger.append(
                "[MDBX][createLocalVault] start name=${requestedName.ifBlank { "<blank>" }} customDir=${customDirectoryUri != null} uri=${customDirectoryUri ?: "-"} unlock=${unlockMethod.name} tiga=${tigaMode.name} engine=${engineType.name}"
            )

            try {
                withContext(Dispatchers.IO) {
                    val displayName = name.trim().ifBlank {
                        throw IllegalArgumentException("Vault name cannot be empty")
                    }
                    val deviceKeyBytes = if (
                        engineType == MdbxEngineType.RUST_MDBX2 &&
                        unlockMethod == MdbxUnlockMethod.DEVICE_KEY
                    ) {
                        MdbxVaultCrypto.generateDeviceKeyBytes()
                    } else {
                        null
                    }
                    val credential = buildCredential(
                        unlockMethod = unlockMethod,
                        masterPassword = masterPassword,
                        keyFile = keyFile,
                        deviceKeyBytes = deviceKeyBytes
                    )
                    MdbxClientModePolicy.requireSupported(getApplication(), tigaMode)
                    val encryptedCredential = when {
                        engineType == MdbxEngineType.RUST_MDBX2 &&
                            unlockMethod == MdbxUnlockMethod.DEVICE_KEY ->
                            MdbxVaultCrypto.encodeDeviceKey(
                                bytes = deviceKeyBytes ?: error("MDBX device key was not generated"),
                                encrypt = securityManager::encryptData
                            )
                        credential.requiresPassword() -> masterPassword
                            .let(::normalizeMdbxPassword)
                            .let(securityManager::encryptData)
                        else -> null
                    }
                    val customDirVault = customDirectoryUri
                        ?.let { uri ->
                        createVaultFileInCustomDir(
                            treeUri = uri,
                            displayName = displayName,
                            tigaMode = tigaMode.name,
                            credential = credential,
                            engineType = engineType
                        )
                    }
                    val localVaultFile = customDirVault?.localCopy ?: run {
                        when (engineType) {
                            MdbxEngineType.KOTLIN_MDBX1 -> error(strings.get(R.string.mdbx_legacy_creation_disabled))
                            MdbxEngineType.RUST_MDBX2 -> mdbx2Repository.createInitializedVaultFile(
                                tigaMode = tigaMode,
                                credential = credential
                            )
                        }
                    }
                    val storageLocation = if (customDirVault != null) {
                        MdbxStorageLocation.EXTERNAL
                    } else {
                        MdbxStorageLocation.INTERNAL
                    }
                    val sourceType = if (customDirVault != null) {
                        MdbxSourceType.LOCAL_EXTERNAL
                    } else {
                        MdbxSourceType.LOCAL_INTERNAL
                    }
                    val filePath = customDirVault?.externalUri?.toString() ?: localVaultFile.absolutePath
                    try {
                        databaseDao.insertDatabase(
                            LocalMdbxDatabase(
                            name = displayName,
                            filePath = filePath,
                            storageLocation = storageLocation.name,
                            sourceType = sourceType.name,
                            sourceId = null,
                            engineType = engineType.name,
                            tigaMode = tigaMode.name,
                            encryptedPassword = encryptedCredential,
                            unlockMethod = unlockMethod.storedValue,
                            kdfProfile = if (engineType == MdbxEngineType.RUST_MDBX2) {
                                "argon2id-mdbx2"
                            } else {
                                "pbkdf2-sha256"
                            },
                            keyFileName = keyFile?.name,
                            keyFileUri = keyFile?.uri,
                            keyFileFingerprint = keyFile?.fingerprint,
                            description = description,
                            lastSyncedAt = customDirVault?.let { System.currentTimeMillis() },
                            workingCopyPath = localVaultFile.absolutePath,
                            cacheCopyPath = localVaultFile.absolutePath,
                            externalTreeUri = customDirVault?.externalTreeUri,
                            isOfflineAvailable = true,
                            lastSyncStatus = if (customDirVault == null) {
                                MdbxSyncStatus.LOCAL_ONLY.name
                            } else {
                                MdbxSyncStatus.IN_SYNC.name
                            }
                            )
                        )
                    } catch (error: Throwable) {
                        if (engineType == MdbxEngineType.RUST_MDBX2) {
                            val cleaned = mdbx2Repository.deleteOwnedVaultFile(localVaultFile)
                            customDirVault?.externalDocument?.let { externalDocument ->
                                runCatching {
                                    mdbx2Repository.deleteCreatedExternalDocument(externalDocument)
                                }
                            }
                            MdbxDiagLogger.append(
                                "[MDBX2][create] room_insert_failed cleanup=$cleaned cause=${error::class.java.simpleName}"
                            )
                        }
                        throw error
                    }
                    MdbxDiagLogger.append(
                        "[MDBX][createLocalVault] inserted sourceType=${sourceType.name} storage=${storageLocation.name}"
                    )
                }

                _operationState.value = OperationState.Success(
                    "Local MDBX vault \"$name\" created"
                )
                MdbxDiagLogger.append(
                    "[MDBX][createLocalVault] success"
                )
            } catch (e: Exception) {
                MdbxDiagLogger.append(
                    "[MDBX][createLocalVault] failure error=${e::class.java.simpleName}"
                )
                _operationState.value = OperationState.Error(
                    "Failed to create local vault: ${e.message ?: "unknown error"}"
                )
            }
        }
    }

    fun prepareMdbx2Migration(databaseId: Long) {
        viewModelScope.launch {
            _migrationState.value = MdbxMigrationState.Preparing(databaseId)
            var sensitivePlan: MdbxMigrationPlan? = null
            try {
                val currentPlan = withContext(Dispatchers.IO) { buildMigrationPlan(databaseId) }
                sensitivePlan = currentPlan
                _migrationState.value = MdbxMigrationState.Ready(currentPlan.toPreview())
            } catch (error: Throwable) {
                _migrationState.value = MdbxMigrationState.Error(
                    sourceDatabaseId = databaseId,
                    message = error.message ?: "Unable to inspect the source vault"
                )
            } finally {
                sensitivePlan?.clearAttachmentBlobs()
            }
        }
    }

    fun startMdbx2Migration(
        sourceDatabaseId: Long,
        targetName: String,
        targetPassword: String
    ) {
        if (_migrationState.value is MdbxMigrationState.Running) return
        viewModelScope.launch {
            var sensitivePlan: MdbxMigrationPlan? = null
            var preview: MdbxMigrationPreview? = null
            try {
                val source = withContext(Dispatchers.IO) {
                    databaseDao.getDatabaseById(sourceDatabaseId)
                        ?: throw IllegalStateException("Source vault not found")
                }
                val normalizedTargetName = targetName.trim().ifBlank {
                    throw IllegalArgumentException("Target vault name cannot be empty")
                }
                val sourceFingerprint = withContext(Dispatchers.IO) { fingerprintSourceVault(source) }
                _migrationState.value = MdbxMigrationState.Running(
                    sourceDatabaseId,
                    normalizedTargetName,
                    MdbxMigrationStage.PREFLIGHT,
                    0,
                    1
                )
                val currentPlan = withContext(Dispatchers.IO) { buildMigrationPlan(sourceDatabaseId) }
                sensitivePlan = currentPlan
                preview = currentPlan.toPreview()
                check(currentPlan.isEligible) { "Source vault did not pass migration preflight" }

                val result = withContext(Dispatchers.IO) {
                    MdbxMigrationLifecycle.withIsolatedTarget(
                        createTarget = {
                            createMdbx2MigrationTarget(
                                source = source,
                                name = normalizedTargetName,
                                password = targetPassword,
                                folderCount = currentPlan.folders.size
                            )
                        },
                        cleanupTarget = { target -> deleteVaultPersistence(target, allowUnpublishedCleanup = true) },
                        migrateAndVerify = { target ->
                            _migrationState.value = MdbxMigrationState.Running(
                                sourceDatabaseId,
                                normalizedTargetName,
                                MdbxMigrationStage.FOLDERS,
                                0,
                                currentPlan.folders.size
                            )
                            val targetFolderIds = mdbx2Repository.createMigrationFolders(
                                target.id,
                                currentPlan.folders
                            )

                            _migrationState.value = MdbxMigrationState.Running(
                                sourceDatabaseId,
                                normalizedTargetName,
                                MdbxMigrationStage.ENTRIES,
                                0,
                                currentPlan.entries.size
                            )
                            mdbx2Repository.importMigrationEntries(
                                target.id,
                                currentPlan.entries,
                                targetFolderIds
                            )

                            _migrationState.value = MdbxMigrationState.Running(
                                sourceDatabaseId,
                                normalizedTargetName,
                                MdbxMigrationStage.ATTACHMENTS,
                                0,
                                currentPlan.attachments.size
                            )
                            mdbx2Repository.importMigrationAttachments(
                                target.id,
                                currentPlan.attachments
                            ) { completed, total ->
                                _migrationState.value = MdbxMigrationState.Running(
                                    sourceDatabaseId,
                                    normalizedTargetName,
                                    MdbxMigrationStage.ATTACHMENTS,
                                    completed,
                                    total
                                )
                            }

                            _migrationState.value = MdbxMigrationState.Running(
                                sourceDatabaseId,
                                normalizedTargetName,
                                MdbxMigrationStage.VERIFYING,
                                0,
                                1
                            )
                            val verification = mdbx2Repository.verifyMigration(
                                target.id,
                                currentPlan,
                                targetFolderIds
                            )
                            checkSourceVaultUnchanged(source, sourceFingerprint)

                            _migrationState.value = MdbxMigrationState.Running(
                                sourceDatabaseId,
                                normalizedTargetName,
                                MdbxMigrationStage.IMPORTING,
                                0,
                                1
                            )
                            importEntriesFromVault(target.id)
                            databaseDao.updateProjectCount(target.id, verification.folderCount)
                            target to verification
                        }
                    )
                }
                invalidateMdbxViewCaches(result.first.id)
                _migrationState.value = MdbxMigrationState.Success(
                    sourceDatabaseId = sourceDatabaseId,
                    targetDatabaseId = result.first.id,
                    targetName = result.first.name,
                    verification = result.second
                )
            } catch (error: Throwable) {
                _migrationState.value = MdbxMigrationState.Error(
                    sourceDatabaseId = sourceDatabaseId,
                    message = error.message ?: "MDBX2 migration failed",
                    preview = preview
                )
            } finally {
                sensitivePlan?.clearAttachmentBlobs()
            }
        }
    }

    fun dismissMdbxMigration() {
        if (_migrationState.value !is MdbxMigrationState.Running) {
            _migrationState.value = MdbxMigrationState.Hidden
        }
    }

    private suspend fun buildMigrationPlan(databaseId: Long): MdbxMigrationPlan {
        val source = databaseDao.getDatabaseById(databaseId)
            ?: throw IllegalStateException("Source vault not found")
        check(source.engineTypeEnum == MdbxEngineType.KOTLIN_MDBX1) { "Only MDBX1 vaults require this upgrade" }
        val fingerprint = fingerprintSourceVault(source)
        // Deliberate read-only access: ordinary repository routing rejects MDBX1.
        val plan = MdbxMigrationPlanner.build(
            source = source,
            folders = legacyVaultStore.listFolders(databaseId),
            entries = legacyVaultStore.readStoredEntries(databaseId),
            attachments = legacyVaultStore.readStoredAttachments(databaseId)
        )
        try {
            checkSourceVaultUnchanged(source, fingerprint)
            return plan
        } catch (error: Throwable) {
            plan.clearAttachmentBlobs()
            throw error
        }
    }

    private suspend fun createMdbx2MigrationTarget(
        source: LocalMdbxDatabase,
        name: String,
        password: String,
        folderCount: Int
    ): LocalMdbxDatabase {
        val vaultFile = mdbx2Repository.createInitializedVaultFile(source.tigaModeEnum, password)
        val target = LocalMdbxDatabase(
            name = name,
            filePath = vaultFile.absolutePath,
            storageLocation = MdbxStorageLocation.INTERNAL.name,
            sourceType = MdbxSourceType.LOCAL_INTERNAL.name,
            engineType = MdbxEngineType.RUST_MDBX2.name,
            tigaMode = source.tigaModeEnum.name,
            encryptedPassword = securityManager.encryptData(normalizeMdbxPassword(password)),
            unlockMethod = MdbxUnlockMethod.MASTER_PASSWORD.storedValue,
            kdfProfile = "argon2id-mdbx2",
            description = "Migrated from MDBX1: ${source.name}",
            projectCount = folderCount,
            workingCopyPath = vaultFile.absolutePath,
            cacheCopyPath = vaultFile.absolutePath,
            isOfflineAvailable = true,
            lastSyncStatus = MdbxSyncStatus.LOCAL_ONLY.name
        )
        return try {
            val targetId = databaseDao.insertDatabase(target)
            check(targetId > 0L) { "Unable to register the MDBX2 target vault" }
            target.copy(id = targetId)
        } catch (error: Throwable) {
            val cleaned = mdbx2Repository.deleteOwnedVaultFile(vaultFile)
            if (!cleaned) {
                error.addSuppressed(IllegalStateException("Unable to clean the target vault file"))
            }
            throw error
        }
    }

    private fun fingerprintSourceVault(source: LocalMdbxDatabase): ByteArray {
        val path = source.workingCopyPath?.takeIf(String::isNotBlank)
            ?: source.cacheCopyPath?.takeIf(String::isNotBlank)
            ?: source.filePath.takeIf {
                source.sourceTypeEnum == MdbxSourceType.LOCAL_INTERNAL
            }
        val file = path?.let { File(it).let { candidate ->
            if (candidate.isAbsolute) candidate else File(context.filesDir, it)
        } }
        check(file?.isFile == true) { strings.get(R.string.mdbx_legacy_local_copy_required) }
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest()
    }

    private fun checkSourceVaultUnchanged(source: LocalMdbxDatabase, before: ByteArray?) {
        if (before == null) return
        val after = fingerprintSourceVault(source)
        check(after != null && before.contentEquals(after)) {
            "Source vault changed during migration; the target was discarded"
        }
    }

    private fun MdbxMigrationPlan.clearAttachmentBlobs() {
        attachments.forEach { it.attachment.blob.fill(0) }
    }

    internal suspend fun prepareLanSyncArtifacts(databaseId: Long, directory: File, includeBootstrap: Boolean): String =
        mdbx2Repository.prepareLanSyncArtifacts(databaseId, directory, includeBootstrap)

    internal suspend fun refreshDeviceSyncProjection(databaseId: Long) {
        importEntriesFromVault(databaseId)
        refreshAfterNativeManagement(databaseId)
    }

    internal suspend fun applyLanSyncArtifacts(databaseId: Long, directory: File): Int {
        val bundle = File(directory, "changes.mdbxsync")
        if (!bundle.isFile) return 0 // A first-time receiver has no local history to send back.
        return try { mdbx2Repository.applyLanSyncFile(databaseId, bundle) }
        finally { withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { refreshManagerProjection(databaseId) } }
    }

    internal suspend fun importLanSyncVault(directory: File, password: String, name: String): Pair<Long, Int> = withContext(Dispatchers.IO) {
        require(password.isNotBlank()) { "A vault password is required" }
        val vaultDirectory = File(context.filesDir, "mdbx").apply { check(mkdirs() || isDirectory) }
        val workingCopy = File(vaultDirectory, "lan-${UUID.randomUUID()}.mdbx")
        File(directory, "vault.mdbx").copyTo(workingCopy, overwrite = false)
        var databaseId: Long? = null
        try {
            val credential = buildCredential(MdbxUnlockMethod.MASTER_PASSWORD, password, null)
            val mode = mdbx2Repository.validateVaultFile(workingCopy, credential)
            val id = databaseDao.insertDatabase(LocalMdbxDatabase(
                name = name.trim().ifBlank { "LAN vault" }, filePath = workingCopy.absolutePath,
                storageLocation = MdbxStorageLocation.INTERNAL.name, sourceType = MdbxSourceType.LOCAL_INTERNAL.name,
                engineType = MdbxEngineType.RUST_MDBX2.name, tigaMode = mode.name,
                encryptedPassword = protectMdbxCredential(mode, credential),
                unlockMethod = MdbxUnlockMethod.MASTER_PASSWORD.storedValue, kdfProfile = "argon2id-mdbx2",
                workingCopyPath = workingCopy.absolutePath, cacheCopyPath = workingCopy.absolutePath,
                isOfflineAvailable = true, lastSyncStatus = MdbxSyncStatus.LOCAL_ONLY.name
            ))
            databaseId = id
            val conflicts = mdbx2Repository.applyLanSyncFile(id, File(directory, "changes.mdbxsync"))
            refreshManagerProjection(id)
            id to conflicts
        } catch (error: Throwable) {
            databaseId?.let { id -> runCatching { clearImportedEntries(id) }; runCatching { databaseDao.deleteDatabaseById(id) } }
            runCatching { mdbx2Repository.deleteOwnedVaultFile(workingCopy) }
            throw error
        }
    }

    fun importLocalVault(
        sourceUri: Uri,
        name: String?,
        masterPassword: String,
        unlockMethod: MdbxUnlockMethod,
        keyFile: MdbxKeyFileSelection?,
        tigaMode: MdbxTigaMode,
        description: String?
    ) {
        viewModelScope.launch {
            _operationState.value = OperationState.Loading("Opening local MDBX vault...")

            try {
                withContext(Dispatchers.IO) {
                    val sourceName = queryDisplayName(sourceUri) ?: "imported-${UUID.randomUUID()}.mdbx"
                    val displayName = name?.trim()?.takeIf { it.isNotBlank() }
                        ?: remoteVaultDisplayName(sourceName)
                    val fileName = if (sourceName.endsWith(".mdbx", ignoreCase = true)) {
                        sourceName
                    } else {
                        "$displayName.mdbx"
                    }

                    // Take persistent URI permissions (read + write)
                    runCatching {
                        context.contentResolver.takePersistableUriPermission(
                            sourceUri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        )
                    }.onFailure { error ->
                        android.util.Log.w("MdbxViewModel", "Persistable permission not granted", error)
                    }

                    val mdbx2Candidate = mdbx2Repository.copyExternalDocumentToOwnedFile(sourceUri)
                    val format = runCatching {
                        mdbx2Repository.inspectVaultFormat(mdbx2Candidate)
                    }.getOrNull()
                    // Kotlin and Rust v1 files share a marker but use different folder schemas.
                    val nativeFormat = when (format) {
                        "MDBX-2", "MDBX-3" -> true
                        "MDBX-1", "MDBX-1-DRAFT" -> mdbx2Repository.hasNativeProjectSchema(mdbx2Candidate)
                        else -> false
                    }
                    if (nativeFormat) {
                        importMdbx2LocalVault(
                            sourceUri = sourceUri,
                            displayName = displayName,
                            workingCopy = mdbx2Candidate,
                            masterPassword = masterPassword,
                            unlockMethod = unlockMethod,
                            keyFile = keyFile,
                            tigaMode = tigaMode,
                            description = description
                        )
                        return@withContext
                    }
                    mdbx2Repository.deleteOwnedVaultFile(mdbx2Candidate)

                    // Verify source file is readable
                    val sourceBytes = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                        input.readBytes()
                    } ?: throw IllegalArgumentException("Unable to read selected MDBX file")

                    // Write working copy and verify
                    val vaultDir = File(context.filesDir, "mdbx")
                    check(vaultDir.mkdirs() || vaultDir.exists()) {
                        "Unable to create MDBX directory"
                    }
                    val workingCopy = File(vaultDir, "${UUID.randomUUID()}-$fileName")
                    workingCopy.writeBytes(sourceBytes)
                    if (workingCopy.length() != sourceBytes.size.toLong()) {
                        workingCopy.delete()
                        throw IllegalArgumentException(
                            "File copy verification failed: source=${sourceBytes.size} bytes, copy=${workingCopy.length()} bytes"
                        )
                    }

                    // Validate and detect actual Tiga mode from existing vault
                    try {
                        legacyVaultStore.validateExistingVaultFile(workingCopy)
                    } catch (e: Exception) {
                        workingCopy.delete()
                        throw e
                    }
                    val detectedMode = legacyVaultStore.readTigaModeFromVaultFile(workingCopy)
                    val detectedUnlockMethod = legacyVaultStore.readUnlockMethodFromVaultFile(workingCopy)
                    val credential = buildCredential(detectedUnlockMethod, masterPassword, keyFile)
                    legacyVaultStore.validateVaultCredentialFile(workingCopy, credential)
                    legacyVaultStore.prepareVaultForOfficialMdbx1(workingCopy, credential, detectedMode)

                    val encryptedMasterPassword =
                        masterPassword.takeIf { credential.requiresPassword() }
                            ?.let { securityManager.encryptData(normalizeMdbxPassword(it)) }
                    databaseDao.insertDatabase(
                        LocalMdbxDatabase(
                            name = displayName,
                            filePath = sourceUri.toString(),
                            storageLocation = MdbxStorageLocation.EXTERNAL.name,
                            sourceType = MdbxSourceType.LOCAL_EXTERNAL.name,
                            sourceId = null,
                            tigaMode = detectedMode.name,
                            encryptedPassword = encryptedMasterPassword,
                            unlockMethod = detectedUnlockMethod.storedValue,
                            kdfProfile = "pbkdf2-sha256",
                            keyFileName = keyFile?.name,
                            keyFileUri = keyFile?.uri,
                            keyFileFingerprint = keyFile?.fingerprint,
                            description = description,
                            lastSyncedAt = System.currentTimeMillis(),
                            workingCopyPath = workingCopy.absolutePath,
                            cacheCopyPath = workingCopy.absolutePath,
                            isOfflineAvailable = true,
                            lastSyncStatus = MdbxSyncStatus.IN_SYNC.name
                        )
                    ).also { databaseId ->
                        prepareMdbx2Migration(databaseId)
                    }
                }

                _operationState.value = OperationState.Success("Local MDBX vault opened")
            } catch (e: Exception) {
                _operationState.value = OperationState.Error(
                    "Failed to open local vault: ${e.message ?: "unknown error"}"
                )
            }
        }
    }

    fun createWebDavVault(
        name: String,
        masterPassword: String,
        unlockMethod: MdbxUnlockMethod,
        keyFile: MdbxKeyFileSelection?,
        tigaMode: MdbxTigaMode,
        serverUrl: String,
        username: String,
        webDavPassword: String,
        remoteDirectoryPath: String?,
        description: String?,
        engineType: MdbxEngineType = MdbxEngineType.RUST_MDBX2
    ) {
        if (engineType != MdbxEngineType.RUST_MDBX2) {
            _operationState.value = OperationState.Error(strings.get(R.string.mdbx_legacy_creation_disabled))
            return
        }
        viewModelScope.launch {
            _operationState.value = OperationState.Loading("Creating MDBX vault on WebDAV...")

            try {
                withContext(Dispatchers.IO) {
                    createMdbx2WebDavVault(
                        name = name,
                        masterPassword = masterPassword,
                        unlockMethod = unlockMethod,
                        keyFile = keyFile,
                        tigaMode = tigaMode,
                        serverUrl = serverUrl,
                        username = username,
                        webDavPassword = webDavPassword,
                        remoteDirectoryPath = remoteDirectoryPath,
                        description = description
                    )
                }

                _operationState.value = OperationState.Success(
                    "MDBX vault \"$name\" created on WebDAV"
                )
            } catch (e: Exception) {
                _operationState.value = OperationState.Error(
                    "Failed to create vault: ${e.message ?: "unknown error"}"
                )
            }
        }
    }

    fun connectToExistingWebDavVault(
        masterPassword: String,
        unlockMethod: MdbxUnlockMethod,
        keyFile: MdbxKeyFileSelection?,
        tigaMode: MdbxTigaMode,
        serverUrl: String,
        username: String,
        webDavPassword: String,
        remoteFilePath: String,
        description: String?,
        engineType: MdbxEngineType = MdbxEngineType.RUST_MDBX2
    ) {
        val displayName = remoteVaultDisplayName(remoteFilePath)
        viewModelScope.launch {
            _operationState.value = OperationState.Loading("Connecting to remote MDBX vault...")

            try {
                withContext(Dispatchers.IO) {
                    if (engineType == MdbxEngineType.RUST_MDBX2) {
                        connectToMdbx2WebDavVault(
                            name = displayName,
                            masterPassword = masterPassword,
                            unlockMethod = unlockMethod,
                            keyFile = keyFile,
                            serverUrl = serverUrl,
                            username = username,
                            webDavPassword = webDavPassword,
                            remoteFilePath = remoteFilePath,
                            description = description
                        )
                        return@withContext
                    }
                    val fileSource = WebDavMdbxFileSource(serverUrl, username, webDavPassword, strings = strings)
                    fileSource.testConnection().getOrThrow()

                    val remoteBytes = fileSource.readFile(remoteFilePath)

                    val vaultDir = File(context.filesDir, "mdbx")
                    check(vaultDir.mkdirs() || vaultDir.exists()) {
                        "Unable to create MDBX directory"
                    }
                    val localFile = File(vaultDir, "remote_${UUID.randomUUID()}.mdbx")
                    localFile.writeBytes(remoteBytes)

                    legacyVaultStore.validateExistingVaultFile(localFile)
                    val detectedMode = legacyVaultStore.readTigaModeFromVaultFile(localFile)
                    val detectedUnlockMethod = legacyVaultStore.readUnlockMethodFromVaultFile(localFile)
                    val credential = buildCredential(detectedUnlockMethod, masterPassword, keyFile)
                    legacyVaultStore.validateVaultCredentialFile(localFile, credential)
                    legacyVaultStore.prepareVaultForOfficialMdbx1(localFile, credential, detectedMode)

                    val remoteParentPath = WebDavKeePassFileSource.parentPathOf(remoteFilePath, strings = strings)

                    val encryptedUsername = securityManager.encryptData(username)
                    val encryptedPassword = securityManager.encryptData(webDavPassword)

                    val sourceId = remoteSourceDao.insertSource(
                        MdbxRemoteSource(
                            displayName = displayName,
                            remotePath = remoteFilePath,
                            remoteParentPath = remoteParentPath,
                            baseUrl = serverUrl.trim().trimEnd('/'),
                            usernameEncrypted = encryptedUsername,
                            passwordEncrypted = encryptedPassword
                        )
                    )

                    val encryptedMasterPassword =
                        masterPassword.takeIf { credential.requiresPassword() }
                            ?.let { securityManager.encryptData(normalizeMdbxPassword(it)) }
                    databaseDao.insertDatabase(
                        LocalMdbxDatabase(
                            name = displayName,
                            filePath = remoteFilePath,
                            storageLocation = MdbxStorageLocation.REMOTE_WEBDAV.name,
                            sourceType = MdbxSourceType.REMOTE_WEBDAV.name,
                            sourceId = sourceId,
                            tigaMode = detectedMode.name,
                            encryptedPassword = encryptedMasterPassword,
                            unlockMethod = detectedUnlockMethod.storedValue,
                            kdfProfile = "pbkdf2-sha256",
                            keyFileName = keyFile?.name,
                            keyFileUri = keyFile?.uri,
                            keyFileFingerprint = keyFile?.fingerprint,
                            description = description,
                            lastSyncedAt = System.currentTimeMillis(),
                            workingCopyPath = localFile.absolutePath,
                            cacheCopyPath = localFile.absolutePath,
                            isOfflineAvailable = true,
                            lastSyncStatus = MdbxSyncStatus.IN_SYNC.name
                        )
                    ).also { databaseId ->
                        prepareMdbx2Migration(databaseId)
                    }
                }

                _operationState.value = OperationState.Success(
                    "Connected to remote MDBX vault \"$displayName\""
                )
            } catch (e: Exception) {
                _operationState.value = OperationState.Error(
                    "Failed to connect to remote vault: ${e.message ?: "unknown error"}"
                )
            }
        }
    }

    private fun remoteVaultDisplayName(remoteFilePath: String): String {
        val fileName = remoteFilePath
            .trim()
            .trimEnd('/')
            .substringAfterLast('/')
        return if (fileName.endsWith(".mdbx", ignoreCase = true)) {
            fileName.dropLast(5)
        } else {
            fileName
        }.ifBlank { "MDBX Vault" }
    }

    private suspend fun normalizeExistingRemoteVaultNames() {
        databaseDao.getAllDatabasesSnapshot()
            .filter { database ->
                database.sourceTypeEnum == MdbxSourceType.REMOTE_WEBDAV ||
                    database.sourceTypeEnum == MdbxSourceType.REMOTE_ONEDRIVE ||
                    database.sourceTypeEnum == MdbxSourceType.REMOTE_GOOGLE_DRIVE
            }
            .forEach { database ->
                val displayName = remoteVaultDisplayName(database.filePath)
                if (database.name != displayName) {
                    databaseDao.updateDatabase(database.copy(name = displayName))
                }
                database.sourceId?.let { sourceId ->
                    remoteSourceDao.getSourceById(sourceId)?.let { source ->
                        if (source.displayName != displayName) {
                            remoteSourceDao.updateSource(
                                source.copy(
                                    displayName = displayName,
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        }
                    }
                }
            }
    }

    data class OneDriveMdbxDirectoryListing(
        val currentPath: String,
        val entries: List<FileSourceEntry>
    )

    suspend fun listOneDriveMdbxDirectory(
        accountId: String,
        currentPath: String?
    ): Result<OneDriveMdbxDirectoryListing> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedPath = OneDriveKeePassFileSource.normalizeOptionalRemotePath(currentPath)
            val entries = OneDriveMdbxFileSource(context, accountId).listDirectory(normalizedPath)
            OneDriveMdbxDirectoryListing(
                currentPath = normalizedPath,
                entries = entries
            )
        }
    }

    fun createOneDriveVault(
        name: String,
        masterPassword: String,
        unlockMethod: MdbxUnlockMethod,
        keyFile: MdbxKeyFileSelection?,
        tigaMode: MdbxTigaMode,
        accountId: String,
        accountLabel: String,
        directoryPath: String?,
        description: String?,
        engineType: MdbxEngineType = MdbxEngineType.RUST_MDBX2,
        googleParentId: String? = null
    ) {
        if (engineType != MdbxEngineType.RUST_MDBX2) {
            _operationState.value = OperationState.Error(strings.get(R.string.mdbx_legacy_creation_disabled))
            return
        }
        val provider = if (googleParentId != null) "Google Drive" else "OneDrive"
        viewModelScope.launch {
            _operationState.value = OperationState.Loading("Creating MDBX vault on $provider...")

            try {
                withContext(Dispatchers.IO) {
                    createMdbx2OneDriveVault(
                        name = name,
                        masterPassword = masterPassword,
                        unlockMethod = unlockMethod,
                        keyFile = keyFile,
                        tigaMode = tigaMode,
                        accountId = accountId,
                        directoryPath = directoryPath,
                        description = description,
                        googleParentId = googleParentId
                    )
                }

                _operationState.value = OperationState.Success(
                    "MDBX vault \"$name\" created on $provider"
                )
            } catch (e: Exception) {
                _operationState.value = OperationState.Error(
                    "Failed to create vault on $provider: ${e.message ?: "unknown error"}"
                )
            }
        }
    }

    fun connectToOneDriveVault(
        masterPassword: String,
        unlockMethod: MdbxUnlockMethod,
        keyFile: MdbxKeyFileSelection?,
        tigaMode: MdbxTigaMode,
        accountId: String,
        accountLabel: String,
        remoteFilePath: String,
        description: String?,
        engineType: MdbxEngineType = MdbxEngineType.RUST_MDBX2,
        googleParentId: String? = null,
        googleFileId: String? = null
    ) {
        val displayName = remoteVaultDisplayName(remoteFilePath)
        val provider = if (googleParentId != null) "Google Drive" else "OneDrive"
        val session = if (takagi.ru.monica.BuildConfig.DRIVE_SYNC_LAB && googleParentId != null &&
            googleFileId != null && engineType == MdbxEngineType.RUST_MDBX2) {
            DriveOpenSession()
        } else null
        val download = session?.let { driveSelection.claim(accountId, requireNotNull(googleFileId)) }
        viewModelScope.launch {
            _operationState.value = OperationState.Loading("Connecting to $provider MDBX vault...")

            try {
                withContext(Dispatchers.IO) {
                    if (engineType == MdbxEngineType.RUST_MDBX2) {
                        connectToMdbx2OneDriveVault(
                            name = displayName,
                            masterPassword = masterPassword,
                            unlockMethod = unlockMethod,
                            keyFile = keyFile,
                            accountId = accountId,
                            remoteFilePath = remoteFilePath,
                            description = description,
                            googleParentId = googleParentId, googleFileId = googleFileId,
                            selection = download?.await(), session = session
                        )
                        return@withContext
                    }
                    val vaultDir = File(context.filesDir, "mdbx")
                    check(vaultDir.mkdirs() || vaultDir.exists()) {
                        "Unable to create MDBX directory"
                    }
                    val localFile = File(vaultDir, "onedrive_${UUID.randomUUID()}.mdbx")
                    if (googleParentId != null) {
                        val files = GoogleDriveFiles(context, accountId)
                        requireNotNull(googleFileId)
                        check(files.child(googleParentId, remoteFilePath)?.id == googleFileId)
                        files.download(googleFileId, localFile)
                    } else {
                        val fileSource = OneDriveMdbxFileSource(context, accountId)
                        fileSource.testConnection().getOrThrow()
                        localFile.writeBytes(fileSource.readFile(remoteFilePath))
                    }

                    legacyVaultStore.validateExistingVaultFile(localFile)
                    val detectedMode = legacyVaultStore.readTigaModeFromVaultFile(localFile)
                    val detectedUnlockMethod = legacyVaultStore.readUnlockMethodFromVaultFile(localFile)
                    val credential = buildCredential(detectedUnlockMethod, masterPassword, keyFile)
                    legacyVaultStore.validateVaultCredentialFile(localFile, credential)
                    legacyVaultStore.prepareVaultForOfficialMdbx1(localFile, credential, detectedMode)

                    val remoteParentPath = OneDriveKeePassFileSource.parentPathOf(remoteFilePath, strings = strings)

                    val encryptedAccountId = securityManager.encryptData(accountId)
                    val encryptedAccessToken = if (googleParentId == null) securityManager.encryptData(
                        requireNotNull(OneDriveAuthManager(context).acquireAccessToken(accountId).accessToken)
                    ) else null

                    val sourceId = remoteSourceDao.insertSource(
                        MdbxRemoteSource(
                            displayName = displayName,
                            remotePath = remoteFilePath,
                            remoteParentPath = googleParentId ?: remoteParentPath,
                            baseUrl = null,
                            usernameEncrypted = if (googleParentId == null) encryptedAccountId else securityManager.encryptData(
                                GoogleMdbxBinding(accountId, googleParentId, requireNotNull(googleFileId), "").encode()),
                            passwordEncrypted = encryptedAccessToken
                        )
                    )

                    val encryptedMasterPassword =
                        masterPassword.takeIf { credential.requiresPassword() }
                            ?.let { securityManager.encryptData(normalizeMdbxPassword(it)) }
                    databaseDao.insertDatabase(
                        LocalMdbxDatabase(
                            name = displayName,
                            filePath = remoteFilePath,
                            storageLocation = MdbxStorageLocation.REMOTE_WEBDAV.name,
                            sourceType = if (googleParentId != null) MdbxSourceType.REMOTE_GOOGLE_DRIVE.name else MdbxSourceType.REMOTE_ONEDRIVE.name,
                            sourceId = sourceId,
                            tigaMode = detectedMode.name,
                            encryptedPassword = encryptedMasterPassword,
                            unlockMethod = detectedUnlockMethod.storedValue,
                            kdfProfile = "pbkdf2-sha256",
                            keyFileName = keyFile?.name,
                            keyFileUri = keyFile?.uri,
                            keyFileFingerprint = keyFile?.fingerprint,
                            description = description,
                            lastSyncedAt = System.currentTimeMillis(),
                            workingCopyPath = localFile.absolutePath,
                            cacheCopyPath = localFile.absolutePath,
                            isOfflineAvailable = true,
                            lastSyncStatus = MdbxSyncStatus.IN_SYNC.name
                        )
                    ).also { databaseId ->
                        prepareMdbx2Migration(databaseId)
                    }
                }

                _operationState.value = OperationState.Success(
                    "Connected to $provider MDBX vault \"$displayName\""
                )
            } catch (e: Exception) {
                _operationState.value = OperationState.Error(
                    "Failed to connect to $provider vault: ${e.message ?: "unknown error"}"
                )
            }
        }
    }

    private fun webDavVaultCredential(
        unlockMethod: MdbxUnlockMethod, masterPassword: String, keyFile: MdbxKeyFileSelection?
    ): MdbxVaultCredential {
        require(unlockMethod != MdbxUnlockMethod.DEVICE_KEY)
        val credential = buildCredential(unlockMethod, masterPassword, keyFile)
        require(!credential.requiresPassword() || !credential.password.isNullOrBlank()) {
            strings.get(R.string.error_password_required)
        }
        require(!credential.requiresKeyFile() || (keyFile != null && !keyFile.uri.isNullOrBlank() && keyFile.bytes.isNotEmpty())) {
            strings.get(R.string.mdbx_ui_key_file_read_error)
        }
        return credential
    }

    private suspend fun createMdbx2WebDavVault(
        name: String,
        masterPassword: String,
        unlockMethod: MdbxUnlockMethod,
        keyFile: MdbxKeyFileSelection?,
        tigaMode: MdbxTigaMode,
        serverUrl: String,
        username: String,
        webDavPassword: String,
        remoteDirectoryPath: String?,
        description: String?
    ) {
        require(tigaMode != MdbxTigaMode.GLITTER) {
            strings.get(R.string.mdbx_client_mode_unsupported)
        }
        val credential = webDavVaultCredential(unlockMethod, masterPassword, keyFile)
        val normalizedDir = WebDavKeePassFileSource.normalizeOptionalRemotePath(remoteDirectoryPath)
        val displayName = name.trim().ifBlank { throw IllegalArgumentException("Vault name cannot be empty") }
        val remoteFileName = if (displayName.endsWith(".mdbx", ignoreCase = true)) {
            displayName
        } else {
            "$displayName.mdbx"
        }
        val remotePath = MdbxRemoteSyncPaths.normalizePath(
            WebDavKeePassFileSource.buildChildPath(normalizedDir, remoteFileName, strings = strings)
        )
        val transport = WebDavMdbxRemoteTransport(serverUrl, username, webDavPassword, strings = strings)
        val encryptedMasterPassword = protectMdbxCredential(tigaMode, credential)
        val localVaultFile = mdbx2Repository.createInitializedVaultFile(tigaMode, credential)
        val sourceId = remoteSourceDao.insertSource(
            MdbxRemoteSource(
                displayName = displayName,
                remotePath = remotePath,
                remoteParentPath = normalizedDir.ifBlank { null },
                baseUrl = serverUrl.trim().trimEnd('/'),
                usernameEncrypted = securityManager.encryptData(username),
                passwordEncrypted = securityManager.encryptData(webDavPassword)
            )
        )
        val databaseId = databaseDao.insertDatabase(
            LocalMdbxDatabase(
                name = displayName,
                filePath = remotePath,
                storageLocation = MdbxStorageLocation.REMOTE_WEBDAV.name,
                sourceType = MdbxSourceType.REMOTE_WEBDAV.name,
                sourceId = sourceId,
                engineType = MdbxEngineType.RUST_MDBX2.name,
                tigaMode = tigaMode.name,
                encryptedPassword = encryptedMasterPassword,
                unlockMethod = unlockMethod.storedValue,
                keyFileName = keyFile?.name,
                keyFileUri = keyFile?.uri,
                keyFileFingerprint = keyFile?.fingerprint,
                kdfProfile = "argon2id",
                description = description,
                workingCopyPath = localVaultFile.absolutePath,
                cacheCopyPath = localVaultFile.absolutePath,
                isOfflineAvailable = true,
                lastSyncStatus = MdbxSyncStatus.SYNCING.name
            )
        )
        try {
            val bootstrap = mdbx2RemoteSyncCoordinator.publishBootstrap(databaseId, remotePath, transport)
            importEntriesFromVault(databaseId)
            mdbx2Repository.completeRemoteSync(databaseId, Mdbx2RemoteSyncReport(
                vaultId = bootstrap.vaultId, publishedCheckpoint = bootstrap.checkpoint))
        } catch (error: Throwable) {
            cleanupFailedMdbx2RemoteDatabase(databaseId, sourceId, localVaultFile)
            throw error
        }
    }

    private suspend fun connectToMdbx2WebDavVault(
        name: String,
        masterPassword: String,
        unlockMethod: MdbxUnlockMethod,
        keyFile: MdbxKeyFileSelection?,
        serverUrl: String,
        username: String,
        webDavPassword: String,
        remoteFilePath: String,
        description: String?
    ) {
        val credential = webDavVaultCredential(unlockMethod, masterPassword, keyFile)
        val displayName = name.trim().ifBlank { throw IllegalArgumentException("Vault name cannot be empty") }
        val normalizedRemotePath = MdbxRemoteSyncPaths.normalizePath(remoteFilePath)
        val transport = WebDavMdbxRemoteTransport(serverUrl, username, webDavPassword, strings = strings)
        val localVaultFile = File(
            File(context.filesDir, "mdbx2").also { check(it.exists() || it.mkdirs()) },
            "remote_${UUID.randomUUID()}.mdbx"
        )
        val detectedMode = mdbx2Repository.downloadRemoteVaultFile(localVaultFile, credential) { destination ->
            mdbx2RemoteSyncCoordinator.downloadBootstrapTo(normalizedRemotePath, transport, destination)
        }
        val protectedCredential = protectMdbxCredential(detectedMode, credential)
        val sourceId = remoteSourceDao.insertSource(
            MdbxRemoteSource(
                displayName = displayName,
                remotePath = normalizedRemotePath,
                remoteParentPath = normalizedRemotePath.substringBeforeLast('/', "").ifBlank { null },
                baseUrl = serverUrl.trim().trimEnd('/'),
                usernameEncrypted = securityManager.encryptData(username),
                passwordEncrypted = securityManager.encryptData(webDavPassword)
            )
        )
        val databaseId = databaseDao.insertDatabase(
            LocalMdbxDatabase(
                name = displayName,
                filePath = normalizedRemotePath,
                storageLocation = MdbxStorageLocation.REMOTE_WEBDAV.name,
                sourceType = MdbxSourceType.REMOTE_WEBDAV.name,
                sourceId = sourceId,
                engineType = MdbxEngineType.RUST_MDBX2.name,
                tigaMode = detectedMode.name,
                encryptedPassword = protectedCredential,
                unlockMethod = unlockMethod.storedValue,
                keyFileName = keyFile?.name,
                keyFileUri = keyFile?.uri,
                keyFileFingerprint = keyFile?.fingerprint,
                kdfProfile = "argon2id",
                description = description,
                workingCopyPath = localVaultFile.absolutePath,
                cacheCopyPath = localVaultFile.absolutePath,
                isOfflineAvailable = true,
                lastSyncStatus = MdbxSyncStatus.SYNCING.name
            )
        )
        try {
            // Opening the file through the Rust session validates both the
            // password and the authenticated vault identity before we commit
            // the bootstrap cursor.
            mdbx2Repository.withVaultForSync(databaseId) { _, vault -> vault.info() }
            mdbx2RemoteSyncCoordinator.registerDownloadedBootstrap(databaseId, normalizedRemotePath)
            val report = mdbx2RemoteSyncCoordinator.synchronize(databaseId, normalizedRemotePath, transport)
            importEntriesFromVault(databaseId)
            mdbx2Repository.completeRemoteSync(databaseId, report)
        } catch (error: Throwable) {
            cleanupFailedMdbx2RemoteDatabase(databaseId, sourceId, localVaultFile)
            throw error
        }
    }

    private suspend fun createMdbx2OneDriveVault(
        name: String,
        masterPassword: String,
        unlockMethod: MdbxUnlockMethod,
        keyFile: MdbxKeyFileSelection?,
        tigaMode: MdbxTigaMode,
        accountId: String,
        directoryPath: String?,
        description: String?,
        googleParentId: String?
    ) = kotlinx.coroutines.supervisorScope<Unit> {
        require(tigaMode != MdbxTigaMode.GLITTER) {
            strings.get(R.string.mdbx_client_mode_unsupported)
        }
        require(masterPassword.isNotBlank()) { "MDBX2 requires a master password" }
        val normalizedDir = if (googleParentId != null) "" else OneDriveKeePassFileSource.normalizeOptionalRemotePath(directoryPath)
        val displayName = name.trim().ifBlank { throw IllegalArgumentException("Vault name cannot be empty") }
        val remoteFileName = if (displayName.endsWith(".mdbx", ignoreCase = true)) displayName else "$displayName.mdbx"
        val remotePath = MdbxRemoteSyncPaths.normalizePath(
            OneDriveKeePassFileSource.buildChildPath(normalizedDir, remoteFileName, strings = strings)
        )
        val drive = googleParentId?.let { parent -> GoogleDriveMdbxRemoteTransport(
            GoogleDriveFiles(context, accountId), accountId, parent, remotePath, null, null, creating = true,
            driveLab = takagi.ru.monica.BuildConfig.DRIVE_SYNC_LAB) }
        val transport = drive ?: OneDriveMdbxRemoteTransport(context, accountId)
        if (drive == null) transport.testConnection()
        val credential = buildCredential(unlockMethod, masterPassword, keyFile)
        val protectedCredential = protectMdbxCredential(tigaMode, credential)
        drive?.prepareCreation(this)
        val localVaultFile = mdbx2Repository.createInitializedVaultFile(tigaMode, credential)
        val encryptedToken = if (drive == null) securityManager.encryptData(
            requireNotNull(OneDriveAuthManager(context).acquireAccessToken(accountId).accessToken)) else null
        val sourceId = remoteSourceDao.insertSource(
            MdbxRemoteSource(
                displayName = displayName,
                remotePath = remotePath,
                remoteParentPath = normalizedDir.ifBlank { null },
                baseUrl = null,
                usernameEncrypted = securityManager.encryptData(accountId),
                passwordEncrypted = encryptedToken
            )
        )
        val databaseId = databaseDao.insertDatabase(
            LocalMdbxDatabase(
                name = displayName,
                filePath = remotePath,
                storageLocation = MdbxStorageLocation.REMOTE_WEBDAV.name,
                sourceType = if (drive == null) MdbxSourceType.REMOTE_ONEDRIVE.name else MdbxSourceType.REMOTE_GOOGLE_DRIVE.name,
                sourceId = sourceId,
                engineType = MdbxEngineType.RUST_MDBX2.name,
                tigaMode = tigaMode.name,
                encryptedPassword = protectedCredential,
                unlockMethod = unlockMethod.storedValue,
                keyFileName = keyFile?.name,
                keyFileUri = keyFile?.uri,
                keyFileFingerprint = keyFile?.fingerprint,
                kdfProfile = "argon2id",
                description = description,
                workingCopyPath = localVaultFile.absolutePath,
                cacheCopyPath = localVaultFile.absolutePath,
                isOfflineAvailable = true,
                lastSyncStatus = MdbxSyncStatus.SYNCING.name
            )
        )
        try {
            val bootstrap = mdbx2RemoteSyncCoordinator.publishBootstrap(databaseId, remotePath, transport)
            if (drive != null) {
                val registered = requireNotNull(remoteSourceDao.getSourceById(sourceId))
                remoteSourceDao.updateSource(registered.copy(usernameEncrypted = securityManager.encryptData(drive.binding().encode())))
            }
            importEntriesFromVault(databaseId)
            mdbx2Repository.completeRemoteSync(databaseId, Mdbx2RemoteSyncReport(
                vaultId = bootstrap.vaultId, publishedCheckpoint = bootstrap.checkpoint))
        } catch (error: Throwable) {
            cleanupFailedMdbx2RemoteDatabase(databaseId, sourceId, localVaultFile)
            throw error
        }
    }

    private suspend fun connectToMdbx2OneDriveVault(
        name: String,
        masterPassword: String,
        unlockMethod: MdbxUnlockMethod,
        keyFile: MdbxKeyFileSelection?,
        accountId: String,
        remoteFilePath: String,
        description: String?,
        googleParentId: String?, googleFileId: String?,
        selection: takagi.ru.monica.utils.DriveCiphertext?,
        session: DriveOpenSession?,
    ) {
        fun checkSession() {
            check(session == null || session.current()) { strings.get(R.string.legacy_ui_vault_locked) }
        }
        checkSession()
        require(masterPassword.isNotBlank()) { "MDBX2 requires a master password" }
        val displayName = name.trim().ifBlank { throw IllegalArgumentException("Vault name cannot be empty") }
        val normalizedRemotePath = MdbxRemoteSyncPaths.normalizePath(remoteFilePath)
        val drive = googleParentId?.let { parent -> GoogleDriveMdbxRemoteTransport(
            GoogleDriveFiles(context, accountId), accountId, parent, normalizedRemotePath, requireNotNull(googleFileId), null,
            driveLab = takagi.ru.monica.BuildConfig.DRIVE_SYNC_LAB, selection = selection) }
        val transport = drive ?: OneDriveMdbxRemoteTransport(context, accountId)
        // The bootstrap download resolves the sidecar together with the selected file.
        if (drive == null) transport.testConnection()
        val localVaultFile = File(
            File(context.filesDir, "mdbx2").also { check(it.exists() || it.mkdirs()) },
            "onedrive_${UUID.randomUUID()}.mdbx"
        )
        val credential = buildCredential(unlockMethod, masterPassword, keyFile)
        val detectedMode = mdbx2Repository.downloadRemoteVaultFile(localVaultFile, credential) { destination ->
            mdbx2RemoteSyncCoordinator.downloadBootstrapTo(normalizedRemotePath, transport, destination)
            checkSession()
        }
        suspend fun register() = registerDownloadedCloudVault(displayName, normalizedRemotePath, accountId,
            drive, detectedMode, credential, unlockMethod, keyFile, description, localVaultFile)
        val (sourceId, databaseId) = if (session == null) register() else try {
            roomDatabase.withTransaction {
                checkSession()
                register().also { checkSession() }
            }
        } catch (error: Throwable) {
            withContext(kotlinx.coroutines.NonCancellable) { mdbx2Repository.deleteOwnedVaultFile(localVaultFile) }
            throw error
        }
        try {
            suspend fun initialize(remote: MdbxRemoteTransport): Mdbx2RemoteSyncReport {
                mdbx2Repository.withVaultForSync(databaseId) { _, vault -> vault.info() }
                mdbx2RemoteSyncCoordinator.registerDownloadedBootstrap(databaseId, normalizedRemotePath)
                checkSession()
                return mdbx2RemoteSyncCoordinator.synchronize(databaseId, normalizedRemotePath, remote)
            }
            val report = if (session != null && drive != null) drive.withInitialScan(::initialize) else initialize(transport)
            checkSession()
            importEntriesFromVault(databaseId)
            checkSession()
            mdbx2Repository.completeRemoteSync(databaseId, report)
        } catch (error: Throwable) {
            withContext(kotlinx.coroutines.NonCancellable) {
                cleanupFailedMdbx2RemoteDatabase(databaseId, sourceId, localVaultFile)
            }
            throw error
        }
    }

    private suspend fun registerDownloadedCloudVault(
        displayName: String, normalizedRemotePath: String, accountId: String, drive: GoogleDriveMdbxRemoteTransport?,
        detectedMode: MdbxTigaMode, credential: MdbxVaultCredential, unlockMethod: MdbxUnlockMethod,
        keyFile: MdbxKeyFileSelection?, description: String?, localVaultFile: File,
    ): Pair<Long, Long> {
        val protectedCredential = protectMdbxCredential(detectedMode, credential)
        val encryptedToken = if (drive == null) securityManager.encryptData(
            requireNotNull(OneDriveAuthManager(context).acquireAccessToken(accountId).accessToken)) else null
        val sourceId = remoteSourceDao.insertSource(
            MdbxRemoteSource(
                displayName = displayName,
                remotePath = normalizedRemotePath,
                remoteParentPath = normalizedRemotePath.substringBeforeLast('/', "").ifBlank { null },
                baseUrl = null,
                usernameEncrypted = securityManager.encryptData(drive?.binding()?.encode() ?: accountId),
                passwordEncrypted = encryptedToken
            )
        )
        val databaseId = databaseDao.insertDatabase(
            LocalMdbxDatabase(
                name = displayName,
                filePath = normalizedRemotePath,
                storageLocation = MdbxStorageLocation.REMOTE_WEBDAV.name,
                sourceType = if (drive == null) MdbxSourceType.REMOTE_ONEDRIVE.name else MdbxSourceType.REMOTE_GOOGLE_DRIVE.name,
                sourceId = sourceId,
                engineType = MdbxEngineType.RUST_MDBX2.name,
                tigaMode = detectedMode.name,
                encryptedPassword = protectedCredential,
                unlockMethod = unlockMethod.storedValue,
                keyFileName = keyFile?.name,
                keyFileUri = keyFile?.uri,
                keyFileFingerprint = keyFile?.fingerprint,
                kdfProfile = "argon2id",
                description = description,
                workingCopyPath = localVaultFile.absolutePath,
                cacheCopyPath = localVaultFile.absolutePath,
                isOfflineAvailable = true,
                lastSyncStatus = MdbxSyncStatus.SYNCING.name
            )
        )
        return sourceId to databaseId
    }

    private suspend fun cleanupFailedMdbx2RemoteDatabase(
        databaseId: Long,
        sourceId: Long,
        localVaultFile: File
    ) {
        // Remote Glitter is rejected before binding; failures here belong to supported modes.
        runCatching { mdbx2RemoteSyncCoordinator.clearLocalState(databaseId) }
        runCatching { databaseDao.deleteDatabaseById(databaseId) }
        runCatching { remoteSourceDao.deleteSourceById(sourceId) }
        runCatching { mdbx2Repository.deleteOwnedVaultFile(localVaultFile) }
    }

    /**
     * Push the working copy of an EXTERNAL vault back to its source URI,
     * so changes are visible in the user's synced folder.
     */
    fun syncExternalVault(databaseId: Long) {
        viewModelScope.launch {
            val database = withContext(Dispatchers.IO) { databaseDao.getDatabaseById(databaseId) }
            val requiredCapability = if (database?.sourceTypeEnum == MdbxSourceType.LOCAL_EXTERNAL) {
                MdbxCapability.EXTERNAL_STORAGE
            } else {
                MdbxCapability.REMOTE_SYNC
            }
            if (!requireCapability(databaseId, requiredCapability, "External sync")) {
                return@launch
            }
            _operationState.value = OperationState.Loading("Syncing vault to external location...")
            val result = runMdbxSyncThroughCoordinator(
                databaseId = databaseId,
                requestIdPrefix = "mdbx-external",
                trigger = SyncTrigger.MANUAL,
                priority = SyncPriority.MANUAL,
                mode = SyncMode.FOREGROUND
            )
            applyManualMdbxSyncResult(
                result = result,
                successMessage = "Vault synced to external location",
                failurePrefix = "Failed to sync vault"
            )
        }
    }

    fun syncVault(databaseId: Long) {
        viewModelScope.launch {
            if (!requireCapability(databaseId, MdbxCapability.REMOTE_SYNC, "Sync")) {
                return@launch
            }
            _operationState.value = OperationState.Loading("Syncing MDBX vault...")
            val result = runMdbxSyncThroughCoordinator(
                databaseId = databaseId,
                requestIdPrefix = "mdbx-manual",
                trigger = SyncTrigger.MANUAL,
                priority = SyncPriority.MANUAL,
                mode = SyncMode.FOREGROUND
            )
            applyManualMdbxSyncResult(
                result = result,
                successMessage = "MDBX vault synced",
                failurePrefix = "Failed to sync vault"
            )
        }
    }

    internal suspend fun syncAutomatically(databaseId: Long, localMutation: Boolean = false): SyncTaskAwaitResult<Unit> {
        if (!SessionManager.isUnlocked.value) return SyncTaskAwaitResult.Skipped("locked")
        val generation = SessionManager.lockGeneration.value
        val foreground = Mdbx2NativeReadSessions.foregroundSession.value
        val preferences = MdbxAutoSyncPreferences(context)
        val trigger = if (localMutation) SyncTrigger.LOCAL_MUTATION else SyncTrigger.WORKER_RECOVERY
        return runMdbxTaskThroughCoordinator(
            databaseId = databaseId,
            requestIdPrefix = "mdbx-auto",
            trigger = trigger,
            priority = SyncPriority.forTrigger(trigger),
            mode = SyncMode.SILENT,
            operationName = "sync"
        ) { queued ->
            fun authorized() = SessionManager.isUnlocked.value &&
                SessionManager.lockGeneration.value == generation && preferences.isEnabled(databaseId)
            fun inForeground() = foreground != null && foreground == Mdbx2NativeReadSessions.foregroundSession.value

            val current = databaseDao.getDatabaseById(databaseId) ?: return@runMdbxTaskThroughCoordinator
            if (!authorized() || !current.isRemoteSource() || current.sourceId != queued.sourceId ||
                !current.supports(MdbxCapability.REMOTE_SYNC)) return@runMdbxTaskThroughCoordinator
            // A save queued behind another upload may already be covered by its checkpoint.
            if (localMutation && (!inForeground() || current.lastSyncStatus == MdbxSyncStatus.IN_SYNC.name)) {
                return@runMdbxTaskThroughCoordinator
            }

            val source = MdbxOperationJournal.source(current)
            suspend fun pendingUpload(): LocalMdbxDatabase? {
                val latest = databaseDao.getDatabaseById(databaseId) ?: return null
                return latest.takeIf {
                    it.lastSyncStatus == MdbxSyncStatus.PENDING_UPLOAD.name && inForeground() &&
                        authorized() && MdbxOperationJournal.source(it) == source
                }
            }

            val status = try {
                synchronizeMdbx2Remote(current)
            } catch (failure: IOException) {
                if (!inForeground() || !authorized() || !canResumeMdbxUpload(failure)) throw failure
                // A lost reply requires a fresh check of the persisted segment on the server.
                delay(1_000)
                synchronizeMdbx2Remote(pendingUpload() ?: throw failure)
            }
            // Receiving a peer edit can produce a local merge after publication. Finish one
            // pending pass under the same coordinator lock even when WorkManager is in backoff.
            if (status == MdbxSyncStatus.PENDING_UPLOAD) {
                pendingUpload()?.let { synchronizeMdbx2Remote(it) }
            }
        }
    }

    fun autoSyncVisibleVault(databaseId: Long) {
        viewModelScope.launch {
            val database = withContext(Dispatchers.IO) {
                databaseDao.getDatabaseById(databaseId)
            }
            if (database?.isUsable != true) return@launch
            if (database.supports(MdbxCapability.REMOTE_SYNC) && database.isRemoteSource()) {
                takagi.ru.monica.workers.MdbxAutoSyncWorker.recover(context, database, visible = true)
                return@launch
            }
            if (_operationState.value is OperationState.Loading) return@launch
            if (!database.supports(MdbxCapability.REMOTE_SYNC)) {
                refreshSingleVaultState(databaseId)
                return@launch
            }
            if (database.sourceTypeEnum == MdbxSourceType.LOCAL_EXTERNAL &&
                database.engineTypeEnum == MdbxEngineType.RUST_MDBX2) {
                syncVisibleExternalVault(database)
                return@launch
            }
            val shouldSync =
                database.lastSyncStatus != MdbxSyncStatus.PENDING_UPLOAD.name &&
                database.sourceTypeEnum != MdbxSourceType.LOCAL_INTERNAL
            if (!shouldSync) {
                refreshSingleVaultState(databaseId)
                return@launch
            }
            val result = runMdbxSyncThroughCoordinator(
                databaseId = databaseId,
                requestIdPrefix = "mdbx-visible",
                trigger = SyncTrigger.PAGE_VISIBLE,
                priority = SyncPriority.PAGE_VISIBLE,
                mode = SyncMode.SILENT,
                throttleMs = VISIBLE_MDBX_AUTO_SYNC_THROTTLE_MS
            )
            if (result !is SyncTaskAwaitResult.Completed) {
                refreshSingleVaultState(databaseId)
            }
        }
    }

    private suspend fun syncVisibleExternalVault(database: LocalMdbxDatabase) {
        val authorize = runCatching { takagi.ru.monica.repository.mdbxAttachmentAuthorization() }
            .getOrNull() ?: return
        val id = database.id
        val pending = database.lastSyncStatus == MdbxSyncStatus.PENDING_UPLOAD.name
        val result = runMdbxTaskThroughCoordinator(
            databaseId = id,
            requestIdPrefix = "mdbx-visible",
            trigger = SyncTrigger.PAGE_VISIBLE,
            priority = SyncPriority.PAGE_VISIBLE,
            mode = SyncMode.SILENT,
            throttleMs = if (pending) 0L else VISIBLE_MDBX_AUTO_SYNC_THROTTLE_MS,
            operationName = "sync"
        ) {
            refreshExternalVault(database, authorize)
            val count = vaultStore.getPendingSyncCount(id)
            _pendingSyncCounts.update { it + (id to count) }
        }
        if (pending && (result is SyncTaskAwaitResult.Merged || result is SyncTaskAwaitResult.Skipped)) {
            takagi.ru.monica.workers.MdbxExternalPublishWorker.enqueue(context, id)
        }
    }

    private suspend fun refreshExternalVault(database: LocalMdbxDatabase, authorize: () -> Unit): Boolean {
        val id = database.id
        val queue = takagi.ru.monica.repository.MdbxExternalPublicationQueue(context, databaseDao, securityManager)
        var projectionStarted = false
        val complete = try {
            queue.refresh(database, authorize) {
                projectionStarted = true
                importEntriesFromVault(id)
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            // Keep the local list usable when the document provider is unavailable.
            if (!projectionStarted) runCatching {
                authorize()
                val current = checkNotNull(databaseDao.getDatabaseById(id))
                check(MdbxOperationJournal.source(current) == MdbxOperationJournal.source(database))
                importEntriesFromVault(id)
            }
            throw error
        }
        if (!complete) takagi.ru.monica.workers.MdbxExternalPublishWorker.enqueue(context, id)
        return complete
    }

    private suspend fun runMdbxSyncThroughCoordinator(
        databaseId: Long,
        requestIdPrefix: String,
        trigger: SyncTrigger,
        priority: SyncPriority,
        mode: SyncMode,
        throttleMs: Long = 0L
    ): SyncTaskAwaitResult<Unit> {
        return runMdbxTaskThroughCoordinator(
            databaseId = databaseId,
            requestIdPrefix = requestIdPrefix,
            trigger = trigger,
            priority = priority,
            mode = mode,
            throttleMs = throttleMs,
            operationName = "sync"
        ) {
            refreshVaultFromSource(databaseId)
            refreshSingleVaultState(databaseId)
        }
    }

    private suspend fun runMdbxPendingUploadThroughCoordinator(
        databaseId: Long,
        requestIdPrefix: String,
        trigger: SyncTrigger,
        priority: SyncPriority,
        mode: SyncMode
    ): SyncTaskAwaitResult<Unit> {
        return runMdbxTaskThroughCoordinator(
            databaseId = databaseId,
            requestIdPrefix = requestIdPrefix,
            trigger = trigger,
            priority = priority,
            mode = mode,
            operationName = "pending_upload"
        ) { database ->
            if (database.engineTypeEnum == MdbxEngineType.RUST_MDBX2 && database.isRemoteSource()) {
                refreshVaultFromSource(database.id)
            } else {
                vaultStore.flushPendingWorkingCopy(database.id)
            }
            refreshSingleVaultState(database.id)
        }
    }

    private suspend fun runMdbxTaskThroughCoordinator(
        databaseId: Long,
        requestIdPrefix: String,
        trigger: SyncTrigger,
        priority: SyncPriority,
        mode: SyncMode,
        throttleMs: Long = 0L,
        operationName: String,
        block: suspend (LocalMdbxDatabase) -> Unit
    ): SyncTaskAwaitResult<Unit> {
        val target = SyncTarget.MdbxVault(databaseId)
        val taskId = SyncDiagnostics.nextTaskId(requestIdPrefix)
        val targetLog = "mdbx:$databaseId"
        val triggerLog = trigger.name
        val database = withContext(Dispatchers.IO) {
            databaseDao.getDatabaseById(databaseId)
        }
        if (database == null) {
            SyncDiagnostics.skipped(
                taskId = taskId,
                target = targetLog,
                trigger = triggerLog,
                reason = "missing_vault"
            )
            return SyncTaskAwaitResult.Skipped("missing_vault")
        }
        if (!database.isUsable) return SyncTaskAwaitResult.Skipped("mdbx1_upgrade_required")
        if (database.isRemoteSource() && !database.supports(MdbxCapability.REMOTE_SYNC)) {
            return SyncTaskAwaitResult.Skipped("glitter_local_only")
        }

        val detail = "operation=$operationName source=${database.sourceType} status=${database.lastSyncStatus} throttleMs=$throttleMs"
        SyncDiagnostics.queued(taskId, targetLog, triggerLog, detail)
        val request = SyncRequest(
            requestId = taskId,
            target = target,
            trigger = trigger,
            createdAtMillis = System.currentTimeMillis(),
            priority = priority,
            mode = mode,
            throttleKey = target.stableKey,
            networkPolicy = database.mdbxSyncNetworkPolicy(),
            throttleMs = throttleMs
        )
        val result = SyncTaskRunner.requestAndAwait(request) {
            val startedAt = SyncDiagnostics.start(taskId, targetLog, triggerLog, detail)
            try {
                withContext(Dispatchers.IO) {
                    block(database)
                }
                SyncDiagnostics.success(taskId, targetLog, triggerLog, startedAt)
            } catch (error: Exception) {
                runCatching { refreshSingleVaultState(databaseId) }
                SyncDiagnostics.failed(taskId, targetLog, triggerLog, startedAt, error)
                throw error
            }
        }
        when (result) {
            is SyncTaskAwaitResult.Completed -> Unit
            is SyncTaskAwaitResult.Merged -> SyncDiagnostics.skipped(
                taskId = taskId,
                target = targetLog,
                trigger = triggerLog,
                reason = "merged"
            )
            is SyncTaskAwaitResult.Skipped -> SyncDiagnostics.skipped(
                taskId = taskId,
                target = targetLog,
                trigger = triggerLog,
                reason = result.reason
            )
            is SyncTaskAwaitResult.Blocked -> SyncDiagnostics.blocked(
                taskId = taskId,
                target = targetLog,
                trigger = triggerLog,
                reason = result.error.redactedMessage ?: result.error.kind.name
            )
            is SyncTaskAwaitResult.Canceled -> SyncDiagnostics.skipped(
                taskId = taskId,
                target = targetLog,
                trigger = triggerLog,
                reason = result.reason ?: "canceled"
            )
            is SyncTaskAwaitResult.Failed -> Unit
        }
        return result
    }

    private fun applyManualMdbxSyncResult(
        result: SyncTaskAwaitResult<Unit>,
        successMessage: String,
        failurePrefix: String
    ) {
        _operationState.value = when (result) {
            is SyncTaskAwaitResult.Completed -> OperationState.Success(successMessage)
            is SyncTaskAwaitResult.Merged -> OperationState.Success("MDBX vault sync already running")
            is SyncTaskAwaitResult.Skipped -> OperationState.Success("MDBX vault sync skipped: ${result.reason}")
            is SyncTaskAwaitResult.Blocked -> OperationState.Error(
                "$failurePrefix: ${result.error.redactedMessage ?: result.error.kind.name}"
            )
            is SyncTaskAwaitResult.Canceled -> OperationState.Error(
                "$failurePrefix: ${result.reason ?: "sync canceled"}"
            )
            is SyncTaskAwaitResult.Failed -> OperationState.Error(
                "$failurePrefix: ${result.error.message ?: "unknown error"}"
            )
        }
    }

    private fun LocalMdbxDatabase.mdbxSyncNetworkPolicy(): SyncNetworkPolicy {
        return when (sourceTypeEnum) {
            MdbxSourceType.REMOTE_WEBDAV,
            MdbxSourceType.REMOTE_GOOGLE_DRIVE,
            MdbxSourceType.REMOTE_ONEDRIVE -> SyncNetworkPolicy.REQUIRED
            MdbxSourceType.LOCAL_INTERNAL,
            MdbxSourceType.LOCAL_EXTERNAL -> SyncNetworkPolicy.ALLOWED
        }
    }

    fun flushPendingVaultUploads() {
        viewModelScope.launch {
            _operationState.value = OperationState.Loading("Uploading pending MDBX vault changes...")
            try {
                val pendingIds = withContext(Dispatchers.IO) {
                    databaseDao.getAvailableDatabasesSnapshot()
                        .filter {
                            it.lastSyncStatus == MdbxSyncStatus.PENDING_UPLOAD.name &&
                                it.supports(MdbxCapability.REMOTE_SYNC)
                        }
                        .map { database -> database.id }
                }
                var uploadedCount = 0
                val skippedReasons = mutableListOf<String>()
                val failureMessages = mutableListOf<String>()
                pendingIds.forEach { databaseId ->
                    when (val result = runMdbxPendingUploadThroughCoordinator(
                        databaseId = databaseId,
                        requestIdPrefix = "mdbx-pending-upload",
                        trigger = SyncTrigger.MANUAL,
                        priority = SyncPriority.MANUAL,
                        mode = SyncMode.FOREGROUND
                    )) {
                        is SyncTaskAwaitResult.Completed -> uploadedCount += 1
                        is SyncTaskAwaitResult.Merged -> skippedReasons += "already running"
                        is SyncTaskAwaitResult.Skipped -> skippedReasons += result.reason
                        is SyncTaskAwaitResult.Blocked -> failureMessages +=
                            (result.error.redactedMessage ?: result.error.kind.name)
                        is SyncTaskAwaitResult.Canceled -> failureMessages +=
                            (result.reason ?: "sync canceled")
                        is SyncTaskAwaitResult.Failed -> failureMessages +=
                            (result.error.message ?: "unknown error")
                    }
                }
                _operationState.value = if (failureMessages.isEmpty()) {
                    val skippedSuffix = if (skippedReasons.isEmpty()) {
                        ""
                    } else {
                        ", skipped ${skippedReasons.size}"
                    }
                    OperationState.Success(
                        "Uploaded $uploadedCount pending MDBX vault(s)$skippedSuffix"
                    )
                } else {
                    OperationState.Error(
                        "Failed to upload pending MDBX vaults: ${failureMessages.joinToString("; ")}"
                    )
                }
            } catch (e: Exception) {
                _operationState.value = OperationState.Error(
                    "Failed to upload pending MDBX vaults: ${e.message ?: "unknown error"}"
                )
            }
        }
    }

    fun showAdvancedTools(database: LocalMdbxDatabase) {
        viewModelScope.launch {
            val cachedDiagnostics = _vaultDiagnostics.value[database.id]
            _advancedDialogState.value = MdbxAdvancedDialogState.Visible(
                databaseId = database.id,
                databaseName = database.name,
                diagnostics = cachedDiagnostics,
                isLoading = cachedDiagnostics == null
            )
            val refreshedDiagnostic = withContext(Dispatchers.IO) {
                vaultStore.getVaultDiagnostics(database.id)
            }
            applyVaultDiagnostic(database.id, refreshedDiagnostic)
            val current = _advancedDialogState.value as? MdbxAdvancedDialogState.Visible
            if (current?.databaseId == database.id) {
                _advancedDialogState.value = current.copy(
                    diagnostics = refreshedDiagnostic,
                    isLoading = false
                )
            }
        }
    }

    fun requestHealthRepair(database: LocalMdbxDatabase) {
        if (database.engineTypeEnum != MdbxEngineType.RUST_MDBX2) {
            _operationState.value = OperationState.Error(strings.get(R.string.mdbx_ui_repair_mdbx2_only))
            return
        }
        if (_healthRepairState.value is MdbxHealthRepairState.Applying) return
        healthRepairJob?.cancel()
        healthRepairJob = viewModelScope.launch {
            _healthRepairState.value = MdbxHealthRepairState.Planning(
                databaseId = database.id,
                databaseName = database.name
            )
            try {
                val plan = withContext(Dispatchers.IO) {
                    vaultStore.planHealthRepair(database.id)
                }
                when {
                    plan.blockers.isNotEmpty() -> {
                        _healthRepairState.value = MdbxHealthRepairState.Blocked(
                            databaseId = database.id,
                            databaseName = database.name,
                            blockers = plan.blockers
                        )
                    }
                    plan.repairableItemCount == 0 -> {
                        _healthRepairState.value = MdbxHealthRepairState.Hidden
                        _operationState.value = OperationState.Success(strings.get(R.string.mdbx_ui_repair_no_issues))
                        refreshSingleVaultState(database.id)
                    }
                    !plan.canApply -> {
                        _healthRepairState.value = MdbxHealthRepairState.Failed(
                            databaseId = database.id,
                            databaseName = database.name,
                            message = strings.get(R.string.mdbx_ui_repair_plan_unavailable)
                        )
                    }
                    plan.conflictItems.isEmpty() -> {
                        applyHealthRepairPlan(
                            databaseId = database.id,
                            databaseName = database.name,
                            plan = plan,
                            decisions = emptyMap()
                        )
                    }
                    else -> {
                        _healthRepairState.value = MdbxHealthRepairState.Reviewing(
                            databaseId = database.id,
                            databaseName = database.name,
                            plan = plan
                        )
                    }
                }
            } catch (error: Throwable) {
                _healthRepairState.value = MdbxHealthRepairState.Failed(
                    databaseId = database.id,
                    databaseName = database.name,
                    message = error.toHealthRepairUserMessage(strings)
                )
            }
        }
    }

    fun chooseHealthRepairConflict(choice: MdbxHealthRepairChoice) {
        require(choice != MdbxHealthRepairChoice.CANCEL) {
            "Use dismissHealthRepair() to cancel the whole repair"
        }
        val current = _healthRepairState.value as? MdbxHealthRepairState.Reviewing ?: return
        val item = current.currentItem ?: return
        val decisions = current.decisions + (item.repairId to choice)
        val nextIndex = current.currentIndex + 1
        if (nextIndex < current.plan.conflictItems.size) {
            _healthRepairState.value = current.copy(
                decisions = decisions,
                currentIndex = nextIndex
            )
            return
        }
        healthRepairJob = viewModelScope.launch {
            applyHealthRepairPlan(
                databaseId = current.databaseId,
                databaseName = current.databaseName,
                plan = current.plan,
                decisions = decisions
            )
        }
    }

    fun dismissHealthRepair() {
        if (_healthRepairState.value is MdbxHealthRepairState.Applying) return
        healthRepairJob?.cancel()
        healthRepairJob = null
        _healthRepairState.value = MdbxHealthRepairState.Hidden
    }

    fun verifyMasterPassword(password: String): Boolean =
        securityManager.verifyMasterPassword(password)

    private suspend fun applyHealthRepairPlan(
        databaseId: Long,
        databaseName: String,
        plan: MdbxHealthRepairPlan,
        decisions: Map<String, MdbxHealthRepairChoice>
    ) {
        _healthRepairState.value = MdbxHealthRepairState.Applying(
            databaseId = databaseId,
            databaseName = databaseName,
            itemCount = plan.repairableItemCount
        )
        try {
            val orderedDecisions = plan.conflictItems.map { item ->
                MdbxHealthRepairDecision(
                    repairId = item.repairId,
                    choice = decisions[item.repairId]
                        ?: error(strings.get(R.string.mdbx_ui_repair_missing_choice, item.objectType, item.objectId))
                )
            }
            val result = withContext(Dispatchers.IO) {
                vaultStore.applyHealthRepair(
                    databaseId = databaseId,
                    planToken = plan.token,
                    operationId = UUID.randomUUID().toString(),
                    decisions = orderedDecisions
                )
            }
            if (result.status == MdbxHealthRepairStatus.APPLIED) {
                runCatching { importEntriesFromVault(databaseId) }
                    .onFailure { error ->
                        MdbxDiagLogger.append(
                            "[MDBX2][health-repair] repaired database but failed to refresh local entries " +
                                "databaseId=$databaseId cause=${error::class.java.simpleName}"
                        )
                    }
                invalidateMdbxViewCaches(databaseId)
            }
            refreshSingleVaultState(databaseId)
            _healthRepairState.value = MdbxHealthRepairState.Hidden
            _operationState.value = OperationState.Success(result.healthRepairResultMessage(strings))
        } catch (error: Throwable) {
            _healthRepairState.value = MdbxHealthRepairState.Failed(
                databaseId = databaseId,
                databaseName = databaseName,
                message = error.toHealthRepairUserMessage(strings)
            )
        }
    }

    fun exportSyncBundle(databaseId: Long, baseCommitId: String? = null) {
        viewModelScope.launch {
            if (!requireCapability(databaseId, MdbxCapability.SYNC_BUNDLES, "Sync bundle export")) {
                return@launch
            }
            val current = _advancedDialogState.value as? MdbxAdvancedDialogState.Visible
            _advancedDialogState.value = current?.copy(isLoading = true, message = null)
                ?: MdbxAdvancedDialogState.Hidden
            try {
                val bundle = withContext(Dispatchers.IO) {
                    vaultStore.exportSyncBundle(databaseId, baseCommitId)
                }
                val exportJson = syncBundleToExportJson(bundle)
                val latest = _advancedDialogState.value as? MdbxAdvancedDialogState.Visible
                if (latest?.databaseId == databaseId) {
                    _advancedDialogState.value = latest.copy(
                        exportedBundleJson = exportJson,
                        lastExportedBundle = bundle,
                        isLoading = false,
                        message = "Exported ${bundle.commitCount} MDBX commit(s)"
                    )
                }
                _operationState.value = OperationState.Success(
                    "Exported ${bundle.commitCount} MDBX commit(s)"
                )
            } catch (e: Exception) {
                val latest = _advancedDialogState.value as? MdbxAdvancedDialogState.Visible
                if (latest?.databaseId == databaseId) {
                    _advancedDialogState.value = latest.copy(isLoading = false)
                }
                _operationState.value = OperationState.Error(
                    "Failed to export MDBX sync bundle: ${e.message ?: "unknown error"}"
                )
            }
        }
    }

    fun importSyncBundleFromJson(databaseId: Long, bundleJson: String) {
        viewModelScope.launch {
            if (!requireCapability(databaseId, MdbxCapability.SYNC_BUNDLES, "Sync bundle import")) {
                return@launch
            }
            val current = _advancedDialogState.value as? MdbxAdvancedDialogState.Visible
            _advancedDialogState.value = current?.copy(isLoading = true, message = null)
                ?: MdbxAdvancedDialogState.Hidden
            try {
                val result = withContext(Dispatchers.IO) {
                    val bundle = parseSyncBundleExportJson(bundleJson)
                    val applyResult = vaultStore.importSyncBundle(databaseId, bundle)
                    importEntriesFromVault(databaseId)
                    applyResult
                }
                val refreshedDiagnostic = withContext(Dispatchers.IO) {
                    vaultStore.getVaultDiagnostics(databaseId)
                }
                applyVaultDiagnostic(databaseId, refreshedDiagnostic)
                val latest = _advancedDialogState.value as? MdbxAdvancedDialogState.Visible
                if (latest?.databaseId == databaseId) {
                    _advancedDialogState.value = latest.copy(
                        diagnostics = refreshedDiagnostic,
                        lastImportResult = result,
                        isLoading = false,
                        message = "Imported ${result.appliedObjectCount} object(s), ${result.conflictCount} conflict(s)"
                    )
                }
                _operationState.value = OperationState.Success(
                    "Imported MDBX bundle: ${result.appliedObjectCount} applied, ${result.conflictCount} conflict(s)"
                )
            } catch (e: Exception) {
                val latest = _advancedDialogState.value as? MdbxAdvancedDialogState.Visible
                if (latest?.databaseId == databaseId) {
                    _advancedDialogState.value = latest.copy(isLoading = false)
                }
                _operationState.value = OperationState.Error(
                    "Failed to import MDBX sync bundle: ${e.message ?: "unknown error"}"
                )
            }
        }
    }

    fun flushPendingVaultUpload(databaseId: Long) {
        viewModelScope.launch {
            if (!requireCapability(databaseId, MdbxCapability.REMOTE_SYNC, "Pending upload")) {
                return@launch
            }
            val current = _advancedDialogState.value as? MdbxAdvancedDialogState.Visible
            _advancedDialogState.value = current?.copy(isLoading = true, message = null)
                ?: MdbxAdvancedDialogState.Hidden
            _operationState.value = OperationState.Loading("Uploading pending MDBX vault changes...")
            val result = runMdbxPendingUploadThroughCoordinator(
                databaseId = databaseId,
                requestIdPrefix = "mdbx-pending-upload",
                trigger = SyncTrigger.MANUAL,
                priority = SyncPriority.MANUAL,
                mode = SyncMode.FOREGROUND
            )
            if (result is SyncTaskAwaitResult.Completed) {
                // The coordinator has already refreshed diagnostics under the per-vault lock.
                val latest = _advancedDialogState.value as? MdbxAdvancedDialogState.Visible
                if (latest?.databaseId == databaseId) {
                    _advancedDialogState.value = latest.copy(
                        diagnostics = _vaultDiagnostics.value[databaseId] ?: latest.diagnostics,
                        isLoading = false,
                        message = "Pending MDBX upload flushed"
                    )
                }
                _operationState.value = OperationState.Success("Pending MDBX upload flushed")
            } else {
                val latest = _advancedDialogState.value as? MdbxAdvancedDialogState.Visible
                if (latest?.databaseId == databaseId) {
                    _advancedDialogState.value = latest.copy(
                        isLoading = false,
                        message = pendingUploadResultMessage(result)
                    )
                }
                _operationState.value = pendingUploadOperationState(result)
            }
        }
    }

    private fun pendingUploadOperationState(
        result: SyncTaskAwaitResult<Unit>
    ): OperationState {
        return when (result) {
            is SyncTaskAwaitResult.Completed -> OperationState.Success("Pending MDBX upload flushed")
            is SyncTaskAwaitResult.Merged -> OperationState.Success("Pending MDBX upload already running")
            is SyncTaskAwaitResult.Skipped -> OperationState.Success(
                "Pending MDBX upload skipped: ${result.reason}"
            )
            is SyncTaskAwaitResult.Blocked -> OperationState.Error(
                "Failed to upload pending MDBX vault: ${result.error.redactedMessage ?: result.error.kind.name}"
            )
            is SyncTaskAwaitResult.Canceled -> OperationState.Error(
                "Failed to upload pending MDBX vault: ${result.reason ?: "sync canceled"}"
            )
            is SyncTaskAwaitResult.Failed -> OperationState.Error(
                "Failed to upload pending MDBX vault: ${result.error.message ?: "unknown error"}"
            )
        }
    }

    private fun pendingUploadResultMessage(
        result: SyncTaskAwaitResult<Unit>
    ): String {
        return when (val state = pendingUploadOperationState(result)) {
            is OperationState.Success -> state.message
            is OperationState.Error -> state.message
            else -> "Pending MDBX upload did not complete"
        }
    }

    fun runBenchmark(databaseId: Long, operationCount: Int = 10) {
        viewModelScope.launch {
            if (!requireCapability(databaseId, MdbxCapability.BENCHMARK, "Benchmark")) {
                return@launch
            }
            val current = _advancedDialogState.value as? MdbxAdvancedDialogState.Visible
            _advancedDialogState.value = current?.copy(isLoading = true, message = null)
                ?: MdbxAdvancedDialogState.Hidden
            try {
                val result = withContext(Dispatchers.IO) {
                    val database = databaseDao.getDatabaseById(databaseId)
                        ?: error("MDBX database not found")
                    when (database.engineTypeEnum) {
                        MdbxEngineType.KOTLIN_MDBX1 -> legacyVaultStore.runBenchmark(
                            databaseId = databaseId,
                            operationCount = operationCount.coerceIn(1, 500)
                        )
                        MdbxEngineType.RUST_MDBX2 -> mdbx2Repository.runBenchmark(
                            databaseId = databaseId,
                            operationCount = operationCount.coerceIn(1, 500)
                        )
                    }
                }
                val refreshedDiagnostic = withContext(Dispatchers.IO) {
                    vaultStore.getVaultDiagnostics(databaseId)
                }
                applyVaultDiagnostic(databaseId, refreshedDiagnostic)
                val latest = _advancedDialogState.value as? MdbxAdvancedDialogState.Visible
                if (latest?.databaseId == databaseId) {
                    _advancedDialogState.value = latest.copy(
                        diagnostics = refreshedDiagnostic,
                        lastBenchmarkResult = result,
                        isLoading = false,
                        message = "Benchmark: ${result.operationCount} commit(s) in ${result.elapsedMs} ms"
                    )
                }
                _operationState.value = OperationState.Success(
                    "MDBX benchmark finished in ${result.elapsedMs} ms"
                )
            } catch (e: Exception) {
                val latest = _advancedDialogState.value as? MdbxAdvancedDialogState.Visible
                if (latest?.databaseId == databaseId) {
                    _advancedDialogState.value = latest.copy(isLoading = false)
                }
                _operationState.value = OperationState.Error(
                    "Failed to run MDBX benchmark: ${e.message ?: "unknown error"}"
                )
            }
        }
    }

    private suspend fun refreshSingleVaultState(databaseId: Long) = withContext(Dispatchers.IO) {
        if (databaseDao.getDatabaseById(databaseId)?.isUsable != true) return@withContext
        val diagnostic = vaultStore.getVaultDiagnostics(databaseId)
        applyVaultDiagnostic(databaseId, diagnostic)
    }

    private fun applyVaultDiagnostic(databaseId: Long, diagnostic: MdbxVaultDiagnostics) {
        _vaultDiagnostics.value = _vaultDiagnostics.value + (databaseId to diagnostic)
        _conflictCounts.value =
            _conflictCounts.value + (databaseId to diagnostic.unresolvedConflictCount)
        _pendingSyncCounts.value =
            _pendingSyncCounts.value + (databaseId to diagnostic.pendingSyncCount)
    }

    private fun normalizeMdbxPassword(password: String): String =
        Normalizer.normalize(password, Normalizer.Form.NFC)

    private suspend fun requireCapability(
        databaseId: Long,
        capability: MdbxCapability,
        action: String
    ): Boolean {
        val database = withContext(Dispatchers.IO) { databaseDao.getDatabaseById(databaseId) }
        if (database == null) {
            _operationState.value = OperationState.Error("MDBX vault not found")
            return false
        }
        return reportUnsupportedCapability(database, capability, action)
    }

    private fun reportUnsupportedCapability(
        database: LocalMdbxDatabase,
        capability: MdbxCapability,
        action: String
    ): Boolean {
        if (database.supports(capability)) return true
        _operationState.value = OperationState.Error(
            if (database.isUnsupportedGlitter) strings.get(R.string.mdbx_client_mode_unsupported)
            else if (!database.isUsable) strings.get(R.string.mdbx_legacy_unavailable_description)
            else "$action is not available for ${database.engineTypeEnum.name} vaults"
        )
        return false
    }

    fun deleteVault(databaseId: Long) {
        viewModelScope.launch {
            _operationState.value = OperationState.Loading("Deleting vault...")
            try {
                withContext(Dispatchers.IO) {
                    val database = databaseDao.getDatabaseById(databaseId)
                        ?: throw IllegalStateException("Vault not found")
                    deleteVaultPersistence(database)
                }
                invalidateMdbxViewCaches(databaseId)
                forgetActiveMdbxDatabaseIf(databaseId)
                _conflictCounts.value = _conflictCounts.value - databaseId
                _pendingSyncCounts.value = _pendingSyncCounts.value - databaseId
                _vaultDiagnostics.value = _vaultDiagnostics.value - databaseId
                if ((_conflictDialogState.value as? MdbxConflictDialogState.Visible)
                        ?.databaseId == databaseId
                ) {
                    _conflictDialogState.value = MdbxConflictDialogState.Hidden
                }
                if ((_advancedDialogState.value as? MdbxAdvancedDialogState.Visible)
                        ?.databaseId == databaseId
                ) {
                    _advancedDialogState.value = MdbxAdvancedDialogState.Hidden
                }
                _operationState.value = OperationState.Success("Vault deleted")
            } catch (e: Exception) {
                _operationState.value = OperationState.Error(
                    "Failed to delete vault: ${e.message ?: "unknown error"}"
                )
            }
        }
    }

    fun pruneMissingLocalVaults() {
        viewModelScope.launch {
            val removedIds = withContext(Dispatchers.IO) {
                databaseDao.getAvailableDatabasesSnapshot()
                    .filter { database ->
                        val shouldPrune =
                            database.sourceTypeEnum != MdbxSourceType.REMOTE_WEBDAV &&
                                !(database.engineTypeEnum == MdbxEngineType.RUST_MDBX2 &&
                                    database.sourceTypeEnum != MdbxSourceType.LOCAL_INTERNAL) &&
                                !database.hasAccessibleLocalSource()
                        if (shouldPrune) {
                            MdbxDiagLogger.append(
                                "[MDBX][pruneMissingLocalVaults] removing id=${database.id} sourceType=${database.sourceType} engine=${database.engineType}"
                            )
                        }
                        shouldPrune
                    }
                    .map { database ->
                        deleteVaultPersistence(database)
                        database.id
                    }
            }
            if (removedIds.isNotEmpty()) {
                val removedSet = removedIds.toSet()
                invalidateMdbxViewCaches(removedSet)
                if (_activeMdbxDatabaseId.value in removedSet) {
                    _activeMdbxDatabaseId.value = null
                    activeVaultPrefs.edit().remove(ACTIVE_VAULT_ID_KEY).apply()
                    activePreloadJob?.cancel()
                    activePreloadJob = null
                }
                _conflictCounts.value = _conflictCounts.value - removedSet
                _pendingSyncCounts.value = _pendingSyncCounts.value - removedSet
                _vaultDiagnostics.value = _vaultDiagnostics.value - removedSet
                val visibleConflict = _conflictDialogState.value as? MdbxConflictDialogState.Visible
                if (visibleConflict?.databaseId in removedSet) {
                    _conflictDialogState.value = MdbxConflictDialogState.Hidden
                }
                val visibleDelta = _deltaDialogState.value as? MdbxDeltaDialogState.Visible
                if (visibleDelta?.databaseId in removedSet) {
                    _deltaDialogState.value = MdbxDeltaDialogState.Hidden
                }
                val visibleAdvanced = _advancedDialogState.value as? MdbxAdvancedDialogState.Visible
                if (visibleAdvanced?.databaseId in removedSet) {
                    _advancedDialogState.value = MdbxAdvancedDialogState.Hidden
                }
            }
        }
    }

    fun refreshConflictCounts(databases: List<LocalMdbxDatabase>) {
        refreshVaultDiagnostics(databases)
    }

    fun refreshVaultDiagnostics(databases: List<LocalMdbxDatabase>) {
        viewModelScope.launch {
            val diagnostics = withContext(Dispatchers.IO) {
                databases.filter { it.isUsable }.associate { database ->
                    database.id to vaultStore.getVaultDiagnostics(database.id)
                }
            }
            _vaultDiagnostics.value = diagnostics
            _conflictCounts.value = diagnostics.mapValues { (_, diagnostic) ->
                diagnostic.unresolvedConflictCount
            }
            _pendingSyncCounts.value = diagnostics.mapValues { (_, diagnostic) ->
                diagnostic.pendingSyncCount
            }
        }
    }

    fun showConflicts(database: LocalMdbxDatabase) {
        if (!reportUnsupportedCapability(database, MdbxCapability.CONFLICTS, "Conflict management")) {
            return
        }
        viewModelScope.launch {
            _conflictDialogState.value = MdbxConflictDialogState.Visible(
                databaseId = database.id,
                databaseName = database.name,
                isLoading = true
            )
            val conflicts = withContext(Dispatchers.IO) {
                vaultStore.listConflicts(database.id)
            }
            _conflictDialogState.value = MdbxConflictDialogState.Visible(
                databaseId = database.id,
                databaseName = database.name,
                conflicts = conflicts,
                isLoading = false
            )
        }
    }

    fun showDeltaHistory(database: LocalMdbxDatabase) {
        if (!reportUnsupportedCapability(database, MdbxCapability.DELTA_HISTORY, "History")) {
            return
        }
        viewModelScope.launch {
            val current = _deltaDialogState.value as? MdbxDeltaDialogState.Visible
            val sameDatabaseState = current?.takeIf { it.databaseId == database.id }
            val cached = deltaHistoryCache[database.id]
            _deltaDialogState.value = MdbxDeltaDialogState.Visible(
                databaseId = database.id,
                databaseName = database.name,
                deltas = sameDatabaseState?.deltas ?: cached?.deltas.orEmpty(),
                snapshots = sameDatabaseState?.snapshots ?: cached?.snapshots.orEmpty(),
                selectedDiffCommitId = null,
                diffItems = emptyList(),
                isDiffLoading = false,
                isSnapshotLoading = false,
                selectedStructureSnapshotId = null,
                structurePreview = null,
                isStructureLoading = false,
                isLoading = true
            )
            var deltas: List<MdbxDeltaSummary> = emptyList()
            var snapshots: List<MdbxSnapshotSummary> = emptyList()
            val deltaMs = withContext(Dispatchers.IO) {
                measureTimeMillis {
                    deltas = vaultStore.listDeltaHistory(database.id)
                }
            }
            val snapshotMs = withContext(Dispatchers.IO) {
                measureTimeMillis {
                    snapshots = vaultStore.listSnapshots(database.id)
                }
            }
            MdbxDiagLogger.append(
                "[MDBX][perf][showDeltaHistory] databaseId=${database.id} deltas=${deltas.size} snapshots=${snapshots.size} deltaMs=$deltaMs snapshotMs=$snapshotMs cached=${cached != null} keptVisible=${sameDatabaseState != null}"
            )
            updateDeltaHistoryCache(
                databaseId = database.id,
                deltas = deltas,
                snapshots = snapshots
            )
            val refreshedState = (_deltaDialogState.value as? MdbxDeltaDialogState.Visible)
                ?.takeIf { it.databaseId == database.id }
                ?.copy(
                    databaseName = database.name,
                    deltas = deltas,
                    snapshots = snapshots,
                    isLoading = false
                )
                ?.let { clearSelectedStructureIfInvalid(it, snapshots) }
            if (refreshedState != null) {
                _deltaDialogState.value = refreshedState
            }
        }
    }

    private fun invalidateMdbxViewCaches(databaseId: Long) {
        activePreloadCompletedAt.remove(databaseId)
        deltaHistoryCache.remove(databaseId)
        structurePreviewCache.keys.removeIf { it.databaseId == databaseId }
    }

    private fun invalidateMdbxViewCaches(databaseIds: Iterable<Long>) {
        databaseIds.forEach(::invalidateMdbxViewCaches)
    }

    private fun updateDeltaHistoryCache(
        databaseId: Long,
        deltas: List<MdbxDeltaSummary>,
        snapshots: List<MdbxSnapshotSummary>
    ) {
        deltaHistoryCache[databaseId] = CachedDeltaHistory(
            deltas = deltas,
            snapshots = snapshots
        )
    }

    private fun updateStructurePreviewCache(
        databaseId: Long,
        snapshotId: String,
        preview: MdbxStructurePreview
    ) {
        structurePreviewCache[SnapshotStructureCacheKey(databaseId, snapshotId)] = preview
    }

    private fun cachedStructurePreview(
        databaseId: Long,
        snapshotId: String
    ): MdbxStructurePreview? =
        structurePreviewCache[SnapshotStructureCacheKey(databaseId, snapshotId)]

    private fun clearSelectedStructureIfInvalid(
        state: MdbxDeltaDialogState.Visible,
        snapshots: List<MdbxSnapshotSummary>
    ): MdbxDeltaDialogState.Visible {
        val selectedSnapshotId = state.selectedStructureSnapshotId ?: return state
        return if (snapshots.any { it.snapshotId == selectedSnapshotId }) {
            state
        } else {
            state.copy(
                selectedStructureSnapshotId = null,
                structurePreview = null,
                isStructureLoading = false
            )
        }
    }

    fun showCommitDiff(databaseId: Long, commitId: String) {
        viewModelScope.launch {
            if (!requireCapability(databaseId, MdbxCapability.DELTA_HISTORY, "Commit history")) {
                return@launch
            }
            val current = _deltaDialogState.value as? MdbxDeltaDialogState.Visible
                ?: return@launch
            _deltaDialogState.value = current.copy(
                selectedDiffCommitId = commitId,
                diffItems = emptyList(),
                isDiffLoading = true,
                diffError = null
            )
            runCatching {
                withContext(Dispatchers.IO) {
                    vaultStore.listCommitDiff(databaseId, commitId)
                }
            }.fold(
                onSuccess = { diffItems ->
                    val latest = _deltaDialogState.value as? MdbxDeltaDialogState.Visible
                        ?: return@fold
                    _deltaDialogState.value = latest.copy(
                        selectedDiffCommitId = commitId,
                        diffItems = diffItems,
                        isDiffLoading = false,
                        diffError = null
                    )
                },
                onFailure = { error ->
                    val latest = _deltaDialogState.value as? MdbxDeltaDialogState.Visible
                        ?: return@fold
                    _deltaDialogState.value = latest.copy(
                        selectedDiffCommitId = commitId,
                        diffItems = emptyList(),
                        isDiffLoading = false,
                        diffError = error.toCommitDiffUserMessage(strings)
                    )
                }
            )
        }
    }

    fun closeCommitDiff() {
        val current = _deltaDialogState.value as? MdbxDeltaDialogState.Visible ?: return
        _deltaDialogState.value = current.copy(
            selectedDiffCommitId = null,
            diffItems = emptyList(),
            isDiffLoading = false,
            diffError = null
        )
    }

    fun showSnapshotStructure(databaseId: Long, snapshotId: String) {
        viewModelScope.launch {
            if (!requireCapability(databaseId, MdbxCapability.SNAPSHOTS, "Snapshot preview")) {
                return@launch
            }
            val current = _deltaDialogState.value as? MdbxDeltaDialogState.Visible
                ?: return@launch
            val cachedPreview = cachedStructurePreview(databaseId, snapshotId)
            _deltaDialogState.value = current.copy(
                selectedStructureSnapshotId = snapshotId,
                structurePreview = current.structurePreview
                    ?.takeIf { current.selectedStructureSnapshotId == snapshotId }
                    ?: cachedPreview,
                isStructureLoading = true,
                selectedDiffCommitId = null,
                diffItems = emptyList(),
                isDiffLoading = false
            )
            try {
                var loadedPreview: MdbxStructurePreview? = null
                val elapsedMs = withContext(Dispatchers.IO) {
                    measureTimeMillis {
                        loadedPreview = vaultStore.getSnapshotStructurePreview(databaseId, snapshotId)
                    }
                }
                val preview = loadedPreview
                    ?: throw IllegalStateException("MDBX snapshot structure did not load")
                MdbxDiagLogger.append(
                    "[MDBX][perf][showSnapshotStructure] databaseId=$databaseId snapshotId=${snapshotId.take(8)} currentNodes=${preview.currentNodes.size} snapshotNodes=${preview.snapshotNodes.size} elapsedMs=$elapsedMs cached=${cachedPreview != null}"
                )
                val latest = _deltaDialogState.value as? MdbxDeltaDialogState.Visible
                    ?: return@launch
                updateStructurePreviewCache(databaseId, snapshotId, preview)
                _deltaDialogState.value = latest.copy(
                    selectedStructureSnapshotId = snapshotId,
                    structurePreview = preview,
                    isStructureLoading = false
                )
            } catch (e: Exception) {
                val latest = _deltaDialogState.value as? MdbxDeltaDialogState.Visible
                _deltaDialogState.value = latest?.copy(
                    selectedStructureSnapshotId = null,
                    structurePreview = null,
                    isStructureLoading = false
                ) ?: MdbxDeltaDialogState.Hidden
                _operationState.value = OperationState.Error(
                    "Failed to load MDBX snapshot structure: ${e.message ?: "unknown error"}"
                )
            }
        }
    }

    fun closeSnapshotStructure() {
        val current = _deltaDialogState.value as? MdbxDeltaDialogState.Visible ?: return
        _deltaDialogState.value = current.copy(
            selectedStructureSnapshotId = null,
            structurePreview = null,
            isStructureLoading = false
        )
    }

    fun revertCommit(databaseId: Long, commitId: String) {
        viewModelScope.launch {
            if (!requireCapability(databaseId, MdbxCapability.DELTA_HISTORY, "Commit revert")) {
                return@launch
            }
            val current = _deltaDialogState.value as? MdbxDeltaDialogState.Visible
            _deltaDialogState.value = current?.copy(isLoading = true)
                ?: MdbxDeltaDialogState.Hidden
            try {
                invalidateMdbxViewCaches(databaseId)
                val revertedCount = withContext(Dispatchers.IO) {
                    val count = vaultStore.revertCommit(databaseId, commitId)
                    importEntriesFromVault(
                        databaseId
                    )
                    count
                }
                val refreshedDeltas = withContext(Dispatchers.IO) {
                    vaultStore.listDeltaHistory(databaseId)
                }
                val refreshedSnapshots = withContext(Dispatchers.IO) {
                    vaultStore.listSnapshots(databaseId)
                }
                val refreshedDiagnostic = withContext(Dispatchers.IO) {
                    vaultStore.getVaultDiagnostics(databaseId)
                }
                applyVaultDiagnostic(databaseId, refreshedDiagnostic)
                updateDeltaHistoryCache(databaseId, refreshedDeltas, refreshedSnapshots)
                val refreshedState = current?.copy(
                    deltas = refreshedDeltas,
                    snapshots = refreshedSnapshots,
                    selectedDiffCommitId = null,
                    diffItems = emptyList(),
                    isLoading = false,
                    isDiffLoading = false,
                    diffError = null
                )?.let { clearSelectedStructureIfInvalid(it, refreshedSnapshots) }
                _deltaDialogState.value = refreshedState ?: MdbxDeltaDialogState.Hidden
                _operationState.value = OperationState.Success(
                    "Reverted $revertedCount MDBX object(s)"
                )
            } catch (e: Exception) {
                _deltaDialogState.value = current?.copy(isLoading = false, isDiffLoading = false)
                    ?: MdbxDeltaDialogState.Hidden
                _operationState.value = OperationState.Error(
                    "Failed to revert MDBX commit: ${e.message ?: "unknown error"}"
                )
            }
        }
    }

    fun createSnapshot(
        databaseId: Long,
        name: String,
        fullSnapshot: Boolean,
        onResult: ((Result<MdbxSnapshotSummary>) -> Unit)? = null
    ) {
        viewModelScope.launch {
            if (!requireCapability(databaseId, MdbxCapability.SNAPSHOTS, "Snapshot creation")) {
                onResult?.invoke(
                    Result.failure(
                        IllegalStateException(
                            getApplication<Application>().getString(R.string.mdbx_snapshot_unavailable)
                        )
                    )
                )
                return@launch
            }
            val current = _deltaDialogState.value as? MdbxDeltaDialogState.Visible
            _deltaDialogState.value = current?.copy(isSnapshotLoading = true)
                ?: MdbxDeltaDialogState.Hidden
            try {
                invalidateMdbxViewCaches(databaseId)
                val snapshot = withContext(Dispatchers.IO) {
                    vaultStore.createSnapshot(
                        databaseId = databaseId,
                        name = name,
                        fullSnapshot = fullSnapshot,
                        autoPrune = false
                    )
                }
                refreshDeltaDialogAfterSnapshotMutation(databaseId, current)
                _operationState.value = OperationState.Success(
                    "Created MDBX snapshot ${snapshot.name}"
                )
                onResult?.invoke(Result.success(snapshot))
            } catch (e: Exception) {
                _deltaDialogState.value = current?.copy(isSnapshotLoading = false)
                    ?: MdbxDeltaDialogState.Hidden
                _operationState.value = OperationState.Error(
                    "Failed to create MDBX snapshot: ${e.message ?: "unknown error"}"
                )
                onResult?.invoke(Result.failure(e))
            }
        }
    }

    fun requestSnapshotCreation(
        databaseId: Long,
        name: String,
        requestedFullSnapshot: Boolean,
        onOutcome: (MdbxSnapshotCreateOutcome) -> Unit
    ) {
        viewModelScope.launch {
            if (!requireCapability(databaseId, MdbxCapability.SNAPSHOTS, "Snapshot creation")) {
                onOutcome(
                    MdbxSnapshotCreateOutcome.Failed(
                        IllegalStateException(
                            getApplication<Application>().getString(R.string.mdbx_snapshot_unavailable)
                        )
                    )
                )
                return@launch
            }
            val current = _deltaDialogState.value as? MdbxDeltaDialogState.Visible
            _deltaDialogState.value = current?.copy(isSnapshotLoading = true)
                ?: MdbxDeltaDialogState.Hidden
            try {
                val plan = withContext(Dispatchers.IO) {
                    val database = databaseDao.getDatabaseById(databaseId)
                        ?: throw IllegalStateException("MDBX vault not found: $databaseId")
                    val latestSnapshotBaseCommitId = vaultStore.listSnapshots(databaseId)
                        .firstOrNull()
                        ?.baseCommitId
                    val currentHeadCommitId = vaultStore.getCurrentHeadCommitId(databaseId)
                    planMdbxSnapshotCreation(
                        requestedFullSnapshot = requestedFullSnapshot,
                        engineRequiresFullSnapshot =
                            database.engineTypeEnum == MdbxEngineType.RUST_MDBX2,
                        currentHeadCommitId = currentHeadCommitId,
                        latestSnapshotBaseCommitId = latestSnapshotBaseCommitId
                    )
                }
                if (plan == MdbxSnapshotCreationPlan.ConfirmFullSnapshot) {
                    _deltaDialogState.value = current?.copy(isSnapshotLoading = false)
                        ?: MdbxDeltaDialogState.Hidden
                    onOutcome(MdbxSnapshotCreateOutcome.NoChanges)
                    return@launch
                }
                val fullSnapshot = (plan as MdbxSnapshotCreationPlan.Create).fullSnapshot
                invalidateMdbxViewCaches(databaseId)
                val snapshot = withContext(Dispatchers.IO) {
                    vaultStore.createSnapshot(
                        databaseId = databaseId,
                        name = name,
                        fullSnapshot = fullSnapshot,
                        autoPrune = false
                    )
                }
                refreshDeltaDialogAfterSnapshotMutation(databaseId, current)
                _operationState.value = OperationState.Success(
                    "Created MDBX snapshot ${snapshot.name}"
                )
                onOutcome(MdbxSnapshotCreateOutcome.Created(snapshot))
            } catch (e: Exception) {
                _deltaDialogState.value = current?.copy(isSnapshotLoading = false)
                    ?: MdbxDeltaDialogState.Hidden
                _operationState.value = OperationState.Error(
                    "Failed to create MDBX snapshot: ${e.message ?: "unknown error"}"
                )
                onOutcome(MdbxSnapshotCreateOutcome.Failed(e))
            }
        }
    }

    fun createQuickSnapshot(
        databaseId: Long,
        onResult: ((Result<MdbxSnapshotSummary>) -> Unit)? = null
    ) {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val name = getApplication<Application>().getString(
            R.string.mdbx_quick_snapshot_name,
            timestamp
        )
        createSnapshot(
            databaseId = databaseId,
            name = name,
            fullSnapshot = true,
            onResult = onResult
        )
    }

    fun deleteSnapshot(databaseId: Long, snapshotId: String) {
        viewModelScope.launch {
            if (!requireCapability(databaseId, MdbxCapability.SNAPSHOTS, "Snapshot deletion")) {
                return@launch
            }
            val current = _deltaDialogState.value as? MdbxDeltaDialogState.Visible
            _deltaDialogState.value = current?.copy(isSnapshotLoading = true)
                ?: MdbxDeltaDialogState.Hidden
            try {
                invalidateMdbxViewCaches(databaseId)
                withContext(Dispatchers.IO) {
                    vaultStore.deleteSnapshot(databaseId, snapshotId)
                }
                refreshDeltaDialogAfterSnapshotMutation(databaseId, current)
                _operationState.value = OperationState.Success("Deleted MDBX snapshot")
            } catch (e: Exception) {
                _deltaDialogState.value = current?.copy(isSnapshotLoading = false)
                    ?: MdbxDeltaDialogState.Hidden
                _operationState.value = OperationState.Error(
                    "Failed to delete MDBX snapshot: ${e.message ?: "unknown error"}"
                )
            }
        }
    }

    fun revertToSnapshot(databaseId: Long, snapshotId: String) {
        viewModelScope.launch {
            if (!requireCapability(databaseId, MdbxCapability.SNAPSHOTS, "Snapshot restore")) {
                return@launch
            }
            val current = _deltaDialogState.value as? MdbxDeltaDialogState.Visible
            _deltaDialogState.value = current?.copy(isSnapshotLoading = true, isLoading = true)
                ?: MdbxDeltaDialogState.Hidden
            try {
                invalidateMdbxViewCaches(databaseId)
                val restoredCount = withContext(Dispatchers.IO) {
                    val count = vaultStore.revertToSnapshot(databaseId, snapshotId)
                    importEntriesFromVault(databaseId)
                    count
                }
                refreshDeltaDialogAfterSnapshotMutation(databaseId, current)
                _operationState.value = OperationState.Success(
                    "Restored $restoredCount MDBX object(s) from snapshot"
                )
            } catch (e: Exception) {
                _deltaDialogState.value = current?.copy(
                    isSnapshotLoading = false,
                    isLoading = false
                ) ?: MdbxDeltaDialogState.Hidden
                _operationState.value = OperationState.Error(
                    "Failed to restore MDBX snapshot: ${e.message ?: "unknown error"}"
                )
            }
        }
    }

    fun pruneAutomaticSnapshots(databaseId: Long) {
        viewModelScope.launch {
            if (!requireCapability(databaseId, MdbxCapability.SNAPSHOTS, "Snapshot cleanup")) {
                return@launch
            }
            val current = _deltaDialogState.value as? MdbxDeltaDialogState.Visible
            _deltaDialogState.value = current?.copy(isSnapshotLoading = true)
                ?: MdbxDeltaDialogState.Hidden
            try {
                invalidateMdbxViewCaches(databaseId)
                val deletedCount = withContext(Dispatchers.IO) {
                    vaultStore.pruneAutomaticSnapshots(databaseId, keepCount = 0)
                }
                refreshDeltaDialogAfterSnapshotMutation(databaseId, current)
                _operationState.value = OperationState.Success(
                    strings.get(R.string.mdbx_ui_snapshot_pruned_count, deletedCount)
                )
            } catch (e: Exception) {
                _deltaDialogState.value = current?.copy(isSnapshotLoading = false)
                    ?: MdbxDeltaDialogState.Hidden
                _operationState.value = OperationState.Error(
                    "Failed to prune MDBX snapshots: ${e.message ?: "unknown error"}"
                )
            }
        }
    }

    private suspend fun refreshDeltaDialogAfterSnapshotMutation(
        databaseId: Long,
        previousState: MdbxDeltaDialogState.Visible?
    ) {
        val refreshedDeltas = withContext(Dispatchers.IO) {
            vaultStore.listDeltaHistory(databaseId)
        }
        val refreshedSnapshots = withContext(Dispatchers.IO) {
            vaultStore.listSnapshots(databaseId)
        }
        val refreshedDiagnostic = withContext(Dispatchers.IO) {
            vaultStore.getVaultDiagnostics(databaseId)
        }
        applyVaultDiagnostic(databaseId, refreshedDiagnostic)
        updateDeltaHistoryCache(databaseId, refreshedDeltas, refreshedSnapshots)
        val refreshedState = previousState?.copy(
            deltas = refreshedDeltas,
            snapshots = refreshedSnapshots,
            selectedDiffCommitId = null,
            diffItems = emptyList(),
            isLoading = false,
            isDiffLoading = false,
            isSnapshotLoading = false
        )?.let { clearSelectedStructureIfInvalid(it, refreshedSnapshots) }
        _deltaDialogState.value = refreshedState ?: MdbxDeltaDialogState.Hidden
    }

    fun resolveConflict(
        databaseId: Long,
        conflictId: String,
        resolution: MdbxConflictResolution
    ) {
        val current = _conflictDialogState.value as? MdbxConflictDialogState.Visible ?: return
        if (current.databaseId != databaseId || current.isLoading ||
            current.conflicts.none { it.conflictId == conflictId }) return
        // Mark busy before launching: rapid taps cannot submit the same choice twice.
        val pending = current.copy(isLoading = true)
        _conflictDialogState.value = pending
        viewModelScope.launch {
            try {
                if (!requireCapability(databaseId, MdbxCapability.CONFLICTS, "Conflict resolution")) return@launch
                withContext(Dispatchers.IO) {
                    vaultStore.resolveConflict(databaseId, conflictId, resolution)
                    // The chosen native deletion state is authoritative; never rescue
                    // stale Room entries back into the vault after resolving a deletion.
                    importEntriesFromVault(databaseId)
                }
                val refreshedConflicts = withContext(Dispatchers.IO) { vaultStore.listConflicts(databaseId) }
                val refreshedDiagnostic = withContext(Dispatchers.IO) { vaultStore.getVaultDiagnostics(databaseId) }
                applyVaultDiagnostic(databaseId, refreshedDiagnostic)
                if (_conflictDialogState.value === pending) {
                    _conflictDialogState.value = current.copy(conflicts = refreshedConflicts, isLoading = false)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _operationState.value = OperationState.Error(
                    "Failed to resolve conflict: ${e.message ?: "unknown error"}"
                )
            } finally {
                // Do not reopen a dismissed page or overwrite another database's state.
                if (_conflictDialogState.value === pending) _conflictDialogState.value = current
            }
        }
    }

    fun dismissConflictDialog() {
        _conflictDialogState.value = MdbxConflictDialogState.Hidden
    }

    fun dismissDeltaDialog() {
        _deltaDialogState.value = MdbxDeltaDialogState.Hidden
    }

    fun dismissAdvancedTools() {
        _advancedDialogState.value = MdbxAdvancedDialogState.Hidden
    }

    fun setAsDefault(databaseId: Long) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val database = databaseDao.getDatabaseById(databaseId)
                if (database?.isUsable != true) {
                    _operationState.value = OperationState.Error(strings.get(if (database?.isUnsupportedGlitter == true) R.string.mdbx_client_mode_unsupported else R.string.mdbx_legacy_unavailable_description))
                    return@withContext
                }
                databaseDao.clearDefaultDatabase()
                databaseDao.setDefaultDatabase(databaseId)
            }
        }
    }

    fun clearOperationState() {
        _operationState.value = OperationState.Idle
    }

    private fun syncBundleToExportJson(bundle: MdbxSyncBundle): String =
        JSONObject()
            .put("format", "monica-mdbx-sync-bundle-export-v1")
            .put("bundle_id", bundle.bundleId)
            .put("base_commit_id", bundle.baseCommitId)
            .put("head_commit_id", bundle.headCommitId)
            .put("commit_count", bundle.commitCount)
            .put("payload_json", bundle.payloadJson)
            .put("payload_hash", bundle.payloadHash)
            .put("created_at", bundle.createdAt)
            .toString(2)

    private fun parseSyncBundleExportJson(rawJson: String): MdbxSyncBundle {
        val json = JSONObject(rawJson.trim())
        val format = json.optString("format")
        require(format == "monica-mdbx-sync-bundle-export-v1") {
            "Unsupported MDBX sync bundle export format"
        }
        val payloadJson = json.getString("payload_json")
        return MdbxSyncBundle(
            bundleId = json.getString("bundle_id"),
            baseCommitId = json.optString("base_commit_id").takeIf { it.isNotBlank() },
            headCommitId = json.getString("head_commit_id"),
            commitCount = json.optInt("commit_count"),
            payloadJson = payloadJson,
            payloadHash = json.getString("payload_hash"),
            createdAt = json.getString("created_at")
        )
    }

    private data class CustomDirectoryVault(
        val localCopy: File,
        val externalUri: Uri,
        val externalTreeUri: String? = null,
        val externalDocument: takagi.ru.monica.repository.Mdbx2ExternalDocument? = null
    )

    private suspend fun importMdbx2LocalVault(
        sourceUri: Uri,
        displayName: String,
        workingCopy: File,
        masterPassword: String,
        unlockMethod: MdbxUnlockMethod,
        keyFile: MdbxKeyFileSelection?,
        tigaMode: MdbxTigaMode,
        description: String?
    ) {
        require(unlockMethod != MdbxUnlockMethod.DEVICE_KEY) {
            "A device-key MDBX2 vault must be opened on its original device"
        }
        val credential = buildCredential(unlockMethod, masterPassword, keyFile)
        var databaseId: Long? = null
        try {
            val detectedMode = mdbx2Repository.validateVaultFile(workingCopy, credential)
            val encryptedPassword = protectMdbxCredential(detectedMode, credential)
            databaseId = databaseDao.insertDatabase(
                LocalMdbxDatabase(
                    name = displayName,
                    filePath = sourceUri.toString(),
                    storageLocation = MdbxStorageLocation.EXTERNAL.name,
                    sourceType = MdbxSourceType.LOCAL_EXTERNAL.name,
                    sourceId = null,
                    engineType = MdbxEngineType.RUST_MDBX2.name,
                    tigaMode = detectedMode.name,
                    encryptedPassword = encryptedPassword,
                    unlockMethod = unlockMethod.storedValue,
                    kdfProfile = "argon2id-mdbx2",
                    keyFileName = keyFile?.name,
                    keyFileUri = keyFile?.uri,
                    keyFileFingerprint = keyFile?.fingerprint,
                    description = description,
                    lastSyncedAt = System.currentTimeMillis(),
                    workingCopyPath = workingCopy.absolutePath,
                    cacheCopyPath = workingCopy.absolutePath,
                    externalTreeUri = null,
                    isOfflineAvailable = true,
                    lastSyncStatus = MdbxSyncStatus.IN_SYNC.name
                )
            )
            importEntriesFromVault(databaseId)
        } catch (error: Throwable) {
            databaseId?.let { id ->
                runCatching { clearImportedEntries(id) }
                runCatching { databaseDao.deleteDatabaseById(id) }
            }
            runCatching { mdbx2Repository.deleteOwnedVaultFile(workingCopy) }
            throw error
        }
    }

    private suspend fun createVaultFileInCustomDir(
        treeUri: Uri,
        displayName: String,
        tigaMode: String,
        credential: MdbxVaultCredential,
        engineType: MdbxEngineType
    ): CustomDirectoryVault {
        MdbxDiagLogger.append(
            "[MDBX][createVaultFileInCustomDir] start name=$displayName treeUri=$treeUri tiga=$tigaMode unlock=${credential.unlockMethod.name}"
        )
        val documentFile = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IllegalArgumentException("Cannot access selected directory")

        val fileName = if (displayName.endsWith(".mdbx", ignoreCase = true)) {
            displayName
        } else {
            "$displayName.mdbx"
        }

        val localVaultFile = when (engineType) {
            MdbxEngineType.KOTLIN_MDBX1 -> error(strings.get(R.string.mdbx_legacy_creation_disabled))
            MdbxEngineType.RUST_MDBX2 -> mdbx2Repository.createInitializedVaultFile(
                tigaMode = MdbxTigaMode.fromName(tigaMode),
                credential = credential
            )
        }

        var legacyExternalUri: Uri? = null
        val externalDocument = if (engineType == MdbxEngineType.RUST_MDBX2) {
            runCatching {
                mdbx2Repository.createExternalDocument(treeUri, fileName, localVaultFile)
            }.getOrElse { error ->
                mdbx2Repository.deleteOwnedVaultFile(localVaultFile)
                throw error
            }
        } else {
            val createdFile = documentFile.createFile("application/octet-stream", fileName)
                ?: throw IllegalArgumentException("Failed to create file in selected directory")
            legacyExternalUri = createdFile.uri
            context.contentResolver.openOutputStream(createdFile.uri)?.use { output ->
                localVaultFile.inputStream().use { input -> input.copyTo(output) }
            } ?: throw IllegalArgumentException("Cannot write to selected directory")
            null
        }

        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }

        MdbxDiagLogger.append(
            "[MDBX][createVaultFileInCustomDir] success"
        )

        return CustomDirectoryVault(
            localCopy = localVaultFile,
            externalUri = externalDocument?.fileUri
                ?: legacyExternalUri
                ?: throw IllegalStateException("External MDBX file was not created"),
            externalTreeUri = treeUri.toString(),
            externalDocument = externalDocument
        )
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && cursor.moveToFirst()) cursor.getString(nameIndex) else null
            }
        }.getOrNull()
    }

    private fun buildCredential(
        unlockMethod: MdbxUnlockMethod,
        masterPassword: String,
        keyFile: MdbxKeyFileSelection?,
        deviceKeyBytes: ByteArray? = null
    ): MdbxVaultCredential =
        MdbxVaultCredential(
            unlockMethod = unlockMethod,
            password = masterPassword.takeIf {
                unlockMethod == MdbxUnlockMethod.MASTER_PASSWORD ||
                    unlockMethod == MdbxUnlockMethod.MASTER_PASSWORD_AND_KEY_FILE
            }?.let(::normalizeMdbxPassword),
            keyFileBytes = keyFile?.bytes.takeIf {
                unlockMethod == MdbxUnlockMethod.KEY_FILE ||
                    unlockMethod == MdbxUnlockMethod.MASTER_PASSWORD_AND_KEY_FILE
            },
            deviceKeyBytes = deviceKeyBytes.takeIf {
                unlockMethod == MdbxUnlockMethod.DEVICE_KEY
            },
            keyFileName = keyFile?.name,
            keyFileFingerprint = keyFile?.fingerprint
        )



    private fun protectMdbxCredential(
        mode: MdbxTigaMode,
        credential: MdbxVaultCredential,
    ): String? {
        MdbxClientModePolicy.requireSupported(getApplication(), mode)
        return credential.password?.let(::normalizeMdbxPassword)?.let(securityManager::encryptData)
    }

    private suspend fun importEntriesFromVault(
        databaseId: Long
    ) = withContext(Dispatchers.IO) {
        val generation = SecurityManager.dataReadGeneration.value
        val lockGeneration = SessionManager.lockGeneration.value
        projectionLocks.getOrPut(databaseId) { Mutex() }.withLock {
            fun checkSession() {
                coroutineContext.ensureActive()
                check(lockGeneration == SessionManager.lockGeneration.value &&
                    generation == SecurityManager.dataReadGeneration.value) { "Vault changed during projection" }
            }
            checkSession()
            importLockedProjection(databaseId, generation, ::checkSession)
        }
    }

    private suspend fun importLockedProjection(databaseId: Long, generation: Long, checkSession: () -> Unit) {
        invalidateMdbxViewCaches(databaseId)
        val database = databaseDao.getDatabaseById(databaseId)
            ?: throw IllegalStateException("Vault not found")
        // Unsupported prerelease vaults must not create ordinary app replicas.
        if (database.tigaModeEnum == MdbxTigaMode.GLITTER ||
            MdbxClientModePolicy.isEnvelope(database.encryptedPassword)) return
        val prior = projectionRevisionGate.take(databaseId)
        val canReuse = database.engineTypeEnum == MdbxEngineType.RUST_MDBX2 &&
            SessionManager.isUnlocked.value && Mdbx2NativeReadSessions.isForeground
        val revision = if (canReuse) mdbx2Repository.projectionRevision(databaseId) else null
        val nativeFolderIds = if (database.engineTypeEnum == MdbxEngineType.RUST_MDBX2)
            vaultStore.listFolders(databaseId).mapTo(mutableSetOf()) { it.folderId } else null
        var expectedRoom = revision?.let { MdbxProjectionRevisionGate.stamp(roomDatabase) }
        var carried = emptyMap<String, MdbxProjectionRevisionGate.Login>()
        var entries: List<MdbxStoredVaultEntry>
        var reusable = revision != null
        val readMs = measureTimeMillis {
            val delta = if (revision != null && prior != null &&
                prior.revision.copy(heads = revision.heads) == revision &&
                prior.folders == nativeFolderIds && prior.room == expectedRoom) {
                if (revision == prior.revision) emptyList()
                else mdbx2Repository.readLoginDelta(databaseId, revision, prior.logins)
            } else null
            checkSession()
            if (delta != null && prior != null && prior.room == MdbxProjectionRevisionGate.stamp(roomDatabase)) {
                val changed = delta.mapTo(hashSetOf()) { it.entryId }
                carried = prior.logins.filterValues { it.alias !in changed }
                entries = delta
            } else {
                entries = vaultStore.readStoredEntries(databaseId)
            }
            if (database.engineTypeEnum == MdbxEngineType.RUST_MDBX2 &&
                database.sourceTypeEnum == MdbxSourceType.LOCAL_INTERNAL && entries.isNotEmpty()) {
                var unresolved = false
                val repaired = mdbx2Repository.repairReadablePasswordCiphertexts(databaseId, entries) { unresolved = true }
                // A concurrent edit or removal can skip a repair without incrementing the count.
                if (repaired > 0 || unresolved) {
                    checkSession()
                    reusable = false
                    carried = emptyMap()
                    entries = vaultStore.readStoredEntries(databaseId)
                }
            }
        }
        checkSession()
        if (revision != null && carried.isNotEmpty()) {
            check(revision == mdbx2Repository.projectionRevision(databaseId)) { "MDBX changed during incremental read; retry" }
            MdbxDiagLogger.append("[MDBX][projection-delta] databaseId=$databaseId reused=${carried.size} read=${entries.size}")
        }
        val payloadByEntryId = mutableMapOf<String, JSONObject>()
        val importedPasswordIds = mutableMapOf<String, Long>()
        val importedSecureItemIds = mutableMapOf<String, Long>()
        val remotePasswordRoomIdsByEntryId = entries
            .filter { !it.deleted && it.entryType == "login" }
            .mapNotNull { stored ->
                runCatching { JSONObject(stored.payloadJson) }
                    .getOrNull()
                    ?.optLong("room_id", 0L)
                    ?.takeIf { it > 0L }
                    ?.let { roomId -> stored.entryId to roomId }
            }
            .toMap()
        // Earlier clients kept hidden read-only rows for native tombstones.
        entries.asSequence().filter { it.deleted && MdbxUnknownEntry.isReadOnly(it) }
            .map { it.entryId }.chunked(500).forEach { ids ->
                passwordEntryDao.getStaleMdbxReadOnlyProjectionIds(databaseId, ids).forEach { id ->
                    passwordEntryDao.deletePasswordEntryById(id)
                }
            }
        val nativeEntryIds = entries.mapTo(mutableSetOf()) { it.entryId }
        for ((objectId, login) in carried) {
            nativeEntryIds += login.alias
            importedPasswordIds[login.alias] = login.roomId
            importedPasswordIds[objectId] = login.roomId
        }
        val existingPasswordsByEntryId = normalizeLegacyMdbxPasswordRows(
            databaseId = databaseId,
            remoteRoomIdsByEntryId = remotePasswordRoomIdsByEntryId,
            nativeEntryIds = nativeEntryIds
        )
            .dedupeMdbxPasswordRowsByEntryId()
            .mapNotNull { entry -> entry.replicaGroupId?.let { it to entry } }
            .toMap()
        fun nativeKey(stored: MdbxStoredVaultEntry): String = MdbxNativeReference.decode(stored.nativeRef)?.objectId ?: stored.entryId
        val nativeKeyByAlias = entries.groupBy { it.entryId }.mapNotNull { (alias, values) ->
            values.singleOrNull()?.let { alias to nativeKey(it) }
        }.toMap()
        fun secureKey(item: SecureItem): String? = MdbxNativeReference.decode(item.mdbxNativeRef)?.objectId
            ?: item.mdbxPrimaryImportEntryId()?.let { nativeKeyByAlias[it] ?: it }
        val existingSecureItemsByEntryId = secureItemDao.getByMdbxDatabaseIdSync(databaseId)
            .groupBy(::secureKey).mapNotNull { (key, rows) -> key?.let { it to rows.maxBy { row -> row.updatedAt.time } } }.toMap()
        val nativePasskeysByCredential = entries.filter { it.entryType == "passkey" }.groupBy {
            runCatching { JSONObject(it.payloadJson).optString("credential_id") }.getOrDefault("")
        }
        fun passkeyKey(row: PasskeyEntry): String = MdbxNativeReference.decode(row.mdbxNativeRef)?.objectId
            ?: nativePasskeysByCredential[row.credentialId]?.singleOrNull()?.let(::nativeKey) ?: "passkey:${row.credentialId}"
        val existingPasskeysByEntryId = passkeyDao.getByMdbxDatabaseId(databaseId)
            .groupBy(::passkeyKey).mapNotNull { (key, rows) -> rows.singleOrNull()?.let { key to it } }.toMap()
        val activePasswordEntryIds = carried.values.mapTo(mutableSetOf()) { it.alias }
        check(carried.values.all { existingPasswordsByEntryId[it.alias]?.id == it.roomId }) {
            "Local projection changed during incremental read; retry"
        }
        val activeSecureItemEntryIds = mutableSetOf<String>()
        val activePasskeyEntryIds = mutableSetOf<String>()
        val deletedPasswordEntryIds = entries
            .filter { it.deleted && MdbxUnknownEntry.projectsAsPassword(it.entryType) }
            .map { it.entryId }
            .toSet()
        val deletedSecureItemEntryIds = entries
            .filter { it.deleted && it.entryType in mdbxSecureItemEntryTypes }
            .map(::nativeKey)
            .toSet()
        val deletedPasskeyEntryIds = entries
            .filter { it.deleted && it.entryType == "passkey" }
            .map(::nativeKey)
            .toSet()
        val vaultActivePasswordEntryIds = entries
            .filter { !it.deleted && MdbxUnknownEntry.projectsAsPassword(it.entryType) }
            .map { it.entryId }
        val vaultActiveSecureItemEntryIds = entries
            .filter { !it.deleted && it.entryType in mdbxSecureItemEntryTypes }
            .map { it.entryId }
        MdbxDiagLogger.append(
            "[MDBX][import-scan] databaseId=$databaseId entries=${entries.size} activePasswords=${vaultActivePasswordEntryIds.size} deletedPasswords=${deletedPasswordEntryIds.size} activeSecureItems=${vaultActiveSecureItemEntryIds.size} deletedSecureItems=${deletedSecureItemEntryIds.size} existingPasswordRows=${existingPasswordsByEntryId.size} existingSecureItemRows=${existingSecureItemsByEntryId.size} activePasswordEntryIds=${summarizeDiagValues(vaultActivePasswordEntryIds)} deletedPasswordEntryIds=${summarizeDiagValues(deletedPasswordEntryIds)} existingPasswordEntryIds=${summarizeDiagValues(existingPasswordsByEntryId.keys)} lastSyncedAt=${database.lastSyncedAt ?: "-"}"
        )
        var compared = 0
        var updated = 0
        var compareMs = 0L
        val importMs = measureTimeMillis {
            val logins = mutableListOf<Pair<MdbxStoredVaultEntry, JSONObject>>()
            suspend fun commitPasswordBatch(
                inserts: List<PasswordEntry>,
                pendingUpdates: List<PasswordEntry>,
                restoreChildren: suspend (List<Long>) -> Unit,
            ) {
                // Prepare ciphertext outside Room. Recheck both new and existing identities
                // inside the transaction in case the editor saved while we were preparing.
                var insertedIds = emptyList<Long>()
                passwordEntryDao.commitLocalPasswordSave {
                    checkSession()
                    // Only accept changes made by our own writer transaction. A local edit
                    // between batches must not become part of a successful checkpoint.
                    if (reusable && expectedRoom != MdbxProjectionRevisionGate.stamp(roomDatabase)) reusable = false
                    if (inserts.isNotEmpty()) {
                        val entryIds = inserts.map { requireNotNull(it.replicaGroupId) }
                        check(!passwordEntryDao.hasActiveMdbxPasswords(databaseId, entryIds)) {
                            strings.get(R.string.mdbx_native_failed)
                        }
                    }
                    val current = if (pendingUpdates.isEmpty()) emptyMap() else
                        passwordEntryDao.getPasswordsByIds(pendingUpdates.map { it.id }).associateBy { it.id }
                    check(pendingUpdates.all { current[it.id] == existingPasswordsByEntryId.getValue(requireNotNull(it.replicaGroupId)) }) {
                        strings.get(R.string.mdbx_native_failed)
                    }
                    checkSession()
                    // A cold process refreshes native references for the whole vault. Avoid
                    // rewriting password ciphertext, notes and indices for unchanged entries.
                    val (references, changed) = pendingUpdates.partition { entry ->
                        current.getValue(entry.id).copy(mdbxNativeRef = entry.mdbxNativeRef) == entry
                    }
                    if (references.isNotEmpty()) {
                        passwordEntryDao.updateMdbxPasswordReferences(references.map {
                            MdbxPasswordReferenceUpdate(it.id, it.mdbxNativeRef)
                        })
                    }
                    if (changed.isNotEmpty()) passwordEntryDao.updatePasswordEntries(changed)
                    if (inserts.isNotEmpty()) {
                        insertedIds = passwordEntryDao.insertPasswordEntries(inserts)
                        check(insertedIds.size == inserts.size && insertedIds.all { it > 0 })
                        check(securityManager.isDataReadCurrent(generation)) { "Vault changed during projection" }
                    }
                    checkSession()
                    restoreChildren(insertedIds)
                    if (reusable) expectedRoom = MdbxProjectionRevisionGate.stamp(roomDatabase)
                    checkSession()
                }
                updated += pendingUpdates.size
            }
            entries.filter { stored -> !stored.deleted || runCatching { JSONObject(stored.payloadJson).let {
                !it.optBoolean("device_sync_staging") && it.optLong("deleted_at", -1) != 0L
            } }.getOrDefault(false) }.forEach { stored ->
                if (MdbxUnknownEntry.isReadOnly(stored)) {
                    if (stored.deleted) return@forEach
                    activePasswordEntryIds += stored.entryId
                    val existing = existingPasswordsByEntryId[stored.entryId]
                    val projection = MdbxUnknownEntry.project(databaseId, stored, existing)
                    if (existing == null) passwordEntryDao.insertPasswordEntry(projection)
                    else if (existing != projection) passwordEntryDao.updatePasswordEntry(projection)
                    return@forEach
                }
                val payload = runCatching { JSONObject(stored.payloadJson) }.getOrNull()
                    ?: return@forEach
                payloadByEntryId[stored.entryId] = payload
                if (stored.entryType == "login") {
                    activePasswordEntryIds += stored.entryId
                    logins += stored to payload
                }
            }

            for (batch in logins.chunked(100)) {
                checkSession()
                val passwords = batch.map { (_, payload) -> readImportPassword(payload) }
                val comparisons = batch.mapIndexedNotNull { index, (stored, _) ->
                    existingPasswordsByEntryId[stored.entryId]?.let { it.password to passwords[index] }
                }
                val compareStart = android.os.SystemClock.elapsedRealtime()
                val matches = securityManager.matchesStoredPasswords(comparisons, generation)
                compareMs += android.os.SystemClock.elapsedRealtime() - compareStart
                compared += matches.size
                val newPasswords = passwords.filterIndexed { index, _ ->
                    batch[index].first.entryId !in existingPasswordsByEntryId
                }
                val encryptedInserts = securityManager.encryptProjectionPasswords(newPasswords, generation).iterator()
                var cursor = 0
                checkSession()
                val (inserts, updates) = batch.mapIndexedNotNull { index, (stored, payload) ->
                    val existing = existingPasswordsByEntryId[stored.entryId]
                    preparePasswordEntry(
                        databaseId = databaseId,
                        stored = stored,
                        payload = payload,
                        existing = existing,
                        storedPassword = existing?.password ?: encryptedInserts.next(),
                        plainPassword = passwords[index],
                        passwordMatches = existing != null && matches[cursor++],
                        nativeFolderIds = nativeFolderIds
                    )
                }.partition { it.id == 0L }
                // Room returns IDs in insertion order. Only new rows consume an ID.
                commitPasswordBatch(inserts, updates) { ids ->
                    val insertedIds = ids.iterator()
                    val children = batch.map { (stored, payload) ->
                        val passwordId = existingPasswordsByEntryId[stored.entryId]?.id ?: insertedIds.next()
                        importedPasswordIds[stored.entryId] = passwordId
                        importedPasswordIds[nativeKey(stored)] = passwordId
                        passwordId to payload
                    }
                    restorePasswordChildren(children)
                }
            }
            checkSession()
            entries.filter { it.entryId in payloadByEntryId }.forEach { stored ->
                val payload = payloadByEntryId[stored.entryId] ?: return@forEach
                when (stored.entryType) {
                    "note", "totp", "card", "document-ref", "billing-address", "payment-account" -> {
                        activeSecureItemEntryIds += nativeKey(stored)
                        importSecureItem(
                            databaseId = databaseId,
                            stored = stored,
                            payload = payload,
                            importedPasswordIds = importedPasswordIds,
                            existing = existingSecureItemsByEntryId[nativeKey(stored)]
                        )
                            ?.let { secureItemId -> importedSecureItemIds[stored.entryId] = secureItemId }
                    }
                    "passkey" -> {
                        if(stored.deleted) return@forEach
                        activePasskeyEntryIds += nativeKey(stored)
                        importPasskey(
                            databaseId = databaseId,
                            stored = stored,
                            payload = payload,
                            existing = existingPasskeysByEntryId[nativeKey(stored)],
                            importedPasswordIds = importedPasswordIds
                        )
                    }
                }
            }
            restoreImportedBindings(payloadByEntryId, importedPasswordIds, importedSecureItemIds)
            existingPasswordsByEntryId
                .filterKeys { it !in activePasswordEntryIds }
                .values
                .let { orphanedRows ->
                    // Read-only projections have no local edits to rescue. Follow native deletion/type changes.
                    val (projections, editableRows) = orphanedRows.partition(MdbxUnknownEntry::isProjection)
                    projections.forEach {
                        passwordEntryDao.deletePasswordEntryById(it.id)
                    }
                    // Confirmed native UUID projections follow the engine's deletion/type
                    // state. They must never be rescued as newly generated legacy objects.
                    val (nativeRows, legacyRows) = editableRows.partition { row ->
                        val id = row.replicaGroupId
                        id != null && id in nativeEntryIds && runCatching { UUID.fromString(id).toString() == id }.getOrDefault(false)
                    }
                    applyRemoteStateToOrphanedMdbxPasswordRows(database, nativeRows, "native_source_changed")
                    val (remoteDeletedRows, missingRemoteRows) = legacyRows.partition {
                        it.replicaGroupId in deletedPasswordEntryIds
                    }
                    if (orphanedRows.isNotEmpty()) {
                        MdbxDiagLogger.append(
                            "[MDBX][orphan-classify] type=password databaseId=$databaseId orphanCount=${orphanedRows.size} remoteDeletedCount=${remoteDeletedRows.size} missingRemoteCount=${missingRemoteRows.size} remoteDeleted=${summarizeDiagValues(remoteDeletedRows.map { it.mdbxPasswordDiagLabel() })} missingRemote=${summarizeDiagValues(missingRemoteRows.map { it.mdbxPasswordDiagLabel() })} deletedEntryIds=${summarizeDiagValues(deletedPasswordEntryIds)} activeEntryIds=${summarizeDiagValues(activePasswordEntryIds)} lastSyncedAt=${database.lastSyncedAt ?: "-"}"
                        )
                    }
                    // Missing rows are not deletion or recovery intent. Only authenticated
                    // native tombstones change the projection; never write Room back here.
                    applyRemoteStateToOrphanedMdbxPasswordRows(database, remoteDeletedRows, "native_tombstone")
                }
            existingSecureItemsByEntryId
                .filterKeys { it !in activeSecureItemEntryIds }
                .values
                .let { orphanedItems ->
                    val (remoteDeletedItems, missingRemoteItems) = orphanedItems.partition {
                        secureKey(it) in deletedSecureItemEntryIds
                    }
                    if (orphanedItems.isNotEmpty()) {
                        MdbxDiagLogger.append(
                            "[MDBX][orphan-classify] type=secure_item databaseId=$databaseId orphanCount=${orphanedItems.size} remoteDeletedCount=${remoteDeletedItems.size} missingRemoteCount=${missingRemoteItems.size} remoteDeleted=${summarizeDiagValues(remoteDeletedItems.map { it.mdbxSecureItemDiagLabel() })} missingRemote=${summarizeDiagValues(missingRemoteItems.map { it.mdbxSecureItemDiagLabel() })} deletedEntryIds=${summarizeDiagValues(deletedSecureItemEntryIds)} activeEntryIds=${summarizeDiagValues(activeSecureItemEntryIds)} lastSyncedAt=${database.lastSyncedAt ?: "-"}"
                        )
                    }
                    // Missing rows are not deletion or recovery intent. Only authenticated
                    // native tombstones change the projection; never write Room back here.
                    applyRemoteStateToOrphanedMdbxSecureItemRows(database, remoteDeletedItems, "native_tombstone")
                }
            existingPasskeysByEntryId
                .filterKeys { it !in activePasskeyEntryIds }
                .values
                .let { orphanedPasskeys ->
                    val (remoteDeletedPasskeys, missingRemotePasskeys) = orphanedPasskeys.partition {
                        passkeyKey(it) in deletedPasskeyEntryIds
                    }
                    if (orphanedPasskeys.isNotEmpty()) {
                        MdbxDiagLogger.append(
                            "[MDBX][orphan-classify] type=passkey databaseId=$databaseId orphanCount=${orphanedPasskeys.size} remoteDeletedCount=${remoteDeletedPasskeys.size} missingRemoteCount=${missingRemotePasskeys.size} remoteDeleted=${summarizeDiagValues(remoteDeletedPasskeys.map { it.mdbxPasskeyDiagLabel() })} missingRemote=${summarizeDiagValues(missingRemotePasskeys.map { it.mdbxPasskeyDiagLabel() })} deletedEntryIds=${summarizeDiagValues(deletedPasskeyEntryIds)} activeEntryIds=${summarizeDiagValues(activePasskeyEntryIds)} lastSyncedAt=${database.lastSyncedAt ?: "-"}"
                        )
                    }
                    // Missing rows are not deletion or recovery intent. Only authenticated
                    // native tombstones change the projection; never write Room back here.
                    applyRemoteStateToOrphanedMdbxPasskeys(database, remoteDeletedPasskeys, "native_tombstone")
                }
        }
        checkSession()
        val attachmentMs = measureTimeMillis {
            importAttachmentsFromVault(
                databaseId = databaseId,
                importedPasswordIds = importedPasswordIds,
                importedSecureItemIds = importedSecureItemIds,
                checkSession = checkSession
            )
        }
        checkSession()
        if (reusable && revision != null && revision == mdbx2Repository.projectionRevision(databaseId)) {
            val logins = MdbxProjectionRevisionGate.logins(carried, entries, importedPasswordIds)
            if (logins != null) {
                val stamp = MdbxProjectionRevisionGate.stamp(roomDatabase)
                checkSession()
                if (stamp == expectedRoom && nativeFolderIds != null) {
                    projectionRevisionGate.complete(databaseId,
                        MdbxProjectionRevisionGate.Checkpoint(revision, stamp, logins, nativeFolderIds))
                }
            }
        }
        MdbxDiagLogger.append(
            "[MDBX][perf][importEntriesFromVault] databaseId=$databaseId entries=${entries.size} active=${entries.count { !it.deleted }} passwords=${importedPasswordIds.values.distinct().size} secureItems=${importedSecureItemIds.size} readMs=$readMs compared=$compared updated=$updated compareMs=$compareMs importMs=$importMs attachmentMs=$attachmentMs"
        )
    }

    private val mdbxSecureItemEntryTypes = setOf("note", "totp", "card", "document-ref", "billing-address", "payment-account")

    private data class CustomFieldFingerprint(
        val title: String,
        val value: String,
        val isProtected: Boolean,
        val sortOrder: Int
    )

    private data class AttachmentFingerprint(
        val fileName: String,
        val mimeType: String,
        val sizeBytes: Long,
        val sha256Hex: String?,
        val createdAt: Long,
        val updatedAt: Long
    )

    private fun summarizeDiagValues(values: Iterable<Any?>, limit: Int = 20): String {
        val list = values.map { it?.toString() ?: "-" }
        if (list.size <= limit) return list.toString()
        return "${list.take(limit)}...(+${list.size - limit})"
    }

    private fun PasswordEntry.mdbxPasswordDiagLabel(): String =
        "room=$id entry=${replicaGroupId ?: "-"} deleted=$isDeleted updatedAt=${updatedAt.time} deletedAt=${deletedAt?.time ?: "-"}"

    private fun SecureItem.mdbxSecureItemDiagLabel(): String =
        "room=$id type=$itemType entry=${mdbxPrimaryImportEntryId() ?: "-"} deleted=$isDeleted updatedAt=${updatedAt.time} deletedAt=${deletedAt?.time ?: "-"}"

    private fun PasskeyEntry.mdbxPasskeyDiagLabel(): String =
        "room=$id entry=passkey:$credentialId rp=$rpId lastUsedAt=$lastUsedAt createdAt=$createdAt"

    private suspend fun applyRemoteStateToOrphanedMdbxPasswordRows(
        database: LocalMdbxDatabase,
        rows: Collection<PasswordEntry>,
        reason: String
    ) {
        val now = Date()
        val rowsToMarkDeleted = rows
            .filterNot { it.isDeleted }
            .map {
                it.copy(
                    isDeleted = true,
                    deletedAt = now,
                    isArchived = false,
                    archivedAt = null,
                    updatedAt = now
                )
            }
        if (rowsToMarkDeleted.isEmpty()) return
        passwordEntryDao.updatePasswordEntries(rowsToMarkDeleted)
        MdbxDiagLogger.append(
            "[MDBX][orphan-remote-state] type=password reason=$reason databaseId=${database.id} count=${rowsToMarkDeleted.size} rows=${summarizeDiagValues(rowsToMarkDeleted.map { it.mdbxPasswordDiagLabel() })} lastSyncedAt=${database.lastSyncedAt ?: "-"}"
        )
    }

    private suspend fun applyRemoteStateToOrphanedMdbxSecureItemRows(
        database: LocalMdbxDatabase,
        items: Collection<SecureItem>,
        reason: String
    ) {
        val now = Date()
        val itemsToMarkDeleted = items
            .filterNot { it.isDeleted }
            .map {
                it.copy(
                    isDeleted = true,
                    deletedAt = now,
                    updatedAt = now
                )
            }
        if (itemsToMarkDeleted.isEmpty()) return
        secureItemDao.updateAll(itemsToMarkDeleted)
        MdbxDiagLogger.append(
            "[MDBX][orphan-remote-state] type=secure_item reason=$reason databaseId=${database.id} count=${itemsToMarkDeleted.size} rows=${summarizeDiagValues(itemsToMarkDeleted.map { it.mdbxSecureItemDiagLabel() })} lastSyncedAt=${database.lastSyncedAt ?: "-"}"
        )
    }

    private suspend fun applyRemoteStateToOrphanedMdbxPasskeys(
        database: LocalMdbxDatabase,
        passkeys: Collection<PasskeyEntry>,
        reason: String
    ) {
        val recordIds = passkeys.map { it.id }.filter { it > 0L }
        if (recordIds.isEmpty()) return
        passkeyDao.deleteByRecordIds(recordIds)
        MdbxDiagLogger.append(
            "[MDBX][orphan-remote-state] type=passkey reason=$reason databaseId=${database.id} count=${recordIds.size} rows=${summarizeDiagValues(passkeys.map { it.mdbxPasskeyDiagLabel() })} lastSyncedAt=${database.lastSyncedAt ?: "-"}"
        )
    }

    private suspend fun clearImportedEntries(databaseId: Long) {
        passwordEntryDao.deleteAllByMdbxDatabaseId(databaseId)
        secureItemDao.deleteAllByMdbxDatabaseId(databaseId)
        passkeyDao.deleteAllByMdbxDatabaseId(databaseId)
    }

    private suspend fun deleteVaultPersistence(database: LocalMdbxDatabase, allowUnpublishedCleanup: Boolean = false) {
        val databaseId = database.id
        if (!allowUnpublishedCleanup && database.engineTypeEnum == MdbxEngineType.RUST_MDBX2)
            return mdbx2Repository.withPublishedRemoval(databaseId) {
                deleteVaultPersistence(database, allowUnpublishedCleanup = true)
            }
        if (database.engineTypeEnum == MdbxEngineType.RUST_MDBX2) {
            runCatching { mdbx2RemoteSyncCoordinator.clearLocalState(databaseId) }
        }
        val attachmentPaths = (
            attachmentDao.selectLocalPathsByMdbxDatabaseId(databaseId) +
                attachmentDao.selectSecureItemLocalPathsByMdbxDatabaseId(databaseId)
            )
            .filter(String::isNotBlank)
            .distinct()
        val passkeyKeyReferences = passkeyDao.getByMdbxDatabaseId(databaseId)
            .map { it.privateKeyAlias }
            .filter(String::isNotBlank)
            .distinct()
        roomDatabase.withTransaction {
            clearImportedEntries(databaseId)
            databaseDao.deleteDatabaseById(databaseId)
            database.sourceId?.let { remoteSourceDao.deleteSourceById(it) }
        }

        val failedAttachmentDeletes = attachmentPaths.filter { path ->
            attachmentDao.countByLocalPath(path) == 0 && !attachmentStorage.delete(path)
        }
        passkeyKeyReferences.forEach { reference ->
            if (passkeyDao.countByPrivateKeyAlias(reference) == 0) {
                PasskeyPrivateKeyStore.removeIfProtectedReference(context, reference)
            }
        }
        val vaultFileDeleted = database.engineTypeEnum != MdbxEngineType.RUST_MDBX2 ||
            mdbx2Repository.deleteOwnedVaultFile(File(database.resolvedActiveFilePath()))
        check(failedAttachmentDeletes.isEmpty() && vaultFileDeleted) {
            "Vault metadata was removed, but some owned local files could not be deleted"
        }
    }

    private suspend fun normalizeLegacyMdbxPasswordRows(
        databaseId: Long,
        remoteRoomIdsByEntryId: Map<String, Long>,
        nativeEntryIds: Set<String>
    ): List<PasswordEntry> {
        val rows = passwordEntryDao.getByMdbxDatabaseIdSync(databaseId)
        if (rows.isEmpty()) return rows

        val normalizedRows = rows.map { row ->
            if (row.replicaGroupId in nativeEntryIds) row else row.withNormalizedMdbxPasswordEntryId()
        }
        val rowsNeedingReplicaUpdate = normalizedRows.filterIndexed { index, row ->
            row.replicaGroupId != rows[index].replicaGroupId
        }
        if (rowsNeedingReplicaUpdate.isNotEmpty()) {
            passwordEntryDao.updatePasswordEntries(rowsNeedingReplicaUpdate)
            MdbxDiagLogger.append(
                "[MDBX][legacy-normalize] type=password databaseId=$databaseId count=${rowsNeedingReplicaUpdate.size} rows=${summarizeDiagValues(rowsNeedingReplicaUpdate.map { it.mdbxPasswordDiagLabel() })}"
            )
        }

        val duplicateRowsToDelete = normalizedRows
            .mapNotNull { row -> row.replicaGroupId?.takeIf(String::isNotBlank)?.let { it to row } }
            .groupBy({ it.first }, { it.second })
            .flatMap { (entryId, groupedRows) ->
                if (groupedRows.size <= 1) {
                    emptyList()
                } else {
                    val keeper = remoteRoomIdsByEntryId[entryId]
                        ?.let { roomId -> groupedRows.firstOrNull { it.id == roomId } }
                        ?: groupedRows.maxWithOrNull(
                            compareBy<PasswordEntry> { it.updatedAt.time }
                                .thenBy { it.id }
                        )
                        ?: return@flatMap emptyList()
                    groupedRows.filterNot { it.id == keeper.id }
                }
            }
        val duplicateIdsToDelete = duplicateRowsToDelete.map { it.id }.toSet()
        if (duplicateIdsToDelete.isNotEmpty()) {
            duplicateIdsToDelete.forEach { passwordEntryDao.deletePasswordEntryById(it) }
            MdbxDiagLogger.append(
                "[MDBX][duplicate-local-delete] type=password databaseId=$databaseId count=${duplicateIdsToDelete.size} rows=${summarizeDiagValues(duplicateRowsToDelete.map { it.mdbxPasswordDiagLabel() })}"
            )
        }

        return normalizedRows.filterNot { it.id in duplicateIdsToDelete }
    }

    private fun List<PasswordEntry>.dedupeMdbxPasswordRowsByEntryId(): List<PasswordEntry> {
        if (isEmpty()) return this
        val keepIds = mutableSetOf<Long>()
        groupBy { it.replicaGroupId?.takeIf(String::isNotBlank) }.forEach { (entryId, rows) ->
            if (entryId == null) {
                keepIds += rows.map { it.id }
                return@forEach
            }
            val keeper = rows.maxByOrNull { it.updatedAt.time } ?: return@forEach
            keepIds += keeper.id
            if (rows.size > 1) {
                MdbxDiagLogger.append(
                    "[MDBX][duplicate-preserve] type=password entryId=$entryId keeper=${keeper.mdbxPasswordDiagLabel()} duplicates=${summarizeDiagValues(rows.filterNot { it.id == keeper.id }.map { it.mdbxPasswordDiagLabel() })}"
                )
            }
        }
        return filter { it.id in keepIds }
    }

    private fun PasswordEntry.withNormalizedMdbxPasswordEntryId(): PasswordEntry {
        if (MdbxUnknownEntry.isProjection(this)) return this
        val normalizedEntryId = replicaGroupId
            ?.takeIf { it.isMdbxPasswordObjectId() }
            ?: id.takeIf { it > 0L }?.let { "password:$it" }
            ?: return this
        return if (replicaGroupId == normalizedEntryId) this else copy(replicaGroupId = normalizedEntryId)
    }

    private fun String.isMdbxPasswordObjectId(): Boolean =
        startsWith("password:") && length > "password:".length

    private fun List<SecureItem>.dedupeMdbxSecureItemRowsByEntryId(): List<SecureItem> {
        if (isEmpty()) return this
        val keepIds = mutableSetOf<Long>()
        groupBy { it.mdbxPrimaryImportEntryId() }.forEach { (entryId, rows) ->
            if (entryId == null) {
                keepIds += rows.map { it.id }
                return@forEach
            }
            val keeper = rows.maxByOrNull { it.updatedAt.time } ?: return@forEach
            keepIds += keeper.id
            if (rows.size > 1) {
                MdbxDiagLogger.append(
                    "[MDBX][duplicate-preserve] type=secure_item entryId=$entryId keeper=${keeper.mdbxSecureItemDiagLabel()} duplicates=${summarizeDiagValues(rows.filterNot { it.id == keeper.id }.map { it.mdbxSecureItemDiagLabel() })}"
                )
            }
        }
        return filter { it.id in keepIds }
    }

    private fun SecureItem.mdbxPrimaryImportEntryId(): String? =
        MdbxNativeReference.decode(mdbxNativeRef)?.objectId ?: replicaGroupId?.takeIf(String::isNotBlank) ?: mdbxLegacyEntryId()

    private fun SecureItem.mdbxLegacyEntryId(): String? {
        val prefix = when (itemType) {
            ItemType.NOTE -> "note"
            ItemType.TOTP -> "totp"
            ItemType.BANK_CARD -> "card"
            ItemType.DOCUMENT -> "document-ref"
            ItemType.BILLING_ADDRESS -> "billing-address"
            ItemType.PAYMENT_ACCOUNT -> "payment-account"
            ItemType.PASSWORD -> "password"
        }
        return id.takeIf { it > 0 }?.let { "$prefix:$it" }
    }

    private fun LocalMdbxDatabase.hasAccessibleLocalSource(): Boolean {
        return when (sourceTypeEnum) {
            MdbxSourceType.LOCAL_INTERNAL -> {
                val activePath = workingCopyPath?.takeIf { it.isNotBlank() } ?: filePath
                hasReadableFile(activePath)
            }
            MdbxSourceType.LOCAL_EXTERNAL -> {
                hasReadableDocumentUri(filePath) ||
                    hasReadableFile(workingCopyPath)
            }
            MdbxSourceType.REMOTE_WEBDAV -> true
            MdbxSourceType.REMOTE_GOOGLE_DRIVE,
            MdbxSourceType.REMOTE_ONEDRIVE -> true
        }
    }

    private fun hasReadableFile(path: String?): Boolean {
        val normalizedPath = path?.takeIf { it.isNotBlank() } ?: return false
        val file = File(normalizedPath)
        return file.isFile && file.canRead()
    }

    private fun hasReadableDocumentUri(uriString: String): Boolean {
        return runCatching {
            val uri = Uri.parse(uriString)
            context.contentResolver.openInputStream(uri)?.use { input ->
                input.read(ByteArray(1))
            } != null
        }.getOrDefault(false)
    }

    private fun readImportPassword(payload: JSONObject): String {
        return if (payload.has("password_plain") && !payload.isNull("password_plain")) {
            payload.getString("password_plain")
        } else {
            payload.optString("password").takeIf { it.isNotEmpty() }?.let { value ->
                runCatching { securityManager.decryptData(value) }.getOrDefault(value)
            }.orEmpty()
        }
    }

    private fun preparePasswordEntry(
        databaseId: Long,
        stored: MdbxStoredVaultEntry,
        payload: JSONObject,
        existing: PasswordEntry?,
        storedPassword: String,
        plainPassword: String,
        passwordMatches: Boolean,
        nativeFolderIds: Set<String>?
    ): PasswordEntry? {
        val entry = PasswordEntry(
            id = existing?.id ?: 0L,
            title = stored.title,
            website = payload.optString("website"),
            username = payload.optString("username"),
            password = storedPassword,
            notes = payload.optString("notes"),
            appPackageName = payload.optStringPreservingExisting(
                primaryKey = "app_package_name",
                legacyKey = "appPackageName",
                existingValue = existing?.appPackageName.orEmpty()
            ),
            appName = payload.optStringPreservingExisting(
                primaryKey = "app_name",
                legacyKey = "appName",
                existingValue = existing?.appName.orEmpty()
            ),
            categoryId = existing?.categoryId,
            mdbxDatabaseId = databaseId,
            mdbxNativeRef = stored.nativeRef,
            mdbxFolderId = if (nativeFolderIds != null) stored.collectionId?.takeIf { it in nativeFolderIds }
                else payload.optMdbxFolderId(),
            replicaGroupId = stored.entryId,
            authenticatorKey = encodeMdbxSensitiveValueForLocalStorage(
                value = payload.optString("authenticator_key"),
                itemType = ItemType.TOTP
            ),
            passkeyBindings = payload.optString("passkey_bindings"),
            boundNoteId = if (payload.optString("bound_note_entry_id").isNotBlank()) {
                existing?.boundNoteId
            } else {
                null
            },
            loginType = payload.optString("login_type", "PASSWORD"),
            sshKeyData = payload.readMdbxSshKeyData(existing?.sshKeyData.orEmpty()),
            createdAt = Date(payload.optLong("created_at", existing?.createdAt?.time ?: System.currentTimeMillis())),
            updatedAt = existing?.updatedAt ?: Date(),
            isFavorite = payload.optBoolean("is_favorite", existing?.isFavorite ?: false),
            sortOrder = if (payload.has("sort_order")) {
                payload.optInt("sort_order", existing?.sortOrder ?: 0)
            } else {
                existing?.sortOrder ?: 0
            },
            isGroupCover = existing?.isGroupCover ?: false
        ).let { takagi.ru.monica.repository.MdbxPasswordContentFields.readInto(payload, it, existing) }
            .copy(isDeleted = stored.deleted, deletedAt = if(stored.deleted) existing?.deletedAt ?: Date() else null)
        if (existing == null) return entry
        if (passwordMatches && existing.matchesMdbxMetadata(entry)) return null
        // A fresh process/lock reference is metadata, not a password change.
        if (passwordMatches && takagi.ru.monica.security.LocalCipherEnvelope.format(existing.password) ==
            takagi.ru.monica.security.LocalCipherEnvelope.Format.MDK) return entry
        return entry.copy(password = securityManager.encryptData(plainPassword))
    }

    private suspend fun restorePasswordChildren(children: List<Pair<Long, JSONObject>>) {
        val fieldIds = children.mapNotNull { (id, payload) ->
            id.takeIf { payload.optJSONArray("custom_fields") != null || payload.optJSONArray("customFields") != null }
        }
        val historyIds = children.mapNotNull { (id, payload) -> id.takeIf { payload.optJSONArray("password_history") != null } }
        if (fieldIds.isEmpty() && historyIds.isEmpty()) return
        val fields = if (fieldIds.isEmpty()) emptyMap() else
            customFieldDao.getFieldsByEntryIds(fieldIds).groupBy { it.entryId }
        val historyDao = if (historyIds.isEmpty()) null else roomDatabase.passwordHistoryDao()
        val histories = historyDao?.getHistoryByEntryIdsSync(historyIds)?.groupBy { it.entryId }.orEmpty()
        for ((id, payload) in children) {
            restoreCustomFields(id, payload, fields[id].orEmpty())
            if (historyDao != null) restoreDeviceSyncHistory(id, payload, historyDao, histories[id].orEmpty())
        }
    }

    private suspend fun restoreDeviceSyncHistory(
        entryId: Long,
        payload: JSONObject,
        dao: takagi.ru.monica.data.PasswordHistoryDao,
        rows: List<takagi.ru.monica.data.PasswordHistoryEntry>
    ) {
        val history = payload.optJSONArray("password_history") ?: return
        val incoming = (0 until history.length()).map { index ->
            val value = history.getJSONObject(index)
            val timestamp = value.opt("lastUsedAt") ?: value.opt("last_used_at")
            val millis = when(timestamp) { is Number -> timestamp.toLong(); is String -> java.time.OffsetDateTime.parse(timestamp).toInstant().toEpochMilli(); else -> 0 }
            value.getString("password") to millis
        }
        val existing = rows.map { securityManager.decryptDataIfMonicaCiphertext(it.password) to it.lastUsedAt.time }
        if(existing.toSet() == incoming.toSet()) return
        val replacements = incoming.map { (password, millis) ->
            takagi.ru.monica.data.PasswordHistoryEntry(entryId = entryId,
                password = securityManager.encryptDataLegacyCompat(password), lastUsedAt = Date(millis))
        }
        dao.replaceProjectedHistory(entryId, rows, replacements)
    }

    private fun PasswordEntry.matchesMdbxMetadata(
        imported: PasswordEntry
    ): Boolean {
        val existingAuthenticatorKey = decryptMonicaCiphertextOrRaw(authenticatorKey)
        val importedAuthenticatorKey = decryptMonicaCiphertextOrRaw(imported.authenticatorKey)
        return copy(password = "", authenticatorKey = "") ==
            imported.copy(password = "", authenticatorKey = "") &&
            existingAuthenticatorKey == importedAuthenticatorKey
    }

    private fun JSONObject.optStringPreservingExisting(
        primaryKey: String,
        legacyKey: String,
        existingValue: String
    ): String {
        return when {
            has(primaryKey) && !isNull(primaryKey) -> optString(primaryKey)
            has(legacyKey) && !isNull(legacyKey) -> optString(legacyKey)
            else -> existingValue
        }
    }

    private suspend fun restoreCustomFields(entryId: Long, payload: JSONObject, rows: List<CustomField>) {
        val fields = payload.optJSONArray("custom_fields")
            ?: payload.optJSONArray("customFields")
            ?: return
        val restored = buildList {
            for (index in 0 until fields.length()) {
                val item = fields.optJSONObject(index) ?: continue
                val title = item.optString("title")
                    .ifBlank { item.optString("label") }
                    .trim()
                if (title.isBlank()) continue
                add(
                    CustomField(
                        id = 0L,
                        entryId = entryId,
                        title = title,
                        value = item.optString("value"),
                        isProtected = item.optBoolean("is_protected", item.optBoolean("isProtected", false)),
                        sortOrder = if (item.has("sort_order")) {
                            item.optInt("sort_order", index)
                        } else {
                            item.optInt("sortOrder", index)
                        }
                    )
                )
            }
        }
        if (!rows.matchesImportedCustomFields(restored)) {
            customFieldDao.replaceProjectedFields(entryId, rows, restored)
        }
    }

    private fun List<CustomField>.matchesImportedCustomFields(imported: List<CustomField>): Boolean {
        return toCustomFieldFingerprints() == imported.toCustomFieldFingerprints()
    }

    private fun List<CustomField>.toCustomFieldFingerprints(): List<CustomFieldFingerprint> {
        return mapIndexed { index, field ->
            CustomFieldFingerprint(
                title = field.title,
                value = field.value,
                isProtected = field.isProtected,
                sortOrder = index
            )
        }
    }

    private suspend fun importSecureItem(
        databaseId: Long,
        stored: MdbxStoredVaultEntry,
        payload: JSONObject,
        importedPasswordIds: Map<String, Long>,
        existing: SecureItem?
    ): Long? {
        val itemType = when (stored.entryType) {
            "note" -> ItemType.NOTE
            "totp" -> ItemType.TOTP
            "card" -> ItemType.BANK_CARD
            "document-ref" -> ItemType.DOCUMENT
            "billing-address" -> ItemType.BILLING_ADDRESS
            "payment-account" -> ItemType.PAYMENT_ACCOUNT
            else -> return null
        }
        val itemData = if (itemType == ItemType.TOTP) {
            remapImportedTotpBinding(payload.optString("item_data"), payload, importedPasswordIds)
        } else {
            payload.optString("item_data")
        }
        val storedItemData = encodeMdbxSensitiveValueForLocalStorage(
            value = itemData,
            itemType = itemType
        )
        val item = SecureItem(
            id = existing?.id ?: 0L,
            itemType = itemType,
            title = stored.title,
            notes = payload.optString("notes"),
            itemData = storedItemData,
            imagePaths = payload.optString("image_paths"),
            categoryId = existing?.categoryId,
            mdbxDatabaseId = databaseId,
            mdbxNativeRef = stored.nativeRef,
            mdbxFolderId = stored.collectionId ?: payload.optMdbxFolderId(),
            replicaGroupId = stored.entryId,
            syncStatus = existing?.syncStatus ?: "NONE",
            createdAt = Date(payload.optLong("created_at", existing?.createdAt?.time ?: System.currentTimeMillis())),
            updatedAt = existing?.updatedAt ?: Date(),
            isFavorite = payload.optBoolean("is_favorite", existing?.isFavorite ?: false),
            sortOrder = if (payload.has("sort_order")) {
                payload.optInt("sort_order", existing?.sortOrder ?: 0)
            } else {
                existing?.sortOrder ?: 0
            },
            isDeleted = stored.deleted,
            deletedAt = if(stored.deleted) existing?.deletedAt ?: Date() else null
        )
        if (existing != null) {
            if (!existing.matchesMdbxImport(item)) {
                secureItemDao.updateItem(item)
            }
            return existing.id
        }
        return secureItemDao.insertItem(item)
    }

    private fun SecureItem.matchesMdbxImport(imported: SecureItem): Boolean {
        return copy(itemData = "") == imported.copy(itemData = "") &&
            decryptMonicaCiphertextOrRaw(itemData) == decryptMonicaCiphertextOrRaw(imported.itemData)
    }

    private fun remapImportedTotpBinding(
        itemData: String,
        payload: JSONObject,
        importedPasswordIds: Map<String, Long>
    ): String {
        val boundPasswordEntryId = payload.optString("bound_password_entry_id")
            .takeIf { it.isNotBlank() }
            ?: return itemData
        val localPasswordId = importedPasswordIds[boundPasswordEntryId] ?: return itemData
        return runCatching {
            val remappedJson = JSONObject(securityManager.decryptDataIfMonicaCiphertext(itemData))
                .put("boundPasswordId",localPasswordId).toString()
            if (securityManager.looksLikeMonicaCiphertext(itemData)) {
                securityManager.encryptDataLegacyCompat(remappedJson)
            } else {
                remappedJson
            }
        }.getOrDefault(itemData)
    }

    private fun encodeMdbxSensitiveValueForLocalStorage(
        value: String,
        itemType: ItemType
    ): String {
        if (value.isBlank()) return value
        if (
            itemType != ItemType.TOTP &&
            itemType != ItemType.BANK_CARD &&
            itemType != ItemType.DOCUMENT &&
            itemType != ItemType.BILLING_ADDRESS &&
            itemType != ItemType.PAYMENT_ACCOUNT
        ) {
            return value
        }
        if (securityManager.looksLikeMonicaCiphertext(value)) {
            return value
        }
        return securityManager.encryptDataLegacyCompat(value)
    }

    private suspend fun restoreImportedBindings(
        payloadByEntryId: Map<String, JSONObject>,
        importedPasswordIds: Map<String, Long>,
        importedSecureItemIds: Map<String, Long>
    ) {
        importedPasswordIds.forEach { (entryId, localPasswordId) ->
            val payload = payloadByEntryId[entryId] ?: return@forEach
            val boundNoteEntryId = payload.optString("bound_note_entry_id")
                .takeIf { it.isNotBlank() }
                ?: return@forEach
            val localNoteId = importedSecureItemIds[boundNoteEntryId] ?: return@forEach
            val password = passwordEntryDao.getPasswordEntryById(localPasswordId) ?: return@forEach
            if (password.boundNoteId != localNoteId) {
                passwordEntryDao.updatePasswordEntry(password.copy(boundNoteId = localNoteId))
            }
        }
    }

    private suspend fun importPasskey(
        databaseId: Long,
        stored: MdbxStoredVaultEntry,
        payload: JSONObject,
        existing: PasskeyEntry?,
        importedPasswordIds: Map<String,Long>
    ) {
        val credentialId = payload.optString("credential_id")
        if (credentialId.isBlank()) return
        val prior = existing ?: passkeyDao.getPasskeysByCredentialId(credentialId).firstOrNull {
            it.rpId == payload.optString("rp_id") && it.bitwardenVaultId == null && it.keepassDatabaseId == null && (it.mdbxDatabaseId == null || it.mdbxDatabaseId == databaseId) }
        if(prior != null && !takagi.ru.monica.lansync.DevicePasskeyShape.matchesStoredPublicKey(context, prior, payload))
            throw takagi.ru.monica.lansync.LanSyncException("passkey_conflict", "passkey_projection_public_key_changed", prior.rpName)
        val localKey = if (payload.has("fido2_extensions")) MdbxPasskeyPayload.material(payload)
            else payload.optString("private_key_alias").ifEmpty { prior?.privateKeyAlias.orEmpty() }
        val keyStatus = when {
            payload.optString("key_status") == "portable" -> "SYNCED"
            PasskeyPrivateKeyStore.hasUsablePrivateKey(context, localKey) -> prior?.syncStatus?.takeUnless { it == "REFERENCE" } ?: "NONE"
            else -> "REFERENCE"
        }
        val backupEligibility = takagi.ru.monica.passkey.PasskeyBackupFlags.mergeEligibility(
            prior?.backupEligible, takagi.ru.monica.passkey.PasskeyBackupFlags.readBoolean(payload, "backup_eligible"),
            hasExistingCredential = prior != null)
        val backupState = takagi.ru.monica.passkey.PasskeyBackupFlags.readBoolean(payload, "backup_state") ?: prior?.backupState
        takagi.ru.monica.passkey.PasskeyBackupFlags.authenticatorFlags(backupEligibility, backupState)
        val passkey = PasskeyPrivateKeyStore.protectPasskey(context, PasskeyEntry(
            id = prior?.id ?: 0L,
            credentialId = credentialId,
            rpId = payload.optString("rp_id"),
            rpName = payload.optString("rp_name").ifBlank { stored.title },
            userId = payload.optString("user_id"),
            userName = payload.optString("user_name"),
            userDisplayName = payload.optString("user_display_name"),
            publicKeyAlgorithm = payload.optInt("public_key_algorithm", prior?.publicKeyAlgorithm ?: -7),
            publicKey = payload.optString("public_key").ifEmpty { prior?.publicKey.orEmpty() },
            privateKeyAlias = localKey,
            transports = payload.optString("transports", "internal"),
            aaguid = payload.optString("aaguid"),
            signCount = payload.optLong("sign_count", 0L),
            backupEligible = backupEligibility,
            backupState = backupState,
            notes = payload.optString("notes"),
            passkeyMode = payload.optString("passkey_mode", PasskeyEntry.MODE_LEGACY),
            mdbxDatabaseId = databaseId,
            mdbxNativeRef = stored.nativeRef,
            mdbxFolderId = stored.collectionId ?: payload.optMdbxFolderId(),
            createdAt = payload.optLong("created_at",existing?.createdAt ?: System.currentTimeMillis()),
            lastUsedAt = maxOf(payload.optLong("last_used_at",0L),prior?.lastUsedAt ?: 0L),
            useCount = maxOf(payload.optInt("use_count",0),prior?.useCount ?: 0),
            iconUrl = if(payload.has("icon_url")) payload.optString("icon_url").takeUnless { it.isBlank() || it == "null" } else existing?.iconUrl,
            isDiscoverable = payload.optBoolean("is_discoverable",existing?.isDiscoverable ?: true),
            isUserVerificationRequired = payload.optBoolean("is_user_verification_required",existing?.isUserVerificationRequired ?: true),
            isBackedUp = payload.optString("key_status") == "portable" || (prior?.isBackedUp ?: false),
            boundPasswordId = if(payload.has("bound_password_entry_id")) importedPasswordIds[payload.optString("bound_password_entry_id")] else existing?.boundPasswordId,
            categoryId = takagi.ru.monica.data.PasswordDatabase.getDatabase(context).categoryDao().getDeviceSyncCategories()
                .firstOrNull { it.mdbxDatabaseId == databaseId }?.id,
            syncStatus = keyStatus
        ))
        if (prior != null) {
            if (prior != passkey) {
                passkeyDao.update(passkey)
            }
        } else {
            passkeyDao.insert(passkey)
        }
    }

    private fun decryptMonicaCiphertextOrRaw(value: String): String {
        return runCatching { securityManager.decryptDataIfMonicaCiphertext(value) }.getOrDefault(value)
    }

    private fun JSONObject.optMdbxFolderId(): String? {
        return optString("mdbx_folder_id")
            .trim()
            .takeIf { it.isNotBlank() && !it.equals("root", ignoreCase = true) }
    }

    private suspend fun importAttachmentsFromVault(
        databaseId: Long,
        importedPasswordIds: Map<String, Long>,
        importedSecureItemIds: Map<String, Long>,
        checkSession: () -> Unit
    ) {
        if (importedPasswordIds.isEmpty() && importedSecureItemIds.isEmpty()) return
        val native = databaseDao.getDatabaseById(databaseId)?.engineTypeEnum == MdbxEngineType.RUST_MDBX2
        val attachments = vaultStore.readStoredAttachments(databaseId)
        checkSession()
        val ownerByEntryId = buildMap {
            importedPasswordIds.forEach { (entryId, roomId) ->
                put(entryId, AttachmentOwner.password(roomId))
            }
            importedSecureItemIds.forEach { (entryId, roomId) ->
                put(entryId, AttachmentOwner.secureItem(roomId))
            }
        }
        val activeAttachmentsByOwner = attachments
            .filterNot { it.deleted }
            .mapNotNull { stored ->
                val entryId = stored.entryId ?: stored.projectId
                ownerByEntryId[entryId]?.let { owner -> owner to stored }
            }
            .groupBy(keySelector = { it.first }, valueTransform = { it.second })

        // Include local-only owners so remote deletions still reconcile. Re-read each
        // candidate below before checking pending operations or replacing its rows.
        val ownersToCheck = activeAttachmentsByOwner.keys.toMutableSet()
        for (ids in importedPasswordIds.values.distinct().chunked(800)) {
            attachmentDao.parentsWithActiveAttachments(ids).mapTo(ownersToCheck) { AttachmentOwner.password(it) }
        }
        val secureItemBatches = importedSecureItemIds.values.distinct().chunked(800)
        for (ids in secureItemBatches) {
            attachmentDao.secureItemsWithActiveAttachments(ids).mapTo(ownersToCheck) { AttachmentOwner.secureItem(it) }
        }
        ownersToCheck.forEach { owner ->
            checkSession()
            val remoteAttachments = activeAttachmentsByOwner[owner].orEmpty()
            val localAttachments = activeAttachments(owner)
            // An upload/delete recovery intent is not a disposable display projection.
            if (localAttachments.any { it.mdbxPendingAction != null }) return@forEach
            if (localAttachments.all { attachmentStorage.exists(it.localPath) && !it.wrappedCek.isNullOrBlank() } &&
                (!native || localAttachments.map { it.mdbxAttachmentId }.sortedBy { it } ==
                    remoteAttachments.map { it.attachmentId }.sorted()) && localAttachments.matchesMdbxAttachments(remoteAttachments)) {
                return@forEach
            }

            replaceAttachmentProjection(owner, localAttachments, remoteAttachments, native, checkSession)
        }
        if (secureItemBatches.isEmpty()) return
        val imageSupport = takagi.ru.monica.attachments.LegacyImageAttachmentSupport(context)
        val attachmentFacade = takagi.ru.monica.attachments.AttachmentContainer.facade(context)
        for (ids in secureItemBatches) {
            for (item in secureItemDao.getItemsByIds(ids)) {
                checkSession()
                if (item.imagePaths.isNotBlank()) imageSupport.restoreMissing(item, attachmentFacade)
            }
        }
    }

    private suspend fun activeAttachments(owner: AttachmentOwner): List<Attachment> = when (owner.kind) {
        AttachmentOwner.Kind.PASSWORD -> attachmentDao.getActiveByParent(owner.id)
        AttachmentOwner.Kind.SECURE_ITEM -> attachmentDao.getActiveBySecureItem(owner.id)
    }

    private suspend fun replaceAttachmentProjection(
        owner: AttachmentOwner,
        previous: List<Attachment>,
        remote: List<MdbxStoredAttachment>,
        native: Boolean,
        checkSession: () -> Unit
    ) {
        val stagedPaths = mutableListOf<String>()
        try {
            val replacements = remote.map { stored ->
                checkSession()
                val wrappedCek = MdbxAttachmentCekPayload.toLocalWrappedCek(
                    storedValue = checkNotNull(stored.wrappedCek).also { check(it.isNotBlank()) },
                    wrapBase64 = securityManager::encryptData
                )
                val path = attachmentStorage.writeImportedCiphertext(stored.blob)
                stagedPaths.add(path)
                Attachment(
                    parentPasswordId = owner.passwordId,
                    parentSecureItemId = owner.secureItemId,
                    source = AttachmentSource.LOCAL.name,
                    mdbxAttachmentId = if (native) stored.attachmentId else null,
                    fileName = stored.fileName,
                    mimeType = stored.mimeType.ifBlank { "application/octet-stream" },
                    sizeBytes = stored.originalSize,
                    sha256Hex = stored.contentHash,
                    wrappedCek = wrappedCek,
                    localPath = path,
                    downloadState = AttachmentDownloadState.DOWNLOADED.name,
                    createdAt = stored.createdAtMillis,
                    updatedAt = stored.updatedAtMillis
                )
            }
            attachmentDao.commitMdbxAttachmentProjection {
                checkSession()
                // A concurrent upload or deletion may have registered its intent during file IO.
                check(activeAttachments(owner) == previous) { "Attachment projection changed" }
                previous.forEach { check(attachmentDao.deleteById(it.id) == 1) }
                replacements.forEach { check(attachmentDao.insert(it) > 0L) }
                checkSession()
            }
        } catch (failure: Throwable) {
            // Cancellation can be delivered while returning from an already committed Room transaction.
            withContext(NonCancellable) {
                runCatching { deleteUnreferencedAttachmentFiles(stagedPaths) }
                    .onFailure { failure.addSuppressed(it) }
            }
            throw failure
        }
        deleteUnreferencedAttachmentFiles(previous.mapNotNull { it.localPath })
    }

    private suspend fun deleteUnreferencedAttachmentFiles(paths: List<String>) {
        for (path in paths.distinct()) {
            if (path.endsWith(".enc") && File(path).name == path && attachmentDao.countByLocalPath(path) == 0) {
                attachmentStorage.delete(path)
            }
        }
    }

    private fun List<Attachment>.matchesMdbxAttachments(remoteAttachments: List<MdbxStoredAttachment>): Boolean {
        return map { it.toMdbxAttachmentFingerprint() }.sortedWith(attachmentFingerprintComparator) ==
            remoteAttachments.map { it.toAttachmentFingerprint() }.sortedWith(attachmentFingerprintComparator)
    }

    private val attachmentFingerprintComparator = compareBy<AttachmentFingerprint>(
        { it.fileName },
        { it.mimeType },
        { it.sizeBytes },
        { it.sha256Hex.orEmpty() },
        { it.createdAt },
        { it.updatedAt }
    )

    private fun Attachment.toMdbxAttachmentFingerprint(): AttachmentFingerprint =
        AttachmentFingerprint(
            fileName = fileName,
            mimeType = mimeType.ifBlank { "application/octet-stream" },
            sizeBytes = sizeBytes,
            sha256Hex = sha256Hex,
            createdAt = createdAt,
            updatedAt = updatedAt
        )

    private fun MdbxStoredAttachment.toAttachmentFingerprint(): AttachmentFingerprint =
        AttachmentFingerprint(
            fileName = fileName,
            mimeType = mimeType.ifBlank { "application/octet-stream" },
            sizeBytes = originalSize,
            sha256Hex = contentHash,
            createdAt = createdAtMillis,
            updatedAt = updatedAtMillis
        )

    private suspend fun refreshVaultFromSource(databaseId: Long) {
        val database = databaseDao.getDatabaseById(databaseId)
            ?: throw IllegalStateException("Vault not found")

        if (database.engineTypeEnum == MdbxEngineType.RUST_MDBX2) {
            when {
                database.sourceTypeEnum == MdbxSourceType.LOCAL_EXTERNAL -> {
                    val authorize = takagi.ru.monica.repository.mdbxAttachmentAuthorization()
                    check(refreshExternalVault(database, authorize)) { context.getString(R.string.mdbx_saved_pending_sync) }
                    return
                }
                database.isRemoteSource() -> {
                    synchronizeMdbx2Remote(database)
                    return
                }
            }
        }

        val workingCopy = database.workingCopyPath?.let { File(it) }
            ?: File(database.filePath).takeIf { database.storageLocationEnum == MdbxStorageLocation.INTERNAL }
            ?: throw IllegalStateException("Working copy not found")

        when (database.sourceTypeEnum) {
            MdbxSourceType.LOCAL_INTERNAL -> {
                if (!workingCopy.exists()) {
                    throw IllegalStateException("Local working copy missing: ${workingCopy.absolutePath}")
                }
            }
            MdbxSourceType.LOCAL_EXTERNAL -> {
                val sourceUri = Uri.parse(database.filePath)
                val sourceBytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("Cannot read external vault")
                workingCopy.parentFile?.mkdirs()
                if (!workingCopy.exists()) {
                    workingCopy.writeBytes(sourceBytes)
                    legacyVaultStore.validateExistingVaultFile(workingCopy)
                } else {
                    val incomingCopy = writeIncomingTempCopy(databaseId, sourceBytes)
                    try {
                        legacyVaultStore.applyIncomingVaultFile(databaseId, incomingCopy)
                    } finally {
                        incomingCopy.delete()
                    }
                }
            }
            MdbxSourceType.REMOTE_WEBDAV -> {
                val source = database.sourceId?.let { remoteSourceDao.getSourceById(it) }
                    ?: throw IllegalStateException("MDBX remote source not found")
                val sourceBytes = readRemoteVaultBytes(source)
                workingCopy.parentFile?.mkdirs()
                if (!workingCopy.exists()) {
                    workingCopy.writeBytes(sourceBytes)
                    legacyVaultStore.validateExistingVaultFile(workingCopy)
                } else {
                    val incomingCopy = writeIncomingTempCopy(databaseId, sourceBytes)
                    try {
                        legacyVaultStore.applyIncomingVaultFile(databaseId, incomingCopy)
                    } finally {
                        incomingCopy.delete()
                    }
                }
            }
            MdbxSourceType.REMOTE_GOOGLE_DRIVE -> error("Google Drive legacy copies are only available for migration")
            MdbxSourceType.REMOTE_ONEDRIVE -> {
                val source = database.sourceId?.let { remoteSourceDao.getSourceById(it) }
                    ?: throw IllegalStateException("MDBX OneDrive source not found")
                val sourceBytes = readOneDriveVaultBytes(source)
                workingCopy.parentFile?.mkdirs()
                if (!workingCopy.exists()) {
                    workingCopy.writeBytes(sourceBytes)
                    legacyVaultStore.validateExistingVaultFile(workingCopy)
                } else {
                    val incomingCopy = writeIncomingTempCopy(databaseId, sourceBytes)
                    try {
                        legacyVaultStore.applyIncomingVaultFile(databaseId, incomingCopy)
                    } finally {
                        incomingCopy.delete()
                    }
                }
            }
        }

        importEntriesFromVault(databaseId)
        databaseDao.updateDatabase(
            database.copy(
                lastSyncedAt = System.currentTimeMillis(),
                lastSyncStatus = MdbxSyncStatus.IN_SYNC.name,
                lastSyncError = null,
                workingCopyPath = workingCopy.absolutePath,
                cacheCopyPath = workingCopy.absolutePath,
                isOfflineAvailable = true
            )
        )
    }

    private suspend fun synchronizeMdbx2Remote(database: LocalMdbxDatabase): MdbxSyncStatus {
        val progress = VaultSyncReporter.forTarget(SyncTarget.MdbxVault(database.id))
        progress?.report(VaultSyncStep.CONNECT)
        mdbx2Repository.requireRemoteSyncInfo(database.id)
        val source = database.sourceId?.let { remoteSourceDao.getSourceById(it) }
            ?: throw IllegalStateException("MDBX2 remote source not found")
        val remotePath = source.remotePath.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("MDBX2 remote path missing")
        val transport = createMdbx2Transport(database, source)
        val state = mdbx2SyncStateStore.read(database.id)
        require(state.vaultId != null && state.bootstrapCheckpoint != null) {
            "MDBX2 remote sync is not initialized; reconnect the vault to register its bootstrap"
        }
        var repairMs = 0L
        val started = android.os.SystemClock.elapsedRealtime()
        val report = mdbx2RemoteSyncCoordinator.synchronize(
            databaseId = database.id,
            remoteVaultPath = remotePath,
            transport = transport
        ) {
            repairMs = measureTimeMillis { mdbx2Repository.repairReadablePasswordCiphertexts(database.id) }
        }
        val syncMs = android.os.SystemClock.elapsedRealtime() - started
        progress?.report(VaultSyncStep.REFRESH)
        val projectionMs = measureTimeMillis { importEntriesFromVault(database.id) }
        val status: MdbxSyncStatus
        progress?.report(VaultSyncStep.VERIFY)
        val completionMs = measureTimeMillis { status = mdbx2Repository.completeRemoteSync(database.id, report) }
        MdbxDiagLogger.append(
            "[MDBX][perf][remoteSync] databaseId=${database.id} repairMs=$repairMs syncIncludingRepairMs=$syncMs " +
                "projectionMs=$projectionMs completionMs=$completionMs uploaded=${report.uploadedSegments} " +
                "downloaded=${report.downloadedSegments} applied=${report.appliedCommits}"
        )
        progress?.recordPass(report.uploadedSegments, report.downloadedSegments, report.downloadedBlobs)
        return status
    }

    private suspend fun createMdbx2Transport(
        database: LocalMdbxDatabase,
        source: MdbxRemoteSource
    ): MdbxRemoteTransport {
        require(database.supports(MdbxCapability.REMOTE_SYNC)) {
            strings.get(R.string.mdbx_client_mode_unsupported)
        }
        val remotePath = MdbxRemoteSyncPaths.normalizePath(source.remotePath)
        require(remotePath.isNotBlank()) { "MDBX2 remote path missing" }
        return when (database.sourceTypeEnum) {
            MdbxSourceType.REMOTE_WEBDAV -> {
                val baseUrl = source.baseUrl?.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("MDBX WebDAV base URL missing")
                val username = source.usernameEncrypted?.let(securityManager::decryptData)
                    ?: throw IllegalStateException("MDBX WebDAV username missing")
                val password = source.passwordEncrypted?.let(securityManager::decryptData)
                    ?: throw IllegalStateException("MDBX WebDAV password missing")
                WebDavMdbxRemoteTransport(baseUrl, username, password, strings = strings)
            }
            MdbxSourceType.REMOTE_GOOGLE_DRIVE -> {
                val binding = GoogleMdbxBinding.decode(securityManager.decryptData(requireNotNull(source.usernameEncrypted)))
                GoogleDriveMdbxRemoteTransport.bound(context, binding, remotePath,
                    pendingUpload = database.lastSyncStatus == MdbxSyncStatus.PENDING_UPLOAD.name)
            }
            MdbxSourceType.REMOTE_ONEDRIVE -> {
                val accountId = source.usernameEncrypted?.let(securityManager::decryptData)
                    ?: throw IllegalStateException("MDBX OneDrive account ID missing")
                OneDriveMdbxRemoteTransport(context, accountId)
            }
            else -> throw IllegalArgumentException("MDBX2 remote transport requires a remote source")
        }
    }

    private fun writeIncomingTempCopy(databaseId: Long, bytes: ByteArray): File {
        val dir = File(context.cacheDir, "mdbx-incoming").apply { mkdirs() }
        return File(dir, "incoming-$databaseId-${UUID.randomUUID()}.mdbx").apply {
            writeBytes(bytes)
        }
    }

    private suspend fun readRemoteVaultBytes(source: MdbxRemoteSource): ByteArray {
        val baseUrl = source.baseUrl?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("MDBX remote source base URL missing")
        val username = source.usernameEncrypted?.let { securityManager.decryptData(it) }
            ?: throw IllegalStateException("MDBX remote username missing")
        val password = source.passwordEncrypted?.let { securityManager.decryptData(it) }
            ?: throw IllegalStateException("MDBX remote password missing")
        val remotePath = source.remotePath.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("MDBX remote path missing")
        val fileSource = WebDavMdbxFileSource(baseUrl, username, password, strings = strings)
        return fileSource.readFile(remotePath)
    }

    private suspend fun readOneDriveVaultBytes(source: MdbxRemoteSource): ByteArray {
        val accountId = source.usernameEncrypted?.let { securityManager.decryptData(it) }
            ?: throw IllegalStateException("MDBX OneDrive account ID missing")
        val remotePath = source.remotePath.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("MDBX OneDrive remote path missing")
        val fileSource = OneDriveMdbxFileSource(context, accountId)
        return fileSource.readFile(remotePath)
    }

    // ---

    sealed class OperationState {
        data object Idle : OperationState()
        data class Loading(val message: String) : OperationState()
        data class Success(val message: String) : OperationState()
        data class Error(val message: String) : OperationState()
    }

    enum class MdbxMigrationStage {
        PREFLIGHT,
        FOLDERS,
        ENTRIES,
        ATTACHMENTS,
        VERIFYING,
        IMPORTING
    }

    sealed class MdbxMigrationState {
        data object Hidden : MdbxMigrationState()
        data class Preparing(val sourceDatabaseId: Long) : MdbxMigrationState()
        data class Ready(val preview: MdbxMigrationPreview) : MdbxMigrationState()
        data class Running(
            val sourceDatabaseId: Long,
            val targetName: String,
            val stage: MdbxMigrationStage,
            val completed: Int,
            val total: Int
        ) : MdbxMigrationState()
        data class Success(
            val sourceDatabaseId: Long,
            val targetDatabaseId: Long,
            val targetName: String,
            val verification: MdbxMigrationVerification
        ) : MdbxMigrationState()
        data class Error(
            val sourceDatabaseId: Long,
            val message: String,
            val preview: MdbxMigrationPreview? = null
        ) : MdbxMigrationState()
    }

    sealed class MdbxConflictDialogState {
        data object Hidden : MdbxConflictDialogState()
        data class Visible(
            val databaseId: Long,
            val databaseName: String,
            val conflicts: List<MdbxConflictSummary> = emptyList(),
            val isLoading: Boolean = false
        ) : MdbxConflictDialogState()
    }

    sealed class MdbxDeltaDialogState {
        data object Hidden : MdbxDeltaDialogState()
        data class Visible(
            val databaseId: Long,
            val databaseName: String,
            val deltas: List<MdbxDeltaSummary> = emptyList(),
            val snapshots: List<MdbxSnapshotSummary> = emptyList(),
            val isLoading: Boolean = false,
            val selectedDiffCommitId: String? = null,
            val diffItems: List<MdbxCommitDiff> = emptyList(),
            val isDiffLoading: Boolean = false,
            val diffError: String? = null,
            val isSnapshotLoading: Boolean = false,
            val selectedStructureSnapshotId: String? = null,
            val structurePreview: MdbxStructurePreview? = null,
            val isStructureLoading: Boolean = false
        ) : MdbxDeltaDialogState()
    }

    sealed class MdbxHealthRepairState {
        data object Hidden : MdbxHealthRepairState()

        data class Planning(
            val databaseId: Long,
            val databaseName: String
        ) : MdbxHealthRepairState()

        data class Reviewing(
            val databaseId: Long,
            val databaseName: String,
            val plan: MdbxHealthRepairPlan,
            val decisions: Map<String, MdbxHealthRepairChoice> = emptyMap(),
            val currentIndex: Int = 0
        ) : MdbxHealthRepairState() {
            val currentItem: MdbxHealthRepairItem?
                get() = plan.conflictItems.getOrNull(currentIndex)

            val completedConflictCount: Int
                get() = decisions.size
        }

        data class Applying(
            val databaseId: Long,
            val databaseName: String,
            val itemCount: Int
        ) : MdbxHealthRepairState()

        data class Blocked(
            val databaseId: Long,
            val databaseName: String,
            val blockers: List<MdbxHealthRepairBlocker>
        ) : MdbxHealthRepairState()

        data class Failed(
            val databaseId: Long,
            val databaseName: String,
            val message: String
        ) : MdbxHealthRepairState()
    }

    sealed interface MdbxSnapshotCreateOutcome {
        data class Created(val snapshot: MdbxSnapshotSummary) : MdbxSnapshotCreateOutcome
        data object NoChanges : MdbxSnapshotCreateOutcome
        data class Failed(val error: Throwable) : MdbxSnapshotCreateOutcome
    }

    sealed class MdbxAdvancedDialogState {
        data object Hidden : MdbxAdvancedDialogState()
        data class Visible(
            val databaseId: Long,
            val databaseName: String,
            val diagnostics: MdbxVaultDiagnostics? = null,
            val exportedBundleJson: String? = null,
            val lastExportedBundle: MdbxSyncBundle? = null,
            val lastImportResult: MdbxApplyResult? = null,
            val lastBenchmarkResult: MdbxBenchmarkResult? = null,
            val message: String? = null,
            val isLoading: Boolean = false
        ) : MdbxAdvancedDialogState()
    }
}

private fun Throwable.toCommitDiffUserMessage(strings: StringResolver): String {
    val diagnostic = generateSequence(this) { it.cause }
        .mapNotNull(Throwable::message)
        .joinToString(" ")
    return if (
        diagnostic.contains("commit diff objects", ignoreCase = true) ||
        diagnostic.contains("resource limit", ignoreCase = true)
    ) {
        strings.get(R.string.mdbx_ui_history_diff_limit)
    } else {
        strings.get(R.string.mdbx_ui_history_diff_error, message ?: strings.get(R.string.import_data_unknown_error))
    }
}

private fun Throwable.toHealthRepairUserMessage(strings: StringResolver): String {
    val diagnostic = generateSequence(this) { it.cause }
        .mapNotNull(Throwable::message)
        .joinToString(" ")
    return when {
        diagnostic.contains("plan", ignoreCase = true) &&
            (diagnostic.contains("changed", ignoreCase = true) ||
                diagnostic.contains("token", ignoreCase = true) ||
                diagnostic.contains("stale", ignoreCase = true)) ->
            strings.get(R.string.mdbx_ui_repair_plan_changed)
        diagnostic.contains("block", ignoreCase = true) ->
            strings.get(R.string.mdbx_ui_repair_integrity_blocked)
        else -> strings.get(R.string.mdbx_ui_repair_error, message ?: strings.get(R.string.import_data_unknown_error))
    }
}

private fun MdbxHealthRepairApplyResult.healthRepairResultMessage(strings: StringResolver): String = when (status) {
    MdbxHealthRepairStatus.APPLIED -> when {
        healthy -> strings.get(R.string.mdbx_ui_repair_success, repairedCount)
        remainingIssues.isNotEmpty() ->
            strings.get(R.string.mdbx_ui_repair_partial_success, repairedCount, remainingIssues.size)
        else -> strings.get(R.string.mdbx_ui_repair_count, repairedCount)
    }
    MdbxHealthRepairStatus.CANCELLED -> strings.get(R.string.mdbx_ui_repair_cancelled)
    MdbxHealthRepairStatus.NO_CHANGES -> strings.get(R.string.mdbx_ui_repair_no_changes)
}

data class MdbxKeyFileSelection(
    val uri: String?,
    val name: String,
    val fingerprint: String,
    val bytes: ByteArray
) {
    val shortFingerprint: String
        get() = fingerprint.take(12)
}
