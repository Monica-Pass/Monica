package takagi.ru.monica.ui.password.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.ui.haptic.rememberHapticFeedback
import takagi.ru.monica.R
import kotlinx.coroutines.delay
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.stateDescription
import takagi.ru.monica.ui.*
import takagi.ru.monica.ui.components.FolderMark
import takagi.ru.monica.ui.components.localExpressiveMotionEnabled
import takagi.ru.monica.viewmodel.CategoryFilter
import takagi.ru.monica.viewmodel.LocalKeePassViewModel
import takagi.ru.monica.data.*
import takagi.ru.monica.sync.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged

internal fun SyncTaskStatus.isCurrentForKeePass(databaseId: Long, lastSuccessAt: Long?): Boolean {
    if ((target as? SyncTarget.KeePassDatabase)?.databaseId != databaseId) return false
    // Manual conflict resolution can commit a newer success outside the coordinator.
    val finishedAt = lastFinishedAtMillis ?: return true
    return lastSuccessAt == null || finishedAt >= lastSuccessAt
}

@Composable
internal fun rememberGroupSync(database: LocalKeePassDatabase?, model: LocalKeePassViewModel): QuickStatusKeePassSyncState? {
    if (database == null || !database.isRemoteSource()) return null
    return key(database.id) {
        val state by remember(database.id, model) { model.getRemoteSyncState(database.id) }.collectAsState(initial = null)
        val task by remember { SyncTaskRunner.observe(SyncKey(KEEPASS_REMOTE_SYNC_DEDUPE_KEY)) }.collectAsState(initial = null)
        val current = task?.takeIf { it.isCurrentForKeePass(database.id, state?.lastSuccessAt ?: database.lastSyncedAt) }
        QuickStatusKeePassSyncState(database.id, database.name, database.lastSyncStatus, state?.syncPhase,
            current?.phase, current?.lastError?.kind, current?.lastError?.redactedMessage,
            provider = syncProvider(database.sourceType), progress = current?.vaultProgress) {
            model.syncRemoteDatabase(database.id)
        }
    }
}

internal data class PathSync(
    val icon: ImageVector, val label: String, val action: String, val busy: Boolean,
    val error: Boolean, val attention: Boolean, val tag: String, val sync: () -> Unit,
    val provider: Int? = null, val format: Int = R.string.vault_format_mdbx,
    val progress: Float? = null, val detail: String? = null, val previous: String? = null,
)

@Composable
private fun pathSync(mdbx: MdbxPathSyncState?, keepass: QuickStatusKeePassSyncState?): PathSync? {
    if (keepass != null) {
        if (keepass.provider != null) return remoteKeePassStatus(keepass, keepass.provider)
        val busy = keepass.isRunning && !keepass.hasCoordinatorError
        val error = keepass.hasCoordinatorError || !busy && keepass.status in setOf(KeePassSyncStatus.CONFLICT, KeePassSyncStatus.FAILED)
        val pending = !busy && !error && keepass.status in setOf(KeePassSyncStatus.REMOTE_CHANGED, KeePassSyncStatus.PENDING_UPLOAD)
        return PathSync(when {
            error -> Icons.Rounded.Refresh
            pending && keepass.status == KeePassSyncStatus.PENDING_UPLOAD -> Icons.Rounded.CloudUpload
            else -> Icons.Rounded.Sync
        }, keepassQuickSyncStatusLabel(keepass), stringResource(R.string.legacy_ui_sync_keepass),
            busy, error, pending, "keepass-sync-emblem", keepass.onSync)
    }
    if (mdbx == null) return null
    if (mdbx.provider != null) return remoteMdbxStatus(mdbx, mdbx.provider)
    val running by remember(mdbx.databaseId) {
        val target = SyncTarget.MdbxVault(mdbx.databaseId)
        SyncTaskRunner.statuses.map { tasks ->
            tasks.values.any { it.target == target && it.phase == SyncPhase.RUNNING }
        }.distinctUntilChanged()
    }.collectAsState(initial = false)
    val busy = mdbx.isSyncing || running
    val conflict = mdbx.lastSyncStatus == MdbxSyncStatus.CONFLICT.name
    val error = !busy && (conflict || mdbx.lastSyncStatus == MdbxSyncStatus.FAILED.name)
    val remote = mdbx.lastSyncStatus == MdbxSyncStatus.REMOTE_CHANGED.name
    val label = when {
        busy -> stringResource(R.string.keepass_remote_sync_status_syncing)
        conflict -> stringResource(R.string.keepass_remote_sync_status_conflict)
        error -> stringResource(R.string.keepass_remote_sync_status_failed)
        remote -> stringResource(R.string.keepass_remote_sync_status_remote_changed)
        mdbx.pendingCount > 0 -> stringResource(R.string.legacy_ui_unsynced_count, mdbx.pendingCount)
        else -> ""
    }
    return PathSync(if (error) Icons.Rounded.Refresh else Icons.Rounded.Sync, label,
        stringResource(R.string.legacy_ui_sync_mdbx), busy, error, !busy && !error && label.isNotEmpty(),
        "mdbx-sync-emblem", mdbx.onSync)
}

@Composable
internal fun PasswordLocation(
    path: List<PasswordQuickFolderBreadcrumb>, slow: Boolean, onNavigate: (CategoryFilter) -> Unit,
    mdbx: MdbxPathSyncState?, keepass: QuickStatusKeePassSyncState?,
    section: String? = null, sectionIndex: Int = 0, dateSort: Boolean = false,
) {
    val motion = localExpressiveMotionEnabled()
    key(path.firstOrNull()?.key, mdbx?.databaseId, keepass?.databaseId) {
        CompositionLocalProvider(LocalExpansionAnimationsEnabled provides motion) {
            LocationRow(path, slow, onNavigate, pathSync(mdbx, keepass), section, sectionIndex, dateSort)
        }
    }
}

@Composable
private fun LocationRow(
    groups: List<PasswordQuickFolderBreadcrumb>, slow: Boolean, onNavigate: (CategoryFilter) -> Unit,
    status: PathSync?, section: String?, sectionIndex: Int, dateSort: Boolean,
) {
    val motion = LocalExpansionAnimationsEnabled.current
    val haptic = rememberHapticFeedback()
    val labels = groups.map { it.title }
    val widths = if (groups.isEmpty()) PathWidths(0.dp, 0.dp) else measurePasswordPath(labels)
    val hasSync = status != null
    val label = status?.label.orEmpty()
    val remote = status?.provider != null
    val style = MaterialTheme.typography.labelMedium
    val labelStyle = if (remote) style.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) else style
    val labelPixels = rememberTextMeasurer().measure(label, labelStyle, maxLines = 1).size.width
    val labelWidth = with(LocalDensity.current) { labelPixels.toDp() }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Decide both destinations before the animation starts. Intermediate widths must not
        // toggle the breadcrumb layout again while the sync label is sliding in or out.
        val available = maxWidth - (if (section == null) 0.dp else 40.dp) - (if (slow) 36.dp else 0.dp) - (if (hasSync) 8.dp else 0.dp)
        val preferredWidth = if (remote) maxOf(labelWidth + 78.dp, if (status?.busy == true) 126.dp else 0.dp)
            else labelWidth + 58.dp
        val expandedWidth = minOf(preferredWidth, maxOf(48.dp, available - 80.dp))
        // Leave enough space for the current name and a collapsed parent link.
        val reserve = if (groups.size <= 1) maxOf(84.dp, widths.current - 24.dp)
            else maxOf(142.dp, widths.current + 48.dp)
        val compact = if (remote && groups.size <= 2) reserve + preferredWidth > available
            else widths.total + preferredWidth > available
        var revealed by remember(labels, label, compact) { mutableStateOf(false) }
        var menuOpen by remember { mutableStateOf(false) }
        val interactions = remember { MutableInteractionSource() }
        val pressed by interactions.collectIsPressedAsState()
        LaunchedEffect(revealed, pressed, menuOpen) {
            if (revealed && !pressed && !menuOpen) {
                delay(3000)
                revealed = false
            }
        }
        val showLabel = label.isNotEmpty() && (!compact || revealed)
        val syncWidth = when {
            !hasSync -> 0.dp
            showLabel -> expandedWidth
            else -> 48.dp
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (section != null) {
                if (dateSort) Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.DateRange, section, Modifier.padding(6.dp))
                } else SectionLetterBadge(section.ifBlank { "#" }, sectionIndex, motion)
            }
            if (groups.isNotEmpty()) PasswordPath(groups, widths, available - syncWidth, { target ->
                if (target in groups && !target.isCurrent) {
                    haptic.performLightClick()
                    onNavigate(target.targetFilter)
                }
            }, { menuOpen = it }, Modifier.weight(1f).testTag("quick-folder-path"))
            else Spacer(Modifier.weight(1f))
            if (slow) {
                val loading = stringResource(R.string.kp_list_loading)
                Box(Modifier.semantics { contentDescription = loading }) {
                    FolderMark(Icons.Rounded.HourglassEmpty, busy = true, attention = false, motion = motion)
                }
            }
            if (status?.provider != null) {
                CloudSyncAction(status, syncWidth, compact, motion)
            } else if (status != null) {
                PasswordSync(status, label, expandedWidth, showLabel, interactions,
                    onReveal = hapticClick { revealed = true }, sync = hapticClick(status.sync))
            }
        }
    }
}

@Composable
private fun PasswordSync(
    status: PathSync, label: String, expandedWidth: Dp, showLabel: Boolean,
    interactions: MutableInteractionSource, onReveal: () -> Unit, sync: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val tint = when {
        status.error -> colors.errorContainer
        status.attention -> colors.tertiaryContainer
        else -> colors.secondaryContainer
    }
    val action = status.action
    if (label.isEmpty()) {
        FilledTonalIconButton(onClick = sync, modifier = Modifier.semantics { contentDescription = action }) {
            Icon(Icons.Rounded.Sync, null, Modifier.size(20.dp).testTag(status.tag))
        }
        return
    }
    val motion = LocalExpansionAnimationsEnabled.current
    val style = MaterialTheme.typography.labelMedium
    val shape = RoundedCornerShape(50)
    Surface(shape = shape, color = tint, modifier = Modifier
        .widthIn(max = expandedWidth)
        .minimumInteractiveComponentSize()
        .padding(horizontal = 4.dp)
        .semantics(mergeDescendants = true) {
            contentDescription = action
            stateDescription = label
            liveRegion = LiveRegionMode.Polite
        }) {
        Row(Modifier.combinedClickable(
            interactionSource = interactions, indication = ripple(), role = Role.Button,
            enabled = !status.busy, onClickLabel = action, onClick = sync,
            onLongClickLabel = if (!showLabel) stringResource(R.string.expand) else null,
            hapticFeedbackEnabled = false, onLongClick = onReveal,
        ).heightIn(min = 40.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            AnimatedVisibility(visible = showLabel, modifier = Modifier.weight(1f, fill = false),
                enter = if (motion) expandHorizontally(expandFrom = Alignment.End, animationSpec = tween(PathMotionMillis)) + fadeIn(tween(180, 100)) else EnterTransition.None,
                exit = if (motion) shrinkHorizontally(shrinkTowards = Alignment.End, animationSpec = tween(PathMotionMillis)) + fadeOut(tween(140)) else ExitTransition.None) {
                Text(label, Modifier.padding(start = 6.dp, end = 4.dp).clearAndSetSemantics {},
                    style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.testTag(status.tag)) {
                if (status.busy) {
                    FolderMark(status.icon, busy = true, attention = false, motion = motion)
                } else {
                    Icon(status.icon, null, Modifier.size(28.dp).padding(3.dp))
                }
            }
        }
    }
}
