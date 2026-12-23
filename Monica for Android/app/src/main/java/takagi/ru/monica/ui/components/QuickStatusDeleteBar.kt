package takagi.ru.monica.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import takagi.ru.monica.R

enum class QuickStatusDeletePhase {
    RUNNING,
    SUCCESS,
    FAILURE
}

data class QuickStatusDeleteState(
    val processed: Int,
    val total: Int,
    val phase: QuickStatusDeletePhase = QuickStatusDeletePhase.RUNNING,
    val successCount: Int? = null
) {
    val progressFraction: Float
        get() = if (phase == QuickStatusDeletePhase.SUCCESS) {
            1f
        } else if (total <= 0) {
            0f
        } else {
            processed.toFloat() / total.toFloat()
        }
}

@Composable
fun QuickStatusDeleteBar(
    state: QuickStatusDeleteState,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val count = state.successCount ?: state.processed
    val label = when (state.phase) {
        QuickStatusDeletePhase.RUNNING -> stringResource(R.string.legacy_ui_deleting)
        QuickStatusDeletePhase.SUCCESS -> stringResource(R.string.legacy_ui_deleted_count, count)
        QuickStatusDeletePhase.FAILURE -> if (state.successCount != null) {
            stringResource(R.string.batch_delete_notification_done_detail_partial, state.successCount, state.total - state.successCount)
        } else stringResource(R.string.batch_delete_incomplete_title)
    }
    FolderBatchStatus(
        label = label,
        icon = when (state.phase) {
            QuickStatusDeletePhase.RUNNING -> Icons.Outlined.Delete
            QuickStatusDeletePhase.SUCCESS -> Icons.Default.CheckCircle
            QuickStatusDeletePhase.FAILURE -> Icons.Default.ErrorOutline
        },
        modifier = modifier,
        running = state.phase == QuickStatusDeletePhase.RUNNING,
        processed = state.processed,
        total = state.total,
        onClick = onClick,
        tone = if (state.phase == QuickStatusDeletePhase.FAILURE) FolderTone.Error else FolderTone.Normal,
    )
}
