package takagi.ru.monica.ui.accountsync

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.isUsable
import takagi.ru.monica.navigation.Screen
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.viewmodel.LocalKeePassViewModel
import takagi.ru.monica.viewmodel.MdbxViewModel

internal const val ACCOUNTS_ROUTE = "account_sync"
internal val LocalAccounts = staticCompositionLocalOf<AccountSource?> { null }

internal interface AccountSource {
    val providers: Map<Int, String>
    val navigate: (String) -> Unit
    @Composable fun accounts(): List<SyncAccount>
    val initialAccountId: String? get() = null
    val addOnOpen: Boolean get() = false
    fun manage(accountId: String?, add: Boolean) = navigate(ACCOUNTS_ROUTE)

    @Composable fun notices(): List<LoginNotice> {
        val hint = androidx.compose.ui.res.stringResource(R.string.login_review_hint)
        val unlocked by SessionManager.isUnlocked.collectAsState()
        if (!unlocked) return emptyList()
        return takagi.ru.monica.notifications.LoginRequestNotifications.pending.groupBy { it.service }.map { (service, requests) ->
            val account = requests.map { it.account }.distinct().singleOrNull()?.takeIf { it.isNotBlank() } ?: hint
            LoginNotice(service, requests.sumOf { it.count }, requests.first().device.ifBlank { account }, account)
        }.sortedBy { it.service.ordinal }
    }
}

private fun lastSuccess(timestamp: Long?) = timestamp?.takeIf { it > 0L }?.let {
    java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it))
}

private fun status(value: String) = when (value) {
    "IN_SYNC" -> R.string.sync_status_synced_short
    "SYNCING" -> R.string.sync_status_syncing_short
    "CONFLICT" -> R.string.sync_status_conflict_short
    "FAILED" -> R.string.sync_status_failed_short
    "REMOTE_CHANGED" -> R.string.keepass_remote_sync_status_remote_changed
    "PENDING_UPLOAD" -> R.string.keepass_remote_sync_status_pending_upload
    "LOCAL_ONLY" -> R.string.sync_status_local_short
    else -> R.string.sync_status_pending_short
}

private fun provider(type: String) = when (type) {
    "WEBDAV" -> R.string.keepass_webdav_database_badge
    "GOOGLE_DRIVE" -> R.string.keepass_gdrive_database_badge
    "ONEDRIVE" -> R.string.keepass_onedrive_database_badge
    else -> null
}

internal class AccountHost(
    private val bitwarden: BitwardenViewModel,
    private val keepass: LocalKeePassViewModel,
    private val mdbx: MdbxViewModel,
    private val plus: Boolean,
    override val navigate: (String) -> Unit,
) : AccountSource {
    override var initialAccountId: String? = null
        private set
    override var addOnOpen = false
        private set

    override fun manage(accountId: String?, add: Boolean) {
        initialAccountId = accountId
        addOnOpen = add
        navigate(ACCOUNTS_ROUTE)
    }

    override val providers = buildMap {
        if (plus) put(R.string.filter_bitwarden, Screen.BitwardenLogin.route)
        put(R.string.keepass_gdrive_database_badge, Screen.GoogleDriveBackup.route)
        put(R.string.keepass_onedrive_database_badge, Screen.OneDriveBackup.route)
        put(R.string.keepass_webdav_database_badge, Screen.WebDavBackup.route)
    }

    @Composable
    override fun accounts(): List<SyncAccount> {
        val unlocked by SessionManager.isUnlocked.collectAsState()
        if (!unlocked) return emptyList()
        val context = LocalContext.current.applicationContext
        val database = remember(context) { PasswordDatabase.getDatabase(context) }
        val sources by remember(database) { database.keepassRemoteSourceDao().getAllSources() }
            .collectAsStateWithLifecycle(emptyList())
        val nativeSources by remember(database) { database.mdbxRemoteSourceDao().getAllSources() }
            .collectAsStateWithLifecycle(emptyList())
        val files by keepass.allDatabases.collectAsStateWithLifecycle()
        val native by mdbx.allDatabases.collectAsStateWithLifecycle()
        val vaults by bitwarden.vaults.collectAsStateWithLifecycle()
        val statuses by bitwarden.syncStatusByVault.collectAsStateWithLifecycle()
        val backups by produceState<Map<Pair<Int, String>, String>>(emptyMap(), context) {
            value = withContext(Dispatchers.IO) {
                buildMap {
                    runCatching { takagi.ru.monica.backup.GoogleBackupSettings(context).read() }.getOrNull()?.let {
                        put(R.string.keepass_gdrive_database_badge to it.account, it.account)
                    }
                    runCatching { takagi.ru.monica.utils.OneDriveBackupHelper(context).getConfig() }.getOrNull()?.let {
                        put(R.string.keepass_onedrive_database_badge to it.accountId, it.username.ifBlank { it.displayName })
                    }
                }
            }
        }
        val remoteSources = nativeSources
        val types = native.associate { it.sourceId to it.sourceType }
        val bindings by produceState<Map<Long, String>>(emptyMap(), remoteSources, types) {
            value = withContext(Dispatchers.IO) {
                val security by lazy { takagi.ru.monica.security.SecurityManager(context) }
                remoteSources.mapNotNull { source ->
                    val type = types[source.id]
                    if (type != "REMOTE_GOOGLE_DRIVE" && type != "REMOTE_ONEDRIVE") return@mapNotNull null
                    runCatching {
                        val identity = security.decryptData(requireNotNull(source.usernameEncrypted))
                        source.id to if (type == "REMOTE_GOOGLE_DRIVE") takagi.ru.monica.utils.GoogleMdbxBinding.decode(identity).account else identity
                    }.getOrNull()
                }.toMap()
            }
        }
        val webDav by produceState<SyncAccount?>(null, context) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val helper = takagi.ru.monica.utils.WebDavHelper(context)
                    val config = helper.getCurrentConfig() ?: return@runCatching null
                    val host = android.net.Uri.parse(config.serverUrl).host.orEmpty()
                    val route = Screen.WebDavBackup.route
                    val last = helper.getLastBackupTime()
                    val work = takagi.ru.monica.utils.AutoBackupManager(context).getLastBackupStatus()
                    val state = when (work?.state) {
                        androidx.work.WorkInfo.State.RUNNING -> R.string.sync_status_syncing_short
                        androidx.work.WorkInfo.State.FAILED -> R.string.sync_status_failed_short
                        else -> if (last > 0L) R.string.sync_status_synced_short else R.string.sync_status_pending_short
                    }
                    SyncAccount(R.string.keepass_webdav_database_badge, "backup", host, route,
                        listOf(SyncItem(context.getString(R.string.preview_full), state, route, TargetKind.BACKUP,
                            lastSuccess = lastSuccess(last), sync = null)))
                }.getOrNull()
            }
        }
        return buildList<SyncAccount> {
            webDav?.let { add(it) }
            if (plus) vaults.forEach { vault ->
                val state = statuses[vault.id]
                val label = when {
                    vault.isLocked -> R.string.ime_state_locked
                    state?.isRunning == true -> R.string.sync_status_syncing_short
                    state?.lastError != null -> R.string.sync_status_failed_short
                    state?.queuedReason != null || state?.blockedReason != null -> R.string.sync_status_pending_short
                    state?.lastSuccessAt != null || vault.lastSyncAt != null -> R.string.sync_status_synced_short
                    else -> R.string.sync_status_pending_short
                }
                val route = "bitwarden/account/${vault.id}"
                val sync = if (vault.isLocked || state?.isRunning == true || state?.blockedReason != null) null else ({ if (SessionManager.isUnlocked.value) bitwarden.requestManualSync(vault.id) })
                add(SyncAccount(R.string.filter_bitwarden, vault.id.toString(), vault.email, route,
                    listOf(SyncItem(android.net.Uri.parse(vault.serverUrl).host.orEmpty(), label, route, TargetKind.BITWARDEN, "bw:${vault.id}",
                        lastSuccess = lastSuccess(state?.lastSuccessAt ?: vault.lastSyncAt), sync = sync))))
            }
            val groups = linkedMapOf<Pair<Int, String>, MutableList<SyncItem>>()
            val names = mutableMapOf<Pair<Int, String>, String>()
            backups.forEach { (key, name) ->
                groups[key] = mutableListOf(SyncItem(context.getString(R.string.preview_full),
                    R.string.sync_status_pending_short, providers.getValue(key.first), TargetKind.BACKUP,
                    id = "backup:${key.first}", sync = null))
                names[key] = name
            }
            files.forEach { file ->
                val source = sources.firstOrNull { it.id == file.sourceId } ?: return@forEach
                val label = provider(source.providerType.name) ?: return@forEach
                val account = source.accountId?.takeIf { it.isNotBlank() }
                val key = label to (account ?: "kp:${source.id}")
                names.putIfAbsent(key, account?.takeIf { '@' in it } ?: source.displayName)
                val sync = if (file.lastSyncStatus.name in setOf("CONFLICT", "SYNCING")) null
                    else ({ if (SessionManager.isUnlocked.value) keepass.syncRemoteDatabase(file.id) })
                groups.getOrPut(key) { mutableListOf() }.add(SyncItem(file.name, status(file.lastSyncStatus.name),
                    Screen.LocalKeePass.route, TargetKind.KDBX, "kp:${file.id}", lastSuccess = lastSuccess(file.lastSyncedAt), sync = sync))
            }
            native.filter { it.isUsable }.forEach { file ->
                val source = nativeSources.firstOrNull { it.id == file.sourceId } ?: return@forEach
                val label = provider(file.sourceType.removePrefix("REMOTE_")) ?: return@forEach
                val account = bindings[source.id]
                val key = label to (account ?: "mdbx:${source.id}")
                names.putIfAbsent(key, account?.takeIf { '@' in it } ?: source.displayName)
                val sync = if (file.lastSyncStatus in setOf("CONFLICT", "SYNCING")) null else ({ if (SessionManager.isUnlocked.value) mdbx.syncVault(file.id) })
                groups.getOrPut(key) { mutableListOf() }.add(SyncItem(file.name, status(file.lastSyncStatus),
                    Screen.MdbxManager.createRoute(databaseId = file.id), TargetKind.MDBX, "mdbx:${file.id}",
                    lastSuccess = lastSuccess(file.lastSyncedAt), sync = sync))
            }
            groups.forEach { (key, items) -> add(SyncAccount(key.first, key.second, names[key].orEmpty(),
                providers.getValue(key.first), items)) }
        }
    }
}
