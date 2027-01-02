package takagi.ru.monica.ui.screens

import takagi.ru.monica.ui.haptic.hapticSwitchToggleable

import takagi.ru.monica.ui.haptic.MonicaSwitch as Switch

import takagi.ru.monica.ui.components.SecondaryPasswordVerificationDialog
import androidx.compose.ui.semantics.Role
import takagi.ru.monica.workers.MdbxAutoSyncPreferences
import takagi.ru.monica.workers.MdbxAutoSyncWorker

import androidx.compose.foundation.text.selection.SelectionContainer

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.CancellationException
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.LocalFilledEntryForm
import takagi.ru.monica.ui.components.OutlinedTextField
import takagi.ru.monica.ui.haptic.rememberHapticFeedback
import takagi.ru.monica.utils.StringResolver
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.MdbxCapability
import takagi.ru.monica.data.MdbxEngineType
import takagi.ru.monica.data.isUsable
import takagi.ru.monica.data.isUnsupportedGlitter
import takagi.ru.monica.data.MdbxSourceType
import takagi.ru.monica.data.MdbxTigaMode
import takagi.ru.monica.data.MdbxSyncStatus
import takagi.ru.monica.data.isRemoteSource
import takagi.ru.monica.data.supports
import takagi.ru.monica.repository.MdbxConflictResolution
import takagi.ru.monica.repository.MdbxConflictSummary
import takagi.ru.monica.repository.MdbxCommitDiff
import takagi.ru.monica.repository.MdbxDeltaSummary
import takagi.ru.monica.repository.MdbxHealthRepairChoice
import takagi.ru.monica.repository.MdbxMigrationBlockerKind
import takagi.ru.monica.repository.MdbxMigrationWarningKind
import takagi.ru.monica.repository.MdbxSnapshotSummary
import takagi.ru.monica.repository.MdbxStructureNode
import takagi.ru.monica.repository.MdbxStructureNodeStatus
import takagi.ru.monica.repository.MdbxStructureNodeType
import takagi.ru.monica.repository.MdbxStructurePreview
import takagi.ru.monica.repository.MdbxVaultDiagnostics
import takagi.ru.monica.ui.components.MonicaExpandableContent
import takagi.ru.monica.ui.components.MonicaExpansionChevron
import takagi.ru.monica.ui.components.MonicaTileGrid
import takagi.ru.monica.utils.ClipboardUtils
import takagi.ru.monica.utils.BiometricHelper
import takagi.ru.monica.viewmodel.MdbxViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MdbxManagerInitialPage {
    HOME,
    DETAIL,
    COMMIT_HISTORY
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun MdbxManagerScreen(
    viewModel: MdbxViewModel,
    initialDatabaseId: Long? = null,
    initialPage: MdbxManagerInitialPage = MdbxManagerInitialPage.HOME,
    onNavigateBack: () -> Unit,
    onNavigateToLocalCreate: () -> Unit,
    onNavigateToLocalOpen: () -> Unit,
    onNavigateToWebDavCreate: () -> Unit,
    onNavigateToWebDavOpen: () -> Unit,
    onNavigateToOneDriveCreate: () -> Unit,
    onNavigateToOneDriveOpen: () -> Unit,
    onNavigateToGoogleDriveOpen: () -> Unit = {},
    onNavigateToGoogleDriveCreate: () -> Unit = {},
) {
    val strings = rememberScreenStrings()
    val context = LocalContext.current
    val databases by viewModel.allDatabases.collectAsState()
    val databasesLoaded by viewModel.allDatabasesLoaded.collectAsState()
    val operationState by viewModel.operationState.collectAsState()
    val migrationState by viewModel.migrationState.collectAsState()
    val conflictCounts by viewModel.conflictCounts.collectAsState()
    val vaultDiagnostics by viewModel.vaultDiagnostics.collectAsState()
    val pendingImports by viewModel.pendingImports.collectAsState()
    val conflictDialogState by viewModel.conflictDialogState.collectAsState()
    val deltaDialogState by viewModel.deltaDialogState.collectAsState()
    val healthRepairState by viewModel.healthRepairState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val hubListState = rememberLazyListState()
    var selectedSourceFilter by rememberSaveable { mutableStateOf<MdbxManagerSource?>(null) }
    var showAddSourceSheet by remember { mutableStateOf(false) }
    // Keep each source's scroll position when visiting a database or returning from a form.
    val localGridState = rememberLazyGridState()
    val webDavGridState = rememberLazyGridState()
    val oneDriveGridState = rememberLazyGridState()
    val googleDriveGridState = rememberLazyGridState()
    var showDeleteDialog by remember { mutableStateOf<LocalMdbxDatabase?>(null) }
    var showHealthRepairDeleteVerification by rememberSaveable { mutableStateOf(false) }

    val healthRepairBiometricHelper = remember(context) { BiometricHelper(context) }
    var page by rememberSaveable(
        initialDatabaseId,
        initialPage,
        stateSaver = MdbxManagerPageSaver
    ) {
        mutableStateOf(initialMdbxManagerPage(initialDatabaseId, initialPage))
    }
    val openedFromCommitHistoryShortcut =
        initialDatabaseId != null && initialPage == MdbxManagerInitialPage.COMMIT_HISTORY
    val snapshotPage = page as? MdbxManagerPage.SnapshotStructure
    var snapshotCompareMode by rememberSaveable(snapshotPage?.databaseId, snapshotPage?.snapshotId) {
        mutableStateOf(false)
    }
    val localDatabases = remember(databases) {
        databases.filter {
            it.sourceTypeEnum == MdbxSourceType.LOCAL_INTERNAL ||
                it.sourceTypeEnum == MdbxSourceType.LOCAL_EXTERNAL
        }
    }
    val webDavDatabases = remember(databases) {
        databases.filter { it.sourceTypeEnum == MdbxSourceType.REMOTE_WEBDAV }
    }
    val googleDriveDatabases = remember(databases) { databases.filter { it.sourceTypeEnum == MdbxSourceType.REMOTE_GOOGLE_DRIVE } }
    val oneDriveDatabases = remember(databases) {
        databases.filter { it.sourceTypeEnum == MdbxSourceType.REMOTE_ONEDRIVE }
    }
    val selectedDatabase = (page as? MdbxManagerPage.DatabasePage)?.databaseId?.let { databaseId ->
        databases.firstOrNull { it.id == databaseId }
    }

    LaunchedEffect(Unit) {
        viewModel.pruneMissingLocalVaults()
    }
    LaunchedEffect(databasesLoaded, databases, page) {
        val databasePage = page as? MdbxManagerPage.DatabasePage ?: return@LaunchedEffect
        if (!databasesLoaded || selectedDatabase != null) return@LaunchedEffect
        // The loaded flag can reach Compose before the first list. Confirm removal
        // before abandoning a history shortcut on that transient empty frame.
        val registered = viewModel.findRegisteredDatabase(databasePage.databaseId)
        if (registered == null) {
            if (page == databasePage) page = MdbxManagerPage.Hub
        }
    }
    LaunchedEffect(selectedDatabase?.id) {
        selectedDatabase?.takeIf { it.isUsable }?.let { database ->
            viewModel.activateMdbxDatabase(database.id)
        }
    }
    LaunchedEffect(healthRepairState) {
        if (healthRepairState !is MdbxViewModel.MdbxHealthRepairState.Reviewing) {
            showHealthRepairDeleteVerification = false

        }
    }
    LaunchedEffect(page, selectedDatabase?.id, deltaDialogState) {
        if (selectedDatabase?.isUsable == false) {
            val current = page as? MdbxManagerPage.DatabasePage
            if (current != null && current !is MdbxManagerPage.Detail) {
                page = MdbxManagerPage.Detail(current.databaseId, current.source)
            }
            return@LaunchedEffect
        }
        when (val currentPage = page) {
            is MdbxManagerPage.Conflict -> viewModel.dismissDeltaDialog()
            is MdbxManagerPage.Snapshots -> {
                viewModel.dismissConflictDialog()
                val currentDeltaState = deltaDialogState as? MdbxViewModel.MdbxDeltaDialogState.Visible
                val database = selectedDatabase
                if (
                    database != null &&
                    database.id == currentPage.databaseId &&
                    currentDeltaState?.databaseId != currentPage.databaseId
                ) {
                    viewModel.showDeltaHistory(database)
                }
            }
            is MdbxManagerPage.SnapshotStructure -> viewModel.dismissConflictDialog()
            is MdbxManagerPage.CommitHistory -> {
                viewModel.dismissConflictDialog()
                val currentDeltaState = deltaDialogState as? MdbxViewModel.MdbxDeltaDialogState.Visible
                val database = selectedDatabase
                if (
                    database != null &&
                    database.id == currentPage.databaseId &&
                    currentDeltaState?.databaseId != currentPage.databaseId
                ) {
                    viewModel.showDeltaHistory(database)
                }
            }
            is MdbxManagerPage.Health,
            is MdbxManagerPage.Attachments,
            is MdbxManagerPage.Maintenance -> {
                viewModel.dismissConflictDialog()
                viewModel.dismissDeltaDialog()
                viewModel.dismissAdvancedTools()
            }
            else -> Unit
        }
    }
    val deltaState = deltaDialogState as? MdbxViewModel.MdbxDeltaDialogState.Visible
    val snapshotTopBarState = deltaState?.takeIf { it.databaseId == snapshotPage?.databaseId }
    val snapshotTopBarPreview = snapshotTopBarState?.let { topBarState ->
        topBarState.structurePreview
            ?.takeIf { topBarState.selectedStructureSnapshotId == snapshotPage?.snapshotId }
    }
    val snapshotTopBarName = snapshotPage?.let { current ->
        snapshotTopBarPreview?.snapshotName
            ?: snapshotTopBarState?.snapshots?.firstOrNull { it.snapshotId == current.snapshotId }?.name
            ?: shortId(current.snapshotId)
    }
    val snapshotTopBarMeta = snapshotPage?.let {
        snapshotTopBarPreview?.let { preview ->
            strings.get(R.string.mdbx_ui_structure_comparison_counts, preview.currentItemCount, preview.snapshotItemCount)
        } ?: strings.get(R.string.mdbx_ui_structure_loading)
    }

    val goBack: () -> Unit = {
        page = when (val current = page) {
            MdbxManagerPage.Hub -> {
                onNavigateBack()
                MdbxManagerPage.Hub
            }
            is MdbxManagerPage.Source -> MdbxManagerPage.Hub
            is MdbxManagerPage.Detail -> MdbxManagerPage.Hub
            is MdbxManagerPage.Conflict -> {
                viewModel.dismissConflictDialog()
                MdbxManagerPage.Detail(current.databaseId, current.source)
            }
            is MdbxManagerPage.Snapshots -> {
                val deltaState = deltaDialogState as? MdbxViewModel.MdbxDeltaDialogState.Visible
                if (deltaState?.selectedDiffCommitId != null) {
                    viewModel.closeCommitDiff()
                    current
                } else {
                    viewModel.dismissDeltaDialog()
                    MdbxManagerPage.Detail(current.databaseId, current.source)
                }
            }
            is MdbxManagerPage.SnapshotStructure -> {
                viewModel.closeSnapshotStructure()
                MdbxManagerPage.Snapshots(current.databaseId, current.source)
            }
            is MdbxManagerPage.CommitHistory -> {
                val deltaState = deltaDialogState as? MdbxViewModel.MdbxDeltaDialogState.Visible
                if (deltaState?.selectedDiffCommitId != null) {
                    viewModel.closeCommitDiff()
                    current
                } else if (openedFromCommitHistoryShortcut) {
                    // NavHost still draws this destination throughout the pop transition.
                    onNavigateBack()
                    current
                } else {
                    viewModel.dismissDeltaDialog()
                    MdbxManagerPage.Detail(current.databaseId, current.source)
                }
            }
            is MdbxManagerPage.Native -> MdbxManagerPage.Detail(current.databaseId, current.source)
            is MdbxManagerPage.Health -> MdbxManagerPage.Detail(current.databaseId, current.source)
            is MdbxManagerPage.Attachments -> MdbxManagerPage.Detail(current.databaseId, current.source)
            is MdbxManagerPage.Maintenance -> MdbxManagerPage.Detail(current.databaseId, current.source)
        }
    }
    val exitsHistoryRoute = openedFromCommitHistoryShortcut && page is MdbxManagerPage.CommitHistory &&
        deltaState?.selectedDiffCommitId == null
    // Let NavHost own the system back gesture when no inner page needs popping.
    BackHandler(enabled = !exitsHistoryRoute, onBack = goBack)
    if (openedFromCommitHistoryShortcut) {
        DisposableEffect(viewModel, initialDatabaseId) {
            onDispose {
                val history = viewModel.deltaDialogState.value as? MdbxViewModel.MdbxDeltaDialogState.Visible
                if (history?.databaseId == initialDatabaseId) viewModel.dismissDeltaDialog()
            }
        }
    }

    LaunchedEffect(operationState) {
        when (val state = operationState) {
            is MdbxViewModel.OperationState.Success -> {
                snackbarHostState.showSnackbar(
                    message = state.message,
                    duration = SnackbarDuration.Short
                )
                viewModel.clearOperationState()
            }
            is MdbxViewModel.OperationState.Error -> {
                snackbarHostState.showSnackbar(
                    message = state.message,
                    duration = SnackbarDuration.Short
                )
                viewModel.clearOperationState()
            }
            else -> Unit
        }
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val motionEnabled = databaseManagementMotionEnabled()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val isHubPage = page == MdbxManagerPage.Hub
    val hasRemoteSyncVault = remember(databases) {
        databases.any { it.isUsable && it.supports(MdbxCapability.REMOTE_SYNC) }
    }
    val isAnyVaultSyncing = remember(databases) {
        databases.any { it.lastSyncStatus == MdbxSyncStatus.SYNCING.name }
    }

    Scaffold(
        modifier = if (page !is MdbxManagerPage.Native) {
            Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
        } else {
            Modifier
        },
        containerColor = databaseManagementPageBackgroundColor(),
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState)
        },
        floatingActionButton = {
            if (isHubPage && selectedSourceFilter == null) {
                DatabaseManagementExpressiveFab(
                    icon = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.add),
                    onClick = { showAddSourceSheet = true },
                    modifier = Modifier.testTag("mdbx_add_vault_fab"),
                )
            }
        },
        topBar = {
            if (page !is MdbxManagerPage.Native) MdbxTopAppBar(
                title = {
                    if (snapshotPage != null && snapshotTopBarName != null) {
                        Column {
                            Text(
                                snapshotTopBarName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                snapshotTopBarMeta.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Text(
                            page.title(strings),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    DatabaseManagementTonalIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        onClick = goBack,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                },
                actions = {
                    if (isHubPage && hasRemoteSyncVault) {
                        val colors = MaterialTheme.colorScheme
                        DatabaseManagementTonalIconButton(
                            icon = Icons.Rounded.Sync,
                            contentDescription = stringResource(R.string.mdbx_sync_status_label),
                            busy = isAnyVaultSyncing,
                            containerColor = if (isAnyVaultSyncing) colors.primaryContainer else databaseManagementCardSurfaceColor(),
                            contentColor = if (isAnyVaultSyncing) colors.onPrimaryContainer else colors.onSurface,
                            onClick = {
                                databases.filter { it.isUsable && it.supports(MdbxCapability.REMOTE_SYNC) }
                                    .forEach { viewModel.syncVault(it.id) }
                            },
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    } else if (snapshotPage != null) {
                        DatabaseManagementTonalIconButton(
                            icon = if (snapshotCompareMode) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                            contentDescription = stringResource(
                                if (snapshotCompareMode) R.string.mdbx_ui_exit_comparison else R.string.mdbx_ui_compare_versions
                            ),
                            onClick = { snapshotCompareMode = !snapshotCompareMode },
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
        ) {
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    if (!motionEnabled) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        val forward = targetState.depth() > initialState.depth()
                        val dir = if (isRtl) -1 else 1
                        val slideDistance = 56 * dir
                        if (forward) {
                            (slideInHorizontally(tween(260)) { slideDistance } + fadeIn(tween(240)))
                                .togetherWith(slideOutHorizontally(tween(260)) { -slideDistance } + fadeOut(tween(180)))
                        } else {
                            (slideInHorizontally(tween(260)) { -slideDistance } + fadeIn(tween(240)))
                                .togetherWith(slideOutHorizontally(tween(260)) { slideDistance } + fadeOut(tween(180)))
                        }
                    }
                },
                contentKey = { it::class },
                label = "mdbxManagerPageTransition",
            ) { current ->
            // AnimatedContent retains the outgoing page until its exit finishes.
            // Resolve its database from that page, not from the new navigation target.
            val displayedDatabase = (current as? MdbxManagerPage.DatabasePage)?.databaseId?.let { id ->
                databases.firstOrNull { it.id == id }
            }
            when (current) {
                MdbxManagerPage.Hub -> {
                    MdbxExpressiveManagementDashboard(
                        allDatabases = databases,
                        localDatabases = localDatabases,
                        webDavDatabases = webDavDatabases,
                        oneDriveDatabases = oneDriveDatabases,
                        selectedSource = selectedSourceFilter,
                        onSelectSource = { selectedSourceFilter = it },
                        listState = hubListState,
                        conflictCounts = conflictCounts,
                        diagnostics = vaultDiagnostics,
                        onReorder = viewModel::reorderDatabaseDisplay,
                        onSync = { viewModel.syncVault(it.id) },
                        onSetDefault = { viewModel.setAsDefault(it.id) },
                        onDelete = { showDeleteDialog = it },
                        onMigrate = { viewModel.prepareMdbx2Migration(it.id) },
                        onOpenDetails = { db ->
                            viewModel.activateMdbxDatabase(db.id)
                            page = MdbxManagerPage.Detail(db.id, selectedSourceFilter)
                        },
                        onOpenConflicts = { db ->
                            viewModel.activateMdbxDatabase(db.id)
                            viewModel.showConflicts(db)
                            page = MdbxManagerPage.Conflict(db.id, selectedSourceFilter)
                        },
                        onOpenHealth = { db ->
                            viewModel.activateMdbxDatabase(db.id)
                            viewModel.refreshVaultDiagnostics(listOf(db))
                            page = MdbxManagerPage.Health(db.id, selectedSourceFilter)
                        },
                        onOpenSnapshots = { db ->
                            viewModel.activateMdbxDatabase(db.id)
                            viewModel.showDeltaHistory(db)
                            page = MdbxManagerPage.Snapshots(db.id, selectedSourceFilter)
                        },
                        onOpenCommitHistory = { db ->
                            viewModel.activateMdbxDatabase(db.id)
                            viewModel.showDeltaHistory(db)
                            page = MdbxManagerPage.CommitHistory(db.id, selectedSourceFilter)
                        },
                        onOpenNative = { db ->
                            DatabaseManagerNavigation.open(
                                takagi.ru.monica.credentialexchange.ImportDestination(
                                    takagi.ru.monica.credentialexchange.ImportDestinationKind.MDBX,
                                    db.id
                                )
                            )
                        },
                        onCreateForSource = { source ->
                            when (source) {
                                MdbxManagerSource.LOCAL -> onNavigateToLocalCreate()
                                MdbxManagerSource.WEBDAV -> onNavigateToWebDavCreate()
                                MdbxManagerSource.ONEDRIVE -> onNavigateToOneDriveCreate()
                                MdbxManagerSource.GOOGLE_DRIVE -> onNavigateToGoogleDriveCreate()
                            }
                        },
                        onOpenForSource = { source ->
                            when (source) {
                                MdbxManagerSource.LOCAL -> onNavigateToLocalOpen()
                                MdbxManagerSource.WEBDAV -> onNavigateToWebDavOpen()
                                MdbxManagerSource.ONEDRIVE -> onNavigateToOneDriveOpen()
                                MdbxManagerSource.GOOGLE_DRIVE -> onNavigateToGoogleDriveOpen()
                            }
                        },
                        onOpenAddSheet = { showAddSourceSheet = true },
                    )
                }
                is MdbxManagerPage.Source -> {
                    val sourceDatabases = when (current.source) {
                        MdbxManagerSource.LOCAL -> localDatabases
                        MdbxManagerSource.WEBDAV -> webDavDatabases
                        MdbxManagerSource.ONEDRIVE -> oneDriveDatabases
                        MdbxManagerSource.GOOGLE_DRIVE -> googleDriveDatabases
                    }
                    MdbxSourceManagementPage(
                        source = current.source,
                        databases = sourceDatabases,
                        conflictCounts = conflictCounts,
                        diagnostics = vaultDiagnostics,
                        onReorder = viewModel::reorderDatabaseDisplay,
                        gridState = when (current.source) {
                            MdbxManagerSource.LOCAL -> localGridState
                            MdbxManagerSource.WEBDAV -> webDavGridState
                            MdbxManagerSource.ONEDRIVE -> oneDriveGridState
                            MdbxManagerSource.GOOGLE_DRIVE -> googleDriveGridState
                        },
                        onCreateClick = {
                            when (current.source) {
                                MdbxManagerSource.LOCAL -> onNavigateToLocalCreate()
                                MdbxManagerSource.WEBDAV -> onNavigateToWebDavCreate()
                                MdbxManagerSource.ONEDRIVE -> onNavigateToOneDriveCreate()
                                MdbxManagerSource.GOOGLE_DRIVE -> onNavigateToGoogleDriveCreate()
                            }
                        },
                        onOpenClick = {
                            when (current.source) {
                                MdbxManagerSource.LOCAL -> onNavigateToLocalOpen()
                                MdbxManagerSource.WEBDAV -> onNavigateToWebDavOpen()
                                MdbxManagerSource.ONEDRIVE -> onNavigateToOneDriveOpen()
                                MdbxManagerSource.GOOGLE_DRIVE -> onNavigateToGoogleDriveOpen()
                            }
                        },
                        onOpenDatabase = { db ->
                            viewModel.activateMdbxDatabase(db.id)
                            page = MdbxManagerPage.Detail(db.id, current.source)
                        }
                    )
                }
                is MdbxManagerPage.Detail -> {
                    displayedDatabase?.let { db ->
                        val importScope = rememberCoroutineScope()
                        var backupBusy by remember(db.id) { mutableStateOf(false) }
                        val backupContext = LocalContext.current
                        val backupLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
                        var backupRequest by remember(db.id) { mutableStateOf<MdbxBackupPickerRequest?>(null) }
                        val backupLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                            androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip")) { uri ->
                            val request = backupRequest
                            backupRequest = null
                            if (uri != null && request != null) importScope.launch {
                                backupBusy = true
                                val message = try {
                                    val authorize = request.resume(backupLifecycle)
                                    viewModel.exportCompleteMdbxBackup(db.id, uri, request.source, authorize)
                                    R.string.webdav_backup_success
                                } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                                catch (error: Exception) {
                                    takagi.ru.monica.mdbx.MdbxDiagLogger.append(
                                        "[MDBX3][backup] export failed: ${error.javaClass.simpleName}"
                                    )
                                    R.string.webdav_create_backup_failed
                                }
                                finally { backupBusy = false }
                                Toast.makeText(backupContext, message, Toast.LENGTH_LONG).show()
                            }
                        }

                        LaunchedEffect(db.id) {
                            try { viewModel.refreshPendingImport(db.id) }
                            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                            catch (_: Exception) { /* Keep pending metadata until an authorized refresh succeeds. */ }
                        }
                        MdbxVaultDetailPage(
                            database = db,
                            isDefault = db.isDefault && db.isUsable,
                            conflictCount = conflictCounts[db.id] ?: 0,
                            diagnostics = vaultDiagnostics[db.id],
                            onCompleteBackup = {
                                backupRequest = MdbxBackupPickerRequest(db)
                                backupLauncher.launch("${db.name.take(80)}.mdbx.zip")
                            },
                            backupBusy = backupBusy,
                            onResumeImport = if (db.id in pendingImports) ({ importScope.launch { viewModel.resumeImport(db.id) }; Unit }) else null,
                            importBusy = operationState is MdbxViewModel.OperationState.Loading,
                            onSync = { viewModel.syncVault(db.id) },
                            onShowConflicts = {
                                viewModel.showConflicts(db)
                                page = MdbxManagerPage.Conflict(db.id, current.source)
                            },
                            onShowHealth = {
                                viewModel.refreshVaultDiagnostics(listOf(db))
                                page = MdbxManagerPage.Health(db.id, current.source)
                            },
                            onShowSnapshots = {
                                viewModel.showDeltaHistory(db)
                                page = MdbxManagerPage.Snapshots(db.id, current.source)
                            },
                            onShowCommitHistory = {
                                viewModel.showDeltaHistory(db)
                                page = MdbxManagerPage.CommitHistory(db.id, current.source)
                            },
                            onShowNative = { DatabaseManagerNavigation.open(takagi.ru.monica.credentialexchange.ImportDestination(takagi.ru.monica.credentialexchange.ImportDestinationKind.MDBX, db.id)) },
                            onShowAttachments = {
                                viewModel.refreshVaultDiagnostics(listOf(db))
                                page = MdbxManagerPage.Attachments(db.id, current.source)
                            },
                            onShowMaintenance = {
                                viewModel.refreshVaultDiagnostics(listOf(db))
                                page = MdbxManagerPage.Maintenance(db.id, current.source)
                            },
                            onMigrate = if (
                                db.engineTypeEnum == MdbxEngineType.KOTLIN_MDBX1
                            ) {
                                { viewModel.prepareMdbx2Migration(db.id) }
                            } else {
                                null
                            },
                            onSetDefault = { viewModel.setAsDefault(db.id) },
                            onDelete = { showDeleteDialog = db },
                        )
                    } ?: EmptyMdbxState(
                        onCreateClick = {
                            when (current.source) {
                                MdbxManagerSource.LOCAL -> onNavigateToLocalCreate()
                                MdbxManagerSource.WEBDAV -> onNavigateToWebDavCreate()
                                else -> onNavigateToLocalCreate()
                            }
                        },
                        onOpenClick = {
                            when (current.source) {
                                MdbxManagerSource.LOCAL -> onNavigateToLocalOpen()
                                MdbxManagerSource.WEBDAV -> onNavigateToWebDavOpen()
                                else -> onNavigateToLocalOpen()
                            }
                        }
                    )
                }
                is MdbxManagerPage.Native -> {
                    Box(Modifier.consumeWindowInsets(padding)) {
                        MdbxNativeManagerScreen(current.databaseId, displayedDatabase?.name ?: "MDBX", viewModel, onBack = goBack)
                    }
                }
                is MdbxManagerPage.Conflict -> {
                    val state = conflictDialogState as? MdbxViewModel.MdbxConflictDialogState.Visible
                    MdbxConflictPage(
                        state = state,
                        databaseName = displayedDatabase?.name ?: "MDBX",
                        onResolve = { conflictId, resolution ->
                            viewModel.resolveConflict(current.databaseId, conflictId, resolution)
                        }
                    )
                }
                is MdbxManagerPage.Snapshots -> {
                    val state = deltaDialogState as? MdbxViewModel.MdbxDeltaDialogState.Visible
                    MdbxSnapshotPage(
                        state = state,
                        engineAlwaysCreatesFullSnapshots =
                            displayedDatabase?.engineTypeEnum == MdbxEngineType.RUST_MDBX2,
                        onShowDiff = { commitId -> viewModel.showCommitDiff(current.databaseId, commitId) },
                        onShowSnapshotStructure = { snapshotId ->
                            viewModel.showSnapshotStructure(current.databaseId, snapshotId)
                            page = MdbxManagerPage.SnapshotStructure(current.databaseId, current.source, snapshotId)
                        },
                        onCreateSnapshot = { name, fullSnapshot, onOutcome ->
                            viewModel.requestSnapshotCreation(
                                databaseId = current.databaseId,
                                name = name,
                                requestedFullSnapshot = fullSnapshot,
                                onOutcome = onOutcome
                            )
                        },
                        onDeleteSnapshot = { snapshotId ->
                            viewModel.deleteSnapshot(current.databaseId, snapshotId)
                        },
                        onRevertSnapshot = { snapshotId ->
                            viewModel.revertToSnapshot(current.databaseId, snapshotId)
                        },
                        onPruneAutomaticSnapshots = {
                            viewModel.pruneAutomaticSnapshots(current.databaseId)
                        }
                    )
                }
                is MdbxManagerPage.SnapshotStructure -> {
                    val state = deltaDialogState as? MdbxViewModel.MdbxDeltaDialogState.Visible
                    LaunchedEffect(current.databaseId, current.snapshotId) {
                        if (state == null || state.databaseId != current.databaseId) {
                            displayedDatabase?.let(viewModel::showDeltaHistory)
                        } else if (state.selectedStructureSnapshotId != current.snapshotId) {
                            viewModel.showSnapshotStructure(current.databaseId, current.snapshotId)
                        }
                    }
                    LaunchedEffect(state?.databaseId, state?.isLoading, current.snapshotId) {
                        if (
                            state?.databaseId == current.databaseId &&
                            !state.isLoading &&
                            state.selectedStructureSnapshotId != current.snapshotId
                        ) {
                            viewModel.showSnapshotStructure(current.databaseId, current.snapshotId)
                        }
                    }
                    MdbxSnapshotStructurePage(
                        preview = state?.structurePreview,
                        isLoading = state == null || state.isLoading || state.isStructureLoading,
                        compareMode = snapshotCompareMode
                    )
                }
                is MdbxManagerPage.CommitHistory -> {
                    val state = deltaDialogState as? MdbxViewModel.MdbxDeltaDialogState.Visible
                    MdbxCommitHistoryPage(
                        state = state,
                        onShowDiff = { commitId -> viewModel.showCommitDiff(current.databaseId, commitId) },
                        onRevert = { commitId -> viewModel.revertCommit(current.databaseId, commitId) }
                    )
                }
                is MdbxManagerPage.Health -> {
                    displayedDatabase?.let { db ->
                        MdbxHealthDetailPage(
                            database = db,
                            diagnostics = vaultDiagnostics[db.id],
                            onRefreshDiagnostics = { viewModel.refreshVaultDiagnostics(listOf(db)) },
                            onOpenMaintenance = {
                                page = MdbxManagerPage.Maintenance(db.id, current.source)
                            },
                            onOpenSnapshots = {
                                page = MdbxManagerPage.Snapshots(db.id, current.source)
                            },
                            onOpenCommitHistory = {
                                page = MdbxManagerPage.CommitHistory(db.id, current.source)
                            },
                            onOpenAttachments = {
                                page = MdbxManagerPage.Attachments(db.id, current.source)
                            },
                            onStartAutomaticRepair = if (db.engineTypeEnum == MdbxEngineType.RUST_MDBX2) {
                                { viewModel.requestHealthRepair(db) }
                            } else {
                                null
                            },
                            repairInProgress = when (val repairState = healthRepairState) {
                                MdbxViewModel.MdbxHealthRepairState.Hidden -> false
                                is MdbxViewModel.MdbxHealthRepairState.Planning ->
                                    repairState.databaseId == db.id
                                is MdbxViewModel.MdbxHealthRepairState.Reviewing ->
                                    repairState.databaseId == db.id
                                is MdbxViewModel.MdbxHealthRepairState.Applying ->
                                    repairState.databaseId == db.id
                                is MdbxViewModel.MdbxHealthRepairState.Blocked -> false
                                is MdbxViewModel.MdbxHealthRepairState.Failed -> false
                            }
                        )
                    }
                }
                is MdbxManagerPage.Attachments -> {
                    displayedDatabase?.let { db ->
                        MdbxAttachmentDetailPage(
                            database = db,
                            diagnostics = vaultDiagnostics[db.id],
                            onRefreshDiagnostics = { viewModel.refreshVaultDiagnostics(listOf(db)) }
                        )
                    }
                }
                is MdbxManagerPage.Maintenance -> {
                    displayedDatabase?.let { db ->
                        MdbxMaintenancePage(
                            database = db,
                            diagnostics = vaultDiagnostics[db.id],
                            allowSync = db.supports(MdbxCapability.REMOTE_SYNC),
                            allowPendingUpload = db.supports(MdbxCapability.REMOTE_SYNC),
                            onRefreshDiagnostics = { viewModel.refreshVaultDiagnostics(listOf(db)) },
                            onSync = { viewModel.syncVault(db.id) },
                            onFlushPendingUpload = { viewModel.flushPendingVaultUpload(db.id) }
                        )
                    } ?: EmptyMdbxState(
                        onCreateClick = {
                            when (current.source) {
                                MdbxManagerSource.LOCAL -> onNavigateToLocalCreate()
                                MdbxManagerSource.WEBDAV -> onNavigateToWebDavCreate()
                                else -> onNavigateToLocalCreate()
                            }
                        },
                        onOpenClick = {
                            when (current.source) {
                                MdbxManagerSource.LOCAL -> onNavigateToLocalOpen()
                                MdbxManagerSource.WEBDAV -> onNavigateToWebDavOpen()
                                else -> onNavigateToLocalOpen()
                            }
                        }
                    )
                }
            }
            }

        }
    }

    if (!showHealthRepairDeleteVerification) {
        MdbxHealthRepairDialog(
            state = healthRepairState,
            onCancel = {

                viewModel.dismissHealthRepair()
            },
            onRetry = {
                val databaseId = when (val state = healthRepairState) {
                    is MdbxViewModel.MdbxHealthRepairState.Failed -> state.databaseId
                    is MdbxViewModel.MdbxHealthRepairState.Blocked -> state.databaseId
                    else -> null
                }
                databaseId?.let { id -> databases.firstOrNull { it.id == id } }
                    ?.let(viewModel::requestHealthRepair)
            },
            onKeepContent = {
                viewModel.chooseHealthRepairConflict(MdbxHealthRepairChoice.KEEP_CONTENT)
            },
            onDeleteObject = {
                showHealthRepairDeleteVerification = true

            }
        )
    }

    if (showHealthRepairDeleteVerification) {
        val activity = context.findActivity() as? FragmentActivity
        val manager = takagi.ru.monica.ui.rememberUiSecurityManager()
        val targetRepair = remember { healthRepairState }
        val latestRepair = androidx.compose.runtime.rememberUpdatedState(healthRepairState)
        val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
        val generation = remember { takagi.ru.monica.security.SecurityManager.dataReadGeneration.value }
        val active = remember { java.util.concurrent.atomic.AtomicBoolean(true) }
        androidx.compose.runtime.DisposableEffect(Unit) { onDispose { active.set(false) } }
        val completeDeleteChoice = {
            if (showHealthRepairDeleteVerification && latestRepair.value == targetRepair &&
                manager.isDataReadCurrent(generation) &&
                lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) &&
                context.getSystemService(android.os.PowerManager::class.java)?.isInteractive == true &&
                context.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == false &&
                active.compareAndSet(true, false)
            ) {
                showHealthRepairDeleteVerification = false
                viewModel.chooseHealthRepairConflict(MdbxHealthRepairChoice.DELETE_OBJECT)
            }
        }
        val biometricAction = if (
            activity != null && healthRepairBiometricHelper.isBiometricAvailable()
        ) {
            {
                healthRepairBiometricHelper.authenticate(
                    activity = activity,
                    title = strings.get(R.string.mdbx_ui_repair_verify_title),
                    subtitle = strings.get(R.string.mdbx_ui_repair_verify_subtitle),
                    onSuccess = completeDeleteChoice,
                    onError = { message ->
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    },
                    onFailed = {}
                )
            }
        } else {
            null
        }
        SecondaryPasswordVerificationDialog(
            manager = manager,
            title = strings.get(R.string.mdbx_ui_repair_verify_delete_title),
            message = strings.get(R.string.mdbx_ui_repair_verify_delete_description),
            onDismiss = { active.set(false); showHealthRepairDeleteVerification = false },
            onSuccess = { completeDeleteChoice() },
            isRequestCurrent = { showHealthRepairDeleteVerification && healthRepairState == targetRepair },
            confirmText = strings.get(R.string.mdbx_ui_verify_and_delete),
            icon = Icons.Default.Delete,
            destructiveConfirm = true,
            onBiometricClick = biometricAction,
            biometricHintText = if (biometricAction == null) strings.get(R.string.mdbx_ui_biometrics_unavailable) else null,
        )
    }

    MdbxMigrationDialog(
        state = migrationState,
        onDismiss = viewModel::dismissMdbxMigration,
        onStart = viewModel::startMdbx2Migration,
        onRetryPreflight = viewModel::prepareMdbx2Migration,
        onOpenTarget = { targetDatabaseId ->
            viewModel.dismissMdbxMigration()
            page = MdbxManagerPage.Detail(targetDatabaseId, MdbxManagerSource.LOCAL)
        }
    )

    if (showAddSourceSheet) {
        val colors = MaterialTheme.colorScheme
        DatabaseManagementSourceActionSheet(
            title = stringResource(R.string.storage_location),
            sources = listOf(
                DatabaseManagementSourceActionItem(
                    title = strings.get(R.string.mdbx_ui_local_databases),
                    subtitle = strings.get(R.string.mdbx_ui_database_count, localDatabases.size),
                    icon = Icons.Default.Storage,
                    iconContainerColor = colors.primaryContainer,
                    iconContentColor = colors.onPrimaryContainer,
                    onOpen = onNavigateToLocalOpen,
                    onCreate = onNavigateToLocalCreate,
                    testTagPrefix = "mdbx_local",
                ),
                DatabaseManagementSourceActionItem(
                    title = "WebDAV",
                    subtitle = strings.get(R.string.mdbx_ui_database_count, webDavDatabases.size),
                    icon = Icons.Default.CloudSync,
                    iconContainerColor = colors.secondaryContainer,
                    iconContentColor = colors.onSecondaryContainer,
                    onOpen = onNavigateToWebDavOpen,
                    onCreate = onNavigateToWebDavCreate,
                    testTagPrefix = "mdbx_webdav",
                ),
                DatabaseManagementSourceActionItem(
                    title = "OneDrive",
                    subtitle = strings.get(R.string.mdbx_ui_database_count, oneDriveDatabases.size),
                    icon = Icons.Default.Cloud,
                    iconContainerColor = colors.tertiaryContainer,
                    iconContentColor = colors.onTertiaryContainer,
                    onOpen = onNavigateToOneDriveOpen,
                    onCreate = onNavigateToOneDriveCreate,
                    testTagPrefix = "mdbx_onedrive",
                ),
                DatabaseManagementSourceActionItem(
                    title = "Google Drive",
                    subtitle = strings.get(R.string.mdbx_ui_database_count, googleDriveDatabases.size),
                    icon = Icons.Default.Cloud,
                    iconContainerColor = colors.tertiaryContainer,
                    iconContentColor = colors.onTertiaryContainer,
                    onOpen = onNavigateToGoogleDriveOpen,
                    onCreate = onNavigateToGoogleDriveCreate,
                    testTagPrefix = "mdbx_googledrive",
                ),
            ),
            onDismiss = { showAddSourceSheet = false },
        )
    }

    showDeleteDialog?.let { db ->
        takagi.ru.monica.ui.passkey.PasskeyDeletionReview(db, { showDeleteDialog = null }, { app, generation ->
            val dao = takagi.ru.monica.data.PasswordDatabase.getDatabase(app).passkeyDao()
            val rows = (dao.getAllPasskeysSync() + dao.trashed()).filter { it.mdbxDatabaseId == db.id }
            // The projection may not include every native object, particularly for locked vaults.
            takagi.ru.monica.passkey.passkeyImpact(app, rows, generation, permanent = true).copy(incomplete = true)
        }) {
            AlertDialog(
                onDismissRequest = { showDeleteDialog = null },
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
                                Icons.Default.Delete,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                },
                title = { Text(stringResource(R.string.mdbx_delete_vault_title)) },
                text = {
                    Text(stringResource(R.string.mdbx_delete_vault_message, db.name))
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.deleteVault(db.id)
                            if ((page as? MdbxManagerPage.DatabasePage)?.databaseId == db.id) {
                                page = MdbxManagerPage.Hub
                            }
                            showDeleteDialog = null
                        },
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        )
                    ) {
                        Text(stringResource(R.string.mdbx_delete))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteDialog = null }) {
                        Text(stringResource(R.string.mdbx_cancel))
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MdbxMigrationDialog(
    state: MdbxViewModel.MdbxMigrationState,
    onDismiss: () -> Unit,
    onStart: (Long, String, String) -> Unit,
    onRetryPreflight: (Long) -> Unit,
    onOpenTarget: (Long) -> Unit
) {
    val strings = rememberScreenStrings()
    when (state) {
        MdbxViewModel.MdbxMigrationState.Hidden -> Unit
        is MdbxViewModel.MdbxMigrationState.Preparing -> {
            AlertDialog(
                onDismissRequest = {},
                shape = RoundedCornerShape(28.dp),
                title = { Text(strings.get(R.string.mdbx_ui_migration_preflight_title)) },
                text = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        DatabaseManagementExpressiveSpinner(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp),
                        )
                        Text(strings.get(R.string.mdbx_ui_migration_preflight_description))
                    }
                },
                confirmButton = {}
            )
        }
        is MdbxViewModel.MdbxMigrationState.Ready -> {
            val preview = state.preview
            var targetName by remember(preview.sourceDatabaseId) {
                mutableStateOf(preview.suggestedTargetName)
            }
            var password by remember(preview.sourceDatabaseId) { mutableStateOf("") }
            var confirmPassword by remember(preview.sourceDatabaseId) { mutableStateOf("") }
            var passwordVisible by remember(preview.sourceDatabaseId) { mutableStateOf(false) }
            val passwordsMatch = password.isNotEmpty() && password == confirmPassword
            AlertDialog(
                onDismissRequest = onDismiss,
                shape = RoundedCornerShape(28.dp),
                title = { Text(strings.get(R.string.mdbx_ui_migrate_to_mdbx2)) },
                text = {
                    CompositionLocalProvider(LocalFilledEntryForm provides true) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 520.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                        Text(
                            strings.get(R.string.mdbx_ui_migration_source_preserved),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = databaseManagementInnerTileColor(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MigrationSummaryLine(strings.get(R.string.folder_generic), preview.folderCount.toString())
                                MigrationSummaryLine(strings.get(R.string.mdbx_ui_active_entries), preview.activeEntryCount.toString())
                                MigrationSummaryLine(strings.get(R.string.mdbx_ui_deletion_records), preview.deletedEntryCount.toString())
                                MigrationSummaryLine(
                                    strings.get(R.string.attachments),
                                    strings.get(R.string.mdbx_ui_attachment_count_and_size, preview.attachmentCount, formatBytes(preview.attachmentBytes))
                                )
                            }
                        }
                        preview.warnings.forEach { warning ->
                            MigrationNoticeLine(
                                icon = Icons.Default.Info,
                                text = migrationWarningText(strings, warning.kind, warning.count),
                                isError = false
                            )
                        }
                        preview.blockers.forEach { blocker ->
                            MigrationNoticeLine(
                                icon = Icons.Default.Warning,
                                text = migrationBlockerText(strings, blocker.kind, blocker.count),
                                isError = true
                            )
                        }
                        OutlinedTextField(
                            shape = MdbxFieldShape,
                            value = targetName,
                            onValueChange = { targetName = it },
                            label = { Text(strings.get(R.string.mdbx_ui_new_database_name)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            shape = MdbxFieldShape,
                            value = password,
                            onValueChange = { password = it },
                            label = { Text(strings.get(R.string.mdbx_ui_new_database_password)) },
                            singleLine = true,
                            visualTransformation = if (passwordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(Icons.Default.Visibility, contentDescription = strings.get(R.string.show_password))
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            shape = MdbxFieldShape,
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it },
                            label = { Text(strings.get(R.string.confirm_password)) },
                            singleLine = true,
                            visualTransformation = if (passwordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            isError = confirmPassword.isNotEmpty() && !passwordsMatch,
                            modifier = Modifier.fillMaxWidth()
                        )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = preview.isEligible && targetName.isNotBlank() && passwordsMatch,
                        shapes = ButtonDefaults.shapes(),
                        onClick = { onStart(preview.sourceDatabaseId, targetName, password) }
                    ) {
                        Text(strings.get(R.string.mdbx_ui_migration_start))
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text(strings.get(R.string.cancel)) }
                }
            )
        }
        is MdbxViewModel.MdbxMigrationState.Running -> {
            val progress = if (state.total > 0) {
                (state.completed.toFloat() / state.total.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            AlertDialog(
                onDismissRequest = {},
                title = { Text(strings.get(R.string.mdbx_ui_migration_running)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(migrationStageText(strings, state.stage))
                        if (state.total > 0) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                "${state.completed} / ${state.total}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                },
                confirmButton = {}
            )
        }
        is MdbxViewModel.MdbxMigrationState.Success -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(strings.get(R.string.mdbx_ui_migration_complete)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(strings.get(R.string.mdbx_ui_migration_created, state.targetName))
                        MigrationSummaryLine(strings.get(R.string.folder_generic), state.verification.folderCount.toString())
                        MigrationSummaryLine(strings.get(R.string.mdbx_ui_object_entry), state.verification.entryCount.toString())
                        MigrationSummaryLine(
                            strings.get(R.string.attachments),
                            strings.get(R.string.mdbx_ui_attachment_count_and_size, state.verification.attachmentCount, formatBytes(state.verification.attachmentBytes))
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { onOpenTarget(state.targetDatabaseId) }) {
                        Text(strings.get(R.string.mdbx_ui_open_new_database))
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text(strings.get(R.string.mdbx_ui_done)) }
                }
            )
        }
        is MdbxViewModel.MdbxMigrationState.Error -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(strings.get(R.string.mdbx_ui_migration_failed)) },
                text = { Text(state.message) },
                confirmButton = {
                    TextButton(onClick = { onRetryPreflight(state.sourceDatabaseId) }) {
                        Text(strings.get(R.string.mdbx_ui_recheck))
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text(strings.get(R.string.close)) }
                }
            )
        }
    }
}

@Composable
private fun MigrationSummaryLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun MigrationNoticeLine(icon: ImageVector, text: String, isError: Boolean) {
    val color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}

private fun migrationWarningText(strings: StringResolver, kind: MdbxMigrationWarningKind, count: Int): String = when (kind) {
    MdbxMigrationWarningKind.NESTED_FOLDERS_FLATTENED -> strings.get(R.string.mdbx_ui_migration_flattened_folders, count)
    MdbxMigrationWarningKind.IMPLICIT_FOLDERS_CREATED -> strings.get(R.string.mdbx_ui_migration_implicit_folders, count)
    MdbxMigrationWarningKind.UNKNOWN_ENTRY_TYPES_COPIED -> strings.get(R.string.mdbx_ui_migration_unknown_types, count)
    MdbxMigrationWarningKind.DELETED_ENTRIES_COPIED -> strings.get(R.string.mdbx_ui_migration_deleted_entries, count)
    MdbxMigrationWarningKind.DELETED_ATTACHMENTS_IGNORED -> strings.get(R.string.mdbx_ui_migration_deleted_attachments, count)
    MdbxMigrationWarningKind.REMOTE_LOCAL_COPY_ONLY -> strings.get(R.string.mdbx_legacy_remote_copy_warning)
}

private fun migrationBlockerText(strings: StringResolver, kind: MdbxMigrationBlockerKind, count: Int): String = when (kind) {
    MdbxMigrationBlockerKind.SOURCE_ENGINE_UNSUPPORTED -> strings.get(R.string.mdbx_ui_migration_engine_unsupported)
    MdbxMigrationBlockerKind.SOURCE_LOCATION_UNSUPPORTED -> strings.get(R.string.mdbx_ui_migration_location_unsupported)
    MdbxMigrationBlockerKind.DUPLICATE_FOLDER_ID -> strings.get(R.string.mdbx_ui_migration_duplicate_folders, count)
    MdbxMigrationBlockerKind.MISSING_FOLDER_PARENT -> strings.get(R.string.mdbx_ui_migration_missing_parents, count)
    MdbxMigrationBlockerKind.FOLDER_CYCLE -> strings.get(R.string.mdbx_ui_migration_folder_cycles, count)
    MdbxMigrationBlockerKind.DUPLICATE_ENTRY_ID -> strings.get(R.string.mdbx_ui_migration_duplicate_entries, count)
    MdbxMigrationBlockerKind.INVALID_ENTRY_PAYLOAD -> strings.get(R.string.mdbx_ui_migration_invalid_payloads, count)
    MdbxMigrationBlockerKind.DUPLICATE_ATTACHMENT_ID -> strings.get(R.string.mdbx_ui_migration_duplicate_attachments, count)
    MdbxMigrationBlockerKind.ATTACHMENT_TOO_LARGE -> strings.get(R.string.mdbx_ui_migration_large_attachments, count)
    MdbxMigrationBlockerKind.ATTACHMENT_KEY_MISSING -> strings.get(R.string.mdbx_ui_migration_missing_keys, count)
    MdbxMigrationBlockerKind.ATTACHMENT_PARENT_MISSING -> strings.get(R.string.mdbx_ui_migration_missing_entries, count)
}

private fun migrationStageText(strings: StringResolver, stage: MdbxViewModel.MdbxMigrationStage): String = when (stage) {
    MdbxViewModel.MdbxMigrationStage.PREFLIGHT -> strings.get(R.string.mdbx_ui_migration_stage_preflight)
    MdbxViewModel.MdbxMigrationStage.FOLDERS -> strings.get(R.string.folder_create)
    MdbxViewModel.MdbxMigrationStage.ENTRIES -> strings.get(R.string.mdbx_ui_migration_stage_entries)
    MdbxViewModel.MdbxMigrationStage.ATTACHMENTS -> strings.get(R.string.mdbx_ui_migration_stage_attachments)
    MdbxViewModel.MdbxMigrationStage.VERIFYING -> strings.get(R.string.mdbx_ui_migration_stage_verifying)
    MdbxViewModel.MdbxMigrationStage.IMPORTING -> strings.get(R.string.mdbx_ui_migration_stage_index)
}

internal enum class MdbxManagerSource {
    LOCAL,
    WEBDAV,
    ONEDRIVE, GOOGLE_DRIVE
}

private fun initialMdbxManagerPage(
    databaseId: Long?,
    initialPage: MdbxManagerInitialPage
): MdbxManagerPage = when {
    databaseId == null || initialPage == MdbxManagerInitialPage.HOME -> MdbxManagerPage.Hub
    initialPage == MdbxManagerInitialPage.COMMIT_HISTORY -> {
        MdbxManagerPage.CommitHistory(databaseId, source = null)
    }
    else -> MdbxManagerPage.Detail(databaseId, source = null)
}

private sealed class MdbxManagerPage {
    data object Hub : MdbxManagerPage()
    data class Source(val source: MdbxManagerSource) : MdbxManagerPage()
    sealed class DatabasePage(open val databaseId: Long, open val source: MdbxManagerSource?) : MdbxManagerPage()
    data class Detail(override val databaseId: Long, override val source: MdbxManagerSource?) : DatabasePage(databaseId, source)
    data class Conflict(override val databaseId: Long, override val source: MdbxManagerSource?) : DatabasePage(databaseId, source)
    data class Native(override val databaseId: Long, override val source: MdbxManagerSource?) : DatabasePage(databaseId, source)
    data class Snapshots(override val databaseId: Long, override val source: MdbxManagerSource?) : DatabasePage(databaseId, source)
    data class SnapshotStructure(
        override val databaseId: Long,
        override val source: MdbxManagerSource?,
        val snapshotId: String
    ) : DatabasePage(databaseId, source)
    data class CommitHistory(override val databaseId: Long, override val source: MdbxManagerSource?) : DatabasePage(databaseId, source)
    data class Health(override val databaseId: Long, override val source: MdbxManagerSource?) : DatabasePage(databaseId, source)
    data class Attachments(override val databaseId: Long, override val source: MdbxManagerSource?) : DatabasePage(databaseId, source)
    data class Maintenance(override val databaseId: Long, override val source: MdbxManagerSource?) : DatabasePage(databaseId, source)
}

private fun MdbxManagerPage.depth(): Int = when (this) {
    MdbxManagerPage.Hub -> 0
    is MdbxManagerPage.Source -> 1
    is MdbxManagerPage.Detail -> 2
    is MdbxManagerPage.Conflict -> 3
    is MdbxManagerPage.Native -> 3
    is MdbxManagerPage.Snapshots -> 3
    is MdbxManagerPage.SnapshotStructure -> 4
    is MdbxManagerPage.CommitHistory -> 3
    is MdbxManagerPage.Health -> 3
    is MdbxManagerPage.Attachments -> 3
    is MdbxManagerPage.Maintenance -> 3
}

private val MdbxManagerPageSaver: Saver<MdbxManagerPage, Any> = Saver(
    save = { page ->
        when (page) {
            MdbxManagerPage.Hub -> listOf("Hub")
            is MdbxManagerPage.Source -> listOf("Source", page.source.name)
            is MdbxManagerPage.Detail -> listOf("Detail", page.databaseId, page.source?.name ?: "")
            is MdbxManagerPage.Conflict -> listOf("Conflict", page.databaseId, page.source?.name ?: "")
            is MdbxManagerPage.Native -> listOf("Native", page.databaseId, page.source?.name ?: "")
            is MdbxManagerPage.Snapshots -> listOf("Snapshots", page.databaseId, page.source?.name ?: "")
            is MdbxManagerPage.SnapshotStructure -> listOf(
                "SnapshotStructure",
                page.databaseId,
                page.source?.name ?: "",
                page.snapshotId
            )
            is MdbxManagerPage.CommitHistory -> listOf("CommitHistory", page.databaseId, page.source?.name ?: "")
            is MdbxManagerPage.Health -> listOf("Health", page.databaseId, page.source?.name ?: "")
            is MdbxManagerPage.Attachments -> listOf("Attachments", page.databaseId, page.source?.name ?: "")
            is MdbxManagerPage.Maintenance -> listOf("Maintenance", page.databaseId, page.source?.name ?: "")
        }
    },
    restore = { value ->
        val list = value as? List<*> ?: return@Saver null
        when (list.firstOrNull()) {
            "Hub" -> MdbxManagerPage.Hub
            "Source" -> {
                val source = runCatching { MdbxManagerSource.valueOf(list[1] as String) }.getOrNull() ?: return@Saver null
                MdbxManagerPage.Source(source)
            }
            "Detail" -> MdbxManagerPage.Detail(list[1] as Long, parseMdbxManagerSourceOrNull(list[2] as String))
            "Conflict" -> MdbxManagerPage.Conflict(list[1] as Long, parseMdbxManagerSourceOrNull(list[2] as String))
            "Native" -> MdbxManagerPage.Native(list[1] as Long, parseMdbxManagerSourceOrNull(list[2] as String))
            "Snapshots" -> MdbxManagerPage.Snapshots(list[1] as Long, parseMdbxManagerSourceOrNull(list[2] as String))
            "SnapshotStructure" -> MdbxManagerPage.SnapshotStructure(
                list[1] as Long,
                parseMdbxManagerSourceOrNull(list[2] as String),
                list[3] as String
            )
            "CommitHistory",
            "History" -> MdbxManagerPage.CommitHistory(list[1] as Long, parseMdbxManagerSourceOrNull(list[2] as String))
            "Health" -> MdbxManagerPage.Health(list[1] as Long, parseMdbxManagerSourceOrNull(list[2] as String))
            "Attachments" -> MdbxManagerPage.Attachments(list[1] as Long, parseMdbxManagerSourceOrNull(list[2] as String))
            "Advanced" -> MdbxManagerPage.Detail(list[1] as Long, parseMdbxManagerSourceOrNull(list[2] as String))
            "Maintenance" -> MdbxManagerPage.Maintenance(list[1] as Long, parseMdbxManagerSourceOrNull(list[2] as String))
            else -> null
        }
    }
)

private fun parseMdbxManagerSourceOrNull(raw: String): MdbxManagerSource? =
    raw.takeIf { it.isNotBlank() }?.let { runCatching { MdbxManagerSource.valueOf(it) }.getOrNull() }

private fun MdbxManagerPage.title(strings: StringResolver): String = when (this) {
    MdbxManagerPage.Hub -> "MDBX"
    is MdbxManagerPage.Source -> when (source) {
        MdbxManagerSource.LOCAL -> strings.get(R.string.mdbx_ui_local_databases)
        MdbxManagerSource.WEBDAV -> "WebDAV"
        MdbxManagerSource.ONEDRIVE -> "OneDrive"
        MdbxManagerSource.GOOGLE_DRIVE -> "Google Drive"
    }
    is MdbxManagerPage.Detail -> strings.get(R.string.mdbx_ui_database_information)
    is MdbxManagerPage.Conflict -> strings.get(R.string.mdbx_ui_manager_conflicts_title)
    is MdbxManagerPage.Native -> strings.get(R.string.mdbx_native_title)
    is MdbxManagerPage.Snapshots -> strings.get(R.string.mdbx_ui_object_snapshot)
    is MdbxManagerPage.SnapshotStructure -> strings.get(R.string.mdbx_ui_manager_snapshot_details)
    is MdbxManagerPage.CommitHistory -> strings.get(R.string.mdbx_ui_manager_history_title)
    is MdbxManagerPage.Health -> strings.get(R.string.mdbx_ui_manager_health_title)
    is MdbxManagerPage.Attachments -> strings.get(R.string.mdbx_ui_manager_attachments_title)
    is MdbxManagerPage.Maintenance -> strings.get(R.string.mdbx_ui_manager_maintenance_title)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun MdbxExpressiveManagementDashboard(
    allDatabases: List<LocalMdbxDatabase>,
    localDatabases: List<LocalMdbxDatabase>,
    webDavDatabases: List<LocalMdbxDatabase>,
    oneDriveDatabases: List<LocalMdbxDatabase>,
    selectedSource: MdbxManagerSource?,
    onSelectSource: (MdbxManagerSource?) -> Unit,
    listState: LazyListState,
    conflictCounts: Map<Long, Int>,
    diagnostics: Map<Long, MdbxVaultDiagnostics>,
    onReorder: suspend (List<Long>) -> Unit,
    onSync: (LocalMdbxDatabase) -> Unit,
    onSetDefault: (LocalMdbxDatabase) -> Unit,
    onDelete: (LocalMdbxDatabase) -> Unit,
    onMigrate: (LocalMdbxDatabase) -> Unit,
    onOpenDetails: (LocalMdbxDatabase) -> Unit,
    onOpenConflicts: (LocalMdbxDatabase) -> Unit,
    onOpenHealth: (LocalMdbxDatabase) -> Unit,
    onOpenSnapshots: (LocalMdbxDatabase) -> Unit,
    onOpenCommitHistory: (LocalMdbxDatabase) -> Unit,
    onOpenNative: (LocalMdbxDatabase) -> Unit,
    onCreateForSource: (MdbxManagerSource) -> Unit,
    onOpenForSource: (MdbxManagerSource) -> Unit,
    onOpenAddSheet: () -> Unit,
) {
    val strings = rememberScreenStrings()
    val colors = MaterialTheme.colorScheme
    val googleDriveDatabases = remember(allDatabases) { allDatabases.filter { it.sourceTypeEnum == MdbxSourceType.REMOTE_GOOGLE_DRIVE } }
    val visibleDatabases = when (selectedSource) {
        null -> allDatabases
        MdbxManagerSource.LOCAL -> localDatabases
        MdbxManagerSource.WEBDAV -> webDavDatabases
        MdbxManagerSource.ONEDRIVE -> oneDriveDatabases
        MdbxManagerSource.GOOGLE_DRIVE -> googleDriveDatabases
    }

    var preferredOrder by remember(selectedSource) { mutableStateOf<List<Long>?>(null) }
    var savingOrder by remember { mutableStateOf(false) }
    var reorderFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptic = rememberHapticFeedback()
    val motionEnabled = databaseManagementMotionEnabled()
    val latestReorder by rememberUpdatedState(onReorder)
    val ids = visibleDatabases.map(LocalMdbxDatabase::id)
    val lookup = visibleDatabases.associateBy(LocalMdbxDatabase::id)
    val orderedIds = (preferredOrder.orEmpty().filter { it in lookup } + ids).distinct()
    val orderedDatabases = orderedIds.mapNotNull(lookup::get)
    val latestIds by rememberUpdatedState(ids)
    val latestOrder by rememberUpdatedState(orderedIds)
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val order = latestOrder.toMutableList()
        val sourceIdx = order.indexOf(from.key)
        val targetIdx = order.indexOf(to.key)
        if (!savingOrder && sourceIdx >= 0 && targetIdx >= 0 && sourceIdx != targetIdx) {
            order.add(targetIdx, order.removeAt(sourceIdx))
            preferredOrder = order
        }
    }
    LaunchedEffect(ids, reorderState.isAnyItemDragging, savingOrder) {
        if (!reorderState.isAnyItemDragging && !savingOrder && preferredOrder == ids) {
            preferredOrder = null
        }
    }
    fun commitOrder() {
        haptic.performSuccess()
        val order = latestOrder
        if (order == latestIds) return
        savingOrder = true
        reorderFailed = false
        scope.launch {
            try {
                latestReorder(order)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                preferredOrder = null
                reorderFailed = true
            } finally {
                savingOrder = false
            }
        }
    }

    val filterOptions = listOf(
        DatabaseManagementSourceFilterOption<MdbxManagerSource?>(
            value = null,
            label = stringResource(R.string.filter_all),
            icon = Icons.Rounded.Apps,
            count = allDatabases.size,
            testTag = "mdbx_filter_all",
        ),
        DatabaseManagementSourceFilterOption<MdbxManagerSource?>(
            value = MdbxManagerSource.LOCAL,
            label = strings.get(R.string.mdbx_ui_local_databases),
            icon = Icons.Default.Storage,
            count = localDatabases.size,
            testTag = "mdbx_filter_local",
        ),
        DatabaseManagementSourceFilterOption<MdbxManagerSource?>(
            value = MdbxManagerSource.WEBDAV,
            label = "WebDAV",
            icon = Icons.Default.CloudSync,
            count = webDavDatabases.size,
            testTag = "mdbx_filter_webdav",
        ),
        DatabaseManagementSourceFilterOption<MdbxManagerSource?>(
            value = MdbxManagerSource.ONEDRIVE,
            label = "OneDrive",
            icon = Icons.Default.Cloud,
            count = oneDriveDatabases.size,
            testTag = "mdbx_filter_onedrive",
        ),
        DatabaseManagementSourceFilterOption<MdbxManagerSource?>(
            value = MdbxManagerSource.GOOGLE_DRIVE,
            label = "Google Drive",
            icon = Icons.Default.Cloud,
            count = googleDriveDatabases.size,
            testTag = "mdbx_filter_googledrive",
        ),
    )

    val renderVaultListItems: LazyListScope.() -> Unit = {
        item(key = "mdbx_source_filter_bar") {
            DatabaseManagementSourceFilterBar(
                options = filterOptions,
                selected = selectedSource,
                onSelect = onSelectSource,
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
            )
        }
        item(key = "mdbx_section_header") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DatabaseManagementSectionHeader(
                    title = when (selectedSource) {
                        null -> stringResource(R.string.password_picker_all_vaults)
                        MdbxManagerSource.LOCAL -> strings.get(R.string.mdbx_ui_local_databases)
                        MdbxManagerSource.WEBDAV -> "WebDAV"
                        MdbxManagerSource.ONEDRIVE -> "OneDrive"
                        MdbxManagerSource.GOOGLE_DRIVE -> "Google Drive"
                    },
                    badgeText = visibleDatabases.size.takeIf { it > 0 }?.toString(),
                )
                if (reorderFailed) {
                    Text(
                        text = stringResource(R.string.save_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
            }
        }
        if (orderedDatabases.isEmpty()) {
            item(key = "mdbx_empty_card") {
                MdbxExpressiveEmptyCard(
                    selectedSource = selectedSource,
                    onPrimaryAction = {
                        if (selectedSource != null) onCreateForSource(selectedSource) else onOpenAddSheet()
                    },
                    onSecondaryAction = selectedSource?.let { src -> { onOpenForSource(src) } },
                )
            }
        } else {
            items(orderedDatabases, key = { it.id }) { db ->
                ReorderableItem(
                    reorderState,
                    key = db.id,
                    enabled = !savingOrder,
                    animateItemModifier = if (reorderState.isAnyItemDragging && motionEnabled) {
                        Modifier.animateItem()
                    } else {
                        Modifier
                    },
                ) { dragging ->
                    val elevation by animateDpAsState(
                        targetValue = if (dragging) 10.dp else 0.dp,
                        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
                        label = "mdbxCardDragElevation",
                    )
                    val dragScale by animateFloatAsState(
                        targetValue = if (dragging) 1.02f else 1f,
                        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
                        label = "mdbxCardDragScale",
                    )
                    MdbxExpressiveVaultCard(
                        database = db,
                        isDefault = db.isDefault && db.isUsable,
                        conflictCount = conflictCounts[db.id] ?: 0,
                        diagnostics = diagnostics[db.id],
                        onSync = { onSync(db) },
                        onSetDefault = { onSetDefault(db) },
                        onDelete = { onDelete(db) },
                        onMigrate = if (db.engineTypeEnum == MdbxEngineType.KOTLIN_MDBX1) ({ onMigrate(db) }) else null,
                        onOpenDetails = { onOpenDetails(db) },
                        onOpenConflicts = { onOpenConflicts(db) },
                        onOpenHealth = { onOpenHealth(db) },
                        onOpenSnapshots = { onOpenSnapshots(db) },
                        onOpenCommitHistory = { onOpenCommitHistory(db) },
                        onOpenNative = { onOpenNative(db) },
                        modifier = Modifier
                            .graphicsLayer {
                                shadowElevation = elevation.toPx()
                                scaleX = dragScale
                                scaleY = dragScale
                            }
                            .longPressDraggableHandle(
                                enabled = !savingOrder,
                                onDragStarted = { haptic.performLongPress() },
                                onDragStopped = { commitOrder() },
                            ),
                    )
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val safeFontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
            val effectiveWidth = maxWidth / safeFontScale
            val useTwoPane = maxWidth >= 840.dp && effectiveWidth >= 600.dp
            val horizontalPadding = when {
                maxWidth >= 840.dp -> 24.dp
                maxWidth >= 600.dp -> 20.dp
                else -> 16.dp
            }
            val listBottomPadding = if (selectedSource == null) 96.dp else 20.dp

            if (useTwoPane) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Row(
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(max = 1120.dp)
                            .fillMaxWidth()
                            .padding(horizontal = horizontalPadding),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .weight(0.58f)
                                .fillMaxHeight()
                                .testTag("mdbx_database_list"),
                            contentPadding = PaddingValues(top = 8.dp, bottom = listBottomPadding),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            content = renderVaultListItems,
                        )
                        Column(
                            modifier = Modifier
                                .weight(0.42f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(top = 8.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            DatabaseManagementSectionHeader(title = strings.get(R.string.storage_location))
                            MdbxTwoPaneSourceCard(
                                title = strings.get(R.string.mdbx_ui_local_databases),
                                count = localDatabases.size,
                                icon = Icons.Default.Storage,
                                containerColor = colors.primaryContainer,
                                contentColor = colors.onPrimaryContainer,
                                onOpen = { onOpenForSource(MdbxManagerSource.LOCAL) },
                                onCreate = { onCreateForSource(MdbxManagerSource.LOCAL) },
                            )
                            MdbxTwoPaneSourceCard(
                                title = "WebDAV",
                                count = webDavDatabases.size,
                                icon = Icons.Default.CloudSync,
                                containerColor = colors.secondaryContainer,
                                contentColor = colors.onSecondaryContainer,
                                onOpen = { onOpenForSource(MdbxManagerSource.WEBDAV) },
                                onCreate = { onCreateForSource(MdbxManagerSource.WEBDAV) },
                            )
                            MdbxTwoPaneSourceCard(
                                title = "OneDrive",
                                count = oneDriveDatabases.size,
                                icon = Icons.Default.Cloud,
                                containerColor = colors.tertiaryContainer,
                                contentColor = colors.onTertiaryContainer,
                                onOpen = { onOpenForSource(MdbxManagerSource.ONEDRIVE) },
                                onCreate = { onCreateForSource(MdbxManagerSource.ONEDRIVE) },
                            )
                            MdbxTwoPaneSourceCard(
                                title = "Google Drive",
                                count = googleDriveDatabases.size,
                                icon = Icons.Default.Cloud,
                                containerColor = colors.tertiaryContainer,
                                contentColor = colors.onTertiaryContainer,
                                onOpen = { onOpenForSource(MdbxManagerSource.GOOGLE_DRIVE) },
                                onCreate = { onCreateForSource(MdbxManagerSource.GOOGLE_DRIVE) },
                            )
                        }
                    }
                }
            } else {
                val maxListWidth = if (maxWidth >= 600.dp) 680.dp else Dp.Unspecified
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxHeight()
                            .then(if (maxListWidth != Dp.Unspecified) Modifier.widthIn(max = maxListWidth) else Modifier)
                            .fillMaxWidth()
                            .testTag("mdbx_database_list"),
                        contentPadding = PaddingValues(
                            start = horizontalPadding,
                            end = horizontalPadding,
                            top = 8.dp,
                            bottom = listBottomPadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = renderVaultListItems,
                    )
                }
            }
        }

        if (selectedSource != null) {
            MdbxCreateOpenActions(
                onCreateClick = { onCreateForSource(selectedSource) },
                onOpenClick = { onOpenForSource(selectedSource) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MdbxTwoPaneSourceCard(
    title: String,
    count: Int,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    onOpen: () -> Unit,
    onCreate: () -> Unit,
) {
    val strings = rememberScreenStrings()
    val colors = MaterialTheme.colorScheme
    DatabaseManagementCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DatabaseManagementIconBadge(
                    icon = icon,
                    tint = contentColor,
                    containerColor = containerColor,
                    expressiveShape = MaterialShapes.Cookie6Sided.toShape(),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        strings.get(R.string.mdbx_ui_database_count, count),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            ) {
                DatabaseManagementConnectedActionButton(
                    label = stringResource(R.string.attachment_open),
                    icon = Icons.Rounded.FolderOpen,
                    radii = DatabaseManagementCornerRadii.horizontalConnected(first = true, last = false, outer = 20.dp, inner = 8.dp),
                    minHeight = 44.dp,
                    containerColor = colors.secondaryContainer,
                    contentColor = colors.onSecondaryContainer,
                    onClick = onOpen,
                    modifier = Modifier.weight(1f),
                )
                DatabaseManagementConnectedActionButton(
                    label = stringResource(R.string.create_new),
                    icon = Icons.Rounded.Add,
                    radii = DatabaseManagementCornerRadii.horizontalConnected(first = false, last = true, outer = 20.dp, inner = 8.dp),
                    minHeight = 44.dp,
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                    onClick = onCreate,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MdbxExpressiveEmptyCard(
    selectedSource: MdbxManagerSource?,
    onPrimaryAction: () -> Unit,
    onSecondaryAction: (() -> Unit)? = null,
) {
    val strings = rememberScreenStrings()
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = databaseManagementCardSurfaceColor(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                modifier = Modifier.size(60.dp),
                shape = MaterialShapes.Cookie7Sided.toShape(),
                color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = when (selectedSource) {
                            null -> Icons.Default.Storage
                            MdbxManagerSource.LOCAL -> Icons.Default.Storage
                            MdbxManagerSource.WEBDAV -> Icons.Default.CloudSync
                            MdbxManagerSource.ONEDRIVE -> Icons.Default.Cloud
                            MdbxManagerSource.GOOGLE_DRIVE -> Icons.Default.Cloud
                        },
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = when (selectedSource) {
                    null -> stringResource(R.string.mdbx_no_vaults)
                    MdbxManagerSource.LOCAL -> strings.get(R.string.mdbx_ui_local_databases_empty)
                    MdbxManagerSource.WEBDAV -> strings.get(R.string.mdbx_ui_webdav_databases_empty)
                    MdbxManagerSource.ONEDRIVE -> strings.get(R.string.mdbx_ui_onedrive_databases_empty)
                    MdbxManagerSource.GOOGLE_DRIVE -> strings.get(R.string.mdbx_no_vaults)
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = when (selectedSource) {
                    null -> stringResource(R.string.mdbx_create_first_vault)
                    MdbxManagerSource.LOCAL -> strings.get(R.string.mdbx_ui_local_empty_description)
                    MdbxManagerSource.WEBDAV -> strings.get(R.string.mdbx_ui_webdav_empty_description)
                    MdbxManagerSource.ONEDRIVE -> strings.get(R.string.mdbx_ui_onedrive_empty_description)
                    MdbxManagerSource.GOOGLE_DRIVE -> strings.get(R.string.drive_visible_files)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (selectedSource == null) {
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onPrimaryAction,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.mdbx_create_new_vault_button),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

/**
 * Material 3 Expressive expandable MDBX vault card modeled after Bitwarden's `VaultCard`:
 * - Luminous card surface + spring press-morphing corners
 * - Official [MaterialShapes] + [Morph] medallion morphing with expansion & sync busy spinner
 * - Persistent editorial header choreography + 360° continuous-path chevron toggle pill
 * - Single-measured spring reveal with connected M3E action bar, inline issue banner, and inner menu rows
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MdbxExpressiveVaultCard(
    database: LocalMdbxDatabase,
    isDefault: Boolean,
    conflictCount: Int,
    diagnostics: MdbxVaultDiagnostics?,
    onSync: () -> Unit,
    onSetDefault: () -> Unit,
    onDelete: () -> Unit,
    onMigrate: (() -> Unit)?,
    onOpenDetails: () -> Unit,
    onOpenConflicts: () -> Unit,
    onOpenHealth: () -> Unit,
    onOpenSnapshots: () -> Unit,
    onOpenCommitHistory: () -> Unit,
    onOpenNative: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = rememberScreenStrings()
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var expanded by rememberSaveable(database.id) { mutableStateOf(false) }

    val motion = rememberDatabaseManagementExpansionMotion(expanded)
    val motionEnabled = databaseManagementMotionEnabled()
    val colorSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    val status = database.lastSyncStatus
    val isSyncing = status == MdbxSyncStatus.SYNCING.name
    val supportsSync = database.isUsable && database.supports(MdbxCapability.REMOTE_SYNC)
    val supportsSnapshots = database.isUsable && database.supports(MdbxCapability.SNAPSHOTS)
    val supportsHistory = database.isUsable && database.supports(MdbxCapability.DELTA_HISTORY)
    val healthIssueCount = diagnostics?.healthIssueCount ?: 0
    val hasWarning = conflictCount > 0 || healthIssueCount > 0 || diagnostics?.isReadable == false ||
        status == MdbxSyncStatus.FAILED.name || status == MdbxSyncStatus.CONFLICT.name || !database.isUsable

    val cardBg by animateColorAsState(
        targetValue = databaseManagementTintedCardSurfaceColor(
            warning = hasWarning,
            emphasized = isDefault,
            expanded = expanded,
        ),
        animationSpec = colorSpec,
        label = "mdbxVaultCardBg",
    )
    val innerTileBg by animateColorAsState(
        targetValue = databaseManagementTintedInnerTileColor(
            warning = hasWarning,
            emphasized = isDefault,
        ),
        animationSpec = colorSpec,
        label = "mdbxVaultInnerTileBg",
    )

    val headerInteractionSource = remember { MutableInteractionSource() }
    val headerPressed by headerInteractionSource.collectIsPressedAsState()
    val cardShape = rememberDatabaseManagementInteractiveShape(
        radii = DatabaseManagementCornerRadii.uniform(if (expanded) 28.dp else 24.dp),
        pressed = headerPressed,
        pressedRadius = 18.dp,
    )

    val (collapsedPolygon, expandedPolygon) = when {
        hasWarning -> MaterialShapes.SoftBurst to MaterialShapes.Cookie9Sided
        isDefault -> MaterialShapes.Clover4Leaf to MaterialShapes.Sunny
        database.isRemoteSource() -> MaterialShapes.Cookie6Sided to MaterialShapes.Cookie9Sided
        else -> MaterialShapes.Circle to MaterialShapes.Cookie6Sided
    }
    val medallionBg = when {
        hasWarning -> colors.errorContainer
        isDefault -> colors.primaryContainer
        database.isRemoteSource() -> colors.secondaryContainer
        else -> colors.primaryContainer.copy(alpha = 0.72f)
    }
    val medallionFg = when {
        hasWarning -> colors.onErrorContainer
        isDefault -> colors.onPrimaryContainer
        database.isRemoteSource() -> colors.onSecondaryContainer
        else -> colors.onPrimaryContainer
    }

    val statusText = when {
        database.isUnsupportedGlitter -> strings.get(R.string.mdbx_client_mode_unsupported_title)
        !database.isUsable -> strings.get(R.string.mdbx_legacy_unavailable_badge)
        else -> strings.get(mdbxSyncStatusLabel(status))
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mdbx_database_${database.id}")
            .clip(cardShape)
            .indication(headerInteractionSource, ripple(color = if (hasWarning) colors.error else colors.primary)),
        shape = cardShape,
        color = cardBg,
        contentColor = colors.onSurface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        role = Role.Button,
                        interactionSource = headerInteractionSource,
                        indication = null,
                        onClick = { expanded = !expanded },
                    )
                    .padding(start = 16.dp, end = 10.dp, top = 16.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    DatabaseManagementMorphingMedallion(
                        icon = sourceIcon(database),
                        containerColor = medallionBg,
                        contentColor = medallionFg,
                        fromPolygon = collapsedPolygon,
                        toPolygon = expandedPolygon,
                        progress = { motion.expressiveProgress() },
                        busy = isSyncing,
                        size = 44.dp,
                        iconSize = 21.dp,
                    )

                    Text(
                        text = database.name,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            lineHeight = 26.sp,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(top = 3.dp)
                            .databaseManagementHeaderMotion(motion, title = true, editorial = true),
                    )

                    DatabaseManagementTogglePill(
                        expanded = expanded,
                        motion = motion,
                        modifier = Modifier.testTag("mdbx_database_toggle_${database.id}"),
                        onClick = { expanded = !expanded },
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "${mdbxSourceLabel(strings, database)} · ${database.engineTypeEnum.displayName()}",
                        modifier = Modifier.databaseManagementHeaderMotion(motion, depth = 0),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val displayPath = remember(database, context, strings) {
                        database.displayPath(context, strings)
                    }
                    if (displayPath.isNotBlank()) {
                        Text(
                            text = displayPath,
                            modifier = Modifier.databaseManagementHeaderMotion(motion, depth = 1),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant.copy(alpha = 0.82f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, end = 6.dp)
                        .databaseManagementHeaderMotion(motion, depth = 2),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isDefault) {
                        DatabaseManagementStatusPill(
                            label = stringResource(R.string.mdbx_default_badge),
                            icon = Icons.Rounded.Star,
                            emphasized = true,
                        )
                    }
                    DatabaseManagementStatusPill(
                        label = statusText,
                        icon = if (database.isRemoteSource()) Icons.Default.CloudSync else Icons.Rounded.CheckCircle,
                        warning = !database.isUsable || status == MdbxSyncStatus.FAILED.name || status == MdbxSyncStatus.CONFLICT.name,
                        busy = isSyncing,
                        subtle = !database.isRemoteSource() && database.isUsable,
                    )
                    if (!expanded && conflictCount > 0) {
                        DatabaseManagementStatusPill(
                            label = strings.get(R.string.mdbx_ui_conflict_count_badge, conflictCount),
                            icon = Icons.AutoMirrored.Filled.CallMerge,
                            warning = true,
                        )
                    }
                    if (!expanded && healthIssueCount > 0) {
                        DatabaseManagementStatusPill(
                            label = strings.get(R.string.mdbx_ui_health_count_badge, healthIssueCount),
                            icon = Icons.Default.Warning,
                            warning = true,
                        )
                    }
                }
            }

            // Expanded expressive body: Connected Action Group + Alert Banner + Grouped Inner Menu Rows
            DatabaseManagementExpandableBody(
                motion = motion,
                interactive = expanded,
                modifier = Modifier.testTag("mdbx_database_body_${database.id}"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Stage 0: Responsive Connected M3E Action Button Group
                    val primaryLabel: String
                    val primaryIcon: ImageVector
                    val primaryEnabled: Boolean
                    val primaryBusy: Boolean
                    val primaryOnClick: () -> Unit
                    when {
                        !database.isUsable && onMigrate != null -> {
                            primaryLabel = strings.get(R.string.mdbx_legacy_upgrade_action)
                            primaryIcon = Icons.Default.SwapHoriz
                            primaryEnabled = true
                            primaryBusy = false
                            primaryOnClick = onMigrate
                        }
                        supportsSync -> {
                            primaryLabel = strings.get(R.string.mdbx_sync_status_label)
                            primaryIcon = Icons.Rounded.Sync
                            primaryEnabled = !isSyncing
                            primaryBusy = isSyncing
                            primaryOnClick = onSync
                        }
                        else -> {
                            primaryLabel = strings.get(R.string.mdbx_ui_database_information)
                            primaryIcon = Icons.Rounded.Tune
                            primaryEnabled = true
                            primaryBusy = false
                            primaryOnClick = onOpenDetails
                        }
                    }
                    val secondaryActions = buildList {
                        if (database.isUsable && database.engineTypeEnum == MdbxEngineType.RUST_MDBX2) {
                            add(
                                DatabaseManagementVaultSecondaryAction(
                                    icon = Icons.Outlined.Folder,
                                    contentDescription = strings.get(R.string.mdbx_native_title),
                                    containerColor = colors.secondaryContainer,
                                    contentColor = colors.onSecondaryContainer,
                                    onClick = onOpenNative,
                                )
                            )
                        }
                        if (database.isUsable && !isDefault) {
                            add(
                                DatabaseManagementVaultSecondaryAction(
                                    icon = Icons.Outlined.StarOutline,
                                    contentDescription = strings.get(R.string.mdbx_set_default),
                                    containerColor = innerTileBg,
                                    contentColor = colors.primary,
                                    onClick = onSetDefault,
                                )
                            )
                        }
                        add(
                            DatabaseManagementVaultSecondaryAction(
                                icon = Icons.Outlined.Delete,
                                contentDescription = strings.get(R.string.mdbx_delete),
                                containerColor = innerTileBg,
                                contentColor = colors.error,
                                rippleColor = colors.error,
                                onClick = onDelete,
                            )
                        )
                    }
                    DatabaseManagementVaultActionBar(
                        primaryLabel = primaryLabel,
                        primaryIcon = primaryIcon,
                        onPrimaryClick = primaryOnClick,
                        secondaryActions = secondaryActions,
                        primaryEnabled = primaryEnabled,
                        primaryBusy = primaryBusy,
                        modifier = Modifier.databaseManagementStaggerEntrance(motion, stage = 0),
                    )

                    // Stage 1: Inline Alert Banners for Conflicts / Health / Legacy
                    val hasAlertBanner = conflictCount > 0 || healthIssueCount > 0 || !database.isUsable
                    if (conflictCount > 0) {
                        DatabaseManagementAlertBanner(
                            title = strings.get(R.string.mdbx_ui_manager_conflicts_title),
                            supporting = strings.get(R.string.mdbx_conflict_count_short, conflictCount),
                            icon = Icons.AutoMirrored.Filled.CallMerge,
                            onClick = onOpenConflicts,
                            modifier = Modifier.databaseManagementStaggerEntrance(motion, stage = 1),
                        )
                    } else if (healthIssueCount > 0) {
                        DatabaseManagementAlertBanner(
                            title = strings.get(R.string.mdbx_ui_manager_health_title),
                            supporting = strings.get(R.string.mdbx_health_issues_short, healthIssueCount),
                            icon = Icons.Default.Warning,
                            onClick = onOpenHealth,
                            modifier = Modifier.databaseManagementStaggerEntrance(motion, stage = 1),
                        )
                    } else if (!database.isUsable) {
                        DatabaseManagementAlertBanner(
                            title = strings.get(
                                if (database.isUnsupportedGlitter) R.string.mdbx_client_mode_unsupported_title
                                else R.string.mdbx_legacy_unavailable_title
                            ),
                            supporting = strings.get(
                                if (database.isUnsupportedGlitter) R.string.mdbx_client_mode_unsupported
                                else R.string.mdbx_legacy_unavailable_description
                            ),
                            icon = Icons.Default.Warning,
                            onClick = onOpenDetails,
                            modifier = Modifier.databaseManagementStaggerEntrance(motion, stage = 1),
                        )
                    }

                    // Stage 2: Elevated Inner Grouped Menu Rows
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .databaseManagementStaggerEntrance(motion, stage = if (hasAlertBanner) 2 else 1),
                        verticalArrangement = Arrangement.spacedBy(DatabaseManagementGroupSpacing),
                    ) {
                        val showQuickHistory = supportsSnapshots || supportsHistory
                        DatabaseManagementInnerMenuRow(
                            title = strings.get(R.string.mdbx_ui_database_information),
                            icon = Icons.Outlined.Info,
                            supporting = diagnostics?.let {
                                "${it.entryCount} / ${it.folderCount} · ${formatBytes(it.fileSizeBytes)}"
                            },
                            first = true,
                            last = !showQuickHistory,
                            accentIcon = true,
                            containerColor = innerTileBg,
                            onClick = onOpenDetails,
                        )
                        if (supportsSnapshots) {
                            DatabaseManagementInnerMenuRow(
                                title = strings.get(R.string.mdbx_ui_object_snapshot),
                                icon = Icons.Outlined.Restore,
                                trailingBadge = diagnostics?.snapshotCount?.takeIf { it > 0 }?.toString(),
                                first = false,
                                last = !supportsHistory,
                                containerColor = innerTileBg,
                                onClick = onOpenSnapshots,
                            )
                        }
                        if (supportsHistory) {
                            DatabaseManagementInnerMenuRow(
                                title = strings.get(R.string.mdbx_ui_manager_history_title),
                                icon = Icons.Outlined.History,
                                trailingBadge = diagnostics?.commitCount?.takeIf { it > 0 }?.toString(),
                                first = false,
                                last = true,
                                containerColor = innerTileBg,
                                onClick = onOpenCommitHistory,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MdbxManagerHubPage(
    localCount: Int,
    webDavCount: Int,
    oneDriveCount: Int,
    onOpenLocal: () -> Unit,
    onOpenWebDav: () -> Unit,
    onOpenOneDrive: () -> Unit
) {
    val strings = rememberScreenStrings()
    val colors = MaterialTheme.colorScheme
    val totalCount = localCount + webDavCount + oneDriveCount
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                DatabaseManagementHubSummaryCard(
                    icon = Icons.Default.Storage,
                    headline = stringResource(R.string.mdbx_ui_database_count, totalCount),
                    subtitle = "MDBX 2",
                )
            }
            item {
                MdbxActionGroup(
                    title = strings.get(R.string.storage_location),
                    actions = listOf(
                        MdbxAction(
                            icon = Icons.Default.Storage,
                            title = strings.get(R.string.mdbx_ui_local_databases),
                            onClick = onOpenLocal,
                            subtitle = strings.get(R.string.mdbx_ui_database_count, localCount),
                            trailingBadge = localCount.takeIf { it > 0 }?.toString(),
                            iconContainerColor = colors.primaryContainer.copy(alpha = 0.78f),
                        ),
                        MdbxAction(
                            icon = Icons.Default.CloudSync,
                            title = "WebDAV",
                            onClick = onOpenWebDav,
                            subtitle = strings.get(R.string.mdbx_ui_database_count, webDavCount),
                            trailingBadge = webDavCount.takeIf { it > 0 }?.toString(),
                            iconContainerColor = colors.secondaryContainer.copy(alpha = 0.82f),
                        ),
                        MdbxAction(
                            icon = Icons.Default.Cloud,
                            title = "OneDrive",
                            onClick = onOpenOneDrive,
                            subtitle = strings.get(R.string.mdbx_ui_database_count, oneDriveCount),
                            trailingBadge = oneDriveCount.takeIf { it > 0 }?.toString(),
                            iconContainerColor = colors.tertiaryContainer.copy(alpha = 0.78f),
                        )
                    )
                )
            }
        }
    }
}

@Composable
internal fun MdbxSourceManagementPage(
    source: MdbxManagerSource,
    databases: List<LocalMdbxDatabase>,
    conflictCounts: Map<Long, Int>,
    diagnostics: Map<Long, MdbxVaultDiagnostics>,
    onCreateClick: () -> Unit,
    onOpenClick: () -> Unit,
    onOpenDatabase: (LocalMdbxDatabase) -> Unit,
    gridState: LazyGridState = rememberLazyGridState(),
    onReorder: suspend (List<Long>) -> Unit = {},
) {
    val minimumTileWidth = 156.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    val tileMetrics = rememberDatabaseManagementTileMetrics()
    Column(modifier = Modifier.fillMaxSize()) {
        if (databases.isEmpty()) {
            MdbxSourceEmptyState(source, Modifier.weight(1f))
        } else {
            DatabaseManagementReorderableGrid(
                databases, LocalMdbxDatabase::id, gridState, "mdbx_database_grid", onReorder,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { db, modifier, dragging ->
                MdbxVaultTile(
                    database = db,
                    isDefault = db.isDefault && db.isUsable,
                    conflictCount = conflictCounts[db.id] ?: 0,
                    diagnostics = diagnostics[db.id],
                    metrics = tileMetrics,
                    onOpen = { if (!dragging) onOpenDatabase(db) },
                    modifier = modifier,
                )
            }
        }
        MdbxCreateOpenActions(onCreateClick = onCreateClick, onOpenClick = onOpenClick)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MdbxSourceEmptyState(source: MdbxManagerSource, modifier: Modifier = Modifier) {
    val strings = rememberScreenStrings()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        MdbxCard(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    modifier = Modifier.size(64.dp),
                    shape = MaterialShapes.Cookie7Sided.toShape(),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when (source) {
                                MdbxManagerSource.LOCAL -> Icons.Default.Storage
                                MdbxManagerSource.WEBDAV -> Icons.Default.CloudSync
                                MdbxManagerSource.ONEDRIVE -> Icons.Default.Cloud
                                MdbxManagerSource.GOOGLE_DRIVE -> Icons.Default.Cloud
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
                Text(
                    strings.get(
                        when (source) {
                            MdbxManagerSource.LOCAL -> R.string.mdbx_ui_local_databases_empty
                            MdbxManagerSource.WEBDAV -> R.string.mdbx_ui_webdav_databases_empty
                            MdbxManagerSource.ONEDRIVE -> R.string.mdbx_ui_onedrive_databases_empty
                            MdbxManagerSource.GOOGLE_DRIVE -> R.string.mdbx_no_vaults
                        }
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Text(
                    strings.get(
                        when (source) {
                            MdbxManagerSource.LOCAL -> R.string.mdbx_ui_local_empty_description
                            MdbxManagerSource.WEBDAV -> R.string.mdbx_ui_webdav_empty_description
                            MdbxManagerSource.ONEDRIVE -> R.string.mdbx_ui_onedrive_empty_description
                            MdbxManagerSource.GOOGLE_DRIVE -> R.string.drive_visible_files
                        }
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}

@Composable
internal fun MdbxVaultDetailPage(
    database: LocalMdbxDatabase,
    isDefault: Boolean,
    conflictCount: Int,
    diagnostics: MdbxVaultDiagnostics?,
    onSync: () -> Unit,
    onShowConflicts: () -> Unit,
    onShowHealth: () -> Unit,
    onShowSnapshots: () -> Unit,
    onShowCommitHistory: () -> Unit,
    onShowAttachments: () -> Unit,
    onShowMaintenance: () -> Unit,
    onMigrate: (() -> Unit)?,
    onSetDefault: () -> Unit,
    onDelete: () -> Unit,
    onShowNative: (() -> Unit)? = null,
    onResumeImport: (() -> Unit)? = null,
    importBusy: Boolean = false,
    onCompleteBackup: (() -> Unit)? = null,
    backupBusy: Boolean = false,
) {
    val strings = rememberScreenStrings()
    val context = LocalContext.current
    if (!database.isUsable) {
        MdbxLegacyUnavailablePage(database, onMigrate, onDelete)
        return
    }
    val supportsSync = database.supports(MdbxCapability.REMOTE_SYNC)
    val supportsConflicts = database.supports(MdbxCapability.CONFLICTS)
    val supportsSnapshots = database.supports(MdbxCapability.SNAPSHOTS)
    val supportsHistory = database.supports(MdbxCapability.DELTA_HISTORY)
    val healthIssueCount = diagnostics?.healthIssueCount ?: 0

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                if (database.sourceTypeEnum == MdbxSourceType.REMOTE_WEBDAV) {
                    WebDavSourcePermission(database.sourceId) { db, id -> db.mdbxRemoteSourceDao().getSourceById(id)?.baseUrl }
                }
                MdbxSyncOverview(database, isDefault, diagnostics, supportsSync, onSync)
            }
            item {
                MdbxActionGroup(buildList {
                    if (supportsConflicts) add(
                        MdbxAction(
                            icon = Icons.AutoMirrored.Filled.CallMerge,
                            title = strings.get(R.string.mdbx_ui_manager_conflicts_title),
                            subtitle = if (conflictCount > 0) strings.get(R.string.mdbx_conflict_count_short, conflictCount)
                            else strings.get(R.string.mdbx_no_conflicts_short),
                            warning = conflictCount > 0,
                            trailingBadge = conflictCount.takeIf { it > 0 }?.toString(),
                            onClick = onShowConflicts
                        )
                    )
                    add(
                        MdbxAction(
                            icon = if (healthIssueCount > 0) Icons.Default.Warning else Icons.Default.Security,
                            title = strings.get(R.string.mdbx_ui_manager_health_title),
                            subtitle = when {
                                diagnostics == null -> strings.get(R.string.mdbx_status_loading)
                                healthIssueCount > 0 -> strings.get(R.string.mdbx_health_issues_short, healthIssueCount)
                                else -> strings.get(R.string.mdbx_health_ok_short)
                            },
                            warning = healthIssueCount > 0,
                            trailingBadge = healthIssueCount.takeIf { it > 0 }?.toString(),
                            onClick = onShowHealth
                        )
                    )
                })
            }
            item {
                MdbxActionGroup(title = strings.get(R.string.settings_data_management), actions = buildList {
                    if (onCompleteBackup != null && database.engineTypeEnum == MdbxEngineType.RUST_MDBX2) add(
                        MdbxAction(
                            icon = Icons.Default.Download,
                            title = strings.get(R.string.webdav_backup_now),
                            subtitle = if (backupBusy) strings.get(R.string.webdav_backup_in_progress) else null,
                            enabled = !backupBusy,
                            busy = backupBusy,
                            onClick = onCompleteBackup
                        )
                    )
                    if (onResumeImport != null) add(
                        MdbxAction(
                            icon = Icons.Default.Restore,
                            title = strings.get(R.string.import_data),
                            subtitle = strings.get(if (importBusy) R.string.mdbx_status_loading else R.string.retry),
                            enabled = !importBusy,
                            busy = importBusy,
                            onClick = onResumeImport
                        )
                    )
                    if (onShowNative != null && database.engineTypeEnum == MdbxEngineType.RUST_MDBX2) add(
                        MdbxAction(
                            icon = Icons.Default.Folder,
                            title = strings.get(R.string.mdbx_native_title),
                            subtitle = strings.get(R.string.mdbx_native_summary),
                            onClick = onShowNative
                        )
                    )
                    if (supportsSnapshots) add(
                        MdbxAction(
                            icon = Icons.Default.Restore,
                            title = strings.get(R.string.mdbx_ui_object_snapshot),
                            subtitle = diagnostics?.let { strings.get(R.string.mdbx_ui_snapshots_saved_count, it.snapshotCount) },
                            trailingBadge = diagnostics?.snapshotCount?.takeIf { it > 0 }?.toString(),
                            onClick = onShowSnapshots
                        )
                    )
                    if (supportsHistory) add(
                        MdbxAction(
                            icon = Icons.Default.History,
                            title = strings.get(R.string.mdbx_ui_manager_history_title),
                            subtitle = diagnostics?.let { strings.get(R.string.mdbx_ui_history_record_count, it.commitCount) },
                            trailingBadge = diagnostics?.commitCount?.takeIf { it > 0 }?.toString(),
                            onClick = onShowCommitHistory
                        )
                    )
                    add(
                        MdbxAction(
                            icon = Icons.Default.Folder,
                            title = strings.get(R.string.mdbx_status_attachments),
                            subtitle = diagnostics?.let {
                                strings.get(R.string.mdbx_ui_attachment_count_and_size, it.attachmentCount, formatBytes(it.storedAttachmentBytes))
                            },
                            onClick = onShowAttachments
                        )
                    )
                })
            }
            item {
                MdbxExpandableSection(
                    title = strings.get(R.string.advanced_options),
                    subtitle = database.engineTypeEnum.displayName()
                ) {
                    MdbxActionGroup(
                        listOf(
                            MdbxAction(
                                Icons.Default.Speed,
                                strings.get(R.string.mdbx_ui_manager_maintenance_title),
                                onShowMaintenance
                            )
                        )
                    )
                    Text(
                        strings.get(R.string.mdbx_ui_technical_details),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    DiagnosticLine(Icons.Default.Folder, strings.get(R.string.storage_location), database.displayPath(context, strings))
                    diagnostics?.let { diagnostic ->
                        DiagnosticLine(Icons.Default.Security, strings.get(R.string.mdbx_compatibility_label), mdbxCompatibilityValue(diagnostic, database))
                        DiagnosticLine(Icons.Default.Info, strings.get(R.string.mdbx_file_size_label), formatBytes(diagnostic.fileSizeBytes))
                        DiagnosticLine(Icons.Default.Storage, strings.get(R.string.mdbx_ui_client), diagnostic.currentDeviceId ?: "–")
                        DiagnosticLine(Icons.Default.Folder, strings.get(R.string.mdbx_ui_entries_and_folders), "${diagnostic.entryCount} / ${diagnostic.folderCount}")
                    }
                    MdbxDetailActionList(isDefault, onMigrate, onSetDefault, onDelete)
                }
            }
        }
    }
}

@Composable
internal fun MdbxLegacyUnavailablePage(
    database: LocalMdbxDatabase,
    onMigrate: (() -> Unit)?,
    onDelete: () -> Unit
) {
    val strings = rememberScreenStrings()
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("mdbx_legacy_unavailable"),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            MdbxDetailHeroCard(
                icon = Icons.Default.Warning,
                title = strings.get(if (database.isUnsupportedGlitter) R.string.mdbx_client_mode_unsupported_title else R.string.mdbx_legacy_unavailable_title),
                subtitle = strings.get(if (database.isUnsupportedGlitter) R.string.mdbx_client_mode_unsupported else R.string.mdbx_legacy_unavailable_description),
                warning = true
            )
        }
        item {
            MdbxActionGroup(buildList {
                onMigrate?.let { action ->
                    add(MdbxAction(
                        icon = Icons.Default.SwapHoriz,
                        title = strings.get(R.string.mdbx_legacy_upgrade_action),
                        onClick = action
                    ))
                }
            })
        }
        if (database.isRemoteSource() && !database.isUnsupportedGlitter) {
            item {
                Text(strings.get(R.string.mdbx_legacy_remote_copy_warning),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            DiagnosticLine(Icons.Default.Folder, strings.get(R.string.storage_location), database.displayPath(context, strings))
        }
        item {
            MdbxActionGroup(listOf(MdbxAction(
                icon = Icons.Default.Delete,
                title = strings.get(R.string.mdbx_delete),
                onClick = onDelete,
                warning = true,
                showChevron = false
            )))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MdbxSyncOverview(
    database: LocalMdbxDatabase,
    isDefault: Boolean,
    diagnostics: MdbxVaultDiagnostics?,
    allowSync: Boolean,
    onSync: () -> Unit
) {
    val strings = rememberScreenStrings()
    val context = LocalContext.current
    val preferences = remember(context) { MdbxAutoSyncPreferences(context) }
    var automatic by remember(database.id) { mutableStateOf(preferences.isEnabled(database.id)) }
    var savingPreference by remember(database.id) { mutableStateOf(false) }
    val syncScope = rememberCoroutineScope()
    val status = database.lastSyncStatus
    val syncing = status == MdbxSyncStatus.SYNCING.name
    val syncProblem = status == MdbxSyncStatus.FAILED.name || status == MdbxSyncStatus.CONFLICT.name
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MdbxCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = databaseManagementTintedCardSurfaceColor(
                    warning = syncProblem,
                    emphasized = isDefault,
                ),
            ),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MdbxIconBadge(
                        icon = sourceIcon(database),
                        tint = if (syncProblem) colors.onErrorContainer else colors.onPrimaryContainer,
                        containerColor = if (syncProblem) colors.errorContainer else colors.primaryContainer.copy(alpha = 0.88f),
                        expressiveShape = if (syncProblem) MaterialShapes.SoftBurst.toShape() else MaterialShapes.Cookie6Sided.toShape(),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            database.name,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            mdbxSourceLabel(strings, database),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    if (isDefault) {
                        Surface(
                            shape = CircleShape,
                            color = colors.primaryContainer,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Star,
                                    contentDescription = stringResource(R.string.mdbx_default_badge),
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
                        warning = syncProblem,
                        emphasized = isDefault,
                    ),
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        val stacked = maxWidth / LocalDensity.current.fontScale < 280.dp
                        val statusContent: @Composable () -> Unit = {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (syncing) {
                                        DatabaseManagementExpressiveSpinner(
                                            color = colors.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    } else {
                                        Icon(
                                            when {
                                                syncProblem -> Icons.Default.Warning
                                                database.isRemoteSource() -> Icons.Default.CloudSync
                                                else -> Icons.Default.CheckCircle
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = if (syncProblem) colors.error else colors.primary
                                        )
                                    }
                                    Text(
                                        strings.get(mdbxSyncStatusLabel(status)),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (syncProblem) colors.error else colors.onSurface
                                    )
                                }
                                database.lastSyncedAt?.let { time ->
                                    Text(
                                        strings.get(R.string.sync_last_sync, formatMdbxHistoryTime(Instant.ofEpochMilli(time).toString())),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        val syncAction: @Composable () -> Unit = {
                            FilledTonalButton(
                                onClick = onSync,
                                enabled = !syncing,
                                shapes = ButtonDefaults.shapes(),
                                modifier = (if (stacked) Modifier.fillMaxWidth() else Modifier).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.get(R.string.mdbx_sync_status_label), fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (stacked) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                statusContent()
                                if (allowSync) syncAction()
                            }
                        } else {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) { statusContent() }
                                if (allowSync) syncAction()
                            }
                        }
                    }
                }
                if (syncing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                val error = database.lastSyncError
                if (!error.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                        shape = MdbxFieldShape,
                        color = colors.errorContainer.copy(alpha = 0.65f),
                    ) {
                        Text(
                            error,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onErrorContainer,
                        )
                    }
                }
                if (diagnostics?.isReadable == false) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                        shape = MdbxFieldShape,
                        color = colors.errorContainer.copy(alpha = 0.65f),
                    ) {
                        Text(
                            diagnostics.unavailableReason ?: strings.get(R.string.mdbx_unavailable_local_copy),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onErrorContainer,
                        )
                    }
                }
            }
        }
        if (database.isRemoteSource()) {
            DatabaseManagementSwitchRow(
                title = strings.get(R.string.mdbx_auto_sync_title),
                icon = Icons.Default.CloudSync,
                supporting = strings.get(if (automatic) R.string.mdbx_auto_sync_enabled_hint else R.string.mdbx_auto_sync_manual_hint),
                checked = automatic,
                enabled = !savingPreference,
                onCheckedChange = { enabled ->
                    savingPreference = true
                    syncScope.launch(start = CoroutineStart.UNDISPATCHED) {
                        val saved = withContext(NonCancellable + Dispatchers.IO) {
                            val committed = preferences.setEnabled(database.id, enabled)
                            if (committed && enabled) MdbxAutoSyncWorker.recover(context, database, visible = true)
                            committed
                        }
                        savingPreference = false
                        if (saved) {
                            automatic = enabled
                        } else {
                            android.widget.Toast.makeText(context, R.string.save_failed, android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun MdbxDetailActionList(
    isDefault: Boolean,
    onMigrate: (() -> Unit)?,
    onSetDefault: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = rememberScreenStrings()
    MdbxActionGroup(buildList {
        if (!isDefault) add(MdbxAction(Icons.Default.Star, strings.get(R.string.mdbx_set_default), onSetDefault, showChevron = false))
        onMigrate?.let { add(MdbxAction(Icons.Default.SwapHoriz, strings.get(R.string.mdbx_ui_migrate_to_mdbx2), it)) }
        add(MdbxAction(Icons.Default.Delete, strings.get(R.string.mdbx_delete), onDelete, warning = true, showChevron = false))
    })
}

@Composable
internal fun MdbxConflictPage(
    state: MdbxViewModel.MdbxConflictDialogState.Visible?,
    databaseName: String,
    onResolve: (String, MdbxConflictResolution) -> Unit
) {
    val strings = rememberScreenStrings()
    var selectedConflictId by rememberSaveable(state?.databaseId ?: -1L) { mutableStateOf<String?>(null) }
    val selectedConflict = state?.conflicts?.firstOrNull { it.conflictId == selectedConflictId }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(MdbxGroupSpacing)
    ) {
        item {
            if (selectedConflict != null) {
                TextButton(onClick = { selectedConflictId = null }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.get(R.string.mdbx_ui_back_to_conflicts))
                }
            } else {
                val visibleConflictCount = state?.conflicts?.size ?: 0
                MdbxDetailHeroCard(
                    icon = if (visibleConflictCount > 0) {
                        Icons.AutoMirrored.Filled.CallMerge
                    } else {
                        Icons.Default.CheckCircle
                    },
                    title = when {
                        state == null || state.isLoading -> strings.get(R.string.mdbx_ui_conflicts_loading)
                        visibleConflictCount > 0 -> strings.get(R.string.mdbx_ui_conflicts_pending_count, visibleConflictCount)
                        else -> strings.get(R.string.mdbx_ui_conflicts_none)
                    },
                    subtitle = when {
                        state == null || state.isLoading -> strings.get(R.string.mdbx_ui_conflicts_checking_branches, state?.databaseName ?: databaseName)
                        visibleConflictCount > 0 -> strings.get(R.string.mdbx_ui_conflicts_review_description)
                        else -> strings.get(R.string.mdbx_ui_conflicts_branches_consistent, state.databaseName)
                    },
                    warning = visibleConflictCount > 0
                )
            }
        }
        if (state == null || state.isLoading) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }
        if (selectedConflict != null) {
            item {
                ConflictDiffDetail(
                    conflict = selectedConflict,
                    enabled = !state.isLoading,
                    onResolve = onResolve
                )
            }
        } else if (state != null && state.conflicts.isNotEmpty()) {
            itemsIndexed(items = state.conflicts, key = { _, conflict -> conflict.conflictId }) { index, conflict ->
                ConflictSummaryRow(
                    conflict = conflict,
                    index = index,
                    count = state.conflicts.size,
                    onOpen = { selectedConflictId = conflict.conflictId }
                )
            }
        }
    }
}

@Composable
private fun ConflictSummaryRow(conflict: MdbxConflictSummary, index: Int, count: Int, onOpen: () -> Unit) {
    val strings = rememberScreenStrings()
    MdbxActionRow(MdbxAction(
        icon = Icons.AutoMirrored.Filled.CallMerge,
        title = conflict.localTitle?.takeIf { it.isNotBlank() }
            ?: conflict.incomingTitle?.takeIf { it.isNotBlank() }
            ?: "${objectTypeLabel(strings, conflict.objectType)} · ${shortId(conflict.objectId)}",
        subtitle = objectTypeLabel(strings, conflict.objectType) + " · " + formatMdbxHistoryTime(conflict.createdAt),
        warning = true,
        onClick = onOpen
    ), index = index, count = count)
}

@Composable
internal fun ConflictDiffDetail(
    conflict: MdbxConflictSummary,
    enabled: Boolean,
    onResolve: (String, MdbxConflictResolution) -> Unit
) {
    val strings = rememberScreenStrings()
    var pendingChoice by remember(conflict.conflictId) { mutableStateOf<MdbxConflictResolution?>(null) }
    val choice = pendingChoice
    if (choice != null) {
        val label = stringResource(if (choice == MdbxConflictResolution.LOCAL_WINS)
            R.string.mdbx_conflict_local_wins else R.string.mdbx_conflict_incoming_wins)
        AlertDialog(
            onDismissRequest = { pendingChoice = null },
            title = { Text(label) },
            text = { Text(stringResource(R.string.mdbx_conflict_choice_effect)) },
            confirmButton = {
                TextButton(enabled = enabled, onClick = {
                    pendingChoice = null
                    onResolve(conflict.conflictId, choice)
                }) { Text(stringResource(R.string.mdbx_conflict_confirm_choice)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingChoice = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MdbxDetailHeroCard(
            icon = Icons.AutoMirrored.Filled.CallMerge,
            title = strings.get(R.string.mdbx_ui_conflict_details),
            subtitle = strings.get(R.string.mdbx_ui_conflicts_review_description),
            warning = true
        )
        if (conflict.localPayloadPreview == null && conflict.incomingPayloadPreview == null &&
            conflict.localTitle == null && conflict.incomingTitle == null) {
            MdbxCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(objectTypeLabel(strings, conflict.objectType), style = MaterialTheme.typography.titleSmall)
                    TechnicalInfoLine(strings.get(R.string.mdbx_ui_conflicting_fields), conflict.conflictingFields)
                    Text(stringResource(R.string.mdbx_conflict_values_unavailable), style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            MdbxExpandableSection(title = stringResource(R.string.mdbx_conflict_show_values)) {
                FieldDiffPanel(title = "", subtitle = "", changes = conflict.toFieldChanges(strings))
            }
        }
        MdbxCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.mdbx_conflict_version_help), style = MaterialTheme.typography.bodyMedium)
                FilledTonalButton(
                    onClick = { pendingChoice = MdbxConflictResolution.LOCAL_WINS },
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) { Text(stringResource(R.string.mdbx_conflict_local_wins)) }
                FilledTonalButton(
                    onClick = { pendingChoice = MdbxConflictResolution.INCOMING_WINS },
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) { Text(stringResource(R.string.mdbx_conflict_incoming_wins)) }
            }
        }
        MdbxExpandableSection(title = strings.get(R.string.mdbx_ui_technical_details)) {
            MdbxTechnicalParameters(listOf(
                "conflictId" to conflict.conflictId,
                "objectType" to conflict.objectType,
                "objectId" to conflict.objectId,
                "baseCommitId" to conflict.baseCommitId,
                "localCommitId" to conflict.localCommitId,
                "incomingCommitId" to conflict.incomingCommitId,
                "conflictingFields" to conflict.conflictingFields,
                "createdAt" to conflict.createdAt
            ))
        }
    }
}

@Composable
internal fun MdbxSnapshotPage(
    state: MdbxViewModel.MdbxDeltaDialogState.Visible?,
    engineAlwaysCreatesFullSnapshots: Boolean,
    onShowDiff: (String) -> Unit,
    onShowSnapshotStructure: (String) -> Unit,
    onCreateSnapshot: (
        String,
        Boolean,
        (MdbxViewModel.MdbxSnapshotCreateOutcome) -> Unit
    ) -> Unit,
    onDeleteSnapshot: (String) -> Unit,
    onRevertSnapshot: (String) -> Unit,
    onPruneAutomaticSnapshots: () -> Unit
) {
    val strings = rememberScreenStrings()
    var snapshotName by rememberSaveable(state?.databaseId ?: -1L) { mutableStateOf("") }
    var fullSnapshot by rememberSaveable(state?.databaseId ?: -1L) { mutableStateOf(false) }
    var pendingRevertSnapshot by remember { mutableStateOf<MdbxSnapshotSummary?>(null) }
    var pendingDeleteSnapshot by remember { mutableStateOf<MdbxSnapshotSummary?>(null) }
    var pendingNoChangesSnapshotRequest by remember(state?.databaseId) {
        mutableStateOf<String?>(null)
    }
    var showPruneAutomaticConfirmation by remember { mutableStateOf(false) }
    val manualSnapshots = state?.snapshots?.filterNot { it.autoPrune }.orEmpty()
    val automaticSnapshots = state?.snapshots?.filter { it.autoPrune }.orEmpty()

    pendingRevertSnapshot?.let { snapshot ->
        AlertDialog(
            onDismissRequest = { pendingRevertSnapshot = null },
            icon = { Icon(Icons.Default.Restore, contentDescription = null) },
            title = { Text(strings.get(R.string.mdbx_ui_snapshot_restore_title)) },
            text = {
                Text(
                    strings.get(R.string.mdbx_ui_snapshot_restore_state, snapshot.displayName(strings))
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRevertSnapshot = null
                        onRevertSnapshot(snapshot.snapshotId)
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(strings.get(R.string.mdbx_ui_snapshot_restore_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRevertSnapshot = null }) {
                    Text(strings.get(R.string.cancel))
                }
            }
        )
    }

    pendingDeleteSnapshot?.let { snapshot ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSnapshot = null },
            icon = { Icon(Icons.Default.Delete, contentDescription = null) },
            title = { Text(strings.get(R.string.mdbx_ui_snapshot_delete_title)) },
            text = {
                Text(strings.get(R.string.mdbx_ui_snapshot_delete_description, snapshot.displayName(strings)))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteSnapshot = null
                        onDeleteSnapshot(snapshot.snapshotId)
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(strings.get(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSnapshot = null }) {
                    Text(strings.get(R.string.cancel))
                }
            }
        )
    }

    if (showPruneAutomaticConfirmation) {
        AlertDialog(
            onDismissRequest = { showPruneAutomaticConfirmation = false },
            icon = { Icon(Icons.Default.Delete, contentDescription = null) },
            title = { Text(strings.get(R.string.mdbx_ui_snapshot_prune_title)) },
            text = {
                Text(strings.get(R.string.mdbx_ui_snapshot_prune_description, automaticSnapshots.size))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPruneAutomaticConfirmation = false
                        onPruneAutomaticSnapshots()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(strings.get(R.string.mdbx_ui_snapshot_prune_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPruneAutomaticConfirmation = false }) {
                    Text(strings.get(R.string.cancel))
                }
            }
        )
    }

    pendingNoChangesSnapshotRequest?.let { pendingName ->
        AlertDialog(
            onDismissRequest = { pendingNoChangesSnapshotRequest = null },
            icon = { Icon(Icons.Default.Info, contentDescription = null) },
            title = { Text(stringResource(R.string.mdbx_snapshot_no_changes_title)) },
            text = { Text(stringResource(R.string.mdbx_snapshot_no_changes_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingNoChangesSnapshotRequest = null
                        onCreateSnapshot(pendingName, true) { outcome ->
                            if (outcome is MdbxViewModel.MdbxSnapshotCreateOutcome.Created) {
                                snapshotName = ""
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.mdbx_snapshot_create_full_anyway))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingNoChangesSnapshotRequest = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(
            if (state?.selectedDiffCommitId == null) MdbxGroupSpacing else 12.dp
        )
    ) {
        if (
            state == null ||
            state.isLoading ||
            state.isDiffLoading ||
            state.isSnapshotLoading
        ) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }
        state?.let { visibleState ->
            val selectedCommitId = visibleState.selectedDiffCommitId
            if (selectedCommitId != null) {
                item {
                    CommitDetailHeader(
                        commitId = selectedCommitId,
                        delta = visibleState.deltas.firstOrNull { it.commitId == selectedCommitId },
                        diffItems = visibleState.diffItems
                    )
                }
                if (visibleState.diffError != null && !visibleState.isDiffLoading) {
                    item { CommitDiffErrorCard(visibleState.diffError) }
                } else if (visibleState.diffItems.isEmpty() && !visibleState.isDiffLoading) {
                    item {
                        CommitEventExplanationCard(
                            presentation = visibleState.deltas
                                .firstOrNull { it.commitId == selectedCommitId }
                                ?.toHistoryPresentation(strings),
                            commitId = selectedCommitId
                        )
                    }
                } else {
                    items(
                        items = visibleState.diffItems,
                        key = { diff -> "snapshot-diff:${diff.objectType}:${diff.objectId}" }
                    ) { diff ->
                        CommitObjectChangeCard(diff)
                    }
                }
                item {
                    CommitTechnicalInfoCard(
                        commitId = selectedCommitId,
                        delta = visibleState.deltas.firstOrNull { it.commitId == selectedCommitId }
                    )
                }
            } else {
                item {
                    SnapshotCreationCard(
                        snapshotName = snapshotName,
                        onSnapshotNameChange = { snapshotName = it },
                        fullSnapshot = fullSnapshot,
                        onFullSnapshotChange = { fullSnapshot = it },
                        engineAlwaysCreatesFullSnapshots = engineAlwaysCreatesFullSnapshots,
                        enabled = !visibleState.isLoading && !visibleState.isSnapshotLoading,
                        onCreateSnapshot = {
                            val requestedName = snapshotName
                            onCreateSnapshot(requestedName, fullSnapshot) { outcome ->
                                when (outcome) {
                                    is MdbxViewModel.MdbxSnapshotCreateOutcome.Created -> {
                                        snapshotName = ""
                                    }
                                    MdbxViewModel.MdbxSnapshotCreateOutcome.NoChanges -> {
                                        pendingNoChangesSnapshotRequest = requestedName
                                    }
                                    is MdbxViewModel.MdbxSnapshotCreateOutcome.Failed -> Unit
                                }
                            }
                        }
                    )
                }
                item {
                    SnapshotListHeader(
                        manualSnapshotCount = manualSnapshots.size,
                        automaticSnapshotCount = automaticSnapshots.size,
                        enabled = !visibleState.isLoading && !visibleState.isSnapshotLoading,
                        onPruneAutomaticSnapshots = { showPruneAutomaticConfirmation = true }
                    )
                }
                if (visibleState.snapshots.isEmpty() && !visibleState.isSnapshotLoading) {
                    item { SnapshotEmptyState() }
                } else {
                    itemsIndexed(
                        items = visibleState.snapshots.take(30),
                        key = { _, snapshot -> snapshot.snapshotId }
                    ) { index, snapshot ->
                        SnapshotRow(
                            snapshot = snapshot,
                            index = index,
                            count = minOf(30, visibleState.snapshots.size),
                            enabled = !visibleState.isLoading && !visibleState.isSnapshotLoading,
                            onShowDiff = { onShowDiff(snapshot.baseCommitId) },
                            onOpenStructure = { onShowSnapshotStructure(snapshot.snapshotId) },
                            onDelete = { pendingDeleteSnapshot = snapshot },
                            onRevert = { pendingRevertSnapshot = snapshot }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MdbxCommitHistoryPage(
    state: MdbxViewModel.MdbxDeltaDialogState.Visible?,
    onShowDiff: (String) -> Unit,
    onRevert: (String) -> Unit
) {
    val strings = rememberScreenStrings()
    var pendingRevert by remember { mutableStateOf<MdbxDeltaSummary?>(null) }
    var expandedGroups by remember { mutableStateOf<Set<ObjectChangeKind>>(emptySet()) }
    val selectedCommitId = state?.selectedDiffCommitId
    val selectedDelta = remember(state?.deltas, selectedCommitId) {
        state?.deltas?.firstOrNull { it.commitId == selectedCommitId }
    }
    val groupedDiffs = remember(state?.diffItems) {
        state?.diffItems.orEmpty()
            .groupBy(MdbxCommitDiff::objectChangeKind)
            .toSortedMap(compareBy { it.sortOrder })
    }

    LaunchedEffect(selectedCommitId, state?.isDiffLoading, groupedDiffs.keys) {
        if (selectedCommitId == null || state?.isDiffLoading == true) {
            expandedGroups = emptySet()
        } else if (state?.diffItems.orEmpty().size <= AUTO_EXPAND_COMMIT_OBJECT_LIMIT) {
            expandedGroups = groupedDiffs.keys
        }
    }

    pendingRevert?.let { delta ->
        val presentation = delta.toHistoryPresentation(strings)
        AlertDialog(
            onDismissRequest = { pendingRevert = null },
            icon = { Icon(Icons.Default.Restore, contentDescription = null) },
            title = { Text(strings.get(R.string.mdbx_ui_history_revert_title)) },
            text = {
                Text(
                    strings.get(R.string.mdbx_ui_history_revert_objects, presentation.objectCount)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRevert = null
                        onRevert(delta.commitId)
                    }
                ) {
                    Text(strings.get(R.string.mdbx_ui_history_revert_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRevert = null }) {
                    Text(strings.get(R.string.cancel))
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(if (selectedCommitId == null) MdbxGroupSpacing else 12.dp)
    ) {
        if (state == null || state.isLoading) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }
        state?.let { visibleState ->
            if (selectedCommitId != null) {
                item {
                    CommitDetailHeader(
                        commitId = selectedCommitId,
                        delta = selectedDelta,
                        diffItems = visibleState.diffItems
                    )
                }
                if (visibleState.isDiffLoading) {
                    item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
                } else if (visibleState.diffError != null) {
                    item { CommitDiffErrorCard(visibleState.diffError) }
                } else if (visibleState.diffItems.isEmpty()) {
                    item {
                        CommitEventExplanationCard(
                            presentation = selectedDelta?.toHistoryPresentation(strings),
                            commitId = selectedCommitId
                        )
                    }
                } else {
                    groupedDiffs.forEach { (kind, diffs) ->
                        val expanded = kind in expandedGroups
                        item(key = "group-${kind.name}") {
                            CommitChangeGroupHeader(
                                kind = kind,
                                count = diffs.size,
                                expanded = expanded,
                                onToggle = {
                                    expandedGroups = if (expanded) {
                                        expandedGroups - kind
                                    } else {
                                        expandedGroups + kind
                                    }
                                }
                            )
                        }
                        if (expanded) {
                            items(
                                items = diffs,
                                key = { diff -> "${kind.name}:${diff.objectType}:${diff.objectId}" }
                            ) { diff ->
                                CommitObjectChangeCard(diff)
                            }
                        }
                    }
                }
                item {
                    CommitTechnicalInfoCard(
                        commitId = selectedCommitId,
                        delta = selectedDelta
                    )
                }
                selectedDelta
                    ?.takeIf { it.toHistoryPresentation(strings).canRevert }
                    ?.let { revertableDelta ->
                        item {
                            FilledTonalButton(
                                onClick = { pendingRevert = revertableDelta },
                                shapes = ButtonDefaults.shapes(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Restore, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.get(R.string.mdbx_ui_history_revert_action))
                            }
                        }
                    }
            } else {
                item {
                    CommitHistoryListHeader(commitCount = visibleState.deltas.size)
                }
                if (visibleState.deltas.isEmpty() && !visibleState.isLoading) {
                    item { CommitHistoryEmptyState() }
                }
                itemsIndexed(items = visibleState.deltas, key = { _, delta -> delta.commitId }) { index, delta ->
                    DeltaRow(
                        delta = delta,
                        index = index,
                        count = visibleState.deltas.size,
                        onShowDiff = { onShowDiff(delta.commitId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CommitHistoryListHeader(commitCount: Int) {
    val strings = rememberScreenStrings()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, top = 4.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            strings.get(R.string.mdbx_ui_history_record_count, commitCount),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            strings.get(R.string.mdbx_ui_history_order_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CommitHistoryEmptyState() {
    val strings = rememberScreenStrings()
    MdbxCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    strings.get(R.string.mdbx_ui_history_empty),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    strings.get(R.string.mdbx_ui_history_empty_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun MdbxMaintenancePage(
    database: LocalMdbxDatabase,
    diagnostics: MdbxVaultDiagnostics?,
    allowSync: Boolean,
    allowPendingUpload: Boolean,
    onRefreshDiagnostics: () -> Unit,
    onSync: () -> Unit,
    onFlushPendingUpload: () -> Unit
) {
    val strings = rememberScreenStrings()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            MdbxDiagnosticOverviewCard(database = database, diagnostics = diagnostics)
        }

        item {
            MaintenanceActionPanel(
                allowSync = allowSync,
                allowPendingUpload = allowPendingUpload,
                onRefreshDiagnostics = onRefreshDiagnostics,
                onSync = onSync,
                onFlushPendingUpload = onFlushPendingUpload
            )
        }

        diagnostics?.let { diagnostic ->
            item {
                MdbxDiagnosticSection(title = strings.get(R.string.mdbx_ui_key_metrics)) {
                    DiagnosticLine(Icons.Default.Sync, strings.get(R.string.sync_status_pending_badge), diagnostic.pendingSyncCount.toString())
                    DiagnosticLine(Icons.AutoMirrored.Filled.CallMerge, strings.get(R.string.mdbx_ui_unresolved_conflicts), diagnostic.unresolvedConflictCount.toString())
                    DiagnosticLine(Icons.Default.History, strings.get(R.string.mdbx_ui_commits_and_snapshots), "${diagnostic.commitCount} / ${diagnostic.snapshotCount}")
                    DiagnosticLine(Icons.Default.Folder, strings.get(R.string.mdbx_ui_entries_and_folders), "${diagnostic.entryCount} / ${diagnostic.folderCount}")
                    DiagnosticLine(Icons.Default.Storage, strings.get(R.string.attachments), strings.get(R.string.mdbx_ui_attachment_count_and_size, diagnostic.attachmentCount, formatBytes(diagnostic.storedAttachmentBytes)))
                }
            }
            item {
                MdbxExpandableSection(title = strings.get(R.string.mdbx_ui_advanced_details)) {
                    DiagnosticLine(Icons.Default.Security, strings.get(R.string.mdbx_ui_format_and_tiga), mdbxCompatibilityValue(diagnostic, database))
                    DiagnosticLine(Icons.Default.Storage, strings.get(R.string.mdbx_ui_branches_and_devices), "${diagnostic.branchCount} / ${diagnostic.deviceCount}")
                    DiagnosticLine(Icons.Default.Delete, strings.get(R.string.mdbx_ui_deletion_markers), diagnostic.tombstoneCount.toString())
                    DiagnosticLine(Icons.Default.Storage, strings.get(R.string.mdbx_ui_indexed_objects), diagnostic.indexedObjectCount.toString())
                    DiagnosticLine(Icons.Default.Storage, strings.get(R.string.mdbx_ui_external_attachments), strings.get(R.string.mdbx_ui_external_attachment_size, diagnostic.externalAttachmentCount, formatBytes(diagnostic.originalAttachmentBytes)))
                    DiagnosticLine(
                        if (diagnostic.attachmentChunkMismatchCount > 0) Icons.Default.Warning else Icons.Default.CheckCircle,
                        strings.get(R.string.mdbx_ui_attachment_chunk_issues),
                        diagnostic.attachmentChunkMismatchCount.toString()
                    )
                    DiagnosticLine(Icons.Default.Warning, strings.get(R.string.mdbx_ui_dangling_parents), diagnostic.danglingParentCount.toString())
                    DiagnosticLine(Icons.Default.Warning, strings.get(R.string.mdbx_ui_dangling_heads), strings.get(R.string.mdbx_ui_dangling_head_counts, diagnostic.danglingBranchHeadCount, diagnostic.danglingDeviceHeadCount))
                    DiagnosticLine(
                        if (diagnostic.isReadable) Icons.Default.CheckCircle else Icons.Default.CloudOff,
                        strings.get(R.string.mdbx_ui_readable),
                        if (diagnostic.isReadable) strings.get(R.string.yes) else (diagnostic.unavailableReason ?: strings.get(R.string.no))
                    )
                    DiagnosticLine(Icons.Default.Folder, strings.get(R.string.mdbx_ui_file_location), diagnostic.filePath ?: "-")
                }
            }
        } ?: item {
            MdbxCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(strings.get(R.string.mdbx_ui_diagnostics_waiting), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun MaintenanceActionPanel(
    allowSync: Boolean,
    allowPendingUpload: Boolean,
    onRefreshDiagnostics: () -> Unit,
    onSync: () -> Unit,
    onFlushPendingUpload: () -> Unit
) {
    val strings = rememberScreenStrings()
    MdbxActionGroup(buildList {
        add(MdbxAction(Icons.Default.Visibility, strings.get(R.string.refresh), onRefreshDiagnostics, showChevron = false))
        if (allowSync) add(MdbxAction(Icons.Default.Sync, strings.get(R.string.mdbx_sync_status_label), onSync, showChevron = false))
        if (allowPendingUpload) add(MdbxAction(Icons.Default.CloudSync, strings.get(R.string.mdbx_ui_upload_pending), onFlushPendingUpload, showChevron = false))
    })
}

private fun MdbxEngineType.displayName(): String = when (this) {
    MdbxEngineType.KOTLIN_MDBX1 -> "MDBX1"
    MdbxEngineType.RUST_MDBX2 -> "MDBX3"
}

@Composable
private fun MdbxDiagnosticOverviewCard(database: LocalMdbxDatabase, diagnostics: MdbxVaultDiagnostics?) {
    val strings = rememberScreenStrings()
    val healthIssueCount = diagnostics?.healthIssueCount ?: 0
    val healthText = when {
        diagnostics == null -> strings.get(R.string.mdbx_status_loading)
        healthIssueCount > 0 -> strings.get(R.string.mdbx_ui_health_needs_action_count, healthIssueCount)
        else -> strings.get(R.string.mdbx_health_ok_short)
    }
    val status = database.lastSyncStatus
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                MdbxIconBadge(sourceIcon(database))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(database.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    Text(mdbxSourceLabel(strings, database), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MdbxStatusPill(healthText, Icons.Default.Security, warning = healthIssueCount > 0)
                MdbxStatusPill(strings.get(mdbxSyncStatusLabel(status)), Icons.Default.Sync,
                    warning = status == MdbxSyncStatus.FAILED.name || status == MdbxSyncStatus.CONFLICT.name)
                diagnostics?.let { MdbxStatusPill(formatBytes(it.fileSizeBytes)) }
            }
            Text(strings.get(R.string.mdbx_ui_maintenance_description), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            database.lastSyncError?.takeIf { it.isNotBlank() }?.let { error ->
                Text(error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            if (diagnostics?.isReadable == false) {
                Text(diagnostics.unavailableReason ?: strings.get(R.string.mdbx_unavailable_local_copy),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
    }
}

@Composable
private fun MdbxDiagnosticSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    MdbxCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EmptyMdbxState(
    onCreateClick: () -> Unit,
    onOpenClick: () -> Unit
) {
    val strings = rememberScreenStrings()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(80.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Storage,
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            stringResource(R.string.mdbx_no_vaults),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            stringResource(R.string.mdbx_create_first_vault),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(28.dp))
        Row(
            modifier = Modifier.fillMaxWidth(0.88f),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
        ) {
            DatabaseManagementConnectedActionButton(
                label = strings.get(R.string.attachment_open),
                icon = Icons.Default.Folder,
                radii = DatabaseManagementCornerRadii.horizontalConnected(first = true, last = false, outer = 24.dp, inner = 8.dp),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                onClick = onOpenClick,
                modifier = Modifier.weight(1f),
            )
            DatabaseManagementConnectedActionButton(
                label = stringResource(R.string.mdbx_create_new_vault_button),
                icon = Icons.Default.Add,
                radii = DatabaseManagementCornerRadii.horizontalConnected(first = false, last = true, outer = 24.dp, inner = 8.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                onClick = onCreateClick,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MdbxSectionHeader(icon: ImageVector, title: String, subtitle: String, color: Color) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
        MdbxIconBadge(icon, color, color.copy(alpha = 0.12f))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}


@Composable
private fun sourceColor(database: LocalMdbxDatabase): Color =
    when (database.sourceTypeEnum) {
        MdbxSourceType.LOCAL_INTERNAL -> MaterialTheme.colorScheme.primary
        MdbxSourceType.LOCAL_EXTERNAL -> MaterialTheme.colorScheme.secondary
        MdbxSourceType.REMOTE_WEBDAV -> MaterialTheme.colorScheme.tertiary
        MdbxSourceType.REMOTE_ONEDRIVE -> MaterialTheme.colorScheme.secondary
        MdbxSourceType.REMOTE_GOOGLE_DRIVE -> MaterialTheme.colorScheme.secondary
    }

private fun sourceIcon(database: LocalMdbxDatabase): ImageVector =
    when (database.sourceTypeEnum) {
        MdbxSourceType.LOCAL_INTERNAL -> Icons.Default.Security
        MdbxSourceType.LOCAL_EXTERNAL -> Icons.Default.Folder
        MdbxSourceType.REMOTE_WEBDAV -> Icons.Default.CloudSync
        MdbxSourceType.REMOTE_ONEDRIVE -> Icons.Default.Cloud
        MdbxSourceType.REMOTE_GOOGLE_DRIVE -> Icons.Default.Cloud
    }

private fun mdbxSourceLabel(strings: StringResolver, database: LocalMdbxDatabase): String =
    when (database.sourceTypeEnum) {
        MdbxSourceType.LOCAL_INTERNAL -> strings.get(R.string.mdbx_ui_private_directory)
        MdbxSourceType.LOCAL_EXTERNAL -> strings.get(R.string.mdbx_ui_local_file)
        MdbxSourceType.REMOTE_WEBDAV -> "WebDAV"
        MdbxSourceType.REMOTE_ONEDRIVE -> "OneDrive"
        MdbxSourceType.REMOTE_GOOGLE_DRIVE -> "Google Drive"
    }

private fun LocalMdbxDatabase.managerSource(): MdbxManagerSource =
    when (sourceTypeEnum) {
        MdbxSourceType.LOCAL_INTERNAL,
        MdbxSourceType.LOCAL_EXTERNAL -> MdbxManagerSource.LOCAL
        MdbxSourceType.REMOTE_WEBDAV -> MdbxManagerSource.WEBDAV
        MdbxSourceType.REMOTE_ONEDRIVE -> MdbxManagerSource.ONEDRIVE
        MdbxSourceType.REMOTE_GOOGLE_DRIVE -> MdbxManagerSource.GOOGLE_DRIVE
    }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MdbxVaultTile(
    database: LocalMdbxDatabase,
    isDefault: Boolean,
    conflictCount: Int,
    diagnostics: MdbxVaultDiagnostics?,
    metrics: DatabaseManagementTileMetrics,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = rememberScreenStrings()
    val colors = MaterialTheme.colorScheme
    val status = database.lastSyncStatus
    val healthIssueCount = diagnostics?.healthIssueCount ?: 0
    val warning = conflictCount > 0 || healthIssueCount > 0 || diagnostics?.isReadable == false ||
        status == MdbxSyncStatus.FAILED.name || status == MdbxSyncStatus.CONFLICT.name || !database.isUsable
    val statusText = when {
        database.isUnsupportedGlitter -> strings.get(R.string.mdbx_client_mode_unsupported_title)
        !database.isUsable -> strings.get(R.string.mdbx_legacy_unavailable_badge)
        conflictCount > 0 -> strings.get(R.string.mdbx_ui_conflict_count_badge, conflictCount)
        healthIssueCount > 0 -> strings.get(R.string.mdbx_ui_health_count_badge, healthIssueCount)
        diagnostics?.isReadable == false -> strings.get(R.string.mdbx_ui_details_unavailable)
        else -> strings.get(mdbxSyncStatusLabel(status))
    }
    MdbxCard(
        onClick = onOpen,
        modifier = modifier.fillMaxWidth().testTag("mdbx_database_${database.id}"),
        colors = CardDefaults.cardColors(
            containerColor = when {
                warning -> databaseManagementTintedCardSurfaceColor(warning = true)
                isDefault -> colors.secondaryContainer
                else -> databaseManagementCardSurfaceColor()
            }
        ),
    ) {
        DatabaseManagementTileContent(
            name = database.name,
            status = statusText,
            warning = warning,
            metrics = metrics,
            titleColor = if (isDefault && !warning) colors.onSecondaryContainer else colors.onSurface,
            statusColor = if (isDefault && !warning) colors.onSecondaryContainer.copy(alpha = 0.85f) else colors.onSurfaceVariant,
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = if (warning) MaterialShapes.SoftBurst.toShape() else MaterialShapes.Cookie6Sided.toShape(),
                    color = when {
                        warning -> colors.errorContainer
                        isDefault -> colors.primary.copy(alpha = 0.16f)
                        else -> colors.primaryContainer.copy(alpha = 0.72f)
                    },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            sourceIcon(database),
                            contentDescription = null,
                            modifier = Modifier.size(21.dp),
                            tint = when {
                                warning -> colors.onErrorContainer
                                isDefault -> colors.onSecondaryContainer
                                else -> colors.onPrimaryContainer
                            }
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                if (isDefault) {
                    Surface(
                        shape = CircleShape,
                        color = colors.primary.copy(alpha = 0.16f),
                        modifier = Modifier.size(28.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Star,
                                contentDescription = stringResource(R.string.mdbx_default_badge),
                                tint = colors.onSecondaryContainer,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticLine(icon: ImageVector, label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp).size(18.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SnapshotCreationCard(
    snapshotName: String,
    onSnapshotNameChange: (String) -> Unit,
    fullSnapshot: Boolean,
    onFullSnapshotChange: (Boolean) -> Unit,
    engineAlwaysCreatesFullSnapshots: Boolean,
    enabled: Boolean,
    onCreateSnapshot: () -> Unit
) {
    val strings = rememberScreenStrings()
    CompositionLocalProvider(LocalFilledEntryForm provides true) {
        MdbxCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DatabaseManagementIconBadge(
                        icon = Icons.Default.Add,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        expressiveShape = MaterialShapes.Cookie6Sided.toShape(),
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            strings.get(R.string.mdbx_ui_snapshot_create),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            strings.get(R.string.mdbx_ui_snapshot_create_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedTextField(
                    shape = MdbxFieldShape,
                    value = snapshotName,
                    onValueChange = onSnapshotNameChange,
                    enabled = enabled,
                    singleLine = true,
                    label = { Text(strings.get(R.string.name)) },
                    placeholder = { Text(strings.get(R.string.mdbx_ui_snapshot_name_placeholder)) },
                    modifier = Modifier.fillMaxWidth()
                )
                DatabaseManagementSwitchRow(
                    title = if (engineAlwaysCreatesFullSnapshots) {
                        if (fullSnapshot) {
                            stringResource(R.string.mdbx_snapshot_always_create_full)
                        } else {
                            stringResource(R.string.mdbx_snapshot_create_when_changed)
                        }
                    } else if (fullSnapshot) {
                        strings.get(R.string.mdbx_ui_snapshot_full)
                    } else {
                        strings.get(R.string.mdbx_ui_snapshot_incremental)
                    },
                    supporting = if (engineAlwaysCreatesFullSnapshots) {
                        if (fullSnapshot) {
                            stringResource(R.string.mdbx_snapshot_always_create_full_description)
                        } else {
                            stringResource(R.string.mdbx_snapshot_create_when_changed_description)
                        }
                    } else if (fullSnapshot) {
                        strings.get(R.string.mdbx_ui_snapshot_full_description)
                    } else {
                        strings.get(R.string.mdbx_ui_snapshot_incremental_description)
                    },
                    icon = Icons.Default.Restore,
                    checked = fullSnapshot,
                    onCheckedChange = onFullSnapshotChange,
                    enabled = enabled,
                    containerColor = databaseManagementInnerTileColor(),
                )
                Button(
                    onClick = onCreateSnapshot,
                    enabled = enabled,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.get(R.string.mdbx_ui_snapshot_create), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun SnapshotListHeader(
    manualSnapshotCount: Int,
    automaticSnapshotCount: Int,
    enabled: Boolean,
    onPruneAutomaticSnapshots: () -> Unit
) {
    val strings = rememberScreenStrings()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, top = 16.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                strings.get(R.string.mdbx_ui_snapshots_saved_count, manualSnapshotCount + automaticSnapshotCount),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                strings.get(R.string.mdbx_ui_snapshot_mode_counts, manualSnapshotCount, automaticSnapshotCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (automaticSnapshotCount > 0) {
            TextButton(
                onClick = onPruneAutomaticSnapshots,
                enabled = enabled,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.get(R.string.mdbx_ui_snapshot_clear_automatic))
            }
        }
    }
}

@Composable
private fun SnapshotEmptyState() {
    val strings = rememberScreenStrings()
    MdbxCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Restore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    strings.get(R.string.mdbx_ui_snapshot_empty),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    strings.get(R.string.mdbx_ui_snapshot_empty_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MdbxSnapshotStructurePage(
    preview: MdbxStructurePreview?,
    isLoading: Boolean,
    compareMode: Boolean
) {
    val activity = LocalContext.current.findActivity()
    val originalOrientation = rememberSaveable { activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }

    LaunchedEffect(compareMode, activity) {
        activity?.requestedOrientation = if (compareMode) {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        } else {
            originalOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    DisposableEffect(activity, originalOrientation) {
        onDispose {
            if (originalOrientation != null) {
                activity?.requestedOrientation = originalOrientation
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                horizontal = 12.dp,
                vertical = 4.dp
            ),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        SnapshotStructurePreviewPage(
            preview = preview,
            compareMode = compareMode,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
internal fun structureStatusColor(status: MdbxStructureNodeStatus): Color =
    when (status) {
        MdbxStructureNodeStatus.ADDED -> MaterialTheme.colorScheme.primary
        MdbxStructureNodeStatus.REMOVED -> MaterialTheme.colorScheme.error
        MdbxStructureNodeStatus.MODIFIED -> MaterialTheme.colorScheme.tertiary
        MdbxStructureNodeStatus.UNCHANGED -> MaterialTheme.colorScheme.onSurfaceVariant
    }

@Composable
internal fun structureStatusLabel(status: MdbxStructureNodeStatus): String = when (status) {
    MdbxStructureNodeStatus.ADDED -> stringResource(R.string.mdbx_ui_action_created)
    MdbxStructureNodeStatus.REMOVED -> stringResource(R.string.mdbx_ui_structure_removed)
    MdbxStructureNodeStatus.MODIFIED -> stringResource(R.string.mdbx_ui_action_modified)
    MdbxStructureNodeStatus.UNCHANGED -> ""
}

@Composable
private fun SnapshotRow(
    snapshot: MdbxSnapshotSummary,
    index: Int,
    count: Int,
    enabled: Boolean,
    onShowDiff: () -> Unit,
    onOpenStructure: () -> Unit,
    onDelete: () -> Unit,
    onRevert: () -> Unit
) {
    val strings = rememberScreenStrings()
    var actionMenuExpanded by remember { mutableStateOf(false) }
    var showTechnical by rememberSaveable(snapshot.snapshotId) { mutableStateOf(false) }
    MdbxCard(
        onClick = onOpenStructure,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = settingsSectionItemShape(index, count),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (snapshot.autoPrune) Icons.Default.History else Icons.Default.Restore,
                    contentDescription = null, modifier = Modifier.size(24.dp),
                    tint = if (snapshot.integrityOk) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(snapshot.displayName(strings), style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(formatMdbxHistoryTime(snapshot.createdAt), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box {
                    IconButton(onClick = { actionMenuExpanded = true }, enabled = enabled) {
                        Icon(Icons.Default.MoreVert, contentDescription = strings.get(R.string.mdbx_ui_snapshot_more_actions))
                    }
                    DropdownMenu(expanded = actionMenuExpanded, onDismissRequest = { actionMenuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text(strings.get(R.string.mdbx_ui_structure)) },
                            leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null) },
                            enabled = enabled,
                            onClick = { actionMenuExpanded = false; onOpenStructure() }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.get(R.string.mdbx_ui_changes)) },
                            leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
                            enabled = enabled,
                            onClick = { actionMenuExpanded = false; onShowDiff() }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.get(R.string.mdbx_ui_snapshot_restore)) },
                            leadingIcon = { Icon(Icons.Default.Restore, contentDescription = null) },
                            enabled = enabled && snapshot.integrityOk,
                            onClick = { actionMenuExpanded = false; onRevert() }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.get(R.string.mdbx_ui_snapshot_delete), color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            enabled = enabled,
                            onClick = { actionMenuExpanded = false; onDelete() }
                        )
                    }
                }
            }
            FlowRow(modifier = Modifier.padding(start = 36.dp, end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(listOf(
                    if (snapshot.autoPrune) strings.get(R.string.mdbx_ui_automatic) else strings.get(R.string.mdbx_ui_manual),
                    if (snapshot.isFull) strings.get(R.string.mdbx_ui_full) else strings.get(R.string.mdbx_status_delta),
                    formatBytes(snapshot.payloadBytes)
                ).joinToString(" · "), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!snapshot.integrityOk) {
                    Text(strings.get(R.string.mdbx_ui_verification_failed), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error)
                }
            }
            TextButton(onClick = { showTechnical = !showTechnical }) {
                Text(strings.get(R.string.mdbx_ui_technical_details))
                Spacer(modifier = Modifier.width(4.dp))
                MonicaExpansionChevron(expanded = showTechnical, contentDescription = null)
            }
            DatabaseManagementAnimatedReveal(visible = showTechnical) {
                Box(modifier = Modifier.padding(end = 8.dp, top = 4.dp)) {
                    MdbxSnapshotTechnicalParameters(snapshot)
                }
            }
        }
    }
}

@Composable
private fun SnapshotInfoPill(
    label: String,
    emphasized: Boolean = false,
    error: Boolean = false
) {
    val containerColor = when {
        error -> MaterialTheme.colorScheme.errorContainer
        emphasized -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val contentColor = when {
        error -> MaterialTheme.colorScheme.onErrorContainer
        emphasized -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = containerColor
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = contentColor
        )
    }
}

@Composable
private fun CommitDetailHeader(
    commitId: String,
    delta: MdbxDeltaSummary?,
    diffItems: List<MdbxCommitDiff>
) {
    val strings = rememberScreenStrings()
    val presentation = delta?.toHistoryPresentation(strings)
    MdbxCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = presentation?.primaryAction.historyContainerColor()
                    ?: MaterialTheme.colorScheme.secondaryContainer
            ) {
                Icon(
                    imageVector = presentation?.primaryAction?.historyIcon() ?: Icons.Default.History,
                    contentDescription = null,
                    tint = presentation?.primaryAction.historyContentColor()
                        ?: MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(10.dp).size(22.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = presentation?.title ?: strings.get(R.string.mdbx_ui_commit_identifier, shortId(commitId)),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    if (presentation?.isSystemCommit == true) {
                        HistoryStatusPill(strings.get(R.string.mdbx_ui_system))
                    }
                }
                Text(
                    text = presentation?.supportingText
                        ?: strings.get(R.string.mdbx_ui_changed_object_count, diffItems.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                delta?.let {
                    Text(
                        text = strings.get(R.string.mdbx_ui_history_time_and_device, formatMdbxHistoryTime(it.createdAt), shortId(it.deviceId)),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryStatusPill(label: String) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}

@Composable
private fun CommitEventExplanationCard(
    presentation: MdbxCommitPresentation?,
    commitId: String
) {
    val strings = rememberScreenStrings()
    MdbxCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (presentation?.isSystemCommit == true) {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.48f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = if (presentation?.isSystemCommit == true) {
                    Icons.Default.Security
                } else {
                    Icons.Default.Info
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (presentation?.isSystemCommit == true) {
                        strings.get(R.string.mdbx_ui_database_level_record)
                    } else {
                        strings.get(R.string.mdbx_ui_field_versions_unavailable)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = presentation?.systemDescription
                        ?: strings.get(R.string.mdbx_ui_metadata_commit_description, shortId(commitId)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CommitDiffErrorCard(message: String) {
    val strings = rememberScreenStrings()
    MdbxCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.48f)
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                Icons.Default.ReportProblem,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(22.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    strings.get(R.string.mdbx_ui_details_unavailable),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

@Composable
private fun CommitChangeGroupHeader(
    kind: ObjectChangeKind,
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val strings = rememberScreenStrings()
    val tone = kind.groupTone()
    MdbxCard(
        onClick = onToggle,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        shape = MdbxFieldShape,
        colors = CardDefaults.cardColors(containerColor = tone.containerColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = kind.icon(),
                contentDescription = null,
                tint = tone.contentColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "${kind.label(strings)} $count",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = tone.contentColor,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (expanded) strings.get(R.string.collapse) else strings.get(R.string.expand),
                tint = tone.contentColor
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CommitTechnicalInfoCard(
    commitId: String,
    delta: MdbxDeltaSummary?
) {
    val strings = rememberScreenStrings()
    var expanded by rememberSaveable(commitId) { mutableStateOf(false) }
    val motion = rememberDatabaseManagementExpansionMotion(expanded)
    val motionEnabled = databaseManagementMotionEnabled()
    val colors = MaterialTheme.colorScheme
    val colorSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val cardBg by animateColorAsState(
        targetValue = databaseManagementTintedCardSurfaceColor(expanded = expanded),
        animationSpec = colorSpec,
        label = "commitTechBg",
    )
    MdbxCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = cardBg),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .mdbxClickable(shape = MdbxPanelShape) { expanded = !expanded }
                    .heightIn(min = 56.dp)
                    .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DatabaseManagementMorphingMedallion(
                    icon = Icons.Default.Info,
                    containerColor = if (expanded) colors.primaryContainer else colors.secondaryContainer.copy(alpha = 0.6f),
                    contentColor = if (expanded) colors.onPrimaryContainer else colors.primary,
                    fromPolygon = MaterialShapes.Circle,
                    toPolygon = MaterialShapes.Cookie6Sided,
                    progress = { motion.expressiveProgress() },
                    size = 36.dp,
                    iconSize = 18.dp,
                )
                Text(
                    strings.get(R.string.passkey_detail_technical),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .weight(1f)
                        .databaseManagementHeaderMotion(motion, title = true),
                )
                DatabaseManagementTogglePill(
                    expanded = expanded,
                    motion = motion,
                    contentDescription = if (expanded) {
                        strings.get(R.string.mdbx_ui_collapse_technical_info)
                    } else {
                        strings.get(R.string.mdbx_ui_expand_technical_info)
                    },
                )
            }
            DatabaseManagementExpandableBody(motion = motion) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                        .databaseManagementStaggerEntrance(motion, stage = 0),
                    shape = RoundedCornerShape(16.dp),
                    color = databaseManagementInnerTileColor(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        MdbxTechnicalParameters(buildList {
                            add("commitId" to commitId)
                            delta?.let {
                                add("operationId" to it.operationId.orEmpty())
                                add("operationKind" to it.operationKind.orEmpty())
                                add("commitKind" to it.commitKind)
                                add("changeScope" to it.changeScope)
                                add("deviceId" to it.deviceId)
                                add("localSeq" to it.localSeq.toString())
                                add("parentCount" to it.parentCount.toString())
                                add("branchName" to it.branchName.orEmpty())
                                add("createdAt" to it.createdAt)
                                add("changedObjectIds" to it.changedObjectIds)
                                add("changedObjectPreview" to it.changedObjectPreview)
                                add("changedFieldSummary" to it.changedFieldSummary)
                                add("message" to it.message.orEmpty())
                                add("legacy" to it.legacy.toString())
                            }
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun TechnicalInfoLine(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        SelectionContainer {
            Text(value.ifEmpty { "—" }, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun CommitObjectChangeCard(
    diff: MdbxCommitDiff
) {
    val strings = rememberScreenStrings()
    val fieldChanges = diff.toFieldChanges(strings)
    val actionTone = diff.objectChangeTone()
    MdbxCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = actionTone.containerColor
                ) {
                    Icon(
                        diff.objectChangeIcon(),
                        contentDescription = null,
                        tint = actionTone.contentColor,
                        modifier = Modifier.padding(9.dp).size(18.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        diff.displayObjectTitle(strings),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    diff.storagePath?.takeIf { it.isNotBlank() }?.let { path ->
                        Text(
                            path,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        diff.objectChangeMeta(strings),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (fieldChanges.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        strings.get(R.string.mdbx_ui_field_changes),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    fieldChanges.forEach { change ->
                        FieldChangeRow(change)
                    }
                }
            }
        }
    }
}

private data class ObjectChangeTone(
    val containerColor: Color,
    val contentColor: Color
)

private enum class ObjectChangeKind {
    CREATED,
    MODIFIED,
    MOVED,
    DELETED,
    RESTORED;

    val sortOrder: Int
        get() = when (this) {
            CREATED -> 0
            MODIFIED -> 1
            MOVED -> 2
            DELETED -> 3
            RESTORED -> 4
        }
}

private data class FieldChange(
    val objectTitle: String,
    val objectPath: String?,
    val fieldLabel: String,
    val before: String,
    val after: String,
    val sensitive: Boolean = false
)

private data class FieldChangeGroup(
    val objectTitle: String,
    val objectPath: String?,
    val changes: List<FieldChange>
)

@Composable
private fun FieldDiffPanel(
    title: String,
    subtitle: String,
    changes: List<FieldChange>
) {
    val strings = rememberScreenStrings()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (title.isNotBlank() || subtitle.isNotBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (title.isNotBlank()) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (changes.isEmpty()) {
            Text(
                strings.get(R.string.mdbx_ui_field_changes_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        changes
            .groupBy { it.objectPath to it.objectTitle }
            .map { (objectKey, objectChanges) ->
                FieldChangeGroup(
                    objectTitle = objectKey.second,
                    objectPath = objectKey.first,
                    changes = objectChanges
                )
            }
            .forEach { group ->
                FieldChangeGroupBlock(group)
            }
    }
}

@Composable
private fun FieldChangeGroupBlock(group: FieldChangeGroup) {
    MdbxCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp))
                Text(group.displayPath(), style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            }
            group.changes.forEach { change -> FieldChangeRow(change) }
        }
    }
}

@Composable
private fun FieldChangeRow(change: FieldChange) {
    val strings = rememberScreenStrings()
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(change.fieldLabel, style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 2.dp))
        if (change.sensitive) {
            Surface(shape = MdbxFieldShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Security, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(18.dp))
                    Text(strings.get(R.string.mdbx_ui_sensitive_changes_hidden), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
        } else {
            VersionValueRow("−", change.before, MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f))
            VersionValueRow("+", change.after, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
        }
    }
}

@Composable
private fun VersionValueRow(marker: String, value: String, color: Color, backgroundColor: Color) {
    Surface(shape = MdbxFieldShape, color = backgroundColor) {
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top) {
            Text(marker, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                color = color, modifier = Modifier.width(18.dp))
            Text(value.ifBlank { "null" }, style = MaterialTheme.typography.bodyMedium, maxLines = 4,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
    }
}

private fun MdbxCommitDiff.toFieldChanges(strings: StringResolver): List<FieldChange> {
    if (objectChangeKind() != ObjectChangeKind.MODIFIED) return emptyList()
    val objectTitle = displayObjectTitle(strings)
    val objectPath = storagePath?.takeIf { it.isNotBlank() }
    return buildList {
        if (previousTitle != currentTitle) {
            add(FieldChange(objectTitle, objectPath, strings.get(R.string.title), previousTitle.orEmpty(), currentTitle.orEmpty()))
        }
        if (
            previousPayloadPreview != currentPayloadPreview ||
            changedFields.any { it.equals("payload", ignoreCase = true) }
        ) {
            add(
                FieldChange(
                    objectTitle = objectTitle,
                    objectPath = objectPath,
                    fieldLabel = strings.get(R.string.content),
                    before = "",
                    after = "",
                    sensitive = true
                )
            )
        }
    }
}

private fun MdbxCommitDiff.objectChangeKind(): ObjectChangeKind =
    when {
        previousDeleted == null && !currentDeleted -> ObjectChangeKind.CREATED
        previousDeleted == true && !currentDeleted -> ObjectChangeKind.RESTORED
        currentDeleted -> ObjectChangeKind.DELETED
        changedFields.any {
            it.equals("collection", ignoreCase = true) ||
                it.equals("project_id", ignoreCase = true)
        } -> ObjectChangeKind.MOVED
        else -> ObjectChangeKind.MODIFIED
    }

private fun MdbxCommitDiff.objectChangeTitle(strings: StringResolver): String {
    val objectLabel = mdbxHistoryObjectTypeLabel(strings, objectType, contentType)
    return when (objectChangeKind()) {
        ObjectChangeKind.CREATED -> strings.get(R.string.mdbx_ui_object_created, objectLabel)
        ObjectChangeKind.MODIFIED -> strings.get(R.string.mdbx_ui_object_modified, objectLabel)
        ObjectChangeKind.MOVED -> strings.get(R.string.mdbx_ui_history_action_moved, objectLabel)
        ObjectChangeKind.DELETED -> strings.get(R.string.mdbx_ui_history_action_deleted, objectLabel)
        ObjectChangeKind.RESTORED -> strings.get(R.string.mdbx_ui_history_action_restored, objectLabel)
    }
}

private fun MdbxCommitDiff.objectChangeIcon(): ImageVector =
    when (objectChangeKind()) {
        ObjectChangeKind.CREATED -> Icons.Default.Add
        ObjectChangeKind.MODIFIED -> Icons.Default.History
        ObjectChangeKind.MOVED -> Icons.Default.SwapHoriz
        ObjectChangeKind.DELETED -> Icons.Default.Delete
        ObjectChangeKind.RESTORED -> Icons.Default.Restore
    }

private fun ObjectChangeKind.label(strings: StringResolver): String = when (this) {
    ObjectChangeKind.CREATED -> strings.get(R.string.mdbx_ui_action_created)
    ObjectChangeKind.MODIFIED -> strings.get(R.string.mdbx_ui_action_modified)
    ObjectChangeKind.MOVED -> strings.get(R.string.move)
    ObjectChangeKind.DELETED -> strings.get(R.string.delete)
    ObjectChangeKind.RESTORED -> strings.get(R.string.restore)
}

private fun ObjectChangeKind.icon(): ImageVector = when (this) {
    ObjectChangeKind.CREATED -> Icons.Default.Add
    ObjectChangeKind.MODIFIED -> Icons.Default.History
    ObjectChangeKind.MOVED -> Icons.Default.SwapHoriz
    ObjectChangeKind.DELETED -> Icons.Default.Delete
    ObjectChangeKind.RESTORED -> Icons.Default.Restore
}

@Composable
private fun ObjectChangeKind.groupTone(): ObjectChangeTone = when (this) {
    ObjectChangeKind.CREATED -> ObjectChangeTone(
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.58f),
        MaterialTheme.colorScheme.onPrimaryContainer
    )
    ObjectChangeKind.MODIFIED -> ObjectChangeTone(
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.58f),
        MaterialTheme.colorScheme.onSecondaryContainer
    )
    ObjectChangeKind.MOVED,
    ObjectChangeKind.RESTORED -> ObjectChangeTone(
        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.58f),
        MaterialTheme.colorScheme.onTertiaryContainer
    )
    ObjectChangeKind.DELETED -> ObjectChangeTone(
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.58f),
        MaterialTheme.colorScheme.onErrorContainer
    )
}

private fun MdbxHistoryAction.historyIcon(): ImageVector = when (this) {
    MdbxHistoryAction.CREATED -> Icons.Default.Add
    MdbxHistoryAction.UPDATED -> Icons.Default.History
    MdbxHistoryAction.MOVED -> Icons.Default.SwapHoriz
    MdbxHistoryAction.COPIED -> Icons.Default.ContentCopy
    MdbxHistoryAction.DELETED -> Icons.Default.Delete
    MdbxHistoryAction.RESTORED -> Icons.Default.Restore
    MdbxHistoryAction.MERGED -> Icons.AutoMirrored.Filled.CallMerge
    MdbxHistoryAction.SYSTEM -> Icons.Default.Security
}

@Composable
private fun MdbxHistoryAction?.historyContainerColor(): Color = when (this) {
    MdbxHistoryAction.CREATED -> MaterialTheme.colorScheme.primaryContainer
    MdbxHistoryAction.DELETED -> MaterialTheme.colorScheme.errorContainer
    MdbxHistoryAction.MOVED,
    MdbxHistoryAction.RESTORED -> MaterialTheme.colorScheme.tertiaryContainer
    MdbxHistoryAction.SYSTEM -> MaterialTheme.colorScheme.secondaryContainer
    else -> MaterialTheme.colorScheme.secondaryContainer
}

@Composable
private fun MdbxHistoryAction?.historyContentColor(): Color = when (this) {
    MdbxHistoryAction.CREATED -> MaterialTheme.colorScheme.onPrimaryContainer
    MdbxHistoryAction.DELETED -> MaterialTheme.colorScheme.onErrorContainer
    MdbxHistoryAction.MOVED,
    MdbxHistoryAction.RESTORED -> MaterialTheme.colorScheme.onTertiaryContainer
    else -> MaterialTheme.colorScheme.onSecondaryContainer
}

@Composable
private fun formatMdbxHistoryTime(value: String): String {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.ROOT
    val zone = ZoneId.systemDefault()
    val formatter = remember(locale, zone) {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
            .withLocale(locale)
            .withZone(zone)
    }
    return runCatching {
        formatter.format(Instant.parse(value))
    }.getOrElse {
        value.replace('T', ' ').removeSuffix("Z").take(16)
    }
}

@Composable
private fun MdbxCommitDiff.objectChangeTone(): ObjectChangeTone =
    when (objectChangeKind()) {
        ObjectChangeKind.CREATED -> ObjectChangeTone(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
        ObjectChangeKind.MODIFIED -> ObjectChangeTone(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.46f),
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        )
        ObjectChangeKind.MOVED -> ObjectChangeTone(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.46f),
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
        )
        ObjectChangeKind.DELETED -> ObjectChangeTone(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
        ObjectChangeKind.RESTORED -> ObjectChangeTone(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.46f),
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
        )
    }

private fun MdbxCommitDiff.displayObjectTitle(strings: StringResolver): String =
    displayTitle?.takeIf { it.isNotBlank() }
        ?: mdbxHistoryObjectTypeLabel(strings, objectType, contentType)

private fun MdbxCommitDiff.objectChangeMeta(strings: StringResolver): String =
    objectChangeTitle(strings)

private fun MdbxConflictSummary.toFieldChanges(strings: StringResolver): List<FieldChange> {
    val objectTitle = localTitle
        ?: incomingTitle
        ?: "${objectTypeLabel(strings, objectType)} · ${shortId(objectId)}"
    return buildList {
        if (localTitle != incomingTitle) {
            add(FieldChange(objectTitle, null, strings.get(R.string.title), localTitle.orEmpty(), incomingTitle.orEmpty()))
        }
        if (localPayloadPreview != incomingPayloadPreview) {
            add(FieldChange(objectTitle, null, strings.get(R.string.mdbx_ui_content_summary), localPayloadPreview.orEmpty(), incomingPayloadPreview.orEmpty()))
        }
    }
}

private fun FieldChangeGroup.displayPath(): String =
    listOfNotNull(
        objectPath?.takeIf { it.isNotBlank() },
        objectTitle.takeIf { it.isNotBlank() }
    ).joinToString("/").ifBlank { "-" }

private fun objectTypeLabel(strings: StringResolver, type: String): String =
    mdbxHistoryObjectTypeLabel(strings, type)

@Composable
private fun DeltaRow(
    delta: MdbxDeltaSummary,
    index: Int,
    count: Int,
    onShowDiff: () -> Unit
) {
    val strings = rememberScreenStrings()
    val presentation = remember(delta, strings) { delta.toHistoryPresentation(strings) }
    MdbxCard(
        onClick = onShowDiff,
        modifier = Modifier.fillMaxWidth(),
        shape = settingsSectionItemShape(index, count),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                presentation.primaryAction.historyIcon(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    presentation.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (presentation.supportingText.isNotBlank()) {
                    Text(
                        presentation.supportingText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        formatMdbxHistoryTime(delta.createdAt),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    if (presentation.objectCount > 0) {
                        HistoryStatusPill(strings.get(R.string.mdbx_ui_item_count, presentation.objectCount))
                    }
                    if (presentation.isSystemCommit) {
                        HistoryStatusPill(strings.get(R.string.mdbx_ui_system))
                    }
                }
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun MdbxSnapshotSummary.displayName(strings: StringResolver): String {
    val rawName = name.trim()
    return when {
        rawName.isBlank() -> if (autoPrune) strings.get(R.string.mdbx_ui_automatic_snapshot_name) else strings.get(R.string.mdbx_ui_manual_snapshot_name)
        rawName.startsWith("Snapshot ", ignoreCase = true) -> strings.get(R.string.mdbx_ui_manual_snapshot_name)
        rawName.startsWith("Auto ", ignoreCase = true) -> strings.get(R.string.mdbx_ui_automatic_snapshot_name)
        else -> rawName
    }
}

private fun shortId(value: String): String =
    value.take(8).ifBlank { "-" }

private const val AUTO_EXPAND_COMMIT_OBJECT_LIMIT = 12

private fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

internal fun LocalMdbxDatabase.displayPath(context: Context, strings: StringResolver): String {
    val raw = filePath.takeIf { it.isNotBlank() } ?: workingCopyPath.orEmpty()
    return when (sourceTypeEnum) {
        MdbxSourceType.REMOTE_WEBDAV -> "WebDAV · $raw"
        MdbxSourceType.LOCAL_INTERNAL -> {
            val copiedName = workingCopyPath?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            listOfNotNull(strings.get(R.string.mdbx_ui_private_directory), copiedName).joinToString(" · ").ifBlank { raw }
        }
        MdbxSourceType.LOCAL_EXTERNAL -> {
            val uri = runCatching { Uri.parse(raw) }.getOrNull()
            val displayName = uri?.let { context.displayNameForUri(it) }
            val location = uri?.lastPathSegment
                ?.substringAfterLast(':')
                ?.takeIf { it.isNotBlank() && it != displayName }
            listOfNotNull(strings.get(R.string.mdbx_ui_local_file), location, displayName)
                .joinToString(" · ")
                .ifBlank { raw }
        }
        MdbxSourceType.REMOTE_ONEDRIVE -> "OneDrive · $raw"
        MdbxSourceType.REMOTE_GOOGLE_DRIVE -> "Google Drive · $raw"
    }
}

private fun Context.displayNameForUri(uri: Uri): String? =
    runCatching {
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    }.getOrNull()

private fun mdbxCompatibilityValue(
    diagnostic: MdbxVaultDiagnostics,
    database: LocalMdbxDatabase
): String =
    listOf(
        diagnostic.releaseLabel?.takeIf { it.isNotBlank() }
            ?: diagnostic.formatVersion
            ?: "MDBX-?",
        diagnostic.formatVersion?.takeIf { format ->
            format.isNotBlank() && format != diagnostic.releaseLabel
        },
        diagnostic.defaultTigaMode?.takeIf { it.isNotBlank() } ?: database.tigaMode
    ).filterNotNull().joinToString(" · ")

internal fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble() / 1024.0
    var unitIndex = 0
    while (value >= 1024.0 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex++
    }
    return String.format(Locale.US, "%.1f %s", value, units[unitIndex])
}
