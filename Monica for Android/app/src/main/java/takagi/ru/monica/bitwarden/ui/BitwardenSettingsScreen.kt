package takagi.ru.monica.bitwarden.ui

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Shield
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.displayLabel
import takagi.ru.monica.bitwarden.localRemark
import takagi.ru.monica.bitwarden.rememberBitwardenVaultRemarks
import takagi.ru.monica.bitwarden.sync.VaultSyncStatus
import takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.ui.components.MonicaExpansionChevron
import takagi.ru.monica.ui.components.OutlinedTextField
import takagi.ru.monica.ui.screens.Setting
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Bitwarden 设置界面
 *
 * 功能：
 * - 查看已连接的 Vault
 * - 添加新的 Vault
 * - 管理同步设置
 * - 锁定/解锁 Vault
 * - 登出 Vault
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BitwardenSettingsScreen(
    viewModel: BitwardenViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToLogin: () -> Unit,
    onNavigateToVault: (Long) -> Unit,
    onNavigateToAccount: (Long) -> Unit,
    onNavigateToSyncQueue: () -> Unit = {}
) {
    val vaultRemarks = rememberBitwardenVaultRemarks()
    val vaults by viewModel.vaults.collectAsState()
    val activeVault by viewModel.activeVault.collectAsState()
    val unlockStateByVault by viewModel.unlockStateByVault.collectAsState()
    val syncStatusByVault by viewModel.syncStatusByVault.collectAsState()
    val syncState by viewModel.syncState.collectAsState()
    val issueReports by viewModel.syncIssueReports.collectAsState()
    var issueVaultId by remember { mutableStateOf<Long?>(null) }
    val isNeverLockEnabled by viewModel.isNeverLockEnabledFlow.collectAsState()
    val isAutoSyncEnabled by viewModel.isAutoSyncEnabledFlow.collectAsState()
    val isSyncOnWifiOnly by viewModel.isSyncOnWifiOnlyFlow.collectAsState()
    val queueSummary by viewModel.syncQueueSummary.collectAsState()
    val context = LocalContext.current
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
        activeVault?.userId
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                navigationIcon = {
                    BitwardenTonalIconAction(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        onClick = onNavigateBack,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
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
                                        context.getString(R.string.legacy_ui_sync_wait),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                                viewModel.syncUnlockedVaults()
                            },
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = if (isAnyVaultSyncing) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            iconContent = if (isAnyVaultSyncing) {
                                {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                    BitwardenTonalIconAction(
                        icon = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.legacy_ui_add_vault),
                        onClick = onNavigateToLogin,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        restingRadius = 14.dp,
                        pressedRadius = 10.dp,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                }
            )
        }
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
                                .weight(0.52f)
                                .fillMaxHeight(),
                            contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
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
                                    val vaultUnlockState = unlockStateByVault[vault.id]
                                        ?: if (viewModel.isVaultUnlocked(vault.id)) {
                                            BitwardenViewModel.UnlockState.Unlocked
                                        } else {
                                            BitwardenViewModel.UnlockState.Locked
                                        }
                                    val vaultSyncStatus = syncStatusByVault[vault.id]
                                    val issueReport = issueReports[vault.id]
                                    val hasIssues = vaultUnlockState == BitwardenViewModel.UnlockState.Unlocked &&
                                        issueReport != null &&
                                        (issueReport.items.isNotEmpty() || issueReport.accountFailure != null)
                                    VaultCard(
                                        vault = vault,
                                        isActive = vault.id == activeVault?.id,
                                        unlockState = vaultUnlockState,
                                        syncStatus = vaultSyncStatus,
                                        onSelect = {
                                            viewModel.setActiveVault(vault)
                                            onNavigateToVault(vault.id)
                                        },
                                        onLock = { viewModel.lock(vault.id) },
                                        onUnlock = {
                                            vaultToUnlock = vault
                                            showUnlockDialog = true
                                        },
                                        onSync = { viewModel.requestManualSync(vault.id) },
                                        onLogout = {
                                            vaultToLogout = vault
                                            showLogoutConfirmDialog = true
                                        },
                                        onAccount = { onNavigateToAccount(vault.id) },
                                        issueCount = if (hasIssues) issueReport?.items?.size else null,
                                        onIssues = { issueVaultId = vault.id },
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(0.48f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(top = 8.dp, bottom = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            BitwardenSectionTitle(stringResource(R.string.legacy_ui_sync_settings))
                            SyncSettingsCard(
                                pendingCount = queueSummary.pending,
                                failedCount = queueSummary.failed,
                                onOpenSyncQueue = onNavigateToSyncQueue,
                                isAutoSyncEnabled = isAutoSyncEnabled,
                                onAutoSyncChanged = { viewModel.isAutoSyncEnabled = it },
                                isSyncOnWifiOnly = isSyncOnWifiOnly,
                                onSyncOnWifiOnlyChanged = { viewModel.isSyncOnWifiOnly = it },
                                canEnableNeverLock = activeVault != null,
                                isNeverLockEnabled = isNeverLockEnabled,
                                onNeverLockChanged = onNeverLockToggle,
                            )
                            BitwardenSectionTitle(stringResource(R.string.about))
                            AboutCard()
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
                        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // 已连接的 Vault
                        item {
                            BitwardenSectionTitle(
                                title = stringResource(R.string.legacy_ui_connected_vaults),
                                badgeText = vaults.size.takeIf { it > 0 }?.toString(),
                            )
                        }

                        if (vaults.isEmpty()) {
                            item {
                                EmptyVaultCard(onAddClick = onNavigateToLogin)
                            }
                        } else {
                            items(vaults, key = { it.id }) { vault ->
                                val vaultUnlockState = unlockStateByVault[vault.id]
                                    ?: if (viewModel.isVaultUnlocked(vault.id)) {
                                        BitwardenViewModel.UnlockState.Unlocked
                                    } else {
                                        BitwardenViewModel.UnlockState.Locked
                                    }
                                val vaultSyncStatus = syncStatusByVault[vault.id]
                                val issueReport = issueReports[vault.id]
                                val hasIssues = vaultUnlockState == BitwardenViewModel.UnlockState.Unlocked &&
                                    issueReport != null &&
                                    (issueReport.items.isNotEmpty() || issueReport.accountFailure != null)
                                VaultCard(
                                    vault = vault,
                                    isActive = vault.id == activeVault?.id,
                                    unlockState = vaultUnlockState,
                                    syncStatus = vaultSyncStatus,
                                    onSelect = {
                                        viewModel.setActiveVault(vault)
                                        onNavigateToVault(vault.id)
                                    },
                                    onLock = { viewModel.lock(vault.id) },
                                    onUnlock = {
                                        vaultToUnlock = vault
                                        showUnlockDialog = true
                                    },
                                    onSync = { viewModel.requestManualSync(vault.id) },
                                    onLogout = {
                                        vaultToLogout = vault
                                        showLogoutConfirmDialog = true
                                    },
                                    onAccount = { onNavigateToAccount(vault.id) },
                                    issueCount = if (hasIssues) issueReport?.items?.size else null,
                                    onIssues = { issueVaultId = vault.id },
                                )
                            }
                        }

                        // 同步设置
                        item {
                            BitwardenSectionTitle(stringResource(R.string.legacy_ui_sync_settings))
                        }

                        item {
                            SyncSettingsCard(
                                pendingCount = queueSummary.pending,
                                failedCount = queueSummary.failed,
                                onOpenSyncQueue = onNavigateToSyncQueue,
                                isAutoSyncEnabled = isAutoSyncEnabled,
                                onAutoSyncChanged = { viewModel.isAutoSyncEnabled = it },
                                isSyncOnWifiOnly = isSyncOnWifiOnly,
                                onSyncOnWifiOnlyChanged = { viewModel.isSyncOnWifiOnly = it },
                                canEnableNeverLock = activeVault != null,
                                isNeverLockEnabled = isNeverLockEnabled,
                                onNeverLockChanged = onNeverLockToggle,
                            )
                        }

                        // 关于
                        item {
                            BitwardenSectionTitle(stringResource(R.string.about))
                        }

                        item {
                            AboutCard()
                        }

                        // 底部间距
                        item {
                            Spacer(modifier = Modifier.height(24.dp))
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
                Icon(
                    imageVector = Icons.Outlined.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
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
                    shape = RoundedCornerShape(50),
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

    val issueVault = vaults.firstOrNull { it.id == issueVaultId }
    val visibleReport = issueVaultId?.let { issueReports[it] }
    if (issueVault != null && visibleReport != null && viewModel.isVaultUnlocked(issueVault.id)) {
        BitwardenSyncIssuesSheet(
            account = issueVault.displayLabel(vaultRemarks),
            report = visibleReport,
            onDismiss = { issueVaultId = null },
            onRetry = { viewModel.requestManualSync(issueVault.id) },
        )
    } else if (issueVaultId != null) {
        LaunchedEffect(issueVaultId, visibleReport) { issueVaultId = null }
    }

    // 解锁对话框
    if (showUnlockDialog && vaultToUnlock != null) {
        UnlockVaultDialog(
            email = vaultToUnlock!!.email,
            onUnlock = { password ->
                viewModel.unlock(vaultToUnlock!!.id, password)
                showUnlockDialog = false
                vaultToUnlock = null
            },
            onDismiss = {
                showUnlockDialog = false
                vaultToUnlock = null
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

/**
 * 统一的一体式 M3 Expressive 密码库卡片：
 * - 整张卡片保持单一连续的大圆角色块，不拆成杂乱条块
 * - 顶部状态胶囊与展开箭头居顶排布，下方账户名称、邮箱、服务器享有完整卡片宽度（大字号从容换行）
 * - 展开在卡片内部平滑展开：核心胶囊操作 + 单一内嵌安静操作面板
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
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    val title = vault.displayLabel(vaultRemarks)
    val secondaryEmail = vault.email.trim().takeIf { it.isNotEmpty() && !it.equals(title, ignoreCase = true) }
    val remark = vault.localRemark(vaultRemarks)
    val hasIssues = isUnlocked && issueCount != null

    val cardContainer by animateColorAsState(
        targetValue = if (isActive) colorScheme.secondaryContainer else colorScheme.surfaceContainer,
        animationSpec = colorSpec,
        label = "bwVaultCardContainer",
    )
    val primaryTextColor = if (isActive) colorScheme.onSecondaryContainer else colorScheme.onSurface
    val secondaryTextColor = if (isActive) {
        colorScheme.onSecondaryContainer.copy(alpha = 0.78f)
    } else {
        colorScheme.onSurfaceVariant
    }

    val headerInteractionSource = remember { MutableInteractionSource() }
    val cardShape = RoundedCornerShape(28.dp)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bitwarden_vault_${vault.id}"),
        shape = cardShape,
        color = cardContainer,
        contentColor = primaryTextColor,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 卡片头部：顶部状态行 + 全宽账户信息
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(
                        RoundedCornerShape(
                            topStart = 28.dp,
                            topEnd = 28.dp,
                            bottomStart = if (expanded) 12.dp else 28.dp,
                            bottomEnd = if (expanded) 12.dp else 28.dp,
                        )
                    )
                    .clickable(
                        role = Role.Button,
                        interactionSource = headerInteractionSource,
                        indication = ripple(color = colorScheme.primary),
                        onClick = { expanded = !expanded },
                    )
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 顶部状态栏 + 展开指示器
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isActive) {
                            VaultStatusBadge(
                                text = stringResource(R.string.legacy_ui_current),
                                containerColor = colorScheme.primary,
                                contentColor = colorScheme.onPrimary,
                                leadingIcon = Icons.Rounded.CheckCircle,
                            )
                        }

                        VaultStatusBadge(
                            text = stringResource(if (isUnlocked) R.string.ime_state_unlocked else R.string.ime_state_locked),
                            containerColor = if (isUnlocked) {
                                colorScheme.surfaceContainerLowest
                            } else {
                                colorScheme.surfaceContainerLowest.copy(alpha = 0.65f)
                            },
                            contentColor = if (isUnlocked) colorScheme.primary else secondaryTextColor,
                            leadingIcon = if (isUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                            busy = isUnlocking,
                        )

                        if (hasIssues && !expanded) {
                            Surface(
                                modifier = Modifier.size(24.dp),
                                shape = CircleShape,
                                color = colorScheme.errorContainer,
                                contentColor = colorScheme.onErrorContainer,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.ErrorOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier.size(32.dp),
                        shape = CircleShape,
                        color = colorScheme.surfaceContainerLowest.copy(alpha = 0.72f),
                        contentColor = primaryTextColor,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            MonicaExpansionChevron(
                                expanded = expanded,
                                contentDescription = stringResource(if (expanded) R.string.collapse else R.string.expand),
                                modifier = Modifier.size(20.dp),
                                tint = primaryTextColor,
                            )
                        }
                    }
                }

                // 账户身份信息：完整宽度，无多余左右缩进
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryTextColor,
                    )
                    if (secondaryEmail != null) {
                        Text(
                            text = secondaryEmail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = secondaryTextColor,
                        )
                    }
                    Text(
                        text = vault.serverUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryTextColor.copy(alpha = 0.82f),
                    )
                    if (status != null) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 1.75.dp,
                                    color = colorScheme.primary,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Sync,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                    tint = secondaryTextColor.copy(alpha = 0.78f),
                                )
                            }
                            Text(
                                text = status,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSyncing) colorScheme.primary else secondaryTextColor,
                            )
                        }
                    }
                }
            }

            // 展开内容：收纳在同一张卡片内部，色彩克制、层级清晰
            BitwardenExpandableSection(expanded = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // 横向纯图标快捷操作组（同步 / 锁定或解锁 / 备注 / 登出）
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        if (isUnlocked) {
                            BitwardenConnectedIconButton(
                                icon = Icons.Rounded.Sync,
                                contentDescription = stringResource(if (isSyncing) R.string.legacy_ui_syncing else R.string.legacy_ui_sync),
                                radii = BitwardenCornerRadii(24.dp, 8.dp, 24.dp, 8.dp),
                                containerColor = colorScheme.primary,
                                contentColor = colorScheme.onPrimary,
                                enabled = !isSyncing,
                                busy = isSyncing,
                                onClick = onSync,
                                modifier = Modifier
                                    .weight(1.2f)
                                    .testTag("bitwarden_sync_${vault.id}"),
                            )
                            BitwardenConnectedIconButton(
                                icon = Icons.Rounded.Lock,
                                contentDescription = stringResource(R.string.legacy_ui_lock),
                                radii = BitwardenCornerRadii.uniform(8.dp),
                                containerColor = colorScheme.surfaceContainerLowest,
                                contentColor = colorScheme.onSurface,
                                enabled = !isUnlocking,
                                onClick = onLock,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("bitwarden_lock_${vault.id}"),
                            )
                        } else {
                            BitwardenConnectedIconButton(
                                icon = Icons.Rounded.LockOpen,
                                contentDescription = stringResource(R.string.unlock),
                                radii = BitwardenCornerRadii(24.dp, 8.dp, 24.dp, 8.dp),
                                containerColor = colorScheme.primary,
                                contentColor = colorScheme.onPrimary,
                                enabled = !isUnlocking,
                                busy = isUnlocking,
                                onClick = onUnlock,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .testTag("bitwarden_unlock_${vault.id}"),
                            )
                        }
                        BitwardenConnectedIconButton(
                            icon = Icons.Outlined.Edit,
                            contentDescription = stringResource(Setting.BITWARDEN_VAULT_REMARK.titleRes),
                            radii = BitwardenCornerRadii.uniform(8.dp),
                            containerColor = colorScheme.surfaceContainerLowest,
                            contentColor = if (remark.isNotBlank()) colorScheme.primary else colorScheme.onSurface,
                            onClick = { editRemark = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bitwarden_remark_edit_${vault.id}"),
                        )
                        BitwardenConnectedIconButton(
                            icon = Icons.Outlined.Logout,
                            contentDescription = stringResource(R.string.legacy_ui_logout),
                            radii = BitwardenCornerRadii(8.dp, 24.dp, 8.dp, 24.dp),
                            containerColor = colorScheme.surfaceContainerLowest,
                            contentColor = colorScheme.error,
                            rippleColor = colorScheme.error,
                            onClick = onLogout,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bitwarden_logout_${vault.id}"),
                        )
                    }

                    // 同步问题提示（仅解锁且存在问题时出现，锁定立即移除）
                    if (hasIssues && issueCount != null) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(
                                    role = Role.Button,
                                    onClick = onIssues,
                                ),
                            shape = RoundedCornerShape(18.dp),
                            color = colorScheme.errorContainer,
                            contentColor = colorScheme.onErrorContainer,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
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

                    // 精简内嵌面板：仅保留需要文字表达的切换当前与账号安全入口
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = colorScheme.surfaceContainerLowest,
                        contentColor = colorScheme.onSurface,
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (!isActive) {
                                VaultMenuRow(
                                    title = stringResource(R.string.bitwarden_settings_select_account),
                                    icon = Icons.Outlined.CheckCircle,
                                    onClick = onSelect,
                                )
                                VaultMenuDivider()
                            }
                            VaultMenuRow(
                                title = stringResource(R.string.bitwarden_account_security),
                                icon = Icons.Outlined.ManageAccounts,
                                showChevron = true,
                                onClick = onAccount,
                            )
                        }
                    }
                }
            }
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
    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    strokeWidth = 1.75.dp,
                    color = contentColor,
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
                style = MaterialTheme.typography.labelMedium,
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
    enabled: Boolean = true,
    destructive: Boolean = false,
    showChevron: Boolean = false,
) {
    val colorScheme = MaterialTheme.colorScheme
    val fgColor = when {
        destructive -> colorScheme.error
        !enabled -> colorScheme.onSurface.copy(alpha = 0.38f)
        else -> colorScheme.onSurface
    }
    val iconColor = when {
        destructive -> colorScheme.error
        !enabled -> colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        else -> colorScheme.onSurfaceVariant
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(20.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (destructive) FontWeight.Medium else FontWeight.Normal,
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
                tint = colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun VaultMenuDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 50.dp, end = 16.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
    )
}

/**
 * 空 Vault 提示卡片
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EmptyVaultCard(onAddClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                modifier = Modifier.size(56.dp),
                shape = MaterialShapes.Cookie6Sided.toShape(),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.CloudOff,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = onAddClick,
                shape = RoundedCornerShape(50),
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
    failedCount: Int = 0,
    onOpenSyncQueue: () -> Unit = {}
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(BitwardenGroupGap)) {
        SyncQueueEntryCard(pendingCount, failedCount, onOpenSyncQueue, last = false)
        BitwardenSettingRow(
            title = stringResource(R.string.legacy_ui_auto_sync),
            icon = Icons.Outlined.Sync,
            supporting = stringResource(R.string.legacy_ui_auto_sync_hint),
            first = false,
            last = false,
            checked = isAutoSyncEnabled,
            onCheckedChange = onAutoSyncChanged,
        )
        BitwardenSettingRow(
            title = stringResource(R.string.legacy_ui_sync_wifi_only),
            icon = Icons.Outlined.Wifi,
            supporting = stringResource(R.string.legacy_ui_sync_wifi_only_hint),
            first = false,
            last = true,
            checked = isSyncOnWifiOnly,
            onCheckedChange = onSyncOnWifiOnlyChanged,
            enabled = isAutoSyncEnabled,
        )

        Spacer(Modifier.height(10.dp))
        BitwardenSectionTitle(stringResource(R.string.bitwarden_settings_security))

        BitwardenSettingRow(
            title = stringResource(R.string.legacy_ui_never_lock),
            icon = Icons.Outlined.LockOpen,
            supporting = stringResource(R.string.legacy_ui_never_lock_hint),
            first = true,
            last = !isNeverLockEnabled,
            checked = isNeverLockEnabled,
            onCheckedChange = onNeverLockChanged,
            enabled = isNeverLockEnabled || canEnableNeverLock,
            modifier = Modifier.testTag("bitwarden_never_lock"),
        )
        if (isNeverLockEnabled) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = bitwardenGroupShape(first = false, last = true),
                color = colorScheme.surfaceContainerHigh,
                contentColor = colorScheme.onSurfaceVariant,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.legacy_ui_never_lock_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * 关于卡片
 */
@Composable
fun AboutCard() {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(BitwardenGroupOuterRadius),
        color = colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = stringResource(R.string.legacy_ui_bitwarden_integration),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Text(
                text = stringResource(R.string.legacy_ui_bitwarden_integration_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.surfaceContainerLowest,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.legacy_ui_supported_servers),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.legacy_ui_bitwarden_servers),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * 解锁 Vault 对话框
 */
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
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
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
                shape = RoundedCornerShape(50),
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
            val sdf = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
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
    last: Boolean = true
) {
    val colorScheme = MaterialTheme.colorScheme
    val counts = listOfNotNull(
        if (pendingCount > 0) stringResource(R.string.legacy_ui_pending_count, pendingCount) else null,
        if (failedCount > 0) stringResource(R.string.legacy_ui_failed_count, failedCount) else null,
    ).joinToString(" · ")
    val totalActive = pendingCount + failedCount
    val icon = if (failedCount > 0) Icons.Outlined.SyncProblem else Icons.Outlined.CloudSync
    val iconTint = if (failedCount > 0) colorScheme.error else colorScheme.primary
    val badgeBg = if (failedCount > 0) colorScheme.errorContainer else colorScheme.secondaryContainer
    val badgeFg = if (failedCount > 0) colorScheme.onErrorContainer else colorScheme.onSecondaryContainer

    BitwardenSettingRow(
        title = stringResource(R.string.legacy_ui_sync_queue),
        icon = icon,
        supporting = counts.ifBlank { stringResource(R.string.bitwarden_settings_queue_hint) },
        onClick = onClick,
        last = last,
        iconTint = iconTint,
        trailingBadge = totalActive.takeIf { it > 0 }?.toString(),
        trailingBadgeContainerColor = badgeBg,
        trailingBadgeContentColor = badgeFg,
        modifier = Modifier.testTag("bitwarden_sync_queue_entry"),
    )
}
