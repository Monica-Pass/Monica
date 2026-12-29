@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package takagi.ru.monica.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SyncProblem
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import java.text.NumberFormat
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.ui.BitwardenVaultMotion
import takagi.ru.monica.bitwarden.ui.rememberBitwardenVaultMotion
import takagi.ru.monica.bitwarden.ui.vaultLerpFloat
import takagi.ru.monica.bitwarden.ui.vaultSmoothstep
import takagi.ru.monica.data.MdbxSyncStatus
import takagi.ru.monica.ui.accountsync.ApprovalMorphingPolygonShape
import takagi.ru.monica.ui.accountsync.LocalApprovalMotion
import takagi.ru.monica.ui.components.localExpressiveMotionEnabled

private val syncEmblemMorph by lazy { Morph(MaterialShapes.Circle, MaterialShapes.Cookie7Sided) }

private val MdbxSyncStatus.isError: Boolean
    get() = this == MdbxSyncStatus.FAILED || this == MdbxSyncStatus.CONFLICT

private val MaxStatusWidth = 104.dp

@Composable
internal fun MdbxSyncCapsule(state: MdbxPathSyncState, busy: Boolean, modifier: Modifier, verifying: Boolean = false) {
    val status = when {
        busy -> MdbxSyncStatus.SYNCING
        state.lastSyncStatus == MdbxSyncStatus.CONFLICT.name -> MdbxSyncStatus.CONFLICT
        state.lastSyncStatus == MdbxSyncStatus.FAILED.name -> MdbxSyncStatus.FAILED
        state.lastSyncStatus == MdbxSyncStatus.REMOTE_CHANGED.name -> MdbxSyncStatus.REMOTE_CHANGED
        state.pendingCount > 0 -> MdbxSyncStatus.PENDING_UPLOAD
        else -> MdbxSyncStatus.IN_SYNC
    }
    val label = when (status) {
        MdbxSyncStatus.PENDING_UPLOAD -> stringResource(R.string.legacy_ui_unsynced_count, state.pendingCount)
        MdbxSyncStatus.SYNCING -> stringResource(R.string.keepass_remote_sync_status_syncing)
        MdbxSyncStatus.CONFLICT -> stringResource(R.string.keepass_remote_sync_status_conflict)
        MdbxSyncStatus.FAILED -> stringResource(R.string.keepass_remote_sync_status_failed)
        MdbxSyncStatus.REMOTE_CHANGED -> stringResource(R.string.keepass_remote_sync_status_remote_changed)
        MdbxSyncStatus.LOCAL_ONLY, MdbxSyncStatus.IN_SYNC -> ""
    }
    VaultSyncCapsule(
        modifier, status, label, stringResource(R.string.legacy_ui_sync_mdbx),
        savedLocally = busy && !verifying && state.lastSyncStatus == MdbxSyncStatus.PENDING_UPLOAD.name,
        pendingCount = state.pendingCount.takeIf { status == MdbxSyncStatus.PENDING_UPLOAD },
        onSync = state.onSync,
    )
}

@Composable
internal fun KeePassPathSyncAction(state: QuickStatusKeePassSyncState) {
    androidx.compose.runtime.key(state.databaseId) {
        VaultSyncCapsule(
            Modifier, if (state.isRunning) MdbxSyncStatus.SYNCING else MdbxSyncStatus.PENDING_UPLOAD,
            keepassQuickSyncStatusLabel(state), stringResource(R.string.legacy_ui_sync_keepass),
            savedLocally = state.isRunning && state.hasLocalChanges,
            onSync = state.onSync,
        )
    }
}

@Composable
private fun VaultSyncCapsule(
    modifier: Modifier, status: MdbxSyncStatus, label: String, actionLabel: String,
    savedLocally: Boolean, pendingCount: Int? = null, onSync: () -> Unit,
) {
    val busy = status == MdbxSyncStatus.SYNCING
    val motion = localExpressiveMotionEnabled()
    val colors = MaterialTheme.colorScheme
    val scheme = LocalApprovalMotion.current
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val press = animateFloatAsState(
        if (pressed && motion) 1f else 0f,
        if (motion) scheme.fastSpatialSpec() else snap(),
        label = "sync press",
    )
    // Leave the progress emblem in place without occupying the path for the whole upload.
    var compact by remember(busy, savedLocally, motion) { mutableStateOf(false) }
    if (busy && motion) LaunchedEffect(savedLocally) {
        delay(1600)
        compact = true
    }
    val expanded = status != MdbxSyncStatus.IN_SYNC && !compact
    val reveal = rememberBitwardenVaultMotion(expanded)
    val syncing = rememberBitwardenVaultMotion(busy)
    val textStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
    val displayLabel = when {
        savedLocally -> stringResource(R.string.vault_saved_locally)
        pendingCount != null -> compactCount(label, textStyle, pendingCount)
        else -> label
    }
    // Preserve the full measured label on the way back to the icon, including a reversal.
    var lastLabel by remember { mutableStateOf(displayLabel) }
    if (expanded && lastLabel != displayLabel) SideEffect { lastLabel = displayLabel }
    val colorSpec = if (motion) scheme.fastEffectsSpec<Color>() else snap()
    val surface by animateColorAsState(when {
        status.isError -> colors.errorContainer
        status == MdbxSyncStatus.REMOTE_CHANGED -> colors.tertiaryContainer
        else -> colors.primaryContainer
    }, colorSpec, label = "sync surface")
    val ink by animateColorAsState(when {
        status.isError -> colors.onErrorContainer
        status == MdbxSyncStatus.REMOTE_CHANGED -> colors.onTertiaryContainer
        else -> colors.onPrimaryContainer
    }, colorSpec, label = "sync label")
    Row(
        modifier = modifier
            .graphicsLayer {
                val open = reveal.spatialProgress()
                val radius = vaultLerpFloat(16f, if (status.isError) 11f else 16f, open)
                shape = RoundedCornerShape((radius - 4f * press.value).dp)
                clip = true
            }
            .background(surface)
            .semantics(mergeDescendants = true) {
                contentDescription = actionLabel
                stateDescription = label
                if (savedLocally) text = AnnotatedString(displayLabel)
                liveRegion = LiveRegionMode.Polite
            }
            .clickable(
                enabled = !busy,
                interactionSource = interactions,
                indication = ripple(color = ink),
                role = Role.Button,
                onClick = onSync,
            )
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (reveal.retainsBody) {
            SyncLabel(if (expanded) displayLabel else lastLabel, textStyle, ink, reveal, syncing, busy)
        }
        SyncEmblem(status, motion, reveal, syncing) { press.value }
    }
}

@Composable
private fun compactCount(label: String, style: TextStyle, count: Int): String {
    val measurer = rememberTextMeasurer()
    val limit = with(LocalDensity.current) { MaxStatusWidth.roundToPx() }
    val locale = LocalConfiguration.current.locales[0]
    return remember(label, count, style, limit, locale, measurer) {
        if (measurer.measure(label, style, softWrap = false).size.width > limit) {
            NumberFormat.getIntegerInstance(locale).format(count)
        } else label
    }
}

// Horizontal counterpart of BitwardenExpandableSection. Leave the trailing icon in place,
// measure the label at its final width, and move the leading edge with the vault spring.
@Composable
private fun SyncLabel(
    label: String,
    style: TextStyle,
    ink: Color,
    reveal: BitwardenVaultMotion,
    syncing: BitwardenVaultMotion,
    busy: Boolean,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // A pending status can change to "syncing" while the pill is already open.
    var previous by remember { mutableStateOf(label) }
    val swapping = busy && label != previous
    if (!busy && previous != label) SideEffect { previous = label }
    Layout(
        modifier = Modifier.clipToBounds().clearAndSetSemantics {},
        content = {
            val textModifier = Modifier.padding(start = 9.dp, end = 6.dp).widthIn(max = MaxStatusWidth)
            if (swapping) Text(previous, textModifier, color = ink, style = style)
            Text(label, textModifier, color = ink, style = style)
        },
    ) { children, constraints ->
        // The row queries height at the animated width. Wrap only at MaxStatusWidth,
        // even on the first frame when the visible part of the label is still zero.
        val labelConstraints = constraints.copy(maxWidth = Constraints.Infinity)
        val current = children.last().measure(labelConstraints)
        val old = if (children.size > 1) children.first().measure(labelConstraints) else null
        val fraction = if (old != null) syncing.spatialProgress() else 1f
        val open = reveal.spatialProgress()
        val naturalWidth = vaultLerpFloat((old ?: current).width.toFloat(), current.width.toFloat(), fraction)
        val width = constraints.constrainWidth((naturalWidth * open).roundToInt())
        val height = current.height // Only the surrounding status bar animates height.
        layout(width, height) {
            val lift = (height * (1f - fraction)).roundToInt()
            if (old != null && fraction < 1f) old.placeRelative(0, lift - maxOf(old.height, height))
            current.placeRelativeWithLayer(0, (height - current.height) / 2 + lift) {
                val scale = vaultLerpFloat(.94f, 1f, open)
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(if (rtl) 0f else 1f, .5f)
                translationX = (if (rtl) -1f else 1f) * 8.dp.toPx() * (1f - open)
            }
        }
    }
}

@Composable
private fun SyncEmblem(
    status: MdbxSyncStatus,
    motion: Boolean,
    reveal: BitwardenVaultMotion,
    syncing: BitwardenVaultMotion,
    pressed: () -> Float,
) {
    val colors = MaterialTheme.colorScheme
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val scheme = LocalApprovalMotion.current
    val spec = if (motion) scheme.fastEffectsSpec<Color>() else snap()
    val container by animateColorAsState(when {
        status.isError -> colors.error
        status == MdbxSyncStatus.REMOTE_CHANGED -> colors.tertiary
        else -> colors.primary
    }, spec, label = "sync emblem")
    val ink by animateColorAsState(when {
        status.isError -> colors.onError
        status == MdbxSyncStatus.REMOTE_CHANGED -> colors.onTertiary
        else -> colors.onPrimary
    }, spec, label = "sync glyph")
    Box(
        modifier = Modifier.size(28.dp).testTag("mdbx-sync-emblem").graphicsLayer {
            val spin = reveal.expressiveProgress()
            val scale = vaultLerpFloat(.92f, 1f, reveal.spatialProgress())
            scaleX = scale
            scaleY = scale
            rotationZ = 16f * spin * direction
            shape = ApprovalMorphingPolygonShape(syncEmblemMorph, (spin - pressed() * .65f).coerceIn(0f, 1f))
            clip = true
        }.background(container),
        contentAlignment = Alignment.Center,
    ) {
        val icon = when (status) {
            MdbxSyncStatus.FAILED -> Icons.Rounded.Refresh
            MdbxSyncStatus.REMOTE_CHANGED -> Icons.Rounded.CloudDownload
            MdbxSyncStatus.CONFLICT -> Icons.Rounded.SyncProblem
            else -> Icons.Rounded.Sync
        }
        Icon(icon, null, Modifier.size(17.dp).graphicsLayer {
            val scale = if (motion) 1f - vaultSmoothstep(0f, .5f, syncing.spatialProgress()) else 1f
            scaleX = scale
            scaleY = scale
            rotationZ = (344f * reveal.expressiveProgress() + if (motion) 90f * syncing.expressiveProgress() else 0f) * direction
        }, tint = ink)
        if (motion && syncing.retainsBody) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                modifier = Modifier.size(21.dp).clearAndSetSemantics {}.graphicsLayer {
                    val scale = vaultSmoothstep(.5f, 1f, syncing.spatialProgress())
                    scaleX = scale
                    scaleY = scale
                },
                color = ink,
            )
        }
    }
}
