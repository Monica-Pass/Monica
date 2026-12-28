package takagi.ru.monica.steam.ui

import takagi.ru.monica.security.SessionManager
import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.io.BufferedReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import takagi.ru.monica.R
import takagi.ru.monica.attachments.AttachmentContainer
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.repository.MdbxRepository
import takagi.ru.monica.steam.data.transferNativeSteam
import takagi.ru.monica.steam.data.requirePortableSteam
import takagi.ru.monica.steam.data.requireSteamMaFilePreserved
import takagi.ru.monica.repository.mdbxAttachmentAuthorization
import takagi.ru.monica.repository.Mdbx2NativeReadSessions
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import takagi.ru.monica.repository.MdbxRepositoryFactory
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.steam.core.SteamTotp
import takagi.ru.monica.steam.data.SteamAccount
import takagi.ru.monica.steam.data.SteamAccountRepository
import takagi.ru.monica.steam.data.localSteamEnrollment
import takagi.ru.monica.steam.data.requireSafeMaFileImport
import takagi.ru.monica.steam.data.SteamBitwardenAccountRecord
import takagi.ru.monica.steam.data.SteamBitwardenAccountStore
import takagi.ru.monica.steam.data.SteamDatabase
import takagi.ru.monica.steam.data.SteamKeePassAccountRecord
import takagi.ru.monica.steam.data.SteamKeePassAccountStore
import takagi.ru.monica.steam.data.SteamMaFileTransferAction
import takagi.ru.monica.steam.data.SteamMdbxAccountRecord
import takagi.ru.monica.steam.data.SteamMdbxAccountStore
import takagi.ru.monica.steam.data.SteamStorageTarget
import takagi.ru.monica.steam.data.executeSteamTransfer
import takagi.ru.monica.steam.data.SteamStorageSource
import takagi.ru.monica.steam.diagnostics.SteamDiagLogger
import takagi.ru.monica.steam.importer.SteamMaFileBackupCodec
import takagi.ru.monica.steam.importer.SteamMaFileParser
import takagi.ru.monica.steam.importer.SteamMaFilePayload
import takagi.ru.monica.steam.market.SteamInventoryGame
import takagi.ru.monica.steam.market.SteamInventoryItem
import takagi.ru.monica.steam.market.SteamInventoryItemStack
import takagi.ru.monica.steam.market.SteamInventoryOverview
import takagi.ru.monica.steam.market.SteamInventoryService
import takagi.ru.monica.steam.market.SteamBatchSellEntry
import takagi.ru.monica.steam.market.SteamMarketListing
import takagi.ru.monica.steam.market.SteamMarketListingsPage
import takagi.ru.monica.steam.market.SteamMarketHistoryPoint
import takagi.ru.monica.steam.market.SteamMarketPrice
import takagi.ru.monica.steam.market.SteamMarketQuote
import takagi.ru.monica.steam.market.SteamMarketService
import takagi.ru.monica.steam.market.SteamWalletInfo
import takagi.ru.monica.steam.market.findNewSteamMarketConfirmations
import takagi.ru.monica.steam.market.isMarketListingConfirmation
import takagi.ru.monica.steam.market.mergeSteamInventoryStacks
import takagi.ru.monica.steam.market.removeCancelledSteamMarketListings
import takagi.ru.monica.steam.network.SteamApiException
import takagi.ru.monica.steam.network.SteamAuthenticatorService
import takagi.ru.monica.steam.network.SteamAuthorizedDevice
import takagi.ru.monica.steam.network.SteamAuthorizedDeviceService
import takagi.ru.monica.steam.network.SteamBatchResult
import takagi.ru.monica.steam.network.SteamConfirmation
import takagi.ru.monica.steam.network.SteamConfirmationService
import takagi.ru.monica.steam.network.SteamLoginApprovalService
import takagi.ru.monica.steam.network.SteamPendingLogin
import takagi.ru.monica.steam.network.SteamQrChallenge
import takagi.ru.monica.steam.network.SteamSessionRefreshService
import takagi.ru.monica.steam.service.SteamLoginImportService
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.utils.KeePassKdbxService

enum class SteamMarketActionType {
    SELL,
    CANCEL_LISTING
}

data class SteamMarketActionResult(
    val action: SteamMarketActionType,
    val success: Boolean,
    val affectedCount: Int = 0,
    val failedCount: Int = 0,
    val requiresConfirmation: Boolean = false,
    val autoConfirmed: Boolean = false,
    val message: String? = null
)

private data class SteamCancelListingsOutcome(
    val cancelledIds: Set<String>,
    val failedCount: Int,
    val message: String?
)

data class SteamInventoryMarketUiState(
    val language: String = "english",
    val overview: SteamInventoryOverview? = null,
    val selectedGame: SteamInventoryGame? = null,
    val inventoryStacks: List<SteamInventoryItemStack> = emptyList(),
    val inventoryLastAssetId: String? = null,
    val inventoryHasMore: Boolean = false,
    val inventoryLoading: Boolean = false,
    val inventoryLoadingMore: Boolean = false,
    val inventoryError: String? = null,
    val listings: List<SteamMarketListing> = emptyList(),
    val listingsTotal: Int = 0,
    val listingsNextStart: Int = 0,
    val listingsHasMore: Boolean = false,
    val listingsLoading: Boolean = false,
    val listingsLoadingMore: Boolean = false,
    val listingsError: String? = null,
    val quoteItemKey: String? = null,
    val quotePrice: SteamMarketPrice? = null,
    val quoteHistory: List<SteamMarketHistoryPoint> = emptyList(),
    val quoteLoading: Boolean = false,
    val batchQuotes: Map<String, SteamMarketQuote> = emptyMap(),
    val batchQuoteLoading: Boolean = false,
    val batchQuoteCompleted: Int = 0,
    val batchQuoteTotal: Int = 0,
    val batchQuoteError: String? = null,
    val actionLoading: Boolean = false,
    val lastActionResult: SteamMarketActionResult? = null
)

private data class SteamSellOutcome(
    val listedByStackKey: Map<String, Int>,
    val requiresConfirmation: Boolean,
    val autoConfirmed: Boolean,
    val message: String?
) {
    val listedCount: Int
        get() = listedByStackKey.values.sum()
}

data class SteamAccountLogins(
    val accountId: Long,
    val steamId: String,
    val requests: List<SteamPendingLogin>,
    val failed: Boolean = false,
    @StringRes val failureMessage: Int? = null
)

internal fun SteamUiState.loginsFor(account: SteamAccount) = pendingLogins.firstOrNull {
    it.accountId == account.id && it.steamId == account.steamId && account.canApproveLogins
}

data class SteamUiState(
    val storageSource: SteamStorageSource = SteamStorageSource.Local,
    val folderId: String? = null,
    val accounts: List<SteamAccount> = emptyList(),
    val selectedAccountId: Long? = null,
    val currentCode: String = "",
    val secondsRemaining: Int = 30,
    val periodProgress: Float = 1f,
    val confirmations: List<SteamConfirmation> = emptyList(),
    val pendingLogins: List<SteamAccountLogins> = emptyList(),
    val authorizedDevices: List<SteamAuthorizedDevice> = emptyList(),
    val selectedConfirmationIds: Set<String> = emptySet(),
    val inventoryMarket: SteamInventoryMarketUiState = SteamInventoryMarketUiState(),
    val loginBusy: Boolean = false,
    val lastEnrolledAccountId: Long? = null,
    val pendingLoginChallenge: SteamLoginChallengeUi? = null,
    val pendingQrLoginChallenge: SteamQrLoginChallengeUi? = null,
    val pendingMaFileSteamIdRequest: SteamMaFileSteamIdRequestUi? = null,
    val loading: Boolean = false,
    val message: String? = null
)

data class SteamLoginChallengeUi(
    val pendingSessionId: String,
    val steamId: String,
    val confirmationType: Int,
    val message: String,
    val requiresCode: Boolean,
    val canPoll: Boolean,
    val canUseMonicaCode: Boolean
)

data class SteamQrLoginChallengeUi(
    val pendingSessionId: String,
    val challengeUrl: String
)

data class SteamMaFileSteamIdRequestUi(
    val maFileUri: Uri,
    val manifestUri: Uri?,
    val password: String,
    val displayName: String,
    val fileName: String
)

class SteamViewModel(
    private val appContext: Context,
    private val repository: SteamAccountRepository,
    private val mdbxRepository: MdbxRepository? = null,
    private val keepassAccountStore: SteamKeePassAccountStore? = null,
    private val bitwardenAccountStore: SteamBitwardenAccountStore? = null,
    private val parser: SteamMaFileParser = SteamMaFileParser(),
    private val confirmationService: SteamConfirmationService = SteamConfirmationService(),
    private val authenticatorService: SteamAuthenticatorService = SteamAuthenticatorService(),
    private val authorizedDeviceService: SteamAuthorizedDeviceService = SteamAuthorizedDeviceService(),
    private val loginApprovalService: SteamLoginApprovalService = SteamLoginApprovalService(),
    private val sessionRefreshService: SteamSessionRefreshService = SteamSessionRefreshService(),
    private val loginImportService: SteamLoginImportService = SteamLoginImportService(AppLocaleStringResolver(appContext)),
    private val inventoryService: SteamInventoryService = SteamInventoryService(),
    private val marketService: SteamMarketService = SteamMarketService()
) : ViewModel() {
    private val _uiState = MutableStateFlow(SteamUiState(
        folderId = readSteamFolderId(appContext, SteamStorageSource.Local)
    ))
    val uiState: StateFlow<SteamUiState> = _uiState.asStateFlow()
    private var sourceLoadJob: Job? = null
    private var transferInProgress = false
    private var pendingLoginPollJob: Job? = null
    private var loginJob: Job? = null
    private var approvalPollInFlight = false
    private val mdbxAccountStore = mdbxRepository?.let { SteamMdbxAccountStore(it, parser) }
    private var localAccounts: List<SteamAccount> = emptyList()
    private var mdbxAccountRecords: List<SteamMdbxAccountRecord> = emptyList()
    private var keepassAccountRecords: List<SteamKeePassAccountRecord> = emptyList()
    private var bitwardenAccountRecords: List<SteamBitwardenAccountRecord> = emptyList()
    private var pendingLoginDisplayName: String? = null
    private var pendingLoginCredentialEntryId: Long? = null
    private var pendingLoginCompletionAccountId: Long? = null
    private var pendingLoginRebindAccount = false
    private var inventoryLoadGeneration: Long = 0L
    private var confirmationGeneration = 0L
    private var confirmationRead = 0L
    private var submittingConfirmation = false
    private var marketListingsJob: Job? = null
    private var marketQuoteGeneration: Long = 0L
    private var batchQuoteGeneration: Long = 0L

    private val nativeRevocation = Mdbx2NativeReadSessions.onRevoke {
        mdbxAccountRecords = emptyList()
        if (_uiState.value.storageSource is SteamStorageSource.Mdbx) {
            sourceLoadJob?.cancel()
            updateForAccounts(emptyList(), System.currentTimeMillis(), _uiState.value.storageSource, clearAccountScopedState = true)
        }
    }
    override fun onCleared() { nativeRevocation.close(); super.onCleared() }

    private val loginReads = mutableMapOf<Long, Job>()
    private val responding = mutableSetOf<Pair<Long, Long>>()
    private val refreshAfterRead = mutableSetOf<Long>()
    private val loginSlots = Semaphore(2)
    private val refreshLocks = java.util.concurrent.ConcurrentHashMap<Pair<SteamStorageSource, Long>, Mutex>()
    @Volatile private var loginEpoch = 0L

    private fun invalidateLoginReads() {
        inventoryLoadGeneration++
        confirmationGeneration++
        cancelSteamLoginChallenge()
        loginEpoch++
        refreshAfterRead.clear()
        loginReads.values.toList().forEach { it.cancel() }
        loginReads.clear()
    }

    init {
        viewModelScope.launch {
            SessionManager.lockGeneration.collect {
                invalidateLoginReads()
                _uiState.value = _uiState.value.copy(
                    pendingLogins = emptyList(), confirmations = emptyList(), selectedConfirmationIds = emptySet()
                )
            }
        }
        SteamDiagLogger.initialize(appContext.applicationContext)
        viewModelScope.launch {
            repository.observeAccounts().collect { accounts ->
                localAccounts = accounts
                if (_uiState.value.storageSource is SteamStorageSource.Local) {
                    updateForAccounts(
                        accounts = accounts,
                        nowMillis = System.currentTimeMillis(),
                        storageSource = SteamStorageSource.Local
                    )
                }
            }
        }
        viewModelScope.launch {
            while (isActive) {
                updateCodeTick(System.currentTimeMillis())
                delay(CODE_TICK_INTERVAL_MS)
            }
        }
        val initialSource = readSteamStorageSource(appContext)
        if (initialSource !is SteamStorageSource.Local) {
            selectStorageSource(initialSource, persist = false)
        }
    }

    internal fun selectFolderFilter(filter: SteamFolderFilter) {
        if (transferInProgress) return
        selectStorageSource(filter.source)
        saveSteamFolderId(appContext, filter.source, filter.folderId)
        _uiState.value = _uiState.value.copy(folderId = filter.folderId)
    }

    fun selectStorageSource(
        source: SteamStorageSource,
        persist: Boolean = true,
        forceRefresh: Boolean = false
    ) {
        if (transferInProgress) return
        if (!forceRefresh && source == _uiState.value.storageSource) return
        invalidateLoginReads()
        sourceLoadJob?.cancel()
        if (persist) saveSteamStorageSource(appContext, source)
        _uiState.value = _uiState.value.copy(folderId = readSteamFolderId(appContext, source))
        when (source) {
            SteamStorageSource.Local -> {
                setLoading(false)
                mdbxAccountRecords = emptyList()
                keepassAccountRecords = emptyList()
                bitwardenAccountRecords = emptyList()
                updateForAccounts(
                    accounts = localAccounts,
                    nowMillis = System.currentTimeMillis(),
                    storageSource = SteamStorageSource.Local,
                    clearAccountScopedState = true
                )
            }
            is SteamStorageSource.Mdbx -> {
                sourceLoadJob = viewModelScope.launch {
                    keepassAccountRecords = emptyList()
                    bitwardenAccountRecords = emptyList()
                    val store = mdbxAccountStore
                    if (store == null) {
                        setMessage(R.string.steam_cannot_load_mdbx_accounts)
                        return@launch
                    }
                    _uiState.value = _uiState.value.copy(
                        storageSource = source,
                        accounts = emptyList(),
                        selectedAccountId = null,
                        confirmations = emptyList(),
                        pendingLogins = emptyList(),
                        authorizedDevices = emptyList(),
                        selectedConfirmationIds = emptySet(),
                        inventoryMarket = SteamInventoryMarketUiState()
                    )
                    setLoading(true)
                    val authorize = mdbxAttachmentAuthorization()
                    runCatching {
                        withContext(Dispatchers.IO) { store.loadAccounts(source.databaseId) }
                    }.onSuccess { records ->
                        kotlinx.coroutines.currentCoroutineContext().ensureActive(); authorize()
                        mdbxAccountRecords = records
                        updateForAccounts(
                            accounts = records.map { it.account },
                            nowMillis = System.currentTimeMillis(),
                            storageSource = source,
                            clearAccountScopedState = true
                        )
                    }.onFailure { error ->
                        if (error is kotlinx.coroutines.CancellationException) throw error
                        mdbxAccountRecords = emptyList()
                        _uiState.value = _uiState.value.copy(accounts = emptyList())
                        setMessage(error.message ?: appContext.getString(R.string.steam_cannot_load_mdbx_accounts))
                    }
                    setLoading(false)
                }
            }
            is SteamStorageSource.KeePass -> {
                sourceLoadJob = viewModelScope.launch {
                    mdbxAccountRecords = emptyList()
                    bitwardenAccountRecords = emptyList()
                    _uiState.value = _uiState.value.copy(
                        storageSource = source,
                        accounts = emptyList(),
                        selectedAccountId = null,
                        confirmations = emptyList(),
                        pendingLogins = emptyList(),
                        authorizedDevices = emptyList(),
                        selectedConfirmationIds = emptySet(),
                        inventoryMarket = SteamInventoryMarketUiState()
                    )
                    setLoading(true)
                    runCatching {
                        val store = keepassAccountStore
                            ?: throw IllegalStateException(appContext.getString(R.string.steam_keepass_storage_unavailable))
                        withContext(Dispatchers.IO) { store.loadAccounts(source.databaseId) }
                    }.onSuccess { records ->
                        keepassAccountRecords = records
                        updateForAccounts(
                            accounts = records.map { it.account },
                            nowMillis = System.currentTimeMillis(),
                            storageSource = source,
                            clearAccountScopedState = true
                        )
                    }.onFailure { error ->
                        if (error is kotlinx.coroutines.CancellationException) throw error
                        keepassAccountRecords = emptyList()
                        _uiState.value = _uiState.value.copy(accounts = emptyList())
                        setMessage(error.message ?: appContext.getString(R.string.steam_cannot_load_keepass_accounts))
                    }
                    setLoading(false)
                }
            }
            is SteamStorageSource.Bitwarden -> {
                sourceLoadJob = viewModelScope.launch {
                    mdbxAccountRecords = emptyList()
                    keepassAccountRecords = emptyList()
                    _uiState.value = _uiState.value.copy(
                        storageSource = source,
                        accounts = emptyList(),
                        selectedAccountId = null,
                        confirmations = emptyList(),
                        pendingLogins = emptyList(),
                        authorizedDevices = emptyList(),
                        selectedConfirmationIds = emptySet(),
                        inventoryMarket = SteamInventoryMarketUiState()
                    )
                    setLoading(true)
                    runCatching {
                        val store = bitwardenAccountStore
                            ?: throw IllegalStateException(appContext.getString(R.string.steam_bitwarden_storage_unavailable))
                        withContext(Dispatchers.IO) {
                            store.loadAccounts(source.vaultId, refreshRemote = true)
                        }
                    }.onSuccess { records ->
                        bitwardenAccountRecords = records
                        updateForAccounts(
                            accounts = records.map { it.account },
                            nowMillis = System.currentTimeMillis(),
                            storageSource = source,
                            clearAccountScopedState = true
                        )
                    }.onFailure { error ->
                        if (error is kotlinx.coroutines.CancellationException) throw error
                        bitwardenAccountRecords = emptyList()
                        _uiState.value = _uiState.value.copy(accounts = emptyList())
                        setMessage(error.message ?: appContext.getString(R.string.steam_cannot_load_bitwarden_accounts))
                    }
                    setLoading(false)
                }
            }
        }
    }

    fun selectAccount(id: Long) {
        val selectedId = _uiState.value.accounts.firstOrNull { it.id == id }?.id ?: return
        selectRuntimeAccount(selectedId)
        if (_uiState.value.storageSource !is SteamStorageSource.Local) {
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.select(selectedId)
        }
    }

    internal fun refreshLoginAccounts() {
        if (!SessionManager.isUnlocked.value) return
        _uiState.value.accounts.filter { it.canApproveLogins }.forEach {
            refreshPendingLogins(silent = true, accountId = it.id)
        }
    }

    fun updateSortOrders(items: List<Pair<Long, Int>>) {
        if (_uiState.value.storageSource !is SteamStorageSource.Local) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateSortOrders(items)
        }
    }

    fun updateDisplayName(accountId: Long, displayName: String) {
        viewModelScope.launch {
            runCatching {
                val storedAccount = accountById(accountId) ?: return@launch
                val normalizedDisplayName = displayName.trim()
                    .ifBlank { storedAccount.accountName.ifBlank { storedAccount.steamId } }
                when (val source = _uiState.value.storageSource) {
                    SteamStorageSource.Local -> withContext(Dispatchers.IO) {
                        repository.updateDisplayName(accountId, displayName)
                    }
                    is SteamStorageSource.Mdbx -> {
                        val store = mdbxAccountStore
                            ?: throw IllegalStateException(appContext.getString(R.string.steam_cannot_load_mdbx_accounts))
                        val record = mdbxAccountRecords.firstOrNull { it.account.id == accountId }
                            ?: return@launch
                        withContext(Dispatchers.IO) {
                            store.upsertAccount(
                                databaseId = source.databaseId,
                                entryId = record.entryId,
                                account = storedAccount.copy(
                                    displayName = normalizedDisplayName,
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        }
                        reloadMdbxAccounts(source)
                    }
                    is SteamStorageSource.KeePass -> {
                        val store = keepassAccountStore
                            ?: throw IllegalStateException(appContext.getString(R.string.steam_keepass_storage_unavailable))
                        val record = keepassAccountRecords.firstOrNull { it.account.id == accountId }
                            ?: return@launch
                        withContext(Dispatchers.IO) {
                            store.upsertAccount(
                                databaseId = source.databaseId,
                                entryUuid = record.entryUuid,
                                groupPath = record.groupPath,
                                account = storedAccount.copy(
                                    displayName = normalizedDisplayName,
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        }
                        reloadKeePassAccounts(source)
                    }
                    is SteamStorageSource.Bitwarden -> {
                        val store = bitwardenAccountStore
                            ?: throw IllegalStateException(appContext.getString(R.string.steam_bitwarden_storage_unavailable))
                        val record = bitwardenAccountRecords.firstOrNull { it.account.id == accountId }
                            ?: return@launch
                        withContext(Dispatchers.IO) {
                            store.upsertAccount(
                                vaultId = source.vaultId,
                                existingPasswordEntryId = record.passwordEntryId,
                                account = storedAccount.copy(
                                    displayName = normalizedDisplayName,
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        }
                        reloadBitwardenAccounts(source)
                    }
                }
            }.onSuccess {
                setMessage(R.string.steam_remark_updated)
            }.onFailure { error ->
                setMessage(error.message ?: appContext.getString(R.string.steam_import_failed))
            }
        }
    }

    fun clearMessage() {
        _uiState.value = _uiState.value.copy(message = null)
    }

    fun clearPendingMaFileSteamIdRequest() {
        _uiState.value = _uiState.value.copy(pendingMaFileSteamIdRequest = null)
    }

    private var fileImportJob: Job? = null

    fun importMaFile(
        maFileUri: Uri,
        manifestUri: Uri?,
        password: String,
        displayName: String,
        steamId: String,
        allowMissingSteamId: Boolean = false
    ) {
        if (fileImportJob?.isActive == true) return
        val destination = _uiState.value.storageSource
        val generation = SessionManager.lockGeneration.value
        fileImportJob = viewModelScope.launch {
            setLoading(true)
            runCatching {
                val maFileText = readText(maFileUri)
                val manifestText = manifestUri?.let { readText(it) }
                val payload = parser.parse(
                    maFileContent = maFileText,
                    fileName = maFileUri.lastPathSegment,
                    manifestContent = manifestText,
                    password = password.takeIf { it.isNotEmpty() },
                    displayNameOverride = displayName,
                    steamIdOverride = steamId.takeIf { it.isNotBlank() },
                    allowMissingSteamId = allowMissingSteamId,
                    validateImportIdentity = true
                )
                check(destination == _uiState.value.storageSource && generation == SessionManager.lockGeneration.value) {
                    appContext.getString(R.string.steam_message_session_expired)
                }
                // A file import must not silently replace another token or erase a working session.
                _uiState.value.accounts.filter { it.steamId == payload.steamId }.forEach {
                    it.requireSafeMaFileImport(payload)
                }
                saveMaFilePayload(payload, protectImport = true)
            }.onSuccess {
                _uiState.value = _uiState.value.copy(pendingMaFileSteamIdRequest = null)
                setMessage(
                    if (allowMissingSteamId) {
                        R.string.steam_account_imported_code_only
                    } else {
                        R.string.steam_account_imported
                    }
                )
            }.onFailure { error ->
                if (error.message == "maFile missing steamid" && steamId.isBlank()) {
                    _uiState.value = _uiState.value.copy(
                        pendingMaFileSteamIdRequest = SteamMaFileSteamIdRequestUi(
                            maFileUri = maFileUri,
                            manifestUri = manifestUri,
                            password = password,
                            displayName = displayName,
                            fileName = maFileUri.lastPathSegment.orEmpty()
                        )
                    )
                } else {
                    setMessage(steamImportErrorMessage(error))
                }
            }
            setLoading(false)
        }
    }

    fun importCodeOnlyKey(displayName: String, accountName: String, sharedSecret: String) {
        viewModelScope.launch {
            setLoading(true)
            runCatching {
                val resolvedAccountName = accountName.trim().ifBlank { displayName.trim() }
                    .ifBlank { "Steam" }
                val resolvedDisplayName = displayName.trim().ifBlank { resolvedAccountName }
                val maFileJson = JsonObject(
                    mapOf(
                        "account_name" to JsonPrimitive(resolvedAccountName),
                        "shared_secret" to JsonPrimitive(sharedSecret.trim()),
                        "monica_display_name" to JsonPrimitive(resolvedDisplayName),
                        "monica_missing_steamid" to JsonPrimitive(true)
                    )
                ).toString()
                val payload = parser.parse(
                    maFileContent = maFileJson,
                    fileName = null,
                    displayNameOverride = resolvedDisplayName,
                    allowMissingSteamId = true
                )
                saveMaFilePayload(payload)
            }.onSuccess {
                setMessage(R.string.steam_account_imported_code_only)
            }.onFailure { error ->
                setMessage(steamImportErrorMessage(error))
            }
            setLoading(false)
        }
    }

    private fun steamImportErrorMessage(error: Throwable): String {
        return when (error.message) {
            "Conflicting maFile SteamIDs" -> appContext.getString(R.string.steam_import_conflict)
            "maFile missing steamid" -> appContext.getString(R.string.steam_mafile_missing_steamid_message)
            "Invalid SteamID" -> appContext.getString(R.string.steam_mafile_invalid_steamid_message)
            else -> error.message ?: appContext.getString(R.string.steam_import_failed)
        }
    }

    // All login controls share this main-thread gate. A second tap is discarded, never queued.
    private fun launchLogin(block: suspend () -> Unit) {
        if (!SessionManager.isUnlocked.value || _uiState.value.loginBusy) return
        _uiState.value = _uiState.value.copy(loginBusy = true)
        val previous = loginJob
        loginJob = viewModelScope.launch {
            try {
                previous?.join()
                block()
            } finally {
                if (isActive) _uiState.value = _uiState.value.copy(loginBusy = false)
            }
        }
    }

    private fun prepareLocalEnrollment(): Boolean {
        val state = _uiState.value
        if (!SessionManager.isUnlocked.value || state.loginBusy || transferInProgress ||
            state.pendingLoginChallenge != null) return false
        if (state.storageSource != SteamStorageSource.Local || state.folderId != null) {
            selectFolderFilter(SteamFolderFilter(SteamStorageSource.Local))
        }
        return true
    }

    fun beginSteamLogin(
        userName: String,
        password: String,
        displayName: String = "",
        credentialEntryId: Long? = null
    ) {
        if (!prepareLocalEnrollment()) return
        launchLogin {
            clearPendingLoginTarget()
            pendingLoginDisplayName = displayName.trim().takeIf { it.isNotBlank() }
            pendingLoginCredentialEntryId = credentialEntryId
            handleLoginResult(loginImportService.beginLogin(userName, password))
        }
    }

    fun beginSteamIdCompletionLogin(
        accountId: Long,
        userName: String,
        password: String,
        credentialEntryId: Long? = null
    ) {
        val account = accountById(accountId) ?: return
        if (account.hasRealSteamId) return
        beginAccountLogin(accountId, userName, password, credentialEntryId, rebind = false)
    }

    fun beginSteamAccountRebindLogin(
        accountId: Long,
        userName: String,
        password: String,
        credentialEntryId: Long? = null
    ) {
        accountById(accountId) ?: return
        beginAccountLogin(accountId, userName, password, credentialEntryId, rebind = true)
    }

    private fun beginAccountLogin(
        accountId: Long,
        userName: String,
        password: String,
        credentialEntryId: Long?,
        rebind: Boolean
    ) {
        if (_uiState.value.pendingLoginChallenge != null) return
        launchLogin {
            pendingLoginCompletionAccountId = accountId
            pendingLoginRebindAccount = rebind
            pendingLoginDisplayName = null
            pendingLoginCredentialEntryId = credentialEntryId
            handleLoginResult(loginImportService.beginSessionLogin(userName, password))
        }
    }

    fun beginSteamQrLogin(displayName: String = "") {
        if (!prepareLocalEnrollment()) return
        launchLogin {
            pendingLoginPollJob?.cancel()
            pendingLoginPollJob?.join()
            loginImportService.clearPendingSessions()
            clearPendingLoginTarget()
            pendingLoginDisplayName = displayName.trim().takeIf { it.isNotBlank() }
            _uiState.value = _uiState.value.copy(pendingQrLoginChallenge = null)
            when (val result = loginImportService.beginQrLogin()) {
                is SteamLoginImportService.QrLoginResult.ChallengeRequired -> {
                    _uiState.value = _uiState.value.copy(
                        pendingQrLoginChallenge = SteamQrLoginChallengeUi(result.pendingSessionId, result.challengeUrl)
                    )
                    startPendingQrLoginPolling(result.pendingSessionId)
                }
                is SteamLoginImportService.QrLoginResult.LoginChallengeRequired -> handleLoginChallenge(result.challenge)
                is SteamLoginImportService.QrLoginResult.ReadyForImport -> handleLoginResult(result.result)
                is SteamLoginImportService.QrLoginResult.Failure -> {
                    pendingLoginDisplayName = null
                    setMessage(result.message)
                }
            }
        }
    }

    fun submitSteamLoginCode(code: String) {
        val challenge = _uiState.value.pendingLoginChallenge ?: return
        if (!challenge.requiresCode || code.isBlank()) return
        launchLogin {
            // Let an in-flight approval poll finish before deciding whether a code is still needed.
            if (!approvalPollInFlight) pendingLoginPollJob?.cancel()
            pendingLoginPollJob?.join()
            if (_uiState.value.pendingLoginChallenge?.pendingSessionId != challenge.pendingSessionId) return@launchLogin
            handleLoginResult(loginImportService.submitSteamGuardCode(
                pendingSessionId = challenge.pendingSessionId,
                code = code,
                confirmationType = challenge.confirmationType,
                enrollment = localSteamEnrollment(AppLocaleStringResolver(appContext), pendingLoginDisplayName) {
                    repository
                }
            ))
        }
    }

    fun confirmSteamAuthenticatorImport(id: String) {
        val challenge = _uiState.value.pendingLoginChallenge ?: return
        if (challenge.pendingSessionId != id || challenge.confirmationType != SteamLoginImportService.AUTHENTICATOR_CONSENT) return
        launchLogin { handleLoginResult(loginImportService.confirmAuthenticatorImport(id)) }
    }

    private suspend fun handleLoginResult(result: SteamLoginImportService.LoginResult) {
        when (result) {
            is SteamLoginImportService.LoginResult.ReadyForImport -> {
                val successMessage = saveLoginResultSafely(result, pendingLoginDisplayName)
                pendingLoginDisplayName = null
                _uiState.value = _uiState.value.copy(pendingLoginChallenge = null, pendingQrLoginChallenge = null)
                successMessage?.let(::setMessage)
            }
            is SteamLoginImportService.LoginResult.ChallengeRequired -> handleLoginChallenge(result)
            is SteamLoginImportService.LoginResult.Failure -> {
                val challenge = _uiState.value.pendingLoginChallenge
                if (result.retryable && challenge?.requiresCode == true) {
                    if (challenge.canPoll) {
                        _uiState.value = _uiState.value.copy(pendingLoginChallenge = challenge.copy(canPoll = false, message = result.message))
                    }
                } else {
                    loginImportService.clearPendingSessions()
                    _uiState.value = _uiState.value.copy(pendingLoginChallenge = null, pendingQrLoginChallenge = null)
                    pendingLoginDisplayName = null
                    clearPendingLoginTarget()
                }
                setMessage(result.message)
            }
        }
    }

    fun cancelSteamLoginChallenge() {
        loginJob?.cancel()
        pendingLoginPollJob?.cancel()
        pendingLoginPollJob = null
        approvalPollInFlight = false
        loginImportService.clearPendingSessions()
        _uiState.value = _uiState.value.copy(
            loginBusy = false,
            pendingLoginChallenge = null,
            pendingQrLoginChallenge = null
        )
        pendingLoginDisplayName = null
        clearPendingLoginTarget()
    }

    fun deleteAccount(id: Long) = deleteFromDevice(id, false)

    fun deleteLocalAuthenticator(accountId: Long) = deleteFromDevice(accountId, true)

    private fun deleteFromDevice(id: Long, notify: Boolean) {
        val generation = SessionManager.lockGeneration.value
        val source = _uiState.value.storageSource
        val target = _uiState.value.accounts.singleOrNull { it.id == id } ?: return
        viewModelScope.launch {
            try {
                takagi.ru.monica.data.checkTrashAccess(generation)
                check(source == _uiState.value.storageSource)
                deleteAccountByActiveSource(id, target, generation)
                if (notify) setMessage(R.string.steam_remove_authenticator_local_done)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                setMessage(R.string.legacy_ui_operation_failed)
            }
        }
    }

    fun getTransferMdbxFolders(databaseId: Long) = kotlinx.coroutines.flow.flow {
        emit(requireNotNull(mdbxRepository).listFolders(databaseId))
    }.flowOn(Dispatchers.IO).catch { error ->
        setMessage(error.message ?: appContext.getString(R.string.steam_transfer_mafile_failed))
        emit(emptyList())
    }

    fun getTransferKeePassGroups(databaseId: Long) = kotlinx.coroutines.flow.flow {
        emit(requireNotNull(keepassAccountStore).listGroups(databaseId))
    }.flowOn(Dispatchers.IO).catch { error ->
        setMessage(error.message ?: appContext.getString(R.string.steam_transfer_mafile_failed))
        emit(emptyList())
    }

    fun transferAccounts(
        accountIds: List<Long>,
        target: SteamStorageTarget,
        action: SteamMaFileTransferAction
    ) {
        val source = _uiState.value.storageSource
        if (accountIds.isEmpty() || _uiState.value.loading || transferInProgress) return
        transferInProgress = true
        viewModelScope.launch {
            setLoading(true)
            try {
                runCatching {
                    val accounts = accountIds.distinct().mapNotNull(::accountById)
                    require(accounts.isNotEmpty()) {
                        appContext.getString(R.string.steam_transfer_mafile_failed)
                    }
                    val authorize = if (source is SteamStorageSource.Mdbx || target.source is SteamStorageSource.Mdbx) mdbxAttachmentAuthorization() else ({})
                    withContext(Dispatchers.IO) {
                        val nativeTarget = target.source as? SteamStorageSource.Mdbx
                        if (source is SteamStorageSource.Mdbx && nativeTarget != null) {
                            transferNativeSteam(appContext, source.databaseId, nativeTarget.databaseId, accounts,
                                target.folderId, action == SteamMaFileTransferAction.COPY)
                        } else {
                        if (source is SteamStorageSource.Mdbx) requirePortableSteam(appContext, source.databaseId, accounts)
                        executeSteamTransfer(
                            sameDatabase = source == target.source, action = action,
                            writeTarget = { relocate -> writeAccountsToStorageSource(accounts, target, relocate) },
                            deleteSource = {
                                authorize()
                                if (source is SteamStorageSource.Mdbx) verifyPortableSteamTarget(accounts, target)
                                deleteAccountsFromStorageSource(source, accounts.map { it.id })
                            }
                        )
                        }
                    }
                    kotlinx.coroutines.currentCoroutineContext().ensureActive(); authorize()
                    if (action == SteamMaFileTransferAction.MOVE || source == target.source) {
                        when (source) {
                            SteamStorageSource.Local -> Unit
                            is SteamStorageSource.Mdbx ->
                                reloadMdbxAccounts(source, clearAccountScopedState = true)
                            is SteamStorageSource.KeePass ->
                                reloadKeePassAccounts(source, clearAccountScopedState = true)
                            is SteamStorageSource.Bitwarden ->
                                reloadBitwardenAccounts(source, clearAccountScopedState = true)
                        }
                    }
                }.onSuccess {
                    setMessage(R.string.steam_transfer_mafile_done)
                }.onFailure { error ->
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    setMessage(error.message ?: appContext.getString(R.string.steam_transfer_mafile_failed))
                }
            } finally {
                transferInProgress = false
                setLoading(false)
            }
        }
    }

    fun removeAuthenticator(accountId: Long) {
        val source = _uiState.value.storageSource
        val generation = SessionManager.lockGeneration.value
        viewModelScope.launch {
            val storedAccount = accountById(accountId) ?: return@launch
            val account = ensureSteamSession(storedAccount)
            if (account == null || account.accessToken.isNullOrBlank()) {
                setMessage(R.string.steam_remove_authenticator_missing_access_token)
                return@launch
            }
            if (account.revocationCode.isNullOrBlank()) {
                setMessage(R.string.steam_remove_authenticator_missing_revocation_code)
                return@launch
            }
            setLoading(true)
            runCatching {
                withContext(Dispatchers.IO) { authenticatorService.remove(account) }
            }.onSuccess { result ->
                if (result.success) {
                    if (_uiState.value.storageSource != source || !SessionManager.isUnlocked.value ||
                        generation != SessionManager.lockGeneration.value || accountById(accountId) != account) {
                        setMessage(R.string.legacy_ui_operation_failed)
                        setLoading(false)
                        return@launch
                    }
                    try {
                        deleteAccountByActiveSource(accountId, account, generation, revoked = true)
                        setMessage(R.string.steam_remove_authenticator_done)
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        setMessage(R.string.legacy_ui_operation_failed)
                    }
                } else {
                    val message = result.attemptsRemaining?.let { attempts ->
                        appContext.getString(R.string.steam_remove_authenticator_failed_attempts, attempts)
                    } ?: appContext.getString(R.string.steam_remove_authenticator_failed)
                    _uiState.value = _uiState.value.copy(message = message)
                }
            }.onFailure { error ->
                val message = error.message?.takeIf { it.isNotBlank() }
                    ?: appContext.getString(R.string.steam_remove_authenticator_failed)
                _uiState.value = _uiState.value.copy(message = message)
            }
            setLoading(false)
        }
    }

    private inner class ConfirmationSession(val account: SteamAccount) {
        private val source = _uiState.value.storageSource
        private val lock = SessionManager.lockGeneration.value
        private val generation = confirmationGeneration

        fun current(): Boolean = SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == lock &&
            confirmationGeneration == generation && _uiState.value.storageSource == source &&
            selectedAccount()?.let { it.id == account.id && it.steamId == account.steamId } == true
    }

    fun refreshConfirmations(silent: Boolean = false) {
        val account = selectedAccount() ?: return
        val session = ConfirmationSession(account)
        if (!session.current()) return
        val read = ++confirmationRead
        viewModelScope.launch {
            if (!silent) setLoading(true)
            runCatching {
                account.confirmationUnavailableMessage()?.let { reason -> throw IllegalStateException(reason) }
                val fresh = ensureSteamSession(account) ?: error("Steam session unavailable")
                if (!session.current() || read != confirmationRead) return@runCatching emptyList()
                withContext(Dispatchers.IO) { confirmationService.fetch(fresh) }
            }.onSuccess { confirmations ->
                if (!session.current() || read != confirmationRead) return@onSuccess
                val previous = _uiState.value
                val retained = confirmations.intersect(previous.confirmations.toSet()).map { it.id }.toSet()
                _uiState.value = previous.copy(
                    confirmations = confirmations,
                    selectedConfirmationIds = previous.selectedConfirmationIds.intersect(retained)
                )
            }.onFailure { error ->
                if (!silent && session.current() && read == confirmationRead) {
                    setMessage(account.confirmationUnavailableMessage()
                        ?: appContext.getString(steamReadFailure(error, R.string.steam_cannot_refresh_confirmations)))
                }
            }
            if (!silent) setLoading(false)
        }
    }

    internal suspend fun confirmationDetails(confirmation: SteamConfirmation): String? {
        val account = selectedAccount() ?: return null
        val session = ConfirmationSession(account)
        fun current() = session.current() && confirmation in _uiState.value.confirmations
        if (!current()) return null
        val fresh = ensureSteamSession(account) ?: return null
        if (!current()) return null
        return withContext(Dispatchers.IO) { confirmationService.details(fresh, confirmation) }?.takeIf { current() }
    }

    fun toggleConfirmation(id: String) {
        val selected = _uiState.value.selectedConfirmationIds.toMutableSet()
        if (!selected.add(id)) selected.remove(id)
        _uiState.value = _uiState.value.copy(selectedConfirmationIds = selected)
    }

    fun selectAllConfirmations() {
        val ids = _uiState.value.confirmations.map { it.id }.toSet()
        if (ids.isNotEmpty()) {
            _uiState.value = _uiState.value.copy(selectedConfirmationIds = ids)
        }
    }

    fun selectConfirmations(ids: Set<String>) {
        val visibleIds = ids.intersect(_uiState.value.confirmations.map { it.id }.toSet())
        _uiState.value = _uiState.value.copy(selectedConfirmationIds = visibleIds)
    }

    fun clearSelectedConfirmations() {
        _uiState.value = _uiState.value.copy(selectedConfirmationIds = emptySet())
    }

    fun respondConfirmations(confirmations: List<SteamConfirmation>, accept: Boolean) {
        val account = selectedAccount() ?: return
        val session = ConfirmationSession(account)
        fun current(): Boolean {
            val state = _uiState.value
            return session.current() && state.confirmations.containsAll(confirmations) &&
                (confirmations.size == 1 || confirmations.all { it.id in state.selectedConfirmationIds })
        }
        if (submittingConfirmation || confirmations.isEmpty() || !current()) return
        submittingConfirmation = true
        viewModelScope.launch {
            setLoading(true)
            try {
                val result = runCatching {
                    val fresh = ensureSteamSession(account) ?: error("Steam session unavailable")
                    if (!current()) return@launch
                    withContext(Dispatchers.IO) {
                        if (confirmations.size == 1) {
                            val ok = confirmationService.respond(fresh, confirmations.single(), accept)
                            if (ok) SteamBatchResult(1, 0) else SteamBatchResult(0, 1)
                        } else {
                            confirmationService.respondMultiple(fresh, confirmations, accept)
                        }
                    }
                }.getOrElse { SteamBatchResult(0, confirmations.size) }
                if (!session.current()) return@launch
                if (confirmations.size == 1) {
                    setMessage(if (result.ok == 1) R.string.steam_done else R.string.steam_confirmation_failed)
                } else {
                    setMessage(R.string.steam_batch_done, result.ok, result.failed)
                }
                val state = _uiState.value
                _uiState.value = state.copy(
                    confirmations = if (result.failed == 0) state.confirmations - confirmations.toSet() else state.confirmations,
                    selectedConfirmationIds = emptySet()
                )
                refreshConfirmations(silent = true)
            } finally {
                submittingConfirmation = false
                setLoading(false)
            }
        }
    }

    private val SteamApiException.sessionRejected: Boolean
        get() = httpStatus == 401 || eResult == 21 || eResult == 27

    @StringRes private fun steamReadFailure(error: Throwable, @StringRes fallback: Int): Int = when {
        error is SteamApiException && error.sessionRejected -> R.string.steam_message_session_expired
        error is SteamApiException && (error.httpStatus == 429 || error.eResult == 84) -> R.string.steam_message_rate_limited
        error is SteamApiException && (error.httpStatus == 403 || error.eResult == 15) -> R.string.steam_message_access_denied
        error is java.io.IOException -> R.string.steam_network_unverified
        else -> fallback
    }

    private fun inventoryReadCurrent(account: SteamAccount, source: SteamStorageSource, lock: Long, generation: Long) =
        generation == inventoryLoadGeneration && source == _uiState.value.storageSource &&
            SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == lock &&
            selectedAccount()?.let { it.id == account.id && it.steamId == account.steamId } == true

    fun refreshInventory(language: String) {
        val account = selectedAccount() ?: return
        val source = _uiState.value.storageSource
        val lock = SessionManager.lockGeneration.value
        val generation = ++inventoryLoadGeneration
        updateInventoryMarket {
            it.copy(
                language = language,
                inventoryLoading = true,
                inventoryLoadingMore = false,
                inventoryError = null
            )
        }
        viewModelScope.launch {
            runCatching {
                val freshAccount = ensureSteamSession(account, verifySession = true)
                    ?: throw IllegalStateException("Steam community session unavailable")
                withContext(Dispatchers.IO) {
                    val overview = inventoryService.fetchOverview(freshAccount)
                    val previousGame = _uiState.value.inventoryMarket.selectedGame
                    val selectedGame = overview.games.firstOrNull { game ->
                        game.appId == previousGame?.appId && game.contextId == previousGame.contextId
                    } ?: overview.games.firstOrNull()
                    val page = selectedGame?.let { game ->
                        inventoryService.fetchItems(
                            account = freshAccount,
                            appId = game.appId,
                            contextId = game.contextId,
                            language = language
                        )
                    }
                    Triple(overview, selectedGame, page)
                }
            }.onSuccess { (overview, selectedGame, page) ->
                if (!inventoryReadCurrent(account, source, lock, generation)) return@onSuccess
                updateInventoryMarket {
                    it.copy(
                        language = language,
                        overview = overview,
                        selectedGame = selectedGame,
                        inventoryStacks = page?.let { loaded ->
                            mergeSteamInventoryStacks(emptyList(), loaded.items)
                        }.orEmpty(),
                        inventoryLastAssetId = page?.lastAssetId,
                        inventoryHasMore = page?.hasMore == true,
                        inventoryLoading = false,
                        inventoryLoadingMore = false,
                        inventoryError = null
                    )
                }
            }.onFailure { error ->
                if (!inventoryReadCurrent(account, source, lock, generation)) return@onFailure
                updateInventoryMarket {
                    it.copy(
                        inventoryLoading = false,
                        inventoryLoadingMore = false,
                        inventoryError = appContext.getString(steamReadFailure(error, R.string.steam_inventory_refresh_failed))
                    )
                }
            }
        }
    }

    fun selectInventoryGame(game: SteamInventoryGame, language: String) {
        val account = selectedAccount() ?: return
        val source = _uiState.value.storageSource
        val lock = SessionManager.lockGeneration.value
        val generation = ++inventoryLoadGeneration
        updateInventoryMarket {
            it.copy(
                language = language,
                selectedGame = game,
                inventoryStacks = emptyList(),
                inventoryLastAssetId = null,
                inventoryHasMore = false,
                inventoryLoading = true,
                inventoryLoadingMore = false,
                inventoryError = null
            )
        }
        viewModelScope.launch {
            runCatching {
                val freshAccount = ensureSteamSession(account, verifySession = true)
                    ?: throw IllegalStateException("Steam community session unavailable")
                withContext(Dispatchers.IO) {
                    inventoryService.fetchItems(
                        account = freshAccount,
                        appId = game.appId,
                        contextId = game.contextId,
                        language = language
                    )
                }
            }.onSuccess { page ->
                if (!inventoryReadCurrent(account, source, lock, generation)) return@onSuccess
                updateInventoryMarket {
                    it.copy(
                        inventoryStacks = mergeSteamInventoryStacks(emptyList(), page.items),
                        inventoryLastAssetId = page.lastAssetId,
                        inventoryHasMore = page.hasMore,
                        inventoryLoading = false,
                        inventoryError = null
                    )
                }
            }.onFailure { error ->
                if (!inventoryReadCurrent(account, source, lock, generation)) return@onFailure
                updateInventoryMarket {
                    it.copy(inventoryLoading = false, inventoryError = appContext.getString(steamReadFailure(error, R.string.steam_inventory_refresh_failed)))
                }
            }
        }
    }

    fun loadMoreInventory() {
        val state = _uiState.value.inventoryMarket
        val account = selectedAccount() ?: return
        val source = _uiState.value.storageSource
        val lock = SessionManager.lockGeneration.value
        val game = state.selectedGame ?: return
        if (state.inventoryError != null || !state.inventoryHasMore || state.inventoryLoading || state.inventoryLoadingMore) return
        val generation = inventoryLoadGeneration
        updateInventoryMarket { it.copy(inventoryLoadingMore = true, inventoryError = null) }
        viewModelScope.launch {
            runCatching {
                val freshAccount = ensureSteamSession(account, verifySession = true)
                    ?: throw IllegalStateException("Steam community session unavailable")
                withContext(Dispatchers.IO) {
                    inventoryService.fetchItems(
                        account = freshAccount,
                        appId = game.appId,
                        contextId = game.contextId,
                        language = state.language,
                        startAssetId = state.inventoryLastAssetId
                    )
                }
            }.onSuccess { page ->
                if (!inventoryReadCurrent(account, source, lock, generation)) return@onSuccess
                updateInventoryMarket {
                    it.copy(
                        inventoryStacks = mergeSteamInventoryStacks(it.inventoryStacks, page.items),
                        inventoryLastAssetId = page.lastAssetId,
                        inventoryHasMore = page.hasMore && page.lastAssetId != state.inventoryLastAssetId,
                        inventoryLoadingMore = false,
                        inventoryError = null
                    )
                }
            }.onFailure { error ->
                if (!inventoryReadCurrent(account, source, lock, generation)) return@onFailure
                updateInventoryMarket {
                    it.copy(inventoryLoadingMore = false, inventoryError = appContext.getString(steamReadFailure(error, R.string.steam_inventory_refresh_failed)))
                }
            }
        }
    }

    fun refreshMarketListings(language: String) {
        loadMarketListings(language, append = false)
    }

    fun loadMoreMarketListings() {
        val state = _uiState.value.inventoryMarket
        if (!state.listingsHasMore || state.listingsLoading || state.listingsLoadingMore || state.listingsError != null) return
        loadMarketListings(state.language, append = true)
    }

    private fun loadMarketListings(language: String, append: Boolean) {
        val account = selectedAccount() ?: return
        val source = _uiState.value.storageSource
        val generation = SessionManager.lockGeneration.value
        val state = _uiState.value.inventoryMarket
        val start = if (append) state.listingsNextStart else 0
        marketListingsJob?.cancel()
        updateInventoryMarket {
            it.copy(
                language = language,
                listingsLoading = !append,
                listingsLoadingMore = append,
                listingsError = null
            )
        }
        marketListingsJob = viewModelScope.launch {
            val result = runCatching {
                val freshAccount = ensureSteamSession(account, verifySession = true)
                    ?: throw SteamApiException("Steam community session unavailable", eResult = 21)
                withContext(Dispatchers.IO) {
                    val overview = state.overview ?: inventoryService.fetchOverview(freshAccount)
                    overview to marketService.fetchMyListings(freshAccount, language, start)
                }
            }
            val current = selectedAccount()
            if (!isActive || !SessionManager.isUnlocked.value || SessionManager.lockGeneration.value != generation ||
                source != _uiState.value.storageSource || current?.id != account.id || current.steamId != account.steamId
            ) return@launch
            result.onSuccess { (overview, page) ->
                updateInventoryMarket { it.copy(overview = overview) }
                applyListingsPage(page, append)
            }.onFailure { error ->
                val failure = error as? SteamApiException
                val message = when {
                    failure?.sessionRejected == true -> R.string.steam_market_session_required
                    error is java.io.IOException -> R.string.steam_network_unverified
                    failure?.httpStatus == 429 || failure?.eResult == 84 -> R.string.steam_message_rate_limited
                    failure?.httpStatus == 403 || failure?.eResult == 15 -> R.string.steam_message_access_denied
                    else -> R.string.steam_market_listings_load_failed
                }
                updateInventoryMarket {
                    it.copy(
                        listingsLoading = false,
                        listingsLoadingMore = false,
                        listingsError = appContext.getString(message)
                    )
                }
            }
        }
    }

    fun loadMarketQuote(item: SteamInventoryItem) {
        val account = selectedAccount() ?: return
        val wallet = _uiState.value.inventoryMarket.overview?.wallet ?: SteamWalletInfo.Fallback
        val generation = ++marketQuoteGeneration
        updateInventoryMarket {
            it.copy(
                quoteItemKey = item.stackKey,
                quotePrice = null,
                quoteHistory = emptyList(),
                quoteLoading = true
            )
        }
        viewModelScope.launch {
            val freshAccount = ensureSteamSession(account)
            val price = runCatching {
                withContext(Dispatchers.IO) {
                    marketService.fetchPriceOverview(
                        appId = item.appId,
                        marketHashName = item.marketHashName,
                        currency = wallet.currency
                    )
                }
            }.getOrNull()
            val history = if (freshAccount == null) {
                emptyList()
            } else {
                runCatching {
                    withContext(Dispatchers.IO) {
                        marketService.fetchPriceHistory(
                            account = freshAccount,
                            appId = item.appId,
                            marketHashName = item.marketHashName
                        )
                    }
                }.getOrDefault(emptyList())
            }
            if (generation == marketQuoteGeneration) {
                updateInventoryMarket {
                    it.copy(quotePrice = price, quoteHistory = history, quoteLoading = false)
                }
            }
        }
    }

    fun clearMarketQuote() {
        marketQuoteGeneration++
        updateInventoryMarket {
            it.copy(
                quoteItemKey = null,
                quotePrice = null,
                quoteHistory = emptyList(),
                quoteLoading = false
            )
        }
    }

    fun loadBatchMarketQuotes(stacks: List<SteamInventoryItemStack>) {
        val account = selectedAccount() ?: return
        val targets = stacks
            .filter { it.item.marketable }
            .distinctBy { it.item.stackKey }
        if (targets.isEmpty()) return
        val wallet = _uiState.value.inventoryMarket.overview?.wallet ?: SteamWalletInfo.Fallback
        val generation = ++batchQuoteGeneration
        updateInventoryMarket {
            it.copy(
                batchQuotes = emptyMap(),
                batchQuoteLoading = true,
                batchQuoteCompleted = 0,
                batchQuoteTotal = targets.size,
                batchQuoteError = null
            )
        }
        viewModelScope.launch {
            val freshAccount = ensureSteamSession(account)
            if (freshAccount == null) {
                if (generation == batchQuoteGeneration) {
                    updateInventoryMarket {
                        it.copy(
                            batchQuoteLoading = false,
                            batchQuoteError = "Steam community session unavailable"
                        )
                    }
                }
                return@launch
            }
            targets.forEach { stack ->
                if (generation != batchQuoteGeneration) return@launch
                val quote = withContext(Dispatchers.IO) {
                    val price = runCatching {
                        marketService.fetchPriceOverview(
                            appId = stack.item.appId,
                            marketHashName = stack.item.marketHashName,
                            currency = wallet.currency
                        )
                    }.getOrNull()
                    val history = runCatching {
                        marketService.fetchPriceHistory(
                            account = freshAccount,
                            appId = stack.item.appId,
                            marketHashName = stack.item.marketHashName
                        )
                    }.getOrDefault(emptyList())
                    SteamMarketQuote(price = price, history = history)
                }
                if (generation == batchQuoteGeneration) {
                    updateInventoryMarket { state ->
                        val completed = state.batchQuoteCompleted + 1
                        state.copy(
                            batchQuotes = state.batchQuotes + (stack.item.stackKey to quote),
                            batchQuoteCompleted = completed,
                            batchQuoteLoading = completed < state.batchQuoteTotal
                        )
                    }
                }
            }
        }
    }

    fun clearBatchMarketQuotes() {
        batchQuoteGeneration++
        updateInventoryMarket {
            it.copy(
                batchQuotes = emptyMap(),
                batchQuoteLoading = false,
                batchQuoteCompleted = 0,
                batchQuoteTotal = 0,
                batchQuoteError = null
            )
        }
    }

    fun sellInventoryItems(
        stack: SteamInventoryItemStack,
        priceReceive: Int,
        quantity: Int,
        autoConfirm: Boolean
    ) {
        sellInventoryBatch(
            entries = listOf(
                SteamBatchSellEntry(
                    stack = stack,
                    priceReceive = priceReceive,
                    quantity = quantity
                )
            ),
            autoConfirm = autoConfirm
        )
    }

    fun sellInventoryBatch(
        entries: List<SteamBatchSellEntry>,
        autoConfirm: Boolean
    ) {
        val account = selectedAccount() ?: return
        val validEntries = entries.filter {
            it.stack.item.marketable &&
                it.priceReceive > 0 &&
                it.quantity > 0 &&
                it.stack.assetIds.isNotEmpty()
        }
        if (validEntries.isEmpty()) return
        updateInventoryMarket {
            it.copy(actionLoading = true, lastActionResult = null)
        }
        viewModelScope.launch {
            val outcome = runCatching {
                val freshAccount = ensureSteamSession(account)
                    ?: throw IllegalStateException("Steam community session unavailable")
                withContext(Dispatchers.IO) {
                    val preExistingMarketIds = if (autoConfirm) {
                        runCatching {
                            confirmationService.fetch(freshAccount)
                                .filter { it.isMarketListingConfirmation() }
                                .map { it.id }
                                .toSet()
                        }.getOrNull()
                    } else {
                        null
                    }
                    val listedByStackKey = mutableMapOf<String, Int>()
                    var requiresConfirmation = false
                    var failureMessage: String? = null
                    validEntries.forEach { entry ->
                        val stackKey = entry.stack.item.stackKey
                        val assetIds = entry.stack.assetIds.take(
                            entry.quantity.coerceAtMost(entry.stack.assetIds.size)
                        )
                        assetIds.forEach { assetId ->
                            runCatching {
                                marketService.sell(
                                    account = freshAccount,
                                    item = entry.stack.item,
                                    priceReceive = entry.priceReceive,
                                    assetId = assetId
                                )
                            }.onSuccess { result ->
                                if (result.success) {
                                    listedByStackKey[stackKey] =
                                        (listedByStackKey[stackKey] ?: 0) + 1
                                    requiresConfirmation =
                                        requiresConfirmation || result.requiresConfirmation
                                } else {
                                    failureMessage = result.message
                                }
                            }.onFailure { error ->
                                failureMessage = error.message
                            }
                        }
                    }

                    var autoConfirmed = false
                    if (
                        listedByStackKey.isNotEmpty() &&
                        requiresConfirmation &&
                        autoConfirm &&
                        preExistingMarketIds != null
                    ) {
                        var newConfirmations: List<SteamConfirmation> = emptyList()
                        for (attempt in 0..3) {
                            val latest = confirmationService.fetch(freshAccount)
                            newConfirmations = findNewSteamMarketConfirmations(
                                preExistingIds = preExistingMarketIds,
                                latest = latest
                            )
                            if (newConfirmations.isNotEmpty()) break
                            if (attempt < 3) delay(600L)
                        }
                        if (newConfirmations.isNotEmpty()) {
                            val response = confirmationService.respondMultiple(
                                account = freshAccount,
                                confirmations = newConfirmations,
                                accept = true
                            )
                            autoConfirmed = response.ok == newConfirmations.size
                        }
                    }
                    SteamSellOutcome(
                        listedByStackKey = listedByStackKey,
                        requiresConfirmation = requiresConfirmation,
                        autoConfirmed = autoConfirmed,
                        message = failureMessage
                    )
                }
            }
            outcome.onSuccess { sellOutcome ->
                val succeeded = sellOutcome.listedCount > 0
                updateInventoryMarket { marketState ->
                    val updatedStacks = if (succeeded) {
                        marketState.inventoryStacks.mapNotNull { existing ->
                            val listedCount = sellOutcome.listedByStackKey[existing.item.stackKey] ?: 0
                            if (listedCount <= 0) {
                                existing
                            } else {
                                val remaining = existing.assetIds.drop(listedCount)
                                existing.copy(assetIds = remaining).takeIf { remaining.isNotEmpty() }
                            }
                        }
                    } else {
                        marketState.inventoryStacks
                    }
                    marketState.copy(
                        inventoryStacks = updatedStacks,
                        listings = if (succeeded) emptyList() else marketState.listings,
                        listingsNextStart = if (succeeded) 0 else marketState.listingsNextStart,
                        listingsHasMore = if (succeeded) false else marketState.listingsHasMore,
                        actionLoading = false,
                        lastActionResult = SteamMarketActionResult(
                            action = SteamMarketActionType.SELL,
                            success = succeeded,
                            affectedCount = sellOutcome.listedCount,
                            requiresConfirmation = sellOutcome.requiresConfirmation,
                            autoConfirmed = sellOutcome.autoConfirmed,
                            message = sellOutcome.message
                        )
                    )
                }
                if (succeeded && sellOutcome.requiresConfirmation && !sellOutcome.autoConfirmed) {
                    refreshConfirmations(silent = true)
                }
            }.onFailure { error ->
                updateInventoryMarket {
                    it.copy(
                        actionLoading = false,
                        lastActionResult = SteamMarketActionResult(
                            action = SteamMarketActionType.SELL,
                            success = false,
                            message = error.message
                        )
                    )
                }
            }
        }
    }

    fun cancelMarketListing(listing: SteamMarketListing) {
        cancelMarketListings(listOf(listing))
    }

    fun cancelMarketListings(listings: List<SteamMarketListing>) {
        val account = selectedAccount() ?: return
        val targets = listings
            .filter { it.listingId.isNotBlank() }
            .distinctBy { it.listingId }
        if (targets.isEmpty()) return
        updateInventoryMarket { it.copy(actionLoading = true, lastActionResult = null) }
        viewModelScope.launch {
            val result = runCatching {
                val freshAccount = ensureSteamSession(account)
                    ?: throw IllegalStateException("Steam community session unavailable")
                withContext(Dispatchers.IO) {
                    val cancelledIds = mutableSetOf<String>()
                    var failedCount = 0
                    var firstError: String? = null
                    targets.forEach { listing ->
                        runCatching {
                            marketService.cancelListing(freshAccount, listing.listingId)
                        }.onSuccess { success ->
                            if (success) {
                                cancelledIds += listing.listingId
                            } else {
                                failedCount++
                            }
                        }.onFailure { error ->
                            failedCount++
                            if (firstError == null) firstError = error.message
                        }
                    }
                    SteamCancelListingsOutcome(
                        cancelledIds = cancelledIds,
                        failedCount = failedCount,
                        message = firstError
                    )
                }
            }
            result.onSuccess { outcome ->
                updateInventoryMarket {
                    it.copy(
                        listings = removeCancelledSteamMarketListings(
                            existing = it.listings,
                            cancelledListingIds = outcome.cancelledIds
                        ),
                        listingsTotal = (
                            it.listingsTotal - outcome.cancelledIds.size
                        ).coerceAtLeast(0),
                        actionLoading = false,
                        lastActionResult = SteamMarketActionResult(
                            action = SteamMarketActionType.CANCEL_LISTING,
                            success = outcome.cancelledIds.isNotEmpty() &&
                                outcome.failedCount == 0,
                            affectedCount = outcome.cancelledIds.size,
                            failedCount = outcome.failedCount,
                            message = outcome.message
                        )
                    )
                }
            }.onFailure { error ->
                updateInventoryMarket {
                    it.copy(
                        actionLoading = false,
                        lastActionResult = SteamMarketActionResult(
                            action = SteamMarketActionType.CANCEL_LISTING,
                            success = false,
                            failedCount = targets.size,
                            message = error.message
                        )
                    )
                }
            }
        }
    }

    fun consumeMarketActionResult() {
        updateInventoryMarket { it.copy(lastActionResult = null) }
    }

    fun verifyLogin(account: SteamAccount?) {
        if (account == null) {
            setMessage(R.string.no_results)
            return
        }
        val reason = account.loginApprovalUnavailableMessage()
        if (reason != null) setMessage(reason) else refreshPendingLogins(accountId = account.id)
    }

    fun refreshPendingLogins(silent: Boolean = false, accountId: Long? = _uiState.value.selectedAccountId) {
        val account = _uiState.value.accounts.firstOrNull { it.id == accountId && it.canApproveLogins } ?: return
        if (!SessionManager.isUnlocked.value) return
        if ((loginEpoch to account.id) in responding) return
        if (loginReads[account.id]?.isActive == true) {
            if (!silent) refreshAfterRead.add(account.id)
            return
        }
        val generation = SessionManager.lockGeneration.value
        val source = _uiState.value.storageSource
        val epoch = loginEpoch
        fun current() = SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation &&
            epoch == loginEpoch && source == _uiState.value.storageSource && _uiState.value.accounts.any {
                it.id == account.id && it.steamId == account.steamId && it.canApproveLogins
            }
        fun publish(requests: List<SteamPendingLogin>, failure: Int? = null) {
            val state = _uiState.value
            val result = SteamAccountLogins(account.id, account.steamId, requests, failure != null, failure)
            _uiState.value = state.copy(pendingLogins = state.pendingLogins.filterNot { it.accountId == account.id } + result)
        }
        val job = viewModelScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            try {
                val pending = loginSlots.withPermit {
                    if (!current()) return@launch
                    val freshAccount = ensureSteamSession(account, verifySession = true)
                        ?: throw IllegalStateException(account.loginApprovalUnavailableMessage())
                    if (!current()) return@launch
                    try {
                        withContext(Dispatchers.IO) { loginApprovalService.pendingLogins(freshAccount) }
                    } catch (error: SteamApiException) {
                        // Retry a rejected read once. Never retry an approval, sale or other write.
                        if (!error.sessionRejected || freshAccount.refreshToken.isNullOrBlank() ||
                            freshAccount.accessToken != account.accessToken || !current()) throw error
                        val renewed = ensureSteamSession(
                            freshAccount, rejectedToken = freshAccount.accessToken, verifySession = true
                        ) ?: throw error
                        if (!current()) return@launch
                        withContext(Dispatchers.IO) { loginApprovalService.pendingLogins(renewed) }
                    }
                }
                if (!current()) return@launch
                val previousSeenTimes = _uiState.value.loginsFor(account)?.requests.orEmpty().associate {
                    (it.clientId to it.version) to it.detectedAtMillis
                }
                val now = System.currentTimeMillis()
                publish(pending.map { login ->
                    login.copy(detectedAtMillis = previousSeenTimes[login.clientId to login.version] ?: now)
                })
                if (!silent) setMessage(R.string.steam_session_verified)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (current()) {
                    val message = steamReadFailure(error, R.string.steam_cannot_refresh_logins)
                    publish(emptyList(), message)
                    if (!silent) setMessage(message)
                }
            } finally {
                if (loginReads[account.id] === coroutineContext[Job]) {
                    loginReads.remove(account.id)
                    if (refreshAfterRead.remove(account.id) && current()) refreshPendingLogins(accountId = account.id)
                }
            }
        }
        loginReads[account.id] = job
        job.start()
    }

    fun refreshAuthorizedDevices(accountId: Long, silent: Boolean = false) {
        viewModelScope.launch {
            val storedAccount = accountById(accountId) ?: return@launch
            val account = ensureSteamSession(storedAccount)
            if (account == null || account.accessToken.isNullOrBlank()) {
                _uiState.value = _uiState.value.copy(authorizedDevices = emptyList())
                return@launch
            }
            if (!silent) setLoading(true)
            runCatching {
                withContext(Dispatchers.IO) { authorizedDeviceService.fetch(account) }
            }.onSuccess { devices ->
                if (_uiState.value.accounts.any { it.id == accountId }) {
                    _uiState.value = _uiState.value.copy(authorizedDevices = devices)
                }
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(authorizedDevices = emptyList())
                if (!silent) setMessage(
                    error.message ?: appContext.getString(R.string.steam_cannot_refresh_authorized_devices)
                )
            }
            if (!silent) setLoading(false)
        }
    }

    fun revokeAuthorizedDevice(
        accountId: Long,
        device: SteamAuthorizedDevice,
        userName: String,
        password: String
    ) {
        viewModelScope.launch {
            val account = accountById(accountId) ?: return@launch
            setLoading(true)
            val result = withContext(Dispatchers.IO) {
                loginImportService.revokeAuthorizedDevice(
                    userName = userName,
                    password = password,
                    sharedSecret = account.sharedSecret,
                    tokenId = device.tokenId
                )
            }
            when (result) {
                SteamLoginImportService.AuthorizedDeviceRevokeResult.Success -> {
                    SteamDiagLogger.append(
                        "authorized_device_revoke success transport=auth_poll current=false"
                    )
                    setMessage(R.string.steam_done)
                    refreshAuthorizedDevices(accountId, silent = true)
                }
                is SteamLoginImportService.AuthorizedDeviceRevokeResult.Failure -> {
                    val safeReason = result.message
                    .replace('\n', ' ')
                    .replace('\r', ' ')
                    .take(160)
                    SteamDiagLogger.append(
                        "authorized_device_revoke failed transport=auth_poll " +
                            "current=${device.isCurrent} reason=$safeReason"
                    )
                    setMessage(result.message)
                }
            }
            setLoading(false)
        }
    }

    fun respondPendingLogin(accountId: Long, login: SteamPendingLogin, approve: Boolean, rememberDevice: Boolean) {
        val account = _uiState.value.accounts.firstOrNull { it.id == accountId } ?: return
        if (!SessionManager.isUnlocked.value) return
        val epoch = loginEpoch
        val generation = SessionManager.lockGeneration.value
        val source = _uiState.value.storageSource
        fun current() = epoch == loginEpoch && SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation &&
            source == _uiState.value.storageSource && _uiState.value.accounts.any {
                it.id == account.id && it.steamId == account.steamId && it.canApproveLogins
            } && login in _uiState.value.loginsFor(account)?.requests.orEmpty()
        if (!current() || !responding.add(epoch to accountId)) return
        refreshAfterRead.remove(accountId)
        loginReads.remove(account.id)?.cancel()
        viewModelScope.launch {
            setLoading(true)
            val failureReason = account.loginApprovalUnavailableMessage()
            val ok = if (failureReason != null) {
                false
            } else runCatching {
                val freshAccount = ensureSteamSession(account) ?: return@runCatching false
                withContext(Dispatchers.IO) {
                    if (!current()) return@withContext false
                    loginApprovalService.respondToSession(
                        account = freshAccount,
                        clientId = login.clientId,
                        version = login.version,
                        approve = approve,
                        rememberDevice = rememberDevice
                    )
                }
            }.getOrDefault(false)
            responding.remove(epoch to accountId)
            setLoading(false)
            if (!current()) return@launch
            if (ok) {
                _uiState.value = _uiState.value.copy(pendingLogins = _uiState.value.pendingLogins.map {
                    if (it.accountId == accountId) it.copy(requests = it.requests - login) else it
                })
            }
            setMessage(if (ok) appContext.getString(R.string.steam_done) else failureReason ?: appContext.getString(R.string.steam_login_response_failed))
            refreshPendingLogins(silent = true, accountId = accountId)
        }
    }

    internal suspend fun qrLoginInfo(account: SteamAccount, challenge: SteamQrChallenge): SteamPendingLogin? {
        val generation = SessionManager.lockGeneration.value
        val epoch = loginEpoch
        fun current() = SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation &&
            epoch == loginEpoch && _uiState.value.accounts.any {
                it.id == account.id && it.steamId == account.steamId && it.canApproveLogins
            }
        if (!current()) return null
        val fresh = ensureSteamSession(account, verifySession = true) ?: return null
        if (!current()) return null
        val info = withContext(Dispatchers.IO) { loginApprovalService.sessionInfo(fresh, challenge.clientId) }
        return info?.takeIf { current() && it.version == challenge.version }
    }

    fun respondQr(account: SteamAccount, rawQr: String, approve: Boolean, rememberDevice: Boolean) {
        val generation = SessionManager.lockGeneration.value
        val epoch = loginEpoch
        fun current() = SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation &&
            epoch == loginEpoch && _uiState.value.accounts.any {
                it.id == account.id && it.steamId == account.steamId && it.canApproveLogins
            }
        if (!current()) return
        val challenge = SteamQrChallenge.parse(rawQr)
        if (challenge == null) {
            setMessage(R.string.steam_invalid_qr_link)
            return
        }
        if (!responding.add(epoch to account.id)) return
        refreshAfterRead.remove(account.id)
        loginReads.remove(account.id)?.cancel()
        viewModelScope.launch {
            setLoading(true)
            val failureReason = account.loginApprovalUnavailableMessage()
            val ok = if (failureReason != null) {
                false
            } else runCatching {
                val freshAccount = ensureSteamSession(account) ?: return@runCatching false
                withContext(Dispatchers.IO) { current() && loginApprovalService.respondToQr(freshAccount, challenge, approve, rememberDevice) }
            }.getOrDefault(false)
            responding.remove(epoch to account.id)
            setLoading(false)
            if (!current()) return@launch
            if (ok) {
                _uiState.value = _uiState.value.copy(pendingLogins = _uiState.value.pendingLogins.map { result ->
                    if (result.accountId != account.id) result else result.copy(requests = result.requests.filterNot {
                        it.clientId == challenge.clientId && it.version == challenge.version
                    })
                })
            }
            setMessage(if (ok) appContext.getString(R.string.steam_done) else failureReason ?: appContext.getString(R.string.steam_qr_response_failed))
            refreshPendingLogins(silent = true, accountId = account.id)
        }
    }

    private suspend fun saveLoginResultSafely(
        result: SteamLoginImportService.LoginResult.ReadyForImport,
        displayNameOverride: String? = pendingLoginDisplayName
    ): Int? {
        return runCatching {
            val message = saveLoginResult(result, displayNameOverride)
            pendingLoginCredentialEntryId?.let { entryId ->
                appContext.getSharedPreferences(
                    "steam_credential_bindings",
                    Context.MODE_PRIVATE
                ).edit()
                    .putLong("steam_${result.steamId}_password_entry_id", entryId)
                    .apply()
            }
            pendingLoginCredentialEntryId = null
            message
        }.getOrElse { error ->
            if (error is kotlinx.coroutines.CancellationException) throw error
            clearPendingLoginTarget()
            pendingLoginDisplayName = null
            pendingLoginCredentialEntryId = null
            setMessage(error.message ?: appContext.getString(R.string.steam_import_failed))
            null
        }
    }

    private suspend fun saveLoginResult(
        result: SteamLoginImportService.LoginResult.ReadyForImport,
        displayNameOverride: String? = pendingLoginDisplayName
    ): Int {
        val completionAccountId = pendingLoginCompletionAccountId
        if (completionAccountId != null) {
            val isRebind = pendingLoginRebindAccount
            val account = accountById(completionAccountId)
                ?: throw IllegalStateException(appContext.getString(R.string.steam_steamid_completion_missing_account))
            if (account.hasRealSteamId && !isRebind) {
                clearPendingLoginTarget()
                return R.string.steam_steamid_completion_done
            }
            val payload = if (result.payload.sessionOnly) {
                result.toSteamIdCompletionPayload(account)
            } else {
                parser.parseSteamGuardJson(
                    steamId = result.steamId,
                    deviceId = result.payload.deviceId,
                    steamGuardJson = result.payload.steamGuardJson,
                    accessToken = result.accessToken,
                    refreshToken = result.refreshToken,
                    displayNameOverride = displayNameOverride
                )
            }
            if (_uiState.value.accounts.any { it.id != account.id && it.steamId == payload.steamId }) {
                clearPendingLoginTarget()
                throw IllegalStateException(appContext.getString(R.string.steam_steamid_completion_duplicate))
            }
            saveCompletedSteamIdAccount(
                account = account,
                loginPayload = payload,
                replaceExistingBinding = isRebind
            )
            clearPendingLoginTarget()
            if (isRebind) {
                return R.string.steam_account_rebind_done
            }
            return if (account.identitySecret.isNullOrBlank() && payload.identitySecret.isNullOrBlank()) {
                R.string.steam_steamid_completion_code_only_done
            } else {
                R.string.steam_steamid_completion_done
            }
        }
        // The enrollment writer already verified the new local row. Never upsert it
        // by SteamID into the selected vault or an older copy of this authenticator.
        val id = checkNotNull(result.localAccountId)
        _uiState.value = _uiState.value.copy(lastEnrolledAccountId = id)
        return R.string.steam_account_imported
    }

    private fun SteamLoginImportService.LoginResult.ReadyForImport.toSteamIdCompletionPayload(
        account: SteamAccount
    ): SteamMaFilePayload {
        val accountName = payload.accountName
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: account.accountName
                .takeIf { it.isNotBlank() }
            ?: steamId
        return SteamMaFilePayload(
            steamId = steamId,
            accountName = accountName,
            displayName = account.displayName,
            deviceId = payload.deviceId,
            sharedSecret = account.sharedSecret,
            identitySecret = account.identitySecret,
            revocationCode = account.revocationCode,
            tokenGid = account.tokenGid,
            accessToken = accessToken,
            refreshToken = refreshToken,
            steamLoginSecure = accessToken.takeIf { it.isNotBlank() }?.let { "$steamId||$it" },
            rawJson = account.rawSteamGuardJson
        )
    }

    private suspend fun saveCompletedSteamIdAccount(
        account: SteamAccount,
        loginPayload: SteamMaFilePayload,
        replaceExistingBinding: Boolean = false
    ) {
        val remark = account.steamRemarkNameOrNull()
        val resolvedAccountName = loginPayload.accountName.ifBlank { account.accountName }
        val resolvedDeviceId = if (replaceExistingBinding) {
            loginPayload.deviceId.ifBlank { account.deviceId }
        } else {
            account.deviceId.ifBlank { loginPayload.deviceId }
        }
        val completedBase = account.copy(
            steamId = loginPayload.steamId,
            accountName = resolvedAccountName,
            displayName = remark
                ?: resolvedAccountName.ifBlank { loginPayload.steamId },
            deviceId = resolvedDeviceId,
            sharedSecret = account.sharedSecret,
            identitySecret = account.identitySecret ?: loginPayload.identitySecret,
            revocationCode = account.revocationCode ?: loginPayload.revocationCode,
            tokenGid = account.tokenGid ?: loginPayload.tokenGid,
            accessToken = loginPayload.accessToken,
            refreshToken = loginPayload.refreshToken,
            steamLoginSecure = loginPayload.steamLoginSecure,
            updatedAt = System.currentTimeMillis()
        )
        val completed = completedBase.copy(
            rawSteamGuardJson = SteamMaFileBackupCodec.encode(completedBase)
        )
        persistCompletedSteamIdAccount(completed)
    }

    private suspend fun persistCompletedSteamIdAccount(account: SteamAccount) {
        when (val source = _uiState.value.storageSource) {
            SteamStorageSource.Local -> withContext(Dispatchers.IO) {
                repository.replaceAccount(account)
            }
            is SteamStorageSource.Mdbx -> {
                val store = mdbxAccountStore
                    ?: throw IllegalStateException(appContext.getString(R.string.steam_cannot_load_mdbx_accounts))
                val record = mdbxAccountRecords.firstOrNull { it.account.id == account.id }
                    ?: throw IllegalStateException(appContext.getString(R.string.steam_steamid_completion_missing_account))
                withContext(Dispatchers.IO) {
                    store.upsertAccount(
                        databaseId = source.databaseId,
                        entryId = record.entryId,
                        account = account
                    )
                }
                reloadMdbxAccounts(source, clearAccountScopedState = true)
            }
            is SteamStorageSource.KeePass -> {
                val store = keepassAccountStore
                    ?: throw IllegalStateException(appContext.getString(R.string.steam_keepass_storage_unavailable))
                val record = keepassAccountRecords.firstOrNull { it.account.id == account.id }
                    ?: throw IllegalStateException(appContext.getString(R.string.steam_steamid_completion_missing_account))
                withContext(Dispatchers.IO) {
                    store.upsertAccount(
                        databaseId = source.databaseId,
                        entryUuid = record.entryUuid,
                        groupPath = record.groupPath,
                        account = account
                    )
                }
                reloadKeePassAccounts(source, clearAccountScopedState = true)
            }
            is SteamStorageSource.Bitwarden -> {
                val store = bitwardenAccountStore
                    ?: throw IllegalStateException(appContext.getString(R.string.steam_bitwarden_storage_unavailable))
                val record = bitwardenAccountRecords.firstOrNull { it.account.id == account.id }
                    ?: throw IllegalStateException(appContext.getString(R.string.steam_steamid_completion_missing_account))
                withContext(Dispatchers.IO) {
                    store.upsertAccount(
                        vaultId = source.vaultId,
                        existingPasswordEntryId = record.passwordEntryId,
                        account = account
                    )
                }
                reloadBitwardenAccounts(source, clearAccountScopedState = true)
            }
        }
    }

    private suspend fun readText(uri: Uri): String = withContext(Dispatchers.IO) {
        appContext.contentResolver.openInputStream(uri)?.use { stream ->
            stream.bufferedReader(Charsets.UTF_8).use { reader -> reader.readText() }
        }.orEmpty()
    }

    private fun SteamLoginImportService.LoginResult.ChallengeRequired.toChallengeUi(
        fallbackType: Int = 0
    ): SteamLoginChallengeUi {
        val codeChallenge = challenges.firstOrNull {
            SteamLoginImportService.isCodeChallengeType(it.confirmationType)
        }
        val pollingChallenge = challenges.firstOrNull {
            SteamLoginImportService.isPollingChallengeType(it.confirmationType)
        }
        val selectedChallenge = codeChallenge ?: pollingChallenge ?: challenges.firstOrNull()
        val selectedType = selectedChallenge?.confirmationType ?: fallbackType
        val pollingManualCodeType = pollingChallenge?.let {
            SteamLoginImportService.manualCodeTypeForPollingChallenge(it.confirmationType)
        }
        val confirmationType = pollingManualCodeType
            ?: codeChallenge?.confirmationType
            ?: selectedType
        val requiresCode = codeChallenge != null ||
            pollingManualCodeType != null ||
            SteamLoginImportService.isCodeChallengeType(confirmationType)
        val canPoll = pollingChallenge != null ||
            SteamLoginImportService.isPollingChallengeType(selectedType)
        val serverMessage = message
            ?: selectedChallenge?.associatedMessage?.takeIf { it.isNotBlank() }
        val challengeMessage = if (requiresCode && canPoll) {
            appContext.getString(R.string.steam_login_code_or_approve_message)
        } else {
            serverMessage
            ?: appContext.getString(
                when {
                    SteamLoginImportService.isAddAuthenticatorEmailActivationType(confirmationType) ->
                        R.string.steam_activation_email_message
                    SteamLoginImportService.isAddAuthenticatorActivationType(confirmationType) ->
                        R.string.steam_activation_sms_message
                    requiresCode && canPoll -> R.string.steam_login_code_or_approve_message
                    canPoll -> R.string.steam_login_waiting_approval
                    else -> R.string.steam_verification_required
                }
            )
        }
        return SteamLoginChallengeUi(
            pendingSessionId = pendingSessionId,
            steamId = steamId,
            confirmationType = confirmationType,
            message = challengeMessage,
            requiresCode = requiresCode,
            canPoll = canPoll,
            canUseMonicaCode = SteamLoginImportService.isSteamGuardCodeChallengeType(confirmationType)
        )
    }

    private fun handleLoginChallenge(
        challenge: SteamLoginImportService.LoginResult.ChallengeRequired,
        fallbackType: Int = 0
    ) {
        val challengeUi = challenge.toChallengeUi(fallbackType = fallbackType)
        _uiState.value = _uiState.value.copy(
            pendingLoginChallenge = challengeUi,
            pendingQrLoginChallenge = null
        )
        if (challengeUi.confirmationType != SteamLoginImportService.AUTHENTICATOR_CONSENT) {
            setMessage(challengeUi.message)
        }
        if (challengeUi.canPoll) {
            startPendingLoginPolling(challengeUi.pendingSessionId)
        }
    }

    private fun startPendingLoginPolling(pendingSessionId: String) {
        pendingLoginPollJob?.cancel()
        pendingLoginPollJob = viewModelScope.launch {
            repeat(40) {
                delay(3_000L)
                if (_uiState.value.loginBusy) return@launch
                approvalPollInFlight = true
                val result = loginImportService.pollPendingSession(pendingSessionId)
                if (result is SteamLoginImportService.LoginResult.ChallengeRequired &&
                    result.pendingSessionId == pendingSessionId
                ) {
                    approvalPollInFlight = false
                    if (_uiState.value.loginBusy) return@launch
                    return@repeat
                }
                if (result is SteamLoginImportService.LoginResult.Failure) {
                    handleLoginResult(result.copy(retryable = false))
                } else {
                    handleLoginResult(result)
                }
                approvalPollInFlight = false
                return@launch
            }
            handleLoginResult(SteamLoginImportService.LoginResult.Failure(
                appContext.getString(R.string.steam_login_approval_timeout), false
            ))
        }
    }

    private fun startPendingQrLoginPolling(pendingSessionId: String) {
        pendingLoginPollJob?.cancel()
        pendingLoginPollJob = viewModelScope.launch {
            repeat(60) {
                delay(2_000L)
                when (val result = withContext(Dispatchers.IO) {
                    loginImportService.pollQrLoginSession(pendingSessionId)
                }) {
                    is SteamLoginImportService.QrLoginResult.ChallengeRequired -> {
                        _uiState.value = _uiState.value.copy(
                            pendingQrLoginChallenge = SteamQrLoginChallengeUi(
                                pendingSessionId = result.pendingSessionId,
                                challengeUrl = result.challengeUrl
                            )
                        )
                    }
                    is SteamLoginImportService.QrLoginResult.LoginChallengeRequired -> {
                        handleLoginChallenge(result.challenge)
                        pendingLoginPollJob = null
                        return@launch
                    }
                    is SteamLoginImportService.QrLoginResult.ReadyForImport -> {
                        setLoading(true)
                        val successMessage = saveLoginResultSafely(result.result, pendingLoginDisplayName)
                        pendingLoginDisplayName = null
                        _uiState.value = _uiState.value.copy(
                            pendingLoginChallenge = null,
                            pendingQrLoginChallenge = null
                        )
                        successMessage?.let(::setMessage)
                        setLoading(false)
                        pendingLoginPollJob = null
                        return@launch
                    }
                    is SteamLoginImportService.QrLoginResult.Failure -> {
                        pendingLoginDisplayName = null
                        clearPendingLoginTarget()
                        loginImportService.clearPendingSession(pendingSessionId)
                        _uiState.value = _uiState.value.copy(pendingQrLoginChallenge = null)
                        setMessage(result.message)
                        pendingLoginPollJob = null
                        return@launch
                    }
                }
            }
            pendingLoginDisplayName = null
            clearPendingLoginTarget()
            _uiState.value = _uiState.value.copy(pendingQrLoginChallenge = null)
            loginImportService.clearPendingSession(pendingSessionId)
            setMessage(R.string.steam_login_approval_timeout)
            pendingLoginPollJob = null
        }
    }

    private fun selectRuntimeAccount(id: Long) {
        val state = _uiState.value
        inventoryLoadGeneration++
        confirmationGeneration++
        val accounts = state.accounts.map { account ->
            account.copy(selected = account.id == id)
        }
        mdbxAccountRecords = mdbxAccountRecords.map { record ->
            record.copy(account = record.account.copy(selected = record.account.id == id))
        }
        keepassAccountRecords = keepassAccountRecords.map { record ->
            record.copy(account = record.account.copy(selected = record.account.id == id))
        }
        bitwardenAccountRecords = bitwardenAccountRecords.map { record ->
            record.copy(account = record.account.copy(selected = record.account.id == id))
        }
        _uiState.value = state.copy(
            accounts = accounts,
            selectedAccountId = accounts.firstOrNull { it.id == id }?.id ?: accounts.firstOrNull()?.id,
            confirmations = emptyList(),
            authorizedDevices = emptyList(),
            selectedConfirmationIds = emptySet(),
            inventoryMarket = SteamInventoryMarketUiState()
        )
    }

    private fun applyListingsPage(page: SteamMarketListingsPage, append: Boolean) {
        updateInventoryMarket {
            it.copy(
                listings = if (append) {
                    (it.listings + page.items).distinctBy { listing -> listing.listingId }
                } else {
                    page.items
                },
                listingsTotal = page.totalActive,
                listingsNextStart = page.nextStart,
                listingsHasMore = page.hasMore,
                listingsLoading = false,
                listingsLoadingMore = false,
                listingsError = null
            )
        }
    }

    private fun updateInventoryMarket(
        transform: (SteamInventoryMarketUiState) -> SteamInventoryMarketUiState
    ) {
        _uiState.value = _uiState.value.copy(
            inventoryMarket = transform(_uiState.value.inventoryMarket)
        )
    }

    private suspend fun saveMaFilePayload(payload: SteamMaFilePayload, protectImport: Boolean = false) {
        when (val source = _uiState.value.storageSource) {
            SteamStorageSource.Local -> withContext(Dispatchers.IO) {
                repository.upsertFromMaFile(payload, protectImport)
            }
            is SteamStorageSource.Mdbx -> {
                val store = mdbxAccountStore
                    ?: throw IllegalStateException(appContext.getString(R.string.steam_cannot_load_mdbx_accounts))
                withContext(Dispatchers.IO) {
                    store.upsertPayload(source.databaseId, payload)
                }
                reloadMdbxAccounts(source)
            }
            is SteamStorageSource.KeePass -> {
                val store = keepassAccountStore
                    ?: throw IllegalStateException(appContext.getString(R.string.steam_keepass_storage_unavailable))
                withContext(Dispatchers.IO) { store.upsertPayload(source.databaseId, payload) }
                reloadKeePassAccounts(source)
            }
            is SteamStorageSource.Bitwarden -> {
                val store = bitwardenAccountStore
                    ?: throw IllegalStateException(appContext.getString(R.string.steam_bitwarden_storage_unavailable))
                withContext(Dispatchers.IO) { store.upsertPayload(source.vaultId, payload) }
                reloadBitwardenAccounts(source)
            }
        }
    }

    private suspend fun verifyPortableSteamTarget(accounts: List<SteamAccount>, target: SteamStorageTarget) {
        val saved = when (val source = target.source) {
            SteamStorageSource.Local -> repository.observeAccounts().first()
            is SteamStorageSource.KeePass -> requireNotNull(keepassAccountStore).loadAccounts(source.databaseId).map { it.account }
            is SteamStorageSource.Bitwarden -> requireNotNull(bitwardenAccountStore).loadAccounts(source.vaultId).map { it.account }
            is SteamStorageSource.Mdbx -> error("Native transfers use the shared manager")
        }
        accounts.forEach { original ->
            check(saved.any { candidate -> candidate.steamId == original.steamId &&
                runCatching { requireSteamMaFilePreserved(original.rawSteamGuardJson, candidate.rawSteamGuardJson) }.isSuccess }) {
                "Steam transfer could not be verified; the original was retained."
            }
        }
    }

    private suspend fun writeAccountsToStorageSource(
        accounts: List<SteamAccount>, target: SteamStorageTarget, relocate: Boolean
    ) {
        when (val targetSource = target.source) {
            SteamStorageSource.Local -> accounts.forEach { account ->
                if (relocate) repository.moveToCategory(account.id, target.categoryId)
                else repository.insertCopy(account, target.categoryId)
            }
            is SteamStorageSource.Mdbx -> {
                val store = requireNotNull(mdbxAccountStore)
                accounts.forEach { account ->
                    val entryId = if (relocate) requireNotNull(mdbxAccountRecords.firstOrNull { it.account.id == account.id }).entryId
                        else "steam_mafile:${java.util.UUID.randomUUID()}"
                    store.upsertAccount(targetSource.databaseId, entryId, account, target.folderId, relocate = true)
                }
            }
            is SteamStorageSource.KeePass -> {
                val store = requireNotNull(keepassAccountStore)
                accounts.forEach { account ->
                    val uuid = if (relocate) requireNotNull(keepassAccountRecords.firstOrNull { it.account.id == account.id }).entryUuid else null
                    if (relocate) store.moveToGroup(targetSource.databaseId, requireNotNull(uuid), target.groupPath)
                    else store.upsertAccount(targetSource.databaseId, null, target.groupPath, account)
                }
            }
            is SteamStorageSource.Bitwarden -> {
                val store = requireNotNull(bitwardenAccountStore)
                accounts.forEach { account ->
                    val entryId = if (relocate) requireNotNull(bitwardenAccountRecords.firstOrNull { it.account.id == account.id }).passwordEntryId else null
                    if (relocate) store.moveToFolder(targetSource.vaultId, requireNotNull(entryId), target.folderId)
                    else store.upsertAccount(targetSource.vaultId, null, account, target.folderId, relocate = true, forceNew = true)
                }
            }
        }
    }

    private suspend fun deleteAccountsFromStorageSource(
        source: SteamStorageSource,
        accountIds: List<Long>
    ) {
        when (source) {
            SteamStorageSource.Local -> {
                accountIds.forEach { accountId -> repository.delete(accountId) }
            }
            is SteamStorageSource.Mdbx -> {
                val store = mdbxAccountStore
                    ?: throw IllegalStateException(appContext.getString(R.string.steam_cannot_load_mdbx_accounts))
                val selectedIds = accountIds.toSet()
                val records = mdbxAccountRecords.filter { it.account.id in selectedIds }
                records.forEach { record ->
                    store.deleteAccount(source.databaseId, record)
                }
            }
            is SteamStorageSource.KeePass -> {
                val store = keepassAccountStore
                    ?: throw IllegalStateException(appContext.getString(R.string.steam_keepass_storage_unavailable))
                val selectedIds = accountIds.toSet()
                keepassAccountRecords
                    .filter { it.account.id in selectedIds }
                    .forEach { record ->
                        store.deleteAccount(source.databaseId, record.entryUuid, record.groupPath)
                    }
            }
            is SteamStorageSource.Bitwarden -> {
                val store = bitwardenAccountStore
                    ?: throw IllegalStateException(appContext.getString(R.string.steam_bitwarden_storage_unavailable))
                val selectedIds = accountIds.toSet()
                bitwardenAccountRecords
                    .filter { it.account.id in selectedIds }
                    .forEach { record ->
                        store.deleteAccount(source.vaultId, record.passwordEntryId)
                    }
            }
        }
    }

    private fun SteamAccount.toCompleteMaFilePayload(): SteamMaFilePayload {
        val maFileJson = SteamMaFileBackupCodec.encode(this)
        return parser.parse(
            maFileContent = maFileJson,
            fileName = SteamMaFileBackupCodec.fileName(this),
            displayNameOverride = displayName.takeIf { it.isNotBlank() },
            steamIdOverride = visibleSteamId.takeIf { it.isNotBlank() },
            allowMissingSteamId = !hasRealSteamId
        )
    }

    private suspend fun deleteAccountByActiveSource(
        accountId: Long, target: SteamAccount, generation: Long, revoked: Boolean = false
    ) {
        when (val source = _uiState.value.storageSource) {
            SteamStorageSource.Local -> {
                withContext(Dispatchers.IO) {
                    takagi.ru.monica.data.checkTrashAccess(generation)
                    repository.removeFromDevice(target, generation, revoked)
                }
                _uiState.value = _uiState.value.copy(
                    confirmations = emptyList(),
                    pendingLogins = emptyList(),
                    authorizedDevices = emptyList(),
                    selectedConfirmationIds = emptySet(),
                    inventoryMarket = SteamInventoryMarketUiState()
                )
            }
            is SteamStorageSource.Mdbx -> {
                val store = mdbxAccountStore ?: return
                val record = mdbxAccountRecords.firstOrNull { it.account.id == accountId } ?: return
                withContext(Dispatchers.IO) {
                    store.deleteAccount(source.databaseId, record)
                }
                reloadMdbxAccounts(source, clearAccountScopedState = true)
            }
            is SteamStorageSource.KeePass -> {
                val record = keepassAccountRecords.firstOrNull { it.account.id == accountId } ?: return
                keepassAccountStore?.deleteAccount(
                    source.databaseId,
                    record.entryUuid,
                    record.groupPath
                ) ?: return
                reloadKeePassAccounts(source, clearAccountScopedState = true)
            }
            is SteamStorageSource.Bitwarden -> {
                val record = bitwardenAccountRecords.firstOrNull { it.account.id == accountId } ?: return
                bitwardenAccountStore?.deleteAccount(source.vaultId, record.passwordEntryId) ?: return
                reloadBitwardenAccounts(source, clearAccountScopedState = true)
            }
        }
    }

    private suspend fun reloadMdbxAccounts(
        source: SteamStorageSource.Mdbx,
        clearAccountScopedState: Boolean = false
    ) {
        val store = mdbxAccountStore
            ?: throw IllegalStateException(appContext.getString(R.string.steam_cannot_load_mdbx_accounts))
        val authorize = mdbxAttachmentAuthorization()
        val records = withContext(Dispatchers.IO) { store.loadAccounts(source.databaseId) }
        kotlinx.coroutines.currentCoroutineContext().ensureActive(); authorize()
        mdbxAccountRecords = records
        updateForAccounts(
            accounts = records.map { it.account },
            nowMillis = System.currentTimeMillis(),
            storageSource = source,
            clearAccountScopedState = clearAccountScopedState
        )
    }

    private suspend fun reloadKeePassAccounts(
        source: SteamStorageSource.KeePass,
        clearAccountScopedState: Boolean = false
    ) {
        val store = keepassAccountStore
            ?: throw IllegalStateException(appContext.getString(R.string.steam_keepass_storage_unavailable))
        val records = withContext(Dispatchers.IO) { store.loadAccounts(source.databaseId) }
        keepassAccountRecords = records
        updateForAccounts(
            accounts = records.map { it.account },
            nowMillis = System.currentTimeMillis(),
            storageSource = source,
            clearAccountScopedState = clearAccountScopedState
        )
    }

    private suspend fun reloadBitwardenAccounts(
        source: SteamStorageSource.Bitwarden,
        clearAccountScopedState: Boolean = false
    ) {
        val store = bitwardenAccountStore
            ?: throw IllegalStateException(appContext.getString(R.string.steam_bitwarden_storage_unavailable))
        val records = withContext(Dispatchers.IO) {
            store.loadAccounts(source.vaultId, refreshRemote = true)
        }
        bitwardenAccountRecords = records
        updateForAccounts(
            accounts = records.map { it.account },
            nowMillis = System.currentTimeMillis(),
            storageSource = source,
            clearAccountScopedState = clearAccountScopedState
        )
    }

    private suspend fun persistRefreshedSession(
        source: SteamStorageSource,
        originalAccount: SteamAccount,
        refreshedAccount: SteamAccount
    ) {
        when (source) {
            SteamStorageSource.Local -> {
                if (!repository.persistRefresh(originalAccount, refreshedAccount)) {
                    throw kotlinx.coroutines.CancellationException("Steam account changed during refresh")
                }
            }
            is SteamStorageSource.Mdbx -> {
                val store = mdbxAccountStore ?: return
                val record = mdbxAccountRecords.firstOrNull { it.account.id == originalAccount.id }
                    ?: return
                val updatedRecord = store.upsertAccount(
                    databaseId = source.databaseId,
                    entryId = record.entryId,
                    account = refreshedAccount
                )
                mdbxAccountRecords = mdbxAccountRecords.map { existing ->
                    if (existing.entryId == record.entryId) updatedRecord else existing
                }
            }
            is SteamStorageSource.KeePass -> {
                val store = keepassAccountStore ?: return
                val record = keepassAccountRecords.firstOrNull { it.account.id == originalAccount.id }
                    ?: return
                val updatedRecord = store.upsertAccount(
                    databaseId = source.databaseId,
                    entryUuid = record.entryUuid,
                    groupPath = record.groupPath,
                    account = refreshedAccount
                )
                keepassAccountRecords = keepassAccountRecords.map { existing ->
                    if (existing.entryUuid == record.entryUuid) updatedRecord else existing
                }
            }
            is SteamStorageSource.Bitwarden -> {
                val store = bitwardenAccountStore ?: return
                val record = bitwardenAccountRecords.firstOrNull { it.account.id == originalAccount.id }
                    ?: return
                val updatedRecord = store.upsertAccount(
                    vaultId = source.vaultId,
                    existingPasswordEntryId = record.passwordEntryId,
                    account = refreshedAccount
                )
                bitwardenAccountRecords = bitwardenAccountRecords.map { existing ->
                    if (existing.passwordEntryId == record.passwordEntryId) updatedRecord else existing
                }
            }
        }
    }

    private fun accountById(accountId: Long): SteamAccount? {
        return _uiState.value.accounts.firstOrNull { it.id == accountId }
            ?: mdbxAccountRecords.firstOrNull { it.account.id == accountId }?.account
            ?: keepassAccountRecords.firstOrNull { it.account.id == accountId }?.account
            ?: bitwardenAccountRecords.firstOrNull { it.account.id == accountId }?.account
    }

    private fun selectedAccount(): SteamAccount? {
        val state = _uiState.value
        return state.accounts.firstOrNull { it.id == state.selectedAccountId }
            ?: state.accounts.firstOrNull()
    }

    private suspend fun ensureSteamSession(
        account: SteamAccount,
        rejectedToken: String? = null,
        verifySession: Boolean = false
    ): SteamAccount? {
        if (!account.hasRealSteamId || (account.accessToken.isNullOrBlank() && account.refreshToken.isNullOrBlank())) {
            return null
        }
        val source = _uiState.value.storageSource
        val generation = SessionManager.lockGeneration.value
        val epoch = loginEpoch
        fun current(): SteamAccount {
            val state = _uiState.value
            return state.accounts.firstOrNull {
                state.storageSource == source && SessionManager.lockGeneration.value == generation &&
                    SessionManager.isUnlocked.value && loginEpoch == epoch &&
                    it.id == account.id && it.steamId == account.steamId && it.sharedSecret == account.sharedSecret
            } ?: throw kotlinx.coroutines.CancellationException("Steam account no longer active")
        }
        val mutex = refreshLocks.computeIfAbsent(source to account.id) { Mutex() }
        return mutex.withLock {
            // Other reads for this account may have rotated both tokens while we waited.
            val latest = current()
            if (rejectedToken != null && rejectedToken != latest.accessToken) return@withLock latest
            val refresh = latest.refreshToken?.takeIf { it.isNotBlank() }
            if (refresh == null || (rejectedToken == null && !sessionRefreshService.shouldRefresh(latest))) {
                return@withLock latest
            }
            val authorize = if (latest.mdbxBaseline != null) mdbxAttachmentAuthorization() else ({})
            val result = withContext(Dispatchers.IO) {
                sessionRefreshService.refresh(latest.steamId, refresh, reportFailure = verifySession)
            }
            authorize()
            val active = current()
            if (active.accessToken != latest.accessToken || active.refreshToken != latest.refreshToken) return@withLock active
            if (result == null) return@withLock latest.takeUnless { it.accessToken.isNullOrBlank() || rejectedToken != null }
            val refreshed = active.copy(
                accessToken = result.accessToken,
                refreshToken = result.refreshToken ?: refresh,
                steamLoginSecure = "${active.steamId}||${result.accessToken}"
            )
            withContext(Dispatchers.IO) {
                current()
                authorize()
                persistRefreshedSession(source, active, refreshed)
            }
            authorize()
            val after = current()
            if (after.accessToken != active.accessToken || after.refreshToken != active.refreshToken) return@withLock after
            _uiState.update { state ->
                if (state.storageSource != source) state else state.copy(accounts = state.accounts.map { existing ->
                    if (existing.id == active.id && existing.steamId == active.steamId) existing.copy(
                        accessToken = refreshed.accessToken, refreshToken = refreshed.refreshToken,
                        steamLoginSecure = refreshed.steamLoginSecure
                    ) else existing
                })
            }
            refreshed
        }
    }

    private fun updateForAccounts(
        accounts: List<SteamAccount>,
        nowMillis: Long,
        storageSource: SteamStorageSource = _uiState.value.storageSource,
        clearAccountScopedState: Boolean = false
    ) {
        val previous = _uiState.value
        val previousSelected = previous.selectedAccountId
        val selected = accounts.firstOrNull { it.id == previousSelected }
            ?: accounts.firstOrNull { it.selected }
            ?: accounts.firstOrNull()
        val selectedChanged = previous.selectedAccountId != selected?.id || previous.storageSource != storageSource ||
            previous.accounts.firstOrNull { it.id == previousSelected }?.steamId != selected?.steamId
        if (selectedChanged || clearAccountScopedState) {
            inventoryLoadGeneration++
            confirmationGeneration++
        }
        val nowSeconds = nowMillis / 1000L
        _uiState.value = previous.copy(
            storageSource = storageSource,
            accounts = accounts,
            selectedAccountId = selected?.id,
            currentCode = selected?.let { SteamTotp.generateAuthCode(it.sharedSecret, nowSeconds) }.orEmpty(),
            secondsRemaining = secondsRemaining(nowMillis),
            periodProgress = periodProgress(nowMillis),
            confirmations = if (selectedChanged || clearAccountScopedState) emptyList() else previous.confirmations,
            pendingLogins = if (clearAccountScopedState || previous.storageSource != storageSource) emptyList()
                else previous.pendingLogins.filter { result ->
                    accounts.any { it.id == result.accountId && it.steamId == result.steamId && it.canApproveLogins }
                },
            authorizedDevices = if (selectedChanged || clearAccountScopedState) emptyList() else previous.authorizedDevices,
            selectedConfirmationIds = if (selectedChanged || clearAccountScopedState) emptySet() else previous.selectedConfirmationIds,
            inventoryMarket = if (selectedChanged || clearAccountScopedState) {
                SteamInventoryMarketUiState()
            } else {
                previous.inventoryMarket
            }
        )
    }

    private fun updateCodeTick(nowMillis: Long) {
        val account = selectedAccount()
        val nowSeconds = nowMillis / 1000L
        _uiState.value = _uiState.value.copy(
            currentCode = account?.let { SteamTotp.generateAuthCode(it.sharedSecret, nowSeconds) }.orEmpty(),
            secondsRemaining = secondsRemaining(nowMillis),
            periodProgress = periodProgress(nowMillis)
        )
    }

    private fun secondsRemaining(nowMillis: Long): Int {
        val remainingMillis = CODE_PERIOD_MS - Math.floorMod(nowMillis, CODE_PERIOD_MS)
        return ((remainingMillis + 999L) / 1000L).toInt().coerceIn(1, 30)
    }

    private fun periodProgress(nowMillis: Long): Float {
        val remainingMillis = CODE_PERIOD_MS - Math.floorMod(nowMillis, CODE_PERIOD_MS)
        return (remainingMillis.toFloat() / CODE_PERIOD_MS.toFloat()).coerceIn(0f, 1f)
    }

    private fun SteamAccount.steamRemarkNameOrNull(): String? {
        val remark = displayName.trim()
        val accountLabel = accountName.ifBlank { visibleSteamId }.trim()
        return remark.takeIf {
            it.isNotBlank() &&
                it != accountLabel &&
                it != steamId
        }
    }

    private fun setLoading(loading: Boolean) {
        _uiState.value = _uiState.value.copy(loading = loading)
    }

    private fun clearPendingLoginTarget() {
        pendingLoginCompletionAccountId = null
        pendingLoginRebindAccount = false
        pendingLoginCredentialEntryId = null
    }

    private fun SteamAccount.loginApprovalUnavailableMessage(): String? {
        return when {
            !hasRealSteamId -> appContext.getString(R.string.steam_no_login_missing_steamid)
            sharedSecret.isBlank() -> appContext.getString(R.string.steam_no_login_missing_shared_secret)
            accessToken.isNullOrBlank() && refreshToken.isNullOrBlank() ->
                appContext.getString(R.string.steam_no_login_missing_session_detail)
            else -> null
        }
    }

    private fun SteamAccount.confirmationUnavailableMessage(): String? {
        return when {
            !hasRealSteamId -> appContext.getString(R.string.steam_no_confirmation_missing_steamid)
            identitySecret.isNullOrBlank() -> appContext.getString(R.string.steam_no_confirmation_missing_identity_secret)
            accessToken.isNullOrBlank() && refreshToken.isNullOrBlank() ->
                appContext.getString(R.string.steam_no_confirmation_missing_session_detail)
            else -> null
        }
    }

    private fun setMessage(message: String) {
        _uiState.value = _uiState.value.copy(message = message)
    }

    private fun setMessage(@StringRes resId: Int, vararg formatArgs: Any) {
        _uiState.value = _uiState.value.copy(message = appContext.getString(resId, *formatArgs))
    }

    companion object {
        private const val CODE_PERIOD_MS = 30_000L
        private const val CODE_TICK_INTERVAL_MS = 250L

        fun factory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val database = SteamDatabase.getDatabase(appContext)
                    val passwordDatabase = PasswordDatabase.getDatabase(appContext)
                    val securityManager = SecurityManager(appContext)
                    val mdbxRepository = MdbxRepositoryFactory.create(
                        context = appContext,
                        database = passwordDatabase,
                        securityManager = securityManager
                    )
                    val keepassService = KeePassKdbxService(
                        context = appContext,
                        dao = passwordDatabase.localKeePassDatabaseDao(),
                        securityManager = securityManager
                    )
                    val bitwardenRepository = BitwardenRepository.getInstance(appContext)
                    return SteamViewModel(
                        appContext = appContext,
                        repository = SteamAccountRepository(database.steamAccountDao(), securityManager),
                        mdbxRepository = mdbxRepository,
                        keepassAccountStore = SteamKeePassAccountStore(keepassService),
                        bitwardenAccountStore = SteamBitwardenAccountStore(
                            database = passwordDatabase,
                            bitwardenRepository = bitwardenRepository,
                            attachmentFacade = AttachmentContainer.facade(appContext)
                        )
                    ) as T
                }
            }
        }
    }
}
