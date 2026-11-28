package takagi.ru.monica.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.backup.*
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.components.SettingsPanelGroup
import takagi.ru.monica.ui.components.SettingsPanelRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FolderBackupScreen(
    onNavigateBack: () -> Unit,
    passwordRepository: takagi.ru.monica.repository.PasswordRepository,
    secureItemRepository: takagi.ru.monica.repository.SecureItemRepository,
) {
    val unlocked by SessionManager.isUnlocked.collectAsState()
    if (!unlocked) return
    val model: FolderBackupViewModel = viewModel()
    val state by model.state.collectAsState()
    val running by FolderBackupRunner.running.collectAsState()
    val status by FolderBackupRunner.status.collectAsState()
    val context = LocalContext.current
    val focus = LocalSettingsSearchNavigation.current?.focusTitleRes
    var editing by remember { mutableStateOf(false) }
    var selectedTree by remember { mutableStateOf<Uri?>(null) }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var pickerError by remember { mutableIntStateOf(0) }
    var help by remember { mutableStateOf(false) }
    var changeKeep by remember { mutableStateOf(false) }
    var restoreRecord by remember { mutableStateOf<FolderBackupRecord?>(null) }
    var restoreBusy by remember { mutableStateOf(false) }
    var runTree by remember { mutableStateOf<String?>(null) }

    fun closeEditor() {
        editing = false
        selectedTree = null
        password = ""
        confirmation = ""
        pickerError = 0
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null && SessionManager.isUnlocked.value) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, SafBackupDestination.GRANTS)
                selectedTree = uri
                editing = true
                pickerError = 0
            } catch (_: SecurityException) { pickerError = R.string.folder_backup_permission_error }
        }
    }
    val tree = selectedTree
    val selectedLabel by key(tree) {
        produceState(initialValue = "", tree) {
            if (tree != null) value = withContext(Dispatchers.IO) {
                try { SafBackupDestination(context, tree).label() }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { "" } // Save still validates access and reports provider failures.
            }
        }
    }
    LaunchedEffect(running) {
        if (running) runTree = state.tree else model.refresh()
    }
    val form = !state.configured || editing
    val busy = state.busy || running || restoreBusy
    val canSave = (tree != null || state.configured) &&
        ((password.isNotBlank() && password == confirmation) ||
            (state.configured && password.isEmpty() && confirmation.isEmpty()))
    val backups = remember(state.records) { state.records.map { it.asBackupFile() } }
    val runNotice = if (!form && runTree == state.tree && !running && status != R.string.folder_backup_written) status else 0
    val notice = listOf(pickerError, state.error, runNotice).firstOrNull { it != 0 }
    CloudBackupPage(
        title = Setting.FOLDER_BACKUP.title(), configured = !form,
        backups = backups, loading = state.busy,
        refreshEnabled = !busy, onRefresh = model::refresh, onNavigateBack = onNavigateBack,
        onCancelConnection = if (editing && state.configured) ::closeEditor else null,
        initialTab = if (focus in listOf(Setting.FOLDER_BACKUP_PASSWORD.titleRes,
            Setting.FOLDER_BACKUP_AUTOMATIC.titleRes, Setting.FOLDER_BACKUP_CHANGES.titleRes,
            Setting.FOLDER_BACKUP_KEEP.titleRes)) 1 else 0,
        tabKey = focus, keepTabOnConnectionCancel = true, showLocationInSettings = true,
        errorMessage = notice?.let { stringResource(it) },
        topBarActions = { IconButton(onClick = { help = true }) {
            Icon(Icons.Default.Info, stringResource(R.string.help))
        } },
        primaryAction = {
            CloudBackupPrimaryButton(
                label = stringResource(if (form) R.string.save else R.string.webdav_create_new_backup),
                onClick = { if (form) model.save(tree, password, state.automatic, state.afterChanges, state.keep) { closeEditor() }
                    else FolderBackupRunner.startManual(context) },
                enabled = if (form) canSave && !busy else !busy, busy = busy,
                icon = if (form) Icons.Default.Check else Icons.Default.SaveAlt,
            )
        },
        location = {
            CloudBackupLocationCard(
                title = when {
                    tree != null -> selectedLabel.ifBlank { stringResource(R.string.folder_backup_selected) }
                    state.configured -> state.label.ifBlank { stringResource(R.string.folder_backup_selected) }
                    else -> stringResource(R.string.folder_select_folder)
                },
                subtitle = if (state.configured) Setting.FOLDER_BACKUP_FOLDER.title() else Setting.FOLDER_BACKUP_FOLDER.summary(),
                icon = Icons.Default.FolderOpen,
                modifier = Modifier.settingsSearchAnchor(Setting.FOLDER_BACKUP_FOLDER.title()),
                onClick = if (!busy) ({ picker.launch(selectedTree ?: state.tree.takeIf { it.isNotBlank() }?.let(Uri::parse)) }) else null,
                actionLabel = stringResource(R.string.folder_select_folder),
            )
        },
        connection = {
            FolderPasswordForm(password, confirmation, { password = it }, { confirmation = it },
                existing = state.configured, busy = busy)
        },
        settings = {
            SettingsPanelGroup(stringResource(R.string.security)) {
                SettingsPanelRow(Icons.Default.Lock, Setting.FOLDER_BACKUP_PASSWORD, subtitle = "",
                    enabled = !busy, onClick = { editing = true })
            }
            SettingsPanelGroup(stringResource(R.string.folder_backup_rules)) {
                SettingsPanelRow(Icons.Default.Schedule, Setting.FOLDER_BACKUP_AUTOMATIC,
                    checked = state.automatic, onCheckedChange = { model.save(null, "", it, state.afterChanges, state.keep) }, enabled = !busy)
                SettingsPanelRow(Icons.Default.Update, Setting.FOLDER_BACKUP_CHANGES,
                    checked = state.afterChanges, onCheckedChange = { model.save(null, "", state.automatic, it, state.keep) }, enabled = !busy)
                SettingsPanelRow(Icons.Default.Inventory2, Setting.FOLDER_BACKUP_KEEP,
                    subtitle = java.text.NumberFormat.getIntegerInstance().format(state.keep), enabled = !busy,
                    onClick = { changeKeep = true })
            }
        },
        backupRow = { index, backup ->
            val record = state.records[index]
            CloudBackupFileRow(backup = backup,
                sizeLabel = android.text.format.Formatter.formatShortFileSize(context, backup.size),
                index = index, count = backups.size,
                enabled = !busy && record.complete,
                warningLabel = if (!record.complete) stringResource(R.string.folder_backup_unverified) else null,
                onRestore = { restoreRecord = record },
            )
        },
    )
    restoreRecord?.let { record ->
        key(record.uri) {
            BackupRestoreDialogs(
                backup = record.asBackupFile(),
                readBackup = { password, overwrite, config ->
                    readFolderBackup(context, record, password, overwrite, config)
                },
                passwordRepository = passwordRepository, secureItemRepository = secureItemRepository,
                onRestoreSuccess = model::refresh,
                onDismiss = { restoreRecord = null }, onBusyChanged = { restoreBusy = it },
            )
        }
    }
    if (changeKeep) FolderRetentionDialog(state.keep, busy, state.error, onDismiss = { changeKeep = false }) { keep ->
        model.save(null, "", state.automatic, state.afterChanges, keep) { changeKeep = false }
    }
    if (help) FolderHelpDialog { help = false }
}
