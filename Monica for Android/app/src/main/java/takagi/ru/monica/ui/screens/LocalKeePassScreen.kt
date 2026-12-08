package takagi.ru.monica.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.data.KeePassDatabaseSourceType
import takagi.ru.monica.data.KeePassFormatVersion
import takagi.ru.monica.data.KeePassKdfAlgorithm
import takagi.ru.monica.data.KeePassStorageLocation
import takagi.ru.monica.data.KeePassSyncStatus
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.isRemoteSource
import takagi.ru.monica.data.toCreationOptions
import takagi.ru.monica.keepass.KeePassNativeResolvedRoute
import takagi.ru.monica.ui.components.LocalFilledEntryForm
import takagi.ru.monica.ui.components.OutlinedTextField
import takagi.ru.monica.utils.KeePassUriPermissionState
import takagi.ru.monica.viewmodel.LocalKeePassViewModel

private class KeePassOpenDocumentContract : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent {
        return super.createIntent(context, input).addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
    }
}

/**
 * 本地 KeePass 数据库管理页面
 * M3 Expressive Design
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LocalKeePassManagementScreen(
    viewModel: LocalKeePassViewModel,
    onNavigateBack: () -> Unit,
    onNavigateNativeEntry: (KeePassNativeResolvedRoute) -> Unit,
    isFormOpen: Boolean = false,
    launchedFromSheet: Boolean = false,
    sheetResetToken: Long = 0L,
    onCreateDatabase: (fromSheet: Boolean) -> Unit,
    onOpenDatabaseFile: (Uri) -> Unit,
) {
    val context = LocalContext.current
    val allDatabases by viewModel.allDatabases.collectAsState()
    val operationState by viewModel.operationState.collectAsState()
    val verificationStates by viewModel.verificationStates.collectAsState()
    val uriPermissionStates by viewModel.uriPermissionStates.collectAsState()
    val keyFileAccessStates by viewModel.keyFileAccessStates.collectAsState()
    val activeNativeManagerDatabaseId by viewModel.activeNativeManagerDatabaseId.collectAsState()
    val conflictState by viewModel.conflictResolution.state.collectAsStateWithLifecycle()

    val supportedDatabases = remember(allDatabases) {
        allDatabases.filter { it.isSupportedInManagementUi() }
    }
    var selectedSource by rememberSaveable { mutableStateOf<KeePassManagementSource?>(null) }
    val listState = rememberLazyListState()
    var createInCloud by remember { mutableStateOf(false) }
    var showAddSourceSheet by remember { mutableStateOf(false) }

    // 对话框状态
    var showWebDavAttachSheet by remember { mutableStateOf(false) }
    var showOneDriveAttachSheet by remember { mutableStateOf(false) }
    var selectedDatabase by remember { mutableStateOf<LocalKeePassDatabase?>(null) }
    var showDatabaseDetailSheet by remember { mutableStateOf(false) }
    var databasePendingDelete by remember { mutableStateOf<LocalKeePassDatabase?>(null) }
    var databaseToExport by remember { mutableStateOf<LocalKeePassDatabase?>(null) }
    var databaseToTransferExternal by remember { mutableStateOf<LocalKeePassDatabase?>(null) }
    var keyFileCopyDatabaseId by remember { mutableStateOf<Long?>(null) }
    var keyFileExportDatabase by remember { mutableStateOf<LocalKeePassDatabase?>(null) }
    var permissionRepairDatabaseId by remember { mutableStateOf<Long?>(null) }

    conflictState?.let { state ->
        KeePassConflictResolutionSheet(
            state = state,
            onDismiss = viewModel.conflictResolution::dismiss,
            onRefresh = viewModel.conflictResolution::refresh,
            onDecision = viewModel.conflictResolution::submit
        )
    }

    val nativeManagerDatabase = activeNativeManagerDatabaseId?.let { databaseId ->
        allDatabases.firstOrNull { database -> database.id == databaseId }
    }
    nativeManagerDatabase?.let { database ->
        KeePassNativeManagerScreen(
            database = database,
            viewModel = viewModel,
            onNavigateBack = { viewModel.closeNativeManager(database.id) },
            onNavigateSpecialized = onNavigateNativeEntry
        )
        return
    }

    // 文件选择器
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = KeePassOpenDocumentContract()
    ) { uri: Uri? ->
        uri?.let {
            onOpenDatabaseFile(it)
        }
    }

    val permissionRepairLauncher = rememberLauncherForActivityResult(
        contract = KeePassOpenDocumentContract()
    ) { uri: Uri? ->
        val databaseId = permissionRepairDatabaseId
        permissionRepairDatabaseId = null
        if (uri != null && databaseId != null) {
            viewModel.reauthorizeExternalDatabase(databaseId, uri)
        }
    }

    val keyFileCopyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val databaseId = keyFileCopyDatabaseId
        keyFileCopyDatabaseId = null
        if (uri != null && databaseId != null) {
            viewModel.keepKeyFileCopy(databaseId, uri)
        }
    }

    val keyFileExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        val database = keyFileExportDatabase
        keyFileExportDatabase = null
        if (uri != null && database != null) {
            viewModel.exportKeyFileCopy(database.id, uri)
        }
    }

    // 内部数据库导出文件创建选择器
    val exportToExternalLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-keepass")
    ) { uri: Uri? ->
        uri?.let { targetUri ->
            databaseToExport?.let { db ->
                viewModel.exportToExternal(db.id, targetUri)
            }
        }
        databaseToExport = null
    }

    // 外部转移文件创建选择器
    val transferToExternalLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-keepass")
    ) { uri: Uri? ->
        uri?.let { targetUri ->
            databaseToTransferExternal?.let { db ->
                viewModel.transferDatabase(db.id, KeePassStorageLocation.EXTERNAL, targetUri)
            }
        }
        databaseToTransferExternal = null
    }

    // 处理操作状态
    LaunchedEffect(operationState) {
        when (operationState) {
            is LocalKeePassViewModel.OperationState.Success -> {
                kotlinx.coroutines.delay(2000)
                viewModel.clearOperationState()
            }
            is LocalKeePassViewModel.OperationState.Error -> {
                kotlinx.coroutines.delay(3000)
                viewModel.clearOperationState()
            }
            else -> {}
        }
    }

    fun openDatabaseDetail(database: LocalKeePassDatabase) {
        selectedDatabase = database
        showDatabaseDetailSheet = true
        viewModel.verifyDatabaseCredentials(database.id, force = false)
        viewModel.refreshKeyFileAccessState(database.id)
    }

    LaunchedEffect(allDatabases.map { it.id }) {
        viewModel.pruneVerificationStates(allDatabases.map { it.id })
    }

    fun openSource(source: KeePassManagementSource, create: Boolean, fromSheet: Boolean = false) {
        createInCloud = create
        when (source) {
            KeePassManagementSource.LOCAL -> if (create) onCreateDatabase(fromSheet)
            else filePickerLauncher.launch(arrayOf("*/*"))
            KeePassManagementSource.WEBDAV -> showWebDavAttachSheet = true
            KeePassManagementSource.ONEDRIVE -> showOneDriveAttachSheet = true
        }
    }

    val sheetVisuallyOpen = showAddSourceSheet || (isFormOpen && launchedFromSheet)
    val sheetInteractive = !isFormOpen && showAddSourceSheet
    BackHandler(enabled = sheetInteractive) { showAddSourceSheet = false }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    var lastStatusState by remember { mutableStateOf<LocalKeePassViewModel.OperationState>(LocalKeePassViewModel.OperationState.Idle) }
    if (operationState != LocalKeePassViewModel.OperationState.Idle) {
        lastStatusState = operationState
    }
    val hasRemoteDatabases = remember(supportedDatabases) {
        supportedDatabases.any { it.isRemoteSource() }
    }
    val isAnyRemoteSyncing = remember(supportedDatabases) {
        supportedDatabases.any { it.isRemoteSource() && it.lastSyncStatus == KeePassSyncStatus.SYNCING }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = databaseManagementPageBackgroundColor(),
            floatingActionButton = {
                if (selectedSource == null) {
                    DatabaseManagementExpressiveFab(
                        icon = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.add),
                        onClick = { showAddSourceSheet = true },
                        modifier = Modifier.testTag("keepass_add_vault_fab"),
                    )
                }
            },
            topBar = {
                DatabaseManagementTopAppBar(
                    title = {
                        Text(
                            stringResource(R.string.local_keepass_section_title),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        DatabaseManagementTonalIconButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.go_back),
                            onClick = onNavigateBack,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    },
                    actions = {
                        if (hasRemoteDatabases) {
                            val colors = MaterialTheme.colorScheme
                            DatabaseManagementTonalIconButton(
                                icon = Icons.Rounded.Sync,
                                contentDescription = stringResource(R.string.sync_now),
                                busy = isAnyRemoteSyncing,
                                containerColor = if (isAnyRemoteSyncing) colors.primaryContainer else databaseManagementCardSurfaceColor(),
                                contentColor = if (isAnyRemoteSyncing) colors.onPrimaryContainer else colors.onSurface,
                                onClick = {
                                    supportedDatabases.filter {
                                        it.isRemoteSource() && it.lastSyncStatus != KeePassSyncStatus.SYNCING
                                    }.forEach { viewModel.syncRemoteDatabase(it.id) }
                                },
                                modifier = Modifier.padding(end = 6.dp),
                            )
                        }
                    },
                    scrollBehavior = scrollBehavior,
                )
            }
        ) { padding ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding)
            ) {
                DatabaseManagementAnimatedReveal(visible = operationState != LocalKeePassViewModel.OperationState.Idle) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        OperationStatusBar(lastStatusState)
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    KeePassExpressiveManagementDashboard(
                        allDatabases = supportedDatabases,
                        selectedSource = selectedSource,
                        onSelectSource = { selectedSource = it },
                        verificationStates = verificationStates,
                        uriPermissionStates = uriPermissionStates,
                        permissionResolver = viewModel::uriPermissionState,
                        onReorder = viewModel::reorderDatabaseDisplay,
                        onOpenNativeManager = { db ->
                            DatabaseManagerNavigation.open(
                                takagi.ru.monica.credentialexchange.ImportDestination(
                                    takagi.ru.monica.credentialexchange.ImportDestinationKind.KEEPASS,
                                    db.id
                                )
                            )
                        },
                        onOpenDatabaseDetail = ::openDatabaseDetail,
                        onSyncRemote = { viewModel.syncRemoteDatabase(it.id) },
                        onResolveConflict = { viewModel.conflictResolution.open(it.id, it.name) },
                        onRepairPermission = { db ->
                            permissionRepairDatabaseId = db.id
                            permissionRepairLauncher.launch(arrayOf("application/x-keepass", "application/octet-stream", "*/*"))
                        },
                        onSetDefault = { viewModel.setAsDefault(it.id) },
                        onRequestDelete = { databasePendingDelete = it },
                        onCreateForSource = { openSource(it, create = true, fromSheet = false) },
                        onOpenForSource = { openSource(it, create = false, fromSheet = false) },
                        onOpenAddSheet = { showAddSourceSheet = true },
                        listState = listState,
                    )
                }
            }
        }

        val colors = MaterialTheme.colorScheme
        val localCount = supportedDatabases.count { KeePassManagementSource.LOCAL.contains(it) }
        val webDavCount = supportedDatabases.count { KeePassManagementSource.WEBDAV.contains(it) }
        val oneDriveCount = supportedDatabases.count { KeePassManagementSource.ONEDRIVE.contains(it) }
        key(sheetResetToken) {
            DatabaseManagementSourceActionSheetOverlay(
                visible = sheetVisuallyOpen,
                interactive = sheetInteractive,
                title = stringResource(R.string.storage_location),
                sources = listOf(
                    DatabaseManagementSourceActionItem(
                        title = stringResource(R.string.mdbx_ui_local_databases),
                        subtitle = stringResource(R.string.mdbx_ui_database_count, localCount),
                        icon = Icons.Default.Storage,
                        iconContainerColor = colors.primaryContainer,
                        iconContentColor = colors.onPrimaryContainer,
                        onOpen = { openSource(KeePassManagementSource.LOCAL, create = false, fromSheet = false) },
                        onCreate = { openSource(KeePassManagementSource.LOCAL, create = true, fromSheet = true) },
                        testTagPrefix = "keepass_local",
                    ),
                    DatabaseManagementSourceActionItem(
                        title = "WebDAV",
                        subtitle = stringResource(R.string.mdbx_ui_database_count, webDavCount),
                        icon = Icons.Default.CloudSync,
                        iconContainerColor = colors.secondaryContainer,
                        iconContentColor = colors.onSecondaryContainer,
                        onOpen = { openSource(KeePassManagementSource.WEBDAV, create = false, fromSheet = false) },
                        onCreate = { openSource(KeePassManagementSource.WEBDAV, create = true, fromSheet = false) },
                        testTagPrefix = "keepass_webdav",
                    ),
                    DatabaseManagementSourceActionItem(
                        title = "OneDrive",
                        subtitle = stringResource(R.string.mdbx_ui_database_count, oneDriveCount),
                        icon = Icons.Default.Cloud,
                        iconContainerColor = colors.tertiaryContainer,
                        iconContentColor = colors.onTertiaryContainer,
                        onOpen = { openSource(KeePassManagementSource.ONEDRIVE, create = false, fromSheet = false) },
                        onCreate = { openSource(KeePassManagementSource.ONEDRIVE, create = true, fromSheet = false) },
                        testTagPrefix = "keepass_onedrive",
                    ),
                ),
                onDismiss = { showAddSourceSheet = false },
            )
        }
    }

    databasePendingDelete?.let { db ->
        val isRemote = db.isRemoteSource()
        AlertDialog(
            onDismissRequest = { databasePendingDelete = null },
            shape = RoundedCornerShape(28.dp),
            icon = {
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = MaterialShapes.SoftBurst.toShape(),
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            },
            title = { Text(stringResource(R.string.confirm_remove)) },
            text = {
                Text(
                    if (isRemote)
                        stringResource(R.string.confirm_remove_remote_description)
                    else if (db.storageLocation == KeePassStorageLocation.INTERNAL)
                        stringResource(R.string.confirm_remove_internal_description)
                    else
                        stringResource(R.string.confirm_remove_external_description)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteDatabase(db.id, deleteFile = false)
                        databasePendingDelete = null
                    },
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(stringResource(R.string.remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { databasePendingDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showWebDavAttachSheet) {
        AttachWebDavDatabaseBottomSheet(
            viewModel = viewModel,
            startWithCreate = createInCloud,
            onDismiss = { showWebDavAttachSheet = false },
        )
    }

    if (showOneDriveAttachSheet) {
        AttachOneDriveDatabaseBottomSheet(
            viewModel = viewModel,
            startWithCreate = createInCloud,
            onDismiss = { showOneDriveAttachSheet = false },
        )
    }

    // 数据库详情底部弹窗
    if (showDatabaseDetailSheet && selectedDatabase != null) {
        KeePassDatabaseDetailBottomSheet(
            database = allDatabases.firstOrNull { it.id == selectedDatabase!!.id } ?: selectedDatabase!!,
            verificationState = verificationStates[selectedDatabase!!.id] ?: LocalKeePassViewModel.VerificationState.Unknown,
            permissionState = uriPermissionStates[selectedDatabase!!.id]
                ?: viewModel.uriPermissionState(selectedDatabase!!),
            keyFileAccessState = keyFileAccessStates[selectedDatabase!!.id]
                ?: LocalKeePassViewModel.KeyFileAccessState.CHECKING,
            onDismiss = {
                showDatabaseDetailSheet = false
                selectedDatabase = null
            },
            onSetDefault = { viewModel.setAsDefault(it.id) },
            onDelete = { viewModel.deleteDatabase(it.id, deleteFile = false) },
            onTransferToInternal = { viewModel.transferDatabase(it.id, KeePassStorageLocation.INTERNAL) },
            onTransferToExternal = { db ->
                databaseToTransferExternal = db
                showDatabaseDetailSheet = false
                selectedDatabase = null
                transferToExternalLauncher.launch("${db.name}.kdbx")
            },
            onVerifyPassword = { db, password, keyFileUri ->
                viewModel.reverifyDatabasePassword(db.id, password, keyFileUri)
            },
            onSyncRemote = { db ->
                viewModel.syncRemoteDatabase(db.id)
            },
            onResolveConflict = { db -> viewModel.conflictResolution.open(db.id, db.name) },
            onExport = { db ->
                databaseToExport = db
                showDatabaseDetailSheet = false
                selectedDatabase = null
                val exportFileName = if (db.name.endsWith(".kdbx", ignoreCase = true)) {
                    db.name
                } else {
                    "${db.name}.kdbx"
                }
                exportToExternalLauncher.launch(exportFileName)
            },
            onRepairPermission = { db ->
                permissionRepairDatabaseId = db.id
                permissionRepairLauncher.launch(arrayOf("application/x-keepass", "application/octet-stream", "*/*"))
            },
            onKeepKeyFileCopy = { db ->
                keyFileCopyDatabaseId = db.id
                keyFileCopyLauncher.launch(arrayOf("*/*"))
            },
            onExportKeyFileCopy = { db ->
                keyFileExportDatabase = db
                keyFileExportLauncher.launch(db.keyFileName ?: "${db.name}.key")
            },
            onDeleteKeyFileCopy = { db -> viewModel.deleteKeyFileCopy(db.id) },
            onOpenNativeManager = { db ->
                showDatabaseDetailSheet = false
                selectedDatabase = null
                DatabaseManagerNavigation.open(
                    takagi.ru.monica.credentialexchange.ImportDestination(
                        takagi.ru.monica.credentialexchange.ImportDestinationKind.KEEPASS,
                        db.id
                    )
                )
            }
        )
    }
}

@Composable
internal fun remoteSyncStatusLabel(status: KeePassSyncStatus): String {
    return when (status) {
        KeePassSyncStatus.LOCAL_ONLY -> stringResource(R.string.keepass_remote_sync_status_local_only)
        KeePassSyncStatus.IN_SYNC -> stringResource(R.string.keepass_remote_sync_status_in_sync)
        KeePassSyncStatus.SYNCING -> stringResource(R.string.keepass_remote_sync_status_syncing)
        KeePassSyncStatus.PENDING_UPLOAD -> stringResource(R.string.keepass_remote_sync_status_pending_upload)
        KeePassSyncStatus.REMOTE_CHANGED -> stringResource(R.string.keepass_remote_sync_status_remote_changed)
        KeePassSyncStatus.CONFLICT -> stringResource(R.string.keepass_remote_sync_status_conflict)
        KeePassSyncStatus.FAILED -> stringResource(R.string.keepass_remote_sync_status_failed)
    }
}

@Composable
internal fun remoteSyncStatusColor(status: KeePassSyncStatus): Color {
    return when (status) {
        KeePassSyncStatus.IN_SYNC -> MaterialTheme.colorScheme.primary
        KeePassSyncStatus.SYNCING -> MaterialTheme.colorScheme.secondary
        KeePassSyncStatus.PENDING_UPLOAD -> MaterialTheme.colorScheme.tertiary
        KeePassSyncStatus.REMOTE_CHANGED,
        KeePassSyncStatus.CONFLICT,
        KeePassSyncStatus.FAILED -> MaterialTheme.colorScheme.error
        KeePassSyncStatus.LOCAL_ONLY -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

private fun LocalKeePassDatabase.shouldShowRemoteSyncError(): Boolean {
    return lastSyncError?.isNotBlank() == true &&
        lastSyncStatus in setOf(KeePassSyncStatus.CONFLICT, KeePassSyncStatus.FAILED)
}

/**
 * 操作状态栏
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OperationStatusBar(state: LocalKeePassViewModel.OperationState) {
    val backgroundColor = when (state) {
        is LocalKeePassViewModel.OperationState.Loading -> MaterialTheme.colorScheme.primaryContainer
        is LocalKeePassViewModel.OperationState.Success -> MaterialTheme.colorScheme.tertiaryContainer
        is LocalKeePassViewModel.OperationState.Error -> MaterialTheme.colorScheme.errorContainer
        else -> databaseManagementCardSurfaceColor()
    }

    val contentColor = when (state) {
        is LocalKeePassViewModel.OperationState.Loading -> MaterialTheme.colorScheme.onPrimaryContainer
        is LocalKeePassViewModel.OperationState.Success -> MaterialTheme.colorScheme.onTertiaryContainer
        is LocalKeePassViewModel.OperationState.Error -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    val icon = when (state) {
        is LocalKeePassViewModel.OperationState.Loading -> Icons.Default.Sync
        is LocalKeePassViewModel.OperationState.Success -> Icons.Default.CheckCircle
        is LocalKeePassViewModel.OperationState.Error -> Icons.Default.Error
        else -> Icons.Default.Info
    }

    val message = when (state) {
        is LocalKeePassViewModel.OperationState.Loading -> state.message
        is LocalKeePassViewModel.OperationState.Success -> state.message
        is LocalKeePassViewModel.OperationState.Error -> state.message
        else -> ""
    }

    Surface(
        color = backgroundColor,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state is LocalKeePassViewModel.OperationState.Loading) {
                DatabaseManagementExpressiveSpinner(
                    color = contentColor,
                    modifier = Modifier.size(22.dp),
                )
            } else {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = contentColor
                )
            }

            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = contentColor,
            )
        }
    }
}

/**
 * 创建数据库 BottomSheet
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttachWebDavDatabaseBottomSheet(
    viewModel: LocalKeePassViewModel,
    startWithCreate: Boolean,
    onDismiss: () -> Unit
) {
    KeepassWebDavBrowserBottomSheet(
        viewModel = viewModel,
        startWithCreate = startWithCreate,
        onDismiss = onDismiss
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttachOneDriveDatabaseBottomSheet(
    viewModel: LocalKeePassViewModel,
    startWithCreate: Boolean,
    onDismiss: () -> Unit
) {
    KeepassOneDriveBrowserBottomSheet(
        viewModel = viewModel,
        startWithCreate = startWithCreate,
        onDismiss = onDismiss
    )
}

/**
 * 存储位置选项
 */
@Composable
private fun StorageLocationOption(
    icon: ImageVector,
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    trailing: @Composable (() -> Unit)? = null
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (selected)
            MaterialTheme.colorScheme.primaryContainer
        else
            databaseManagementCardSurfaceColor(),
        contentColor = if (selected)
            MaterialTheme.colorScheme.onPrimaryContainer
        else
            MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = selected,
                onClick = onClick
            )

            Spacer(modifier = Modifier.width(8.dp))

            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = if (selected)
                    MaterialTheme.colorScheme.primary
                else
                    MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                )
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            trailing?.invoke()
        }
    }
}

/**
 * 数据库详情底部弹窗
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun KeePassDatabaseDetailBottomSheet(
    database: LocalKeePassDatabase,
    verificationState: LocalKeePassViewModel.VerificationState,
    permissionState: KeePassUriPermissionState,
    keyFileAccessState: LocalKeePassViewModel.KeyFileAccessState,
    onDismiss: () -> Unit,
    onSetDefault: (LocalKeePassDatabase) -> Unit,
    onDelete: (LocalKeePassDatabase) -> Unit,
    onTransferToInternal: (LocalKeePassDatabase) -> Unit,
    onTransferToExternal: (LocalKeePassDatabase) -> Unit,
    onVerifyPassword: (LocalKeePassDatabase, String, Uri?) -> Unit,
    onSyncRemote: (LocalKeePassDatabase) -> Unit,
    onResolveConflict: (LocalKeePassDatabase) -> Unit,
    onExport: (LocalKeePassDatabase) -> Unit,
    onRepairPermission: (LocalKeePassDatabase) -> Unit,
    onKeepKeyFileCopy: (LocalKeePassDatabase) -> Unit,
    onExportKeyFileCopy: (LocalKeePassDatabase) -> Unit,
    onDeleteKeyFileCopy: (LocalKeePassDatabase) -> Unit,
    onOpenNativeManager: (LocalKeePassDatabase) -> Unit,
) {
    val dateFormat = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()) }
    val creationOptions = database.toCreationOptions()
    val colors = MaterialTheme.colorScheme
    val isRemoteDatabase = database.sourceType == KeePassDatabaseSourceType.REMOTE_WEBDAV ||
        database.sourceType == KeePassDatabaseSourceType.REMOTE_ONEDRIVE ||
        database.sourceType == KeePassDatabaseSourceType.REMOTE_GOOGLE_DRIVE
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showDeleteKeyFileCopyConfirm by remember { mutableStateOf(false) }
    var showVerifyDialog by remember { mutableStateOf(false) }
    var verifyPassword by remember { mutableStateOf("") }
    var showVerifyPassword by remember { mutableStateOf(false) }
    var verifyKeyFileUri by remember { mutableStateOf<Uri?>(null) }
    var verifyKeyFileName by remember { mutableStateOf("") }
    val verifyKeyFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { selectedUri: Uri? ->
        selectedUri?.let {
            verifyKeyFileUri = it
            verifyKeyFileName = it.lastPathSegment?.substringAfterLast("/") ?: "keyfile"
        }
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()
    fun dismissSheet(afterDismiss: (() -> Unit)? = null) {
        coroutineScope.launch {
            if (sheetState.isVisible) {
                sheetState.hide()
            }
            onDismiss()
            afterDismiss?.invoke()
        }
    }

    ModalBottomSheet(
        onDismissRequest = { dismissSheet() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = databaseManagementPageBackgroundColor(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
                .testTag("keepass_database_detail"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Header & Verification Status unified card
            val verificationFailed = verificationState is LocalKeePassViewModel.VerificationState.Failed
            DatabaseManagementCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(
                    containerColor = databaseManagementTintedCardSurfaceColor(
                        warning = verificationFailed,
                        emphasized = database.isDefault,
                    ),
                ),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        DatabaseManagementIconBadge(
                            icon = Icons.Default.Key,
                            tint = if (verificationFailed) colors.onErrorContainer else colors.onPrimaryContainer,
                            containerColor = if (verificationFailed) colors.errorContainer else colors.primaryContainer.copy(alpha = 0.88f),
                            expressiveShape = if (verificationFailed) MaterialShapes.SoftBurst.toShape() else MaterialShapes.Cookie6Sided.toShape(),
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                database.name,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                keePassSourceLabel(database.sourceType),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        if (database.isDefault) {
                            Surface(
                                shape = CircleShape,
                                color = colors.primaryContainer,
                                modifier = Modifier.size(34.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.Star,
                                        contentDescription = stringResource(R.string.default_label),
                                        tint = colors.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = databaseManagementTintedInnerTileColor(
                            warning = verificationFailed,
                            emphasized = database.isDefault,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (verificationState is LocalKeePassViewModel.VerificationState.Verifying) {
                                    DatabaseManagementExpressiveSpinner(
                                        color = colors.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                } else {
                                    Icon(
                                        if (verificationFailed) Icons.Default.Warning else Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        tint = if (verificationFailed) colors.error else colors.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Text(
                                    keePassVerificationLabel(verificationState),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (verificationFailed) colors.error else colors.onSurface,
                                )
                            }
                            if (verificationState is LocalKeePassViewModel.VerificationState.Verified) {
                                Text(
                                    stringResource(R.string.local_keepass_decrypt_time_value, verificationState.decryptTimeMs),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            if (verificationState is LocalKeePassViewModel.VerificationState.Failed) {
                                Text(
                                    verificationState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.error,
                                )
                                FilledTonalButton(
                                    onClick = { showVerifyDialog = true },
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text(stringResource(R.string.local_keepass_repair_credentials), fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = { dismissSheet { onOpenNativeManager(database) } },
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .testTag("keepass_browse_database")
            ) {
                Icon(Icons.Default.AccountTree, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.keepass_native_open_manager), fontWeight = FontWeight.SemiBold)
            }

            if (isRemoteDatabase) {
                val hasConflict = database.lastSyncStatus == KeePassSyncStatus.CONFLICT
                DatabaseManagementActionGroup(
                    listOf(
                        DatabaseManagementAction(
                            icon = if (hasConflict) Icons.Default.Merge else Icons.Default.Sync,
                            title = stringResource(if (hasConflict) R.string.keepass_conflict_review else R.string.sync_now),
                            subtitle = listOfNotNull(
                                remoteSyncStatusLabel(database.lastSyncStatus),
                                database.lastSyncError?.takeIf { database.shouldShowRemoteSyncError() }
                            ).joinToString("\n"),
                            warning = hasConflict || database.lastSyncStatus == KeePassSyncStatus.FAILED,
                            enabled = database.lastSyncStatus != KeePassSyncStatus.SYNCING,
                            busy = database.lastSyncStatus == KeePassSyncStatus.SYNCING,
                            onClick = { dismissSheet { if (hasConflict) onResolveConflict(database) else onSyncRemote(database) } }
                        )
                    )
                )
            }

            val permissionLabel = stringResource(
                when (permissionState) {
                    KeePassUriPermissionState.READ_WRITE -> R.string.keepass_permission_read_write
                    KeePassUriPermissionState.READ_ONLY -> R.string.keepass_permission_read_only
                    KeePassUriPermissionState.MISSING -> R.string.keepass_permission_missing
                }
            )
            if (!isRemoteDatabase && database.storageLocation == KeePassStorageLocation.EXTERNAL && permissionState != KeePassUriPermissionState.READ_WRITE) {
                DatabaseManagementActionGroup(
                    listOf(
                        DatabaseManagementAction(
                            icon = Icons.Default.Lock,
                            title = stringResource(R.string.keepass_file_permission_title),
                            onClick = { onRepairPermission(database) },
                            subtitle = permissionLabel + "\n" + stringResource(R.string.keepass_file_permission_repair_hint),
                            warning = true,
                        )
                    )
                )
            }

            val hasInternalKeyFile = !database.keyFileInternalPath.isNullOrBlank()
            if (!database.keyFileUri.isNullOrBlank() || hasInternalKeyFile) {
                val keyUnavailable = keyFileAccessState == LocalKeePassViewModel.KeyFileAccessState.UNAVAILABLE
                val keyStatus = stringResource(
                    when (keyFileAccessState) {
                        LocalKeePassViewModel.KeyFileAccessState.CHECKING -> R.string.local_keepass_key_file_access_checking
                        LocalKeePassViewModel.KeyFileAccessState.AVAILABLE -> R.string.local_keepass_key_file_access_available
                        LocalKeePassViewModel.KeyFileAccessState.UNAVAILABLE -> R.string.local_keepass_key_file_access_unavailable
                    }
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DatabaseManagementSectionHeader(title = stringResource(R.string.local_keepass_key_file_access_title))
                    Text(
                        listOfNotNull(
                            database.keyFileName?.takeIf(String::isNotBlank),
                            keyStatus,
                            stringResource(
                                if (hasInternalKeyFile) R.string.local_keepass_key_file_private_copy
                                else R.string.local_keepass_key_file_external_source
                            )
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (keyUnavailable) colors.error else colors.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    if (keyUnavailable) {
                        Text(
                            stringResource(R.string.local_keepass_key_file_repair_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.error,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                    DatabaseManagementActionGroup(buildList {
                        if (!hasInternalKeyFile && !database.keyFileUri.isNullOrBlank()) add(
                            DatabaseManagementAction(
                                Icons.Default.ContentCopy,
                                stringResource(R.string.local_keepass_keep_key_file_copy_action),
                                { onKeepKeyFileCopy(database) }
                            )
                        )
                        if (hasInternalKeyFile) {
                            add(
                                DatabaseManagementAction(
                                    Icons.Default.FileDownload,
                                    stringResource(R.string.local_keepass_export_key_file_copy),
                                    { onExportKeyFileCopy(database) }
                                )
                            )
                            add(
                                DatabaseManagementAction(
                                    Icons.Default.Delete,
                                    stringResource(R.string.local_keepass_delete_key_file_copy),
                                    { showDeleteKeyFileCopyConfirm = true },
                                    warning = true
                                )
                            )
                        }
                    })
                }
            }

            DatabaseManagementActionGroup(
                title = stringResource(R.string.settings_data_management),
                actions = buildList {
                    if (!database.isDefault) add(
                        DatabaseManagementAction(
                            Icons.Default.Star,
                            stringResource(R.string.set_as_default),
                            { dismissSheet { onSetDefault(database) } }
                        )
                    )
                    if (!isRemoteDatabase && database.storageLocation == KeePassStorageLocation.INTERNAL) {
                        add(
                            DatabaseManagementAction(
                                Icons.Default.Upload,
                                stringResource(R.string.export_to_external),
                                { dismissSheet { onExport(database) } }
                            )
                        )
                        add(
                            DatabaseManagementAction(
                                Icons.Default.DriveFileMove,
                                stringResource(R.string.transfer_to_external),
                                { dismissSheet { onTransferToExternal(database) } }
                            )
                        )
                    }
                    if (!isRemoteDatabase && database.storageLocation == KeePassStorageLocation.EXTERNAL) {
                        add(
                            DatabaseManagementAction(
                                Icons.Default.MoveToInbox,
                                stringResource(R.string.transfer_to_internal),
                                { dismissSheet { onTransferToInternal(database) } }
                            )
                        )
                    }
                }
            )

            DatabaseManagementExpandableSection(
                title = stringResource(R.string.advanced_options),
                subtitle = "${creationOptions.cipherAlgorithm.toReadableLabel()} · ${creationOptions.kdfAlgorithm.toReadableLabel()}",
                icon = Icons.Default.Tune,
            ) {
                InfoRow(stringResource(R.string.created_at), dateFormat.format(Date(database.createdAt)))
                InfoRow(stringResource(R.string.last_accessed), dateFormat.format(Date(database.lastAccessedAt)))
                if (isRemoteDatabase) InfoRow(stringResource(R.string.keepass_remote_path), database.filePath)
                if (!isRemoteDatabase && database.storageLocation == KeePassStorageLocation.EXTERNAL) {
                    InfoRow(stringResource(R.string.keepass_file_permission_title), permissionLabel)
                }
                InfoRow(
                    stringResource(R.string.local_keepass_kdbx_version),
                    stringResource(
                        when (creationOptions.formatVersion) {
                            KeePassFormatVersion.KDBX3 -> R.string.local_keepass_kdbx3
                            KeePassFormatVersion.KDBX4 -> R.string.local_keepass_kdbx4
                        }
                    )
                )
                InfoRow(stringResource(R.string.local_keepass_cipher_algorithm), creationOptions.cipherAlgorithm.toReadableLabel())
                InfoRow(stringResource(R.string.local_keepass_kdf_algorithm), creationOptions.kdfAlgorithm.toReadableLabel())
                InfoRow(stringResource(R.string.local_keepass_transform_rounds), creationOptions.transformRounds.toString())
                if (creationOptions.kdfAlgorithm != KeePassKdfAlgorithm.AES_KDF) {
                    InfoRow(
                        stringResource(R.string.local_keepass_kdf_memory_mb),
                        stringResource(R.string.local_keepass_kdf_memory_mb_value, creationOptions.memoryBytes / 1024L / 1024L)
                    )
                    InfoRow(stringResource(R.string.local_keepass_kdf_parallelism), creationOptions.parallelism.toString())
                }
                database.description?.let { InfoRow(stringResource(R.string.description), it) }
            }

            DatabaseManagementActionGroup(buildList {
                if (verificationState !is LocalKeePassViewModel.VerificationState.Failed) add(
                    DatabaseManagementAction(
                        Icons.Default.VerifiedUser,
                        stringResource(R.string.local_keepass_repair_credentials),
                        { showVerifyDialog = true }
                    )
                )
                add(
                    DatabaseManagementAction(
                        Icons.Default.Delete,
                        stringResource(R.string.remove_database),
                        { showDeleteConfirm = true },
                        warning = true,
                        showChevron = false,
                    )
                )
            })
        }
    }

    // 删除确认对话框
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            shape = RoundedCornerShape(28.dp),
            icon = {
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = MaterialShapes.SoftBurst.toShape(),
                    color = colors.errorContainer,
                    contentColor = colors.onErrorContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(24.dp))
                    }
                }
            },
            title = { Text(stringResource(R.string.confirm_remove)) },
            text = {
                Text(
                    if (isRemoteDatabase)
                        stringResource(R.string.confirm_remove_remote_description)
                    else if (database.storageLocation == KeePassStorageLocation.INTERNAL)
                        stringResource(R.string.confirm_remove_internal_description)
                    else
                        stringResource(R.string.confirm_remove_external_description)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        dismissSheet {
                            onDelete(database)
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.error,
                        contentColor = colors.onError,
                    )
                ) {
                    Text(stringResource(R.string.remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showDeleteKeyFileCopyConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteKeyFileCopyConfirm = false },
            shape = RoundedCornerShape(28.dp),
            icon = {
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = MaterialShapes.SoftBurst.toShape(),
                    color = colors.errorContainer,
                    contentColor = colors.onErrorContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(24.dp))
                    }
                }
            },
            title = { Text(stringResource(R.string.local_keepass_delete_key_file_copy)) },
            text = { Text(stringResource(R.string.local_keepass_delete_key_file_copy_confirm)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteKeyFileCopyConfirm = false
                        onDeleteKeyFileCopy(database)
                    },
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.error,
                        contentColor = colors.onError,
                    ),
                ) {
                    Text(stringResource(R.string.remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteKeyFileCopyConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showVerifyDialog) {
        AlertDialog(
            onDismissRequest = { showVerifyDialog = false },
            shape = RoundedCornerShape(28.dp),
            icon = {
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = MaterialShapes.Cookie6Sided.toShape(),
                    color = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(24.dp))
                    }
                }
            },
            title = { Text(stringResource(R.string.local_keepass_reverify_dialog_title)) },
            text = {
                CompositionLocalProvider(LocalFilledEntryForm provides true) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.local_keepass_reverify_dialog_desc))
                        if (!database.keyFileUri.isNullOrBlank()) {
                            Text(
                                text = stringResource(R.string.local_keepass_key_file_repair_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.error
                            )
                        }
                        OutlinedTextField(
                            shape = DatabaseManagementFieldShape,
                            value = verifyPassword,
                            onValueChange = { verifyPassword = it },
                            label = { Text(stringResource(R.string.database_password)) },
                            singleLine = true,
                            visualTransformation = if (showVerifyPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = keepassCredentialKeyboardOptions(),
                            trailingIcon = {
                                IconButton(onClick = { showVerifyPassword = !showVerifyPassword }) {
                                    Icon(
                                        if (showVerifyPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = null
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            shape = DatabaseManagementFieldShape,
                            value = verifyKeyFileName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.local_keepass_key_file_optional)) },
                            placeholder = { Text(stringResource(R.string.local_keepass_key_file_tap_to_select)) },
                            trailingIcon = {
                                IconButton(onClick = { verifyKeyFilePickerLauncher.launch(arrayOf("*/*")) }) {
                                    Icon(
                                        Icons.Default.FolderOpen,
                                        contentDescription = stringResource(R.string.local_keepass_select_key_file)
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { verifyKeyFilePickerLauncher.launch(arrayOf("*/*")) }
                        )
                        Text(
                            if (verifyKeyFileUri == null) {
                                stringResource(R.string.local_keepass_no_key_file_selected)
                            } else {
                                stringResource(R.string.local_keepass_key_file_selected)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onVerifyPassword(database, verifyPassword, verifyKeyFileUri)
                        showVerifyDialog = false
                        verifyPassword = ""
                        verifyKeyFileUri = null
                        verifyKeyFileName = ""
                    },
                    shapes = ButtonDefaults.shapes(),
                    enabled = verifyPassword.isNotBlank() || verifyKeyFileUri != null
                ) {
                    Text(stringResource(R.string.confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showVerifyDialog = false
                    verifyPassword = ""
                    verifyKeyFileUri = null
                    verifyKeyFileName = ""
                }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

/**
 * 信息行
 */
@Composable
private fun InfoRow(label: String, value: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
