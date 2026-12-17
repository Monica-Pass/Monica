package takagi.ru.monica.ui.screens

import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.backup.*
import takagi.ru.monica.data.BackupPreferences
import takagi.ru.monica.data.BackupReport
import takagi.ru.monica.data.FailedItem
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.components.SelectiveBackupCard
import takagi.ru.monica.ui.components.BackupProblemDialog
import takagi.ru.monica.utils.*

@Composable
internal fun GoogleDriveBackupScreen(passwords: PasswordRepository, items: SecureItemRepository, onBack: () -> Unit) {
    val unlocked by SessionManager.isUnlocked.collectAsState()
    val generation by SessionManager.lockGeneration.collectAsState()
    if (!unlocked) return
    key(generation) { GoogleBackupAccountScreen(passwords, items, onBack) }
}

@Composable
private fun GoogleBackupAccountScreen(passwords: PasswordRepository, items: SecureItemRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    var account by remember { mutableStateOf<String?>(null) }
    var location by remember { mutableStateOf<GoogleBackupLocation?>(null) }
    var initializing by remember { mutableStateOf(true) }
    var signing by remember { mutableStateOf(false) }
    var accountError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val picker = rememberGoogleDriveSignIn(onAccount = {
        // Do not keep a bearer token in screen state. All file requests are pinned to this account.
        val selected = it.accountId
        scope.launch {
            try {
                val previous = location
                if (previous != null && previous.account != selected) withContext(Dispatchers.IO) {
                    val settings = GoogleBackupSettings(context)
                    val old = settings.plan(previous.account)
                    if (old.automatic) settings.configure(previous, old.copy(automatic = false))
                }
                account = selected
                accountError = null
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { accountError = resources.getString(R.string.folder_backup_failed) }
            finally { signing = false }
        }
    }, onError = {
        signing = false
        if (it !is CancellationException) accountError = it.localizedMessage ?: resources.getString(R.string.keepass_gdrive_sign_in_failed)
    })
    LaunchedEffect(Unit) {
        try {
            location = withContext(Dispatchers.IO) { GoogleBackupSettings(context).read() }
            account = location?.account
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { accountError = resources.getString(R.string.folder_backup_failed) }
        finally { initializing = false }
    }
    val signIn = { signing = true; accountError = null; picker() }
    key(account) {
        GoogleBackupContent(account, location?.takeIf { it.account == account }, { location = it },
            initializing || signing, accountError, signIn, passwords, items, onBack)
    }
}

@Composable
internal fun GoogleBackupContent(account: String?, location: GoogleBackupLocation?, save: (GoogleBackupLocation) -> Unit,
    connecting: Boolean, accountError: String?, signIn: () -> Unit, passwords: PasswordRepository,
    items: SecureItemRepository, onBack: () -> Unit, drive: GoogleDriveBackup? = null,
    loadHistory: suspend (GoogleDriveBackup) -> List<GoogleBackupRecord> = { it.history() }) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val scope = rememberCoroutineScope()
    val source = remember(location, drive) { location?.let { drive ?: GoogleDriveBackup(context, it) } }
    var revision by remember { mutableIntStateOf(0) }
    var history by remember(location) { mutableStateOf(emptyList<GoogleBackupRecord>()) }
    var reading by remember(location) { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var folders by remember { mutableStateOf(false) }
    var plan by remember(location) { mutableStateOf<GoogleBackupPlan?>(null) }
    var savingPlan by remember(location) { mutableStateOf(false) }
    val options = plan?.options ?: BackupPreferences()
    val published by GoogleBackupScheduler.published.collectAsState()
    val attentionPlan by GoogleBackupScheduler.needsAttention.collectAsState()
    val needsAttention = attentionPlan != null && attentionPlan == plan?.id
    var create by remember { mutableStateOf(false) }
    var problem by remember(location) { mutableStateOf<BackupReport?>(null) }
    var approved by remember(location) { mutableStateOf(emptyList<FailedItem>()) }
    var editPassword by remember { mutableStateOf(false) }
    var savedPassword by remember { mutableStateOf<Boolean?>(null) }
    var restore by remember { mutableStateOf<GoogleBackupRecord?>(null) }
    var deleting by remember { mutableStateOf<GoogleBackupRecord?>(null) }
    val busy = connecting || reading || working || savingPlan || restore != null || deleting != null || create || editPassword
    fun action(block: suspend () -> Unit) {
        if (working) return
        working = true; error = null
        scope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.localizedMessage ?: resources.getString(R.string.folder_backup_failed) }
            finally { working = false }
        }
    }
    LaunchedEffect(account, location) {
        if (account == null) return@LaunchedEffect
        try {
            val loaded = withContext(Dispatchers.IO) {
                GoogleBackupScheduler.refreshAttention(context)
                val settings = GoogleBackupSettings(context)
                settings.plan(account) to (settings.password(account) != null)
            }
            plan = loaded.first
            savedPassword = loaded.second
        }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = resources.getString(R.string.folder_backup_failed) }
    }
    fun updatePlan(next: GoogleBackupPlan) {
        if (location == null || working || connecting) return
        var persisted = plan ?: return
        plan = next.copy(automatic = next.automatic && next.options.hasAnyEnabled())
        if (savingPlan) return
        savingPlan = true
        error = null
        val generation = SessionManager.lockGeneration.value
        val epoch = FolderBackupRunner.foregroundEpoch.get()
        scope.launch {
            try {
                while (true) {
                    val requested = plan ?: break
                    persisted = withContext(Dispatchers.IO) {
                        if (!FolderBackupRunner.authorized(generation) || FolderBackupRunner.foregroundEpoch.get() != epoch)
                            throw CancellationException("Backup session ended")
                        GoogleBackupSettings(context).configure(location, requested)
                    }
                    if (plan == requested) break
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = resources.getString(R.string.folder_backup_failed) }
            finally { plan = persisted; savingPlan = false }
        }
    }
    fun backup(target: GoogleDriveBackup, secret: String? = null, skipped: List<FailedItem> = emptyList()) {
        val selected = options
        action {
            val report = try {
                target.create(passwords, items, selected, secret, skippedPasskeys = skipped)
            } catch (e: IncompleteBackupException) {
                problem = e.report
                return@action
            }
            revision++
            if (report.skippedItems.isNotEmpty()) problem = report
            else Toast.makeText(context, R.string.webdav_backup_success, Toast.LENGTH_SHORT).show()
        }
    }
    fun requestBackup(target: GoogleDriveBackup, skipped: List<FailedItem> = emptyList()) {
        problem = null
        if (savedPassword == true) backup(target, skipped = skipped)
        else {
            approved = skipped
            create = true
        }
    }
    LaunchedEffect(source, revision, published) {
        if (source == null) return@LaunchedEffect
        reading = true; error = null
        try { history = loadHistory(source) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = e.localizedMessage ?: resources.getString(R.string.keepass_gdrive_load_files_failed) }
        finally { reading = false }
    }
    CloudBackupPage(title = Setting.GOOGLE_DRIVE_BACKUP.title(), configured = source != null,
        backups = history.map { it.file }, loading = reading, refreshEnabled = !busy,
        onRefresh = { revision++ }, onNavigateBack = onBack, errorMessage = accountError ?: error ?:
            if (needsAttention) stringResource(R.string.backup_incomplete_upload_blocked) else null,
        primaryAction = {
            when {
                account == null -> CloudBackupPrimaryButton(stringResource(R.string.keepass_gdrive_sign_in_action), signIn, !busy, connecting, Icons.Default.Login)
                source == null -> CloudBackupPrimaryButton(stringResource(R.string.folder_select_folder), { folders = true }, !busy, working, Icons.Default.FolderOpen)
                else -> CloudBackupPrimaryButton(stringResource(if (needsAttention) R.string.passkey_retry_full_backup else R.string.webdav_create_new_backup), {
                    requestBackup(source)
                }, !busy && plan != null && options.hasAnyEnabled(), working)
            }
        }, location = {
            CloudBackupLocationCard(account ?: "Google Drive", location?.label ?: stringResource(R.string.folder_select_folder),
                onClick = if (account != null && !busy) ({ folders = true }) else null, busy = connecting,
                actionLabel = stringResource(R.string.folder_select_folder))
        }, connection = {
            CloudBackupNotice(stringResource(R.string.drive_visible_files))
            if (account != null) DatabaseManagementActionGroup(listOf(
                DatabaseManagementAction(Icons.Default.ManageAccounts, stringResource(R.string.keepass_gdrive_switch_account), signIn, enabled = !busy)))
        }, settings = {
            CloudBackupConnectionSettings(stringResource(R.string.onedrive_backup_directory_label),
                listOf(stringResource(R.string.username) to account.orEmpty(), stringResource(R.string.onedrive_backup_directory_label) to location?.label.orEmpty()),
                listOf(DatabaseManagementAction(Icons.Default.FolderOpen, stringResource(R.string.folder_select_folder), { folders = true }, enabled = !busy),
                    DatabaseManagementAction(Icons.Default.ManageAccounts, stringResource(R.string.keepass_gdrive_switch_account), signIn, enabled = !busy)))
            CloudBackupNotice(stringResource(R.string.drive_visible_files))
            if (account != null) DatabaseManagementActionGroup(listOf(DatabaseManagementAction(
                Icons.Default.Key, stringResource(R.string.folder_backup_password), { editPassword = true },
                subtitle = when (savedPassword) {
                    true -> stringResource(R.string.common_account_configured)
                    false -> stringResource(R.string.not_set)
                    null -> null
                }, enabled = !busy && savedPassword != null)))
            plan?.let { current ->
                CloudBackupOptionSwitch(Setting.GOOGLE_DRIVE_AUTOMATIC.title(),
                    when {
                        savedPassword != true -> stringResource(R.string.zip_backup_password_required)
                        !options.hasAnyEnabled() -> stringResource(R.string.backup_select_content)
                        else -> Setting.GOOGLE_DRIVE_AUTOMATIC.summary()
                    }, current.automatic, { updatePlan(current.copy(automatic = it)) },
                    enabled = !working && (current.automatic || (savedPassword == true && options.hasAnyEnabled())),
                    icon = Icons.Default.Schedule)
                CloudBackupOptionSwitch(Setting.GOOGLE_DRIVE_CHANGES.title(), Setting.GOOGLE_DRIVE_CHANGES.summary(),
                    current.afterChanges, { updatePlan(current.copy(afterChanges = it)) },
                    enabled = current.automatic && !working, icon = Icons.Default.Update)
                BackupEncryptionFormatField(options.encryptionFormat, {
                    updatePlan(current.copy(options = options.copy(encryptionFormat = it)))
                })
                GoogleBackupChoices(options, { updatePlan(current.copy(options = it)) }, passwords, items)
            }
        }, backupRow = { index, backup ->
            val record = history[index]
            CloudBackupFileRow(backup, Formatter.formatShortFileSize(context, backup.size), index, history.size,
                warningLabel = if (backup.name.contains("_partial_")) stringResource(R.string.passkey_partial_saved) else null,
                onRestore = { restore = record }, onDelete = { deleting = record }, enabled = !busy)
        })
    problem?.let { report ->
        if (source != null) BackupProblemDialog(report, onDismiss = { problem = null },
            onRetry = { requestBackup(source) }, onSkipPasskeys = { requestBackup(source, it) },
            partialSaved = report.success && report.dataComplete && report.skippedItems.isNotEmpty())
    }
    if (folders && account != null) GoogleBackupFolderPicker(account, { folders = false }) { chosen ->
        folders = false
        action { withContext(Dispatchers.IO) { GoogleBackupSettings(context).save(chosen) }; save(chosen) }
    }
    if ((create || editPassword) && account != null) {
        var password by remember { mutableStateOf("") }
        var confirmation by remember { mutableStateOf("") }
        val close = { create = false; editPassword = false; approved = emptyList<FailedItem>() }
        fun savePreset(value: String?) {
            close()
            action {
                val generation = SessionManager.lockGeneration.value
                val epoch = FolderBackupRunner.foregroundEpoch.get()
                plan = withContext(Dispatchers.IO) {
                    val settings = GoogleBackupSettings(context)
                    if (!FolderBackupRunner.authorized(generation) || FolderBackupRunner.foregroundEpoch.get() != epoch)
                        throw CancellationException("Backup session ended")
                    settings.setPassword(account, value)
                    settings.plan(account)
                }
                savedPassword = value != null
            }
        }
        AlertDialog(onDismissRequest = close, title = { Text(stringResource(
            if (editPassword) R.string.zip_backup_password_title else R.string.webdav_create_new_backup)) },
            text = { androidx.compose.foundation.layout.Column(Modifier.verticalScroll(rememberScrollState())) {
                FolderPasswordForm(password, confirmation, { password = it }, { confirmation = it }, existing = false, busy = false)
                if (editPassword && savedPassword == true) TextButton(onClick = { savePreset(null) }) {
                    Text(stringResource(R.string.clear))
                }
            } }, confirmButton = { TextButton(onClick = {
                if (editPassword) savePreset(password) else if (source != null) {
                    backup(source, password, approved)
                    close()
                }
            }, enabled = password.isNotBlank() && password == confirmation) {
                Text(stringResource(if (editPassword) R.string.save else R.string.create))
            } }, dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } })
    }
    deleting?.let { record -> AlertDialog(onDismissRequest = { deleting = null }, title = { Text(stringResource(R.string.delete_backup)) },
        text = { Text(stringResource(R.string.delete_backup_confirm, record.file.name)) }, confirmButton = {
            TextButton(onClick = { deleting = null; if (source != null) action { source.trash(record); revision++ } }) { Text(stringResource(R.string.delete)) }
        }, dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } }) }
    restore?.let { record -> if (source != null) key(record.file.path) {
        BackupRestoreDialogs(record.file, { password, overwrite, config -> source.read(record, password, overwrite, config) },
            passwords, items, { revision++ }, { restore = null }, {})
    } }
}

@Composable
private fun GoogleBackupChoices(options: BackupPreferences, update: (BackupPreferences) -> Unit,
    passwords: PasswordRepository, items: SecureItemRepository) {
    val context = LocalContext.current
    val counts by produceState<Result<List<Int>>?>(null) {
        value = try { Result.success(withContext(Dispatchers.IO) {
            val db = PasswordDatabase.getDatabase(context)
            listOf(passwords.getLocalEntriesCount(), items.getLocalItemCountByType(ItemType.TOTP), items.getLocalItemCountByType(ItemType.DOCUMENT),
                items.getLocalItemCountByType(ItemType.BANK_CARD), items.getLocalItemCountByType(ItemType.NOTE),
                passwords.getLocalDeletedEntriesCount() + items.getLocalDeletedItemCount(), db.passkeyDao().getLocalPasskeyCount(),
                db.localKeePassDatabaseDao().getAllDatabasesSync().size)
        }) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
    }
    val available = counts?.getOrNull()
    if (available != null) with(available) { SelectiveBackupCard(options, update, get(0), get(1), get(2), get(3), get(4), get(5), get(6), get(7)) }
    else if (counts?.isFailure == true) CloudBackupNotice(stringResource(R.string.folder_backup_failed), error = true)
}

@Composable
private fun GoogleBackupFolderPicker(account: String, dismiss: () -> Unit, select: (GoogleBackupLocation) -> Unit) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val scope = rememberCoroutineScope()
    val drive = remember(account) { GoogleDriveFiles(context, account) }
    var trail by remember { mutableStateOf(listOf("root" to "")) }
    val parent = trail.last().first
    val label = trail.joinToString("/") { it.second }.ifEmpty { "/" }
    var revision by remember { mutableIntStateOf(0) }
    var entries by remember(parent, revision) { mutableStateOf<List<FileSourceEntry>?>(null) }
    var error by remember(parent, revision) { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    LaunchedEffect(parent, revision) {
        error = null
        try { entries = drive.list(parent).filter { it.folder }.sortedBy { it.name }.map { FileSourceEntry(id = it.id, name = it.name, path = it.id, isDirectory = true) } }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = e.localizedMessage ?: resources.getString(R.string.keepass_gdrive_load_files_failed) }
    }
    CloudBackupFolderSheet(account, label, entries.orEmpty(), creating || (entries == null && error == null), true, error,
        onNavigateUp = { if (trail.size > 1) trail = trail.dropLast(1) }, onRefresh = { revision++ },
        onCreateFolder = { editing = true }, onEntryClick = { it.id?.let { id -> trail = trail + (id to it.name) } },
        onSave = { select(GoogleBackupLocation(account, parent, label)) }, onDismiss = dismiss,
        title = stringResource(R.string.folder_select_folder), emptyMessage = stringResource(R.string.google_drive_no_folders), canSave = entries != null)
    if (editing) {
        var name by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { editing = false }, title = { Text(stringResource(R.string.keepass_webdav_create_folder_title)) },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.folder_name)) }, singleLine = true) },
            confirmButton = { TextButton(onClick = {
                val childName = name.trim(); editing = false; creating = true
                scope.launch {
                    try { drive.folder(parent, childName); revision++ }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { error = e.localizedMessage ?: resources.getString(R.string.keepass_webdav_create_folder_failed) }
                    finally { creating = false }
                }
            }, enabled = name.isNotBlank()) { Text(stringResource(R.string.create)) } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text(stringResource(R.string.cancel)) } })
    }
}
