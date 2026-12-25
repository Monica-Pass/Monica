package takagi.ru.monica.ui.cardwallet

import android.animation.ValueAnimator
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

@Composable
internal fun Modifier.walletDetailDrag(scroll: ScrollState, onBack: () -> Unit): Modifier {
    val latestBack by rememberUpdatedState(onBack)
    val motionEnabled = LocalExpansionAnimationsEnabled.current && ValueAnimator.areAnimatorsEnabled()
    var offset by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val animated by animateFloatAsState(
        targetValue = offset,
        animationSpec = if (dragging || !motionEnabled) snap() else spring(dampingRatio = 1f, stiffness = 360f),
        label = "walletDetailReturn",
    )
    HighRefreshDuringMotion(motionEnabled && (dragging || animated > 0.5f))
    return graphicsLayer {
        val currentOffset = if (dragging) offset else animated
        val progress = (currentOffset / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val scale = 1f - 0.03f * progress
        translationY = currentOffset
        scaleX = scale
        scaleY = scale
    }
        .pointerInput(scroll) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (scroll.value != 0 || scroll.isScrollInProgress) return@awaitEachGesture
                val tracker = VelocityTracker()
                var started = false
                // Let an upward drag go to the ordinary detail scroller.
                val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                    if (over > 0f && scroll.value == 0) {
                        started = true
                        offset = over
                        tracker.addPosition(down.uptimeMillis, Offset.Zero)
                        tracker.addPosition(change.uptimeMillis, Offset(0f, offset))
                        change.consume()
                    }
                }
                if (!started || start == null) return@awaitEachGesture
                dragging = true
                try {
                    val released = verticalDrag(start.id) { change ->
                        val dy = change.positionChange().y
                        offset = (offset + dy).coerceIn(0f, size.height.toFloat())
                        tracker.addPosition(change.uptimeMillis, Offset(0f, offset))
                        change.consume()
                    }
                    if (released) {
                        val velocityY = tracker.calculateVelocity().y
                        val distanceThreshold = 80.dp.toPx()
                        val flingDistanceThreshold = 28.dp.toPx()
                        val flingVelocityThreshold = 550.dp.toPx()
                        if (offset > distanceThreshold ||
                            (offset > flingDistanceThreshold && velocityY > flingVelocityThreshold)
                        ) {
                            latestBack()
                        }
                    }
                } finally {
                    dragging = false
                    offset = 0f
                }
            }
        }
}
