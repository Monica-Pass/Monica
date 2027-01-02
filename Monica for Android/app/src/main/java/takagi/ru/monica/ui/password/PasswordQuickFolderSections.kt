package takagi.ru.monica.ui

import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.ui.haptic.rememberHapticFeedback
import takagi.ru.monica.ui.password.design.GroupEditor
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.LocalContentColor
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SyncProblem
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.combine
import takagi.ru.monica.R
import takagi.ru.monica.data.KeePassSyncPhase
import takagi.ru.monica.data.KeePassSyncStatus
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.MdbxSyncStatus
import takagi.ru.monica.sync.SyncErrorKind
import takagi.ru.monica.sync.SyncPhase
import takagi.ru.monica.sync.SyncTarget
import takagi.ru.monica.sync.SyncTaskRunner
import takagi.ru.monica.workers.MdbxExternalPublishWorker
import takagi.ru.monica.ui.components.FolderStatusBar
import takagi.ru.monica.ui.components.FolderTone
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.components.QuickStatusDeleteBar
import takagi.ru.monica.ui.components.QuickStatusDeletePhase
import takagi.ru.monica.ui.components.QuickStatusDeleteState
import takagi.ru.monica.ui.components.QuickStatusTransferBar
import takagi.ru.monica.ui.components.QuickStatusTransferPhase
import takagi.ru.monica.ui.components.QuickStatusTransferState
import takagi.ru.monica.ui.components.localExpressiveMotionEnabled
import takagi.ru.monica.ui.password.AllVaultLoadingState
import takagi.ru.monica.ui.password.AllVaultLoadingStatus
import takagi.ru.monica.ui.password.KeePassFileActions
import takagi.ru.monica.ui.password.KeePassFileStatus
import takagi.ru.monica.ui.password.PasswordBatchDeleteGlobalProgressState
import takagi.ru.monica.ui.password.PasswordBatchDeletePhase
import takagi.ru.monica.ui.password.PasswordBatchTransferGlobalProgressState
import takagi.ru.monica.ui.password.PasswordBatchTransferPhase
import takagi.ru.monica.viewmodel.CategoryFilter

internal fun LocalMdbxDatabase.mdbxPathShouldFlushPendingUpload(): Boolean =
    lastSyncStatus == MdbxSyncStatus.PENDING_UPLOAD.name

internal data class MdbxPathSyncState(
    val databaseId: Long,
    val pendingCount: Int,
    val isSyncing: Boolean,
    val lastSyncStatus: String? = null,
    val provider: Int? = null,
    val onSync: () -> Unit
)

internal data class QuickStatusBitwardenSyncState(
    val vaultName: String,
    val isRunning: Boolean
)

internal data class QuickStatusKeePassSyncState(
    val databaseId: Long,
    val databaseName: String,
    val status: KeePassSyncStatus,
    val phase: KeePassSyncPhase?,
    val coordinatorPhase: SyncPhase? = null,
    val coordinatorErrorKind: SyncErrorKind? = null,
    val coordinatorErrorMessage: String? = null,
    val provider: Int? = null,
    val progress: kotlinx.coroutines.flow.StateFlow<takagi.ru.monica.sync.VaultSyncProgress>? = null,
    val onSync: () -> Unit
) {
    val isRunning: Boolean
        get() = coordinatorPhase == SyncPhase.RUNNING ||
            status == KeePassSyncStatus.SYNCING ||
            phase == KeePassSyncPhase.UPLOADING ||
            phase == KeePassSyncPhase.DOWNLOADING ||
            phase == KeePassSyncPhase.COMPARING

    val hasCoordinatorError: Boolean
        get() = coordinatorPhase == SyncPhase.BLOCKED ||
            coordinatorPhase == SyncPhase.FAILED ||
            coordinatorPhase == SyncPhase.CONFLICT
}

internal fun LocalMdbxDatabase.mdbxPathPendingSyncCount(cachedCount: Int? = null): Int {
    return when (runCatching { MdbxSyncStatus.valueOf(lastSyncStatus) }.getOrNull()) {
        // Diagnostics may finish after a successful sync. The current persisted
        // status takes precedence over their older cached count.
        MdbxSyncStatus.LOCAL_ONLY,
        MdbxSyncStatus.IN_SYNC -> 0
        MdbxSyncStatus.PENDING_UPLOAD,
        MdbxSyncStatus.CONFLICT -> (cachedCount ?: 1).coerceAtLeast(1)
        // A failed check or a changed remote is not evidence of a local edit.
        MdbxSyncStatus.REMOTE_CHANGED,
        MdbxSyncStatus.FAILED -> (cachedCount ?: 0).coerceAtLeast(0)
        MdbxSyncStatus.SYNCING -> (cachedCount ?: 0).coerceAtLeast(0)
        null -> 0
    }
}

@Composable
internal fun PasswordQuickFolderBreadcrumbBanner(
    breadcrumbs: List<PasswordQuickFolderBreadcrumb>,
    currentFilter: CategoryFilter,
    onNavigate: (CategoryFilter) -> Unit,
    mdbxSyncState: MdbxPathSyncState? = null,
    transferState: PasswordBatchTransferGlobalProgressState? = null,
    onTransferStatusClick: (() -> Unit)? = null,
    deleteState: PasswordBatchDeleteGlobalProgressState? = null,
    onDeleteStatusClick: (() -> Unit)? = null,
    bitwardenSyncState: QuickStatusBitwardenSyncState? = null,
    keePassSyncState: QuickStatusKeePassSyncState? = null,
    keePassFileActions: KeePassFileActions? = null,
    databaseLockStatus: takagi.ru.monica.ui.password.DatabaseLockStatus? = null,
    allVaultLoadingState: AllVaultLoadingState? = null,
    visible: Boolean = true,
    hiddenSpacing: Dp = 18.dp,
    pathContent: (@Composable (List<PasswordQuickFolderBreadcrumb>, Boolean) -> Unit)? = null,
) {
    val motion = localExpressiveMotionEnabled()
    val transition = keePassFileActions?.listTransition
    val read = keePassFileActions?.listRead
    val inset = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
    Box(Modifier.fillMaxWidth().then(if (motion) Modifier.animateContentSize(
        animationSpec = tween(300, easing = EaseInOutSine), alignment = Alignment.TopStart
    ) else Modifier)) {
        // Keep the list inset inside the same height animation when the path disappears.
        if (!visible) {
            Spacer(Modifier.height(hiddenSpacing))
            return@Box
        }
        // Dispose the entire path, including outgoing content, as soon as access is revoked.
        if (databaseLockStatus != null) {
            takagi.ru.monica.ui.password.DatabaseLockedStatusBar(databaseLockStatus, inset)
            return@Box
        }
        if (transition?.visible == false || read?.visible == false) return@Box
        if (transition == null && (keePassFileActions?.available == false || read?.locked == true)) return@Box
        if (keePassSyncState?.coordinatorPhase == SyncPhase.BLOCKED &&
            keePassSyncState.coordinatorErrorKind == SyncErrorKind.TARGET_LOCKED) {
            Box(inset) { QuickStatusKeePassSyncBar(keePassSyncState) }
            return@Box
        }
        val id = read?.databaseId
        val version = read?.versions?.get(id) ?: 0L
        val root = breadcrumbs.firstOrNull()?.targetFilter as? CategoryFilter.KeePassDatabase
        val currentPath = if (id != null && root?.databaseId != id) emptyList() else breadcrumbs
        val previous = transition?.previousSource
        val sameVault = previous != null && previous.databaseId == id && previous.lockVersion == version &&
            !read.locked && !read.failed && !transition.locked && !transition.failed
        val canRetain = transition == null || sameVault
        var lastPath by remember(id, version, read?.generation, canRetain) {
            mutableStateOf(emptyList<PasswordQuickFolderBreadcrumb>())
        }
        if (transition == null && id != null && !read.locked) {
            SideEffect { lastPath = currentPath }
        }
        if (transition != null && (!sameVault || lastPath.isEmpty())) {
            Box(inset) { KeePassFileStatus(keePassFileActions) }
            return@Box
        }
        if (allVaultLoadingState != null && transferState == null && deleteState == null) {
            Box(inset) { AllVaultLoadingStatus(allVaultLoadingState) }
            return@Box
        }
        var slow by remember(currentFilter, transition != null) { mutableStateOf(false) }
        if (transition != null) LaunchedEffect(currentFilter) {
            delay(180)
            slow = true
        }
        val path = if (transition != null) lastPath else currentPath
        val statusMode = when {
            transition != null -> PasswordQuickStatusMode.BREADCRUMB
            transferState?.phase == PasswordBatchTransferPhase.RUNNING -> PasswordQuickStatusMode.TRANSFER_RUNNING
            transferState?.phase == PasswordBatchTransferPhase.SUCCESS -> PasswordQuickStatusMode.TRANSFER_SUCCESS
            deleteState?.phase == PasswordBatchDeletePhase.RUNNING -> PasswordQuickStatusMode.DELETE_RUNNING
            deleteState != null -> PasswordQuickStatusMode.DELETE_SUCCESS
            keePassFileActions?.showStatus == true -> PasswordQuickStatusMode.KEEPASS_FILE
            keePassSyncState != null && path.isEmpty() -> PasswordQuickStatusMode.KEEPASS_SYNC
            bitwardenSyncState != null -> PasswordQuickStatusMode.BITWARDEN_SYNC
            else -> PasswordQuickStatusMode.BREADCRUMB
        }
        AnimatedContent(
            targetState = statusMode,
            modifier = Modifier.fillMaxWidth(),
            transitionSpec = {
                val duration = if (motion) 260 else 0
                (slideIntoContainer(SlideDirection.Up, tween(duration)) togetherWith
                    slideOutOfContainer(SlideDirection.Up, tween(duration))).using(null)
            },
            label = "password-quick-status-bar"
        ) { activeMode ->
            // Only the current mode owns actions and determines the target height.
            if (activeMode != statusMode) return@AnimatedContent
            if (activeMode == PasswordQuickStatusMode.BREADCRUMB && pathContent != null) {
                pathContent(path, slow)
                return@AnimatedContent
            }
            Box(inset) {
                when (activeMode) {
                    PasswordQuickStatusMode.TRANSFER_RUNNING, PasswordQuickStatusMode.TRANSFER_SUCCESS ->
                        transferState?.let { transfer ->
                            key(transfer.operationId, path.firstOrNull()?.key) {
                                QuickStatusTransferBar(
                                    state = transfer.toQuickStatusTransferState(sourceLabel = buildQuickStatusSourceLabel(path)),
                                    onClick = onTransferStatusClick,
                                )
                            }
                        }
                    PasswordQuickStatusMode.DELETE_RUNNING, PasswordQuickStatusMode.DELETE_SUCCESS ->
                        deleteState?.let {
                            QuickStatusDeleteBar(state = it.toQuickStatusDeleteState(), onClick = onDeleteStatusClick)
                        }
                    PasswordQuickStatusMode.KEEPASS_FILE -> keePassFileActions?.let { KeePassFileStatus(it) }
                    PasswordQuickStatusMode.KEEPASS_SYNC -> keePassSyncState?.let { QuickStatusKeePassSyncBar(it) }
                    PasswordQuickStatusMode.BITWARDEN_SYNC -> bitwardenSyncState?.let { QuickStatusBitwardenSyncBar(it) }
                    PasswordQuickStatusMode.BREADCRUMB ->
                        takagi.ru.monica.ui.password.design.PasswordLocation(path, slow, onNavigate, mdbxSyncState, keePassSyncState)
                }
            }
        }
    }
}

private enum class PasswordQuickStatusMode {
    BREADCRUMB,
    TRANSFER_RUNNING,
    TRANSFER_SUCCESS,
    DELETE_RUNNING,
    DELETE_SUCCESS,
    KEEPASS_FILE,
    KEEPASS_SYNC,
    BITWARDEN_SYNC
}

@Composable
private fun QuickStatusKeePassSyncBar(state: QuickStatusKeePassSyncState) {
    val locked = state.coordinatorPhase == SyncPhase.BLOCKED && state.coordinatorErrorKind == SyncErrorKind.TARGET_LOCKED
    val tone = when {
        locked -> FolderTone.Locked
        state.hasCoordinatorError -> FolderTone.Error
        state.isRunning -> FolderTone.Normal
        state.status == KeePassSyncStatus.CONFLICT || state.status == KeePassSyncStatus.FAILED -> FolderTone.Error
        state.status == KeePassSyncStatus.REMOTE_CHANGED || state.status == KeePassSyncStatus.PENDING_UPLOAD -> FolderTone.Notice
        else -> FolderTone.Normal
    }
    val busy = state.isRunning && !state.hasCoordinatorError
    val title = if (!locked && state.provider != null) {
        takagi.ru.monica.ui.password.design.remoteKeePassStatus(state, state.provider).label
    } else keepassQuickSyncStatusLabel(state)
    key(state.databaseId, locked) {
        FolderStatusBar(
            label = if (locked) title else title + " · " + state.databaseName.ifBlank { "KeePass" },
            icon = when (tone) {
                FolderTone.Locked -> Icons.Rounded.Lock
                FolderTone.Error -> Icons.Rounded.SyncProblem
                else -> Icons.Default.Sync
            },
            tone = tone,
            busy = busy,
        ) {
            IconButton(onClick = hapticClick(state.onSync), enabled = !busy, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Sync, stringResource(R.string.legacy_ui_sync_keepass), Modifier.size(20.dp))
            }
        }
    }
}

@Composable
internal fun keepassQuickSyncStatusLabel(state: QuickStatusKeePassSyncState): String {
    when (state.coordinatorPhase) {
        SyncPhase.RUNNING -> return stringResource(R.string.sync_status_syncing_short)
        SyncPhase.BLOCKED -> return when (state.coordinatorErrorKind) {
            SyncErrorKind.NETWORK_UNAVAILABLE -> stringResource(R.string.legacy_ui_network_unavailable)
            SyncErrorKind.WIFI_REQUIRED -> stringResource(R.string.legacy_ui_wifi_required)
            SyncErrorKind.TARGET_LOCKED -> stringResource(R.string.legacy_ui_database_locked)
            else -> stringResource(R.string.legacy_ui_sync_blocked)
        }
        SyncPhase.FAILED -> return when (state.coordinatorErrorKind) {
            SyncErrorKind.CONFLICT -> stringResource(R.string.sync_conflict)
            SyncErrorKind.NETWORK_UNAVAILABLE -> stringResource(R.string.legacy_ui_network_connection_failed)
            SyncErrorKind.AUTH_REQUIRED -> stringResource(R.string.legacy_ui_login_expired)
            SyncErrorKind.PERMISSION_DENIED -> stringResource(R.string.legacy_ui_write_permission_missing)
            else -> stringResource(R.string.sync_status_failed_short)
        }
        SyncPhase.CONFLICT -> return stringResource(R.string.sync_conflict)
        SyncPhase.CANCELED -> return stringResource(R.string.legacy_ui_sync_cancelled)
        else -> Unit
    }
    if (state.isRunning) return stringResource(R.string.sync_status_syncing_short)
    return when (state.status) {
        KeePassSyncStatus.PENDING_UPLOAD -> stringResource(R.string.legacy_ui_upload_pending)
        KeePassSyncStatus.REMOTE_CHANGED -> stringResource(R.string.legacy_ui_remote_updated)
        KeePassSyncStatus.CONFLICT -> stringResource(R.string.sync_conflict)
        KeePassSyncStatus.FAILED -> stringResource(R.string.sync_status_failed_short)
        KeePassSyncStatus.SYNCING -> stringResource(R.string.sync_status_syncing_short)
        KeePassSyncStatus.IN_SYNC -> stringResource(R.string.sync_status_synced_short)
        KeePassSyncStatus.LOCAL_ONLY -> stringResource(R.string.legacy_ui_local_database)
    }
}

@Composable
private fun QuickStatusBitwardenSyncBar(state: QuickStatusBitwardenSyncState) {
    val title = stringResource(if (state.isRunning) R.string.sync_status_syncing_short else R.string.sync_status_pending_short)
    key(state.vaultName) {
        FolderStatusBar(
            label = title + " · " + state.vaultName.ifBlank { "Bitwarden" },
            icon = Icons.Default.Sync,
            busy = state.isRunning,
        )
    }
}

private fun PasswordBatchTransferGlobalProgressState.toQuickStatusTransferState(
    sourceLabel: String
): QuickStatusTransferState = QuickStatusTransferState(
    action = action,
    sourceLabel = sourceLabel,
    targetLabel = targetLabel,
    processed = processed,
    total = total,
    phase = when (phase) {
        PasswordBatchTransferPhase.RUNNING -> QuickStatusTransferPhase.RUNNING
        PasswordBatchTransferPhase.SUCCESS -> QuickStatusTransferPhase.SUCCESS
    },
    successCount = successCount
)

private fun PasswordBatchDeleteGlobalProgressState.toQuickStatusDeleteState(): QuickStatusDeleteState =
    QuickStatusDeleteState(
        processed = processed,
        total = total,
        phase = when (phase) {
            PasswordBatchDeletePhase.RUNNING -> QuickStatusDeletePhase.RUNNING
            PasswordBatchDeletePhase.SUCCESS -> QuickStatusDeletePhase.SUCCESS
            PasswordBatchDeletePhase.FAILURE -> QuickStatusDeletePhase.FAILURE
        },
        successCount = successCount
    )

@Composable
private fun buildQuickStatusSourceLabel(
    breadcrumbs: List<PasswordQuickFolderBreadcrumb>
): String {
    val titles = breadcrumbs.map { it.title }.filter { it.isNotBlank() }
    return titles.joinToString(separator = "/").ifBlank { stringResource(R.string.legacy_ui_current_location) }
}

@Composable
internal fun mdbxBackgroundSyncing(databaseId: Long): Boolean = key(databaseId) {
    val publications = MdbxExternalPublishWorker.publications
    val running by remember(databaseId) {
        val target = SyncTarget.MdbxVault(databaseId)
        combine(SyncTaskRunner.statuses, publications) { statuses, writes ->
            databaseId in writes || statuses.values.any { it.target == target && it.phase == SyncPhase.RUNNING }
        }.distinctUntilChanged()
    }.collectAsState(initial = databaseId in publications.value)
    running
}

@Composable
internal fun MdbxPathSyncActions(state: MdbxPathSyncState, modifier: Modifier = Modifier) {
    key(state.databaseId) {
        val backgroundSyncing = mdbxBackgroundSyncing(state.databaseId)
        CompositionLocalProvider(LocalExpansionAnimationsEnabled provides localExpressiveMotionEnabled()) {
            MdbxSyncCapsule(state, busy = state.isSyncing || backgroundSyncing, modifier = modifier)
        }
    }
}

@Composable
internal fun Modifier.folderRowActions(onClick: (() -> Unit)?, onLongClick: (() -> Unit)?): Modifier {
    val canInteract = takagi.ru.monica.ui.password.LocalKeePassListInteraction.current
    val haptic = rememberHapticFeedback()
    fun perform(action: (() -> Unit)?) {
        if (action == null || !canInteract()) return
        haptic.performLightClick()
        action()
    }
    return combinedClickable(
        hapticFeedbackEnabled = false,
        onClick = { perform(onClick) },
        onLongClick = onLongClick?.let { action -> { perform(action) } },
    )
}

@Composable
internal fun PasswordQuickFolderShortcutsSection(
    shortcuts: List<PasswordQuickFolderShortcut>,
    currentFilter: CategoryFilter,
    useM3CardStyle: Boolean,
    groupEditor: GroupEditor,
    onNavigate: (CategoryFilter) -> Unit
) {
    @Composable
    fun Modifier.folderActions(shortcut: PasswordQuickFolderShortcut): Modifier {
        val target = shortcut.targetFilter
        return folderRowActions(
            onClick = if (target != currentFilter) ({ onNavigate(target) }) else null,
            onLongClick = if (shortcut.isBack) null else groupEditor(target),
        )
    }
    if (useM3CardStyle) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            shortcuts.forEach { shortcut ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .folderActions(shortcut),
                    colors = CardDefaults.cardColors(
                        containerColor = if (shortcut.isBack) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f)
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val tint = if (shortcut.isBack) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        CompositionLocalProvider(LocalContentColor provides tint) {
                            shortcut.FolderGlyph(Modifier.size(24.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = shortcut.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (shortcut.subtitle.isNotBlank()) {
                                Text(
                                    text = shortcut.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!shortcut.isBack) {
                                Text(
                                    text = stringResource(
                                        R.string.password_list_quick_folder_count,
                                        shortcut.passwordCount ?: 0
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Icon(
                            imageVector = if (shortcut.isBack) {
                                Icons.AutoMirrored.Filled.KeyboardArrowLeft
                            } else {
                                Icons.AutoMirrored.Filled.KeyboardArrowRight
                            },
                            contentDescription = null,
                            tint = if (shortcut.isBack) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(top = 2.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            shortcuts.forEach { shortcut ->
                Card(
                    modifier = Modifier
                        .size(width = 182.dp, height = 74.dp)
                        .folderActions(shortcut),
                    colors = CardDefaults.cardColors(
                        containerColor = if (shortcut.isBack) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f)
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val tint = if (shortcut.isBack) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        CompositionLocalProvider(LocalContentColor provides tint) {
                            shortcut.FolderGlyph(Modifier.size(22.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.Center
                        ) {
                            if (!shortcut.isBack) {
                                Text(
                                    text = stringResource(
                                        R.string.password_list_quick_folder_count,
                                        shortcut.passwordCount ?: 0
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = shortcut.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (shortcut.subtitle.isNotBlank()) {
                                Text(
                                    text = shortcut.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
