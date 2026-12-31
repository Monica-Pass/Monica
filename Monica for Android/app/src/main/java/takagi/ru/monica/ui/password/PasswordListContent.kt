package takagi.ru.monica.ui

import takagi.ru.monica.ui.password.design.GroupEditor
import takagi.ru.monica.ui.password.LocalPasswordTags
import takagi.ru.monica.ui.password.PasswordTagMenu
import takagi.ru.monica.ui.password.rememberPasswordTagFilter

import takagi.ru.monica.bitwarden.rememberBitwardenVaultRemarks
import takagi.ru.monica.bitwarden.displayLabel
import takagi.ru.monica.ui.screens.NativeTokenFilterChip
import android.app.Activity
import android.content.ContextWrapper
import android.util.Base64
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import takagi.ru.monica.data.BottomNavContentTab
import takagi.ru.monica.data.CategorySelectionUiMode
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.data.PasswordListTopModule
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.isKeePassOwned
import takagi.ru.monica.data.isLocalOnlyItem
import takagi.ru.monica.data.model.TotpData
import takagi.ru.monica.notes.domain.NoteContentCodec
import takagi.ru.monica.utils.decodeKeePassPathForDisplay
import takagi.ru.monica.viewmodel.TotpViewModel
import takagi.ru.monica.viewmodel.BankCardViewModel
import takagi.ru.monica.viewmodel.DocumentViewModel
import takagi.ru.monica.viewmodel.GeneratorViewModel
import takagi.ru.monica.viewmodel.GeneratorType
import takagi.ru.monica.viewmodel.NoteViewModel
import takagi.ru.monica.viewmodel.PasskeyViewModel
import takagi.ru.monica.ui.screens.SettingsScreen
import takagi.ru.monica.ui.screens.GeneratorScreen  // 添加生成器页面导入
import takagi.ru.monica.ui.screens.NoteListScreen
import takagi.ru.monica.ui.screens.NoteListContent
import takagi.ru.monica.ui.screens.PasswordDetailScreen
import takagi.ru.monica.ui.screens.SendScreen
import takagi.ru.monica.ui.screens.CardWalletScreen
import takagi.ru.monica.ui.screens.CardWalletTab
import takagi.ru.monica.ui.screens.BankCardDetailScreen
import takagi.ru.monica.ui.screens.DocumentDetailScreen
import takagi.ru.monica.ui.screens.PasskeyListScreen
import takagi.ru.monica.ui.gestures.SwipeActions
import kotlin.math.absoluteValue
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import takagi.ru.monica.ui.components.QrCodeDialog
import takagi.ru.monica.ui.components.ExpressiveTopBar
import takagi.ru.monica.ui.components.SwipeableAddFab
import takagi.ru.monica.ui.components.SyncStatusIcon
import takagi.ru.monica.ui.components.M3IdentityVerifyDialog
import takagi.ru.monica.ui.components.CreateCategoryDialog
import takagi.ru.monica.ui.components.MonicaExpressiveFilterChip
import takagi.ru.monica.ui.components.UnifiedCategoryFilterChipMenuDropdown
import takagi.ru.monica.ui.components.UnifiedCategoryFilterChipMenuOffset
import takagi.ru.monica.ui.components.UnifiedCategoryFilterBottomSheet
import takagi.ru.monica.ui.components.UnifiedCategoryFilterSelection
import takagi.ru.monica.ui.password.PasswordAggregateCardStyle
import takagi.ru.monica.ui.password.PasswordAggregateListItemUi
import takagi.ru.monica.ui.password.PasswordListCardBadge
import takagi.ru.monica.ui.password.PasswordGroupListItemUi
import takagi.ru.monica.ui.password.PasswordListSingleCardItem
import takagi.ru.monica.ui.password.PasswordSupplementaryListItemUi
import takagi.ru.monica.ui.password.buildPasswordAggregateItems
import takagi.ru.monica.ui.password.icon
import takagi.ru.monica.ui.password.labelRes
import takagi.ru.monica.ui.password.resolvePasswordPageDisplayedTypes
import takagi.ru.monica.ui.password.resolvePasswordPageQuickFilterTypes
import takagi.ru.monica.ui.password.toPasswordPageContentTypeOrNull
import takagi.ru.monica.ui.components.UnifiedMoveToCategoryBottomSheet
import takagi.ru.monica.ui.components.UNIFIED_MOVE_ARCHIVE_SENTINEL_CATEGORY_ID
import takagi.ru.monica.ui.components.rememberUnifiedCategoryFilterChipMenuWidth
import takagi.ru.monica.ui.common.dialog.DeleteConfirmDialog
import takagi.ru.monica.ui.common.layout.DetailPane
import takagi.ru.monica.ui.common.layout.InspectorRow
import takagi.ru.monica.ui.common.layout.ListPane
import takagi.ru.monica.ui.common.pull.PullActionVisualState
import takagi.ru.monica.ui.common.pull.PullGestureIndicator
import takagi.ru.monica.ui.common.selection.CategoryListItem
import takagi.ru.monica.ui.common.selection.SelectionActionBar
import takagi.ru.monica.ui.common.selection.SelectionModeTopBar
import takagi.ru.monica.ui.main.navigation.BottomNavItem
import takagi.ru.monica.ui.main.navigation.fullLabelRes
import takagi.ru.monica.ui.main.navigation.indexToDefaultTabKey
import takagi.ru.monica.ui.main.navigation.shortLabelRes
import takagi.ru.monica.ui.main.navigation.toBottomNavItem
import takagi.ru.monica.ui.main.layout.AdaptiveMainScaffold
import takagi.ru.monica.ui.icons.MonicaIcons
import takagi.ru.monica.ui.password.buildAdditionalInfoPreview
import takagi.ru.monica.ui.password.MultiPasswordEntryCard
import takagi.ru.monica.ui.password.StackedPasswordGroup
import takagi.ru.monica.ui.password.PasswordEntryCard
import takagi.ru.monica.ui.password.getGroupKeyForMode
import takagi.ru.monica.ui.password.getPasswordGroupTitle
import takagi.ru.monica.ui.password.getPasswordInfoKey
import takagi.ru.monica.ui.password.passwordIdFromSelectionKey
import takagi.ru.monica.ui.password.passwordSelectionKey
import takagi.ru.monica.data.bitwarden.BitwardenPendingOperation
import takagi.ru.monica.data.bitwarden.BitwardenSend
import takagi.ru.monica.bitwarden.sync.SyncStatus
import sh.calvin.reorderable.rememberReorderableLazyListState
import takagi.ru.monica.ui.screens.AddEditPasswordScreen
import takagi.ru.monica.ui.screens.AddEditTotpScreen
import takagi.ru.monica.ui.screens.AddEditBankCardScreen
import takagi.ru.monica.ui.screens.AddEditDocumentScreen
import takagi.ru.monica.ui.screens.AddEditNoteScreen
import takagi.ru.monica.ui.screens.AddEditSendScreen
import takagi.ru.monica.ui.theme.MonicaTheme
import java.security.KeyFactory
import java.security.KeyStore
import java.security.spec.PKCS8EncodedKeySpec
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.serialization.json.Json

import takagi.ru.monica.utils.AppLocaleStringResolver

import takagi.ru.monica.ui.password.*
import takagi.ru.monica.ui.password.rememberKeePassFileActions
import takagi.ru.monica.ui.screens.NativeTokenListUi
import takagi.ru.monica.ui.screens.rememberNativeTokenList
import takagi.ru.monica.ui.screens.rememberScreenStrings


import android.content.Context
import android.util.Log
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.fragment.app.FragmentActivity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.sync.isUserVisibleSyncInProgress
import takagi.ru.monica.bitwarden.ui.BitwardenAutoSyncEffect
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.MdbxCapability
import takagi.ru.monica.data.KeePassSyncPhase
import takagi.ru.monica.data.KeePassSyncStatus
import takagi.ru.monica.data.PasswordListQuickFilterItem
import takagi.ru.monica.data.PasswordPageContentType
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.isRemoteSource
import takagi.ru.monica.data.supports
import takagi.ru.monica.data.model.isSshKeyEntry
import takagi.ru.monica.data.model.isBarcodeEntry
import takagi.ru.monica.utils.BiometricHelper
import takagi.ru.monica.viewmodel.PasswordViewModel
import takagi.ru.monica.viewmodel.SettingsViewModel
import takagi.ru.monica.viewmodel.CategoryFilter
import takagi.ru.monica.data.Category
import takagi.ru.monica.ui.haptic.rememberHapticFeedback
import takagi.ru.monica.ui.components.UnifiedMoveAction
import takagi.ru.monica.ui.components.UnifiedMoveCategoryTarget
import takagi.ru.monica.ui.password.KeePassAggregateSource
import takagi.ru.monica.ui.password.PasswordAggregateRetainedStateViewModel
import takagi.ru.monica.ui.password.PasswordGroupingEntryRevision
import takagi.ru.monica.ui.password.PasswordGroupingSnapshotKey
import takagi.ru.monica.data.resolvedActiveFilePath
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.password.MdbxStackScope
import takagi.ru.monica.ui.password.PasswordManualStackMetadata
import takagi.ru.monica.ui.password.PasswordAggregateWalletItemType
import takagi.ru.monica.ui.password.PasswordListAggregateConfig
import takagi.ru.monica.ui.password.PasswordPageListItemUi
import takagi.ru.monica.ui.password.PasswordBatchDeleteProgressTracker
import takagi.ru.monica.ui.password.PasswordBatchTransferProgressTracker
import takagi.ru.monica.ui.password.appendAggregateContentQuickFilterItems
import takagi.ru.monica.ui.password.buildPasswordAggregateManualStackGroups
import takagi.ru.monica.ui.password.buildPasswordPageListItems
import takagi.ru.monica.ui.password.filterPasswordAggregateItemsByQuickFilters
import takagi.ru.monica.ui.password.flattenPasswordPageCardItems
import takagi.ru.monica.ui.password.resolveSelectedPasswordPageCardItems
import takagi.ru.monica.ui.password.toSelectedSupplementaryItemOrNull
import takagi.ru.monica.utils.planLocalCategoryRename
import takagi.ru.monica.ui.common.pull.rememberPullActionState
import takagi.ru.monica.ui.common.pull.PullSearchDefaults
import takagi.ru.monica.ui.password.StackCardMode
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.sync.SyncKey
import takagi.ru.monica.sync.SyncPhase
import takagi.ru.monica.sync.SyncTarget
import takagi.ru.monica.sync.SyncTaskRunner
import java.util.concurrent.CancellationException

private val stringSetSaver = Saver<Set<String>, ArrayList<String>>(
    save = { value -> ArrayList(value) },
    restore = { saved -> saved.toSet() }
)

private const val FAST_SCROLL_LOG_TAG = "PasswordFastScroll"
private const val PASSWORD_SCROLL_LOG_TAG = "PasswordScrollDebug"
private const val PASSWORD_EMPTY_STATE_DEBOUNCE_MS = 220L

private fun QuickStatusKeePassSyncState.dialogSuppressionKey(): String {
    return "$databaseId:$status:$phase:$coordinatorPhase:$coordinatorErrorKind:$coordinatorErrorMessage"
}

@Composable
internal fun PasswordListInitialLoadingIndicator() {
    // This short first-load state must not build a polygon morph sequence on Main.
    androidx.compose.material3.CircularProgressIndicator(
        modifier = Modifier.size(48.dp),
        color = MaterialTheme.colorScheme.primary
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PasswordListContent(
    onOpenApiTokens: (Long?, String?) -> Unit = { _, _ -> },
    viewModel: PasswordViewModel,
    settingsViewModel: SettingsViewModel,
    securityManager: SecurityManager,
    keepassDatabases: List<takagi.ru.monica.data.LocalKeePassDatabase>,
    mdbxDatabases: List<takagi.ru.monica.data.LocalMdbxDatabase>,
    bitwardenVaults: List<takagi.ru.monica.data.bitwarden.BitwardenVault>,
    localKeePassViewModel: takagi.ru.monica.viewmodel.LocalKeePassViewModel,
    mdbxViewModel: takagi.ru.monica.viewmodel.MdbxViewModel? = null,
    groupMode: String = "none",
    stackCardMode: StackCardMode,
    onRenameCategory: (Category) -> Unit,
    onDeleteCategory: (Category) -> Unit,
    onPasswordClick: (takagi.ru.monica.data.PasswordEntry) -> Unit,
    onSelectionModeChange: (
        isSelectionMode: Boolean,
        selectedCount: Int,
        onExit: () -> Unit,
        onSelectAll: () -> Unit,
        onFavorite: (() -> Unit)?,
        onMoveToCategory: (() -> Unit)?,
        onStack: (() -> Unit)?,
        onDelete: () -> Unit
    ) -> Unit,
    onBackToTopVisibilityChange: (Boolean) -> Unit = {},
    scrollToTopRequestKey: Int = 0,
    onOpenMdbxCommitHistory: (Long) -> Unit = {},
    onOpenTrash: () -> Unit = {},
    onOpenTimeline: () -> Unit = {},
    onOpenCommonAccountTemplates: () -> Unit = {},
    onScanFidoQr: () -> Unit = {},
    showStandaloneSettingsEntry: Boolean = false,
    onOpenStandaloneSettings: () -> Unit = {},
    aggregateConfig: PasswordListAggregateConfig? = null
) {
    val vaultRemarks = rememberBitwardenVaultRemarks()
    val nativeFilter by viewModel.categoryFilter.collectAsState()
    val nativeScope = takagi.ru.monica.keepass.KeePassPasswordNativeScope.from(nativeFilter)
    if (nativeScope != null) {
        DisposableEffect(nativeScope.databaseId) {
            val nativeRead = viewModel.holdNativeKeePassRead(nativeScope.databaseId, refresh = false)
            val lockVersion = localKeePassViewModel.nativeLockVersions.value[nativeScope.databaseId] ?: 0L
            onDispose {
                nativeRead.close()
                // The overview index is refreshed outside the native edit/return path.
                if ((localKeePassViewModel.nativeLockVersions.value[nativeScope.databaseId] ?: 0L) == lockVersion) {
                    viewModel.refreshKeePassOverviewAfterNativeRead(nativeScope.databaseId, leavingScreen = true)
                }
            }
        }
    }
    val coroutineScope = rememberCoroutineScope()
    val nativeListRead = rememberKeePassListRead(nativeScope?.databaseId, viewModel, localKeePassViewModel)
    val folderFilter = nativeFilter as? CategoryFilter.KeePassGroupFilter
    val snapshot = nativeListRead.snapshot
    val selectedGroup = remember(folderFilter, snapshot) {
        if (folderFilter != null && snapshot != null) nativeScope?.resolveGroup(snapshot.browser) else null
    }
    if (folderFilter != null && snapshot != null && selectedGroup == null) {
        LaunchedEffect(folderFilter) {
            onSelectionModeChange(false, 0, {}, {}, null, null, null, {})
            onBackToTopVisibilityChange(false)
        }
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.kp_list_reselect_folder), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = takagi.ru.monica.ui.haptic.hapticClick {
                viewModel.setCategoryFilter(CategoryFilter.KeePassDatabase(folderFilter.databaseId))
            }) { Text(stringResource(R.string.move_folder_database_root_target)) }
        }
        return
    }
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searching = searchQuery.isNotBlank()
    val cachedRows = if (snapshot != null && nativeScope != null && !searching) {
        viewModel.monicaKeePassStore?.cachedScopeRows(snapshot, nativeScope)
    } else null
    // Restart for each snapshot and scope without hashing the entire vault on every recomposition.
    val nativeRowsKey = remember(snapshot, nativeScope, searching) { Any() }
    val nativeRows = cachedRows ?: key(nativeRowsKey) {
        produceState<List<PasswordEntry>?>(null) {
            if (snapshot != null && nativeScope != null) {
                val scoped = withContext(Dispatchers.Default) {
                    viewModel.filterNativeListRows(snapshot.rows, nativeScope, "")
                }
                viewModel.nativeListSearch(scoped, snapshot).collect { value = it }
            }
        }.value
    }
    val passwordEntries = if (nativeScope != null) nativeRows.orEmpty() else viewModel.passwordEntries.collectAsState().value
    val passwordEntriesReady = if (nativeScope != null) nativeRows != null else viewModel.passwordEntriesReady.collectAsState().value
    val allPasswords by viewModel.allPasswordsForUi.collectAsState()
    val allPasswordsReady = if (nativeScope != null) nativeRows != null else viewModel.allPasswordsForUiReady.collectAsState().value
    val categories by viewModel.categories.collectAsState()
    // KDBX folders come from the verified file, independently of Room categories.
    val categoriesReady = nativeScope != null || viewModel.categoriesReady.collectAsState().value
    val currentFilter = nativeFilter
    val isAuthenticated by viewModel.isAuthenticated.collectAsState()
    val sessionUnlocked by SessionManager.isUnlocked.collectAsState()
    val aggregateRetainedStateViewModel: PasswordAggregateRetainedStateViewModel = viewModel()
    LaunchedEffect(isAuthenticated, sessionUnlocked) {
        if (!isAuthenticated || !sessionUnlocked) {
            aggregateRetainedStateViewModel.retainedState.clear()
        }
    }
    // settings
    val appSettings by settingsViewModel.settings.collectAsState()
    val localCategoryIdsInScope = remember(
        currentFilter,
    ) {
        val selectedCategoryId = (currentFilter as? CategoryFilter.Custom)?.categoryId
        selectedCategoryId?.let(::setOf).orEmpty()
    }
    val mdbxDatabasesLoaded by remember(mdbxViewModel) {
        mdbxViewModel?.allDatabasesLoaded ?: kotlinx.coroutines.flow.flowOf(true)
    }.collectAsState(initial = mdbxViewModel == null)
    // Supplementary items in a folder are direct children; paths alone can also name its sibling.
    val aggregateSnapshot = remember(snapshot, selectedGroup) {
        if (snapshot == null || selectedGroup == null) snapshot else snapshot.copy(
            secureItems = snapshot.secureItems.filter { it.keepassGroupUuid == selectedGroup.identity.groupUuid.toString() },
            passkeys = viewModel.monicaKeePassStore?.passkeysInGroup(snapshot, selectedGroup.identity).orEmpty(),
        )
    }
    val aggregateUiState = rememberPasswordAggregateUiState(
        aggregateConfig = aggregateConfig,
        searchQuery = searchQuery,
        currentFilter = selectedGroup?.let { CategoryFilter.KeePassDatabase(it.identity.databaseId) } ?: currentFilter,
        localCategoryIdsInScope = localCategoryIdsInScope,
        appSettings = appSettings,
        retainedState = aggregateRetainedStateViewModel.retainedState,
        useNativeSource = nativeScope != null,
        nativeSnapshot = aggregateSnapshot,
        nativeSource = snapshot?.let {
            KeePassAggregateSource(it.presentationId, nativeListRead.foreground, selectedGroup?.identity)
        },
    )
    val fastScrollRequestKey by viewModel.fastScrollRequestKey.collectAsState()
    val quickStatusTransferState by PasswordBatchTransferProgressTracker.progress.collectAsState()
    val quickStatusDeleteState by PasswordBatchDeleteProgressTracker.progress.collectAsState()
    var showQuickStatusTransferDialog by remember { mutableStateOf(false) }
    var showQuickStatusDeleteDialog by remember { mutableStateOf(false) }
    var showQuickStatusKeePassSyncDialog by remember { mutableStateOf(false) }
    var backgroundedTransferOperationId by remember { mutableStateOf<Long?>(null) }
    var backgroundedDeleteOperationId by remember { mutableStateOf<Long?>(null) }
    var backgroundedKeePassSyncKey by remember { mutableStateOf<String?>(null) }

    // "仅本地" 的核心目标是给用户看待上传清单，不应该出现堆叠容器。
    // 因此这里强制扁平展示，仅在该筛选下生效，不影响其他页面。
    val isLocalOnlyView = currentFilter is CategoryFilter.LocalOnly
    val isAllView = currentFilter is CategoryFilter.All
    // Bitwarden pages use pull-to-search only; disable pull-to-sync behavior.
    val isBitwardenDatabaseView = false && when (currentFilter) {
        is CategoryFilter.BitwardenVault,
        is CategoryFilter.BitwardenFolderFilter,
        is CategoryFilter.BitwardenVaultStarred,
        is CategoryFilter.BitwardenVaultUncategorized -> true
        else -> false
    }
    val selectedBitwardenVaultId = when (val filter = currentFilter) {
        is CategoryFilter.BitwardenVault -> filter.vaultId
        is CategoryFilter.BitwardenFolderFilter -> filter.vaultId
        is CategoryFilter.BitwardenVaultStarred -> filter.vaultId
        is CategoryFilter.BitwardenVaultUncategorized -> filter.vaultId
        else -> null
    }
    val selectedKeePassDatabaseId = when (val filter = currentFilter) {
        is CategoryFilter.KeePassDatabase -> filter.databaseId
        is CategoryFilter.KeePassGroupFilter -> filter.databaseId
        is CategoryFilter.KeePassDatabaseStarred -> filter.databaseId
        is CategoryFilter.KeePassDatabaseUncategorized -> filter.databaseId
        else -> null
    }
    val baseKeePassFileActions = rememberKeePassFileActions(selectedKeePassDatabaseId, viewModel) {
        selectedKeePassDatabaseId?.let { localKeePassViewModel.refreshGroups(it); viewModel.refreshKeePassOverviewAfterNativeRead(it) }
    }
    val selectedMdbxDatabaseId = when (val filter = currentFilter) {
        is CategoryFilter.MdbxDatabase -> filter.databaseId
        is CategoryFilter.MdbxFolderFilter -> filter.databaseId
        else -> null
    }
    val selectedMdbxDatabase = remember(selectedMdbxDatabaseId, mdbxDatabases) {
        selectedMdbxDatabaseId?.let { databaseId ->
            mdbxDatabases.find { it.id == databaseId }
        }
    }
    val mdbxOperationState by (
        mdbxViewModel?.operationState
            ?: kotlinx.coroutines.flow.flowOf(takagi.ru.monica.viewmodel.MdbxViewModel.OperationState.Idle)
        ).collectAsState(initial = takagi.ru.monica.viewmodel.MdbxViewModel.OperationState.Idle)
    val mdbxPendingSyncCounts by remember(mdbxViewModel) {
        mdbxViewModel?.pendingSyncCounts ?: kotlinx.coroutines.flow.flowOf(emptyMap<Long, Int>())
    }.collectAsState(initial = emptyMap())
    val mdbxPathSyncState = remember(
        selectedMdbxDatabase,
        mdbxOperationState,
        mdbxPendingSyncCounts,
        mdbxViewModel
    ) {
        val database = selectedMdbxDatabase
        val viewModel = mdbxViewModel
        if (
            database != null &&
            viewModel != null &&
            database.supports(MdbxCapability.REMOTE_SYNC)
        ) {
            MdbxPathSyncState(
                databaseId = database.id,
                lastSyncStatus = database.lastSyncStatus,
                provider = takagi.ru.monica.ui.password.design.syncProvider(database.sourceTypeEnum),
                pendingCount = database.mdbxPathPendingSyncCount(mdbxPendingSyncCounts[database.id]),
                isSyncing = !database.isRemoteSource() && mdbxOperationState is takagi.ru.monica.viewmodel.MdbxViewModel.OperationState.Loading,
                onSync = {
                    if (database.mdbxPathShouldFlushPendingUpload()) {
                        viewModel.flushPendingVaultUpload(database.id)
                    } else {
                        viewModel.syncVault(database.id)
                    }
                }
            )
        } else {
            null
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, mdbxViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                mdbxViewModel?.pruneMissingLocalVaults()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(selectedMdbxDatabaseId, mdbxDatabasesLoaded, mdbxDatabases.map { it.id }, mdbxViewModel) {
        val selectedId = selectedMdbxDatabaseId ?: return@LaunchedEffect
        if (!mdbxDatabasesLoaded) return@LaunchedEffect
        if (mdbxDatabases.none { it.id == selectedId }) {
            // The loaded flag can arrive before the parent's filtered list. Only reset a
            // selection after confirming removal, and never overwrite a later navigation.
            if (mdbxViewModel?.isVaultAvailable(selectedId) == true) return@LaunchedEffect
            if (viewModel.categoryFilter.value == currentFilter) viewModel.setCategoryFilter(CategoryFilter.All)
        } else {
            viewModel.refreshMdbxFolders(selectedId)
            if (!takagi.ru.monica.BuildConfig.DRIVE_SYNC_LAB ||
                selectedMdbxDatabase?.sourceTypeEnum != takagi.ru.monica.data.MdbxSourceType.REMOTE_GOOGLE_DRIVE) {
                mdbxViewModel?.autoSyncVisibleVault(selectedId)
            }
        }
    }
    val useVerifiedFolders = takagi.ru.monica.BuildConfig.DRIVE_SYNC_LAB && nativeScope != null
    val keepassGroupsForSelectedDbFlow = remember(selectedKeePassDatabaseId, localKeePassViewModel, useVerifiedFolders) {
        selectedKeePassDatabaseId?.let { databaseId ->
            if (useVerifiedFolders) localKeePassViewModel.cachedGroups(databaseId)
            else localKeePassViewModel.getGroups(databaseId)
        } ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }
    val keepassGroupsForSelectedDb = key(selectedKeePassDatabaseId) {
        if (useVerifiedFolders && snapshot == null) emptyList()
        else keepassGroupsForSelectedDbFlow.collectAsState(initial = snapshot?.groups.orEmpty()).value
    }
    val isKeePassDatabaseView = selectedKeePassDatabaseId != null
    val selectedKeePassDatabase = remember(selectedKeePassDatabaseId, keepassDatabases) {
        selectedKeePassDatabaseId?.let { databaseId ->
            keepassDatabases.find { it.id == databaseId }
        }
    }
    if (takagi.ru.monica.BuildConfig.DRIVE_SYNC_LAB) {
        takagi.ru.monica.ui.password.DriveForegroundRefresh(nativeListRead, selectedKeePassDatabase,
            selectedMdbxDatabase.takeIf { mdbxDatabasesLoaded }, localKeePassViewModel, mdbxViewModel)
    }
    LaunchedEffect(
        selectedKeePassDatabase?.id,
        selectedKeePassDatabase?.lastSyncStatus
    ) {
        val database = selectedKeePassDatabase ?: return@LaunchedEffect
        if (takagi.ru.monica.BuildConfig.DRIVE_SYNC_LAB &&
            database.sourceType == takagi.ru.monica.data.KeePassDatabaseSourceType.REMOTE_GOOGLE_DRIVE) return@LaunchedEffect
        if (database.isRemoteSource()) {
            localKeePassViewModel.autoSyncVisibleRemoteDatabase(database.id)
        }
    }
    val bitwardenViewModel: takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel = viewModel()
    val bitwardenSyncStatusByVault by bitwardenViewModel.syncStatusByVault.collectAsState()
    BitwardenAutoSyncEffect(
        viewModel = bitwardenViewModel,
        selectedVaultId = selectedBitwardenVaultId,
        isAllView = isAllView
    )
    val selectedBitwardenFoldersFlow = remember(selectedBitwardenVaultId, viewModel) {
        selectedBitwardenVaultId?.let(viewModel::getBitwardenFolders)
            ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }
    val selectedBitwardenFolders by selectedBitwardenFoldersFlow.collectAsState(initial = emptyList())
    val selectedMdbxFoldersFlow = remember(selectedMdbxDatabaseId, viewModel) {
        selectedMdbxDatabaseId?.let(viewModel::getMdbxFolders)
            ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }
    val selectedMdbxFolders by selectedMdbxFoldersFlow.collectAsState(initial = emptyList())
    val isTopBarSyncing = selectedBitwardenVaultId?.let { vaultId ->
        bitwardenSyncStatusByVault[vaultId].isUserVisibleSyncInProgress()
    } == true
    val quickStatusBitwardenSyncState = remember(
        vaultRemarks,
        selectedBitwardenVaultId,
        bitwardenSyncStatusByVault,
        bitwardenVaults
    ) {
        val vaultId = selectedBitwardenVaultId ?: return@remember null
        val status = bitwardenSyncStatusByVault[vaultId] ?: return@remember null
        if (!status.isUserVisibleSyncInProgress()) return@remember null
        val vaultName = bitwardenVaults
            .firstOrNull { it.id == vaultId }
            ?.displayLabel(vaultRemarks)
            ?: "Bitwarden"
        QuickStatusBitwardenSyncState(
            vaultName = vaultName,
            isRunning = status.isRunning
        )
    }
    val quickStatusKeePassSyncState = takagi.ru.monica.ui.password.design.rememberGroupSync(
        selectedKeePassDatabase, localKeePassViewModel
    )?.takeIf {
        appSettings.passwordListQuickFolderPathBannerEnabled && !isAllView || it.isRunning ||
            it.hasCoordinatorError || it.status in setOf(KeePassSyncStatus.PENDING_UPLOAD,
                KeePassSyncStatus.REMOTE_CHANGED, KeePassSyncStatus.CONFLICT)
    }
    val isArchiveView = currentFilter is CategoryFilter.Archived
    val effectiveGroupMode = if (isLocalOnlyView) "none" else groupMode
    val effectiveStackCardMode = if (isLocalOnlyView) {
        StackCardMode.ALWAYS_EXPANDED
    } else {
        stackCardMode
    }
    val quickFoldersEnabledForCurrentFilter = false
    val quickFolderPathBannerEnabledForCurrentFilter =
        appSettings.passwordListQuickFolderPathBannerEnabled && !isAllView
    val quickStatusBannerEnabled = quickFolderPathBannerEnabledForCurrentFilter
    LaunchedEffect(quickStatusTransferState?.operationId, quickStatusBannerEnabled) {
        val state = quickStatusTransferState
        if (state == null) {
            showQuickStatusTransferDialog = false
            backgroundedTransferOperationId = null
            return@LaunchedEffect
        }
        if (!quickStatusBannerEnabled && state.operationId != backgroundedTransferOperationId) {
            showQuickStatusTransferDialog = true
        }
    }
    LaunchedEffect(quickStatusDeleteState?.operationId, quickStatusBannerEnabled) {
        val state = quickStatusDeleteState
        if (state == null) {
            showQuickStatusDeleteDialog = false
            backgroundedDeleteOperationId = null
            return@LaunchedEffect
        }
        if (!quickStatusBannerEnabled && state.operationId != backgroundedDeleteOperationId) {
            showQuickStatusDeleteDialog = true
        }
    }
    LaunchedEffect(
        quickStatusKeePassSyncState?.databaseId,
        quickStatusKeePassSyncState?.status,
        quickStatusKeePassSyncState?.phase,
        quickStatusKeePassSyncState?.coordinatorPhase,
        quickStatusKeePassSyncState?.coordinatorErrorKind,
        quickStatusKeePassSyncState?.coordinatorErrorMessage,
        quickStatusBannerEnabled
    ) {
        val state = quickStatusKeePassSyncState
        if (state == null) {
            showQuickStatusKeePassSyncDialog = false
            backgroundedKeePassSyncKey = null
            return@LaunchedEffect
        }
        val stateKey = state.dialogSuppressionKey()
        if (!quickStatusBannerEnabled && stateKey != backgroundedKeePassSyncKey) {
            showQuickStatusKeePassSyncDialog = true
        }
    }
    
    // 选择模式状态
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedItemKeys by remember { mutableStateOf(setOf<String>()) }
    var swipeSelectionAnchorKey by remember { mutableStateOf<String?>(null) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    var showMoveToCategoryDialog by remember { mutableStateOf(false) }
    var showManualStackConfirmDialog by remember { mutableStateOf(false) }
    var selectedManualStackMode by remember { mutableStateOf(ManualStackDialogMode.STACK) }
    
    // 详情对话框状态
    var showDetailDialog by remember { mutableStateOf(false) }
    var selectedPasswordForDetail by remember { mutableStateOf<takagi.ru.monica.data.PasswordEntry?>(null) }
    
    
    LaunchedEffect(currentFilter, nativeListRead.locked, nativeListRead.visible) {
        if (nativeScope == null) return@LaunchedEffect
        isSelectionMode = false
        selectedItemKeys = emptySet()
        swipeSelectionAnchorKey = null
        showBatchDeleteDialog = false
        showMoveToCategoryDialog = false
        showManualStackConfirmDialog = false
        showDetailDialog = false
        selectedPasswordForDetail = null
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val screenStrings = rememberScreenStrings()
    val activity = context as? FragmentActivity
    val biometricHelper = remember { BiometricHelper(context) }
    val canUseBiometric = activity != null && appSettings.biometricEnabled && biometricHelper.isBiometricAvailable()
    val database = remember { takagi.ru.monica.data.PasswordDatabase.getDatabase(context) }
    val attachmentParentIds by remember(database) {
        database.attachmentDao().observeParentsWithActiveAttachments()
    }.collectAsState(initial = emptyList())
    val activeAttachmentParentIds = remember(attachmentParentIds) {
        attachmentParentIds.toSet()
    }
    val bitwardenRepository = remember { takagi.ru.monica.bitwarden.repository.BitwardenRepository.getInstance(context) }
    val categoryFolderTransferMutex = remember { Mutex() }
    var categoryFolderTransferFailure by remember { mutableStateOf<Triple<Int, Int, String>?>(null) }
    // U7/R8：删源前降级确认门宿主状态（跨本窗格全部批量移动路径共享渲染）。
    val mappingDegradationGate = remember { takagi.ru.monica.ui.password.MappingDegradationGate() }

    fun transferCategoryFolder(
        category: Category,
        target: UnifiedMoveCategoryTarget,
        action: UnifiedMoveAction,
    ) {
        if (categoryFolderTransferMutex.isLocked) {
            Toast.makeText(
                context,
                screenStrings.get(R.string.category_folder_transfer_running),
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        coroutineScope.launch {
            categoryFolderTransferMutex.withLock {
                val targetLabel = buildMoveTargetLabel(
                    context = context,
                    target = target,
                    categories = categories,
                    keepassDatabases = keepassDatabases,
                    mdbxDatabases = mdbxDatabases,
                )
                try {
                    val result = executePasswordCategoryFolderTransfer(
                        context = context,
                        action = action,
                        sourceCategory = category,
                        selectedTarget = target,
                        categories = categories,
                        passwords = allPasswords,
                        secureItems = viewModel.getAllActiveSecureItemsAwait(),
                        passkeys = aggregateUiState.passkeys,
                        keepassDatabases = keepassDatabases,
                        mdbxDatabases = mdbxDatabases,
                        bitwardenVaults = bitwardenVaults,
                        localKeePassViewModel = localKeePassViewModel,
                        securityManager = securityManager,
                        passwordViewModel = viewModel,
                        aggregateViewModels = aggregateUiState.toPasswordBatchMoveViewModels(),
                        bitwardenRepository = bitwardenRepository,
                        onProgress = { processed, total ->
                            PasswordBatchTransferProgressTracker.update(
                                action = action,
                                targetLabel = targetLabel,
                                processed = processed,
                                total = total,
                            )
                        },
                        sourceDeleteGate = mappingDegradationGate.asSourceDeleteGate(),
                    )
                    if (result.isCompleteSuccess) {
                        PasswordBatchTransferProgressTracker.complete(
                            action = action,
                            targetLabel = targetLabel,
                            successCount = result.successCount.coerceAtLeast(result.folderCount),
                        )
                        Toast.makeText(
                            context,
                            screenStrings.get(
                                R.string.category_folder_transfer_success,
                                result.folderCount,
                                result.successCount,
                            ),
                            Toast.LENGTH_SHORT,
                        ).show()
                    } else {
                        PasswordBatchTransferProgressTracker.clear()
                        categoryFolderTransferFailure = Triple(
                            result.successCount,
                            result.failedCount,
                            result.failureMessages.joinToString("\n").take(1200),
                        )
                    }
                } catch (error: Exception) {
                    PasswordBatchTransferProgressTracker.clear()
                    // U7/R8/R-C：确认取消/再核验中止与删源失败呈现"源保留"类文案。
                    val failureDetail = passwordMoveFailureDetail(context, error)
                    categoryFolderTransferFailure = Triple(
                        0,
                        0,
                        failureDetail,
                    )
                }
            }
        }
    }
    val stackOrder = remember(context, effectiveGroupMode) {
        takagi.ru.monica.ui.password.PasswordStackOrder(context, effectiveGroupMode)
    }
    val stackRanks by stackOrder.ranks.collectAsState(initial = emptyMap())
    val aggregateStackRepository = remember(database) {
        takagi.ru.monica.repository.PasswordPageAggregateStackRepository(
            database.passwordPageAggregateStackDao()
        )
    }
    val aggregateStackEntries by remember(aggregateStackRepository) {
        aggregateStackRepository.observeAll()
    }.collectAsState(initial = emptyList())

    // Top actions menu and display options sheet state
    var topActionsMenuExpanded by remember { mutableStateOf(false) }
    var showDisplayOptionsSheet by remember { mutableStateOf(false) }
    LaunchedEffect(isAuthenticated) {
        if (!isAuthenticated) {
            topActionsMenuExpanded = false
        }
    }
    // Search state hoisted for morphing animation
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }


    // Handle back press for selection mode
    BackHandler(enabled = isSelectionMode) {
        isSelectionMode = false
        selectedItemKeys = emptySet()
        swipeSelectionAnchorKey = null
    }

    // 在归档页按返回键时，先退出归档回到密码主列表
    BackHandler(enabled = isArchiveView && !isSelectionMode && !isSearchExpanded) {
        viewModel.closeArchiveView()
    }
    // Category sheet state
    var isCategorySheetVisible by rememberSaveable { mutableStateOf(false) }
    var categoryPillBoundsInWindow by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }

    LaunchedEffect(isArchiveView) {
        if (isArchiveView && isCategorySheetVisible) {
            isCategorySheetVisible = false
        }
    }

    LaunchedEffect(aggregateStackRepository) {
        aggregateStackRepository.pruneDegenerateGroups()
    }
    
    // 添加触觉反馈
    val haptic = rememberHapticFeedback()
    val density = androidx.compose.ui.platform.LocalDensity.current
    
    // Pull-to-search/sync state (shared implementation)
    val triggerDistance = remember(density) { with(density) { PullSearchDefaults.TriggerDistance.toPx() } }
    val syncTriggerDistance = remember(density) { with(density) { 72.dp.toPx() } }
    val maxDragDistance = remember(density) { with(density) { 100.dp.toPx() } }
    val pullAction = rememberPullActionState(
        isBitwardenDatabaseView = isBitwardenDatabaseView,
        isSearchExpanded = isSearchExpanded,
        searchTriggerDistance = triggerDistance,
        syncTriggerDistance = syncTriggerDistance,
        maxDragDistance = maxDragDistance,
        bitwardenRepository = bitwardenRepository,
        onSearchTriggered = { isSearchExpanded = true }
    )
    
    // 添加单项删除对话框状态
    var itemToDelete by remember { mutableStateOf<takagi.ru.monica.data.PasswordEntry?>(null) }
    
    // 添加已删除项ID集合（用于在验证前隐藏项）
    var deletedItemIds by remember { mutableStateOf(setOf<Long>()) }
    
    // 堆叠展开状态 - 记录哪些分组已展开（托管到 ViewModel，导航返回后保持）
    val expandedGroups by viewModel.expandedGroups.collectAsState()
    var quickFilterFavorite by rememberSaveable { mutableStateOf(false) }
    var quickFilter2fa by rememberSaveable { mutableStateOf(false) }
    var quickFilterNotes by rememberSaveable { mutableStateOf(false) }
    var quickFilterPasskey by rememberSaveable { mutableStateOf(false) }
    var quickFilterBoundNote by rememberSaveable { mutableStateOf(false) }
    var quickFilterAttachments by rememberSaveable { mutableStateOf(false) }
    var quickFilterUncategorized by rememberSaveable { mutableStateOf(false) }
    var quickFilterLocalOnly by rememberSaveable { mutableStateOf(false) }
    var quickFilterManualStackOnly by rememberSaveable { mutableStateOf(false) }
    var quickFilterNeverStack by rememberSaveable { mutableStateOf(false) }
    var quickFilterUnstacked by rememberSaveable { mutableStateOf(false) }
    // WIFI 筛选走"按需出现"分支：只有数据库里存在 WIFI 条目才渲染 chip，
    // 也不写进用户的 [PasswordListQuickFilterItem] 清单，避免污染备份结构。
    var quickFilterWifi by rememberSaveable { mutableStateOf(false) }
    val hasAnyWifiEntry = remember(passwordEntries) {
        passwordEntries.any { it.isWifiEntry() }
    }
    LaunchedEffect(hasAnyWifiEntry) {
        if (!hasAnyWifiEntry) quickFilterWifi = false
    }
    // SSH 密钥筛选：与 WIFI 同样按需出现，不进入 [PasswordListQuickFilterItem] 清单。
    var quickFilterSshKey by rememberSaveable { mutableStateOf(false) }
    val hasAnySshKeyEntry = remember(passwordEntries) {
        passwordEntries.any { it.isSshKeyEntry() }
    }
    LaunchedEffect(hasAnySshKeyEntry) {
        if (!hasAnySshKeyEntry) quickFilterSshKey = false
    }
    var nativeOnly by rememberSaveable { mutableStateOf(false) }
    var quickFilterBarcode by rememberSaveable { mutableStateOf(false) }
    val nativeTokens = rememberNativeTokenList(mdbxViewModel, currentFilter, searchQuery,
        nativeOnly, { nativeOnly = !nativeOnly; selectedItemKeys = emptySet(); isSelectionMode = false }, onOpenApiTokens,
        includeTokens = !quickFilter2fa && !quickFilterNotes && !quickFilterPasskey &&
            !quickFilterBoundNote && !quickFilterAttachments && !quickFilterWifi && !quickFilterSshKey &&
            !quickFilterBarcode && !quickFilterLocalOnly && !quickFilterUncategorized &&
            (aggregateConfig?.selectedContentTypes.orEmpty().isEmpty() ||
                PasswordPageContentType.API_TOKEN in aggregateConfig?.selectedContentTypes.orEmpty()),
        favoritesOnly = quickFilterFavorite)
    val nativeTypeLabel = stringResource(R.string.entry_type_api_token)
    val nativePasswordCards = remember(nativeTokens.entries, nativeTypeLabel) {
        nativeTokens.entries.map { it.asPasswordCard(nativeTypeLabel) }
    }
    val hasAnyBarcodeEntry = remember(passwordEntries) {
        passwordEntries.any { it.isBarcodeEntry() }
    }
    LaunchedEffect(hasAnyBarcodeEntry) {
        if (!hasAnyBarcodeEntry) quickFilterBarcode = false
    }
    val configuredQuickFilterItems = remember(
        appSettings.passwordListQuickFilterItems, aggregateUiState.visibleContentTypes
    ) {
        appendAggregateContentQuickFilterItems(
            configuredItems = appSettings.passwordListQuickFilterItems,
            visibleTypes = aggregateUiState.visibleContentTypes,
            aggregateEnabled = true
        )
    }
    val quickFolderStyle = appSettings.passwordListQuickFolderStyle
    var quickFolderRootKey by rememberSaveable {
        mutableStateOf(currentFilter.toQuickFolderRootKeyOrNull() ?: QUICK_FOLDER_ROOT_ALL)
    }
    val outsideTapInteractionSource = remember { MutableInteractionSource() }
    val canCollapseExpandedGroups = effectiveStackCardMode == StackCardMode.AUTO && expandedGroups.isNotEmpty()

    // 当分组模式改变时,重置展开状态（初始值用 null 标记，重建时不误清空）
    val prevGroupMode = remember { mutableStateOf<String?>(null) }
    val prevStackCardMode = remember { mutableStateOf<StackCardMode?>(null) }
    LaunchedEffect(effectiveGroupMode, effectiveStackCardMode) {
        val prev1 = prevGroupMode.value
        val prev2 = prevStackCardMode.value
        if (prev1 != null && prev2 != null &&
            (effectiveGroupMode != prev1 || effectiveStackCardMode != prev2)) {
            viewModel.clearExpandedGroups()
        }
        prevGroupMode.value = effectiveGroupMode
        prevStackCardMode.value = effectiveStackCardMode
    }

    LaunchedEffect(configuredQuickFilterItems) {
        if (takagi.ru.monica.data.PasswordListQuickFilterItem.FAVORITE !in configuredQuickFilterItems) {
            quickFilterFavorite = false
        }
        if (takagi.ru.monica.data.PasswordListQuickFilterItem.TWO_FA !in configuredQuickFilterItems) {
            quickFilter2fa = false
        }
        if (takagi.ru.monica.data.PasswordListQuickFilterItem.NOTES !in configuredQuickFilterItems) {
            quickFilterNotes = false
        }
        if (takagi.ru.monica.data.PasswordListQuickFilterItem.PASSKEY !in configuredQuickFilterItems) {
            quickFilterPasskey = false
        }
        if (takagi.ru.monica.data.PasswordListQuickFilterItem.NOTE !in configuredQuickFilterItems) {
            quickFilterBoundNote = false
        }
        if (takagi.ru.monica.data.PasswordListQuickFilterItem.ATTACHMENTS !in configuredQuickFilterItems) {
            quickFilterAttachments = false
        }
        if (takagi.ru.monica.data.PasswordListQuickFilterItem.UNCATEGORIZED !in configuredQuickFilterItems) {
            quickFilterUncategorized = false
        }
        if (takagi.ru.monica.data.PasswordListQuickFilterItem.LOCAL_ONLY !in configuredQuickFilterItems) {
            quickFilterLocalOnly = false
        }
        if (takagi.ru.monica.data.PasswordListQuickFilterItem.MANUAL_STACK_ONLY !in configuredQuickFilterItems) {
            quickFilterManualStackOnly = false
        }
        if (takagi.ru.monica.data.PasswordListQuickFilterItem.NEVER_STACK !in configuredQuickFilterItems) {
            quickFilterNeverStack = false
        }
        if (takagi.ru.monica.data.PasswordListQuickFilterItem.UNSTACKED !in configuredQuickFilterItems) {
            quickFilterUnstacked = false
        }
    }

    LaunchedEffect(currentFilter) {
        currentFilter.toQuickFolderRootKeyOrNull()?.let { key ->
            quickFolderRootKey = key
        }
    }

    val quickFolderUiState = rememberPasswordListQuickFolderUiState(
        context = context,
        appSettings = appSettings,
        currentFilter = currentFilter,
        categories = categories,
        searchQuery = searchQuery,
        passwordEntries = passwordEntries,
        allPasswords = allPasswords,
        keepassDatabases = keepassDatabases,
        keepassGroupsForSelectedDb = keepassGroupsForSelectedDb,
        bitwardenVaults = bitwardenVaults,
        selectedBitwardenFolders = selectedBitwardenFolders,
        mdbxDatabases = mdbxDatabases,
        selectedMdbxFolders = selectedMdbxFolders,
        quickFolderRootKey = quickFolderRootKey,
        quickFoldersEnabledForCurrentFilter = quickFoldersEnabledForCurrentFilter,
        quickFolderPathBannerEnabledForCurrentFilter = quickFolderPathBannerEnabledForCurrentFilter
    )
    val quickFolderSystemBackTarget = quickFolderUiState.systemBackTarget
    val quickFolderShortcuts = quickFolderUiState.shortcuts
    val categoryMenuQuickFolderShortcuts = quickFolderUiState.categoryMenuShortcuts
    val quickFolderBreadcrumbs = quickFolderUiState.breadcrumbs

    BackHandler(
        enabled = !isSearchExpanded &&
            !isSelectionMode &&
            !isArchiveView &&
            quickFolderSystemBackTarget != null
    ) {
        viewModel.setCategoryFilter(requireNotNull(quickFolderSystemBackTarget))
    }

    val shouldLoadManualStackMetadata =
        effectiveStackCardMode != StackCardMode.ALWAYS_EXPANDED ||
            quickFilterManualStackOnly ||
            quickFilterNeverStack ||
            quickFilterUnstacked

    val canReadGroups = selectedMdbxDatabaseId == null ||
        (isAuthenticated && sessionUnlocked && selectedMdbxDatabase != null)
    val stackScope = if (selectedMdbxDatabase != null && canReadGroups) {
        val lockGeneration by SessionManager.lockGeneration.collectAsState()
        val readGeneration by SecurityManager.dataReadGeneration.collectAsState()
        MdbxStackScope(currentFilter, selectedMdbxDatabase.resolvedActiveFilePath(),
            selectedMdbxDatabase.lastSyncedAt, lockGeneration, readGeneration)
    } else null
    // Native fields belong to this exact file revision, even if an external editor kept the timestamps.
    val nativeStackFields = if (nativeScope != null && shouldLoadManualStackMetadata) snapshot?.stackFields else null
    val loadSharedStackFields = nativeScope == null && shouldLoadManualStackMetadata
    val manualStackEntryRevisions = remember(passwordEntries, deletedItemIds, loadSharedStackFields) {
        if (!loadSharedStackFields) return@remember emptyList()
        passwordEntries
            .asSequence()
            .filter { entry -> entry.id !in deletedItemIds }
            .map { entry ->
                PasswordGroupingEntryRevision(
                    id = entry.id,
                    updatedAtMillis = entry.updatedAt.time,
                    mdbxNativeRef = entry.mdbxNativeRef,
                )
            }
            .toList()
    }
    val retainedState = aggregateRetainedStateViewModel.retainedState
    var stackMetadata by remember(retainedState, manualStackEntryRevisions, stackScope, canReadGroups) {
        val seed = if (canReadGroups && manualStackEntryRevisions.isNotEmpty()) {
            retainedState.seedManualStackMetadata(manualStackEntryRevisions, stackScope)
        } else null
        mutableStateOf(seed)
    }
    val hasManualStackMetadataForCurrentInputs = canReadGroups && (manualStackEntryRevisions.isEmpty() || stackMetadata != null)
    val effectiveManualStackGroupByEntryId = nativeStackFields?.groupByEntryId
        ?: stackMetadata?.manualStackGroupByEntryId.orEmpty()
    val noStackIds = nativeStackFields?.noStackEntryIds ?: stackMetadata?.noStackEntryIds.orEmpty()
    val effectiveNoStackEntryIds = remember(noStackIds, aggregateStackEntries) {
        if (aggregateStackEntries.isEmpty()) noStackIds else noStackIds + aggregateStackEntries
            .filter { it.stackOrder < 0 }
            .mapNotNull { it.itemKey.removePrefix("password:").toLongOrNull() }
    }
    val groupingConfig = remember(
        isLocalOnlyView,
        effectiveStackCardMode,
        effectiveGroupMode,
        appSettings.passwordWebsiteStackMatchMode,
        effectiveNoStackEntryIds,
        effectiveManualStackGroupByEntryId,
        screenStrings
    ) {
        PasswordGroupingConfig(
            isLocalOnlyView = isLocalOnlyView,
            effectiveStackCardMode = effectiveStackCardMode,
            effectiveGroupMode = effectiveGroupMode,
            websiteStackMatchMode = appSettings.passwordWebsiteStackMatchMode,
            effectiveNoStackEntryIds = effectiveNoStackEntryIds,
            effectiveManualStackGroupByEntryId = effectiveManualStackGroupByEntryId,
            untitledLabel = screenStrings.get(R.string.untitled)
        )
    }
    
    val contentBlockTypes by viewModel.contentBlockTypes.collectAsState()
    val tagFilter = rememberPasswordTagFilter(
        viewModel, passwordEntries, nativeListRead, mdbxDatabases, bitwardenVaults, bitwardenRepository,
        selectedMdbxDatabaseId, selectedBitwardenVaultId,
        enabled = isAuthenticated && !isArchiveView,
    )
    val selectedTags by tagFilter.selection
    val hasAdditionalFilters = selectedTags.isNotEmpty() || aggregateUiState.hasActiveContentTypeFilter ||
        nativeTokens.onlyTokens || quickFilterFavorite || quickFilter2fa || quickFilterNotes ||
        quickFilterPasskey || quickFilterBoundNote || quickFilterAttachments || quickFilterUncategorized ||
        quickFilterLocalOnly || quickFilterManualStackOnly || quickFilterNeverStack || quickFilterUnstacked ||
        quickFilterWifi || quickFilterSshKey || quickFilterBarcode
    val emptyStateMessage = resolvePasswordListEmptyStateMessage(
        currentFilter = currentFilter,
        searchQuery = searchQuery,
        hasAdditionalFilters = hasAdditionalFilters,
        quickFoldersEnabledForCurrentFilter = quickFoldersEnabledForCurrentFilter,
        hasQuickFolderShortcuts = quickFolderShortcuts.isNotEmpty() ||
            (appSettings.passwordListCategoryQuickFiltersEnabled && categoryMenuQuickFolderShortcuts.isNotEmpty())
    )
    val preStackFilteredPasswordEntries = remember(
        tagFilter.byId, selectedTags,
        contentBlockTypes,
        nativePasswordCards,
        nativeTokens.onlyTokens,
        passwordEntries,
        deletedItemIds,
        quickFoldersEnabledForCurrentFilter,
        currentFilter,
        configuredQuickFilterItems,
        quickFilterFavorite,
        quickFilter2fa,
        quickFilterNotes,
        quickFilterPasskey,
        quickFilterBoundNote,
        quickFilterAttachments,
        activeAttachmentParentIds,
        quickFilterUncategorized,
        quickFilterLocalOnly,
        quickFilterNeverStack,
        quickFilterWifi,
        quickFilterSshKey,
        quickFilterBarcode,
        effectiveNoStackEntryIds,
        aggregateUiState.hasActiveContentTypeFilter,
        aggregateUiState.contentTypeFilterTypes
    ) {
        filterPreStackPasswordEntries(
            passwordEntries = if (!nativeTokens.onlyTokens && selectedTags.isEmpty()) passwordEntries
            else passwordEntries.filter { entry ->
                (!nativeTokens.onlyTokens || entry.isApiTokenEntry()) &&
                    tagFilter.byId[entry.id].orEmpty().containsAll(selectedTags)
            },
            deletedItemIds = deletedItemIds,
            quickFoldersEnabledForCurrentFilter = quickFoldersEnabledForCurrentFilter,
            currentFilter = currentFilter,
            configuredQuickFilterItems = configuredQuickFilterItems,
            quickFilterFavorite = quickFilterFavorite,
            quickFilter2fa = quickFilter2fa,
            quickFilterNotes = quickFilterNotes,
            quickFilterPasskey = quickFilterPasskey,
            quickFilterBoundNote = quickFilterBoundNote,
            quickFilterAttachments = quickFilterAttachments,
            activeAttachmentParentIds = activeAttachmentParentIds,
            quickFilterUncategorized = quickFilterUncategorized,
            quickFilterLocalOnly = quickFilterLocalOnly,
            quickFilterNeverStack = quickFilterNeverStack,
            quickFilterWifi = quickFilterWifi,
            quickFilterSshKey = quickFilterSshKey,
            quickFilterBarcode = quickFilterBarcode,
            effectiveNoStackEntryIds = effectiveNoStackEntryIds,
            hasActiveContentTypeFilter = aggregateUiState.hasActiveContentTypeFilter,
            contentBlockTypes = contentBlockTypes,
            contentTypeFilterTypes = aggregateUiState.contentTypeFilterTypes
        ) + nativePasswordCards.filterNot {
            selectedTags.isNotEmpty() || (quickFilterNeverStack && it.id !in effectiveNoStackEntryIds)
        }
    }

    val preStackFilteredAggregateItems = remember(
        snapshot, selectedTags,
        nativeTokens.onlyTokens,
        aggregateUiState.visibleItems,
        configuredQuickFilterItems,
        quickFilterFavorite,
        quickFilter2fa,
        quickFilterNotes,
        quickFilterUncategorized,
        quickFilterLocalOnly,
        quickFilterWifi,
        quickFilterSshKey,
        quickFilterBarcode,
        quickFilterNeverStack,
        currentFilter,
        effectiveStackCardMode
    ) {
        filterPasswordAggregateItemsByQuickFilters(
            items = when {
                nativeTokens.onlyTokens -> emptyList()
                selectedTags.isEmpty() -> aggregateUiState.visibleItems
                else -> aggregateUiState.visibleItems.filter { item ->
                    snapshot?.tagsById?.get(item.secureItemId ?: item.passkeyRecordId).orEmpty().containsAll(selectedTags)
                }
            },
            currentFilter = currentFilter,
            configuredQuickFilterItems = configuredQuickFilterItems,
            quickFilterFavorite = quickFilterFavorite,
            quickFilter2fa = quickFilter2fa,
            quickFilterNotes = quickFilterNotes,
            quickFilterUncategorized = quickFilterUncategorized,
            quickFilterLocalOnly = quickFilterLocalOnly,
            quickFilterWifi = quickFilterWifi,
            quickFilterSshKey = quickFilterSshKey,
            quickFilterBarcode = quickFilterBarcode,
            quickFilterManualStackOnly = false,
            quickFilterNeverStack = quickFilterNeverStack,
            quickFilterUnstacked = false,
            effectiveStackCardMode = effectiveStackCardMode,
            manualStackedKeys = emptySet()
        )
    }
    val manualAggregateStackBuildResult = remember(
        aggregateStackEntries,
        preStackFilteredPasswordEntries,
        preStackFilteredAggregateItems
    ) {
        buildPasswordAggregateManualStackGroups(
            stackEntries = aggregateStackEntries,
            passwords = preStackFilteredPasswordEntries,
            aggregateItems = preStackFilteredAggregateItems
        )
    }
    val validAggregateStackedItemKeys = remember(manualAggregateStackBuildResult.stackedItemKeys) {
        manualAggregateStackBuildResult.stackedItemKeys
    }
    val visiblePasswordEntries = remember(
        preStackFilteredPasswordEntries,
        configuredQuickFilterItems,
        quickFilterManualStackOnly,
        quickFilterUnstacked,
        effectiveStackCardMode,
        effectiveManualStackGroupByEntryId,
        validAggregateStackedItemKeys,
        manualAggregateStackBuildResult.stackedPasswordIds,
        groupingConfig
    ) {
        filterPasswordEntriesByStackQuickFilters(
            items = preStackFilteredPasswordEntries,
            configuredQuickFilterItems = configuredQuickFilterItems,
            quickFilterManualStackOnly = quickFilterManualStackOnly,
            quickFilterUnstacked = quickFilterUnstacked,
            effectiveStackCardMode = effectiveStackCardMode,
            effectiveManualStackGroupByEntryId = effectiveManualStackGroupByEntryId,
            aggregateManualStackedItemKeys = validAggregateStackedItemKeys,
            aggregateManualStackedPasswordIds = manualAggregateStackBuildResult.stackedPasswordIds,
            groupingConfig = groupingConfig
        )
    }
    val visibleAggregateItems = remember(
        preStackFilteredAggregateItems,
        configuredQuickFilterItems,
        quickFilterManualStackOnly,
        quickFilterUnstacked,
        quickFilterWifi,
        quickFilterSshKey,
        quickFilterBarcode,
        effectiveStackCardMode,
        validAggregateStackedItemKeys
    ) {
        filterPasswordAggregateItemsByQuickFilters(
            items = preStackFilteredAggregateItems,
            currentFilter = currentFilter,
            configuredQuickFilterItems = configuredQuickFilterItems,
            quickFilterFavorite = false,
            quickFilter2fa = false,
            quickFilterNotes = false,
            quickFilterUncategorized = false,
            quickFilterLocalOnly = false,
            quickFilterWifi = quickFilterWifi,
            quickFilterSshKey = quickFilterSshKey,
            quickFilterBarcode = quickFilterBarcode,
            quickFilterManualStackOnly = quickFilterManualStackOnly,
            quickFilterNeverStack = false,
            quickFilterUnstacked = quickFilterUnstacked,
            effectiveStackCardMode = effectiveStackCardMode,
            manualStackedKeys = validAggregateStackedItemKeys
        )
    }
    LaunchedEffect(isSelectionMode, selectedItemKeys) {
        if (isSelectionMode && selectedItemKeys.isEmpty()) {
            isSelectionMode = false
        }
        if (selectedItemKeys.isEmpty()) {
            swipeSelectionAnchorKey = null
        }
    }

    LaunchedEffect(retainedState, manualStackEntryRevisions, stackScope, canReadGroups) {
        if (!canReadGroups || hasManualStackMetadataForCurrentInputs) return@LaunchedEffect
        val generation = retainedState.currentGeneration()
        val allIds = manualStackEntryRevisions.map(PasswordGroupingEntryRevision::id)
        val fieldMap = withContext(Dispatchers.IO) {
            viewModel.getCustomFieldsByEntryIds(allIds, stackOnly = true)
        }
        val metadata = withContext(Dispatchers.Default) {
            val fields = takagi.ru.monica.data.model.PasswordStackFields.from(fieldMap)
            PasswordManualStackMetadata(manualStackEntryRevisions, fields.groupByEntryId, fields.noStackEntryIds, stackScope)
        }
        if (generation != retainedState.currentGeneration()) return@LaunchedEffect
        if (stackScope != null && (!SessionManager.isUnlocked.value ||
                stackScope.lockGeneration != SessionManager.lockGeneration.value ||
                stackScope.readGeneration != SecurityManager.dataReadGeneration.value)) return@LaunchedEffect
        stackMetadata = metadata
        retainedState.updateManualStackMetadata(metadata)
    }

    // 根据分组模式对密码进行分组（后台线程计算，避免阻塞首滑）
    val visiblePasswordsForAutoGrouping = remember(
        visiblePasswordEntries,
        manualAggregateStackBuildResult.stackedPasswordIds
    ) {
        visiblePasswordEntries.filter { it.id !in manualAggregateStackBuildResult.stackedPasswordIds }
    }
    val groupingSnapshotKey = remember(visiblePasswordsForAutoGrouping, groupingConfig, stackScope) {
        PasswordGroupingSnapshotKey(
            sourceEntries = visiblePasswordsForAutoGrouping,
            config = groupingConfig,
            scope = stackScope,
        )
    }
    val groupSource = remember(
        nativeScope?.databaseId, nativeListRead.readGeneration, nativeListRead.foreground,
        selectedMdbxDatabaseId, stackScope?.activePath, stackScope?.lockGeneration,
        stackScope?.readGeneration, canReadGroups,
    ) { Any() }
    val initialRetainedGroupingSeed = remember(groupSource) {
        // The retained grouping is safe to show while metadata is being refreshed:
        // the input snapshot still carries the previous complete list and the
        // async computation below will replace it once the current data is ready.
        if (canReadGroups) retainedState.groupingSeed(groupingSnapshotKey)
            .takeIf { nativeScope == null || it.isExactMatch } else null
    }
    // Keep the last complete grouping visible while a new folder is being calculated. Resetting
    // this state with groupingSnapshotKey causes a full-screen loading flash on every folder hop.
    var groupedPasswords by remember(groupSource) {
        mutableStateOf(initialRetainedGroupingSeed?.groups.orEmpty())
    }
    var completedGroupingSnapshotKey by remember(groupSource) {
        mutableStateOf(
            if (initialRetainedGroupingSeed?.hasSnapshot == true) groupingSnapshotKey else null
        )
    }
    // A small verified file or narrow search can use the worker's grouping rules in this frame.
    val groupImmediately = (nativeRows != null || selectedMdbxDatabaseId != null && searchQuery.isNotBlank()) &&
        hasManualStackMetadataForCurrentInputs && visiblePasswordsForAutoGrouping.size <= 8 &&
        visiblePasswordsForAutoGrouping.sumOf {
            it.title.length.toLong() + it.website.length + it.notes.length + it.appName.length + it.appPackageName.length +
                it.username.length + it.email.length + it.phone.length + it.passwordGroupId.orEmpty().length +
                it.replicaGroupId.orEmpty().length + it.keepassGroupPath.orEmpty().length
        } <= 4096L
    val immediateGroups = remember(groupingSnapshotKey, groupImmediately) {
        if (groupImmediately) buildGroupedPasswordsForEntries(visiblePasswordsForAutoGrouping, groupingConfig) else null
    }
    val hasGroupedPasswordsReadyForCurrentInputs = immediateGroups != null ||
        (hasManualStackMetadataForCurrentInputs && completedGroupingSnapshotKey == groupingSnapshotKey)
    LaunchedEffect(groupingSnapshotKey, hasManualStackMetadataForCurrentInputs, groupImmediately, groupSource) {
        val generation = retainedState.currentGeneration()
        val sourceEntries = visiblePasswordsForAutoGrouping
        if (!hasManualStackMetadataForCurrentInputs) return@LaunchedEffect
        if (immediateGroups != null) {
            groupedPasswords = immediateGroups
            completedGroupingSnapshotKey = groupingSnapshotKey
            retainedState.updateGroupingIfCurrent(generation, groupingSnapshotKey, immediateGroups)
            return@LaunchedEffect
        }
        val retainedSeed = aggregateRetainedStateViewModel.retainedState.groupingSeed(groupingSnapshotKey)
        if (retainedSeed.hasSnapshot && (nativeScope == null || retainedSeed.isExactMatch)) {
            groupedPasswords = retainedSeed.groups
            completedGroupingSnapshotKey = groupingSnapshotKey
            // Compatible snapshots may still have outdated manual-stack metadata.
            // Only the exact input/configuration match can skip the background work.
            if (retainedSeed.isExactMatch) return@LaunchedEffect
        }
        if (sourceEntries.isEmpty()) {
            groupedPasswords = emptyMap()
            completedGroupingSnapshotKey = groupingSnapshotKey
            aggregateRetainedStateViewModel.retainedState.updateGroupingIfCurrent(
                expectedGeneration = generation,
                key = groupingSnapshotKey,
                groups = emptyMap(),
            )
            return@LaunchedEffect
        }
        val expandedFile = takagi.ru.monica.BuildConfig.DRIVE_SYNC_LAB &&
            (nativeRows != null || selectedMdbxDatabaseId != null)
        val computedGroups = withContext(Dispatchers.Default) {
            // Website normalization, project matching and sorting must not run during composition.
            if (expandedFile) {
                tryGroupExpandedProjects(sourceEntries, groupingConfig)?.let { return@withContext it }
            }
            buildGroupedPasswordsForEntries(sourceEntries, groupingConfig)
        }
        if (generation != retainedState.currentGeneration()) return@LaunchedEffect
        groupedPasswords = computedGroups
        completedGroupingSnapshotKey = groupingSnapshotKey
        aggregateRetainedStateViewModel.retainedState.updateGroupingIfCurrent(
            expectedGeneration = generation,
            key = groupingSnapshotKey,
            groups = computedGroups,
        )
    }

    val groupedPasswordsForRender = immediateGroups ?: remember(
        groupedPasswords,
        hasGroupedPasswordsReadyForCurrentInputs,
    ) {
        resolvePasswordGroupsForRender(
            groupedPasswords = groupedPasswords,
            hasGroupedPasswordsReadyForCurrentInputs = hasGroupedPasswordsReadyForCurrentInputs,
        )
    }

    val shouldRenderPasswordGroups = remember(aggregateUiState.displayedContentTypes) {
        PasswordPageContentType.PASSWORD in aggregateUiState.displayedContentTypes ||
            PasswordPageContentType.AUTHENTICATOR in aggregateUiState.displayedContentTypes ||
            PasswordPageContentType.PASSKEY in aggregateUiState.displayedContentTypes
    }
    val visiblePasswordIds = remember(visiblePasswordsForAutoGrouping) {
        visiblePasswordsForAutoGrouping.map(PasswordEntry::id)
    }
    val groupedPasswordIds = remember(groupedPasswordsForRender) {
        buildList {
            groupedPasswordsForRender.values.forEach { group -> group.mapTo(this, PasswordEntry::id) }
        }
    }
    // 首次进入页面后保持稳定态，避免目录切换/返回父级时重复触发首帧门控
    var hasCompletedInitialPasswordListStabilization by rememberSaveable {
        mutableStateOf(initialRetainedGroupingSeed?.hasSnapshot == true)
    }
    val initialRenderState = remember(
        hasCompletedInitialPasswordListStabilization,
        passwordEntriesReady,
        allPasswordsReady,
        categoriesReady,
        shouldRenderPasswordGroups,
        visiblePasswordIds,
        groupedPasswordIds,
        hasGroupedPasswordsReadyForCurrentInputs,
        aggregateUiState.displayedContentTypes,
        searchQuery
    ) {
        resolvePasswordListInitialRenderState(
            hasCompletedInitialPasswordListStabilization = hasCompletedInitialPasswordListStabilization,
            passwordEntriesReady = passwordEntriesReady,
            allPasswordsForUiReady = allPasswordsReady,
            categoriesReady = categoriesReady,
            shouldRenderPasswordGroups = shouldRenderPasswordGroups,
            hasGroupedPasswordsReadyForCurrentInputs = hasGroupedPasswordsReadyForCurrentInputs,
            visiblePasswordIds = visiblePasswordIds,
            groupedPasswordIds = groupedPasswordIds,
            displayedContentTypes = aggregateUiState.displayedContentTypes,
            searchQuery = searchQuery
        )
    }
    val isPasswordPageListModelReady = initialRenderState.isPasswordPageListModelReady
    LaunchedEffect(initialRenderState.isPasswordListDataLoaded, isPasswordPageListModelReady) {
        if (initialRenderState.isPasswordListDataLoaded && isPasswordPageListModelReady) {
            hasCompletedInitialPasswordListStabilization = true
        }
    }
    val shouldGateInitialPasswordFirstFrame = initialRenderState.shouldGateInitialContent
    val effectiveVisibleAggregateItems = remember(
        shouldGateInitialPasswordFirstFrame,
        visibleAggregateItems,
        manualAggregateStackBuildResult.stackedAggregateKeys
    ) {
        if (shouldGateInitialPasswordFirstFrame) {
            emptyList()
        } else {
            visibleAggregateItems.filter { item ->
                item.key !in manualAggregateStackBuildResult.stackedAggregateKeys
            }
        }
    }
    val effectiveQuickFolderShortcuts = remember(
        shouldGateInitialPasswordFirstFrame,
        quickFolderShortcuts
    ) {
        if (shouldGateInitialPasswordFirstFrame) emptyList() else quickFolderShortcuts
    }
    val effectiveCategoryQuickFilterShortcuts = remember(
        shouldGateInitialPasswordFirstFrame,
        appSettings.passwordListCategoryQuickFiltersEnabled,
        currentFilter,
        categoryMenuQuickFolderShortcuts
    ) {
        if (shouldGateInitialPasswordFirstFrame || !appSettings.passwordListCategoryQuickFiltersEnabled) {
            emptyList()
        } else {
            when (currentFilter) {
                is CategoryFilter.BitwardenVault,
                is CategoryFilter.BitwardenFolderFilter ->
                    categoryMenuQuickFolderShortcuts.filterNot { it.isBack }
                else -> categoryMenuQuickFolderShortcuts
            }
        }
    }
    val effectiveQuickFolderCardShortcuts = remember(
        appSettings.passwordListCategoryQuickFiltersEnabled,
        effectiveQuickFolderShortcuts
    ) {
        if (appSettings.passwordListCategoryQuickFiltersEnabled) {
            emptyList()
        } else {
            effectiveQuickFolderShortcuts
        }
    }
    val effectiveQuickFolderBreadcrumbs = remember(
        shouldGateInitialPasswordFirstFrame,
        quickFolderBreadcrumbs
    ) {
        if (shouldGateInitialPasswordFirstFrame) emptyList() else quickFolderBreadcrumbs
    }
    val passwordPageListItems = remember(
        aggregateUiState.displayedContentTypes,
        groupedPasswordsForRender,
        effectiveVisibleAggregateItems,
        effectiveGroupMode,
        manualAggregateStackBuildResult.groups,
        stackRanks,
    ) {
        buildPasswordPageListItems(
            selectedContentTypes = aggregateUiState.displayedContentTypes,
            groupedPasswords = groupedPasswordsForRender,
            supplementaryItems = effectiveVisibleAggregateItems,
            groupMode = effectiveGroupMode,
            manualStackGroups = manualAggregateStackBuildResult.groups,
            stackRanks = stackRanks,
        )
    }
    val passwordPageListItemKeys = remember(passwordPageListItems) {
        passwordPageListItems.map { item -> item.key }
    }
    val passwordPageListItemKeySet = remember(passwordPageListItemKeys) {
        passwordPageListItemKeys.toSet()
    }
    val visibleSelectableKeys = if (isSelectionMode || selectedItemKeys.isNotEmpty()) {
        remember(passwordPageListItems) {
            flattenPasswordPageCardItems(passwordPageListItems).mapTo(linkedSetOf()) { it.key }
        }
    } else {
        emptySet()
    }
    val selectedProjectCount = remember(selectedItemKeys, passwordEntries) {
        takagi.ru.monica.ui.password.selectedPasswordProjectCount(selectedItemKeys, passwordEntries)
    }
    val selectedPageCards = remember(passwordPageListItems, selectedItemKeys) {
        resolveSelectedPasswordPageCardItems(
            items = passwordPageListItems,
            selectedKeys = selectedItemKeys
        )
    }
    val selectedPasswords = remember(selectedPageCards) {
        selectedPageCards.mapNotNullTo(linkedSetOf<Long>()) { card -> card.passwordId }
    }
    val selectedSupplementaryItems = remember(selectedPageCards) {
        selectedPageCards.mapNotNull { card -> card.toSelectedSupplementaryItemOrNull() }
    }
    val hasSelectedSupplementaryItems = remember(selectedSupplementaryItems) {
        selectedSupplementaryItems.isNotEmpty()
    }

    LaunchedEffect(visibleSelectableKeys) {
        if (selectedItemKeys.isEmpty()) return@LaunchedEffect
        selectedItemKeys = selectedItemKeys.intersect(visibleSelectableKeys)
    }
    val hasVisibleQuickFilters = remember(
        appSettings.passwordListQuickFiltersEnabled,
        configuredQuickFilterItems,
        aggregateUiState.visibleContentTypes,
        shouldGateInitialPasswordFirstFrame,
        hasAnyWifiEntry,
        hasAnySshKeyEntry,
        hasAnyBarcodeEntry
    ) {
        if (shouldGateInitialPasswordFirstFrame) return@remember false
        val hasConfiguredChips = appSettings.passwordListQuickFiltersEnabled &&
            configuredQuickFilterItems.any { item ->
                shouldShowQuickFilterItem(item, aggregateUiState.visibleContentTypes)
            }
        // WIFI / SSH chip 无需 quickFilters 设置开关——"有数据就冒出来"语义。
        hasConfiguredChips || hasAnyWifiEntry || hasAnySshKeyEntry || hasAnyBarcodeEntry
    }
    val hasVisibleCategoryQuickFilters = remember(
        effectiveCategoryQuickFilterShortcuts
    ) {
        effectiveCategoryQuickFilterShortcuts.isNotEmpty()
    }
    val listTransition = rememberKeePassListTransition(
        nativeListRead,
        selectedKeePassDatabase?.name.orEmpty(),
        ready = nativeRows != null && aggregateUiState.isReady && hasGroupedPasswordsReadyForCurrentInputs && isPasswordPageListModelReady,
    )
    val allVaultLoadingState = takagi.ru.monica.ui.password.rememberAllVaultLoadingState(
        enabled = isAllView,
        listPreparing = shouldGateInitialPasswordFirstFrame || !aggregateUiState.isReady ||
            !hasGroupedPasswordsReadyForCurrentInputs || !isPasswordPageListModelReady,
    )
    val keePassFileActions = baseKeePassFileActions?.withListTransition(listTransition, nativeListRead)
    val groupEditor = takagi.ru.monica.ui.password.design.rememberGroupEditor(keePassFileActions, viewModel, localKeePassViewModel)
    val databaseLockStatus = takagi.ru.monica.ui.password.rememberDatabaseLockStatus(
        currentFilter, bitwardenVaults, nativeListRead, securityManager, viewModel)
    val hasQuickStatusProgress =
        quickStatusTransferState != null ||
            quickStatusDeleteState != null ||
            quickStatusBitwardenSyncState != null
    val showPinnedQuickFolderPathBanner =
        databaseLockStatus != null || listTransition != null || allVaultLoadingState != null || quickStatusBannerEnabled &&
            (effectiveQuickFolderBreadcrumbs.isNotEmpty() || hasQuickStatusProgress || keePassFileActions?.showStatus == true)
    val hasScrollableHeaderContent = remember(
        hasVisibleQuickFilters,
        hasVisibleCategoryQuickFilters,
        effectiveQuickFolderCardShortcuts,
        showPinnedQuickFolderPathBanner
    ) {
        hasVisibleQuickFilters ||
            hasVisibleCategoryQuickFilters ||
            effectiveQuickFolderCardShortcuts.isNotEmpty() ||
            showPinnedQuickFolderPathBanner
    }
    val hasVisibleListItems = passwordPageListItems.isNotEmpty()
    val usesLazyColumn = remember(
        isPasswordPageListModelReady,
        hasVisibleListItems,
        hasScrollableHeaderContent,
        searchQuery,
        visiblePasswordEntries,
        effectiveVisibleAggregateItems
    ) {
        if (!isPasswordPageListModelReady) {
            visiblePasswordEntries.isNotEmpty() ||
                effectiveVisibleAggregateItems.isNotEmpty() ||
                hasScrollableHeaderContent ||
                searchQuery.isNotEmpty()
        } else {
            hasVisibleListItems || hasScrollableHeaderContent || searchQuery.isNotEmpty()
        }
    }
    // Empty content is independent of whether headers require a LazyColumn.
    // A locked, pending or failed source must not be described as an empty vault.
    val shouldShowEmptyState = isPasswordPageListModelReady && aggregateUiState.isReady &&
        !hasVisibleListItems && !shouldGateInitialPasswordFirstFrame &&
        nativeTokens.entries.isEmpty() && !nativeTokens.loading && !nativeTokens.failed &&
        databaseLockStatus == null && listTransition == null && allVaultLoadingState == null
    var showEmptyStateWithHeaders by remember(currentFilter, searchQuery, shouldShowEmptyState) {
        mutableStateOf(false)
    }
    LaunchedEffect(currentFilter, searchQuery, shouldShowEmptyState) {
        if (!shouldShowEmptyState) {
            showEmptyStateWithHeaders = false
            return@LaunchedEffect
        }
        delay(PASSWORD_EMPTY_STATE_DEBOUNCE_MS)
        showEmptyStateWithHeaders = true
    }
    val listState = rememberPasswordListLazyListState(
        viewModel = viewModel,
        currentListItemKeys = passwordPageListItemKeys,
        currentListItemKeySet = passwordPageListItemKeySet,
        scrollToTopRequestKey = scrollToTopRequestKey,
        fastScrollRequestKey = fastScrollRequestKey,
        // A request recomposes this call via fastScrollRequestKey. Ordinary list
        // scrolling must not subscribe the whole page to progress feedback.
        fastScrollProgress = viewModel.fastScrollProgress.value,
        waitingForList = listTransition != null,
        allowScrollPositionPersistence =
            listTransition == null && isPasswordPageListModelReady &&
                hasVisibleListItems &&
                !shouldGateInitialPasswordFirstFrame,
        onBackToTopVisibilityChange = onBackToTopVisibilityChange
    )
    var lastHandledFilterForScrollReset by remember {
        mutableStateOf<CategoryFilter?>(null)
    }
    LaunchedEffect(currentFilter, usesLazyColumn, listTransition != null) {
        if (listTransition != null) return@LaunchedEffect
        val previousFilter = lastHandledFilterForScrollReset
        if (previousFilter == null) {
            lastHandledFilterForScrollReset = currentFilter
            return@LaunchedEffect
        }
        if (previousFilter == currentFilter) {
            return@LaunchedEffect
        }
        lastHandledFilterForScrollReset = currentFilter
        Log.d(
            PASSWORD_SCROLL_LOG_TAG,
            "source=v1_filter_change_force_top from=$previousFilter to=$currentFilter usesLazyColumn=$usesLazyColumn"
        )
        if (usesLazyColumn) {
            runCatching {
                listState.scrollToItem(0, 0)
            }.onFailure { throwable ->
                if (throwable is CancellationException) return@onFailure
                Log.w(
                    PASSWORD_SCROLL_LOG_TAG,
                    "source=v1_filter_change_force_top_failed to=$currentFilter",
                    throwable
                )
            }
        }
        viewModel.updatePasswordListScrollPosition(
            0,
            0,
            null,
            source = "v1_filter_change_force_top"
        )
    }

    val selectionHandlers = rememberPasswordListSelectionHandlers(
        nativeEntries = nativeTokens.entries,
        nativeViewModel = mdbxViewModel,
        context = context,
        coroutineScope = coroutineScope,
        viewModel = viewModel,
        selectedItemKeys = selectedItemKeys,
        visibleSelectableKeys = visibleSelectableKeys,
        selectedPasswords = selectedPasswords,
        passwordEntries = passwordEntries,
        selectedSupplementaryItems = selectedSupplementaryItems,
        aggregateUiState = aggregateUiState,
        onClearSelection = {
            isSelectionMode = false
            selectedItemKeys = emptySet()
            swipeSelectionAnchorKey = null
        },
        onSelectedItemKeysChange = {
            selectedItemKeys = it
            if (it.isEmpty()) swipeSelectionAnchorKey = null
        },
        onShowMoveToCategoryDialog = { showMoveToCategoryDialog = true },
        onShowManualStackConfirmDialog = {
            selectedManualStackMode = ManualStackDialogMode.STACK
            showManualStackConfirmDialog = true
        },
        onShowBatchDeleteDialog = { showBatchDeleteDialog = true }
    )

    BindPasswordListSelectionModeChange(
        isSelectionMode = isSelectionMode,
        selectedProjectCount = selectedProjectCount,
        selectedItemKeys = selectedItemKeys,
        selectedPasswords = selectedPasswords,
        selectedSupplementaryItems = selectedSupplementaryItems,
        handlers = selectionHandlers,
        onSelectionModeChange = onSelectionModeChange
    )

    val selectedNativeTokens = selectedPasswords.mapNotNull(nativeTokens.byDisplayId::get)
    // Keep the transfer scope alive while moved native rows leave the current list.
    // NativeTokenBatchMoveSheet 仅承载 MDBX 原生令牌的同格式移动/复制（目标限定 RUST_MDBX2 库/文件夹），
    // 经 U6 审计有意不入条目字段映射注册中心范围（语义归位表"绑定 SecureItem / Passkey 反向引用"行）。
    if (mdbxViewModel != null) {
        takagi.ru.monica.ui.screens.NativeTokenBatchMoveSheet(
            visible = showMoveToCategoryDialog && selectedNativeTokens.isNotEmpty(), viewModel = mdbxViewModel, entries = selectedNativeTokens,
            onDismiss = { showMoveToCategoryDialog = false },
            onCompleted = { selectedItemKeys = emptySet(); isSelectionMode = false },
            onTransferOther = { target, action ->
                val result = executeMixedPasswordBatchMove(
                    context = context, action = action, target = target,
                    selectedEntries = passwordEntries.filter { it.id in selectedPasswords },
                    aggregateSelection = aggregateUiState.resolveBatchAggregateSelection(selectedSupplementaryItems),
                    categories = categories, keepassDatabases = keepassDatabases,
                    localKeePassViewModel = localKeePassViewModel, securityManager = securityManager,
                    viewModel = viewModel, aggregateViewModels = aggregateUiState.toPasswordBatchMoveViewModels(),
                    bitwardenRepository = bitwardenRepository,
                    sourceDeleteGate = mappingDegradationGate.asSourceDeleteGate())
                result.successCount to result.failedCount
            },
        )
    }

    // U7/R8：降级确认门对话框宿主（onDismissRequest 与取消按钮都 complete(false)）。
    MappingDegradationGateHost(mappingDegradationGate)

    PasswordBatchMoveSheet(
        visible = showMoveToCategoryDialog && selectedNativeTokens.isEmpty(),
        initialSource = currentFilter.toUnifiedMoveInitialSource(),
        categories = categories,
        keepassDatabases = keepassDatabases,
        mdbxDatabases = mdbxDatabases,
        bitwardenVaults = bitwardenVaults,
        database = database,
        localKeePassViewModel = localKeePassViewModel,
        securityManager = securityManager,
        selectedPasswords = selectedPasswords,
        selectedSupplementaryItems = selectedSupplementaryItems,
        passwordEntries = passwordEntries,
        aggregateUiState = aggregateUiState,
        viewModel = viewModel,
        bitwardenRepository = bitwardenRepository,
        context = context,
        coroutineScope = coroutineScope,
        onRenameCategory = onRenameCategory,
        onDeleteCategory = onDeleteCategory,
        onDismiss = { showMoveToCategoryDialog = false },
        onSelectionCleared = {
            isSelectionMode = false
            selectedItemKeys = emptySet()
            swipeSelectionAnchorKey = null
        }
    )

    @Composable
    fun RenderPasswordListTopSection() {
        PasswordListTopSection(
            currentFilter = currentFilter,
            categories = categories,
            keepassDatabases = keepassDatabases,
            bitwardenVaults = bitwardenVaults,
            mdbxDatabases = mdbxDatabases,
            viewModel = viewModel,
            localKeePassViewModel = localKeePassViewModel,
            bitwardenViewModel = bitwardenViewModel,
            mdbxViewModel = mdbxViewModel,
            selectedBitwardenVaultId = selectedBitwardenVaultId,
            selectedKeePassDatabaseId = selectedKeePassDatabaseId,
            keePassFileActions = keePassFileActions,
            groupEditor = groupEditor,
            selectedMdbxDatabaseId = selectedMdbxDatabaseId,
            selectedMdbxFolders = selectedMdbxFolders,
            isTopBarSyncing = isTopBarSyncing,
            isArchiveView = isArchiveView,
            isKeePassDatabaseView = isKeePassDatabaseView,
            searchQuery = searchQuery,
            isSearchExpanded = isSearchExpanded,
            onSearchExpandedChange = { isSearchExpanded = it },
            onSearchQueryChange = viewModel::updateSearchQuery,
            topActionsMenuExpanded = isAuthenticated && topActionsMenuExpanded,
            onTopActionsMenuExpandedChange = { topActionsMenuExpanded = it },
            showStandaloneSettingsEntry = showStandaloneSettingsEntry,
            onOpenStandaloneSettings = onOpenStandaloneSettings,
            tagMenu = {
                val passwords = passwordEntries.asSequence().map { it.id }
                val others = aggregateUiState.visibleItems.asSequence().mapNotNull { it.secureItemId ?: it.passkeyRecordId }
                val ids = if (snapshot == null) passwords else passwords + others
                PasswordTagMenu(ids.flatMap { tagFilter.byId[it].orEmpty() }, tagFilter.selection)
            },
            isCategorySheetVisible = isCategorySheetVisible,
            onCategorySheetVisibleChange = { isCategorySheetVisible = it },
            categoryPillBoundsInWindow = categoryPillBoundsInWindow,
            onCategoryPillBoundsChange = { categoryPillBoundsInWindow = it },
            showDisplayOptionsSheet = showDisplayOptionsSheet,
            onShowDisplayOptionsSheetChange = { showDisplayOptionsSheet = it },
            configuredQuickFilterItems = configuredQuickFilterItems,
            quickFilterFavorite = quickFilterFavorite,
            onQuickFilterFavoriteChange = { quickFilterFavorite = it },
            quickFilter2fa = quickFilter2fa,
            onQuickFilter2faChange = { quickFilter2fa = it },
            quickFilterNotes = quickFilterNotes,
            onQuickFilterNotesChange = { quickFilterNotes = it },
            quickFilterPasskey = quickFilterPasskey,
            onQuickFilterPasskeyChange = { quickFilterPasskey = it },
            quickFilterBoundNote = quickFilterBoundNote,
            onQuickFilterBoundNoteChange = { quickFilterBoundNote = it },
            quickFilterAttachments = quickFilterAttachments,
            onQuickFilterAttachmentsChange = { quickFilterAttachments = it },
            quickFilterUncategorized = quickFilterUncategorized,
            onQuickFilterUncategorizedChange = { quickFilterUncategorized = it },
            quickFilterLocalOnly = quickFilterLocalOnly,
            onQuickFilterLocalOnlyChange = { quickFilterLocalOnly = it },
            quickFilterManualStackOnly = quickFilterManualStackOnly,
            onQuickFilterManualStackOnlyChange = { quickFilterManualStackOnly = it },
            quickFilterNeverStack = quickFilterNeverStack,
            onQuickFilterNeverStackChange = { quickFilterNeverStack = it },
            quickFilterUnstacked = quickFilterUnstacked,
            onQuickFilterUnstackedChange = { quickFilterUnstacked = it },
            aggregateSelectedTypes = aggregateUiState.selectedContentTypes,
            aggregateVisibleTypes = aggregateUiState.visibleContentTypes,
            onToggleAggregateType = { type -> aggregateConfig?.onToggleContentType?.invoke(type) },
            categoryMenuQuickFolderShortcuts = categoryMenuQuickFolderShortcuts,
            stackCardMode = stackCardMode,
            groupMode = groupMode,
            passwordCardDisplayMode = appSettings.passwordCardDisplayMode,
            settingsViewModel = settingsViewModel,
            context = context,
            activity = activity,
            biometricHelper = biometricHelper,
            canUseBiometric = canUseBiometric,
            coroutineScope = coroutineScope,
            bitwardenRepository = bitwardenRepository,
            securityManager = securityManager,
            onRenameCategory = { category, newLeafName ->
                runCatching {
                    planLocalCategoryRename(
                        categories = categories,
                        sourceCategory = category,
                        newLeafName = newLeafName,
                        strings = AppLocaleStringResolver(context),
                    )
                }.onSuccess { plan ->
                    plan.updatedCategories.forEach(onRenameCategory)
                }.onFailure { error ->
                    Toast.makeText(
                        context,
                        screenStrings.get(R.string.save_failed_with_error, error.message ?: ""),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
            onDeleteCategory = onDeleteCategory,
            onTransferCategory = ::transferCategoryFolder,
            onOpenTimeline = onOpenTimeline,
            onOpenCommonAccountTemplates = onOpenCommonAccountTemplates,
            onOpenMdbxCommitHistory = onOpenMdbxCommitHistory,
            onOpenTrash = onOpenTrash,
            onScanFidoQr = onScanFidoQr
        )
    }

    val decryptAuthenticatorKeyForPreview: (String) -> String = remember(securityManager) {
        { value: String ->
            runCatching { securityManager.decryptDataIfMonicaCiphertext(value) }
                .getOrDefault(value)
        }
    }

    @Composable
    fun RenderPasswordListMainPaneHost() {
        PasswordListMainPaneHost(
            nativeTokens = nativeTokens,
            canCollapseExpandedGroups = canCollapseExpandedGroups,
            outsideTapInteractionSource = outsideTapInteractionSource,
            onCollapseExpandedGroups = viewModel::clearExpandedGroups,
            isBitwardenDatabaseView = isBitwardenDatabaseView,
            pullAction = pullAction,
            triggerDistance = triggerDistance,
            syncTriggerDistance = syncTriggerDistance,
            density = density,
            showPinnedQuickFolderPathBanner = showPinnedQuickFolderPathBanner,
            quickFolderBreadcrumbs = effectiveQuickFolderBreadcrumbs,
            databaseLockStatus = databaseLockStatus,
            mdbxPathSyncState = mdbxPathSyncState,
            quickStatusTransferState = quickStatusTransferState,
            onShowQuickStatusTransferDialog = {
                backgroundedTransferOperationId = null
                showQuickStatusTransferDialog = true
            },
            quickStatusDeleteState = quickStatusDeleteState,
            onShowQuickStatusDeleteDialog = {
                backgroundedDeleteOperationId = null
                showQuickStatusDeleteDialog = true
            },
            quickStatusBitwardenSyncState = quickStatusBitwardenSyncState,
            quickStatusKeePassSyncState = quickStatusKeePassSyncState,
            allVaultLoadingState = allVaultLoadingState,
            keePassFileActions = keePassFileActions,
            groupEditor = groupEditor,
            currentFilter = currentFilter,
            onNavigateFilter = viewModel::setCategoryFilter,
            shouldGateInitialPasswordFirstFrame = shouldGateInitialPasswordFirstFrame,
            searchQuery = searchQuery,
            isPasswordPageListModelReady = isPasswordPageListModelReady,
            hasVisibleListItems = hasVisibleListItems,
            showEmptyState = showEmptyStateWithHeaders,
            hasScrollableHeaderContent = hasScrollableHeaderContent || nativeTokens.visible,
            hasVisibleQuickFilters = hasVisibleQuickFilters || nativeTokens.visible,
            hasVisibleCategoryQuickFilters = hasVisibleCategoryQuickFilters,
            aggregateUiState = aggregateUiState,
            emptyStateMessage = emptyStateMessage,
            listState = listState,
            appSettings = appSettings,
            configuredQuickFilterItems = configuredQuickFilterItems,
            quickFilterFavorite = quickFilterFavorite,
            onQuickFilterFavoriteChange = { quickFilterFavorite = it },
            quickFilter2fa = quickFilter2fa,
            onQuickFilter2faChange = { quickFilter2fa = it },
            quickFilterNotes = quickFilterNotes,
            onQuickFilterNotesChange = { quickFilterNotes = it },
            quickFilterPasskey = quickFilterPasskey,
            onQuickFilterPasskeyChange = { quickFilterPasskey = it },
            quickFilterBoundNote = quickFilterBoundNote,
            onQuickFilterBoundNoteChange = { quickFilterBoundNote = it },
            quickFilterAttachments = quickFilterAttachments,
            onQuickFilterAttachmentsChange = { quickFilterAttachments = it },
            quickFilterUncategorized = quickFilterUncategorized,
            onQuickFilterUncategorizedChange = { quickFilterUncategorized = it },
            quickFilterLocalOnly = quickFilterLocalOnly,
            onQuickFilterLocalOnlyChange = { quickFilterLocalOnly = it },
            quickFilterManualStackOnly = quickFilterManualStackOnly,
            onQuickFilterManualStackOnlyChange = { quickFilterManualStackOnly = it },
            quickFilterNeverStack = quickFilterNeverStack,
            onQuickFilterNeverStackChange = { quickFilterNeverStack = it },
            quickFilterUnstacked = quickFilterUnstacked,
            onQuickFilterUnstackedChange = { quickFilterUnstacked = it },
            quickFilterWifi = quickFilterWifi,
            onQuickFilterWifiChange = { quickFilterWifi = it },
            wifiQuickFilterVisible = hasAnyWifiEntry,
            quickFilterSshKey = quickFilterSshKey,
            onQuickFilterSshKeyChange = { quickFilterSshKey = it },
            sshKeyQuickFilterVisible = hasAnySshKeyEntry,
            quickFilterBarcode = quickFilterBarcode,
            onQuickFilterBarcodeChange = { quickFilterBarcode = it },
            barcodeQuickFilterVisible = hasAnyBarcodeEntry,
            onToggleAggregateType = aggregateConfig?.onToggleContentType,
            categoryQuickFilterShortcuts = effectiveCategoryQuickFilterShortcuts,
            quickFolderShortcuts = effectiveQuickFolderCardShortcuts,
            quickFolderStyle = quickFolderStyle,
            stackOrder = stackOrder,
            passwordPageListItems = passwordPageListItems,
            effectiveStackCardMode = effectiveStackCardMode,
            expandedGroups = expandedGroups,
            itemToDelete = itemToDelete,
            onItemToDeleteChange = { itemToDelete = it },
            isSelectionMode = isSelectionMode,
            onSelectionModeChange = { isSelectionMode = it },
            selectedItemKeys = selectedItemKeys,
            onSelectedItemKeysChange = { selectedItemKeys = it },
            swipeSelectionAnchorKey = swipeSelectionAnchorKey,
            onSwipeSelectionAnchorKeyChange = { swipeSelectionAnchorKey = it },
            selectedPasswords = selectedPasswords,
            showBatchDeleteDialog = showBatchDeleteDialog,
            onShowBatchDeleteDialogChange = { showBatchDeleteDialog = it },
            viewModel = viewModel,
            haptic = haptic,
            onPasswordClick = { entry -> if (!nativeTokens.openDisplayEntry(entry)) onPasswordClick(entry) },
            passwordPageListItemKeySet = passwordPageListItemKeySet,
            coroutineScope = coroutineScope,
            context = context,
            passwordEntries = passwordEntries,
            aggregateConfig = aggregateConfig,
            decryptAuthenticatorKey = decryptAuthenticatorKeyForPreview
        )
    }

    RenderPasswordListTopSection()
    androidx.compose.runtime.CompositionLocalProvider(LocalPasswordTags provides tagFilter.byId) {
        RenderPasswordListMainPaneHost()
    }

    PasswordListQuickStatusDialogs(
        showQuickStatusTransferDialog = showQuickStatusTransferDialog,
        quickStatusTransferState = quickStatusTransferState,
        onMoveTransferToBackground = {
            backgroundedTransferOperationId = quickStatusTransferState?.operationId
            showQuickStatusTransferDialog = false
        },
        showQuickStatusDeleteDialog = showQuickStatusDeleteDialog,
        quickStatusDeleteState = quickStatusDeleteState,
        onMoveDeleteToBackground = {
            backgroundedDeleteOperationId = quickStatusDeleteState?.operationId
            showQuickStatusDeleteDialog = false
        },
        showQuickStatusKeePassSyncDialog = showQuickStatusKeePassSyncDialog,
        quickStatusKeePassSyncState = quickStatusKeePassSyncState,
        onMoveKeePassSyncToBackground = { state ->
            backgroundedKeePassSyncKey = state.dialogSuppressionKey()
            showQuickStatusKeePassSyncDialog = false
        },
        onRunKeePassSyncNow = { state ->
            backgroundedKeePassSyncKey = null
            state.onSync()
            showQuickStatusKeePassSyncDialog = false
        }
    )

    categoryFolderTransferFailure?.let { (successCount, failedCount, details) ->
        AlertDialog(
            onDismissRequest = { categoryFolderTransferFailure = null },
            title = { Text(stringResource(R.string.category_folder_transfer_partial_title)) },
            text = {
                Text(
                    if (failedCount > 0) {
                        stringResource(
                            R.string.category_folder_transfer_partial_message,
                            successCount,
                            failedCount,
                            details,
                        )
                    } else {
                        details
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = { categoryFolderTransferFailure = null }) {
                    Text(stringResource(R.string.confirm))
                }
            },
        )
    }
    
    PasswordListDialogs(
        showManualStackConfirmDialog = showManualStackConfirmDialog,
        onShowManualStackConfirmDialogChange = { showManualStackConfirmDialog = it },
        selectedItemKeys = selectedItemKeys,
        selectedPasswords = selectedPasswords,
        selectedCount = selectedProjectCount,
        selectedManualStackMode = selectedManualStackMode,
        onSelectedManualStackModeChange = { selectedManualStackMode = it },
        onApplyManualStackMode = { dialogMode, itemKeys, passwordIds ->
            val validItemKeys = itemKeys.filterTo(linkedSetOf()) { it.isNotBlank() }
            if (
                validItemKeys.size < 2 ||
                validItemKeys.size != passwordIds.size
            ) {
                0
            } else if (passwordIds.any { it in nativeTokens.byDisplayId } ||
                aggregateStackEntries.any { it.itemKey in validItemKeys }) {
                applySharedPasswordStackMode(dialogMode, validItemKeys.toList(), aggregateStackRepository, viewModel)
            } else {
                val mode = when (dialogMode) {
                    ManualStackDialogMode.STACK -> PasswordViewModel.ManualStackMode.STACK
                    ManualStackDialogMode.AUTO_STACK -> PasswordViewModel.ManualStackMode.AUTO_STACK
                    ManualStackDialogMode.NEVER_STACK -> PasswordViewModel.ManualStackMode.NEVER_STACK
                }
                viewModel.applyManualStackMode(passwordIds.toList(), mode)
                passwordIds.size
            }
        },
        viewModel = viewModel,
        context = context,
        coroutineScope = coroutineScope,
        onDeleteSelection = { targetKeys, targetPasswordIds, onProgress ->
            // Resolve only the reviewed selection, even before a selection change recomposes the dialog.
            check(selectedItemKeys == targetKeys) { "Delete selection changed" }
            val targetCards = resolveSelectedPasswordPageCardItems(passwordPageListItems, targetKeys)
            check(targetCards.mapTo(linkedSetOf()) { it.key } == targetKeys &&
                targetCards.mapNotNullTo(linkedSetOf()) { it.passwordId } == targetPasswordIds
            ) { "Delete selection is no longer available" }
            val selectedPasswordIdsSnapshot = targetPasswordIds
            val selectedSupplementaryItemsSnapshot = targetCards.mapNotNull { it.toSelectedSupplementaryItemOrNull() }
            val selectedItemKeysSnapshot = targetKeys.toList()
            val selectedPasswordEntries = passwordEntries.filter { it.id in selectedPasswordIdsSnapshot }
            val selectedNativeEntries = selectedPasswordIdsSnapshot.mapNotNull(nativeTokens.byDisplayId::get)
            check(selectedPasswordEntries.mapTo(linkedSetOf()) { it.id } +
                selectedPasswordIdsSnapshot.filter { it in nativeTokens.byDisplayId } == targetPasswordIds
            ) { "Delete target is no longer available" }
            val totalToProcess = selectedPasswordEntries.size + selectedSupplementaryItemsSnapshot.size + selectedNativeEntries.size
            var processedCount = 0
            onProgress(processedCount, totalToProcess.coerceAtLeast(1))
            if (selectedItemKeysSnapshot.isNotEmpty()) {
                coroutineScope.launch {
                    aggregateStackRepository.clearManualStack(selectedItemKeysSnapshot)
                }
            }
            val deletedPasswordCount = viewModel.deletePasswordEntriesBatch(selectedPasswordEntries) { processed, _ ->
                processedCount = processed.coerceIn(0, selectedPasswordEntries.size)
                onProgress(processedCount, totalToProcess.coerceAtLeast(1))
            }
            var deletedNativeCount = 0
            selectedNativeEntries.forEach { token ->
                try {
                    mdbxViewModel?.deleteNativeApiToken(token)
                    deletedNativeCount++
                } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
                } catch (_: Exception) { Toast.makeText(context, R.string.api_token_load_error, Toast.LENGTH_LONG).show() }
                processedCount++
                onProgress(processedCount, totalToProcess.coerceAtLeast(1))
            }

            var failedPasskeys = 0
            selectedSupplementaryItemsSnapshot.forEach { item ->
                when (item.type) {
                    PasswordPageContentType.AUTHENTICATOR -> {
                        aggregateUiState.totpItems
                            .firstOrNull { it.id == item.secureItemId }
                            ?.let { aggregateUiState.totpViewModel?.deleteTotpItem(it) }
                    }

                    PasswordPageContentType.CARD_WALLET -> {
                        item.secureItemId?.let { id ->
                            when (item.walletItemType) {
                                PasswordAggregateWalletItemType.BANK_CARD ->
                                    aggregateUiState.bankCardViewModel?.deleteCard(id)
                                PasswordAggregateWalletItemType.DOCUMENT ->
                                    aggregateUiState.documentViewModel?.deleteDocument(id)
                                PasswordAggregateWalletItemType.BILLING_ADDRESS ->
                                    aggregateUiState.billingAddressViewModel?.deleteAddress(id)
                                null -> Unit
                            }
                        }
                    }

                    PasswordPageContentType.NOTE -> {
                        aggregateUiState.notes
                            .firstOrNull { it.id == item.secureItemId }
                            ?.let { aggregateUiState.noteViewModel?.deleteNote(it) }
                    }

                    PasswordPageContentType.PASSKEY -> {
                        val target = aggregateUiState.passkeys.singleOrNull { it.id == item.passkeyRecordId }
                        if (target == null || aggregateUiState.passkeyViewModel?.deletePasskey(target)?.isSuccess != true) {
                            failedPasskeys++
                        }
                    }

                    PasswordPageContentType.API_KEY, PasswordPageContentType.API_TOKEN, PasswordPageContentType.GPG_KEY, PasswordPageContentType.PASSWORD -> Unit
                }
                processedCount = (processedCount + 1).coerceAtMost(totalToProcess.coerceAtLeast(1))
                onProgress(processedCount, totalToProcess.coerceAtLeast(1))
            }

            deletedPasswordCount + deletedNativeCount + selectedSupplementaryItemsSnapshot.size - failedPasskeys
        },
        onBatchDeleteStarted = {
            isSelectionMode = false
            selectedItemKeys = emptySet()
            swipeSelectionAnchorKey = null
        },
        onSelectionCleared = {
            isSelectionMode = false
            selectedItemKeys = emptySet()
            swipeSelectionAnchorKey = null
        },
        showBatchDeleteDialog = showBatchDeleteDialog,
        onShowBatchDeleteDialogChange = { showBatchDeleteDialog = it },
        canUseBiometric = canUseBiometric,
        activity = activity,
        biometricHelper = biometricHelper,
        itemToDelete = itemToDelete,
        onItemToDeleteChange = { itemToDelete = it },
        appSettings = appSettings,
        localKeePassViewModel = localKeePassViewModel
    )
}

@Composable
private fun PasswordListMainPaneHost(
    databaseLockStatus: takagi.ru.monica.ui.password.DatabaseLockStatus?,
    nativeTokens: NativeTokenListUi? = null,
    canCollapseExpandedGroups: Boolean,
    outsideTapInteractionSource: MutableInteractionSource,
    onCollapseExpandedGroups: () -> Unit,
    isBitwardenDatabaseView: Boolean,
    pullAction: takagi.ru.monica.ui.common.pull.PullActionStateHandle,
    triggerDistance: Float,
    syncTriggerDistance: Float,
    density: androidx.compose.ui.unit.Density,
    showPinnedQuickFolderPathBanner: Boolean,
    quickFolderBreadcrumbs: List<PasswordQuickFolderBreadcrumb>,
    mdbxPathSyncState: MdbxPathSyncState?,
    quickStatusTransferState: takagi.ru.monica.ui.password.PasswordBatchTransferGlobalProgressState?,
    onShowQuickStatusTransferDialog: () -> Unit,
    quickStatusDeleteState: takagi.ru.monica.ui.password.PasswordBatchDeleteGlobalProgressState?,
    onShowQuickStatusDeleteDialog: () -> Unit,
    quickStatusBitwardenSyncState: QuickStatusBitwardenSyncState?,
    quickStatusKeePassSyncState: QuickStatusKeePassSyncState?,
    allVaultLoadingState: takagi.ru.monica.ui.password.AllVaultLoadingState?,
    keePassFileActions: KeePassFileActions?,
    groupEditor: GroupEditor,
    currentFilter: CategoryFilter,
    onNavigateFilter: (CategoryFilter) -> Unit,
    shouldGateInitialPasswordFirstFrame: Boolean,
    searchQuery: String,
    isPasswordPageListModelReady: Boolean,
    hasVisibleListItems: Boolean,
    showEmptyState: Boolean,
    hasScrollableHeaderContent: Boolean,
    hasVisibleQuickFilters: Boolean,
    hasVisibleCategoryQuickFilters: Boolean,
    aggregateUiState: PasswordListAggregateUiState,
    emptyStateMessage: PasswordListEmptyStateMessage,
    listState: LazyListState,
    appSettings: AppSettings,
    configuredQuickFilterItems: List<PasswordListQuickFilterItem>,
    quickFilterFavorite: Boolean,
    onQuickFilterFavoriteChange: (Boolean) -> Unit,
    quickFilter2fa: Boolean,
    onQuickFilter2faChange: (Boolean) -> Unit,
    quickFilterNotes: Boolean,
    onQuickFilterNotesChange: (Boolean) -> Unit,
    quickFilterPasskey: Boolean,
    onQuickFilterPasskeyChange: (Boolean) -> Unit,
    quickFilterBoundNote: Boolean,
    onQuickFilterBoundNoteChange: (Boolean) -> Unit,
    quickFilterAttachments: Boolean,
    onQuickFilterAttachmentsChange: (Boolean) -> Unit,
    quickFilterUncategorized: Boolean,
    onQuickFilterUncategorizedChange: (Boolean) -> Unit,
    quickFilterLocalOnly: Boolean,
    onQuickFilterLocalOnlyChange: (Boolean) -> Unit,
    quickFilterManualStackOnly: Boolean,
    onQuickFilterManualStackOnlyChange: (Boolean) -> Unit,
    quickFilterNeverStack: Boolean,
    onQuickFilterNeverStackChange: (Boolean) -> Unit,
    quickFilterUnstacked: Boolean,
    onQuickFilterUnstackedChange: (Boolean) -> Unit,
    quickFilterWifi: Boolean,
    onQuickFilterWifiChange: (Boolean) -> Unit,
    wifiQuickFilterVisible: Boolean,
    quickFilterSshKey: Boolean,
    onQuickFilterSshKeyChange: (Boolean) -> Unit,
    sshKeyQuickFilterVisible: Boolean,
    quickFilterBarcode: Boolean,
    onQuickFilterBarcodeChange: (Boolean) -> Unit,
    barcodeQuickFilterVisible: Boolean,
    onToggleAggregateType: ((PasswordPageContentType) -> Unit)?,
    categoryQuickFilterShortcuts: List<PasswordQuickFolderShortcut>,
    quickFolderShortcuts: List<PasswordQuickFolderShortcut>,
    quickFolderStyle: takagi.ru.monica.data.PasswordListQuickFolderStyle,
    stackOrder: takagi.ru.monica.ui.password.PasswordStackOrder,
    passwordPageListItems: List<PasswordPageListItemUi>,
    effectiveStackCardMode: StackCardMode,
    expandedGroups: Set<String>,
    itemToDelete: PasswordEntry?,
    onItemToDeleteChange: (PasswordEntry?) -> Unit,
    isSelectionMode: Boolean,
    onSelectionModeChange: (Boolean) -> Unit,
    selectedItemKeys: Set<String>,
    onSelectedItemKeysChange: (Set<String>) -> Unit,
    swipeSelectionAnchorKey: String?,
    onSwipeSelectionAnchorKeyChange: (String?) -> Unit,
    selectedPasswords: Set<Long>,
    showBatchDeleteDialog: Boolean,
    onShowBatchDeleteDialogChange: (Boolean) -> Unit,
    viewModel: PasswordViewModel,
    haptic: takagi.ru.monica.ui.haptic.HapticFeedbackHelper,
    onPasswordClick: (PasswordEntry) -> Unit,
    passwordPageListItemKeySet: Set<String>,
    coroutineScope: kotlinx.coroutines.CoroutineScope,
    context: Context,
    passwordEntries: List<PasswordEntry>,
    aggregateConfig: PasswordListAggregateConfig?,
    decryptAuthenticatorKey: ((String) -> String)?
) {
    PasswordListMainPane(
        nativeTokens = nativeTokens,
        canCollapseExpandedGroups = canCollapseExpandedGroups,
        outsideTapInteractionSource = outsideTapInteractionSource,
        onCollapseExpandedGroups = onCollapseExpandedGroups,
        isBitwardenDatabaseView = isBitwardenDatabaseView,
        pullAction = pullAction,
        triggerDistance = triggerDistance,
        syncTriggerDistance = syncTriggerDistance,
        density = density,
        showPinnedQuickFolderPathBanner = showPinnedQuickFolderPathBanner,
        quickFolderBreadcrumbs = quickFolderBreadcrumbs,
        databaseLockStatus = databaseLockStatus,
        mdbxPathSyncState = mdbxPathSyncState,
        quickStatusTransferState = quickStatusTransferState,
        onQuickStatusTransferClick = {
            if (quickStatusTransferState != null) {
                onShowQuickStatusTransferDialog()
            }
        },
        quickStatusDeleteState = quickStatusDeleteState,
        onQuickStatusDeleteClick = {
            if (quickStatusDeleteState != null) {
                onShowQuickStatusDeleteDialog()
            }
        },
        quickStatusBitwardenSyncState = quickStatusBitwardenSyncState,
        quickStatusKeePassSyncState = quickStatusKeePassSyncState,
        allVaultLoadingState = allVaultLoadingState,
        keePassFileActions = keePassFileActions,
        groupEditor = groupEditor,
        currentFilter = currentFilter,
        onNavigateFilter = onNavigateFilter,
        shouldGateInitialPasswordFirstFrame = shouldGateInitialPasswordFirstFrame,
        searchQuery = searchQuery,
        isPasswordPageListModelReady = isPasswordPageListModelReady,
        hasVisibleListItems = hasVisibleListItems,
        showEmptyState = showEmptyState,
        hasScrollableHeaderContent = hasScrollableHeaderContent,
        hasVisibleQuickFilters = hasVisibleQuickFilters,
        hasVisibleCategoryQuickFilters = hasVisibleCategoryQuickFilters,
        aggregateUiState = aggregateUiState,
        emptyStateMessage = emptyStateMessage,
        listState = listState,
        appSettings = appSettings,
        configuredQuickFilterItems = configuredQuickFilterItems,
        quickFilterFavorite = quickFilterFavorite,
        onQuickFilterFavoriteChange = onQuickFilterFavoriteChange,
        quickFilter2fa = quickFilter2fa,
        onQuickFilter2faChange = onQuickFilter2faChange,
        quickFilterNotes = quickFilterNotes,
        onQuickFilterNotesChange = onQuickFilterNotesChange,
        quickFilterPasskey = quickFilterPasskey,
        onQuickFilterPasskeyChange = onQuickFilterPasskeyChange,
        quickFilterBoundNote = quickFilterBoundNote,
        onQuickFilterBoundNoteChange = onQuickFilterBoundNoteChange,
        quickFilterAttachments = quickFilterAttachments,
        onQuickFilterAttachmentsChange = onQuickFilterAttachmentsChange,
        quickFilterUncategorized = quickFilterUncategorized,
        onQuickFilterUncategorizedChange = onQuickFilterUncategorizedChange,
        quickFilterLocalOnly = quickFilterLocalOnly,
        onQuickFilterLocalOnlyChange = onQuickFilterLocalOnlyChange,
        quickFilterManualStackOnly = quickFilterManualStackOnly,
        onQuickFilterManualStackOnlyChange = onQuickFilterManualStackOnlyChange,
        quickFilterNeverStack = quickFilterNeverStack,
        onQuickFilterNeverStackChange = onQuickFilterNeverStackChange,
        quickFilterUnstacked = quickFilterUnstacked,
        onQuickFilterUnstackedChange = onQuickFilterUnstackedChange,
        quickFilterWifi = quickFilterWifi,
        onQuickFilterWifiChange = onQuickFilterWifiChange,
        wifiQuickFilterVisible = wifiQuickFilterVisible,
        quickFilterSshKey = quickFilterSshKey,
        onQuickFilterSshKeyChange = onQuickFilterSshKeyChange,
        sshKeyQuickFilterVisible = sshKeyQuickFilterVisible,
        quickFilterBarcode = quickFilterBarcode,
        onQuickFilterBarcodeChange = onQuickFilterBarcodeChange,
        barcodeQuickFilterVisible = barcodeQuickFilterVisible,
        onToggleAggregateType = onToggleAggregateType,
        categoryQuickFilterShortcuts = categoryQuickFilterShortcuts,
        quickFolderShortcuts = quickFolderShortcuts,
        quickFolderStyle = quickFolderStyle,
        renderPasswordRows = { canInteract ->
            passwordPageListRows(
                stackOrder = stackOrder,
                canInteract = canInteract,
                passwordPageListItems = passwordPageListItems,
                effectiveStackCardMode = effectiveStackCardMode,
                expandedGroups = expandedGroups,
                itemToDelete = itemToDelete,
                onItemToDeleteChange = onItemToDeleteChange,
                isSelectionMode = isSelectionMode,
                onSelectionModeChange = onSelectionModeChange,
                selectedItemKeys = selectedItemKeys,
                onSelectedItemKeysChange = onSelectedItemKeysChange,
                swipeSelectionAnchorKey = swipeSelectionAnchorKey,
                onSwipeSelectionAnchorKeyChange = onSwipeSelectionAnchorKeyChange,
                selectedPasswords = selectedPasswords,
                showBatchDeleteDialog = showBatchDeleteDialog,
                onShowBatchDeleteDialogChange = onShowBatchDeleteDialogChange,
                viewModel = viewModel,
                haptic = haptic,
                onPasswordClick = { password ->
                    val topVisibleKey = listState.layoutInfo.visibleItemsInfo
                        .firstOrNull { item -> item.key.toString() in passwordPageListItemKeySet }
                        ?.key
                        ?.toString()
                    Log.d(
                        PASSWORD_SCROLL_LOG_TAG,
                        "source=v1_click_open_detail persist=${listState.firstVisibleItemIndex}/${listState.firstVisibleItemScrollOffset} anchor=$topVisibleKey"
                    )
                    viewModel.updatePasswordListScrollPosition(
                        listState.firstVisibleItemIndex,
                        listState.firstVisibleItemScrollOffset,
                        topVisibleKey,
                        source = "v1_click_open_detail"
                    )
                    onPasswordClick(password)
                },
                appSettings = appSettings,
                coroutineScope = coroutineScope,
                context = context,
                passwordEntries = passwordEntries,
                aggregateConfig = aggregateConfig,
                aggregateUiState = aggregateUiState,
                decryptAuthenticatorKey = decryptAuthenticatorKey,
                nativeTokens = nativeTokens
            )
        }
    )
}
