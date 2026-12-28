package takagi.ru.monica.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.rounded.HourglassEmpty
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import takagi.ru.monica.R
import takagi.ru.monica.data.KeePassSyncPhase
import takagi.ru.monica.data.KeePassSyncStatus
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.MdbxSyncStatus
import takagi.ru.monica.viewmodel.MdbxViewModel
import takagi.ru.monica.workers.MdbxExternalPublishWorker
import takagi.ru.monica.sync.SyncErrorKind
import takagi.ru.monica.sync.SyncPhase
import takagi.ru.monica.sync.SyncTarget
import takagi.ru.monica.sync.SyncTaskRunner
import takagi.ru.monica.ui.components.FolderMark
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
    val lastSyncStatus: String? = null,
    val recheckPending: (suspend () -> MdbxPathSyncState?)? = null,
    val onSync: () -> Unit
)

internal fun LocalMdbxDatabase.mdbxPathSyncState(viewModel: MdbxViewModel, cachedCount: Int?): MdbxPathSyncState {
    val databaseId = id
    val pending = mdbxPathShouldFlushPendingUpload()
    return MdbxPathSyncState(
        databaseId = databaseId,
        lastSyncStatus = lastSyncStatus,
        pendingCount = mdbxPathPendingSyncCount(cachedCount),
        recheckPending = if (pending && MdbxExternalPublishWorker.eligible(this)) {
            {
                viewModel.findRegisteredDatabase(databaseId)
                    ?.takeIf { MdbxExternalPublishWorker.eligible(it) && !it.mdbxPathShouldFlushPendingUpload() }
                    ?.mdbxPathSyncState(viewModel, cachedCount)
            }
        } else null,
        onSync = {
            if (pending) viewModel.flushPendingVaultUpload(databaseId) else viewModel.syncVault(databaseId)
        }
    )
}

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
    val hasLocalChanges: Boolean = false,
    val onSync: () -> Unit
) {
    val showBesidePath: Boolean
        get() = !hasCoordinatorError && coordinatorPhase != SyncPhase.CANCELED &&
            status != KeePassSyncStatus.FAILED && status != KeePassSyncStatus.CONFLICT &&
            status != KeePassSyncStatus.REMOTE_CHANGED && (isRunning || status == KeePassSyncStatus.PENDING_UPLOAD)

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
    pathContent: (@Composable (List<PasswordQuickFolderBreadcrumb>, Boolean) -> Unit)? = null,
) {
    val motion = localExpressiveMotionEnabled()
    val transition = keePassFileActions?.listTransition
    val read = keePassFileActions?.listRead
    val inset = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
    Box(Modifier.fillMaxWidth().then(if (motion) Modifier.animateContentSize(
        animationSpec = tween(300, easing = EaseInOutSine), alignment = Alignment.TopStart
    ) else Modifier)) {
        if (!visible) return@Box
        // Dispose the entire path, including outgoing content, as soon as access is revoked.
        if (databaseLockStatus != null) {
            takagi.ru.monica.ui.password.DatabaseLockedStatusBar(databaseLockStatus, inset)
            return@Box
        }
        if (transition?.visible == false || read?.visible == false) return@Box
        if (transition == null && (keePassFileActions?.available == false || read?.locked == true)) return@Box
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
            keePassSyncState != null && !keePassSyncState.showBesidePath -> PasswordQuickStatusMode.KEEPASS_SYNC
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
                    PasswordQuickStatusMode.BREADCRUMB -> Row(
                        modifier = Modifier.fillMaxWidth().syncRowHeight(mdbxSyncState),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PasswordQuickFolderBreadcrumbPath(
                            path, currentFilter, onNavigate,
                            Modifier.weight(1f).syncPathHeight(mdbxSyncState), slow = slow,
                        )
                        mdbxSyncState?.let { MdbxPathSyncActions(it, Modifier.fillMaxHeight()) }
                        keePassSyncState?.takeIf { it.showBesidePath }?.let { KeePassPathSyncAction(it) }
                    }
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
    val title = keepassQuickSyncStatusLabel(state)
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
            IconButton(onClick = state.onSync, enabled = !busy, modifier = Modifier.size(36.dp)) {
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

// Only paired rows need intrinsic measurement. Wrapped sync labels can set the row height.
internal fun Modifier.syncRowHeight(sync: MdbxPathSyncState?): Modifier =
    if (sync == null) this else height(IntrinsicSize.Min)

internal fun Modifier.syncPathHeight(sync: MdbxPathSyncState?): Modifier =
    if (sync == null) this else fillMaxHeight()

@Composable
internal fun PasswordQuickFolderBreadcrumbPath(
    breadcrumbs: List<PasswordQuickFolderBreadcrumb>,
    currentFilter: CategoryFilter,
    onNavigate: (CategoryFilter) -> Unit,
    modifier: Modifier = Modifier,
    horizontalContentPadding: Dp = 6.dp,
    slow: Boolean = false,
) {
    val motion = localExpressiveMotionEnabled()
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier.testTag("quick-folder-path").clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceVariant.copy(alpha = 0.35f))
            .heightIn(min = 42.dp).padding(horizontal = horizontalContentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        key(breadcrumbs.firstOrNull()?.key) {
            val depth = breadcrumbs.size
            val edge = remember { Animatable(depth.toFloat()) }
            var previous by remember { mutableStateOf(breadcrumbs) }
            // Keep only a retracting suffix. A different branch never inherits the old trail.
            val retract = motion && depth > 0 && previous.size > depth &&
                breadcrumbs.indices.all { previous[it].key == breadcrumbs[it].key }
            val trail = if (retract) breadcrumbs + previous.drop(depth) else breadcrumbs
            LaunchedEffect(breadcrumbs, motion) {
                if (!retract) previous = breadcrumbs
                if (motion) edge.animateTo(depth.toFloat(), spring(1f, 380f)) else edge.snapTo(depth.toFloat())
                previous = breadcrumbs
            }
            val scroll = rememberScrollState()
            LaunchedEffect(breadcrumbs) { scroll.scrollTo(0) }
            Layout(
                modifier = Modifier.weight(1f).horizontalScroll(scroll, reverseScrolling = true)
                    .wrapContentWidth(Alignment.Start).clipToBounds().padding(vertical = 5.dp),
                content = {
                    trail.forEachIndexed { index, crumb ->
                        val active = index < depth && crumb.isCurrent
                        val tint by animateColorAsState(
                            if (active) colors.primaryContainer else colors.secondaryContainer.copy(alpha = .68f),
                            if (motion) tween(200) else snap(), label = "active folder"
                        )
                        Row(
                            if (index >= depth) Modifier.clearAndSetSemantics {} else Modifier,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (index > 0) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp))
                            val navigate = when {
                                index >= depth -> Modifier
                                slow && crumb.isCurrent && currentFilter != crumb.targetFilter ->
                                    Modifier.clickable { onNavigate(crumb.targetFilter) }
                                else -> Modifier.clickable(enabled = !crumb.isCurrent) {
                                    if (currentFilter != crumb.targetFilter) onNavigate(crumb.targetFilter)
                                }
                            }
                            Text(
                                text = crumb.title,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(tint)
                                    .then(navigate).padding(horizontal = 10.dp, vertical = 5.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) colors.onPrimaryContainer else colors.onSecondaryContainer,
                            )
                        }
                    }
                },
            ) { children, constraints ->
                val items = children.map { it.measure(constraints.copy(minWidth = 0)) }
                val position = if (motion) edge.value else depth.toFloat()
                val width = items.mapIndexed { i, item -> item.width * (position - i).coerceIn(0f, 1f) }.sum().roundToInt()
                val height = items.maxOfOrNull { it.height } ?: 0
                layout(width, height) {
                    var x = 0
                    for (item in items) {
                        if (x >= width) break
                        item.placeRelative(x, (height - item.height) / 2)
                        x += item.width
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = slow,
            enter = if (motion) expandHorizontally() else androidx.compose.animation.EnterTransition.None,
            exit = if (motion) shrinkHorizontally() else androidx.compose.animation.ExitTransition.None,
        ) {
            val loading = stringResource(R.string.kp_list_loading)
            Box(Modifier.semantics { contentDescription = loading }) {
                FolderMark(Icons.Rounded.HourglassEmpty, true, false, motion)
            }
        }
    }
}

@Composable
internal fun MdbxPathSyncActions(state: MdbxPathSyncState, modifier: Modifier = Modifier) {
    key(state.databaseId) {
        val coordinatorRunning by remember(state.databaseId) {
            val target = SyncTarget.MdbxVault(state.databaseId)
            SyncTaskRunner.statuses.map { statuses ->
                statuses.values.any { it.target == target && it.phase == SyncPhase.RUNNING }
            }.distinctUntilChanged()
        }.collectAsState(initial = false)
        val publishing by remember(state.databaseId) {
            MdbxExternalPublishWorker.observePublishing(state.databaseId).distinctUntilChanged()
        }.collectAsState(initial = MdbxExternalPublishWorker.isPublishing(state.databaseId))
        // Periodic inventory checks also run for clean vaults. Show only outstanding writes.
        val writing = publishing && (state.lastSyncStatus == MdbxSyncStatus.PENDING_UPLOAD.name ||
            state.lastSyncStatus == MdbxSyncStatus.FAILED.name)
        val busy = coordinatorRunning || writing
        // The queue can finish before the list receives Room's new row, even before its first frame.
        // Only offer manual retry after checking the persisted status of an idle local write.
        val recheck = state.recheckPending
        val verified = if (!busy && recheck != null) {
            var result by remember(recheck) { mutableStateOf<MdbxPathSyncState?>(null) }
            LaunchedEffect(recheck) {
                result = try {
                    recheck() ?: state
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    state
                }
            }
            result
        } else state
        CompositionLocalProvider(LocalExpansionAnimationsEnabled provides localExpressiveMotionEnabled()) {
            MdbxSyncCapsule(verified ?: state, busy = busy || verified == null, modifier = modifier, verifying = verified == null)
        }
    }
}

@Composable
internal fun PasswordQuickFolderShortcutsSection(
    shortcuts: List<PasswordQuickFolderShortcut>,
    currentFilter: CategoryFilter,
    useM3CardStyle: Boolean,
    onNavigate: (CategoryFilter) -> Unit
) {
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
                        .clickable {
                            if (currentFilter != shortcut.targetFilter) {
                                onNavigate(shortcut.targetFilter)
                            }
                        },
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
                        Icon(
                            imageVector = if (shortcut.isBack) {
                                Icons.AutoMirrored.Filled.KeyboardArrowLeft
                            } else {
                                Icons.Default.Folder
                            },
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            tint = if (shortcut.isBack) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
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
                        .clickable {
                            if (currentFilter != shortcut.targetFilter) {
                                onNavigate(shortcut.targetFilter)
                            }
                        },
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
                        Icon(
                            imageVector = if (shortcut.isBack) {
                                Icons.AutoMirrored.Filled.KeyboardArrowLeft
                            } else {
                                Icons.Default.Folder
                            },
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = if (shortcut.isBack) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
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
