package takagi.ru.monica.ui.cardwallet

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp
import takagi.ru.monica.ui.LocalReduceAnimations

@Composable
internal fun Modifier.walletDetailDrag(scroll: ScrollState, onBack: () -> Unit): Modifier {
    val latestBack by rememberUpdatedState(onBack)
    var offset by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val animated by animateFloatAsState(
        offset, if (dragging || LocalReduceAnimations.current) snap() else spring(dampingRatio = 1f),
        label = "walletDetailReturn",
    )
    return graphicsLayer { translationY = if (dragging) offset else animated }
        .pointerInput(scroll) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (scroll.value != 0 || scroll.isScrollInProgress) return@awaitEachGesture
                // Let an upward drag go to the ordinary detail scroller.
                val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                    if (over > 0 && scroll.value == 0) {
                        offset = over
                        change.consume()
                    }
                } ?: return@awaitEachGesture
                dragging = true
                try {
                    val released = verticalDrag(start.id) { change ->
                        offset = (offset + change.positionChange().y).coerceIn(0f, size.height.toFloat())
                        change.consume()
                    }
                    if (released && offset > 80.dp.toPx()) latestBack()
                } finally {
                    dragging = false
                    offset = 0f
                }
            }
        }
}
