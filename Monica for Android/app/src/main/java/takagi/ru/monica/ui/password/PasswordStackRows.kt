package takagi.ru.monica.ui.password

import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import sh.calvin.reorderable.ReorderableColumn
import takagi.ru.monica.ui.haptic.rememberHapticFeedback

@Composable
internal fun <T : Any> PasswordStackRows(
    keys: List<T>,
    choosing: Boolean,
    spacing: Dp,
    modifier: Modifier,
    onOrder: (List<T>) -> Unit,
    row: @Composable (T, Modifier) -> Unit,
) {
    val haptic = rememberHapticFeedback()
    // ReorderableColumn keeps its settle callback while the list and spacing are equal.
    val selectionActive by rememberUpdatedState(choosing)
    val submitOrder by rememberUpdatedState(onOrder)
    ReorderableColumn(
        list = keys,
        onSettle = { from, to ->
            if (selectionActive && from != to && from in keys.indices && to in keys.indices) {
                submitOrder(keys.toMutableList().apply { add(to, removeAt(from)) })
            }
        },
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) { _, id, _ ->
        ReorderableItem {
            val handle = if (choosing) Modifier.longPressDraggableHandle(
                onDragStarted = { haptic.performLongPress() },
            ) else Modifier
            key(id) { row(id, handle) }
        }
    }
}
