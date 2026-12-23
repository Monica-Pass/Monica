package takagi.ru.monica.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import takagi.ru.monica.R

enum class QuickStatusTransferPhase {
    RUNNING,
    SUCCESS
}

data class QuickStatusTransferState(
    val action: UnifiedMoveAction,
    val sourceLabel: String,
    val targetLabel: String,
    val processed: Int,
    val total: Int,
    val phase: QuickStatusTransferPhase = QuickStatusTransferPhase.RUNNING,
    val successCount: Int? = null
) {
    val progressFraction: Float
        get() = if (phase == QuickStatusTransferPhase.SUCCESS) {
            1f
        } else if (total <= 0) {
            0f
        } else {
            processed.toFloat() / total.toFloat()
        }
}

@Composable
fun QuickStatusTransferBar(
    state: QuickStatusTransferState,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val actionText = when (state.action) {
        UnifiedMoveAction.MOVE -> stringResource(R.string.move)
        UnifiedMoveAction.COPY -> stringResource(R.string.copy)
    }
    val running = state.phase == QuickStatusTransferPhase.RUNNING
    val count = state.successCount ?: state.processed
    val label = if (running) {
        val arrow = if (LocalLayoutDirection.current == LayoutDirection.Rtl) "←" else "→"
        "$actionText · \u2068${state.sourceLabel}\u2069 $arrow \u2068${state.targetLabel}\u2069"
    } else stringResource(R.string.legacy_ui_transfer_success, actionText, count)
    FolderBatchStatus(
        label = label,
        icon = when {
            !running -> Icons.Default.CheckCircle
            state.action == UnifiedMoveAction.MOVE -> Icons.AutoMirrored.Filled.DriveFileMove
            else -> Icons.Rounded.ContentCopy
        },
        compactPath = running,
        modifier = modifier,
        running = running,
        processed = state.processed,
        total = state.total,
        onClick = onClick,
    )
}
