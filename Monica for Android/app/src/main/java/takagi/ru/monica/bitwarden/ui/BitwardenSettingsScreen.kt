package takagi.ru.monica.bitwarden.ui

import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.ui.password.BitwardenDatabaseUnlockDialog
import takagi.ru.monica.utils.BiometricAuthHelper
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SyncProblem
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.displayLabel
import takagi.ru.monica.bitwarden.localRemark
import takagi.ru.monica.bitwarden.rememberBitwardenVaultRemarks
import takagi.ru.monica.bitwarden.service.BitwardenSyncIssueReport
import takagi.ru.monica.bitwarden.sync.VaultSyncStatus
import takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.ui.components.OutlinedTextField
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.ui.screens.Setting
import takagi.ru.monica.ui.screens.rememberScreenStrings

/**
 * Bitwarden 设置界面（Material 3 Expressive）
 *
 * 功能：
 * - 查看并切换已连接的 Vault
 * - 右下角 FAB 添加新的 Vault
 * - 管理自动同步、仅 Wi-Fi 同步、同步队列与安全设置
 * - 锁定/解锁、同步、备注编辑、账号安全与登出 Vault
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BitwardenSettingsScreen(
    viewModel: BitwardenViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToLogin: () -> Unit,
    onNavigateToVault: (Long) -> Unit,
    onNavigateToAccount: (Long) -> Unit,
    onNavigateToSyncQueue: () -> Unit = {},
    onNavigateToItem: (String) -> Unit = {},
) {
    val vaultRemarks = rememberBitwardenVaultRemarks()
    val vaults by viewModel.vaults.collectAsState()
    val activeVault by viewModel.activeVault.collectAsState()
    val unlockStateByVault by viewModel.unlockStateByVault.collectAsState()
    val syncStatusByVault by viewModel.syncStatusByVault.collectAsState()
    val syncState by viewModel.syncState.collectAsState()
    val issueReports by viewModel.syncIssueReports.collectAsState()
    val conflicts by viewModel.conflicts.collectAsState()
    var compareId by remember { mutableStateOf<Long?>(null) }
    var issueVaultId by remember { mutableStateOf<Long?>(null) }
    val isNeverLockEnabled by viewModel.isNeverLockEnabledFlow.collectAsState()
    val isAutoSyncEnabled by viewModel.isAutoSyncEnabledFlow.collectAsState()
    val isSyncOnWifiOnly by viewModel.isSyncOnWifiOnlyFlow.collectAsState()
    val queueSummary by viewModel.syncQueueSummary.collectAsState()
    val context = LocalContext.current
    val screenStrings = rememberScreenStrings()
    val hasUnlockedVault = vaults.any { vault ->
        (unlockStateByVault[vault.id] ?: BitwardenViewModel.UnlockState.Locked) ==
            BitwardenViewModel.UnlockState.Unlocked || viewModel.isVaultUnlocked(vault.id)
    }
    val isAnyVaultSyncing = syncStatusByVault.values.any { it.isRunning } ||
        syncState is BitwardenViewModel.SyncState.Syncing

    // 对话框状态
    var showLogoutConfirmDialog by remember { mutableStateOf(false) }
    var vaultToLogout by remember { mutableStateOf<BitwardenVault?>(null) }
    var showUnlockDialog by remember { mutableStateOf(false) }
    var vaultToUnlock by remember { mutableStateOf<BitwardenVault?>(null) }
    var showNeverLockUnlockDialog by remember { mutableStateOf(false) }
    var neverLockRequest by remember { mutableStateOf<Pair<Long, String>?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(
        lifecycle,
        activeVault?.id,
        activeVault?.accountKey,
        activeVault?.email,
        activeVault?.serverUrl,
        activeVault?.userId,
    ) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                neverLockRequest = null
                showNeverLockUnlockDialog = false
                showUnlockDialog = false
                vaultToUnlock = null
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            neverLockRequest = null
            showNeverLockUnlockDialog = false
        }
    }

    // 监听事件
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is BitwardenViewModel.BitwardenEvent.NavigateToLogin -> {
                    onNavigateToLogin()
                }
                is BitwardenViewModel.BitwardenEvent.ShowSuccess -> {
                    Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
                }
                is BitwardenViewModel.BitwardenEvent.ShowError -> {
                    Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
                }
                else -> {}
            }
        }
    }

    val onNeverLockToggle: (Boolean) -> Unit = { enabled ->
        neverLockRequest = null
        if (!enabled) {
            viewModel.isNeverLockEnabled = false
        } else {
            val vault = activeVault
            if (vault != null) {
                if (viewModel.isVaultUnlocked(vault.id)) {
                    viewModel.isNeverLockEnabled = true
                } else {
                    neverLockRequest = vault.id to UUID.randomUUID().toString()
                    showNeverLockUnlockDialog = true
                }
            }
        }
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val restingActionBg = bitwardenCardSurfaceColor()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = bitwardenPageBackgroundColor(),
        topBar = {
            val density = LocalDensity.current
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.legacy_ui_bitwarden_settings),
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                expandedHeight = if (density.fontScale > 1.2f) {
                    with(density) { MaterialTheme.typography.titleLarge.lineHeight.toDp() * 2 + 16.dp }
                } else {
                    64.dp
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = bitwardenPageBackgroundColor(),
                    scrolledContainerColor = bitwardenScrolledBarColor(),
                ),
                navigationIcon = {
                    BitwardenTonalIconAction(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        onClick = onNavigateBack,
                        containerColor = restingActionBg,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                },
                actions = {
                    if (hasUnlockedVault) {
                        BitwardenTonalIconAction(
                            icon = Icons.Rounded.Sync,
                            contentDescription = stringResource(R.string.legacy_ui_sync),
                            onClick = {
                                if (isAnyVaultSyncing) {
                                    Toast.makeText(
                                        context,
                                        screenStrings.get(R.string.legacy_ui_sync_wait),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                                viewModel.syncUnlockedVaults()
                            },
                            containerColor = if (isAnyVaultSyncing) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                restingActionBg
                            },
                            contentColor = if (isAnyVaultSyncing) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.padding(end = 6.dp),
                            iconContent = if (isAnyVaultSyncing) {
                                {
                                    BitwardenExpressiveSpinner(
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            BitwardenAddVaultFab(onClick = onNavigateToLogin)
        },
    ) { paddingValues ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .consumeWindowInsets(paddingValues),
        ) {
            val safeFontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
            val effectiveWidth = maxWidth / safeFontScale
            val useTwoPane = maxWidth >= 840.dp && effectiveWidth >= 600.dp
            val horizontalPadding = when {
                maxWidth >= 840.dp -> 24.dp
                maxWidth >= 600.dp -> 20.dp
                else -> 16.dp
            }

            val renderVaultItems: LazyListScope.() -> Unit = {
                item {
                    BitwardenSectionTitle(
                        title = stringResource(R.string.legacy_ui_connected_vaults),
                        badgeText = vaults.size.takeIf { it > 0 }?.toString(),
                    )
                }
                if (vaults.isEmpty()) {
                    item { EmptyVaultCard(onAddClick = onNavigateToLogin) }
                } else {
                    items(vaults, key = { it.id }) { vault ->
                        ConnectedVaultItem(
                            vault = vault,
                            viewModel = viewModel,
                            activeVaultId = activeVault?.id,
                            unlockStateByVault = unlockStateByVault,
                            syncStatusByVault = syncStatusByVault,
                            issueReports = issueReports,
                            onNavigateToVault = onNavigateToVault,
                            onNavigateToAccount = onNavigateToAccount,
                            onRequestUnlock = {
                                vaultToUnlock = vault
                                showUnlockDialog = true
                            },
                            onRequestLogout = {
                                vaultToLogout = vault
                                showLogoutConfirmDialog = true
                            },
                            onOpenIssues = { issueVaultId = vault.id },
                        )
                    }
                }
            }

            if (useTwoPane) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(max = 1120.dp)
                            .fillMaxWidth()
                            .padding(horizontal = horizontalPadding),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .weight(0.54f)
                                .fillMaxHeight(),
                            contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            content = renderVaultItems,
                        )

                        Column(
                            modifier = Modifier
                                .weight(0.46f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(top = 8.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            BitwardenSectionTitle(stringResource(R.string.legacy_ui_sync_settings))
                            SyncSettingsCard(
                                pendingCount = queueSummary.pending,
                                conflictCount = queueSummary.conflicts,
                                failedCount = queueSummary.failed,
                                onOpenSyncQueue = onNavigateToSyncQueue,
                                isAutoSyncEnabled = isAutoSyncEnabled,
                                onAutoSyncChanged = { viewModel.isAutoSyncEnabled = it },
                                isSyncOnWifiOnly = isSyncOnWifiOnly,
                                onSyncOnWifiOnlyChanged = { viewModel.isSyncOnWifiOnly = it },
                                activeVault = activeVault,
                                canEnableNeverLock = activeVault != null,
                                isNeverLockEnabled = isNeverLockEnabled,
                                onNeverLockChanged = onNeverLockToggle,
                            )
                        }
                    }
                }
            } else {
                val maxListWidth = if (maxWidth >= 600.dp) 680.dp else Dp.Unspecified
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxHeight()
                            .then(
                                if (maxListWidth != Dp.Unspecified) {
                                    Modifier.widthIn(max = maxListWidth)
                                } else {
                                    Modifier
                                }
                            )
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(
                            start = horizontalPadding,
                            end = horizontalPadding,
                            top = 8.dp,
                            bottom = 96.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        renderVaultItems()

                        // 同步设置（保持固定索引结构，兼容滚动定位）
                        item {
                            BitwardenSectionTitle(stringResource(R.string.legacy_ui_sync_settings))
                        }

                        item {
                            SyncSettingsCard(
                                pendingCount = queueSummary.pending,
                                conflictCount = queueSummary.conflicts,
                                failedCount = queueSummary.failed,
                                onOpenSyncQueue = onNavigateToSyncQueue,
                                isAutoSyncEnabled = isAutoSyncEnabled,
                                onAutoSyncChanged = { viewModel.isAutoSyncEnabled = it },
                                isSyncOnWifiOnly = isSyncOnWifiOnly,
                                onSyncOnWifiOnlyChanged = { viewModel.isSyncOnWifiOnly = it },
                                activeVault = activeVault,
                                canEnableNeverLock = activeVault != null,
                                isNeverLockEnabled = isNeverLockEnabled,
                                onNeverLockChanged = onNeverLockToggle,
                            )
                        }
                    }
                }
            }
        }
    }

    // 登出确认对话框
    if (showLogoutConfirmDialog && vaultToLogout != null) {
        AlertDialog(
            onDismissRequest = {
                showLogoutConfirmDialog = false
                vaultToLogout = null
            },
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
                            imageVector = Icons.Outlined.Warning,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            },
            title = { Text(stringResource(R.string.legacy_ui_logout_confirm)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.legacy_ui_logout_account, vaultToLogout!!.email),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(R.string.legacy_ui_bitwarden_logout_hint) +
                            "\n\n" +
                            stringResource(R.string.bw_send_logout_drafts),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.logout(vaultToLogout!!.id)
                        showLogoutConfirmDialog = false
                        vaultToLogout = null
                    },
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(stringResource(R.string.legacy_ui_logout))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showLogoutConfirmDialog = false
                        vaultToLogout = null
                    },
                ) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    ConflictReview(viewModel, compareId, onNavigateToItem) { compareId = null }
    val issueVault = vaults.firstOrNull { it.id == issueVaultId }
    val visibleReport = issueVaultId?.let { issueReports[it] }
    if (issueVault != null && visibleReport != null && viewModel.isVaultUnlocked(issueVault.id)) {
        BitwardenSyncIssuesSheet(
            account = issueVault.displayLabel(vaultRemarks),
            report = visibleReport,
            onOpenItem = rememberSyncItemOpener(viewModel, issueVault.id, onNavigateToItem) { issueVaultId = null },
            onDismiss = { issueVaultId = null },
            onRetry = { viewModel.requestManualSync(issueVault.id) },
            conflicts = conflicts.filter { it.vaultId == issueVault.id },
            onCompare = { issueVaultId = null; compareId = it },
        )
    } else if (issueVaultId != null) {
        LaunchedEffect(issueVaultId, visibleReport) { issueVaultId = null }
    }

    // 解锁对话框
    if (showUnlockDialog && vaultToUnlock != null) {
        val vault = requireNotNull(vaultToUnlock)
        fun closeUnlock() {
            showUnlockDialog = false
            vaultToUnlock = null
        }
        BitwardenDatabaseUnlockDialog(
            vault = vault,
            repository = BitwardenRepository.getInstance(context),
            isRequestCurrent = { showUnlockDialog && vaultToUnlock?.id == vault.id },
            onDismiss = ::closeUnlock,
            onUnlocked = {
                viewModel.onVaultUnlocked(vault.id)
                closeUnlock()
                Toast.makeText(context, R.string.legacy_ui_vault_unlocked, Toast.LENGTH_SHORT).show()
            },
        )
    }

    if (showNeverLockUnlockDialog) {
        val request = neverLockRequest
        val vault = vaults.firstOrNull { it.id == request?.first }
        if (vault != null && request != null) {
            UnlockVaultDialog(
                email = vault.email,
                onUnlock = { password ->
                    showNeverLockUnlockDialog = false
                    viewModel.unlock(vault.id, password) { success ->
                        if (neverLockRequest == request) {
                            val current = viewModel.activeVault.value
                            if (success && current != null && current.id == request.first &&
                                current.accountKey == vault.accountKey &&
                                current.email == vault.email &&
                                current.serverUrl == vault.serverUrl &&
                                current.userId == vault.userId &&
                                lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
                                viewModel.isVaultUnlocked(request.first)
                            ) {
                                viewModel.isNeverLockEnabled = true
                            }
                            neverLockRequest = null
                        }
                    }
                },
                onDismiss = {
                    showNeverLockUnlockDialog = false
                    neverLockRequest = null
                },
            )
        }
    }
}

@Composable
private fun ConnectedVaultItem(
    vault: BitwardenVault,
    viewModel: BitwardenViewModel,
    activeVaultId: Long?,
    unlockStateByVault: Map<Long, BitwardenViewModel.UnlockState>,
    syncStatusByVault: Map<Long, VaultSyncStatus>,
    issueReports: Map<Long, BitwardenSyncIssueReport>,
    onNavigateToVault: (Long) -> Unit,
    onNavigateToAccount: (Long) -> Unit,
    onRequestUnlock: () -> Unit,
    onRequestLogout: () -> Unit,
    onOpenIssues: () -> Unit,
) {
    val vaultUnlockState = unlockStateByVault[vault.id]
        ?: if (viewModel.isVaultUnlocked(vault.id)) {
            BitwardenViewModel.UnlockState.Unlocked
        } else {
            BitwardenViewModel.UnlockState.Locked
        }
    val issueReport = issueReports[vault.id]
    val hasIssues = vaultUnlockState == BitwardenViewModel.UnlockState.Unlocked &&
        issueReport != null &&
        (issueReport.items.isNotEmpty() || issueReport.accountFailure != null)

    VaultCard(
        vault = vault,
        isActive = vault.id == activeVaultId,
        unlockState = vaultUnlockState,
        syncStatus = syncStatusByVault[vault.id],
        onSelect = {
            viewModel.setActiveVault(vault)
            onNavigateToVault(vault.id)
        },
        onLock = { viewModel.lock(vault.id) },
        onUnlock = onRequestUnlock,
        onSync = { viewModel.requestManualSync(vault.id) },
        onLogout = onRequestLogout,
        onAccount = { onNavigateToAccount(vault.id) },
        issueCount = if (hasIssues) issueReport?.items?.size else null,
        onIssues = onOpenIssues,
    )
}

/**
 * Tactile bottom-trailing Material 3 Expressive FAB with spring corner morphing on press.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BitwardenAddVaultFab(onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val motion = bitwardenMotionEnabled()
    val shape = rememberBitwardenInteractiveShape(
        radii = BitwardenCornerRadii.uniform(18.dp),
        pressed = pressed,
        pressedRadius = 12.dp,
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = if (motion) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "bwAddFabScale",
    )

    FloatingActionButton(
        onClick = hapticClick(onClick),
        modifier = Modifier
            .testTag("bitwarden_add_vault")
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = shape,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        interactionSource = interactionSource,
        elevation = FloatingActionButtonDefaults.elevation(
            defaultElevation = 3.dp,
            pressedElevation = 6.dp,
        ),
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = stringResource(R.string.legacy_ui_add_vault),
            modifier = Modifier.size(26.dp),
        )
    }
}

/**
 * Material 3 Expressive 密码库卡片：
 * - 清爽明亮的轻色调底色（深色模式下同样柔和通透，不叠厚重深色内框）
 * - 官方面板几何徽章（[MaterialShapes] + [Morph]）随展开与状态平滑变形
 * - 单一持久标题与账户文案随共享弹簧平滑上移、缩放到位，配对 360° 旋转收折胶囊
 * - 展开区采用连接的主要操作与账号图标，以及分组菜单行
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun VaultCard(
    vault: BitwardenVault,
    isActive: Boolean,
    unlockState: BitwardenViewModel.UnlockState,
    syncStatus: VaultSyncStatus?,
    onSelect: () -> Unit,
    onLock: () -> Unit,
    onUnlock: () -> Unit,
    onSync: () -> Unit,
    onLogout: () -> Unit,
    onAccount: () -> Unit = {},
    issueCount: Int? = null,
    onIssues: () -> Unit = {}
) {
    val vaultRemarks = rememberBitwardenVaultRemarks()
    var editRemark by remember(vault.id) { mutableStateOf(false) }
    if (editRemark) {
        BitwardenVaultRemarkDialog(vault, vaultRemarks, onDismiss = { editRemark = false })
    }

    var expanded by remember(vault.id) { mutableStateOf(false) }
    val isUnlocked = unlockState == BitwardenViewModel.UnlockState.Unlocked
    val isUnlocking = unlockState == BitwardenViewModel.UnlockState.Unlocking
    val isSyncing = syncStatus?.isRunning == true
    val lastSyncTime = maxOf(vault.lastSyncAt ?: 0L, syncStatus?.lastSuccessAt ?: 0L)
    val status = when {
        isSyncing -> stringResource(R.string.legacy_ui_syncing)
        syncStatus?.queuedReason != null -> stringResource(R.string.sync_status_pending_short)
        syncStatus?.blockedReason != null -> formatSyncBlockReason(syncStatus.blockedReason)
        lastSyncTime > 0 -> stringResource(R.string.legacy_ui_last_sync, formatTime(lastSyncTime))
        else -> null
    }

    val colorScheme = MaterialTheme.colorScheme
    val motion = bitwardenMotionEnabled()
    val vaultMotion = rememberBitwardenVaultMotion(expanded)
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    val title = vault.displayLabel(vaultRemarks)
    val secondaryEmail = vault.email.trim().takeIf {
        it.isNotEmpty() && !it.equals(title, ignoreCase = true)
    }
    val remark = vault.localRemark(vaultRemarks)
    val hasIssues = isUnlocked && issueCount != null

    val targetContainer = bitwardenCardSurfaceColor()
    val cardContainer by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = colorSpec,
        label = "bwVaultCardContainer",
    )
    val borderTint by animateColorAsState(
        targetValue = if (isActive) {
            colorScheme.primary.copy(alpha = if (expanded) 0.30f else 0.18f)
        } else {
            colorScheme.outlineVariant.copy(alpha = if (expanded) 0.32f else 0.15f)
        },
        animationSpec = colorSpec,
        label = "bwVaultCardBorder",
    )

    val headerInteractionSource = remember { MutableInteractionSource() }
    val headerPressed by headerInteractionSource.collectIsPressedAsState()
    val cardShape = rememberBitwardenInteractiveShape(
        radii = BitwardenCornerRadii.uniform(if (expanded) 28.dp else 24.dp),
        pressed = headerPressed,
        pressedRadius = 18.dp,
    )

    val (collapsedPolygon, expandedPolygon) = when {
        isActive && isUnlocked -> MaterialShapes.Clover4Leaf to MaterialShapes.Sunny
        isActive -> MaterialShapes.Cookie6Sided to MaterialShapes.Cookie9Sided
        isUnlocked -> MaterialShapes.Circle to MaterialShapes.Clover4Leaf
        else -> MaterialShapes.Circle to MaterialShapes.Cookie6Sided
    }
    val medallionBg = when {
        isUnlocked -> colorScheme.primaryContainer
        isActive -> colorScheme.secondaryContainer
        else -> colorScheme.surfaceContainerHighest
    }
    val medallionFg = when {
        isUnlocked -> colorScheme.onPrimaryContainer
        isActive -> colorScheme.onSecondaryContainer
        else -> colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bitwarden_vault_${vault.id}")
            .clip(cardShape)
            .indication(headerInteractionSource, ripple(color = colorScheme.primary)),
        shape = cardShape,
        color = cardContainer,
        contentColor = colorScheme.onSurface,
        border = BorderStroke(1.dp, borderTint),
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
                    BitwardenMorphingMedallion(
                        icon = if (isUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        containerColor = medallionBg,
                        contentColor = medallionFg,
                        fromPolygon = collapsedPolygon,
                        toPolygon = expandedPolygon,
                        progress = { vaultMotion.expressiveProgress() },
                        busy = isUnlocking || isSyncing,
                        size = 44.dp,
                        iconSize = 21.dp,
                    )

                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            lineHeight = 26.sp,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .padding(top = 3.dp)
                            .bitwardenIdentityMotion(vaultMotion, title = true)
                            .testTag("bitwarden_vault_title_${vault.id}"),
                    )

                    BitwardenVaultToggleButton(
                        expanded = expanded,
                        motion = vaultMotion,
                        onClick = { expanded = !expanded },
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (secondaryEmail != null) {
                        Text(
                            text = secondaryEmail,
                            modifier = Modifier.bitwardenIdentityMotion(vaultMotion, depth = 0),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = vault.serverUrl,
                        modifier = Modifier.bitwardenIdentityMotion(vaultMotion, depth = 1),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant.copy(alpha = 0.86f),
                    )
                }

                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, end = 6.dp)
                        .bitwardenIdentityMotion(vaultMotion, depth = 2),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isActive) {
                        VaultStatusBadge(
                            text = stringResource(R.string.legacy_ui_current),
                            containerColor = colorScheme.primaryContainer,
                            contentColor = colorScheme.onPrimaryContainer,
                            leadingIcon = Icons.Rounded.CheckCircle,
                        )
                    }
                    VaultStatusBadge(
                        text = stringResource(
                            if (isUnlocked) R.string.ime_state_unlocked else R.string.ime_state_locked,
                        ),
                        containerColor = if (isUnlocked) {
                            colorScheme.secondaryContainer.copy(alpha = 0.78f)
                        } else {
                            colorScheme.surfaceContainerHighest.copy(alpha = 0.62f)
                        },
                        contentColor = if (isUnlocked) {
                            colorScheme.onSecondaryContainer
                        } else {
                            colorScheme.onSurfaceVariant
                        },
                        leadingIcon = if (isUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        busy = isUnlocking,
                    )
                    if (status != null) {
                        VaultStatusBadge(
                            text = status,
                            containerColor = if (isSyncing) {
                                colorScheme.primaryContainer.copy(alpha = 0.62f)
                            } else {
                                Color.Transparent
                            },
                            contentColor = if (isSyncing) {
                                colorScheme.primary
                            } else {
                                colorScheme.onSurfaceVariant
                            },
                            leadingIcon = Icons.Outlined.Sync,
                            busy = isSyncing,
                        )
                    }
                    if (hasIssues && !expanded && issueCount != null) {
                        VaultStatusBadge(
                            text = issueCount.toString(),
                            containerColor = colorScheme.errorContainer,
                            contentColor = colorScheme.onErrorContainer,
                            leadingIcon = Icons.Outlined.ErrorOutline,
                        )
                    }
                }
            }

            // 展开区：M3E 连接按钮组 + 同步问题胶囊 + 抬升感分组菜单行
            BitwardenExpandableSection(motion = vaultMotion) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Connected state actions occupy the available width; account actions stay adjacent.
                    Row(
                        modifier = Modifier.fillMaxWidth().bitwardenActionEntrance(vaultMotion),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isUnlocked) {
                            BitwardenConnectedActionButton(
                                label = stringResource(if (isSyncing) R.string.legacy_ui_syncing else R.string.legacy_ui_sync),
                                icon = Icons.Rounded.Sync,
                                contentDescription = stringResource(if (isSyncing) R.string.legacy_ui_syncing else R.string.legacy_ui_sync),
                                radii = BitwardenCornerRadii.horizontalConnected(first = true, last = false),
                                enabled = !isSyncing,
                                busy = isSyncing,
                                onClick = onSync,
                                modifier = Modifier.weight(1f).testTag("bitwarden_sync_${vault.id}"),
                            )
                            BitwardenConnectedIconButton(
                                icon = Icons.Rounded.Lock,
                                contentDescription = stringResource(R.string.legacy_ui_lock),
                                radii = BitwardenCornerRadii.horizontalConnected(first = false, last = false),
                                containerColor = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSecondaryContainer,
                                enabled = !isUnlocking,
                                onClick = onLock,
                                modifier = Modifier.width(48.dp).testTag("bitwarden_lock_${vault.id}"),
                            )
                        } else {
                            BitwardenConnectedActionButton(
                                label = stringResource(R.string.unlock),
                                icon = Icons.Rounded.LockOpen,
                                contentDescription = stringResource(R.string.unlock),
                                radii = BitwardenCornerRadii.horizontalConnected(first = true, last = false),
                                enabled = !isUnlocking,
                                busy = isUnlocking,
                                onClick = onUnlock,
                                modifier = Modifier.weight(1f).testTag("bitwarden_unlock_${vault.id}"),
                            )
                        }
                        BitwardenConnectedIconButton(
                            icon = Icons.Outlined.Edit,
                            contentDescription = stringResource(Setting.BITWARDEN_VAULT_REMARK.titleRes),
                            radii = BitwardenCornerRadii.horizontalConnected(first = false, last = false),
                            containerColor = bitwardenInnerTileColor(),
                            contentColor = if (remark.isNotBlank()) colorScheme.primary else colorScheme.onSurfaceVariant,
                            onClick = { editRemark = true },
                            modifier = Modifier.width(48.dp).testTag("bitwarden_remark_edit_${vault.id}"),
                        )
                        BitwardenConnectedIconButton(
                            icon = Icons.Outlined.Logout,
                            contentDescription = stringResource(R.string.legacy_ui_logout),
                            radii = BitwardenCornerRadii.horizontalConnected(first = false, last = true),
                            containerColor = bitwardenInnerTileColor(),
                            contentColor = colorScheme.error,
                            rippleColor = colorScheme.error,
                            onClick = onLogout,
                            modifier = Modifier.width(48.dp).testTag("bitwarden_logout_${vault.id}"),
                        )
                    }

                    // 同步问题提示（仅解锁且存在问题时挂载，锁定立即移除）
                    if (hasIssues && issueCount != null) {
                        VaultSyncIssuesBanner(
                            issueCount = issueCount,
                            onClick = onIssues,
                            modifier = Modifier.bitwardenActionEntrance(vaultMotion, stage = 1),
                        )
                    }

                    // 抬升感分组菜单行（不堆深色暗框，保持轻盈通透）
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bitwardenActionEntrance(vaultMotion, stage = if (hasIssues) 2 else 1),
                        verticalArrangement = Arrangement.spacedBy(BitwardenGroupGap),
                    ) {
                        if (!isActive) {
                            VaultMenuRow(
                                title = stringResource(R.string.bitwarden_settings_select_account),
                                icon = Icons.Outlined.CheckCircle,
                                first = true,
                                last = false,
                                accentIcon = true,
                                onClick = onSelect,
                            )
                        }
                        VaultMenuRow(
                            title = stringResource(R.string.bitwarden_account_security),
                            icon = Icons.Outlined.ManageAccounts,
                            first = isActive,
                            last = true,
                            showChevron = true,
                            onClick = onAccount,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VaultSyncIssuesBanner(
    issueCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberBitwardenInteractiveShape(
        radii = BitwardenCornerRadii.uniform(20.dp),
        pressed = pressed,
        pressedRadius = 12.dp,
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = colorScheme.error),
                onClick = onClick,
            ),
        shape = shape,
        color = colorScheme.errorContainer,
        contentColor = colorScheme.onErrorContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(30.dp),
                shape = MaterialShapes.SoftBurst.toShape(),
                color = colorScheme.error,
                contentColor = colorScheme.onError,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Text(
                text = stringResource(R.string.bitwarden_sync_issues_button, issueCount),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun VaultStatusBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    leadingIcon: ImageVector? = null,
    busy: Boolean = false,
) {
    val padded = containerColor != Color.Transparent
    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (padded) 9.dp else 4.dp,
                vertical = 4.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (busy) {
                BitwardenExpressiveSpinner(
                    color = contentColor,
                    modifier = Modifier.size(14.dp),
                )
            } else if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun VaultMenuRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    first: Boolean = true,
    last: Boolean = true,
    enabled: Boolean = true,
    destructive: Boolean = false,
    accentIcon: Boolean = false,
    showChevron: Boolean = false,
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberBitwardenInteractiveShape(
        radii = BitwardenCornerRadii.vertical(first = first, last = last, outer = 20.dp, inner = 6.dp),
        pressed = pressed && enabled,
        pressedRadius = 12.dp,
    )

    val fgColor = when {
        destructive -> colorScheme.error
        !enabled -> colorScheme.onSurface.copy(alpha = 0.38f)
        else -> colorScheme.onSurface
    }
    val iconColor = when {
        destructive -> colorScheme.error
        !enabled -> colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        accentIcon -> colorScheme.primary
        else -> colorScheme.onSurfaceVariant
    }
    val iconBg = when {
        destructive -> colorScheme.errorContainer.copy(alpha = 0.60f)
        accentIcon -> colorScheme.primaryContainer.copy(alpha = 0.55f)
        else -> colorScheme.secondaryContainer.copy(alpha = 0.45f)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(
                    color = if (destructive) colorScheme.error else colorScheme.primary,
                ),
                onClick = onClick,
            ),
        shape = shape,
        color = bitwardenInnerTileColor(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(32.dp),
                shape = RoundedCornerShape(10.dp),
                color = iconBg,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = fgColor,
                )
                if (!supporting.isNullOrBlank()) {
                    Text(
                        text = supporting,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.primary,
                    )
                }
            }
            if (showChevron && enabled) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * 空 Vault 提示卡片
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EmptyVaultCard(onAddClick: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = bitwardenRestingSurfaceColor(),
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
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
                color = colorScheme.primaryContainer,
                contentColor = colorScheme.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.CloudOff,
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = stringResource(R.string.legacy_ui_bitwarden_disconnected),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )

            Text(
                text = stringResource(R.string.legacy_ui_bitwarden_login_to_sync),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = onAddClick,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.legacy_ui_bitwarden_add_account),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/**
 * 同步设置与安全卡片
 */
@Composable
fun SyncSettingsCard(
    isAutoSyncEnabled: Boolean,
    onAutoSyncChanged: (Boolean) -> Unit,
    isSyncOnWifiOnly: Boolean,
    onSyncOnWifiOnlyChanged: (Boolean) -> Unit,
    isNeverLockEnabled: Boolean = false,
    onNeverLockChanged: (Boolean) -> Unit = {},
    canEnableNeverLock: Boolean = true,
    pendingCount: Int = 0,
    conflictCount: Int = 0,
    failedCount: Int = 0,
    onOpenSyncQueue: () -> Unit = {},
    activeVault: BitwardenVault? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(BitwardenGroupGap)) {
        SyncQueueEntryCard(pendingCount, failedCount, onOpenSyncQueue, last = false, conflictCount = conflictCount)
        BitwardenSettingRow(
            containerColor = bitwardenCardSurfaceColor(),
            title = stringResource(R.string.legacy_ui_auto_sync),
            icon = Icons.Outlined.Sync,
            supporting = stringResource(R.string.legacy_ui_auto_sync_hint),
            first = false,
            last = false,
            checked = isAutoSyncEnabled,
            onCheckedChange = onAutoSyncChanged,
        )
        BitwardenSettingRow(
            containerColor = bitwardenCardSurfaceColor(),
            title = stringResource(R.string.legacy_ui_sync_wifi_only),
            icon = Icons.Outlined.Wifi,
            first = false,
            last = true,
            checked = isSyncOnWifiOnly,
            onCheckedChange = onSyncOnWifiOnlyChanged,
            enabled = isAutoSyncEnabled,
        )

        Spacer(Modifier.height(10.dp))
        BitwardenSectionTitle(stringResource(R.string.bitwarden_settings_security))
        val context = LocalContext.current
        val repository = remember { BitwardenRepository.getInstance(context) }
        var anyBound by remember(activeVault) { mutableStateOf(repository.hasAnyBiometrics()) }
        if (activeVault != null) key(activeVault.id) {
            val activity = LocalActivity.current as? FragmentActivity
            val scope = rememberCoroutineScope()
            var bound by remember(activeVault) { mutableStateOf(repository.hasBiometrics(activeVault.id)) }
            var enrolling by remember { mutableStateOf(false) }
            var busy by remember { mutableStateOf(false) }
            fun refresh() {
                bound = repository.hasBiometrics(activeVault.id)
                anyBound = repository.hasAnyBiometrics()
            }
            BitwardenSettingRow(
                containerColor = bitwardenCardSurfaceColor(),
                title = stringResource(R.string.biometric_unlock),
                supporting = activeVault.email,
                icon = Icons.Outlined.Fingerprint,
                last = false,
                checked = bound,
                enabled = !busy && (bound || !isNeverLockEnabled),
                onCheckedChange = { enable ->
                    if (!enable) {
                        busy = true
                        scope.launch(Dispatchers.Main.immediate) {
                            try {
                                if (!repository.disableBiometrics(activeVault.id)) {
                                    Toast.makeText(context, R.string.biometric_auth_failed, Toast.LENGTH_SHORT).show()
                                }
                            } finally {
                                refresh()
                                busy = false
                            }
                        }
                    } else if (activity != null && BiometricAuthHelper(context).isStrongBiometricAvailable()) {
                        enrolling = true
                    } else {
                        Toast.makeText(context, BiometricAuthHelper(context).getBiometricStatusMessage(), Toast.LENGTH_LONG).show()
                    }
                },
                modifier = Modifier.testTag("bitwarden_biometric_unlock"),
            )
            if (enrolling) BitwardenDatabaseUnlockDialog(
                vault = activeVault,
                repository = repository,
                isRequestCurrent = { enrolling && !isNeverLockEnabled },
                onDismiss = { enrolling = false; refresh() },
                onUnlocked = { enrolling = false; refresh() },
                enrolling = true,
            )
        }
        BitwardenSettingRow(
            containerColor = bitwardenCardSurfaceColor(),
            title = stringResource(R.string.legacy_ui_never_lock),
            icon = Icons.Outlined.LockOpen,
            supporting = stringResource(R.string.legacy_ui_never_lock_hint),
            first = activeVault == null,
            last = true,
            checked = isNeverLockEnabled,
            onCheckedChange = onNeverLockChanged,
            enabled = isNeverLockEnabled || (canEnableNeverLock && !anyBound),
            modifier = Modifier.testTag("bitwarden_never_lock"),
        )
    }
}

/**
 * 解锁 Vault 对话框
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UnlockVaultDialog(
    email: String,
    onUnlock: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        icon = {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = MaterialShapes.Cookie6Sided.toShape(),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.LockOpen,
                        contentDescription = null,
                        modifier = Modifier.size(23.dp),
                    )
                }
            }
        },
        title = { Text(stringResource(R.string.legacy_ui_unlock_vault)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = stringResource(R.string.legacy_ui_unlock_account_hint, email),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.master_password)) },
                    visualTransformation = if (showPassword) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = null,
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onUnlock(password) },
                enabled = password.isNotBlank(),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.unlock))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

/**
 * 格式化时间
 */
@Composable
private fun formatTime(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - timestamp

    return when {
        diff < 60_000 -> stringResource(R.string.time_just_now)
        diff < 3600_000 -> stringResource(R.string.legacy_ui_minutes_ago, diff / 60_000)
        diff < 86400_000 -> stringResource(R.string.legacy_ui_hours_ago, diff / 3600_000)
        else -> {
            val sdf = SimpleDateFormat("MM-dd HH:mm", LocalConfiguration.current.locales[0] ?: Locale.ROOT)
            sdf.format(Date(timestamp))
        }
    }
}

@Composable
private fun formatSyncBlockReason(reason: takagi.ru.monica.bitwarden.sync.SyncBlockReason): String {
    return when (reason) {
        takagi.ru.monica.bitwarden.sync.SyncBlockReason.AUTO_SYNC_DISABLED -> stringResource(R.string.legacy_ui_auto_sync_disabled)
        takagi.ru.monica.bitwarden.sync.SyncBlockReason.NETWORK_UNAVAILABLE -> stringResource(R.string.legacy_ui_network_unavailable)
        takagi.ru.monica.bitwarden.sync.SyncBlockReason.WIFI_REQUIRED -> stringResource(R.string.legacy_ui_waiting_wifi)
        takagi.ru.monica.bitwarden.sync.SyncBlockReason.VAULT_LOCKED -> stringResource(R.string.legacy_ui_vault_locked)
        takagi.ru.monica.bitwarden.sync.SyncBlockReason.AUTH_REQUIRED -> stringResource(R.string.legacy_ui_reauthenticate)
    }
}

/**
 * 同步队列入口卡片
 */
@Composable
internal fun SyncQueueEntryCard(
    pendingCount: Int,
    failedCount: Int,
    onClick: () -> Unit,
    last: Boolean = true,
    conflictCount: Int = 0,
) {
    val colorScheme = MaterialTheme.colorScheme
    val counts = listOfNotNull(
        if (conflictCount > 0) stringResource(R.string.bw_conflicts_count, conflictCount) else null,
        if (pendingCount > 0) stringResource(R.string.legacy_ui_pending_count, pendingCount) else null,
        if (failedCount > 0) stringResource(R.string.legacy_ui_failed_count, failedCount) else null,
    ).joinToString(" · ")
    val totalActive = pendingCount + failedCount + conflictCount
    val icon = if (failedCount + conflictCount > 0) Icons.Outlined.SyncProblem else Icons.Outlined.CloudSync
    val iconTint = if (failedCount > 0) colorScheme.error else colorScheme.primary
    val badgeBg = if (failedCount > 0) colorScheme.errorContainer else colorScheme.secondaryContainer
    val badgeFg = if (failedCount > 0) colorScheme.onErrorContainer else colorScheme.onSecondaryContainer

    BitwardenSettingRow(
        containerColor = bitwardenCardSurfaceColor(),
        title = stringResource(R.string.legacy_ui_sync_queue),
        icon = icon,
        supporting = counts.takeIf { it.isNotBlank() },
        onClick = onClick,
        last = last,
        iconTint = iconTint,
        trailingBadge = totalActive.takeIf { it > 0 }?.toString(),
        trailingBadgeContainerColor = badgeBg,
        trailingBadgeContentColor = badgeFg,
        modifier = Modifier.testTag("bitwarden_sync_queue_entry"),
    )
}
