package takagi.ru.monica.ui.password

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import sh.calvin.reorderable.DragGestureDetector
import sh.calvin.reorderable.ReorderableColumn
import takagi.ru.monica.R
import takagi.ru.monica.ui.haptic.rememberHapticFeedback

@Composable
internal fun <T : Any> PasswordStackRows(
    keys: List<T>,
    choosing: Boolean,
    spacing: Dp,
    modifier: Modifier,
    onOrder: (List<T>) -> Unit,
    enabled: Boolean = true,
    row: @Composable (T, Modifier, Modifier?) -> Unit,
) {
    val haptic = rememberHapticFeedback()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateFlow.collectAsState()
    val active = enabled && keys.size > 1 && state == Lifecycle.State.RESUMED
    val submitOrder by rememberUpdatedState(onOrder)
    val moveUp = stringResource(R.string.move_up)
    val moveDown = stringResource(R.string.move_down)
    var cancelled by remember { mutableIntStateOf(0) }

    // The library settles on cancellation too. Discard that animation and its callback
    // when a gesture is interrupted, the list changes, or the screen leaves the foreground.
    key(keys, choosing, active, cancelled) {
        val generation = cancelled
        fun move(from: Int, to: Int): Boolean {
            if (!active || lifecycle.currentState != Lifecycle.State.RESUMED || generation != cancelled ||
                from == to || from !in keys.indices || to !in keys.indices
            ) return false
            submitOrder(keys.toMutableList().apply { add(to, removeAt(from)) })
            return true
        }
        val detector = remember {
            DragGestureDetector { start, end, cancel, drag ->
                val interrupt = {
                    cancelled++
                    cancel()
                }
                if (choosing) detectDragGesturesAfterLongPress(start, end, interrupt, drag)
                else detectDragGestures(start, end, interrupt, drag)
            }
        }
        ReorderableColumn(
            list = keys,
            onSettle = { from, to -> move(from, to) },
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) { index, id, _ ->
            ReorderableItem {
                val handle = if (active) Modifier.draggableHandle(
                    onDragStarted = { haptic.performLongPress() },
                    dragGestureDetector = detector,
                ).semantics {
                    customActions = buildList {
                        if (index > 0) add(CustomAccessibilityAction(moveUp) { move(index, index - 1) })
                        if (index < keys.lastIndex) add(CustomAccessibilityAction(moveDown) { move(index, index + 1) })
                    }
                } else null
                key(id) {
                    val rowModifier = if (choosing && handle != null) handle else Modifier
                    val grip = if (choosing) null else handle?.testTag("password_stack_drag_$index")
                    row(id, rowModifier, grip)
                }
            }
        }
    }
}
